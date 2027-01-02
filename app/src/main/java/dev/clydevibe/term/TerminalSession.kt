package dev.clydevibe.term

import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.util.Log
import dev.clydevibe.env.LaunchSpec
import dev.clydevibe.env.SessionKind
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * One running process on a PTY plus its [TerminalEmulator]. Output is parsed on a reader thread;
 * [Listener] callbacks are always delivered on the main thread.
 */
class TerminalSession(
    val id: Int,
    val kind: SessionKind,
    private val spec: LaunchSpec,
    cols: Int,
    rows: Int,
    scrollback: Int,
    private val listener: Listener,
) : TerminalEmulator.Host {

    interface Listener {
        fun onSessionChanged(s: TerminalSession)
        fun onSessionTitle(s: TerminalSession)
        fun onSessionBell(s: TerminalSession)
        fun onSessionClipboard(s: TerminalSession, text: String)
        fun onSessionOpenUrl(s: TerminalSession, url: String)
        fun onSessionFinished(s: TerminalSession, exitCode: Int)
    }

    val emulator = TerminalEmulator(cols, rows, scrollback, this)

    @Volatile var title: String = kind.label
    @Volatile var customName: String? = null
    val displayTitle: String get() = customName?.takeIf { it.isNotBlank() } ?: title
    /** User-assigned logical terminal workspace; does not affect the PTY process. */
    @Volatile var workspaceName: String = "Default"
    /** True for a fresh PTY recreated from saved metadata; not a resumed process. */
    @Volatile var restoredFromProfile: Boolean = false
        internal set
    /** Remote commands must be explicitly reconnected; never replay from launch metadata. */
    @Volatile var remoteLaunchRequiresReview: Boolean = false
        internal set
    /** Local workspace associated with a remote launch, not the remote command or SSH endpoint. */
    @Volatile var remoteProfileBinding: String? = null
    @Volatile var remoteProjectPath: String? = null
    /** User-assigned task metadata; this never changes the underlying CLI process. */
    @Volatile var taskTitle: String? = null
    @Volatile var taskState: AgentTaskState = AgentTaskState.IDLE
    @Volatile var taskNotes: String? = null
    @Volatile var taskUpdatedAtMs: Long = 0L
    @Volatile var taskLineageId: String? = null
    /** Named line references only; terminal output is never included in bookmark metadata. */
    val bookmarks: MutableList<TerminalBookmark> = mutableListOf()
    /** Linux-side working directory used to start this session; helps guard worktree cleanup. */
    @Volatile var workingDirectory: String = "/root"
    @Volatile var startedAtMs: Long = 0L
        private set
    @Volatile var lastOutputAtMs: Long = 0L
        private set
    /** Volatile transport counters only; no input or output text is retained here. */
    @Volatile var lastPtyWriteAtMs: Long = 0L
        private set
    @Volatile var outputBytes: Long = 0L
        private set
    /** Line-local advisory categories only; no raw output is returned or persisted. */
    private val failureSignals = RecentProviderFailureSignals()
    @Volatile var exitCode: Int? = null
        private set
    /** Wall-clock time the PTY exit result was observed; paired with [exitCode]. */
    @Volatile var exitObservedAtMs: Long? = null
        private set
    @Volatile var userClosed: Boolean = false
        internal set

    private val mainHandler = Handler(Looper.getMainLooper())
    private val changedPosted = AtomicBoolean(false)
    private val closed = AtomicBoolean(false)
    private val writer = Executors.newSingleThreadExecutor { r -> Thread(r, "pty-writer-$id").apply { isDaemon = true } }

    @Volatile private var pid = 0
    @Volatile private var fd = -1
    @Volatile private var pfd: ParcelFileDescriptor? = null
    @Volatile private var output: FileOutputStream? = null

    val isRunning: Boolean get() = exitCode == null && pid > 0
    /** Local PTY child id. Zero means no child was started. This is not a command or output record. */
    val observedProcessId: Int get() = pid
    /** Captured before the child can be reaped; a reused PID must never change this identity. */
    @Volatile var observedProcessStartTicks: Long? = null
        private set

    /** Spawns the process. Returns false if the PTY or native runtime is unavailable. */
    fun start(): Boolean {
        val pidOut = IntArray(1)
        val master = try {
            PtyNative.open(
                spec.cmd, spec.cwd, spec.args.toTypedArray(), spec.env.toTypedArray(),
                emulator.rows, emulator.cols, pidOut,
            )
        } catch (e: LinkageError) {
            // A missing or incompatible ABI must not take down the entire Android process.
            Log.e(TAG, "Native PTY library is unavailable for this device", e)
            return false
        } catch (e: RuntimeException) {
            Log.e(TAG, "Could not initialize the native PTY", e)
            return false
        }
        if (master < 0 || pidOut[0] <= 0) {
            if (master >= 0) {
                try { ParcelFileDescriptor.adoptFd(master).close() } catch (_: Exception) {}
            }
            Log.e(TAG, "Native PTY spawn failed (fd=$master, pid=${pidOut[0]})")
            return false
        }

        fd = master
        pid = pidOut[0]
        observedProcessStartTicks = ProcStatStartTicks.readForPid(pid)
        startedAtMs = System.currentTimeMillis()
        lastOutputAtMs = 0L
        lastPtyWriteAtMs = 0L
        outputBytes = 0L
        failureSignals.reset()
        exitObservedAtMs = null
        exitCode = null
        try {
            val descriptor = ParcelFileDescriptor.adoptFd(master)
            pfd = descriptor
            output = FileOutputStream(descriptor.fileDescriptor)
            val input = FileInputStream(descriptor.fileDescriptor)
            Thread({ readLoop(input) }, "pty-reader-$id").apply { isDaemon = true }.start()
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Could not attach streams to PTY session $id", e)
            // Cleanup must continue even if the native signal entry point is unavailable.
            try { PtyNative.signal(pid, 9 /* SIGKILL */) } catch (_: Exception) {
            } catch (_: LinkageError) {
            }
            try { pfd?.close() } catch (_: Exception) {}
            pfd = null
            output = null
            fd = -1
            // Reap the child off the main thread after the failed stream setup.
            try {
                Thread({
                    try { PtyNative.waitFor(pid) } catch (_: Exception) {
                    } catch (_: LinkageError) {
                    }
                }, "pty-reaper-$id").apply { isDaemon = true }.start()
            } catch (_: RuntimeException) {
                Log.w(TAG, "Could not start PTY reaper for failed session $id")
            }
            return false
        }
    }

    private fun readLoop(input: FileInputStream) {
        val buf = ByteArray(32 * 1024)
        var parserFailed = false
        try {
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                emulator.process(buf, 0, n)
                lastOutputAtMs = System.currentTimeMillis()
                outputBytes = outputBytes.coerceAtMost(Long.MAX_VALUE - n.toLong()) + n.toLong()
                failureSignals.append(buf, n, lastOutputAtMs)
            }
        } catch (_: IOException) {
            // EIO when the slave side closes - normal end of session.
        } catch (e: RuntimeException) {
            // Malformed terminal output must end this session, not crash the app process.
            parserFailed = true
            Log.e(TAG, "Terminal parser failed in session $id", e)
        } finally {
            failureSignals.finish()
            if (parserFailed) {
                try { PtyNative.signal(pid, 9 /* SIGKILL */) } catch (e: Exception) {
                    Log.w(TAG, "Could not terminate PTY child after parser failure in session $id", e)
                } catch (e: LinkageError) {
                    Log.e(TAG, "Native PTY signal function is unavailable after parser failure in session $id", e)
                }
            }
            val code = try {
                PtyNative.waitFor(pid)
            } catch (e: RuntimeException) {
                Log.e(TAG, "Could not reap PTY child for session $id", e)
                -1
            } catch (e: LinkageError) {
                Log.e(TAG, "Native PTY wait function is unavailable for session $id", e)
                -1
            }
            exitObservedAtMs = System.currentTimeMillis()
            exitCode = code
            mainHandler.post {
                closeFd()
                listener.onSessionFinished(this, code)
            }
        }
    }

    /** An advisory category must be explicitly reviewed before recording any outcome. */
    internal fun recentFailureSignalForReview(): RecentProviderFailureSignals.Signal? =
        failureSignals.recent(System.currentTimeMillis())

    /** Output and exit evidence from this PTY only; returns bounded categories, never raw text. */
    internal fun failureSignalForReview(nowMs: Long = System.currentTimeMillis()): LiveQuotaSignalDetector.Signal? =
        LiveQuotaSignalDetector.fromSessionResult(kind, exitCode, exitObservedAtMs,
            failureSignals.recent(nowMs))

    fun write(text: String) = write(text.toByteArray(Charsets.UTF_8))

    override fun write(data: ByteArray) = queueWrite(data, null)

    /** Reports only whether the exact paste reached the local PTY stream. No submission or
     * agent response is implied. A timeout/close is unconfirmed, not evidence of no delivery. */
    internal fun pasteWithTransportReceipt(text: String, onResult: (Boolean) -> Unit) {
        if (text.isBlank() || text.length > 32_000 || text.any(Char::isISOControl)) {
            mainHandler.post { onResult(false) }
            return
        }
        val delivered = AtomicBoolean(false)
        val timeout = Runnable { if (delivered.compareAndSet(false, true)) onResult(false) }
        mainHandler.postDelayed(timeout, 10_000L)
        queueWrite(emulator.pasteBytes(text)) { success ->
            if (delivered.compareAndSet(false, true)) {
                mainHandler.removeCallbacks(timeout)
                onResult(success)
            }
        }
    }

    private fun queueWrite(data: ByteArray, receipt: ((Boolean) -> Unit)?) {
        fun report(success: Boolean) { if (receipt != null) mainHandler.post { receipt(success) } }
        if (closed.get()) { report(false); return }
        try {
            writer.execute {
                try {
                    val stream = output
                    if (stream == null) { report(false); return@execute }
                    stream.write(data)
                    stream.flush()
                    lastPtyWriteAtMs = System.currentTimeMillis()
                    report(true)
                } catch (_: IOException) {
                    // The process may have exited while input was queued.
                    report(false)
                }
            }
        } catch (_: RejectedExecutionException) {
            // A close racing with a final terminal reply is expected.
            report(false)
        }
    }

    fun resize(cols: Int, rows: Int, xpix: Int, ypix: Int) {
        if (cols < 2 || rows < 1) return
        emulator.resize(cols, rows)
        if (fd >= 0 && !closed.get()) {
            try {
                PtyNative.setSize(fd, rows, cols, xpix, ypix)
            } catch (e: RuntimeException) {
                Log.w(TAG, "Could not resize PTY for session $id", e)
            } catch (e: LinkageError) {
                Log.e(TAG, "Native PTY resize function is unavailable for session $id", e)
            }
        }
    }

    /** Politely hangs up, then force-kills if the process lingers. */
    fun kill(userInitiated: Boolean = false) {
        if (userInitiated) userClosed = true
        if (pid <= 0 || exitCode != null) return
        try {
            PtyNative.signal(pid, 1 /* SIGHUP */)
            mainHandler.postDelayed({
                if (exitCode == null) {
                    try {
                        PtyNative.signal(pid, 9 /* SIGKILL */)
                    } catch (e: RuntimeException) {
                        Log.e(TAG, "Could not force-stop PTY child for session $id", e)
                    } catch (e: LinkageError) {
                        Log.e(TAG, "Native PTY signal function is unavailable while force-stopping session $id", e)
                    }
                }
            }, 1500)
        } catch (e: LinkageError) {
            Log.e(TAG, "Native PTY signal function is unavailable for session $id", e)
        } catch (e: RuntimeException) {
            Log.e(TAG, "Could not signal PTY child for session $id", e)
        }
    }

    private fun closeFd() {
        if (closed.compareAndSet(false, true)) {
            writer.shutdownNow()
            output = null
            try { pfd?.close() } catch (_: IOException) {}
            pfd = null
            fd = -1
        }
    }

    // ---- TerminalEmulator.Host (called from the reader thread) -----------------------------

    override fun onChanged() {
        if (changedPosted.compareAndSet(false, true)) {
            mainHandler.post {
                changedPosted.set(false)
                listener.onSessionChanged(this)
            }
        }
    }

    override fun onTitleChanged(title: String) {
        this.title = title.ifBlank { kind.label }
        mainHandler.post { listener.onSessionTitle(this) }
    }

    override fun onBell() { mainHandler.post { listener.onSessionBell(this) } }
    override fun onClipboardSet(text: String) { mainHandler.post { listener.onSessionClipboard(this, text) } }
    override fun onOpenUrl(url: String) { mainHandler.post { listener.onSessionOpenUrl(this, url) } }

    private companion object {
        const val TAG = "ClydeVibe.Session"
    }
}

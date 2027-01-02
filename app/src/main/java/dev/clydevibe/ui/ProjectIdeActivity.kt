package dev.clydevibe.ui

import dev.clydevibe.term.TaskAcceptance
import dev.clydevibe.term.TaskInbox
import dev.clydevibe.term.TaskIntake
import dev.clydevibe.term.TaskInboxStore

import android.app.Activity
import android.text.Editable
import android.text.TextWatcher
import android.app.AlertDialog
import android.content.ClipData
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import android.content.ServiceConnection
import android.graphics.Typeface
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.net.Uri
import android.provider.Settings
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.webkit.WebView
import android.webkit.WebViewClient
import android.view.MotionEvent
import androidx.core.content.FileProvider
import dev.clydevibe.WorkspaceSidebar
import dev.clydevibe.MainActivity
import dev.clydevibe.obd.ObdWorkbenchActivity
import dev.clydevibe.voice.HeyClydeWakeService
import dev.clydevibe.voice.VoiceCommandRouter
import dev.clydevibe.voice.VoiceRecognitionSettings
import dev.clydevibe.voice.OnDeviceDictation
import dev.clydevibe.voice.VoiceFeedback
import dev.clydevibe.env.AppEnv
import dev.clydevibe.env.SessionKind
import dev.clydevibe.env.SessionLaunchAuthority
import dev.clydevibe.service.TerminalService
import dev.clydevibe.term.WorktreeOverlapDetector
import dev.clydevibe.term.TerminalSession
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File
import java.nio.charset.StandardCharsets

/**
 * Native, offline-first project workspace. Files are edited directly in the selected
 * PRoot project directory; build/test actions are delegated to the existing Linux session.
 */
class ProjectIdeActivity : Activity(), TerminalSession.Listener, TerminalView.Callbacks {
    private val heyClydeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val phrase = intent?.getStringExtra(HeyClydeWakeService.EXTRA_UTTERANCE).orEmpty()
            val tail = VoiceCommandRouter.wakeTail(phrase) ?: return
            if (!HeyClydeWakeService.claim(this@ProjectIdeActivity, intent)) return
            if (tail.isBlank()) {
                VoiceFeedback.speak(this@ProjectIdeActivity, "I'm listening.")
                startVoiceDictation()
                return
            }
            if (!handleEditorVoiceText(tail)) resumeHeyClydeListener()
        }
    }

    private lateinit var env: AppEnv
    private lateinit var projectRoot: File
    private lateinit var explorer: LinearLayout
    private lateinit var tabStrip: LinearLayout
    private lateinit var editor: EditText
    private lateinit var lineNumbers: TextView
    private lateinit var status: TextView
    private lateinit var editorColumn: LinearLayout
    private lateinit var contentArea: LinearLayout
    private lateinit var taskRunner: ProjectCommandRunner
    private lateinit var gitRunner: ProjectCommandRunner
    private lateinit var repairRunner: ProjectCommandRunner
    private lateinit var snapshotRunner: ProjectCommandRunner
    private var snapshotBusy = false
    private lateinit var previewRunner: ProjectCommandRunner
    private lateinit var worktreeRunner: ProjectCommandRunner
    private lateinit var deviceRunner: ProjectCommandRunner
    private lateinit var apkVerificationRunner: ProjectCommandRunner
    private var deviceLogcatStreaming = false
    private var deviceActionEpoch = 0L
    private var deviceLogcatFilterInput: EditText? = null
    private var deviceAppIdInput: EditText? = null
    private lateinit var terminalDock: LinearLayout
    private lateinit var terminalPaneContainer: LinearLayout
    private lateinit var primaryTerminalPane: LinearLayout
    private lateinit var terminalSessionsRow: LinearLayout
    private lateinit var terminalView: TerminalView
    private lateinit var terminalExtraKeys: ExtraKeysView
    private var splitTerminalPane: LinearLayout? = null
    private var splitTerminalDivider: View? = null
    private var splitTerminalSessionsRow: LinearLayout? = null
    private var splitTerminalView: TerminalView? = null
    private var splitTerminalExtraKeys: ExtraKeysView? = null
    private var splitTerminalSession: TerminalSession? = null
    private var terminalService: TerminalService? = null
    private var terminalSession: TerminalSession? = null
    private var terminalBound = false
    private var terminalSessionsObserver: (() -> Unit)? = null
    private val openFiles = linkedMapOf<String, String>()
    private var activeFile: File? = null
    private var savedText = ""
    private var wide = false
    private var splitWorkspace = false
    private var splitRatio = 0.5f
    private var terminalHeightRatio = 0f
    private var terminalSplitRatio = 0.5f
    private var activePanel = WorkspacePanel.EDITOR
    private var taskOutput: TextView? = null
    private var artifactRows: LinearLayout? = null
    private val discoveredArtifacts = mutableListOf<File>()
    private val releaseLabWorker = java.util.concurrent.Executors.newSingleThreadExecutor()
    private var releaseInspectionGeneration = 0
    private var taskStatus: TextView? = null
    private var taskHistoryContainer: LinearLayout? = null
    private val taskHistory = mutableListOf<TaskHistoryEntry>()
    private var activeTaskName: String? = null
    private var activeTaskStartedAt = 0L
    private var activeTaskResources: WorkspaceResourceContext.Sample? = null
    private var activeTaskCommandDigest: String? = null
    private var activeTaskEnvironment: RunEnvironmentObservation.Sample? = null
    private var budgetRunner: ProjectCommandRunner? = null
    private var liveBudgetRunner: ProjectCommandRunner? = null
    private val liveBudgetHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var liveBudgetConfig: WorkflowChangeBudget.Config? = null
    private var liveBudgetPrevious: WorkflowChangeBudget.Measurement? = null
    private val liveBudgetPoll: Runnable = object : Runnable {
        override fun run() {
            val config = liveBudgetConfig ?: return
            if (activeTaskName == null || isFinishing || isDestroyed || liveBudgetRunner != null) return
            val runner = ProjectCommandRunner(env, projectRoot)
            liveBudgetRunner = runner
            val output = StringBuilder()
            var overflow = false
            val command = "/usr/bin/python3 -I /usr/local/bin/clydevibe-handoff-snapshot --change-budget" +
                config.protectedAreas.joinToString("") { " " + shellQuote(it) }
            runner.run(command, object : ProjectCommandRunner.Listener {
                override fun onOutput(text: String) {
                    if (output.length + text.length > 256) overflow = true
                    else if (!overflow) output.append(text)
                }
                override fun onFinished(exitCode: Int?, error: String?) {
                    if (liveBudgetRunner !== runner) return
                    liveBudgetRunner = null
                    runner.close()
                    if (liveBudgetConfig != config || activeTaskName == null) return
                    val measured = if (exitCode == 0 && error == null && !overflow)
                        WorkflowChangeBudget.parse(output.toString()) else null
                    val previous = liveBudgetPrevious
                    val reasons = WorkflowChangeBudget.reasons(config, measured)
                    if (measured == null || (reasons.isNotEmpty() && measured != previous)) {
                        taskRunner.stop()
                        finishActiveTask(null, "Stopped")
                        taskStatus?.text = "Recipe stopped for change-budget review."
                        if (!isFinishing && !isDestroyed) AlertDialog.Builder(this@ProjectIdeActivity)
                            .setTitle("Change budget reached")
                            .setMessage(WorkflowChangeBudget.describe(config, measured) +
                                "\n" + reasons.joinToString("\n") + "\nReview changes before starting another task.")
                            .setPositiveButton("Close", null).show()
                        return
                    }
                    liveBudgetPrevious = measured
                    liveBudgetHandler.postDelayed(this@ProjectIdeActivity.liveBudgetPoll, 15_000L)
                }
            })
        }
    }

    private fun stopLiveBudgetMonitor() {
        liveBudgetConfig = null
        liveBudgetPrevious = null
        liveBudgetHandler.removeCallbacks(liveBudgetPoll)
        liveBudgetRunner?.close()
        liveBudgetRunner = null
    }

    private var environmentRunner: ProjectCommandRunner? = null
    private var resolutionRunner: ProjectCommandRunner? = null
    private var activeTaskReproductionOf: String? = null
    private var activeTaskRepair: TaskReproductionPolicy.RepairIdentity? = null
    private var activeRecipe: WorkflowRecipe.Cursor? = null
    private val reviewReminderHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var reviewRemindersVisible = false
    private var armedWorkflowRun: WorkflowForegroundArmPolicy.Arm? = null
    private val foregroundWorkflowEventDueAt = mutableMapOf<String, Long>()
    private var awaitingExactAlarmAccess = false
    private val announcedReviewReminders = mutableSetOf<String>()
    private val reviewReminderPoll = object : Runnable {
        override fun run() {
            if (!reviewRemindersVisible || isFinishing || isDestroyed) return
            announceDueWorkflowReviews()
            reviewReminderHandler.postDelayed(this, 30_000)
        }
    }
    private var taskLaunchEpoch = 0L
    private var activeTaskOutput = TaskLogTriage.Capture()
    private var gitStatusRows: LinearLayout? = null
    private var gitDiffText: TextView? = null
    private var deviceOutput: TextView? = null
    private var previewUrlField: EditText? = null
    private var previewCommandField: EditText? = null
    private var previewLog: TextView? = null
    private var previewWebView: WebView? = null
    private var previewPointInspectActive = false
    private val panelViews = mutableMapOf<WorkspacePanel, View>()
    private val density get() = resources.displayMetrics.density
    private val voiceRequestCode = 91
    private val dictationPermissionCode = 93
    private val localDictation = OnDeviceDictation(this)
    private val transcriptRequestCode = 92
    private var pendingTerminalTranscript: String? = null
    private fun dp(value: Int) = (value * density).toInt()

    private enum class WorkspacePanel { EDITOR, CHANGES, TASKS, PREVIEW, ANDROID }

    private data class TaskHistoryEntry(
        val task: String,
        val startedAt: Long,
        val durationMs: Long,
        val exitCode: Int?,
        val status: String,
        val output: String,
        val id: String = java.util.UUID.randomUUID().toString(),
        val reproductionOf: String? = null,
        val repair: TaskReproductionPolicy.RepairIdentity? = null,
        val recipeStep: String? = null,
        val workflowLink: WorkflowExecutionEvidence.Link? = null,
        val resourcesBefore: WorkspaceResourceContext.Sample? = null,
        val resourcesAfter: WorkspaceResourceContext.Sample? = null,
        val commandDigest: String? = null,
        val environment: RunEnvironmentObservation.Sample? = null,
        val environmentAfter: RunEnvironmentObservation.Sample? = null,
        val buildSnapshotReviewed: Boolean = false,
    )

    private val terminalConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            val service = (binder as TerminalService.LocalBinder).service
            terminalService = service
            service.addUiListener(this@ProjectIdeActivity)
            val observer: () -> Unit = { runOnUiThread { refreshTerminalSessions() } }
            terminalSessionsObserver = observer
            service.addSessionsObserver(observer)
            refreshTerminalSessions()
        }

        override fun onServiceDisconnected(name: ComponentName) {
            terminalService?.removeUiListener(this@ProjectIdeActivity)
            terminalSessionsObserver?.let { terminalService?.removeSessionsObserver(it) }
            terminalSessionsObserver = null
            terminalService = null
            terminalSession = null
            splitTerminalSession = null
            if (::terminalView.isInitialized) terminalView.session = null
            splitTerminalView?.session = null
            refreshTerminalSessions()
        }
    }

    override fun onStart() {
        super.onStart()
        if (!terminalBound) {
            terminalBound = bindService(Intent(this, TerminalService::class.java), terminalConnection, Context.BIND_AUTO_CREATE)
        }
    }

    override fun onStop() {
        saveWorkspaceLayout()
        if (terminalBound) {
            terminalService?.removeUiListener(this)
            terminalSessionsObserver?.let { terminalService?.removeSessionsObserver(it) }
            terminalSessionsObserver = null
            try { unbindService(terminalConnection) } catch (_: IllegalArgumentException) {}
            terminalBound = false
            terminalService = null
        }
        super.onStop()
    }

    private fun startVoiceDictation() {
        if (localDictation.isActive) return
        val strict = VoiceRecognitionSettings.read(this).onDeviceOnlyDictation
        if (strict) {
            if (VoiceRecognitionSettings.dictationRoute(true, OnDeviceDictation.isAvailable(this)) == VoiceRecognitionSettings.DictationRoute.UNAVAILABLE) {
                Toast.makeText(this, "On-device recognition is unavailable; no system fallback was used.", Toast.LENGTH_LONG).show()
                resumeHeyClydeListener()
                return
            }
            if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), dictationPermissionCode)
                return
            }
        }
        if (HeyClydeWakeService.isEnabled(this)) {
            startService(Intent(this, HeyClydeWakeService::class.java).setAction(HeyClydeWakeService.ACTION_PAUSE))
        }
        if (strict) {
            localDictation.start { text, error ->
                error?.let { Toast.makeText(this, it, Toast.LENGTH_LONG).show() }
                if (text == null || !handleEditorVoiceText(text)) resumeHeyClydeListener()
            }
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            VoiceRecognitionSettings.applyDictation(this@ProjectIdeActivity, this)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Dictate code or text into the current file")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        try {
            if (intent.resolveActivity(packageManager) == null) {
                Toast.makeText(this, "No speech-recognition service is available.", Toast.LENGTH_LONG).show()
                resumeHeyClydeListener()
                return
            }
            startActivityForResult(intent, voiceRequestCode)
        } catch (_: Exception) {
            Toast.makeText(this, "Could not start speech recognition. Check Android voice-input settings.", Toast.LENGTH_LONG).show()
            resumeHeyClydeListener()
        }
    }

    @Deprecated("Android permission result callback")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != dictationPermissionCode) return
        if (grantResults.firstOrNull() == android.content.pm.PackageManager.PERMISSION_GRANTED) startVoiceDictation()
        else {
            Toast.makeText(this, "Microphone permission is required for on-device voice input.", Toast.LENGTH_LONG).show()
            resumeHeyClydeListener()
        }
    }

    @Deprecated("Speech recognition returns its result through the activity callback.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == transcriptRequestCode) {
            val snapshot = TerminalTranscriptSnapshot.resolve(cacheDir, pendingTerminalTranscript)
            pendingTerminalTranscript = null
            if (resultCode == RESULT_OK) {
                runCatching {
                    val destination = data?.data ?: error("No document selected")
                    val transcript = snapshot ?: error("The saved transcript is no longer available")
                    contentResolver.openOutputStream(destination)?.use { output ->
                        transcript.inputStream().use { it.copyTo(output) }
                    } ?: error("Could not open selected document")
                }.onSuccess {
                    Toast.makeText(this, "Terminal transcript saved.", Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(this, "Transcript export failed: ${it.message}", Toast.LENGTH_LONG).show()
                }
            }
            snapshot?.delete()
            return
        }
        if (requestCode != voiceRequestCode) return
        val spoken = if (resultCode == RESULT_OK) data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()?.trim().orEmpty() else ""
        if (spoken.isBlank() || !handleEditorVoiceText(spoken)) resumeHeyClydeListener()
    }

    /** Wake and push-to-talk share one router; recognized commands never become editor text. */
    private fun handleEditorVoiceText(spoken: String): Boolean {
        val action = VoiceCommandRouter.parse(spoken)
        VoiceCommandRouter.agentNavigationRoute(action)?.let {
            dispatchMainVoiceAction(it)
            return false
        }
        VoiceCommandRouter.ideRoute(action)?.let { route ->
            runVoiceIdeAction(route, spoken)
            return false
        }
        val project = linuxPath(projectRoot)
        when (action) {
            VoiceCommandRouter.Action.OPEN_IDE -> Toast.makeText(this, "Project IDE is already open.", Toast.LENGTH_SHORT).show()
            VoiceCommandRouter.Action.OPEN_API_WORKBENCH -> startActivity(Intent(this, ApiWorkbenchActivity::class.java).putExtra(ApiWorkbenchActivity.EXTRA_PROJECT, project))
            VoiceCommandRouter.Action.OPEN_DATABASE_WORKBENCH -> startActivity(Intent(this, DatabaseWorkbenchActivity::class.java)
                .putExtra(DatabaseWorkbenchActivity.EXTRA_PROJECT, project))
            VoiceCommandRouter.Action.OPEN_ENVIRONMENT_WORKBENCH -> startActivity(Intent(this, EnvironmentWorkbenchActivity::class.java)
                .putExtra(EnvironmentWorkbenchActivity.EXTRA_PROJECT, project))
            VoiceCommandRouter.Action.OPEN_LINUX_DESKTOP -> startActivity(Intent(this, LinuxDesktopActivity::class.java))
            VoiceCommandRouter.Action.OPEN_SPLIT_TERMINAL -> showSplitTerminalDock()
            VoiceCommandRouter.Action.OPEN_OBD -> startActivity(Intent(this, ObdWorkbenchActivity::class.java))
            VoiceCommandRouter.Action.OPEN_CALIBRATION -> startActivity(Intent(this, dev.clydevibe.obd.CalibrationWorkbenchActivity::class.java))
            VoiceCommandRouter.Action.OPEN_EXTERNAL_DEVICES -> dispatchMainVoiceAction("external_devices")
            VoiceCommandRouter.Action.OPEN_SETTINGS -> dispatchMainVoiceAction("settings")
            VoiceCommandRouter.Action.SHOW_SHORTCUTS -> dispatchMainVoiceAction("shortcuts")
            VoiceCommandRouter.Action.NEW_OPENCODE -> dispatchMainVoiceAction("new_opencode")
            VoiceCommandRouter.Action.NEW_CODEX -> dispatchMainVoiceAction("new_codex")
            VoiceCommandRouter.Action.NEW_CLAUDE -> dispatchMainVoiceAction("new_claude")
            VoiceCommandRouter.Action.NEW_GROK -> dispatchMainVoiceAction("new_grok")
            VoiceCommandRouter.Action.NEW_FREEBUFF -> dispatchMainVoiceAction("new_freebuff")
            VoiceCommandRouter.Action.NEW_SHELL -> dispatchMainVoiceAction("new_shell")
            VoiceCommandRouter.Action.DISCOVER_SUPPORTED_PIDS -> openObdFromVoice("pids")
            VoiceCommandRouter.Action.READ_FREEZE_FRAME -> openObdFromVoice("freeze")
            VoiceCommandRouter.Action.READ_LIVE_DATA -> openObdFromVoice("live")
            VoiceCommandRouter.Action.READ_VIN -> openObdFromVoice("vin")
            VoiceCommandRouter.Action.READ_READINESS -> openObdFromVoice("readiness")
            VoiceCommandRouter.Action.READ_STORED_CODES -> openObdFromVoice("stored")
            VoiceCommandRouter.Action.READ_PENDING_CODES -> openObdFromVoice("pending")
            VoiceCommandRouter.Action.READ_PERMANENT_CODES -> openObdFromVoice("permanent")
            VoiceCommandRouter.Action.CLEAR_CODES -> openObdFromVoice("clear")
            VoiceCommandRouter.Action.START_DATA_LOG -> openObdFromVoice("log")
            VoiceCommandRouter.Action.STOP_DATA_LOG -> openObdFromVoice("stoplog")
            VoiceCommandRouter.Action.START_LIVE_MONITOR -> openObdFromVoice("monitor")
            VoiceCommandRouter.Action.STOP_LIVE_MONITOR -> openObdFromVoice("stopmonitor")
            VoiceCommandRouter.Action.STOP_LISTENING -> {
                startService(Intent(this, HeyClydeWakeService::class.java).setAction(HeyClydeWakeService.ACTION_STOP))
                Toast.makeText(this, "Hey Clyde listener stopped.", Toast.LENGTH_SHORT).show()
                return true
            }
            null -> {
                val dictation = VoiceCommandRouter.dictationText(spoken)
                if (dictation.isNotBlank()) runEditorAction {
                    if (activeFile == null) {
                        Toast.makeText(this, "Open a file before dictating text.", Toast.LENGTH_SHORT).show()
                    } else {
                        val first = editor.selectionStart.coerceIn(0, editor.length())
                        val last = editor.selectionEnd.coerceIn(0, editor.length())
                        val start = minOf(first, last)
                        val end = maxOf(first, last)
                        editor.text.replace(start, end, dictation)
                        editor.setSelection((start + dictation.length).coerceAtMost(editor.length()))
                        editor.requestFocus()
                        Toast.makeText(this, "Dictation inserted. Review and save when ready.", Toast.LENGTH_LONG).show()
                    }
                }
            }
            else -> Toast.makeText(this, "Voice command is not available here.", Toast.LENGTH_SHORT).show()
        }
        return false
    }

    private fun openObdFromVoice(action: String) {
        startActivity(Intent(this, ObdWorkbenchActivity::class.java)
            .putExtra("dev.clydevibe.obd.VOICE_ACTION", action))
    }

    private fun dispatchMainVoiceAction(action: String) {
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(ExternalLaunchReview.EXTRA_VOICE_ACTION, action)
                .putExtra(ExternalLaunchReview.EXTRA_INTERNAL_VOICE_TOKEN,
                    ExternalLaunchReview.voiceHandoffs.issue(action, android.os.SystemClock.elapsedRealtime())),
        )
    }

    private fun resumeHeyClydeListener() {
        if (HeyClydeWakeService.isEnabled(this)) {
            startService(Intent(this, HeyClydeWakeService::class.java).setAction(HeyClydeWakeService.ACTION_RESUME))
        }
    }

    override fun onResume() {
        super.onResume()
        if (::terminalExtraKeys.isInitialized) {
            val visibility = if (showDockExtraKeys()) View.VISIBLE else View.GONE
            terminalExtraKeys.visibility = visibility
            splitTerminalExtraKeys?.visibility = visibility
        }
        HeyClydeWakeService.register(this, heyClydeReceiver)
        reviewRemindersVisible = true
        reviewReminderHandler.removeCallbacks(reviewReminderPoll)
        reviewReminderHandler.post(reviewReminderPoll)
        if (awaitingExactAlarmAccess && ::projectRoot.isInitialized) {
            awaitingExactAlarmAccess = false
            rescheduleReminderAlarms()
            val allowed = WorkflowReminderScheduler.exactAlarmAllowed(this)
            Toast.makeText(this,
                if (allowed) "Exact-alarm access is allowed. Requested scheduled reminders will use exact timing."
                else "Exact-alarm access is not allowed. Scheduled reminders stay inexact.",
                Toast.LENGTH_LONG).show()
        }
    }

    override fun onPause() {
        reviewRemindersVisible = false
        reviewReminderHandler.removeCallbacks(reviewReminderPoll)
        armedWorkflowRun = null
        foregroundWorkflowEventDueAt.clear()
        localDictation.cancel()
        try { unregisterReceiver(heyClydeReceiver) } catch (_: IllegalArgumentException) {}
        super.onPause()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingTerminalTranscript = savedInstanceState?.getString(STATE_TERMINAL_TRANSCRIPT)
        TerminalTranscriptSnapshot.prune(cacheDir, pendingTerminalTranscript)
        env = AppEnv(this)
        val requested = intent.getStringExtra(EXTRA_PROJECT).orEmpty().ifBlank { "/root" }
        val relative = requested.trimStart('/').ifBlank { "root" }
        projectRoot = File(env.rootfs, relative).canonicalFile
        val linuxRoot = env.rootfs.canonicalFile
        if (!projectRoot.path.startsWith(linuxRoot.path + File.separator) && projectRoot != linuxRoot) {
            projectRoot = File(linuxRoot, "root")
        }
        if (!projectRoot.exists()) projectRoot.mkdirs()
        val layoutPrefs = workspaceLayoutPreferences()
        splitWorkspace = savedInstanceState?.getBoolean(STATE_SPLIT)
            ?: layoutPrefs.getBoolean("split", false)
        splitRatio = (savedInstanceState?.getFloat(STATE_SPLIT_RATIO)
            ?: layoutPrefs.getFloat("split_ratio", 0.5f)).coerceIn(0.25f, 0.75f)
        activePanel = savedInstanceState?.getString(STATE_PANEL)?.let {
            runCatching { WorkspacePanel.valueOf(it) }.getOrNull()
        } ?: layoutPrefs.getString("panel", WorkspacePanel.EDITOR.name)?.let {
            runCatching { WorkspacePanel.valueOf(it) }.getOrNull()
        } ?: WorkspacePanel.EDITOR
        taskRunner = ProjectCommandRunner(env, projectRoot)
        gitRunner = ProjectCommandRunner(env, projectRoot)
        repairRunner = ProjectCommandRunner(env, projectRoot)
        snapshotRunner = ProjectCommandRunner(env, projectRoot)
        previewRunner = ProjectCommandRunner(env, projectRoot)
        worktreeRunner = ProjectCommandRunner(env, projectRoot)
        deviceRunner = ProjectCommandRunner(env, projectRoot)
        apkVerificationRunner = ProjectCommandRunner(env, projectRoot)
        loadTaskHistory()
        runCatching { WorkflowReminderScheduler.syncProject(this, projectRoot.absolutePath, readWorkflowRecipes()) }
        wide = resources.configuration.screenWidthDp >= 720 ||
            (resources.configuration.screenWidthDp >= 600 && resources.configuration.orientation == 2)
        terminalHeightRatio = WorkspacePanelSizing.heightPreference(layoutPrefs.getFloat("terminal_height_${if (wide) "wide" else "phone"}", 0f))
        terminalSplitRatio = WorkspacePanelSizing.split(layoutPrefs.getFloat("terminal_split_${if (wide) "wide" else "phone"}", 0.5f))
        buildWorkspace()
        refreshExplorer()
        val restoredPath = savedInstanceState?.getString(STATE_ACTIVE_FILE)
        if (restoredPath != null) {
            openFile(File(restoredPath))
            savedInstanceState.getString(STATE_BUFFER)?.let { buffer ->
                editor.setText(buffer)
                savedText = savedInstanceState.getString(STATE_SAVED_TEXT).orEmpty()
                updateStatus()
                refreshTabs()
            }
        } else {
            intent.getStringExtra(EXTRA_FILE)?.let { path -> openFile(File(path)) }
        }
        renderWorkspace()
        refreshArtifacts()
        intent.getStringExtra(EXTRA_SEARCH_QUERY)?.takeIf { it.isNotBlank() }?.let { showProjectSearch(it) }
        if (activePanel == WorkspacePanel.CHANGES) refreshGitChanges()
        val voiceAction = intent.getStringExtra(EXTRA_VOICE_ACTION)
        val voiceText = intent.getStringExtra(EXTRA_VOICE_TEXT).orEmpty()
        intent.removeExtra(EXTRA_VOICE_ACTION)
        intent.removeExtra(EXTRA_VOICE_TEXT)
        if (savedInstanceState == null && !voiceAction.isNullOrBlank()) runVoiceIdeAction(voiceAction, voiceText)
    }

    private fun runVoiceIdeAction(action: String, spoken: String) {
        when (action) {
            "command_palette" -> showCommandPalette()
            "files" -> runEditorAction { showFilePicker() }
            "quick_open" -> runEditorAction { showQuickOpen() }
            "search" -> runEditorAction { showProjectSearch() }
            "find" -> runEditorAction { showFind() }
            "find_prefill" -> runEditorAction {
                val query = VoiceCommandRouter.argument(spoken, VoiceCommandRouter.Action.FIND_TEXT_IN_FILE).orEmpty()
                showFind(query)
            }
            "save" -> runEditorAction { saveCurrent() }
            "build" -> reviewVoiceTask("build")
            "test" -> reviewVoiceTask("test")
            "changes" -> showPanel(WorkspacePanel.CHANGES)
            "tasks" -> showPanel(WorkspacePanel.TASKS)
            "preview" -> { showPanel(WorkspacePanel.PREVIEW); loadPreview() }
            "terminal" -> if (terminalDock.visibility != View.VISIBLE) toggleTerminalDock()
            "split" -> toggleSplitWorkspace()
            "preview_panel" -> showPanel(WorkspacePanel.PREVIEW)
            "review_terminal" -> reviewSecondaryVoiceAction("terminal")
            "review_split" -> reviewSecondaryVoiceAction("split")
            "review_close_tab" -> reviewSecondaryVoiceAction("close_tab")
            "refresh_git" -> showPanel(WorkspacePanel.CHANGES)
            "open_file" -> openFileByVoice(spoken)
            "search_query" -> searchProjectByVoice(spoken)
            "find_query" -> findInFileByVoice(spoken)
            "android_device" -> { showPanel(WorkspacePanel.ANDROID); refreshAndroidDevices() }
            "android_logcat_stream" -> { showPanel(WorkspacePanel.ANDROID); startAndroidLogcatStream(deviceLogcatFilterInput?.text?.toString()?.trim().orEmpty()) }
            "android_logcat_stop" -> stopAndroidLogcatStream()
            "intelligence" -> showProjectIntelligence()
            "device_history" -> { showPanel(WorkspacePanel.ANDROID); showDeviceTestHistory() }
            "worktrees" -> { showPanel(WorkspacePanel.CHANGES); showAgentWorktrees() }
            "review_patch" -> { showPanel(WorkspacePanel.CHANGES); showRepairPatchInput() }
            "snapshots" -> { showPanel(WorkspacePanel.CHANGES); showProjectSnapshots() }
            "checkpoint" -> { showPanel(WorkspacePanel.CHANGES); showCheckpointDialog() }
            "branches" -> { showPanel(WorkspacePanel.CHANGES); showBranchDialog() }
            "pull_requests" -> { showPanel(WorkspacePanel.CHANGES); showPullRequests() }
            "conflicts" -> { showPanel(WorkspacePanel.CHANGES); showMergeConflicts() }
            "commit" -> { showPanel(WorkspacePanel.CHANGES); showCommitDialog() }
            "create_pr" -> { showPanel(WorkspacePanel.CHANGES); showCreatePullRequestDialog() }
            "diagnosis" -> { showPanel(WorkspacePanel.TASKS); copyLatestFailureDiagnosis() }
            "lockfile" -> showLockfileConsistencyCheck()
            "npm_audit" -> showNpmDependencyAudit()
            "go_checksums" -> showGoChecksumInventory()
            "close_tab" -> runEditorAction { closeActiveTab() }
            "next_tab" -> runEditorAction { cycleOpenTab(1) }
            "previous_tab" -> runEditorAction { cycleOpenTab(-1) }
            "new_file" -> runEditorAction { showNewFileDialog() }
        }
    }

    private fun voiceReviewCurrent(root: File): Boolean = runCatching {
        val boundary = env.rootfs.canonicalFile
        !isFinishing && !isDestroyed && root == projectRoot && root.isDirectory &&
            root.canonicalFile == root.absoluteFile &&
            (root == boundary || root.path.startsWith(boundary.path + File.separator))
    }.getOrDefault(false)

    private fun reviewSecondaryVoiceAction(action: String) {
        val root = projectRoot
        val file = activeFile
        val initialSplit = splitWorkspace
        val initialDock = terminalDock.visibility
        val (title, message) = when (action) {
            "terminal" -> {
                if (initialDock == View.VISIBLE) {
                    Toast.makeText(this, "Terminal dock is already open.", Toast.LENGTH_SHORT).show()
                    return
                }
                "Open terminal dock?" to "This may start a Linux shell in the current project if no running session is available."
            }
            "split" -> {
                if (!wide) {
                    Toast.makeText(this, "Split workspace requires a wide window.", Toast.LENGTH_SHORT).show()
                    return
                }
                "Change split workspace?" to "This will ${if (initialSplit) "disable" else "enable"} the saved split workspace layout."
            }
            "close_tab" -> {
                if (file == null) {
                    Toast.makeText(this, "No active editor tab to close.", Toast.LENGTH_SHORT).show()
                    return
                }
                "Close ${file.name}?" to "Close the current tab. Unsaved changes will still require a separate save or discard decision."
            }
            else -> return
        }
        AlertDialog.Builder(this).setTitle(title).setMessage("Project: ${root.name}\n\n$message")
            .setNegativeButton("Cancel", null).setPositiveButton("Confirm") { _, _ ->
                if (!voiceReviewCurrent(root) ||
                    action == "terminal" && terminalDock.visibility != initialDock ||
                    action == "split" && (splitWorkspace != initialSplit || !wide) ||
                    action == "close_tab" && activeFile != file) {
                    Toast.makeText(this, "Project changed. Review the voice action again.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                when (action) {
                    "terminal" -> toggleTerminalDock()
                    "split" -> toggleSplitWorkspace()
                    "close_tab" -> runEditorAction { closeActiveTab() }
                }
            }.show()
    }

    private fun reviewVoiceTask(task: String) {
        val root = projectRoot
        showPanel(WorkspacePanel.TASKS)
        AlertDialog.Builder(this).setTitle("Run project $task?")
            .setMessage("Project: ${root.name}\n\nThis executes the configured project task and may write build outputs. Review before running.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Run $task") { _, _ ->
                if (voiceReviewCurrent(root)) launchTask(task)
                else Toast.makeText(this, "Project changed. Review the voice action again.", Toast.LENGTH_LONG).show()
            }.show()
    }

    private fun openFileByVoice(spoken: String) {
        val query = VoiceCommandRouter.argument(spoken, VoiceCommandRouter.Action.OPEN_FILE_BY_NAME).orEmpty()
        if (query.isBlank()) {
            runEditorAction { showQuickOpen() }
            return
        }
        val matches = collectFiles(projectRoot, 5).filter { file ->
            file.isFile && (file.name.equals(query, true) ||
                file.relativeTo(projectRoot).path.equals(query, true))
        }.take(10)
        when (matches.size) {
            0 -> Toast.makeText(this, "No project file matched: $query", Toast.LENGTH_LONG).show()
            1 -> runEditorAction { openFile(matches.first()) }
            else -> AlertDialog.Builder(this).setTitle("Choose file")
                .setItems(matches.map { it.relativeTo(projectRoot).path }.toTypedArray()) { _, which ->
                    runEditorAction { openFile(matches[which]) }
                }.setNegativeButton("Cancel", null).show()
        }
    }

    private fun searchProjectByVoice(spoken: String) {
        val query = VoiceCommandRouter.argument(spoken, VoiceCommandRouter.Action.SEARCH_PROJECT_FOR)
        runEditorAction { showProjectSearch(query) }
    }

    private fun findInFileByVoice(spoken: String) {
        val query = VoiceCommandRouter.argument(spoken, VoiceCommandRouter.Action.FIND_TEXT_IN_FILE).orEmpty()
        if (query.isBlank()) {
            runEditorAction { showFind() }
            return
        }
        runEditorAction {
            val start = editor.text.toString().indexOf(query, editor.selectionStart.coerceAtLeast(0), true)
                .takeIf { it >= 0 } ?: editor.text.toString().indexOf(query, ignoreCase = true)
            if (start >= 0) {
                editor.requestFocus()
                editor.setSelection(start, start + query.length)
                Toast.makeText(this, "Found \"$query\"", Toast.LENGTH_SHORT).show()
            } else Toast.makeText(this, "No match for \"$query\"", Toast.LENGTH_SHORT).show()
        }
    }

    private fun label(text: String, size: Float = 13f, color: Int = 0xffdce6f2.toInt()) =
        TextView(this).apply { this.text = text; textSize = size; setTextColor(color) }

    private fun button(text: String, action: () -> Unit) = TextView(this).apply {
        this.text = text
        textSize = 12f
        setTextColor(0xffb9c9d9.toInt())
        gravity = android.view.Gravity.CENTER
        setPadding(dp(10), dp(4), dp(10), dp(4))
        minHeight = dp(36)
        minWidth = dp(42)
        isClickable = true
        isFocusable = true
        tooltipText = when (text) {
            "← Back", "Back" -> "Return to the ClydeVibe terminal."
            "⋮" -> "Open IDE navigation and workspace actions."
            "Editor" -> "Show the source editor."
            "Files", "Project files" -> "Browse files in this project."
            "Open" -> "Quick-open a project file."
            "Find" -> "Find text in the current file."
            "Search", "Search files" -> "Search across project files."
            "Save" -> "Save the current file."
            "Build" -> "Build this project and show output."
            "Test" -> "Run this project's tests and show output."
            "Changes" -> "Review Git changes and file diffs."
            "Tasks" -> "View task output or stop a running task."
            "Preview" -> "Open the project's browser preview."
            "Split" -> "Toggle the editor and side panel split."
            "Terminal" -> "Open the interactive terminal dock."
            "Refresh" -> "Refresh Git status and changed files."
            "Checkpoint" -> "Save a safe Git checkpoint."
            "Restore" -> "Restore a saved Git checkpoint."
            "Start server" -> "Start the preview command in this project."
            "Stop" -> "Stop the running project command."
            "Reload" -> "Reload the preview page."
            "Clear" -> "Clear the task output."
            else -> text
        }
        setOnClickListener { action() }
    }

    /** Compact, flat workspace action for DeX; avoids oversized raised Android buttons. */
    private fun actionItem(text: String, action: () -> Unit) = TextView(this).apply {
        this.text = text
        textSize = 12f
        setTextColor(0xffb9c9d9.toInt())
        gravity = android.view.Gravity.CENTER
        setPadding(dp(11), dp(4), dp(11), dp(4))
        minHeight = dp(36)
        minWidth = dp(42)
        isClickable = true
        isFocusable = true
        tooltipText = when (text) {
            "Agent" -> "Open the AI coding command center."
            "Editor" -> "Show the source editor."
            "Files" -> "Browse files in this project."
            "Open" -> "Quick-open a project file."
            "Find" -> "Find text in the current file."
            "Search" -> "Search across project files."
            "Save" -> "Save the current file."
            "Build" -> "Build this project and show output."
            "Test" -> "Run this project's tests and show output."
            "Changes" -> "Review Git changes and file diffs."
            "Tasks" -> "View task output or stop a running task."
            "Preview" -> "Open the project's browser preview."
            "Split" -> "Toggle the editor and side panel split."
            "Terminal" -> "Open the interactive CLI terminal."
            else -> text
        }
        setOnClickListener { action() }
    }

    private fun buildWorkspace() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xff0b1119.toInt())
        }
        // Keep app-level navigation pinned while the editor actions scroll independently.
        val navigation = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(3), dp(6), dp(3))
            setBackgroundColor(0xff101a26.toInt())
        }
        navigation.addView(button("← Back") {
            leaveIde()
        }.apply {
            contentDescription = "Back to terminal"
        })
        navigation.addView(label("CLYDEVIBE IDE", 14f, 0xff83cfff.toInt()).apply {
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(8), 0, dp(8), 0)
        }, LinearLayout.LayoutParams(0, dp(44), 1f))
        lateinit var ideMenuButton: TextView
        ideMenuButton = button("⋮") { showIdeMenu(ideMenuButton) }.apply {
            contentDescription = "IDE navigation and menu"
            textSize = 20f
        }
        navigation.addView(ideMenuButton)
        root.addView(navigation, LinearLayout.LayoutParams(-1, dp(48)))

        val toolbar = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setBackgroundColor(0xff0e1722.toInt())
        }
        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(2), dp(6), dp(2))
        }
        actions.addView(actionItem("Agent") {
            startActivity(Intent().setClassName(this, "dev.clydevibe.MainActivity")
                .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                .putExtra(EXTRA_OPEN_COMMAND_CENTER, true))
        })
        actions.addView(actionItem("Editor") { runEditorAction {} })
        actions.addView(actionItem("Files") {
            runEditorAction { if (wide) refreshExplorer() else showFilePicker() }
        })
        actions.addView(actionItem("New file") { runEditorAction { showNewFileDialog() } })
        actions.addView(actionItem("Open") { runEditorAction { showQuickOpen() } })
        actions.addView(actionItem("Find") { runEditorAction { showFind() } })
        actions.addView(actionItem("Search") { runEditorAction { showProjectSearch() } })
        actions.addView(actionItem("Analyze") { showProjectIntelligence() })
        actions.addView(actionItem("Worktrees") { showAgentWorktreeDialog() })
        actions.addView(actionItem("Manage") { showAgentWorktrees() })
        actions.addView(actionItem("Voice") { startVoiceDictation() })
        actions.addView(actionItem("Save") { runEditorAction { saveCurrent() } })
        actions.addView(actionItem("Map cursor") { runEditorAction { mapEditorCursorToOriginalSource() } })
        actions.addView(actionItem("Build") { launchTask("build") })
        actions.addView(actionItem("Test") { launchTask("test") })
        actions.addView(actionItem("Changes") { showPanel(WorkspacePanel.CHANGES) })
        actions.addView(actionItem("Tasks") { showPanel(WorkspacePanel.TASKS) })
        actions.addView(actionItem("Preview") { showPanel(WorkspacePanel.PREVIEW) })
        actions.addView(actionItem("Split") { toggleSplitWorkspace() })
        actions.addView(actionItem("Terminal") { toggleTerminalDock() })
        toolbar.addView(actions)
        root.addView(toolbar, LinearLayout.LayoutParams(-1, dp(42)))

        val body = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        explorer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xff101a26.toInt())
        }
        val explorerHeader = label("EXPLORER", 11f, 0xff83cfff.toInt()).apply {
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(12), dp(12), dp(8), dp(8))
        }
        val explorerScroll = ScrollView(this)
        explorerScroll.addView(explorer)
        val explorerPane = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xff101a26.toInt())
        }
        explorerPane.addView(explorerHeader)
        explorerPane.addView(explorerScroll, LinearLayout.LayoutParams(-1, 0, 1f))
        tabStrip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(0xff111c29.toInt())
        }
        editorColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val tabsScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(tabStrip)
        }
        editorColumn.addView(tabsScroll, LinearLayout.LayoutParams(-1, dp(42)))
        lineNumbers = label("1", 13f, 0xff66788c.toInt()).apply {
            typeface = Typeface.MONOSPACE
            gravity = android.view.Gravity.TOP or android.view.Gravity.END
            setPadding(dp(5), dp(12), dp(9), dp(24))
            setBackgroundColor(0xff101a26.toInt())
        }
        editor = EditText(this).apply {
            setTextColor(0xffe5edf7.toInt())
            setHintTextColor(0xff718096.toInt())
            setHint("Open a source file from the project explorer…")
            textSize = 13f
            typeface = Typeface.MONOSPACE
            setHorizontallyScrolling(true)
            gravity = android.view.Gravity.TOP or android.view.Gravity.START
            setPadding(dp(14), dp(12), dp(14), dp(24))
            setBackgroundColor(0xff0b1119.toInt())
            isSingleLine = false
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    updateStatus()
                    updateLineNumbers()
                    refreshTabs()
                    if (armedWorkflowRun != null && activeFile != null && s.toString() != savedText) {
                        disarmWorkflowRun("The editor changed; the armed run was cleared.")
                    }
                }
                override fun afterTextChanged(s: android.text.Editable?) { applySyntaxHighlighting(s) }
            })
        }
        val codeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        codeRow.addView(lineNumbers, LinearLayout.LayoutParams(dp(46), -1))
        codeRow.addView(editor, LinearLayout.LayoutParams(0, -1, 1f))
        editor.setOnScrollChangeListener { _, _, scrollY, _, _ -> lineNumbers.scrollTo(0, scrollY) }
        editorColumn.addView(codeRow, LinearLayout.LayoutParams(-1, 0, 1f))
        status = label("Ready", 11f, 0xff91a4b8.toInt()).apply {
            setPadding(dp(12), dp(7), dp(12), dp(7))
            setBackgroundColor(0xff142131.toInt())
        }
        editorColumn.addView(status)
        contentArea = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(0xff0b1119.toInt())
        }
        val workspaceSidebar = WorkspaceSidebar(this)
        workspaceSidebar.addSection("Explorer", "▤", "Project explorer", explorerPane)
        workspaceSidebar.addSection("Project", "⌘", "Project intelligence", sidebarActionPanel(
            "Project intelligence",
            "Detect the project stack, build systems, languages, and dependency manifests without changing project files.",
            "Analyze project",
        ) { showProjectIntelligence() })
        workspaceSidebar.addSection("Search", "⌕", "Search project", sidebarActionPanel(
            "Search workspace",
            "Find text across project files and open matching files in the editor.",
            "Search project",
        ) { showProjectSearch() })
        workspaceSidebar.addSection("Git", "⑂", "Source control", sidebarActionPanel(
            "Source control",
            "Review changed files, stage or unstage, commit, switch branches, and sync with a remote.",
            "Open Git changes",
        ) { showPanel(WorkspacePanel.CHANGES) })
        workspaceSidebar.addSection("Builds", "⚒", "Build and test", sidebarActionPanel(
            "Build and test",
            "Run project builds and tests, inspect live output, and stop long-running tasks.",
            "Open task manager",
        ) { showPanel(WorkspacePanel.TASKS) })
        workspaceSidebar.addSection("Android", "▣", "Android device testing", sidebarActionPanel(
            "Android device testing",
            "Pair or select a test device, install and launch an APK, and capture logcat plus screenshots.",
            "Open device workbench",
        ) { showPanel(WorkspacePanel.ANDROID) })
        workspaceSidebar.addSection("Preview", "◫", "Project preview", sidebarActionPanel(
            "Project preview",
            "Start a development server and inspect the project in the built-in browser.",
            "Open preview",
        ) { showPanel(WorkspacePanel.PREVIEW) })
        workspaceSidebar.addSection("Agents", "✧", "AI coding agents", sidebarActionPanel(
            "AI coding agents",
            "Return to the persistent OpenCode, Codex, Claude Code, Grok, Freebuff, and shell sessions.",
            "Open agent workspace",
        ) {
            startActivity(Intent().setClassName(this, "dev.clydevibe.MainActivity")
                .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                .putExtra(EXTRA_OPEN_COMMAND_CENTER, true))
        })
        workspaceSidebar.addSection("Terminal", "›_", "Interactive terminal", sidebarActionPanel(
            "Interactive terminal",
            "Return to the live Linux terminal. Existing CLI sessions remain available.",
            "Open terminal",
        ) { toggleTerminalDock() })
        if (wide) {
            workspaceSidebar.enablePanelResize(
                workspaceLayoutPreferences().getInt("sidebar_width_dp", 220),
                (resources.configuration.screenWidthDp * 0.38f).toInt().coerceAtLeast(160),
            ) { width -> workspaceLayoutPreferences().edit().putInt("sidebar_width_dp", width).apply() }
            workspaceSidebar.showSection("Explorer")
        } else workspaceSidebar.collapsePanel()
        body.addView(
            workspaceSidebar,
            LinearLayout.LayoutParams(if (wide) workspaceSidebar.expandedWidthPixels() else dp(40), -1),
        )
        body.addView(contentArea, LinearLayout.LayoutParams(0, -1, 1f))
        root.addView(body, LinearLayout.LayoutParams(-1, 0, 1f))

        terminalDock = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xff0d151f.toInt())
            visibility = View.GONE
        }
        val terminalGrip = View(this).apply {
            setBackgroundColor(0xff34485d.toInt())
            contentDescription = "Drag to resize terminal panel"
            var dragStartY = 0f
            var dragStartHeight = dp(if (wide) 280 else 220)
            setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> {
                        dragStartY = event.rawY
                        dragStartHeight = terminalDock.layoutParams.height
                        true
                    }
                    android.view.MotionEvent.ACTION_MOVE -> {
                        val available = root.height.coerceAtLeast(1)
                        val desired = (dragStartHeight + dragStartY - event.rawY).toInt()
                        val height = WorkspacePanelSizing.heightPixels(desired, available, dp(120))
                        terminalHeightRatio = WorkspacePanelSizing.heightPreference(height.toFloat() / available)
                        terminalDock.layoutParams = terminalDock.layoutParams.apply { this.height = height }
                        true
                    }
                    android.view.MotionEvent.ACTION_UP,
                    android.view.MotionEvent.ACTION_CANCEL -> {
                        saveWorkspaceLayout()
                        true
                    }
                    else -> false
                }
            }
        }
        terminalDock.addView(terminalGrip, LinearLayout.LayoutParams(-1, dp(6)))
        val terminalHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(dp(8), 0, dp(6), 0)
            setBackgroundColor(0xff142131.toInt())
            addView(label("TERMINAL", 10f, 0xff83cfff.toInt()).apply {
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(4), 0, dp(8), 0)
            })
            val sessionsScroll = HorizontalScrollView(this@ProjectIdeActivity).apply {
                isHorizontalScrollBarEnabled = false
                addView(LinearLayout(this@ProjectIdeActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    terminalSessionsRow = this
                })
            }
            addView(sessionsScroll, LinearLayout.LayoutParams(0, dp(42), 1f))
            addView(actionItem("New shell") { createDockShell() })
            addView(actionItem("Split") { openSplitTerminalPane() })
            addView(actionItem("Hide") { terminalDock.visibility = View.GONE })
        }
        terminalDock.addView(terminalHeader, LinearLayout.LayoutParams(-1, dp(42)))
        terminalPaneContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        primaryTerminalPane = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        terminalView = TerminalView(this).apply {
            callbacks = this@ProjectIdeActivity
            fontSizeSp = env.fontSizeSp
        }
        primaryTerminalPane.addView(terminalView, LinearLayout.LayoutParams(-1, 0, 1f))
        terminalExtraKeys = ExtraKeysView(this, terminalView).apply {
            visibility = if (showDockExtraKeys()) View.VISIBLE else View.GONE
        }
        primaryTerminalPane.addView(terminalExtraKeys, LinearLayout.LayoutParams(-1, -2))
        terminalPaneContainer.addView(primaryTerminalPane, LinearLayout.LayoutParams(-1, 0, 1f))
        terminalDock.addView(terminalPaneContainer, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(terminalDock, LinearLayout.LayoutParams(-1, dp(if (wide) 280 else 220)))
        root.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            val available = bottom - top
            if (available > 0 && available != oldBottom - oldTop) {
                val desired = if (terminalHeightRatio > 0f) (available * terminalHeightRatio).toInt()
                    else dp(if (wide) 280 else 220)
                val height = WorkspacePanelSizing.heightPixels(desired, available, dp(120))
                if (terminalDock.layoutParams.height != height) {
                    terminalDock.layoutParams = terminalDock.layoutParams.apply { this.height = height }
                }
            }
        }

        if (!wide) {
            val bottom = HorizontalScrollView(this)
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(button("Project files") { runEditorAction { showFilePicker() } })
            row.addView(button("Search files") { runEditorAction { showProjectSearch() } })
            bottom.addView(row)
            root.addView(bottom)
        }
        setContentView(root)
        renderWorkspace()
        if (!wide) refreshExplorer()
    }

    private fun renderWorkspace() {
        if (!::contentArea.isInitialized || !::editorColumn.isInitialized) return
        contentArea.removeAllViews()
        val hasPanel = activePanel != WorkspacePanel.EDITOR
        val showEditor = !hasPanel || (wide && splitWorkspace)
        if (showEditor) {
            contentArea.addView(editorColumn, LinearLayout.LayoutParams(0, -1, if (hasPanel) splitRatio else 1f))
        }
        if (hasPanel) {
            val panel = panelViews.getOrPut(activePanel) {
                when (activePanel) {
                    WorkspacePanel.CHANGES -> gitPanelView()
                    WorkspacePanel.TASKS -> taskPanelView()
                    WorkspacePanel.PREVIEW -> previewPanelView()
                    WorkspacePanel.ANDROID -> androidDevicePanelView()
                    WorkspacePanel.EDITOR -> editorColumn
                }
            }
            if (showEditor) {
                val divider = View(this).apply {
                    setBackgroundColor(0xff29384a.toInt())
                    contentDescription = "Resize editor and side panel"
                    setOnTouchListener { _, event ->
                        when (event.actionMasked) {
                            android.view.MotionEvent.ACTION_DOWN -> true
                            android.view.MotionEvent.ACTION_MOVE -> {
                                val location = IntArray(2)
                                contentArea.getLocationOnScreen(location)
                                splitRatio = ((event.rawX - location[0]) / contentArea.width.coerceAtLeast(1))
                                    .coerceIn(0.25f, 0.75f)
                                (contentArea.getChildAt(0).layoutParams as? LinearLayout.LayoutParams)?.weight = splitRatio
                                (contentArea.getChildAt(2).layoutParams as? LinearLayout.LayoutParams)?.weight = 1f - splitRatio
                                contentArea.requestLayout()
                                true
                            }
                            android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                                saveWorkspaceLayout()
                                true
                            }
                            else -> true
                        }
                    }
                }
                contentArea.addView(divider, LinearLayout.LayoutParams(dp(8), -1))
                contentArea.addView(panel, LinearLayout.LayoutParams(0, -1, 1f - splitRatio))
            } else {
                contentArea.addView(panel, LinearLayout.LayoutParams(-1, -1))
            }
        }
    }

    private fun showPanel(panel: WorkspacePanel) {
        switchPanel(panel)
    }

    private fun workspaceLayoutPreferences() =
        getSharedPreferences("workspace_layouts_${projectRoot.absolutePath.hashCode()}", MODE_PRIVATE)

    private fun saveWorkspaceLayout() {
        if (!::projectRoot.isInitialized) return
        workspaceLayoutPreferences().edit()
            .putBoolean("split", splitWorkspace)
            .putFloat("split_ratio", WorkspacePanelSizing.split(splitRatio))
            .putFloat("terminal_height_${if (wide) "wide" else "phone"}", terminalHeightRatio)
            .putFloat("terminal_split_${if (wide) "wide" else "phone"}", terminalSplitRatio)
            .putString("panel", activePanel.name)
            .apply()
    }

    private fun switchPanel(panel: WorkspacePanel) {
        activePanel = panel
        saveWorkspaceLayout()
        renderWorkspace()
        when (panel) {
            WorkspacePanel.CHANGES -> refreshGitChanges()
            WorkspacePanel.PREVIEW -> previewWebView?.requestFocus()
            WorkspacePanel.ANDROID -> refreshAndroidDevices()
            else -> Unit
        }
    }

    private fun toggleSplitWorkspace() {
        if (!wide) {
            Toast.makeText(this, "Split workspace is available in DeX and wide windows.", Toast.LENGTH_SHORT).show()
            return
        }
        splitWorkspace = !splitWorkspace
        if (activePanel == WorkspacePanel.EDITOR && splitWorkspace) activePanel = WorkspacePanel.PREVIEW
        saveWorkspaceLayout()
        renderWorkspace()
        if (activePanel == WorkspacePanel.CHANGES) refreshGitChanges()
    }

    private fun androidDevicePanelView(): View {
        val root = panelSurface()
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            addView(label("Android device testing", 16f, 0xff83cfff.toInt()), LinearLayout.LayoutParams(0, -2, 1f))
            addView(actionItem("SDK check") { checkAndroidProjectTools() })
            addView(actionItem("Refresh") { refreshAndroidDevices() })
            addView(actionItem("Terminal") { toggleTerminalDock() })
        }
        root.addView(header, LinearLayout.LayoutParams(-1, dp(44)))

        val fields = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun addField(caption: String, field: EditText) {
            val row = LinearLayout(this@ProjectIdeActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                addView(label(caption, 11f, 0xff91a4b8.toInt()), LinearLayout.LayoutParams(dp(104), dp(40)))
                addView(field, LinearLayout.LayoutParams(0, dp(40), 1f))
            }
            fields.addView(row, LinearLayout.LayoutParams(-1, dp(42)))
        }
        val address = deviceInput("Wireless address host:port")
        val pairing = deviceInput("Six-digit pairing code").apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
        }
        val serial = deviceInput("Exact serial from adb devices")
        val apk = deviceInput("APK path relative to project, e.g. dist/app-debug.apk")
        val appId = deviceInput("Application ID, e.g. com.example.app")
        val logcatFilter = deviceInput("Tag:Priority, e.g. ClydeVibe:D or *:E")
        deviceAppIdInput = appId
        deviceLogcatFilterInput = logcatFilter
        val logcatDuration = deviceInput("Live capture duration in seconds (5-120)").apply { setText("30"); inputType = android.text.InputType.TYPE_CLASS_NUMBER }
        addField("Address", address)
        addField("Pairing code", pairing)
        addField("Device serial", serial)
        addField("APK path", apk)
        addField("Application ID", appId)
        addField("Log filter", logcatFilter)
        addField("Live seconds", logcatDuration)
        root.addView(fields, LinearLayout.LayoutParams(-1, -2))

        fun actionRow(vararg actions: Pair<String, () -> Unit>) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            actions.forEach { (title, action) -> row.addView(actionItem(title, action)) }
            root.addView(HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                addView(row)
            }, LinearLayout.LayoutParams(-1, dp(38)))
        }
        actionRow(
            "Devices" to { runAndroidDeviceCommand("devices") },
            "Pair" to { runAndroidDeviceCommand("pair", address.text.toString().trim(), pairing.text.toString().trim()) },
            "Connect" to { runAndroidDeviceCommand("connect", address.text.toString().trim()) },
            "Select" to { runAndroidDeviceCommand("select", serial.text.toString().trim()) },
            "Current" to { runAndroidDeviceCommand("current") },
            "Device info" to { runAndroidDeviceCommand("info") },
            "Disconnect" to { runAndroidDeviceCommand("disconnect") },
        )
        actionRow(
            "Install APK" to { reviewAndroidInstall(apk.text.toString().trim(), serial.text.toString().trim()) },
            "Install → launch → screenshot" to { reviewAndroidSmoke(apk.text.toString().trim(), appId.text.toString().trim(), serial.text.toString().trim()) },
            "Launch" to { runAndroidDeviceCommand("launch", appId.text.toString().trim()) },
            "Instrumentation tests" to {
                val pinned = serial.text.toString().trim()
                val input = EditText(this).apply {
                    hint = "Installed test package/runner"
                    setSingleLine(true)
                    isSaveEnabled = false
                }
                val dialog = AlertDialog.Builder(this).setTitle("Run Android instrumentation")
                    .setMessage("Enter the installed instrumentation component. Tests can modify app data on the selected device.")
                    .setView(input).setNegativeButton("Cancel", null).setPositiveButton("Review", null).create()
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val component = input.text.toString().trim()
                        val valid = component.length <= 255 && component.matches(
                            Regex("[A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z][A-Za-z0-9_]*)+/[A-Za-z._][A-Za-z0-9._]*"))
                        if (!valid || pinned.startsWith("-") || !pinned.matches(Regex("[A-Za-z0-9._:-]{1,128}"))) {
                            input.error = "Enter a valid component and select an exact device serial."
                        } else {
                            dialog.dismiss()
                            AlertDialog.Builder(this).setTitle("Confirm instrumentation")
                                .setMessage("Run $component on $pinned? Tests may change device app data. The command times out after five minutes.")
                                .setNegativeButton("Cancel", null).setPositiveButton("Run tests") { _, _ ->
                                    runAndroidDeviceCommand("instrument", pinned, component)
                                }.show()
                        }
                    }
                }
                dialog.show()
            },
            "Instrumentation history" to { runAndroidDeviceCommand("instrument-history") },
            "App status" to {
                val pinned = serial.text.toString().trim()
                val packageName = appId.text.toString().trim()
                if (!pinned.matches(Regex("[A-Za-z0-9._:-]{1,128}")) || pinned.startsWith("-") ||
                    packageName.length > 255 || !packageName.matches(Regex("[A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z][A-Za-z0-9_]*)+"))) {
                    Toast.makeText(this, "Enter an exact device serial and application ID first.", Toast.LENGTH_LONG).show()
                } else AlertDialog.Builder(this).setTitle("Review app status query")
                    .setMessage("Read installation and primary-process presence for $packageName on $pinned (Android user 0)? No launch or logcat will run.")
                    .setNegativeButton("Cancel", null).setPositiveButton("Query") { _, _ ->
                        runAndroidDeviceCommand("app-status", pinned, packageName)
                    }.show()
            },
            "Logcat" to { runAndroidDeviceCommand("logcat") },
            "Filtered logcat" to {
                runAndroidDeviceCommand("logcat", logcatFilter.text.toString().trim())
            },
            "Live logcat" to {
                runAndroidDeviceCommand("live-logcat", logcatDuration.text.toString().trim(), logcatFilter.text.toString().trim())
            },
            "Stream" to { startAndroidLogcatStream(logcatFilter.text.toString().trim()) },
            "Stop stream" to { stopAndroidLogcatStream() },
            "Screenshot" to { runAndroidDeviceCommand("screenshot") },
            "Capture" to { runAndroidDeviceCommand("capture", "ide-test") },
            "History" to { showDeviceTestHistory() },
        )

        val outputView = outputText(
            "Connect with Android Wireless Debugging or another authorized ADB transport. " +
                "List devices, then explicitly select one before installing or launching an app. " +
                "Captures are saved under .clydevibe/device-tests/ in this project."
        )
        deviceOutput = outputView
        val outputScroll = ScrollView(this).apply {
            isFillViewport = true
            addView(outputView)
        }
        root.addView(outputScroll, LinearLayout.LayoutParams(-1, 0, 1f))
        return root
    }

    private fun deviceInput(hintText: String) = EditText(this).apply {
        hint = hintText
        isSingleLine = true
        textSize = 12f
        setTextColor(0xffdce6f2.toInt())
        setHintTextColor(0xff71849a.toInt())
        setPadding(dp(8), dp(4), dp(8), dp(4))
        minHeight = dp(38)
    }

    private fun reviewAndroidInstall(apkPath: String, selectedSerial: String) {
        if (!selectedSerial.matches(Regex("[A-Za-z0-9._:-]{1,128}")) || apkPath.isBlank()) {
            Toast.makeText(this, "Enter an APK path and explicitly select its device serial first.", Toast.LENGTH_LONG).show()
            return
        }
        val root = projectRoot
        val source = if (apkPath.startsWith("/")) File(env.rootfs, apkPath.trimStart('/')) else File(root, apkPath)
        val progress = AlertDialog.Builder(this).setTitle("Review Android install")
            .setMessage("Inspecting APK identity and SHA-256…").setNegativeButton("Cancel", null).show()
        Thread {
            val inspected = runCatching { ApkReleaseLab.inspect(root, source, packageManager) }
            runOnUiThread {
                if (isFinishing || isDestroyed || !progress.isShowing) return@runOnUiThread
                progress.dismiss()
                val item = inspected.getOrNull()
                if (item == null) {
                    Toast.makeText(this, "APK identity or SHA-256 is unavailable. No install was started.", Toast.LENGTH_LONG).show()
                    return@runOnUiThread
                }
                AlertDialog.Builder(this).setTitle("Install reviewed APK?")
                    .setMessage("Device: $selectedSerial\nAPK: ${item.relativePath}\nPackage: ${item.packageName ?: "unavailable"}\n" +
                        "SHA-256: ${item.fingerprint.sha256}\n\n" +
                        "Copies the exact reviewed APK to a temporary file, rechecks SHA-256, and runs adb install -r on the selected device. " +
                        "No launch, screenshot or logcat is performed. The command exit is recorded in Release Lab history as automated install-command evidence; " +
                        "it does not prove app launch, UI behavior, hardware acceptance, signing trust or release approval.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Install reviewed APK") { _, _ ->
                        runAndroidDeviceCommand("install-reviewed", item.relativePath, selectedSerial, item.fingerprint.sha256,
                            captureInstall = ReleaseLabHistory.fromMetadata(item, System.currentTimeMillis()))
                    }.show()
            }
        }.start()
    }

    private fun reviewAndroidSmoke(apkPath: String, requestedAppId: String, selectedSerial: String) {
        if (!selectedSerial.matches(Regex("[A-Za-z0-9._:-]{1,128}")) || apkPath.isBlank()) {
            Toast.makeText(this, "Enter an APK path and explicitly select its device serial first.", Toast.LENGTH_LONG).show()
            return
        }
        val root = projectRoot
        val source = if (apkPath.startsWith("/")) File(env.rootfs, apkPath.trimStart('/')) else File(root, apkPath)
        val progress = AlertDialog.Builder(this).setTitle("Review Android smoke test")
            .setMessage("Inspecting APK identity and SHA-256…").setNegativeButton("Cancel", null).show()
        Thread {
            val inspected = runCatching { ApkReleaseLab.inspect(root, source, packageManager) }
            runOnUiThread {
                if (isFinishing || isDestroyed || !progress.isShowing) return@runOnUiThread
                progress.dismiss()
                val item = inspected.getOrNull()
                val pkg = item?.packageName
                if (item == null || pkg.isNullOrBlank() ||
                    (requestedAppId.isNotBlank() && requestedAppId != pkg)) {
                    Toast.makeText(this, "APK identity unavailable or does not match the entered application ID.", Toast.LENGTH_LONG).show()
                    return@runOnUiThread
                }
                AlertDialog.Builder(this).setTitle("Install, launch and capture?")
                    .setMessage("Device: $selectedSerial\nAPK: ${item.relativePath}\nPackage: $pkg\n" +
                        "SHA-256: ${item.fingerprint.sha256}\n\n" +
                        "Installs the exact reviewed APK on the selected device, requests its launcher, and captures the screen. " +
                        "Existing app installation may be updated. After success, a bounded logcat snapshot is saved separately; it is not diagnosis, UI acceptance, or release approval. " +
                        "Review the screenshot manually; this is not a release approval.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Run smoke test") { _, _ ->
                        runAndroidDeviceCommand("smoke", item.relativePath, pkg, selectedSerial, item.fingerprint.sha256,
                            captureSmoke = ReleaseLabHistory.fromMetadata(item, System.currentTimeMillis()))
                    }.show()
            }
        }.start()
    }

    private fun checkAndroidProjectTools() {
        if (!::deviceRunner.isInitialized) return
        if (deviceLogcatStreaming) stopAndroidLogcatStream()
        val actionEpoch = ++deviceActionEpoch
        deviceOutput?.text = "Checking project and configured Android SDK…"
        val output = StringBuilder()
        deviceRunner.run("clydevibe-android preflight .", object : ProjectCommandRunner.Listener {
            override fun onOutput(text: String) {
                if (output.length < 16000) output.append(text.take(16000 - output.length))
                if (actionEpoch == deviceActionEpoch && !isFinishing && !isDestroyed) deviceOutput?.text = output.toString()
            }
            override fun onFinished(exitCode: Int?, error: String?) {
                if (actionEpoch != deviceActionEpoch || isFinishing || isDestroyed) return
                deviceOutput?.text = output.toString() + "\n" +
                    (error ?: if (exitCode == 0) "Baseline components present." else "Preflight incomplete.")
            }
        })
    }

    private fun refreshAndroidDevices() {
        runAndroidDeviceCommand("devices")
    }

    private fun startAndroidLogcatStream(filter: String) {
        if (!::deviceRunner.isInitialized) return
        if (deviceLogcatStreaming) stopAndroidLogcatStream()
        val arguments = listOf("clydevibe-android", "device", "stream-logcat") +
            if (filter.isBlank()) emptyList() else listOf(filter)
        val command = "exec " + arguments.joinToString(" ") { shellQuote(it) }
        val output = StringBuilder()
        deviceLogcatStreaming = true
        deviceActionEpoch++
        deviceOutput?.text = "Starting continuous logcat stream… Use Stop stream to end it."
        deviceRunner.run(command, object : ProjectCommandRunner.Listener {
            override fun onOutput(text: String) {
                output.append(text)
                if (output.length > 48000) output.delete(0, output.length - 48000)
                deviceOutput?.text = output.toString()
                deviceOutput?.post { (deviceOutput?.parent as? ScrollView)?.fullScroll(View.FOCUS_DOWN) }
            }

            override fun onFinished(exitCode: Int?, error: String?) {
                deviceLogcatStreaming = false
                if (!error.isNullOrBlank()) output.append("\n").append(error)
                output.append("\n[logcat stream ended · exit code: ").append(exitCode ?: "unknown").append("]")
                deviceOutput?.text = output.toString().takeLast(50000)
            }
        })
    }

    private fun stopAndroidLogcatStream() {
        if (!deviceLogcatStreaming) {
            Toast.makeText(this, "No live logcat stream is running.", Toast.LENGTH_SHORT).show()
            return
        }
        deviceLogcatStreaming = false
        deviceRunner.stop()
        deviceOutput?.append("\n[logcat stream stopped by user]")
    }

    private fun runAndroidDeviceCommand(
        action: String,
        vararg arguments: String,
        captureSmoke: ReleaseLabHistory.Record? = null,
        captureInstall: ReleaseLabHistory.Record? = null,
    ) {
        if (!::deviceRunner.isInitialized) return
        if (deviceLogcatStreaming) {
            deviceLogcatStreaming = false
            deviceOutput?.append("\n[logcat stream stopped by another device action]")
        }
        val actionEpoch = ++deviceActionEpoch
        val command = (listOf("clydevibe-android", "device", action) + arguments)
            .joinToString(" ") { shellQuote(it) }
        val output = StringBuilder()
        deviceOutput?.text = "Running: clydevibe-android device " + action + "…"
        deviceRunner.run(command, object : ProjectCommandRunner.Listener {
            override fun onOutput(text: String) {
                if (output.length < 48000) output.append(text.take(48000 - output.length))
                deviceOutput?.text = output.toString()
            }

            override fun onFinished(exitCode: Int?, error: String?) {
                if (action == "instrument" && actionEpoch == deviceActionEpoch && arguments.size == 2) {
                    WorkflowReviewTrigger.instrumentationEvent(output.toString(), exitCode, error)?.let { outcome ->
                        recordWorkflowTaskEvent("instrumentation", outcome, null, standalone = true)
                    }
                }
                if (!error.isNullOrBlank()) output.append("\n").append(error)
                val captured = when (action) {
                    "smoke" -> captureSmoke?.let {
                        runCatching { ReleaseLabHistory.automatedSmokeResult(it, exitCode, error, System.currentTimeMillis()) }.getOrNull()
                    }
                    "install-reviewed" -> captureInstall?.let {
                        runCatching { ReleaseLabHistory.automatedInstallResult(it, exitCode, error, System.currentTimeMillis()) }.getOrNull()
                    }
                    else -> null
                }
                if (captured != null && saveReleaseHistory(captured)) {
                    output.append("\n[Release Lab: recorded automated ")
                        .append(if (action == "smoke") "smoke" else "install")
                        .append(" command result: ")
                        .append(captured.outcome?.label ?: "unknown").append("]")
                }
                if (action == "smoke" && captureSmoke != null && exitCode == 0 && error == null) {
                    recordSmokeScreenshotContent(captureSmoke, exitCode, output.toString(), actionEpoch)
                }
                output.append("\n[exit code: ").append(exitCode ?: "unknown").append("]")
                deviceOutput?.text = output.toString().take(50000)
                if (exitCode == 0 && action in setOf("screenshot", "capture", "smoke")) {
                    val path = Regex("""(?:Screenshot saved:|Screenshot:)\s*(/[^\r\n]+\.png)""")
                        .find(output.toString())?.groupValues?.get(1)?.trim()
                    if (!path.isNullOrBlank()) showDeviceScreenshot(path)
                }
            }
        })
    }

    /** Screenshot parsing and bounded PNG inspection run off the UI thread. */
    private fun recordSmokeScreenshotContent(
        reviewed: ReleaseLabHistory.Record,
        exitCode: Int?,
        commandOutput: String,
        actionEpoch: Long,
    ) {
        Thread {
            val lines = commandOutput.lineSequence().map { it.removeSuffix("\r") }.toList()
            val capture = resolveDeviceTestsCapture(lines, "Screenshot saved: ", DeviceTestHistory.MAX_CAPTURE_SCREENSHOT_BYTES)
            val reportCapture = resolveDeviceTestsCapture(lines, "Smoke report: ", SmokeReportEvidence.MAX_REPORT_BYTES)
            if (capture != null) {
                val verified = ScreenshotContentVerifier.verify(capture.file)
                val result = capture.relativeProjectPath?.let {
                    runCatching {
                        ReleaseLabHistory.automatedSmokeScreenshotResult(
                            reviewed, exitCode, commandOutput, capture.reportedLinuxPath, it, verified,
                            System.currentTimeMillis(),
                        )
                    }.getOrNull()
                }
                if (result != null) runOnUiThread {
                    if (saveReleaseHistory(result) && actionEpoch == deviceActionEpoch && !isFinishing && !isDestroyed) {
                        deviceOutput?.append("\n[Release Lab: recorded smoke screenshot content: ${result.outcome?.label}]")
                    }
                }
            }
            val evaluation = SmokeReportEvidence.evaluate(
                reviewed.digest, commandOutput, reportCapture?.file, capture?.file, reportCapture?.relativeProjectPath,
            )
            val reportResult = runCatching {
                ReleaseLabHistory.automatedSmokeReportResult(reviewed, exitCode, evaluation, System.currentTimeMillis())
            }.getOrNull()
            if (reportResult != null) runOnUiThread {
                if (saveReleaseHistory(reportResult) && actionEpoch == deviceActionEpoch && !isFinishing && !isDestroyed) {
                    deviceOutput?.append("\n[Release Lab: recorded smoke report file: ${reportResult.outcome?.label}]")
                }
            }
            val logcatCapture = resolveDeviceTestsCapture(lines, "Smoke logcat: ", SmokeLogcatEvidence.MAX_LOGCAT_BYTES)
            val logcatEvaluation = SmokeLogcatEvidence.evaluate(
                commandOutput, logcatCapture?.file, logcatCapture?.relativeProjectPath,
            )
            if (logcatEvaluation != null) runOnUiThread {
                if (actionEpoch == deviceActionEpoch && !isFinishing && !isDestroyed) {
                    deviceOutput?.append(
                        if (logcatEvaluation.verified)
                            "\n[Smoke: bounded logcat snapshot verified; not diagnosis or hardware acceptance]"
                        else
                            "\n[Smoke: bounded logcat snapshot was not verified; not diagnosis or hardware acceptance]",
                    )
                }
            }
        }.start()
    }

    private data class ResolvedDeviceTestCapture(val reportedLinuxPath: String, val file: File, val relativeProjectPath: String?)

    private fun resolveDeviceTestsCapture(lines: List<String>, prefix: String, maxBytes: Long): ResolvedDeviceTestCapture? {
        val reportedPath = lines.filter { it.startsWith(prefix) }.singleOrNull()
            ?.removePrefix(prefix)?.takeIf { it.startsWith("/") } ?: return null
        val projectPrefix = runCatching {
            "/${projectRoot.relativeTo(env.rootfs).invariantSeparatorsPath}/.clydevibe/device-tests/"
        }.getOrNull() ?: return null
        val relative = reportedPath.removePrefix("/")
        if (!reportedPath.startsWith(projectPrefix) || reportedPath.length > 4096 || reportedPath.any { it.isISOControl() } ||
            '\\' in reportedPath || relative.split('/').any { it.isEmpty() || it == "." || it == ".." }
        ) return null
        val candidate = File(env.rootfs, relative).absoluteFile
        if (!DeviceTestHistory.isSafeCaptureFile(env.rootfs, projectRoot, candidate, maxBytes)) return null
        val confined = runCatching { candidate.canonicalFile }.getOrNull()?.takeIf { it == candidate } ?: return null
        val relativeProject = runCatching { confined.relativeTo(projectRoot.canonicalFile).invariantSeparatorsPath }.getOrNull()
        return ResolvedDeviceTestCapture(reportedPath, confined, relativeProject)
    }

    private fun showDeviceTestHistory() {
        val result = DeviceTestHistory.load(env.rootfs, projectRoot)
        result.warning?.let { Toast.makeText(this, it, Toast.LENGTH_LONG).show() }
        if (result.captures.isEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("Device test history")
                .setMessage(result.warning ?: "No device test captures are available for this project yet.")
                .setPositiveButton("Close", null)
                .show()
            return
        }
        val captures = result.captures.asReversed()
        chooseDeviceCapture("Device test history", captures) { capture ->
            showDeviceCaptureDetails(capture, captures)
        }
    }

    private fun chooseDeviceCapture(
        title: String,
        captures: List<DeviceTestHistory.Capture>,
        onSelected: (DeviceTestHistory.Capture) -> Unit,
    ) {
        val search = EditText(this).apply {
            hint = "Filter by date, time or device serial"
            setSingleLine(true)
            textSize = 14f
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        val count = TextView(this).apply { setPadding(dp(12), dp(4), dp(12), dp(4)) }
        val list = android.widget.ListView(this)
        val adapter = android.widget.ArrayAdapter<String>(this, android.R.layout.simple_list_item_1)
        list.adapter = adapter
        var matches = captures
        fun refresh(query: String) {
            matches = DeviceTestHistory.search(captures, query)
            adapter.clear()
            adapter.addAll(matches.map { "${it.timestamp} · ${it.serial}" })
            count.text = if (matches.isEmpty()) "No matching captures" else "${matches.size} of ${captures.size} captures"
        }
        refresh("")
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                refresh(s.toString())
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(search)
            addView(count)
            addView(list, LinearLayout.LayoutParams(-1, minOf(dp(420), (resources.displayMetrics.heightPixels * 0.45f).toInt()).coerceAtLeast(dp(120))))
        }
        val dialog = AlertDialog.Builder(this).setTitle(title).setView(content)
            .setNegativeButton("Close", null).create()
        list.setOnItemClickListener { _, _, position, _ ->
            val selected = matches.getOrNull(position) ?: return@setOnItemClickListener
            dialog.dismiss()
            onSelected(selected)
        }
        dialog.show()
        dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
    }

    private fun showDeviceCaptureDetails(capture: DeviceTestHistory.Capture, captures: List<DeviceTestHistory.Capture>) {
        val others = captures.filter { it.screenshotFile != capture.screenshotFile }
        val actions = mutableListOf("View screenshot", "View saved log", "Verify screenshot content")
        if (others.isNotEmpty()) actions.add("Compare screenshots")
        AlertDialog.Builder(this)
            .setTitle("${capture.timestamp} · ${capture.serial}")
            .setItems(actions.toTypedArray()) { _, index ->
                when (index) {
                    0 -> showDeviceScreenshot(capture.screenshotFile)
                    1 -> showDeviceLogcat(capture.logFile)
                    2 -> verifyDeviceScreenshotContent(capture.screenshotFile)
                    3 -> chooseDeviceCapture("Choose comparison capture", others) { other ->
                        showDeviceCaptureComparison(capture, other)
                    }
                }
            }
            .setNegativeButton("Back") { _, _ ->
                chooseDeviceCapture("Device test history", captures) { showDeviceCaptureDetails(it, captures) }
            }
            .show()
    }

    private fun verifyDeviceScreenshotContent(screenshot: File) {
        if (!DeviceTestHistory.isSafeCaptureFile(env.rootfs, projectRoot, screenshot, DeviceTestHistory.MAX_CAPTURE_SCREENSHOT_BYTES)) {
            Toast.makeText(this, "Screenshot path is invalid or outside device history.", Toast.LENGTH_LONG).show()
            return
        }
        Toast.makeText(this, "Verifying screenshot content…", Toast.LENGTH_SHORT).show()
        Thread {
            val result = runCatching { ScreenshotContentVerifier.verify(screenshot) }.getOrElse { error ->
                ScreenshotContentVerifier.Result(
                    ScreenshotContentVerifier.Status.INVALID, null, null, null, null,
                    detail = "Verification failed: ${error.message ?: error.javaClass.simpleName}",
                )
            }
            val report = ScreenshotContentVerifier.format(result)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                val text = TextView(this).apply {
                    text = report
                    textSize = 12f
                    setTextColor(0xffdce6f2.toInt())
                    typeface = android.graphics.Typeface.MONOSPACE
                    setTextIsSelectable(true)
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                }
                AlertDialog.Builder(this)
                    .setTitle("Screenshot content verification")
                    .setView(ScrollView(this).apply { addView(text) })
                    .setPositiveButton("Close", null)
                    .setNeutralButton("Copy report") { _, _ ->
                        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("ClydeVibe screenshot verification", report))
                        Toast.makeText(this, "Verification report copied.", Toast.LENGTH_SHORT).show()
                    }
                    .show()
            }
        }.start()
    }

    private fun showDeviceCaptureComparison(first: DeviceTestHistory.Capture, second: DeviceTestHistory.Capture) {
        val root = env.rootfs
        val project = projectRoot
        // Comparison is read-only and only decodes bounded previews of project-confined captures.
        fun decode(capture: DeviceTestHistory.Capture): Bitmap? {
            val file = capture.screenshotFile
            if (!DeviceTestHistory.isSafeCaptureFile(root, project, file, DeviceTestHistory.MAX_CAPTURE_SCREENSHOT_BYTES)) return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / sample > 1024 || bounds.outHeight / sample > 1024) sample *= 2
            if (!DeviceTestHistory.isSafeCaptureFile(root, project, file, DeviceTestHistory.MAX_CAPTURE_SCREENSHOT_BYTES)) return null
            return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
        }
        Thread {
            val a = runCatching { decode(first) }.getOrNull()
            val b = runCatching { decode(second) }.getOrNull()
            runOnUiThread {
                if (isFinishing || isDestroyed || a == null || b == null) {
                    a?.recycle()
                    b?.recycle()
                    if (!isFinishing && !isDestroyed) Toast.makeText(this, "One or both screenshots are unavailable.", Toast.LENGTH_LONG).show()
                    return@runOnUiThread
                }
                val previews = LinearLayout(this).apply {
                    orientation = if (resources.configuration.screenWidthDp >= 600) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
                }
                fun preview(capture: DeviceTestHistory.Capture, bitmap: Bitmap, label: String): LinearLayout =
                    LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(dp(6), dp(4), dp(6), dp(4))
                        addView(TextView(this@ProjectIdeActivity).apply {
                            text = "$label · ${capture.timestamp}\n${capture.serial}"
                        })
                        addView(ImageView(this@ProjectIdeActivity).apply {
                            setImageBitmap(bitmap)
                            contentDescription = "$label screenshot"
                            scaleType = ImageView.ScaleType.FIT_CENTER
                            adjustViewBounds = true
                        }, LinearLayout.LayoutParams(-1, -2))
                    }
                if (previews.orientation == LinearLayout.HORIZONTAL) {
                    previews.addView(preview(first, a, "A"), LinearLayout.LayoutParams(0, -2, 1f))
                    previews.addView(preview(second, b, "B"), LinearLayout.LayoutParams(0, -2, 1f))
                } else {
                    previews.addView(preview(first, a, "A"), LinearLayout.LayoutParams(-1, -2))
                    previews.addView(preview(second, b, "B"), LinearLayout.LayoutParams(-1, -2))
                }
                val content = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    if (first.serial != second.serial) addView(TextView(this@ProjectIdeActivity).apply {
                        text = "Different test devices; differences may reflect device or display configuration."
                        setPadding(dp(12), dp(8), dp(12), dp(4))
                    })
                    addView(previews)
                }
                AlertDialog.Builder(this)
                    .setTitle("Compare saved screenshots")
                    .setView(ScrollView(this).apply { addView(content) })
                    .setPositiveButton("Close", null)
                    .show()
            }
        }.start()
    }

    private fun showDeviceLogcat(file: File) {
        if (!DeviceTestHistory.isSafeCaptureFile(env.rootfs, projectRoot, file, DeviceTestHistory.MAX_CAPTURE_LOG_BYTES)) {
            Toast.makeText(this, "Logcat file is invalid or outside device history.", Toast.LENGTH_LONG).show()
            return
        }
        val content = runCatching { file.readText(Charsets.UTF_8) }.getOrElse {
            Toast.makeText(this, "Could not read the selected logcat capture.", Toast.LENGTH_LONG).show()
            return
        }
        val text = TextView(this).apply {
            text = content
            textSize = 11f
            setTextColor(0xffdce6f2.toInt())
            setPadding(dp(12), dp(10), dp(12), dp(10))
            typeface = android.graphics.Typeface.MONOSPACE
            setTextIsSelectable(true)
        }
        AlertDialog.Builder(this)
            .setTitle(file.name)
            .setView(ScrollView(this).apply { addView(text) })
            .setPositiveButton("Close", null)
            .setNeutralButton("Crash clues") { _, _ -> showDeviceLogcatCrashClues(file) }
            .show()
    }

    private fun showDeviceLogcatCrashClues(file: File) {
        if (!DeviceTestHistory.isSafeCaptureFile(env.rootfs, projectRoot, file, DeviceTestHistory.MAX_CAPTURE_LOG_BYTES)) {
            Toast.makeText(this, "Logcat file is invalid or outside device history.", Toast.LENGTH_LONG).show()
            return
        }
        Toast.makeText(this, "Extracting crash clues…", Toast.LENGTH_SHORT).show()
        val packageFilter = deviceAppIdInput?.text?.toString()?.trim().orEmpty().ifEmpty { null }
        Thread {
            val content = runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
            val stillSafe = DeviceTestHistory.isSafeCaptureFile(env.rootfs, projectRoot, file, DeviceTestHistory.MAX_CAPTURE_LOG_BYTES)
            val result = when {
                !stillSafe -> AndroidLogcatClues.Result(false, detail = "Logcat file is invalid or outside device history.")
                content == null -> AndroidLogcatClues.Result(false, detail = "Could not read the selected logcat capture.")
                else -> AndroidLogcatClues.extract(content, packageFilter)
            }
            val report = AndroidLogcatClues.format(result)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                val text = TextView(this).apply {
                    text = report
                    textSize = 12f
                    setTextColor(0xffdce6f2.toInt())
                    typeface = android.graphics.Typeface.MONOSPACE
                    setTextIsSelectable(true)
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                }
                val dialog = AlertDialog.Builder(this)
                    .setTitle("Crash clues")
                    .setView(ScrollView(this).apply { addView(text) })
                    .setPositiveButton("Close", null)
                if (result.available && result.clues.isNotEmpty()) {
                    dialog.setNeutralButton("Clue context") { _, _ ->
                        chooseDeviceLogcatCrashClueContext(file, result.clues, packageFilter)
                    }
                }
                dialog.show()
            }
        }.start()
    }

    private fun chooseDeviceLogcatCrashClueContext(
        file: File,
        clues: List<AndroidLogcatClues.Clue>,
        packageFilter: String?,
    ) {
        if (isFinishing || isDestroyed) return
        val labels = clues.map { clue ->
            "L${clue.lineNumber} · ${clue.kind.label} · ${clue.excerpt}"
        }
        AlertDialog.Builder(this)
            .setTitle("Choose crash clue")
            .setItems(labels.toTypedArray()) { _, which ->
                val selected = clues[which]
                showDeviceLogcatCrashClueContext(file, selected.lineNumber, selected.kind, packageFilter)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showDeviceLogcatCrashClueContext(
        file: File,
        lineNumber: Int,
        kind: AndroidLogcatClues.Kind,
        packageFilter: String?,
    ) {
        if (isFinishing || isDestroyed) return
        if (!DeviceTestHistory.isSafeCaptureFile(env.rootfs, projectRoot, file, DeviceTestHistory.MAX_CAPTURE_LOG_BYTES)) {
            Toast.makeText(this, "Logcat file is invalid or outside device history.", Toast.LENGTH_LONG).show()
            return
        }
        Toast.makeText(this, "Loading clue context…", Toast.LENGTH_SHORT).show()
        Thread {
            val content = runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
            val stillSafe = DeviceTestHistory.isSafeCaptureFile(env.rootfs, projectRoot, file, DeviceTestHistory.MAX_CAPTURE_LOG_BYTES)
            val window = when {
                !stillSafe -> AndroidLogcatClues.WindowResult(false, detail = "Logcat file is invalid or outside device history.")
                content == null -> AndroidLogcatClues.WindowResult(false, detail = "Could not read the selected logcat capture.")
                else -> AndroidLogcatClues.lineWindow(content, lineNumber, kind, packageFilter)
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (!window.available) {
                    Toast.makeText(
                        this,
                        window.detail ?: "Crash clue context is unavailable.",
                        Toast.LENGTH_LONG,
                    ).show()
                    return@runOnUiThread
                }
                val text = TextView(this).apply {
                    text = window.text.orEmpty()
                    textSize = 11f
                    setTextColor(0xffdce6f2.toInt())
                    typeface = android.graphics.Typeface.MONOSPACE
                    setTextIsSelectable(true)
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                }
                AlertDialog.Builder(this)
                    .setTitle("Crash clue context")
                    .setView(ScrollView(this).apply { addView(text) })
                    .setPositiveButton("Close", null)
                    .show()
            }
        }.start()
    }

    private fun showDeviceScreenshot(linuxPath: String) {
        val screenshot = runCatching { File(env.rootfs, linuxPath.trimStart('/')).canonicalFile }.getOrNull()
        if (screenshot == null) {
            Toast.makeText(this, "Screenshot path is invalid or outside the current project.", Toast.LENGTH_LONG).show()
            return
        }
        showDeviceScreenshot(screenshot)
    }

    private fun showDeviceScreenshot(screenshot: File) {
        if (!DeviceTestHistory.isSafeCaptureFile(env.rootfs, projectRoot, screenshot, DeviceTestHistory.MAX_CAPTURE_SCREENSHOT_BYTES)) {
            Toast.makeText(this, "Screenshot path is invalid or outside device history.", Toast.LENGTH_LONG).show()
            return
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(screenshot.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            Toast.makeText(this, "Could not decode the device screenshot.", Toast.LENGTH_LONG).show()
            return
        }
        var sample = 1
        while (bounds.outWidth / sample > 2048 || bounds.outHeight / sample > 2048) sample *= 2
        val bitmap = BitmapFactory.decodeFile(screenshot.path, BitmapFactory.Options().apply { inSampleSize = sample })
        if (bitmap == null) {
            Toast.makeText(this, "Could not load the device screenshot.", Toast.LENGTH_LONG).show()
            return
        }
        val image = ScreenshotAnnotationView(this, bitmap)
        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
        }
        val drawToggle = actionItem("Draw") {
            image.drawingEnabled = !image.drawingEnabled
            Toast.makeText(this@ProjectIdeActivity,
                if (image.drawingEnabled) "Draw on the screenshot with touch or mouse." else "Screenshot drawing paused.",
                Toast.LENGTH_SHORT).show()
        }
        toolbar.addView(drawToggle)
        toolbar.addView(actionItem("Undo") { image.undoAnnotation() })
        toolbar.addView(actionItem("Clear") { image.clearAnnotations() })
        toolbar.addView(actionItem("Save copy") { saveAnnotatedScreenshot(screenshot, image) })
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(toolbar, LinearLayout.LayoutParams(-1, dp(40)))
            addView(ScrollView(this@ProjectIdeActivity).apply {
                addView(image, android.view.ViewGroup.LayoutParams(-1, -2))
            }, LinearLayout.LayoutParams(-1, 0, 1f))
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Device screenshot · annotate")
            .setView(content)
            .setPositiveButton("Close", null)
            .create()
        dialog.setOnDismissListener {
            image.clearAnnotations()
            bitmap.recycle()
        }
        dialog.show()
    }

    private fun saveAnnotatedScreenshot(original: File, image: ScreenshotAnnotationView) {
        val project = runCatching { projectRoot.canonicalFile }.getOrNull()
        val root = runCatching { env.rootfs.canonicalFile }.getOrNull()
        if (project == null || root == null || !project.path.startsWith(root.path + File.separator)) {
            Toast.makeText(this, "Project path is invalid.", Toast.LENGTH_LONG).show()
            return
        }
        val historyRoot = runCatching {
            File(project, ".clydevibe/device-tests").canonicalFile
        }.getOrNull() ?: return
        if (!historyRoot.path.startsWith(project.path + File.separator)) {
            Toast.makeText(this, "Screenshot history directory escapes the project.", Toast.LENGTH_LONG).show()
            return
        }
        val directory = runCatching { File(historyRoot, "annotations").canonicalFile }.getOrNull() ?: return
        if (!directory.path.startsWith(historyRoot.path + File.separator)) {
            Toast.makeText(this, "Annotation directory escapes the project history folder.", Toast.LENGTH_LONG).show()
            return
        }
        if (!directory.exists() && !directory.mkdirs()) {
            Toast.makeText(this, "Could not create the screenshot annotation folder.", Toast.LENGTH_LONG).show()
            return
        }
        val safeName = original.nameWithoutExtension.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80)
        val target = File(directory, safeName + "-annotated-" + System.currentTimeMillis() + ".png")
        val created = runCatching {
            target.canonicalPath.startsWith(directory.canonicalPath + File.separator) && target.createNewFile()
        }.getOrDefault(false)
        if (!created) {
            Toast.makeText(this, "Could not create a new annotation copy.", Toast.LENGTH_LONG).show()
            return
        }
        val annotated = runCatching { image.renderAnnotatedBitmap() }.getOrElse {
            target.delete()
            Toast.makeText(this, "Could not render screenshot annotations.", Toast.LENGTH_LONG).show()
            return
        }
        val saved = runCatching {
            target.outputStream().use { annotated.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }.getOrDefault(false)
        annotated.recycle()
        if (!saved) {
            target.delete()
            Toast.makeText(this, "Could not save the annotated screenshot.", Toast.LENGTH_LONG).show()
        } else {
            Toast.makeText(this, "Saved annotation copy: " + target.name, Toast.LENGTH_LONG).show()
        }
    }

    private fun gitPanelView(): View {
        val root = panelSurface()
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            addView(label("Git changes", 16f, 0xff83cfff.toInt()), LinearLayout.LayoutParams(0, -2, 1f))
            addView(actionItem("Branch") { showBranchDialog() })
            addView(actionItem("Refresh") { refreshGitChanges() })
            addView(actionItem("Checkpoint") { showCheckpointDialog() })
            addView(actionItem("Restore") { showRestoreCheckpointDialog() })
        }
        root.addView(header, LinearLayout.LayoutParams(-1, dp(44)))
        val gitActions = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(LinearLayout(this@ProjectIdeActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(actionItem("Stage all") { runGitAction("git add -A") })
                addView(actionItem("Unstage all") { runGitAction("git reset") })
                addView(actionItem("Commit") { showCommitDialog() })
                addView(actionItem("Pull") { runGitAction("git pull --ff-only") })
                addView(actionItem("Push") { runGitAction("git push") })
                addView(actionItem("PRs") { showPullRequests() })
                addView(actionItem("Checkout PR") { checkoutPullRequest() })
                addView(actionItem("Create PR") { showCreatePullRequestDialog() })
                addView(actionItem("Conflicts") { showMergeConflicts() })
                addView(actionItem("Review patch") { showRepairPatchInput() })
                addView(actionItem("Snapshot") { createProjectSnapshot() })
                addView(actionItem("Restore") { showProjectSnapshots() })
            })
        }
        root.addView(gitActions, LinearLayout.LayoutParams(-1, dp(38)))
        val branch = label("Checking working tree…", 12f, 0xffa9b8c9.toInt()).apply {
            setPadding(dp(10), dp(5), dp(10), dp(5))
        }
        root.addView(branch)
        val rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        gitStatusRows = rows
        val statusScroll = ScrollView(this).apply { addView(rows) }
        root.addView(statusScroll, LinearLayout.LayoutParams(-1, dp(156)))
        val diffTitle = label("Diff", 12f, 0xff83cfff.toInt()).apply {
            setPadding(dp(10), dp(7), dp(10), dp(4))
        }
        root.addView(diffTitle)
        gitDiffText = outputText("Select a changed file to inspect its diff.")
        val diffScroll = ScrollView(this).apply { addView(gitDiffText) }
        root.addView(diffScroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.tag = branch
        return root
    }

    private fun showAgentWorktrees() {
        val output = StringBuilder()
        worktreeRunner.run("git worktree list --porcelain", object : ProjectCommandRunner.Listener {
            override fun onOutput(text: String) { output.append(text) }
            override fun onFinished(exitCode: Int?, error: String?) {
                if (exitCode != 0) {
                    Toast.makeText(this@ProjectIdeActivity, error ?: "Could not list Git worktrees.", Toast.LENGTH_LONG).show()
                    return
                }
                val managedRoot = "/" + File(projectRoot.parentFile, ".clydevibe-worktrees")
                    .canonicalFile.relativeTo(env.rootfs.canonicalFile).path + "/"
                val worktrees = GitWorktreeParser.parse(output.toString())
                    .filter { it.path.startsWith(managedRoot) }
                if (worktrees.isEmpty()) {
                    AlertDialog.Builder(this@ProjectIdeActivity)
                        .setTitle("Agent worktrees")
                        .setMessage("No ClydeVibe-managed agent worktrees exist for this project yet.")
                        .setPositiveButton("Close", null)
                        .show()
                    return
                }
                val labels = worktrees.map { "${it.branch}  ·  ${it.path.substringAfterLast('/')}" }
                AlertDialog.Builder(this@ProjectIdeActivity)
                    .setTitle("Agent worktrees")
                    .setItems(labels.toTypedArray()) { _, which ->
                        showAgentWorktreeActions(worktrees[which])
                    }
                    .setNeutralButton("Compare branches") { _, _ ->
                        val branches = worktrees.map { it.branch }.filter(WorktreeOverlapReview::validBranch).distinct()
                        chooseOverlapBranches(branches)
                    }
                    .setNegativeButton("Close", null)
                    .show()
            }
        })
    }

    private fun chooseOverlapBranches(branches: List<String>) {
        if (branches.size < 2 || branches.size > 128) {
            Toast.makeText(this, "Two to 128 identifiable managed branches are required.", Toast.LENGTH_LONG).show()
            return
        }
        AlertDialog.Builder(this).setTitle("Compare committed changes · first branch")
            .setItems(branches.toTypedArray()) { _, index ->
                val left = branches[index]
                val others = branches.filter { it != left }
                AlertDialog.Builder(this).setTitle("Second branch")
                    .setItems(others.toTypedArray()) { _, second -> reviewBranchOverlap(left, others[second]) }
                    .setNegativeButton("Cancel", null).show()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun reviewBranchOverlap(left: String, right: String) {
        AlertDialog.Builder(this).setTitle("Review branch overlap")
            .setMessage("Compare committed paths in $left and $right against their merge bases with the current checkout? " +
                "Uncommitted and untracked files are excluded. This read-only check cannot predict merge conflicts.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Compare") { _, _ -> runBranchOverlapReview(left, right) }.show()
    }

    private fun runBranchOverlapReview(left: String, right: String) {
        var cancelled = false
        val progress = AlertDialog.Builder(this).setTitle("Comparing branches")
            .setMessage("Reading committed Git paths…").setCancelable(false)
            .setNegativeButton("Stop") { _, _ -> cancelled = true; gitRunner.stop() }.show()
        fun fail() {
            if (cancelled || isFinishing || isDestroyed) return
            progress.dismiss()
            Toast.makeText(this, "Comparison unavailable or changed. Check Git state and retry.", Toast.LENGTH_LONG).show()
        }
        fun read(command: String, limit: Int, done: (String) -> Unit) {
            gitRunner.run(command, object : ProjectCommandRunner.Listener {
                private val output = StringBuilder()
                private var stopped = false
                override fun onOutput(text: String) {
                    if (stopped || cancelled) return
                    if (output.length + text.length > limit) {
                        stopped = true
                        gitRunner.stop()
                        fail()
                    } else output.append(text)
                }
                override fun onFinished(exitCode: Int?, error: String?) {
                    if (stopped || cancelled || isFinishing || isDestroyed) return
                    if (exitCode != 0 || error != null) fail() else done(output.toString())
                }
            })
        }
        val inspect = WorktreeOverlapReview.inspect(left, right)
        read(inspect, 512) { raw ->
            val identity = WorktreeOverlapReview.identity(raw)
            if (identity == null) fail() else {
                read(WorktreeOverlapReview.pathsCommand(identity.leftBase, identity.left), WorktreeOverlapReview.MAX_OUTPUT) { l ->
                    val leftPaths = WorktreeOverlapReview.paths(l)
                    if (leftPaths == null) fail() else {
                        read(WorktreeOverlapReview.pathsCommand(identity.rightBase, identity.right), WorktreeOverlapReview.MAX_OUTPUT) { r ->
                            val rightPaths = WorktreeOverlapReview.paths(r)
                            val report = rightPaths?.let { WorktreeOverlapDetector.analyze(leftPaths, it) }
                            if (report == null) fail() else {
                                read(inspect, 512) { latest ->
                                    if (WorktreeOverlapReview.identity(latest) != identity) fail() else {
                                        progress.dismiss()
                                        val details = buildString {
                                            appendLine("$left · ${identity.left}")
                                            appendLine("Base: ${identity.leftBase}")
                                            appendLine("$right · ${identity.right}")
                                            appendLine("Base: ${identity.rightBase}")
                                            appendLine("Checkout HEAD: ${identity.head}")
                                            appendLine()
                                            appendLine("${leftPaths.size} and ${rightPaths.size} committed paths")
                                            appendLine("Recommendation: ${report.recommendation}")
                                            fun listPaths(label: String, paths: List<String>) {
                                                appendLine(label + " (" + paths.size + ")")
                                                paths.take(40).forEach { appendLine("• " + it.take(160)) }
                                                if (paths.size > 40) appendLine("… " + (paths.size - 40) + " more")
                                            }
                                            listPaths("Exact overlaps", report.exactOverlaps)
                                            listPaths("Shared top-level directories", report.sharedTopLevelDirectories)
                                            appendLine()
                                            listPaths(left, leftPaths)
                                            listPaths(right, rightPaths)
                                            appendLine()
                                            append(report.advisory)
                                            append("\nUncommitted changes and untracked files are excluded.")
                                        }
                                        AlertDialog.Builder(this@ProjectIdeActivity).setTitle("Branch overlap review")
                                            .setMessage(boundedText(details)).setPositiveButton("Close", null).show()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun showMergedAgentBranchCleanup() {
        val output = StringBuilder()
        var overflow = false
        gitRunner.run("git for-each-ref --merged=HEAD --format='%(refname)' refs/heads/clydevibe/",
            object : ProjectCommandRunner.Listener {
                override fun onOutput(text: String) {
                    if (output.length + text.length > 32768) overflow = true else if (!overflow) output.append(text)
                }
                override fun onFinished(exitCode: Int?, error: String?) {
                    val candidates = if (exitCode == 0 && error == null && !overflow)
                        ReviewedWorktreeMerge.cleanupCandidates(output.toString()) else null
                    if (candidates.isNullOrEmpty()) {
                        Toast.makeText(this@ProjectIdeActivity, "No bounded list of merged managed branches available.", Toast.LENGTH_LONG).show()
                        return
                    }
                    AlertDialog.Builder(this@ProjectIdeActivity).setTitle("Review merged agent branch cleanup")
                        .setItems(candidates.toTypedArray()) { _, index -> reviewMergedAgentBranchCleanup(candidates[index]) }
                        .setNegativeButton("Back") { _, _ -> showBranchDialog() }.show()
                }
            })
    }

    private fun reviewMergedAgentBranchCleanup(branch: String) {
        val output = StringBuilder()
        var overflow = false
        gitRunner.run(ReviewedWorktreeMerge.inspect(branch), object : ProjectCommandRunner.Listener {
            override fun onOutput(text: String) {
                if (output.length + text.length > 2048) overflow = true else if (!overflow) output.append(text)
            }
            override fun onFinished(exitCode: Int?, error: String?) {
                val identity = if (exitCode == 0 && error == null && !overflow)
                    ReviewedWorktreeMerge.parse(output.toString(), branch) else null
                if (identity == null) {
                    Toast.makeText(this@ProjectIdeActivity, "Clean checkout and distinct branch identity required.", Toast.LENGTH_LONG).show()
                    return
                }
                AlertDialog.Builder(this@ProjectIdeActivity).setTitle("Delete merged agent branch ref?")
                    .setMessage("Delete $branch at ${identity.source} only if it is still merged into ${identity.targetRef} at ${identity.target}, the checkout is clean, and no worktree uses that branch. Branch configuration is retained. Keep other Git clients idle.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Delete reviewed ref") { _, _ ->
                        gitRunner.run(ReviewedWorktreeMerge.cleanup(identity, branch), object : ProjectCommandRunner.Listener {
                            override fun onOutput(text: String) = Unit
                            override fun onFinished(exitCode: Int?, error: String?) {
                                Toast.makeText(this@ProjectIdeActivity, if (exitCode == 0 && error == null)
                                    "Reviewed merged branch ref deleted." else "Branch deletion not confirmed. Review Git state; remove linked worktree first.",
                                    Toast.LENGTH_LONG).show()
                                refreshGitChanges()
                            }
                        })
                    }.show()
            }
        })
    }

    private fun showAgentWorktreeActions(worktree: GitWorktree) {
        val actions = arrayOf("Start OpenCode", "Start Codex", "Start Claude Code", "Start Grok", "Start Freebuff",
            "Review branch diff", "Merge into current branch", "Remove clean worktree")
        AlertDialog.Builder(this).setTitle(worktree.branch).setItems(actions) { _, which ->
            when (which) {
                0, 1, 2, 3, 4 -> {
                    val kind = when (which) {
                        1 -> SessionKind.CODEX
                        2 -> SessionKind.CLAUDE
                        3 -> SessionKind.GROK
                        4 -> SessionKind.FREEBUFF
                        else -> SessionKind.OPENCODE
                    }
                    startActivity(SessionLaunchAuthority.authorize(
                        Intent().setClassName(this, "dev.clydevibe.MainActivity"), kind, worktree.path)
                        .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                    )
                }
                5 -> reviewAgentWorktree(worktree)
                6 -> confirmAgentWorktreeMerge(worktree)
                7 -> removeAgentWorktree(worktree)
            }
        }.setNegativeButton("Close", null).show()
    }

    private fun validManagedBranch(branch: String): Boolean =
        branch.startsWith("clydevibe/") &&
            branch.none { it.isWhitespace() || it == ';' || it == '\n' || it == '\r' }

    private fun reviewAgentWorktree(worktree: GitWorktree) {
        if (!validManagedBranch(worktree.branch)) {
            Toast.makeText(this, "This is not a recognized ClydeVibe worktree branch.", Toast.LENGTH_LONG).show()
            return
        }
        val output = StringBuilder()
        val command = "git diff --stat HEAD..." + shellQuote(worktree.branch) +
            " && printf '\\n--- Review diff (truncated) ---\\n' && git diff --no-ext-diff --unified=2 HEAD..." +
            shellQuote(worktree.branch)
        gitRunner.run(command, object : ProjectCommandRunner.Listener {
            override fun onOutput(text: String) {
                if (output.length < 24000) output.append(text.take(24000 - output.length))
            }
            override fun onFinished(exitCode: Int?, error: String?) {
                val report = output.toString().trim()
                val message = if (exitCode == 0) boundedText(report.ifBlank {
                    "No changes relative to the current checkout."
                }) else error ?: report.ifBlank { "Git could not generate the worktree diff." }
                AlertDialog.Builder(this@ProjectIdeActivity).setTitle("Review " + worktree.branch)
                    .setMessage(message).setPositiveButton("Close", null).show()
            }
        })
    }

    private fun confirmAgentWorktreeMerge(worktree: GitWorktree) {
        if (!validManagedBranch(worktree.branch)) {
            Toast.makeText(this, "This is not a recognized ClydeVibe worktree branch.", Toast.LENGTH_LONG).show()
            return
        }
        val status = StringBuilder()
        var overflow = false
        gitRunner.run(ReviewedWorktreeMerge.inspect(worktree.branch),
            object : ProjectCommandRunner.Listener {
                override fun onOutput(text: String) {
                    if (status.length + text.length > 2048) overflow = true else if (!overflow) status.append(text)
                }
                override fun onFinished(exitCode: Int?, error: String?) {
                    val identity = if (exitCode == 0 && error == null && !overflow)
                        ReviewedWorktreeMerge.parse(status.toString(), worktree.branch) else null
                    if (identity == null) {
                        Toast.makeText(this@ProjectIdeActivity, "Cannot verify a clean, distinct checkout and source commit. Review Git state first.", Toast.LENGTH_LONG).show()
                        return
                    }
                    val targetBranch = identity.targetRef.removePrefix("refs/heads/")
                    val summary = StringBuilder()
                    gitRunner.run(ReviewedWorktreeMerge.summary(identity),
                        object : ProjectCommandRunner.Listener {
                            override fun onOutput(text: String) { if (summary.length < 24000) summary.append(text.take(24000 - summary.length)) }
                            override fun onFinished(exitCode: Int?, diffError: String?) {
                                if (exitCode != 0 || diffError != null) {
                                    Toast.makeText(this@ProjectIdeActivity, diffError ?: "Could not inspect branch changes.", Toast.LENGTH_LONG).show()
                                    return
                                }
                                val message = "Target: " + targetBranch + " · " + identity.target + "\nSource: " + worktree.branch + " · " + identity.source +
                                    "\n\n" + boundedText(summary.toString().ifBlank { "No diff summary available." }) +
                                    "\n\nBoth commits and the clean checkout are rechecked before merging the reviewed source. Conflicts need manual resolution. Keep other Git clients idle."
                                AlertDialog.Builder(this@ProjectIdeActivity).setTitle("Merge agent work?")
                                    .setMessage(message).setNegativeButton("Cancel", null)
                                    .setPositiveButton("Merge") { _, _ ->
                                        gitRunner.run(ReviewedWorktreeMerge.merge(identity, worktree.branch),
                                            object : ProjectCommandRunner.Listener {
                                                private val mergeOutput = StringBuilder()
                                                override fun onOutput(text: String) {
                                                    mergeOutput.append(text)
                                                    gitDiffText?.text = boundedText(mergeOutput.toString())
                                                }
                                                override fun onFinished(exitCode: Int?, mergeError: String?) {
                                                    if (exitCode == 0 && mergeError == null) {
                                                        gitDiffText?.text = mergeOutput.toString().ifBlank { "Agent branch merged into " + targetBranch + "." }
                                                        Toast.makeText(this@ProjectIdeActivity, "Agent branch merged. Worktree and branch retained.", Toast.LENGTH_LONG).show()
                                                        refreshGitChanges()
                                                    } else if (exitCode == 23) {
                                                        Toast.makeText(this@ProjectIdeActivity, "Reviewed Git state changed. Nothing was merged.", Toast.LENGTH_LONG).show()
                                                    } else {
                                                        gitDiffText?.text = mergeError ?: mergeOutput.toString()
                                                        showMergeConflicts()
                                                        AlertDialog.Builder(this@ProjectIdeActivity)
                                                            .setTitle("Merge needs attention")
                                                            .setMessage("Git state may have changed, or Git could not complete the merge. No automatic conflict resolution was attempted. Review the checkout in Changes.")
                                                            .setPositiveButton("Close", null).show()
                                                    }
                                                }
                                            })
                                    }.show()
                            }
                        })
                }
            })
    }

    private fun removeAgentWorktree(worktree: GitWorktree) {
        val activeSessions = terminalService?.sessions.orEmpty().filter {
            it.isRunning && it.workingDirectory.trimEnd('/') == worktree.path.trimEnd('/')
        }
        if (activeSessions.isNotEmpty()) {
            Toast.makeText(this, "Close the active CLI session in this worktree before removing it.", Toast.LENGTH_LONG).show()
            return
        }
        AlertDialog.Builder(this).setTitle("Remove this worktree?")
            .setMessage("Git will refuse removal if the worktree has uncommitted changes. Its branch will be kept.")
            .setNegativeButton("Cancel", null).setPositiveButton("Remove") { _, _ ->
                val output = StringBuilder()
                worktreeRunner.run("git worktree remove -- " + shellQuote(worktree.path),
                    object : ProjectCommandRunner.Listener {
                        override fun onOutput(text: String) { output.append(text) }
                        override fun onFinished(exitCode: Int?, error: String?) {
                            if (exitCode == 0) {
                                Toast.makeText(this@ProjectIdeActivity, "Worktree removed; branch preserved.", Toast.LENGTH_LONG).show()
                                showAgentWorktrees()
                            } else {
                                AlertDialog.Builder(this@ProjectIdeActivity).setTitle("Worktree was not removed")
                                    .setMessage(error ?: output.toString().trim().takeLast(700).ifBlank {
                                        "Git could not remove this worktree. Check for uncommitted changes."
                                    }).setPositiveButton("Close", null).show()
                            }
                        }
                    })
            }.show()
    }

    private fun showAgentWorktreeDialog() {
        val name = EditText(this).apply {
            hint = "Feature or task name"
            setSingleLine(true)
        }
        AlertDialog.Builder(this)
            .setTitle("Create isolated agent worktree")
            .setMessage("Create a separate Git worktree and branch from this project so an agent can work without sharing the current project files.")
            .setView(name)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Create") { _, _ ->
                val slug = name.text.toString().trim().lowercase()
                    .replace(Regex("[^a-z0-9]+"), "-")
                    .trim('-')
                    .take(32)
                if (slug.isBlank()) {
                    Toast.makeText(this, "Enter a name using letters or numbers.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                val linuxRoot = env.rootfs.canonicalFile
                val parent = File(projectRoot.parentFile, ".clydevibe-worktrees").canonicalFile
                val projectSlug = projectRoot.name.lowercase()
                    .replace(Regex("[^a-z0-9]+"), "-")
                    .trim('-')
                    .take(24)
                    .ifBlank { "project" }
                val worktree = File(parent, "$projectSlug-$slug").canonicalFile
                if (!parent.path.startsWith(linuxRoot.path + File.separator) ||
                    !worktree.path.startsWith(linuxRoot.path + File.separator)) {
                    Toast.makeText(this, "Worktree location must remain inside the Ubuntu environment.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                val parentLinux = "/" + parent.relativeTo(linuxRoot).path
                val worktreeLinux = "/" + worktree.relativeTo(linuxRoot).path
                val branchName = "clydevibe/$slug"
                val command = "git rev-parse --is-inside-work-tree >/dev/null 2>&1 || { echo 'This project is not a Git repository.'; exit 2; }; " +
                    "mkdir -p ${shellQuote(parentLinux)} || { echo 'Could not create the worktree parent folder.'; exit 4; }; " +
                    "if [ -e ${shellQuote(worktreeLinux)} ]; then echo 'That worktree folder already exists.'; exit 3; fi; " +
                    "git worktree add -b ${shellQuote(branchName)} ${shellQuote(worktreeLinux)} HEAD"
                val output = StringBuilder()
                Toast.makeText(this, "Creating isolated worktree…", Toast.LENGTH_SHORT).show()
                worktreeRunner.run(command, object : ProjectCommandRunner.Listener {
                    override fun onOutput(text: String) { output.append(text) }
                    override fun onFinished(exitCode: Int?, error: String?) {
                        if (exitCode != 0) {
                            val reason = error ?: output.toString().trim().takeLast(700).ifBlank { "Git worktree creation failed." }
                            AlertDialog.Builder(this@ProjectIdeActivity)
                                .setTitle("Could not create worktree")
                                .setMessage(reason)
                                .setPositiveButton("Close", null)
                                .show()
                            return
                        }
                        val kinds = arrayOf("OpenCode", "Codex", "Claude Code", "Grok", "Freebuff")
                        AlertDialog.Builder(this@ProjectIdeActivity)
                            .setTitle("Start an agent in this worktree")
                            .setItems(kinds) { _, which ->
                                val kind = when (which) {
                                    1 -> SessionKind.CODEX
                                    2 -> SessionKind.CLAUDE
                                    3 -> SessionKind.GROK
                                    4 -> SessionKind.FREEBUFF
                                    else -> SessionKind.OPENCODE
                                }
                                startActivity(SessionLaunchAuthority.authorize(
                                    Intent().setClassName(this@ProjectIdeActivity, "dev.clydevibe.MainActivity"),
                                    kind, worktreeLinux).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
                            }
                            .setNegativeButton("Later", null)
                            .show()
                    }
                })
            }
            .show()
    }

    private fun showGoChecksumInventory() {
        val progress = AlertDialog.Builder(this).setTitle("Reading Go checksum records")
            .setMessage("Inspecting bounded go.mod and go.sum files…").setNegativeButton("Cancel", null).show()
        val root = projectRoot
        Thread {
            val report = GoChecksumInventory.inspect(root)
            runOnUiThread {
                if (isFinishing || isDestroyed || !progress.isShowing) return@runOnUiThread
                progress.dismiss()
                val details = TextView(this).apply {
                    text = buildString {
                        appendLine(report.explanation)
                        if (report.available) {
                            appendLine("\n${report.rows.size} requirements · ${report.rows.count { it.moduleRecord }} module records · " +
                                "${report.rows.count { it.manifestRecord }} go.mod records.")
                            report.rows.sortedBy { it.moduleRecord && it.manifestRecord }.take(200).forEach {
                                appendLine("${it.module} ${it.version} · ${if (it.indirect) "indirect marker" else "require"}")
                                appendLine("  module: ${if (it.moduleRecord) "recorded" else "not recorded"} · go.mod: ${if (it.manifestRecord) "recorded" else "not recorded"}")
                            }
                            if (report.rows.size > 200) appendLine("First 200 requirements shown.")
                        }
                    }
                    setTextIsSelectable(true)
                    setPadding(dp(16), dp(12), dp(16), dp(12))
                }
                AlertDialog.Builder(this).setTitle("Go checksum inventory")
                    .setView(ScrollView(this).apply { addView(details) })
                    .setNegativeButton("Close", null)
                    .setNeutralButton("Refresh") { _, _ -> showGoChecksumInventory() }
                    .setPositiveButton("Open go.mod") { _, _ ->
                        val file = ProjectIntelligence.resolveMapFile(root, ProjectIntelligence.MapEntry("go.mod", "Manifest", "go.mod"))
                        if (file != null) runEditorAction { openFile(file) }
                        else Toast.makeText(this, "Manifest unavailable.", Toast.LENGTH_SHORT).show()
                    }.show()
            }
        }.start()
    }

    private fun showNpmDependencyMutation() {
        if (!repairReady()) return
        AlertDialog.Builder(this).setTitle("Review npm declaration change")
            .setItems(arrayOf("Add or change exact version", "Remove dependency declaration")) { _, index ->
                val action = if (index == 0) NpmDependencyMutation.Action.SET else NpmDependencyMutation.Action.REMOVE
                val sections = NpmDependencyMutation.sections
                val section = android.widget.Spinner(this).apply {
                    adapter = android.widget.ArrayAdapter(this@ProjectIdeActivity, android.R.layout.simple_spinner_dropdown_item, sections)
                }
                val name = EditText(this).apply {
                    hint = "Package name (e.g. @scope/package)"
                    setSingleLine(true)
                    filters = arrayOf(android.text.InputFilter.LengthFilter(214))
                }
                val version = EditText(this).apply {
                    hint = "Exact registry version (e.g. 1.2.3)"
                    setSingleLine(true)
                    filters = arrayOf(android.text.InputFilter.LengthFilter(128))
                }
                val form = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), 0, dp(14), 0)
                    addView(section); addView(name)
                    if (action == NpmDependencyMutation.Action.SET) addView(version)
                }
                val dialog = AlertDialog.Builder(this).setTitle("Prepare manifest change")
                    .setMessage("Prepare a diff on a private copy, without running npm or lifecycle scripts. The actual project is unchanged until you approve the checked Git patch. Lockfiles are not updated; reconcile them separately before building.")
                    .setView(form).setNegativeButton("Cancel", null).setPositiveButton("Preview", null).create()
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val request = NpmDependencyMutation.validate(sections[section.selectedItemPosition], name.text.toString().trim(),
                            action, if (action == NpmDependencyMutation.Action.SET) version.text.toString().trim() else null)
                        if (request == null) {
                            name.error = "Enter a registry package name and, for additions, an exact version."
                        } else if (repairReady()) {
                            dialog.dismiss()
                            previewNpmDependencyMutation(request)
                        }
                    }
                }
                dialog.show()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun previewNpmDependencyMutation(request: NpmDependencyMutation.Request) =
        previewDependencyManifestPatch("package.json", NpmDependencyMutation.previewCommand(request), "Python")

    private fun showGoDependencyMutation() {
        if (!repairReady()) return
        AlertDialog.Builder(this).setTitle("Review Go declaration change")
            .setItems(arrayOf("Add or change exact version", "Remove dependency declaration")) { _, index ->
                val action = if (index == 0) GoDependencyMutation.Action.SET else GoDependencyMutation.Action.REMOVE
                val module = EditText(this).apply {
                    hint = "Module path (e.g. example.com/project/module)"
                    setSingleLine(true)
                    filters = arrayOf(android.text.InputFilter.LengthFilter(512))
                }
                val version = EditText(this).apply {
                    hint = "Exact Go module version (e.g. v1.2.3)"
                    setSingleLine(true)
                    filters = arrayOf(android.text.InputFilter.LengthFilter(128))
                }
                val form = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), 0, dp(14), 0)
                    addView(module)
                    if (action == GoDependencyMutation.Action.SET) addView(version)
                }
                val dialog = AlertDialog.Builder(this).setTitle("Prepare go.mod change")
                    .setMessage("Prepare a bounded private go.mod diff. Go runs with toolchain switching, workspace mode and module proxy access disabled. No packages are downloaded and no go.sum is changed. The checked Git patch is the only apply path.")
                    .setView(form).setNegativeButton("Cancel", null).setPositiveButton("Preview", null).create()
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val request = GoDependencyMutation.validate(module.text.toString().trim(), action,
                            if (action == GoDependencyMutation.Action.SET) version.text.toString().trim() else null)
                        if (request == null) module.error = "Enter a valid Go module path and, for additions, an exact v-prefixed version."
                        else if (repairReady()) {
                            dialog.dismiss()
                            previewGoDependencyMutation(request)
                        }
                    }
                }
                dialog.show()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun previewGoDependencyMutation(request: GoDependencyMutation.Request) =
        previewDependencyManifestPatch("go.mod", GoDependencyMutation.previewCommand(request), "local Go and Python")

    private fun showPythonRequirementMutation() {
        if (!repairReady()) return
        AlertDialog.Builder(this).setTitle("Review Python pin change")
            .setItems(arrayOf("Add or change exact version", "Remove pinned requirement")) { _, index ->
                val action = if (index == 0) PythonRequirementMutation.Action.SET else PythonRequirementMutation.Action.REMOVE
                val name = EditText(this).apply {
                    hint = "Package name (e.g. requests)"
                    setSingleLine(true)
                    filters = arrayOf(android.text.InputFilter.LengthFilter(214))
                }
                val version = EditText(this).apply {
                    hint = "Exact PEP 440 version (e.g. 2.32.3)"
                    setSingleLine(true)
                    filters = arrayOf(android.text.InputFilter.LengthFilter(128))
                }
                val form = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), 0, dp(14), 0)
                    addView(name)
                    if (action == PythonRequirementMutation.Action.SET) addView(version)
                }
                val dialog = AlertDialog.Builder(this).setTitle("Prepare requirements.txt change")
                    .setMessage("Prepare a bounded private snapshot and Git patch. Only simple exact NAME==VERSION pins can be changed. Matching markers, extras, URLs and hashes are unsupported; ambiguous unnamed requirements, options and continuations block the preview. No pip command or installation runs.")
                    .setView(form).setNegativeButton("Cancel", null).setPositiveButton("Preview", null).create()
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val request = PythonRequirementMutation.validate(name.text.toString().trim(), action,
                            if (action == PythonRequirementMutation.Action.SET) version.text.toString().trim() else null)
                        if (request == null) name.error = "Enter a valid package name and, for changes, an exact PEP 440 version."
                        else if (repairReady()) {
                            dialog.dismiss()
                            previewPythonRequirementMutation(request)
                        }
                    }
                }
                dialog.show()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun previewPythonRequirementMutation(request: PythonRequirementMutation.Request) =
        previewDependencyManifestPatch("requirements.txt", PythonRequirementMutation.previewCommand(request), "Python and Git")

    private fun showCargoDependencyMutation() {
        if (!repairReady()) return
        AlertDialog.Builder(this).setTitle("Review Cargo declaration change")
            .setItems(arrayOf("Add or change exact version", "Remove dependency declaration")) { _, index ->
                val action = if (index == 0) CargoDependencyMutation.Action.SET else CargoDependencyMutation.Action.REMOVE
                val name = EditText(this).apply {
                    hint = "Crate name (e.g. serde)"
                    setSingleLine(true)
                    filters = arrayOf(android.text.InputFilter.LengthFilter(64))
                }
                val version = EditText(this).apply {
                    hint = "Exact Cargo version (e.g. 1.0.219)"
                    setSingleLine(true)
                    filters = arrayOf(android.text.InputFilter.LengthFilter(128))
                }
                val sections = CargoDependencyMutation.sections
                val section = android.widget.Spinner(this).apply {
                    adapter = android.widget.ArrayAdapter(this@ProjectIdeActivity, android.R.layout.simple_spinner_dropdown_item, sections)
                    contentDescription = "Cargo dependency section"
                }
                val form = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), 0, dp(14), 0)
                    addView(section)
                    addView(name)
                    if (action == CargoDependencyMutation.Action.SET) addView(version)
                }
                val dialog = AlertDialog.Builder(this).setTitle("Prepare Cargo.toml change")
                    .setMessage("Prepare a bounded private Cargo.toml diff. Exact versions are stored as =version requirements in the selected root dependency table. Complex inline tables, dependency subtables, workspace/patch manifests, multi-line entries and unchanged declarations are refused. No Cargo command, download or lockfile change runs.")
                    .setView(form).setNegativeButton("Cancel", null).setPositiveButton("Preview", null).create()
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val request = CargoDependencyMutation.validate(name.text.toString().trim(), action,
                            if (action == CargoDependencyMutation.Action.SET) version.text.toString().trim() else null, sections[section.selectedItemPosition])
                        if (request == null) name.error = "Enter a valid crate name and, for additions, a full semantic version."
                        else if (repairReady()) {
                            dialog.dismiss()
                            previewCargoDependencyMutation(request)
                        }
                    }
                }
                dialog.show()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun previewCargoDependencyMutation(request: CargoDependencyMutation.Request) =
        previewDependencyManifestPatch("Cargo.toml", CargoDependencyMutation.previewCommand(request), "Python and Git")

    private fun showGradleCatalogMutation() {
        if (!repairReady()) return
        AlertDialog.Builder(this).setTitle("Review Gradle catalog version change")
            .setItems(arrayOf("Add or change exact version", "Remove version alias")) { _, index ->
                val action = if (index == 0) GradleVersionCatalogMutation.Action.SET else GradleVersionCatalogMutation.Action.REMOVE
                val alias = EditText(this).apply {
                    hint = "Version alias (e.g. agp or composeBom)"
                    setSingleLine(true)
                    filters = arrayOf(android.text.InputFilter.LengthFilter(64))
                }
                val version = EditText(this).apply {
                    hint = "Exact version (e.g. 8.7.3)"
                    setSingleLine(true)
                    filters = arrayOf(android.text.InputFilter.LengthFilter(128))
                }
                val form = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), 0, dp(14), 0)
                    addView(alias)
                    if (action == GradleVersionCatalogMutation.Action.SET) addView(version)
                }
                val dialog = AlertDialog.Builder(this).setTitle("Prepare catalog change")
                    .setMessage("Prepare a bounded private diff for ${GradleVersionCatalogMutation.PATH} [versions] only. Removing an alias still referenced by version.ref is refused. No Gradle command, dependency resolution or lockfile change runs.")
                    .setView(form).setNegativeButton("Cancel", null).setPositiveButton("Preview", null).create()
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val request = GradleVersionCatalogMutation.validate(alias.text.toString().trim(), action,
                            if (action == GradleVersionCatalogMutation.Action.SET) version.text.toString().trim() else null)
                        if (request == null) alias.error = "Enter a valid version alias and, for changes, a full semantic version."
                        else if (repairReady()) {
                            dialog.dismiss()
                            previewGradleCatalogMutation(request)
                        }
                    }
                }
                dialog.show()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun previewGradleCatalogMutation(request: GradleVersionCatalogMutation.Request) =
        previewDependencyManifestPatch(GradleVersionCatalogMutation.PATH, GradleVersionCatalogMutation.previewCommand(request), "Python and Git")

    private fun showMavenDependencyMutation() {
        if (!repairReady()) return
        AlertDialog.Builder(this).setTitle("Review Maven dependency change")
            .setItems(arrayOf("Add or change exact version", "Remove dependency declaration")) { _, index ->
                val action = if (index == 0) MavenDependencyMutation.Action.SET else MavenDependencyMutation.Action.REMOVE
                val group = EditText(this).apply {
                    hint = "groupId (e.g. com.example)"
                    setSingleLine(true)
                    filters = arrayOf(android.text.InputFilter.LengthFilter(128))
                }
                val artifact = EditText(this).apply {
                    hint = "artifactId (e.g. core)"
                    setSingleLine(true)
                    filters = arrayOf(android.text.InputFilter.LengthFilter(128))
                }
                val version = EditText(this).apply {
                    hint = "Exact version (e.g. 1.2.3)"
                    setSingleLine(true)
                    filters = arrayOf(android.text.InputFilter.LengthFilter(64))
                }
                val form = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), 0, dp(14), 0)
                    addView(group); addView(artifact)
                    if (action == MavenDependencyMutation.Action.SET) addView(version)
                }
                val dialog = AlertDialog.Builder(this).setTitle("Prepare pom.xml change")
                    .setMessage("Edit one direct root <dependencies> entry in a bounded private pom.xml snapshot. Property, range and complex versions are refused; dependencyManagement and profiles are not edited. Adding requires an existing root dependencies section. No Maven command, download or resolution runs.")
                    .setView(form).setNegativeButton("Cancel", null).setPositiveButton("Preview", null).create()
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val request = MavenDependencyMutation.validate(group.text.toString().trim(), artifact.text.toString().trim(), action,
                            if (action == MavenDependencyMutation.Action.SET) version.text.toString().trim() else null)
                        if (request == null) group.error = "Enter valid groupId/artifactId values and, for changes, an exact plain version."
                        else if (repairReady()) {
                            dialog.dismiss()
                            previewMavenDependencyMutation(request)
                        }
                    }
                }
                dialog.show()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun previewMavenDependencyMutation(request: MavenDependencyMutation.Request) =
        previewDependencyManifestPatch("pom.xml", MavenDependencyMutation.previewCommand(request), "Python and Git")

    private fun showComposerDependencyMutation() {
        if (!repairReady()) return
        AlertDialog.Builder(this).setTitle("Review Composer declaration change")
            .setItems(arrayOf("Add or change exact version", "Remove dependency declaration")) { _, index ->
                val action = if (index == 0) ComposerDependencyMutation.Action.SET else ComposerDependencyMutation.Action.REMOVE
                val sections = ComposerDependencyMutation.sections
                val section = android.widget.Spinner(this).apply {
                    adapter = android.widget.ArrayAdapter(this@ProjectIdeActivity, android.R.layout.simple_spinner_dropdown_item, sections)
                }
                val name = EditText(this).apply {
                    hint = "Package name (e.g. vendor/package)"
                    setSingleLine(true)
                    filters = arrayOf(android.text.InputFilter.LengthFilter(200))
                }
                val version = EditText(this).apply {
                    hint = "Exact version (e.g. 3.7.0)"
                    setSingleLine(true)
                    filters = arrayOf(android.text.InputFilter.LengthFilter(64))
                }
                val form = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), 0, dp(14), 0)
                    addView(section); addView(name)
                    if (action == ComposerDependencyMutation.Action.SET) addView(version)
                }
                val dialog = AlertDialog.Builder(this).setTitle("Prepare composer.json change")
                    .setMessage("Prepare a diff on a private composer.json copy. Only exact plain versions in require or require-dev can be changed; complex constraints and duplicate keys are refused. No Composer command, network, scripts or lockfile change runs.")
                    .setView(form).setNegativeButton("Cancel", null).setPositiveButton("Preview", null).create()
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val request = ComposerDependencyMutation.validate(sections[section.selectedItemPosition], name.text.toString().trim(), action,
                            if (action == ComposerDependencyMutation.Action.SET) version.text.toString().trim() else null)
                        if (request == null) name.error = "Enter a lowercase vendor/package name and, for changes, an exact version."
                        else if (repairReady()) {
                            dialog.dismiss()
                            previewComposerDependencyMutation(request)
                        }
                    }
                }
                dialog.show()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun previewComposerDependencyMutation(request: ComposerDependencyMutation.Request) =
        previewDependencyManifestPatch("composer.json", ComposerDependencyMutation.previewCommand(request), "Python and Git")

    private fun showRubygemMutation() {
        if (!repairReady()) return
        AlertDialog.Builder(this).setTitle("Review Gemfile gem change")
            .setItems(arrayOf("Add or change exact version", "Remove gem declaration")) { _, index ->
                val action = if (index == 0) RubyGemfileMutation.Action.SET else RubyGemfileMutation.Action.REMOVE
                val name = EditText(this).apply {
                    hint = "Gem name (e.g. rake)"
                    setSingleLine(true)
                    filters = arrayOf(android.text.InputFilter.LengthFilter(100))
                }
                val version = EditText(this).apply {
                    hint = "Exact version (e.g. 13.2.1)"
                    setSingleLine(true)
                    filters = arrayOf(android.text.InputFilter.LengthFilter(64))
                }
                val form = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), 0, dp(14), 0)
                    addView(name)
                    if (action == RubyGemfileMutation.Action.SET) addView(version)
                }
                val dialog = AlertDialog.Builder(this).setTitle("Prepare Gemfile change")
                    .setMessage("Edit one simple gem declaration in a bounded private Gemfile snapshot. Complex options, multiple constraints and version ranges are refused. A new gem is appended at the end of the top level. No Bundler command, network or Gemfile.lock change runs.")
                    .setView(form).setNegativeButton("Cancel", null).setPositiveButton("Preview", null).create()
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val request = RubyGemfileMutation.validate(name.text.toString().trim(), action,
                            if (action == RubyGemfileMutation.Action.SET) version.text.toString().trim() else null)
                        if (request == null) name.error = "Enter a valid gem name and, for changes, a plain exact version."
                        else if (repairReady()) {
                            dialog.dismiss()
                            previewRubygemMutation(request)
                        }
                    }
                }
                dialog.show()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun previewRubygemMutation(request: RubyGemfileMutation.Request) =
        previewDependencyManifestPatch("Gemfile", RubyGemfileMutation.previewCommand(request), "Python and Git")

    private fun showPubspecDependencyMutation() {
        if (!repairReady()) return
        val sections = PubspecDependencyMutation.sections
        AlertDialog.Builder(this).setTitle("Review pubspec.yaml dependency change")
            .setItems(arrayOf("Add or change exact version", "Remove dependency declaration")) { _, index ->
                val action = if (index == 0) PubspecDependencyMutation.Action.SET else PubspecDependencyMutation.Action.REMOVE
                val section = android.widget.Spinner(this).apply {
                    adapter = android.widget.ArrayAdapter(this@ProjectIdeActivity, android.R.layout.simple_spinner_dropdown_item, sections)
                }
                val name = EditText(this).apply {
                    hint = "Package name (e.g. http)"
                    setSingleLine(true)
                    filters = arrayOf(android.text.InputFilter.LengthFilter(64))
                }
                val version = EditText(this).apply {
                    hint = "Exact version (e.g. 1.2.2)"
                    setSingleLine(true)
                    filters = arrayOf(android.text.InputFilter.LengthFilter(64))
                }
                val form = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), 0, dp(14), 0)
                    addView(section); addView(name)
                    if (action == PubspecDependencyMutation.Action.SET) addView(version)
                }
                val dialog = AlertDialog.Builder(this).setTitle("Prepare pubspec.yaml change")
                    .setMessage("Prepare a diff on a private pubspec.yaml copy. Only exact hosted versions in dependencies or dev_dependencies can be changed. Caret ranges, SDK, path, and git declarations are refused. No pub, dart, or flutter command runs, and pubspec.lock is not changed.")
                    .setView(form).setNegativeButton("Cancel", null).setPositiveButton("Preview", null).create()
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val request = PubspecDependencyMutation.validate(sections[section.selectedItemPosition], name.text.toString().trim(), action,
                            if (action == PubspecDependencyMutation.Action.SET) version.text.toString().trim() else null)
                        if (request == null) name.error = "Enter a lowercase package name and, for changes, an exact version."
                        else if (repairReady()) {
                            dialog.dismiss()
                            previewPubspecDependencyMutation(request)
                        }
                    }
                }
                dialog.show()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun previewPubspecDependencyMutation(request: PubspecDependencyMutation.Request) =
        previewDependencyManifestPatch("pubspec.yaml", PubspecDependencyMutation.previewCommand(request), "Python and Git")

    private fun showNuGetDependencyMutation() {
        if (!repairReady()) return
        AlertDialog.Builder(this).setTitle("Review NuGet PackageReference change")
            .setItems(arrayOf("Add or change exact version", "Remove PackageReference")) { _, index ->
                val action = if (index == 0) NuGetDependencyMutation.Action.SET else NuGetDependencyMutation.Action.REMOVE
                val name = EditText(this).apply {
                    hint = "Package id (e.g. Newtonsoft.Json)"
                    setSingleLine(true)
                    filters = arrayOf(android.text.InputFilter.LengthFilter(128))
                }
                val version = EditText(this).apply {
                    hint = "Exact version (e.g. 13.0.3)"
                    setSingleLine(true)
                    filters = arrayOf(android.text.InputFilter.LengthFilter(64))
                }
                val form = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), 0, dp(14), 0)
                    addView(name)
                    if (action == NuGetDependencyMutation.Action.SET) addView(version)
                }
                val dialog = AlertDialog.Builder(this).setTitle("Prepare csproj change")
                    .setMessage("Edit one PackageReference in the single root csproj on a private snapshot. Exact literal versions only. Ranges, MSBuild properties, conditioned references, duplicate package ids, and Directory.Packages.props are refused. No dotnet or NuGet command runs, and packages.lock.json is not changed.")
                    .setView(form).setNegativeButton("Cancel", null).setPositiveButton("Preview", null).create()
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val request = NuGetDependencyMutation.validate(name.text.toString().trim(), action,
                            if (action == NuGetDependencyMutation.Action.SET) version.text.toString().trim() else null)
                        if (request == null) name.error = "Enter a package id and, for changes, an exact version."
                        else if (repairReady()) {
                            dialog.dismiss()
                            previewNuGetDependencyMutation(request)
                        }
                    }
                }
                dialog.show()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun previewNuGetDependencyMutation(request: NuGetDependencyMutation.Request) =
        previewDependencyManifestPatch(NuGetDependencyMutation.MANIFEST, NuGetDependencyMutation.previewCommand(request), "Python and Git")

    private fun showDenoDependencyMutation() {
        if (!repairReady()) return
        AlertDialog.Builder(this).setTitle("Review deno.json import change")
            .setItems(arrayOf("Change exact import version", "Add exact import", "Remove import")) { _, index ->
                val action = when (index) {
                    0 -> DenoDependencyMutation.Action.SET
                    1 -> DenoDependencyMutation.Action.ADD
                    else -> DenoDependencyMutation.Action.REMOVE
                }
                val alias = EditText(this).apply {
                    hint = "Import alias (e.g. fast-check)"
                    setSingleLine(true)
                    filters = arrayOf(android.text.InputFilter.LengthFilter(214))
                }
                val registry = android.widget.Spinner(this).apply {
                    adapter = android.widget.ArrayAdapter(this@ProjectIdeActivity, android.R.layout.simple_spinner_dropdown_item, DenoDependencyMutation.registries)
                }
                val packageName = EditText(this).apply {
                    hint = "Package name (e.g. typescript)"
                    setSingleLine(true)
                    filters = arrayOf(android.text.InputFilter.LengthFilter(128))
                }
                val version = EditText(this).apply {
                    hint = "Exact version (e.g. 5.8.3)"
                    setSingleLine(true)
                    filters = arrayOf(android.text.InputFilter.LengthFilter(64))
                }
                val form = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), 0, dp(14), 0)
                    addView(alias)
                    if (action == DenoDependencyMutation.Action.ADD) {
                        addView(registry)
                        addView(packageName)
                    }
                    if (action != DenoDependencyMutation.Action.REMOVE) addView(version)
                }
                val dialog = AlertDialog.Builder(this).setTitle("Prepare deno.json change")
                    .setMessage("Edit one imports entry on a private deno.json copy. Only exact npm: and jsr: versions can be changed or removed. Ranges, URLs, path maps, deno.jsonc, workspaces, and external import maps are refused. No deno command runs, and deno.lock is not changed.")
                    .setView(form).setNegativeButton("Cancel", null).setPositiveButton("Preview", null).create()
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val request = DenoDependencyMutation.validate(
                            alias.text.toString().trim(),
                            action,
                            if (action == DenoDependencyMutation.Action.ADD) DenoDependencyMutation.registries[registry.selectedItemPosition] else null,
                            if (action == DenoDependencyMutation.Action.ADD) packageName.text.toString().trim() else null,
                            if (action == DenoDependencyMutation.Action.REMOVE) null else version.text.toString().trim(),
                        )
                        if (request == null) alias.error = "Enter a valid import alias and, when required, an exact version."
                        else if (repairReady()) {
                            dialog.dismiss()
                            previewDenoDependencyMutation(request)
                        }
                    }
                }
                dialog.show()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun previewDenoDependencyMutation(request: DenoDependencyMutation.Request) =
        previewDependencyManifestPatch("deno.json", DenoDependencyMutation.previewCommand(request), "Python and Git")

    private fun showMixDependencyMutation() {
        if (!repairReady()) return
        AlertDialog.Builder(this).setTitle("Review mix.exs dependency change")
            .setItems(arrayOf("Add or change exact version", "Remove dependency declaration")) { _, index ->
                val action = if (index == 0) MixDependencyMutation.Action.SET else MixDependencyMutation.Action.REMOVE
                val name = EditText(this).apply {
                    hint = "Dependency name (e.g. jason)"
                    setSingleLine(true)
                    filters = arrayOf(android.text.InputFilter.LengthFilter(64))
                }
                val version = EditText(this).apply {
                    hint = "Exact version (e.g. 1.4.4)"
                    setSingleLine(true)
                    filters = arrayOf(android.text.InputFilter.LengthFilter(64))
                }
                val form = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), 0, dp(14), 0)
                    addView(name)
                    if (action == MixDependencyMutation.Action.SET) addView(version)
                }
                val dialog = AlertDialog.Builder(this).setTitle("Prepare mix.exs change")
                    .setMessage("Edit one exact Mix dependency tuple on a private mix.exs copy. Supported forms are {:name, \"1.2.3\"} and {:name, \"== 1.2.3\"}. Ranges, options, git, and path dependencies are refused. No mix command runs, and mix.lock is not changed.")
                    .setView(form).setNegativeButton("Cancel", null).setPositiveButton("Preview", null).create()
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val request = MixDependencyMutation.validate(name.text.toString().trim(), action,
                            if (action == MixDependencyMutation.Action.SET) version.text.toString().trim() else null)
                        if (request == null) name.error = "Enter a lowercase dependency name and, for changes, an exact version."
                        else if (repairReady()) {
                            dialog.dismiss()
                            previewMixDependencyMutation(request)
                        }
                    }
                }
                dialog.show()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun previewMixDependencyMutation(request: MixDependencyMutation.Request) =
        previewDependencyManifestPatch("mix.exs", MixDependencyMutation.previewCommand(request), "Python and Git")

    private fun showCrystalDependencyMutation() {
        if (!repairReady()) return
        val sections = CrystalDependencyMutation.sections
        AlertDialog.Builder(this).setTitle("Review shard.yml dependency change")
            .setItems(arrayOf("Change exact version", "Remove shard declaration")) { _, index ->
                val action = if (index == 0) CrystalDependencyMutation.Action.SET else CrystalDependencyMutation.Action.REMOVE
                val section = android.widget.Spinner(this).apply {
                    adapter = android.widget.ArrayAdapter(this@ProjectIdeActivity, android.R.layout.simple_spinner_dropdown_item, sections)
                }
                val name = EditText(this).apply {
                    hint = "Shard name (e.g. radix)"
                    setSingleLine(true)
                    filters = arrayOf(android.text.InputFilter.LengthFilter(64))
                }
                val version = EditText(this).apply {
                    hint = "Exact version (e.g. 0.4.1)"
                    setSingleLine(true)
                    filters = arrayOf(android.text.InputFilter.LengthFilter(64))
                }
                val form = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), 0, dp(14), 0)
                    addView(section); addView(name)
                    if (action == CrystalDependencyMutation.Action.SET) addView(version)
                }
                val dialog = AlertDialog.Builder(this).setTitle("Prepare shard.yml change")
                    .setMessage("Change or remove one existing shard with an exact version on a private shard.yml copy. Range versions are refused. Adding a shard requires a source and is not prepared here. No shards command runs, and shard.lock is not changed.")
                    .setView(form).setNegativeButton("Cancel", null).setPositiveButton("Preview", null).create()
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val request = CrystalDependencyMutation.validate(sections[section.selectedItemPosition], name.text.toString().trim(), action,
                            if (action == CrystalDependencyMutation.Action.SET) version.text.toString().trim() else null)
                        if (request == null) name.error = "Enter a shard name and, for changes, an exact version."
                        else if (repairReady()) {
                            dialog.dismiss()
                            previewCrystalDependencyMutation(request)
                        }
                    }
                }
                dialog.show()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun previewCrystalDependencyMutation(request: CrystalDependencyMutation.Request) =
        previewDependencyManifestPatch("shard.yml", CrystalDependencyMutation.previewCommand(request), "Python and Git")

    private fun showPipfileDependencyMutation() {
        if (!repairReady()) return
        AlertDialog.Builder(this).setTitle("Review Pipfile declaration change")
            .setItems(arrayOf("Add or change exact version", "Remove dependency declaration")) { _, index ->
                val action = if (index == 0) PipfileDependencyMutation.Action.SET else PipfileDependencyMutation.Action.REMOVE
                val sections = PipfileDependencyMutation.sections
                val section = android.widget.Spinner(this).apply {
                    adapter = android.widget.ArrayAdapter(this@ProjectIdeActivity, android.R.layout.simple_spinner_dropdown_item, sections)
                }
                val name = EditText(this).apply {
                    hint = "Package name (e.g. requests)"
                    setSingleLine(true)
                    filters = arrayOf(android.text.InputFilter.LengthFilter(214))
                }
                val version = EditText(this).apply {
                    hint = "Exact version (e.g. 2.32.3)"
                    setSingleLine(true)
                    filters = arrayOf(android.text.InputFilter.LengthFilter(128))
                }
                val form = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), 0, dp(14), 0)
                    addView(section); addView(name)
                    if (action == PipfileDependencyMutation.Action.SET) addView(version)
                }
                val dialog = AlertDialog.Builder(this).setTitle("Prepare Pipfile change")
                    .setMessage("Edit one exact ==version entry in [packages] or [dev-packages] on a bounded private Pipfile snapshot. Wildcards, ranges and inline tables are refused. No pipenv/pip command, network or Pipfile.lock change runs.")
                    .setView(form).setNegativeButton("Cancel", null).setPositiveButton("Preview", null).create()
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val request = PipfileDependencyMutation.validate(sections[section.selectedItemPosition], name.text.toString().trim(), action,
                            if (action == PipfileDependencyMutation.Action.SET) version.text.toString().trim() else null)
                        if (request == null) name.error = "Enter a valid package name and, for changes, an exact plain version."
                        else if (repairReady()) {
                            dialog.dismiss()
                            previewPipfileDependencyMutation(request)
                        }
                    }
                }
                dialog.show()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun previewPipfileDependencyMutation(request: PipfileDependencyMutation.Request) =
        previewDependencyManifestPatch("Pipfile", PipfileDependencyMutation.previewCommand(request), "Python and Git")

    private fun showPyprojectDependencyMutation() {
        if (!repairReady()) return
        AlertDialog.Builder(this).setTitle("Review pyproject.toml dependency change")
            .setItems(arrayOf("Add or change exact version in [project] dependencies", "Remove dependency from [project] dependencies")) { _, index ->
                val action = if (index == 0) PyprojectDependencyMutation.Action.SET else PyprojectDependencyMutation.Action.REMOVE
                val name = EditText(this).apply {
                    hint = "Package name (e.g. requests)"
                    setSingleLine(true)
                    filters = arrayOf(android.text.InputFilter.LengthFilter(214))
                }
                val version = EditText(this).apply {
                    hint = "Exact version (e.g. 2.32.3)"
                    setSingleLine(true)
                    filters = arrayOf(android.text.InputFilter.LengthFilter(128))
                }
                val form = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), 0, dp(14), 0)
                    addView(name)
                    if (action == PyprojectDependencyMutation.Action.SET) addView(version)
                }
                val dialog = AlertDialog.Builder(this).setTitle("Prepare pyproject.toml change")
                    .setMessage("Edit one exact ==version string in [project] dependencies on a bounded private snapshot. Ranges, markers, extras, inline arrays and nested tables are refused. Other sections are preserved. No pip/uv/poetry command, network or lockfile change runs.")
                    .setView(form).setNegativeButton("Cancel", null).setPositiveButton("Preview", null).create()
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val request = PyprojectDependencyMutation.validate(name.text.toString().trim(), action,
                            if (action == PyprojectDependencyMutation.Action.SET) version.text.toString().trim() else null)
                        if (request == null) name.error = "Enter a valid package name and, for changes, an exact plain version."
                        else if (repairReady()) {
                            dialog.dismiss()
                            previewPyprojectDependencyMutation(request)
                        }
                    }
                }
                dialog.show()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun previewPyprojectDependencyMutation(request: PyprojectDependencyMutation.Request) =
        previewDependencyManifestPatch("pyproject.toml", PyprojectDependencyMutation.previewCommand(request), "Python and Git")

    /** Dependency flows pass the same single-file, bounded Git patch and explicit review gate. */
    private fun previewDependencyManifestPatch(manifest: String, command: String, toolLabel: String) {
        require(manifest in setOf("package.json", "go.mod", "requirements.txt", "Pipfile", "pyproject.toml", "Gemfile", "Cargo.toml", "composer.json", "pom.xml", "pubspec.yaml", "deno.json", "mix.exs", "shard.yml", NuGetDependencyMutation.MANIFEST, GradleVersionCatalogMutation.PATH))
        val dialog = AlertDialog.Builder(this).setTitle("Preparing private manifest diff")
            .setMessage("Preparing a private $manifest snapshot. No packages are installed or downloaded.")
            .setCancelable(false).show()
        val output = StringBuilder()
        repairRunner.run(command, object : ProjectCommandRunner.Listener {
            override fun onOutput(text: String) {
                val left = ReviewedRepairPatch.MAX_CHARS + 1 - output.length
                if (left > 0) output.append(text.take(left))
            }
            override fun onFinished(exitCode: Int?, error: String?) {
                if (isFinishing || isDestroyed) return
                dialog.dismiss()
                val patch = if (exitCode == 0 && error == null) ReviewedRepairPatch.parse(output.toString()).getOrNull() else null
                val pathAccepted = if (manifest == NuGetDependencyMutation.MANIFEST) {
                    patch?.paths?.singleOrNull()?.let(NuGetDependencyMutation::acceptsPatchPath) == true
                } else patch?.paths == listOf(manifest)
                if (patch == null || !pathAccepted ||
                    patch.changes.singleOrNull()?.operation != ReviewedRepairPatch.Operation.MODIFY) {
                    Toast.makeText(this@ProjectIdeActivity,
                        "No bounded $manifest diff was prepared. Check $toolLabel and Git availability and the declaration.", Toast.LENGTH_LONG).show()
                } else if (repairReady()) runRepairPatch(patch, null, null)
            }
        })
    }

    private fun showLockfileConsistencyCheck() {
        val progress = AlertDialog.Builder(this).setTitle("Reviewing lockfile consistency")
            .setMessage("Reading bounded root manifests and lockfiles…").setNegativeButton("Cancel", null).show()
        val root = projectRoot
        Thread {
            val report = LockfileConsistencyCheck.inspectAll(root)
            runOnUiThread {
                if (isFinishing || isDestroyed || !progress.isShowing) return@runOnUiThread
                progress.dismiss()
                val details = TextView(this).apply {
                    text = buildString {
                        report.notes.forEach { appendLine(it) }
                        if (report.rows.isNotEmpty()) {
                            appendLine("\n${report.rows.count { it.status == LockfileConsistencyCheck.Status.MATCH }} matching; " +
                                "${report.rows.count { it.status != LockfileConsistencyCheck.Status.MATCH }} need attention.")
                            report.rows.sortedBy { it.status == LockfileConsistencyCheck.Status.MATCH }.take(200).forEach {
                                appendLine("${it.ecosystem} · ${it.section} · ${it.name} · ${it.status.name.lowercase().replace('_', ' ')}")
                            }
                            if (report.rows.size > 200) appendLine("First 200 declarations shown; counts include all inspected declarations.")
                        }
                    }
                    setTextIsSelectable(true)
                    setPadding(dp(16), dp(12), dp(16), dp(12))
                }
                AlertDialog.Builder(this).setTitle("Lockfile consistency check")
                    .setView(ScrollView(this).apply { addView(details) })
                    .setNegativeButton("Close", null)
                    .setPositiveButton("Resolve lockfile") { _, _ -> showLockfileResolution() }
                    .setNeutralButton("Refresh") { _, _ -> showLockfileConsistencyCheck() }.show()
            }
        }.start()
    }

    private fun showLockfileResolution() {
        if (workflowEditorIsDirty() || activeTaskName != null || resolutionRunner != null) {
            Toast.makeText(this, "Save editor changes and finish other active tasks first.", Toast.LENGTH_LONG).show()
            return
        }
        val ecosystems = LockfileResolution.Ecosystem.entries
        AlertDialog.Builder(this).setTitle("Resolve a root lockfile")
            .setItems(ecosystems.map { "${it.label} · ${it.lockfile}" }.toTypedArray()) { _, index ->
                val root = projectRoot
                val ecosystem = ecosystems[index]
                val progress = AlertDialog.Builder(this).setTitle("Reading lockfile inputs")
                    .setMessage("Checking bounded root files. No command is running.")
                    .setNegativeButton("Cancel", null).show()
                Thread {
                    val snapshot = LockfileResolution.inspect(root, ecosystem, env.rootfs.canonicalFile)
                    runOnUiThread {
                        if (isFinishing || isDestroyed || !progress.isShowing) return@runOnUiThread
                        progress.dismiss()
                        if (snapshot == null) {
                            Toast.makeText(this, "Root manifest, lockfile or configuration is unavailable or ambiguous.", Toast.LENGTH_LONG).show()
                        } else AlertDialog.Builder(this).setTitle("Review lockfile resolution")
                            .setMessage(LockfileResolution.describe(snapshot))
                            .setNegativeButton("Cancel", null).setPositiveButton("Resolve") { _, _ ->
                                recheckAndResolveLockfile(snapshot)
                            }.show()
                    }
                }.start()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun recheckAndResolveLockfile(snapshot: LockfileResolution.Snapshot) {
        val root = projectRoot
        val progress = AlertDialog.Builder(this).setTitle("Rechecking lockfile inputs")
            .setMessage("Validating reviewed root files before launching.")
            .setNegativeButton("Cancel", null).show()
        Thread {
            val current = LockfileResolution.inspect(root, snapshot.ecosystem, env.rootfs.canonicalFile)
            runOnUiThread {
                if (isFinishing || isDestroyed || !progress.isShowing) return@runOnUiThread
                progress.dismiss()
                if (current != snapshot || projectRoot != root || workflowEditorIsDirty() ||
                    activeTaskName != null || resolutionRunner != null) {
                    Toast.makeText(this, "Workspace changed. Review the resolution again.", Toast.LENGTH_LONG).show()
                } else runLockfileResolution(snapshot)
            }
        }.start()
    }

    private fun runLockfileResolution(snapshot: LockfileResolution.Snapshot) {
        val root = projectRoot
        val runner = ProjectCommandRunner(env, root)
        resolutionRunner = runner
        val capture = TaskLogTriage.Capture()
        val progress = AlertDialog.Builder(this).setTitle("Resolving ${snapshot.ecosystem.label} lockfile")
            .setMessage("The package manager is running. Stopping may leave changed files; review Git afterward.")
            .setNegativeButton("Stop", null).create()
        progress.setOnDismissListener {
            if (resolutionRunner === runner) {
                resolutionRunner = null
                runner.close()
                refreshGitChanges()
                Toast.makeText(this, "Resolution stopped. Inspect resulting changes before retrying.", Toast.LENGTH_LONG).show()
            }
        }
        progress.show()
        runner.run(snapshot.ecosystem.command, object : ProjectCommandRunner.Listener {
            override fun onOutput(text: String) { capture.append(text) }
            override fun onFinished(exitCode: Int?, error: String?) {
                if (resolutionRunner !== runner) return
                resolutionRunner = null
                runner.close()
                progress.dismiss()
                if (isFinishing || isDestroyed) return
                Thread {
                    val after = LockfileResolution.inspect(root, snapshot.ecosystem, env.rootfs.canonicalFile)
                    runOnUiThread {
                        if (isFinishing || isDestroyed || projectRoot != root) return@runOnUiThread
                        val output = DebugAssist.safeHistoryOutput(capture.snapshot(), error).takeLast(12_000)
                        AlertDialog.Builder(this@ProjectIdeActivity).setTitle("Lockfile resolution result")
                            .setMessage("Exit: ${exitCode ?: "unknown"}\n" + LockfileResolution.changes(snapshot, after) +
                                "\n\n" + output + "\n\nReview all Git changes; other files may also have changed.")
                            .setNegativeButton("Close", null)
                            .setPositiveButton("Review changes") { _, _ -> switchPanel(WorkspacePanel.CHANGES); refreshGitChanges() }
                            .show()
                        refreshGitChanges()
                    }
                }.start()
            }
        })
    }

    private fun showNpmDependencyAudit() {
        val progress = AlertDialog.Builder(this).setTitle("Comparing npm dependencies")
            .setMessage("Reading bounded manifest and lockfile declarations…").setNegativeButton("Cancel", null).show()
        val root = projectRoot
        Thread {
            val report = NpmDependencyAudit.inspect(root)
            runOnUiThread {
                if (isFinishing || isDestroyed || !progress.isShowing) return@runOnUiThread
                progress.dismiss()
                val details = TextView(this).apply {
                    text = buildString {
                        appendLine(report.explanation)
                        report.lockName?.let { appendLine("\npackage.json ↔ $it") }
                        if (report.lockName != null) {
                            appendLine("\n${report.rows.count { it.status == NpmDependencyAudit.Status.MATCH }} matching declarations; " +
                                "${report.rows.count { it.status != NpmDependencyAudit.Status.MATCH }} differences.")
                            report.rows.sortedBy { it.status == NpmDependencyAudit.Status.MATCH }.take(200).forEach {
                                appendLine("${it.section} · ${it.name} · ${it.status.name.lowercase().replace('_', ' ')}")
                            }
                            if (report.rows.size > 200) appendLine("First 200 declarations shown; counts include all inspected declarations.")
                        }
                    }
                    setTextIsSelectable(true)
                    setPadding(dp(16), dp(12), dp(16), dp(12))
                }
                AlertDialog.Builder(this).setTitle("npm dependency audit")
                    .setView(ScrollView(this).apply { addView(details) })
                    .setNegativeButton("Close", null)
                    .setNeutralButton("Refresh") { _, _ -> showNpmDependencyAudit() }
                    .setPositiveButton("Open manifest") { _, _ ->
                        val entry = ProjectIntelligence.MapEntry("package.json", "Manifest", "package.json")
                        val file = ProjectIntelligence.resolveMapFile(root, entry)
                        if (file != null) runEditorAction { openFile(file) }
                        else Toast.makeText(this, "Manifest unavailable.", Toast.LENGTH_SHORT).show()
                    }.show()
            }
        }.start()
    }

    private fun showProjectIntelligence(forContext: Boolean = false) {
        val root = projectRoot
        val progress = AlertDialog.Builder(this).setTitle("Inspecting project")
            .setMessage("Reading a bounded project inventory…").setNegativeButton("Cancel", null).show()
        Thread {
            val result = runCatching { ProjectIntelligence.scan(root) }
            runOnUiThread {
                if (isFinishing || isDestroyed || !progress.isShowing) return@runOnUiThread
                progress.dismiss()
                val report = result.getOrNull()
                if (report == null) Toast.makeText(this, "Could not inspect this project.", Toast.LENGTH_LONG).show()
                else if (forContext) showProjectAgentContext(report, System.currentTimeMillis())
                else showProjectIntelligenceReport(report, System.currentTimeMillis())
            }
        }.start()
    }

    private fun showProjectIntelligenceReport(report: ProjectIntelligence.Report, scannedAtMs: Long) {
        val details = buildString {
            appendLine("Project: ${report.name}")
            appendLine("Root: ${report.root}")
            appendLine()
            appendLine("Detected stack")
            appendLine(report.stack.ifEmpty { listOf("No known build manifest detected") }.joinToString("\n") { "• $it" })
            appendLine()
            appendLine("Languages")
            appendLine(report.languages.ifEmpty { listOf("No source files detected in the scan limit") }.joinToString("\n") { "• $it" })
            appendLine()
            appendLine("Dependencies (manifest declarations)")
            appendLine(report.dependencies.ifEmpty { listOf("No dependencies parsed from supported manifests") }.joinToString("\n") { "• $it" })
            appendLine()
            appendLine("Likely entry points")
            appendLine(report.entryPoints.ifEmpty { listOf("No conventional entry point found in the scan limit") }.joinToString("\n") { "• $it" })
            appendLine()
            appendLine("Declared run / test targets")
            appendLine(report.runTargets.ifEmpty { listOf("No declared targets found in supported manifests") }.joinToString("\n") { "• $it" })
            appendLine("Targets are parsed statically; ClydeVibe does not execute project code during this scan.")
            appendLine()
            appendLine("Dependency manifests")
            appendLine(report.manifests.ifEmpty { listOf("None found") }.joinToString("\n") { "• $it" })
            appendLine()
            appendLine("Files inspected: ${report.filesInspected}")
            appendLine("Read-only scan. Manifest reads are capped at 256 KB; hidden, generated, vendor and symlinked entries are skipped.")
            if (report.scanLimited) appendLine("Scan limit reached; this map is partial.")
        }
        AlertDialog.Builder(this)
            .setTitle("Project intelligence")
            .setMessage(details)
            .setNegativeButton("Close", null)
            .setPositiveButton("Agent context") { _, _ -> showProjectAgentContext(report, scannedAtMs) }
            .setNeutralButton("Project map") { _, _ -> showSearchableProjectMap(report) }
            .show()
    }

    private fun showProjectAgentContext(report: ProjectIntelligence.Report, scannedAtMs: Long) {
        val context = ProjectAgentContext.create(report, scannedAtMs)
        val preview = TextView(this).apply {
            text = context
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        val dialog = AlertDialog.Builder(this).setTitle("Review dated agent context")
            .setView(ScrollView(this).apply { addView(preview, ViewGroup.LayoutParams(-1, -2)) })
            .setNegativeButton("Refresh") { _, _ -> showProjectIntelligence(forContext = true) }
            .setNeutralButton("Copy context") { _, _ ->
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("ClydeVibe project context", context))
                Toast.makeText(this, "Project context copied.", Toast.LENGTH_SHORT).show()
            }
        if (diagnosisAgentSessions().isNotEmpty()) dialog.setPositiveButton("Choose agent") { _, _ ->
            chooseDiagnosisAgent(context, purpose = "project context")
        } else dialog.setPositiveButton("Close", null)
        dialog.show()
    }

    private fun showSearchableProjectMap(report: ProjectIntelligence.Report) {
        val search = EditText(this).apply {
            hint = "Search paths, languages or declared targets"
            setSingleLine(true)
            textSize = 14f
        }
        val count = TextView(this).apply { setPadding(dp(12), dp(4), dp(12), dp(4)) }
        val list = android.widget.ListView(this)
        val adapter = android.widget.ArrayAdapter<String>(this, android.R.layout.simple_list_item_1)
        list.adapter = adapter
        var visible = emptyList<ProjectIntelligence.MapEntry>()
        fun refresh(query: String) {
            val matches = ProjectIntelligence.searchMap(report.projectMap, query)
            visible = matches.take(200)
            adapter.clear()
            adapter.addAll(visible.map { "${it.category} · ${it.label}" })
            count.text = "${visible.size} shown / ${matches.size} matches" + if (report.scanLimited) " · partial scan" else ""
        }
        refresh("")
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = refresh(s.toString())
            override fun afterTextChanged(s: Editable?) = Unit
        })
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(search)
            addView(count)
            addView(list, LinearLayout.LayoutParams(-1, minOf(dp(440), (resources.displayMetrics.heightPixels * 0.48f).toInt()).coerceAtLeast(dp(120))))
        }
        val dialog = AlertDialog.Builder(this).setTitle("Project map")
            .setView(panel).setPositiveButton("Close", null)
            .setNeutralButton("Rescan") { _, _ -> showProjectIntelligence() }.create()
        list.setOnItemClickListener { _, _, position, _ ->
            val entry = visible.getOrNull(position) ?: return@setOnItemClickListener
            if (entry.path == null) {
                AlertDialog.Builder(this).setTitle("Declared target (not executed)")
                    .setMessage(entry.label).setPositiveButton("Close", null).show()
            } else {
                val file = ProjectIntelligence.resolveMapFile(projectRoot, entry)
                if (file == null) Toast.makeText(this, "File changed or is no longer inside the project.", Toast.LENGTH_LONG).show()
                else { dialog.dismiss(); openFile(file) }
            }
        }
        dialog.show()
        dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
    }

    private fun sidebarActionPanel(
        title: String,
        detail: String,
        actionLabel: String,
        action: () -> Unit,
    ): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(14), dp(12), dp(8))
        addView(label(title, 15f, 0xffe5edf7.toInt()).apply {
            typeface = Typeface.DEFAULT_BOLD
        })
        addView(label(detail, 12f, 0xff91a4b8.toInt()).apply {
            setPadding(0, dp(8), 0, dp(14))
        })
        addView(actionItem(actionLabel, action).apply {
            gravity = android.view.Gravity.START or android.view.Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(8), dp(12), dp(8))
        })
    }

    private fun panelSurface() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(0xff0b1119.toInt())
        setPadding(dp(4), dp(2), dp(4), dp(2))
    }

    private fun outputText(initial: String) = TextView(this).apply {
        text = initial
        textSize = 12f
        typeface = Typeface.MONOSPACE
        setTextColor(0xffdce6f2.toInt())
        setTextIsSelectable(true)
        setPadding(dp(10), dp(8), dp(10), dp(12))
    }

    private fun refreshGitChanges() {
        val rows = gitStatusRows ?: return
        rows.removeAllViews()
        gitDiffText?.text = "Reading Git status…"
        val result = StringBuilder()
        gitRunner.run("git status --short --branch", object : ProjectCommandRunner.Listener {
            override fun onOutput(text: String) { result.append(text) }
            override fun onFinished(exitCode: Int?, error: String?) {
                val branch = (panelViews[WorkspacePanel.CHANGES] as? LinearLayout)?.tag as? TextView
                branch?.text = error ?: if (exitCode == 0) {
                    result.toString().lineSequence().firstOrNull { it.startsWith("##") } ?: "Git status"
                } else "Git is unavailable in this project."
                val changes = result.toString().lineSequence().filter { it.length >= 3 && !it.startsWith("##") }.toList()
                rows.removeAllViews()
                if (error != null) {
                    rows.addView(label(error, 12f, 0xffff8b8b.toInt()).apply { setPadding(dp(10), dp(8), dp(10), dp(8)) })
                } else if (changes.isEmpty()) {
                    rows.addView(label(if (exitCode == 0) "Working tree clean." else result.toString().ifBlank { "Git status failed." }, 12f).apply {
                        setPadding(dp(10), dp(8), dp(10), dp(8))
                    })
                } else {
                    changes.forEach { line ->
                        val state = line.substring(0, 2)
                        val path = line.substring(3).trim()
                        val row = LinearLayout(this@ProjectIdeActivity).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = android.view.Gravity.CENTER_VERTICAL
                            setPadding(dp(8), 0, dp(4), 0)
                            addView(label(state, 11f, if (state.contains('?') || state.contains('A')) 0xff8bd5a8.toInt() else 0xffffc477.toInt()).apply {
                                typeface = Typeface.MONOSPACE
                            }, LinearLayout.LayoutParams(dp(34), -1))
                            addView(label(path, 12f).apply {
                                maxLines = 1
                                ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
                                isClickable = true
                                setOnClickListener { showGitDiff(path, state == "??") }
                                tooltipText = "Inspect diff: $path"
                            }, LinearLayout.LayoutParams(0, -1, 1f))
                            val shouldStage = state == "??" || state[1] != ' '
                            addView(actionItem(if (shouldStage) "Stage" else "Unstage") {
                                val operation = if (shouldStage) "git add --" else "git reset --"
                                runGitAction("$operation ${shellQuote(path)}")
                            })
                        }
                        rows.addView(row, LinearLayout.LayoutParams(-1, dp(40)))
                    }
                }
                if (exitCode != 0 && error == null && changes.isEmpty()) gitDiffText?.text = result.toString()
            }
        })
    }

    private fun showGitDiff(path: String, untracked: Boolean) {
        gitDiffText?.text = "Loading diff for $path…"
        val quoted = shellQuote(path)
        val command = if (untracked) {
            "git diff --no-index --no-ext-diff --unified=3 /dev/null -- $quoted || true"
        } else {
            "git diff --no-ext-diff --unified=3 HEAD -- $quoted"
        }
        val output = StringBuilder()
        gitRunner.run(command, object : ProjectCommandRunner.Listener {
            override fun onOutput(text: String) {
                output.append(text)
                gitDiffText?.text = boundedText(output.toString())
            }
            override fun onFinished(exitCode: Int?, error: String?) {
                if (output.isEmpty()) gitDiffText?.text = error ?: "No diff output for $path."
            }
        })
    }

    private fun showBranchDialog() {
        val output = StringBuilder()
        gitRunner.run("git branch --format='%(refname:short)'", object : ProjectCommandRunner.Listener {
            override fun onOutput(text: String) { output.append(text) }
            override fun onFinished(exitCode: Int?, error: String?) {
                if (error != null || exitCode != 0) {
                    Toast.makeText(this@ProjectIdeActivity, error ?: "Unable to list Git branches.", Toast.LENGTH_LONG).show()
                    return
                }
                val branches = output.toString().lineSequence().map { it.trim() }.filter { it.isNotBlank() }.toList()
                AlertDialog.Builder(this@ProjectIdeActivity)
                    .setTitle("Switch Git branch")
                    .setItems(branches.toTypedArray()) { _, which ->
                        runGitAction("git switch -- ${shellQuote(branches[which])}")
                    }
                    .setPositiveButton("New branch…") { _, _ ->
                        val input = EditText(this@ProjectIdeActivity).apply {
                            hint = "Branch name"
                            setSingleLine(true)
                        }
                        AlertDialog.Builder(this@ProjectIdeActivity).setTitle("Create branch")
                            .setView(input)
                            .setNegativeButton("Cancel", null)
                            .setPositiveButton("Create") { _, _ ->
                                val name = input.text.toString().trim()
                                if (name.isNotBlank()) runGitAction("git switch -c ${shellQuote(name)}")
                            }.show()
                    }
                    .setNeutralButton("Clean merged…") { _, _ -> showMergedAgentBranchCleanup() }
                    .setNegativeButton("Close", null)
                    .show()
            }
        })
    }

    private fun showCommitDialog() {
        val input = EditText(this).apply {
            hint = "Commit message"
            setSingleLine(true)
        }
        AlertDialog.Builder(this).setTitle("Commit staged changes")
            .setMessage("Only staged changes will be committed.")
            .setView(input)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Commit") { _, _ ->
                val message = input.text.toString().trim()
                if (message.isBlank()) {
                    Toast.makeText(this, "Enter a commit message.", Toast.LENGTH_SHORT).show()
                } else {
                    runGitAction("git commit -m ${shellQuote(message)}")
                }
            }.show()
    }

    private fun showPullRequests() {
        val output = StringBuilder()
        gitRunner.run("gh pr list --limit 20 --json number,title,headRefName,url", object : ProjectCommandRunner.Listener {
            override fun onOutput(text: String) { output.append(text) }
            override fun onFinished(exitCode: Int?, error: String?) {
                if (error != null || exitCode != 0) {
                    AlertDialog.Builder(this@ProjectIdeActivity)
                        .setTitle("GitHub pull requests unavailable")
                        .setMessage((output.toString() + "\n" + (error ?: "gh exited with code $exitCode")).trim())
                        .setPositiveButton("OK", null).show()
                    return
                }
                val items = runCatching { JSONArray(output.toString()) }.getOrNull()
                val prs = items?.let { array ->
                    (0 until array.length()).mapNotNull { index ->
                        val item = array.optJSONObject(index) ?: return@mapNotNull null
                        Triple(item.optInt("number"), item.optString("title"), item.optString("url"))
                    }
                }.orEmpty()
                if (prs.isEmpty()) {
                    AlertDialog.Builder(this@ProjectIdeActivity)
                        .setTitle("GitHub pull requests")
                        .setMessage("No open pull requests were returned for this repository.")
                        .setPositiveButton("OK", null).show()
                    return
                }
                AlertDialog.Builder(this@ProjectIdeActivity)
                    .setTitle("Open pull request")
                    .setItems(prs.map { "#${it.first} · ${it.second}" }.toTypedArray()) { _, which ->
                        val url = prs[which].third
                        if (url.startsWith("https://github.com/")) {
                            runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                                .onFailure { Toast.makeText(this@ProjectIdeActivity, "Could not open the pull request URL.", Toast.LENGTH_LONG).show() }
                        }
                    }
                    .setNegativeButton("Close", null)
                    .show()
            }
        })
    }

    private fun checkoutPullRequest() {
        val output = StringBuilder()
        gitRunner.run("gh pr list --limit 20 --json number,title,headRefName", object : ProjectCommandRunner.Listener {
            override fun onOutput(text: String) { output.append(text) }
            override fun onFinished(exitCode: Int?, error: String?) {
                if (error != null || exitCode != 0) {
                    gitDiffText?.text = error ?: output.toString().ifBlank { "GitHub CLI could not list pull requests." }
                    return
                }
                val array = runCatching { JSONArray(output.toString()) }.getOrNull()
                val prs = array?.let { values ->
                    (0 until values.length()).mapNotNull { index ->
                        val item = values.optJSONObject(index) ?: return@mapNotNull null
                        item.optInt("number").takeIf { it > 0 }?.let { number ->
                            number to item.optString("title")
                        }
                    }
                }.orEmpty()
                if (prs.isEmpty()) {
                    Toast.makeText(this@ProjectIdeActivity, "No open pull requests to check out.", Toast.LENGTH_SHORT).show()
                    return
                }
                AlertDialog.Builder(this@ProjectIdeActivity)
                    .setTitle("Check out pull request")
                    .setItems(prs.map { "#${it.first} · ${it.second}" }.toTypedArray()) { _, which ->
                        val number = prs[which].first
                        AlertDialog.Builder(this@ProjectIdeActivity)
                            .setTitle("Switch to PR #$number?")
                            .setMessage("GitHub CLI will change the current project branch. Commit or stash any work you want to keep first.")
                            .setNegativeButton("Cancel", null)
                            .setPositiveButton("Checkout") { _, _ -> runGitAction("gh pr checkout $number") }
                            .show()
                    }
                    .setNegativeButton("Close", null)
                    .show()
            }
        })
    }

    private fun showCreatePullRequestDialog() {
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(4))
        }
        val title = EditText(this).apply { hint = "Pull request title"; setSingleLine(true) }
        val body = EditText(this).apply {
            hint = "Describe the changes and testing"
            minLines = 4
            maxLines = 8
            gravity = android.view.Gravity.TOP
        }
        val base = EditText(this).apply { hint = "Base branch"; setText("main"); setSingleLine(true) }
        form.addView(title)
        form.addView(body)
        form.addView(base)
        val scroll = ScrollView(this).apply { addView(form) }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Create GitHub pull request")
            .setView(scroll)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Create", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val prTitle = title.text.toString().trim()
                val prBody = body.text.toString().trim()
                val target = base.text.toString().trim()
                if (prTitle.isBlank() || target.isBlank()) {
                    Toast.makeText(this, "Enter a title and base branch.", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                dialog.dismiss()
                runGitAction("gh pr create --title ${shellQuote(prTitle)} --body ${shellQuote(prBody)} --base ${shellQuote(target)}")
            }
        }
        dialog.show()
    }

    private fun showMergeConflicts() {
        val output = StringBuilder()
        gitRunner.run("git diff --name-only --diff-filter=U", object : ProjectCommandRunner.Listener {
            override fun onOutput(text: String) { output.append(text) }
            override fun onFinished(exitCode: Int?, error: String?) {
                if (error != null || exitCode != 0) {
                    gitDiffText?.text = error ?: output.toString()
                    return
                }
                val files = output.toString().lineSequence().map { it.trim() }.filter { it.isNotBlank() }.toList()
                if (files.isEmpty()) {
                    Toast.makeText(this@ProjectIdeActivity, "No unresolved merge conflicts.", Toast.LENGTH_SHORT).show()
                    return
                }
                AlertDialog.Builder(this@ProjectIdeActivity)
                    .setTitle("${files.size} conflicted file(s)")
                    .setItems(files.toTypedArray()) { _, which ->
                        val file = files[which]
                        val diff = StringBuilder()
                        gitRunner.run("git diff --cc -- ${shellQuote(file)}", object : ProjectCommandRunner.Listener {
                            override fun onOutput(text: String) { diff.append(text); gitDiffText?.text = boundedText(diff.toString()) }
                            override fun onFinished(exitCode: Int?, error: String?) {
                                if (diff.isEmpty()) gitDiffText?.text = error ?: "No combined diff available for $file."
                            }
                        })
                    }
                    .setNegativeButton("Close", null)
                    .show()
            }
        })
    }

    private fun projectSnapshotDirectory(): File {
        val key = "${projectRoot.name}-${Integer.toHexString(projectRoot.absolutePath.hashCode())}"
        return File(env.rootfs.canonicalFile, "root/.clydevibe/snapshots/$key")
    }

    private fun linuxPath(file: File): String {
        val root = env.rootfs.canonicalFile
        val target = file.canonicalFile
        require(target == root || target.path.startsWith(root.path + File.separator)) {
            "Snapshot path is outside the Ubuntu root filesystem."
        }
        val relative = target.relativeTo(root).path
        return if (relative.isBlank() || relative == ".") "/" else "/$relative"
    }

    private fun createProjectSnapshot() {
        if (snapshotBusy) {
            Toast.makeText(this, "A snapshot operation is already running.", Toast.LENGTH_SHORT).show()
            return
        }
        val root = env.rootfs.canonicalFile
        val project = projectRoot.canonicalFile
        val home = File(env.rootfs, "root").canonicalFile
        val snapshotStore = projectSnapshotDirectory().canonicalFile
        if (snapshotStore != projectSnapshotDirectory().absoluteFile ||
            project == root || project == home || project == snapshotStore ||
            snapshotStore.path.startsWith(project.path + File.separator)) {
            Toast.makeText(this, "Choose a project folder rather than the Ubuntu root, home folder, or snapshot storage.", Toast.LENGTH_LONG).show()
            return
        }
        val archive = File(projectSnapshotDirectory(), "${project.name}-${System.currentTimeMillis()}-${java.util.UUID.randomUUID()}.tar.gz")
        val projectLinux = linuxPath(project)
        val archiveLinux = linuxPath(archive)
        val task = activeTaskName?.let { "Running: $it" }
            ?: taskHistory.firstOrNull()?.let { "Latest recorded task: ${it.task} (${it.status}, ${it.id})" }.orEmpty()
        val command = SnapshotRestorePreview.createCommand(projectLinux, archiveLinux, task)
        snapshotBusy = true
        gitDiffText?.text = "Creating project snapshot…"
        snapshotRunner.run(command, object : ProjectCommandRunner.Listener {
            override fun onOutput(text: String) { appendTo(gitDiffText, text) }
            override fun onFinished(exitCode: Int?, error: String?) {
                snapshotBusy = false
                if (isFinishing || isDestroyed) return
                if (error != null || exitCode != 0) {
                    appendTo(gitDiffText, "\nSnapshot failed or completion was unconfirmed: ${error ?: "exit $exitCode"}. Check the snapshot list before retrying.\n")
                    return
                }
                gitDiffText?.text = "Snapshot created: ${archive.name} · ${archive.length() / 1024} KB"
                Toast.makeText(this@ProjectIdeActivity, "Project snapshot saved.", Toast.LENGTH_LONG).show()
            }
        })
    }

    private fun showProjectSnapshots() {
        if (snapshotBusy) {
            Toast.makeText(this, "A snapshot operation is already running.", Toast.LENGTH_SHORT).show()
            return
        }
        val directory = projectSnapshotDirectory().absoluteFile
        val snapshots = runCatching {
            if (directory.canonicalFile != directory) emptyList() else directory.listFiles()
                ?.filter { it.isFile && it.canonicalFile == it.absoluteFile && it.name.endsWith(".tar.gz", true) }
                ?.sortedByDescending { it.lastModified() }?.take(100).orEmpty()
        }.getOrDefault(emptyList())
        if (snapshots.isEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("Project snapshots")
                .setMessage("No readable project snapshots are available. Use Snapshot to archive this project's files.")
                .setPositiveButton("Close", null)
                .show()
            return
        }
        val date = java.text.DateFormat.getDateTimeInstance()
        AlertDialog.Builder(this)
            .setTitle("Review a project snapshot")
            .setItems(snapshots.map { file ->
                val size = if (file.length() >= 1_048_576) "%.1f MB".format(file.length() / 1_048_576f)
                    else "${file.length() / 1024} KB"
                "${file.name} · $size\n${date.format(java.util.Date(file.lastModified()))}"
            }.toTypedArray()) { _, which -> previewProjectSnapshot(snapshots[which]) }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun previewProjectSnapshot(archive: File) {
        if (snapshotBusy) return
        val archiveLinux = runCatching {
            require(archive.canonicalFile == archive.absoluteFile &&
                archive.parentFile == projectSnapshotDirectory().absoluteFile && archive.isFile)
            linuxPath(archive)
        }.getOrElse {
            Toast.makeText(this, "Snapshot path is no longer valid.", Toast.LENGTH_LONG).show()
            return
        }
        snapshotBusy = true
        val output = StringBuilder()
        val progress = AlertDialog.Builder(this)
            .setTitle("Inspecting snapshot")
            .setMessage("Reading archive entries and checking SHA-256. No files are being extracted.")
            .setNegativeButton("Cancel") { _, _ -> snapshotBusy = false; snapshotRunner.stop() }
            .setCancelable(false)
            .show()
        snapshotRunner.run(SnapshotRestorePreview.previewCommand(archiveLinux), object : ProjectCommandRunner.Listener {
            override fun onOutput(text: String) {
                if (output.length < 28_000) output.append(text.take(28_000 - output.length))
            }
            override fun onFinished(exitCode: Int?, error: String?) {
                snapshotBusy = false
                if (isFinishing || isDestroyed) return
                progress.dismiss()
                val digest = SnapshotRestorePreview.reviewedHash(output.toString())
                if (exitCode != 0 || error != null || digest == null) {
                    AlertDialog.Builder(this@ProjectIdeActivity)
                        .setTitle("Snapshot preview unavailable")
                        .setMessage("The archive could not be fully inspected, timed out, was structurally unsafe, or changed during review. No files were extracted.\n\n" +
                            DebugAssist.safeHistoryOutput(output.toString(), error).takeLast(600))
                        .setPositiveButton("Close", null).show()
                    return
                }
                val listing = TextView(this@ProjectIdeActivity).apply {
                    text = "Archive: ${archive.name}\nSHA-256: $digest\n\n" +
                        output.toString().substringBeforeLast("Clydevibe-SHA256:")
                    typeface = Typeface.MONOSPACE
                    textSize = 12f
                    setTextIsSelectable(true)
                    setPadding(dp(12), dp(8), dp(12), dp(8))
                }
                AlertDialog.Builder(this@ProjectIdeActivity)
                    .setTitle("Snapshot contents (read-only)")
                    .setView(ScrollView(this@ProjectIdeActivity).apply { addView(listing) })
                    .setNegativeButton("Close", null)
                    .setPositiveButton("Restore copy…") { _, _ ->
                        confirmSnapshotRestore(archiveLinux, digest)
                    }.show()
            }
        })
    }

    private fun confirmSnapshotRestore(archiveLinux: String, digest: String) {
        val parent = projectRoot.parentFile ?: File(env.rootfs, "root")
        val target = File(parent, "${projectRoot.name}-restored-${System.currentTimeMillis()}")
        val targetLinux = runCatching {
            require(target.canonicalFile == target.absoluteFile && !target.exists())
            linuxPath(target)
        }.getOrElse {
            Toast.makeText(this, "The restore destination is unavailable.", Toast.LENGTH_LONG).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Restore into a new folder?")
            .setMessage("The original project will not be overwritten. The reviewed archive will be checked again before extraction into $targetLinux.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Restore copy") { _, _ ->
                if (snapshotBusy) return@setPositiveButton
                snapshotBusy = true
                val progress = AlertDialog.Builder(this).setTitle("Restoring snapshot")
                    .setMessage("Checking archive structure and the reviewed digest before extracting into the new folder. Pause other agents editing this archive.")
                    .setCancelable(false).show()
                snapshotRunner.run(SnapshotRestorePreview.restoreCommand(archiveLinux, targetLinux, digest),
                    object : ProjectCommandRunner.Listener {
                        override fun onOutput(text: String) = Unit
                        override fun onFinished(exitCode: Int?, error: String?) {
                            snapshotBusy = false
                            if (isFinishing || isDestroyed) return
                            progress.dismiss()
                            if (error != null || exitCode != 0) {
                                AlertDialog.Builder(this@ProjectIdeActivity)
                                    .setTitle("Snapshot restore failed")
                                    .setMessage("The archive check, extraction or completion receipt failed. Inspect $targetLinux before retrying. A completed promotion may have occurred just before interruption; no automatic cleanup of the destination was attempted.")
                                    .setPositiveButton("Close", null).show()
                                return
                            }
                            gitDiffText?.text = "Snapshot restored to $targetLinux"
                            AlertDialog.Builder(this@ProjectIdeActivity)
                                .setTitle("Snapshot restored")
                                .setMessage("The restored copy is ready at $targetLinux. Open it now?")
                                .setNegativeButton("Later", null)
                                .setPositiveButton("Open project") { _, _ ->
                                    startActivity(Intent(this@ProjectIdeActivity, ProjectIdeActivity::class.java)
                                        .putExtra(EXTRA_PROJECT, targetLinux))
                                }.show()
                        }
                    })
            }.show()
    }

    /** Repair never inserts agent commands into a shell or modifies files before review. */
    private fun repairReady(): Boolean {
        if (openFiles.isNotEmpty() || activeTaskName != null) {
            Toast.makeText(this, "Close editor tabs safely and stop the IDE task before reviewing a repair.", Toast.LENGTH_LONG).show()
            return false
        }
        return true
    }

    private fun showRepairPatchInput(failure: TaskHistoryEntry? = null) {
        if (!repairReady()) return
        val input = EditText(this).apply {
            hint = "diff --git a/file b/file"
            typeface = Typeface.MONOSPACE
            textSize = 12f
            setSingleLine(false)
            minLines = 5
            maxLines = 12
        }
        AlertDialog.Builder(this)
            .setTitle("Review agent repair")
            .setMessage("Paste a standard Git unified diff for tracked text edits, new text files, text deletions, exact renames, exact copies, renames with text edits, copies with text edits, existing-file mode changes between 100644 and 100755, symlink create, retarget, delete, exact rename, and exact copy, a file and symlink type change emitted as a delete plus a create of the same path, Git binary patches for create, modify, delete, rename-and-edit, and copy-and-edit, exact binary renames, or a mode change combined with a binary edit. Creating an executable new file, copying a file, changing a file mode, changing a symlink, changing a path between a file and a symlink, or applying a binary patch requires an extra confirmation before apply. Use a clean repository and pause other agents that are editing it. No changes are made by checking the patch." +
                (failure?.let { "\n\nLinked failure: ${it.task} · ${android.text.format.DateFormat.format("yyyy-MM-dd HH:mm", it.startedAt)}" } ?: ""))
            .setView(input)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Check patch") { _, _ ->
                val parsed = ReviewedRepairPatch.parse(input.text.toString())
                val patch = parsed.getOrNull()
                if (patch == null) {
                    AlertDialog.Builder(this).setTitle("Patch rejected")
                        .setMessage(parsed.exceptionOrNull()?.message ?: "Invalid patch.")
                        .setPositiveButton("Close", null).show()
                } else if (repairReady()) {
                    runRepairPatch(patch, null, failure)
                }
            }
            .show()
    }

    private fun runRepairPatch(patch: ReviewedRepairPatch.Patch, expectedHead: String?, failure: TaskHistoryEntry?) {
        val applying = expectedHead != null
        val progress = AlertDialog.Builder(this)
            .setTitle(if (applying) "Applying reviewed repair" else "Checking repair patch")
            .setMessage(if (applying) "Rechecking the repository and applying the reviewed diff…" else "Checking Git HEAD, clean state, file types and patch applicability…")
            .setCancelable(false).show()
        val output = StringBuilder()
        repairRunner.run(ReviewedRepairPatch.command(patch, expectedHead), object : ProjectCommandRunner.Listener {
            override fun onOutput(text: String) {
                output.append(text)
                if (output.length > 12_000) output.delete(0, output.length - 12_000)
            }
            override fun onFinished(exitCode: Int?, error: String?) {
                if (isFinishing || isDestroyed) return
                progress.dismiss()
                val head = ReviewedRepairPatch.checkedHead(output.toString())
                if (error != null || exitCode != 0 || (!applying && head == null)) {
                    AlertDialog.Builder(this@ProjectIdeActivity)
                        .setTitle(if (applying) "Repair did not complete" else "Patch check failed")
                        .setMessage(DebugAssist.safeHistoryOutput(output.toString(), error).ifBlank { "Git returned exit code ${exitCode ?: "unavailable"}." })
                        .setPositiveButton("Close", null).show()
                    return
                }
                if (!applying && head != null) {
                    showCheckedRepairPatch(patch, head, failure)
                } else {
                    refreshGitChanges()
                    val result = AlertDialog.Builder(this@ProjectIdeActivity)
                        .setTitle("Repair applied")
                        .setMessage("The reviewed patch is now in the working tree, unstaged and uncommitted. Review Git changes, then verify the result.")
                        .setPositiveButton("Review changes") { _, _ -> switchPanel(WorkspacePanel.CHANGES) }
                    if (failure != null && expectedHead != null && TaskReproductionPolicy.canRerun(failure.task, failure.status)) {
                        result.setNeutralButton("Verify ${failure.task}") { _, _ ->
                            confirmRepairVerification(failure, patch, expectedHead)
                        }
                    } else {
                        result.setNeutralButton("Build/test") { _, _ -> switchPanel(WorkspacePanel.TASKS) }
                    }
                    result.show()
                }
            }
        })
    }

    private fun showCheckedRepairPatch(patch: ReviewedRepairPatch.Patch, head: String, failure: TaskHistoryEntry?) {
        val identity = TaskReproductionPolicy.repairIdentity(head, patch.text) ?: return
        val receipt = readRepairReview(identity)
        val preview = TextView(this).apply {
            val review = receipt?.let {
                val captured = it.response?.let { evidence ->
                    " · captured response ${evidence.verdict?.label ?: "without a single verdict"} · excerpt SHA-256 ${evidence.digest}"
                }.orEmpty()
                "${it.outcome.label} · ${it.reviewer.kind} session #${it.reviewer.id} · ${it.transport.label}$captured"
            } ?: "No peer review recorded"
            text = "Checked HEAD: $head\nPatch SHA-256: ${identity.digest}\n$review (advisory)\nOperations:\n${patch.changes.joinToString("\n") { it.description }}\n\n${patch.text}"
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        val reviewContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(actionItem("Verify signed reviewer assertion…") {
                SignedReviewDialog.show(this@ProjectIdeActivity) { verdict -> SignedReviewAssertion.repair(identity, verdict) }
            })
            addView(preview)
        }
        AlertDialog.Builder(this)
            .setTitle("Approve exact checked diff")
            .setView(ScrollView(this).apply { addView(reviewContent, ViewGroup.LayoutParams(-1, -2)) })
            .setNegativeButton("Cancel", null)
            .setNeutralButton("Peer review") { _, _ ->
                if (receipt == null) requestRepairPeerReview(patch, identity, failure)
                else showRepairReviewOutcome(patch, identity, failure, receipt)
            }
            .setPositiveButton("Apply patch") { _, _ ->
                if (receipt != null && receipt.outcome != RepairPeerReview.Outcome.APPROVED) {
                    AlertDialog.Builder(this).setTitle("Apply without reviewer approval?")
                        .setMessage("${receipt.outcome.label}. The review is advisory and does not replace your explicit approval.")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Apply checked patch") { _, _ -> if (repairReady()) confirmRepairFileOperations(patch, head, failure) }.show()
                } else if (repairReady()) confirmRepairFileOperations(patch, head, failure)
            }.show()
    }

    private fun confirmRepairFileOperations(patch: ReviewedRepairPatch.Patch, head: String, failure: TaskHistoryEntry?) {
        if (!patch.destructive) {
            runRepairPatch(patch, head, failure)
            return
        }
        val ops = patch.changes.filter { it.destructive }
        val executableNote = if (patch.changes.any { it.operation == ReviewedRepairPatch.Operation.CREATE_EXECUTABLE }) {
            "\n\nThe new file will be executable in the working tree. ClydeVibe does not run it."
        } else ""
        val copyNote = if (patch.changes.any { it.operation == ReviewedRepairPatch.Operation.COPY || it.operation == ReviewedRepairPatch.Operation.COPY_EDIT }) {
            "\n\nA copied file keeps the source file mode. The source file stays in place. ClydeVibe does not run copied files."
        } else ""
        val modeNote = if (patch.changes.any { it.operation == ReviewedRepairPatch.Operation.MODE || it.operation == ReviewedRepairPatch.Operation.MODE_EDIT }) {
            "\n\nA mode change updates the working-tree executable bit. ClydeVibe does not run the file."
        } else ""
        val binaryNote = if (patch.changes.any { it.binary }) {
            "\n\nA binary patch changes file bytes that are not shown as a text diff. ClydeVibe does not run the file."
        } else ""
        val symlinkNote = if (patch.changes.any { it.symlink || it.operation == ReviewedRepairPatch.Operation.RENAME || it.operation == ReviewedRepairPatch.Operation.COPY || it.operation == ReviewedRepairPatch.Operation.TYPECHANGE }) {
            "\n\nA symlink change creates, retargets, deletes, renames, or copies a relative link. An exact rename or copy keeps the source link target. A type change replaces a file with a symlink, or a symlink with a file, at the same path. Absolute targets and parent-directory targets are rejected."
        } else ""
        AlertDialog.Builder(this).setTitle("Confirm deletions, renames, copies, mode changes, symlink changes, binary patches, or executable creation")
            .setMessage(ops.joinToString("\n") { it.description } + executableNote + copyNote + modeNote + binaryNote + symlinkNote +
                "\n\nThe working tree will change. Git HEAD remains unchanged; nothing is committed or staged.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Confirm operations") { _, _ -> if (repairReady()) runRepairPatch(patch, head, failure) }.show()
    }

    private fun reviewAgent(session: TerminalSession) = RepairPeerReview.Agent(session.id, session.startedAtMs, session.kind.label)

    private fun requestRepairPeerReview(patch: ReviewedRepairPatch.Patch, identity: TaskReproductionPolicy.RepairIdentity, failure: TaskHistoryEntry?) {
        val prompt = RepairPeerReview.prompt(patch, identity)
        if (prompt == null) {
            AlertDialog.Builder(this).setTitle("Peer handoff unavailable")
                .setMessage("The exact diff may contain credential-like content, unsupported characters or excessive encoded length. Review it manually; no diff was sent.")
                .setPositiveButton("Back") { _, _ -> showCheckedRepairPatch(patch, identity.head, failure) }.show()
            return
        }
        val agents = diagnosisAgentSessions()
        if (agents.size < 2) {
            AlertDialog.Builder(this).setTitle("Two running agents required")
                .setMessage("Start a separate agent session and return to the checked patch. ClydeVibe will not label a self-review as independent.")
                .setPositiveButton("Back") { _, _ -> showCheckedRepairPatch(patch, identity.head, failure) }.show()
            return
        }
        fun labelAgent(agent: TerminalSession) = "${agent.kind.label} #${agent.id} · ${agent.displayTitle}"
        AlertDialog.Builder(this).setTitle("Select the agent that supplied this diff")
            .setItems(agents.map(::labelAgent).toTypedArray()) { _, index ->
                val author = agents.getOrNull(index) ?: return@setItems
                val reviewers = diagnosisAgentSessions().filter { RepairPeerReview.distinct(reviewAgent(author), reviewAgent(it)) }
                    .sortedBy { it.kind == author.kind }
                if (reviewers.isEmpty()) {
                    showCheckedRepairPatch(patch, identity.head, failure)
                    return@setItems
                }
                AlertDialog.Builder(this).setTitle("Select a separate reviewer")
                    .setItems(reviewers.map(::labelAgent).toTypedArray()) { _, which ->
                        val reviewer = reviewers.getOrNull(which) ?: return@setItems
                        val report = TextView(this).apply {
                            text = prompt
                            textSize = 12f
                            typeface = Typeface.MONOSPACE
                            setTextIsSelectable(true)
                            setPadding(dp(12), dp(10), dp(12), dp(10))
                        }
                        AlertDialog.Builder(this).setTitle("Review handoff · ${labelAgent(reviewer)}")
                            .setMessage("The exact diff is included as a single-line escaped string. Review it before inserting into an empty agent prompt. No Enter is sent and no agent output is read. The reviewer is not sandboxed by this handoff; the result is advisory.")
                            .setView(ScrollView(this).apply { addView(report) })
                            .setNegativeButton("Cancel") { _, _ -> showCheckedRepairPatch(patch, identity.head, failure) }
                            .setPositiveButton("Insert for review") { _, _ ->
                                val stillRunning = terminalService?.sessions?.any { it === reviewer && it.isRunning && !it.userClosed } == true
                                val authorRunning = terminalService?.sessions?.any { it === author && it.isRunning && !it.userClosed } == true
                                if (!stillRunning || !authorRunning || !RepairPeerReview.distinct(reviewAgent(author), reviewAgent(reviewer))) {
                                    Toast.makeText(this, "Agent sessions changed; select them again.", Toast.LENGTH_LONG).show()
                                    return@setPositiveButton
                                }
                                val requested = RepairPeerReview.Receipt(identity, reviewAgent(author), reviewAgent(reviewer),
                                    System.currentTimeMillis(), RepairPeerReview.Outcome.REQUESTED, RepairPeerReview.Transport.QUEUED)
                                writeRepairReview(requested)
                                terminalService?.setActiveSession(reviewer)
                                reviewer.pasteWithTransportReceipt(prompt) { success ->
                                    RepairPeerReview.updateTransport(readRepairReview(identity), requested, success)?.let { updated ->
                                        writeRepairReview(updated)
                                        if (!isDestroyed && !isFinishing) Toast.makeText(this,
                                            if (success) "Local PTY write confirmed. Check the prompt and press Enter yourself." else
                                                "PTY delivery is unconfirmed. Check the agent prompt before retrying or submitting.", Toast.LENGTH_LONG).show()
                                    }
                                }
                                startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
                                Toast.makeText(this, "Review prompt queued; check delivery in the agent terminal before submitting.", Toast.LENGTH_LONG).show()
                            }.show()
                    }.setNegativeButton("Cancel") { _, _ -> showCheckedRepairPatch(patch, identity.head, failure) }.show()
            }.setNegativeButton("Cancel") { _, _ -> showCheckedRepairPatch(patch, identity.head, failure) }.show()
    }

    private fun readRepairReview(identity: TaskReproductionPolicy.RepairIdentity): RepairPeerReview.Receipt? = runCatching {
        val item = JSONObject(getSharedPreferences("repair_peer_review", MODE_PRIVATE).getString(projectRoot.absolutePath, null) ?: return@runCatching null)
        if (item.optString("head") != identity.head || item.optString("digest") != identity.digest) return@runCatching null
        fun agent(prefix: String) = RepairPeerReview.Agent(item.getInt(prefix + "Id"), item.getLong(prefix + "Start"), item.getString(prefix + "Kind"))
        val author = agent("author")
        val reviewer = agent("reviewer")
        if (!RepairPeerReview.distinct(author, reviewer)) return@runCatching null
        val response = RepairPeerReview.restoreResponse(
            item.optString("responseDigest"), item.optString("responseExcerpt"),
            item.optString("responseVerdict"), item.optLong("responseCapturedAt"), identity,
        )
        RepairPeerReview.Receipt(identity, author, reviewer, item.getLong("requestedAt"), RepairPeerReview.Outcome.valueOf(item.getString("outcome")),
            runCatching { RepairPeerReview.Transport.valueOf(item.optString("transport")) }.getOrDefault(RepairPeerReview.Transport.LEGACY),
            response)
    }.getOrNull()

    private fun writeRepairReview(receipt: RepairPeerReview.Receipt) {
        val item = JSONObject().apply {
            put("head", receipt.identity.head); put("digest", receipt.identity.digest)
            put("requestedAt", receipt.requestedAt); put("outcome", receipt.outcome.name); put("transport", receipt.transport.name)
            put("authorId", receipt.author.id); put("authorStart", receipt.author.startedAt); put("authorKind", receipt.author.kind)
            put("reviewerId", receipt.reviewer.id); put("reviewerStart", receipt.reviewer.startedAt); put("reviewerKind", receipt.reviewer.kind)
            receipt.response?.let { evidence ->
                put("responseDigest", evidence.digest)
                put("responseExcerpt", evidence.excerpt)
                put("responseCapturedAt", evidence.capturedAt)
                evidence.verdict?.let { put("responseVerdict", it.name) }
            }
        }
        getSharedPreferences("repair_peer_review", MODE_PRIVATE).edit().putString(projectRoot.absolutePath, item.toString()).apply()
    }

    private fun showRepairReviewOutcome(patch: ReviewedRepairPatch.Patch, identity: TaskReproductionPolicy.RepairIdentity,
                                        failure: TaskHistoryEntry?, receipt: RepairPeerReview.Receipt) {
        val outcomes = listOf(RepairPeerReview.Outcome.APPROVED, RepairPeerReview.Outcome.CHANGES, RepairPeerReview.Outcome.INCONCLUSIVE)
        val actions = outcomes.map { it.label } + listOf("Capture reviewer response", "Request new peer review")
        AlertDialog.Builder(this).setTitle("Record personally reviewed outcome (advisory)")
            .setItems(actions.toTypedArray()) { _, index ->
                when {
                    index == outcomes.size -> captureRepairReviewResponse(patch, identity, failure, receipt)
                    index == outcomes.size + 1 -> requestRepairPeerReview(patch, identity, failure)
                    else -> {
                        outcomes.getOrNull(index)?.let { outcome ->
                            val updated = RepairPeerReview.updateOutcome(readRepairReview(identity), receipt, outcome)
                            if (updated != null) writeRepairReview(updated)
                            else Toast.makeText(this, "Review request changed. Reopen the current receipt before recording an outcome.", Toast.LENGTH_LONG).show()
                        }
                        showCheckedRepairPatch(patch, identity.head, failure)
                    }
                }
            }.setNegativeButton("Back") { _, _ -> showCheckedRepairPatch(patch, identity.head, failure) }.show()
    }

    private fun captureRepairReviewResponse(patch: ReviewedRepairPatch.Patch, identity: TaskReproductionPolicy.RepairIdentity,
                                            failure: TaskHistoryEntry?, receipt: RepairPeerReview.Receipt) {
        val reviewer = terminalService?.sessions?.firstOrNull {
            it.id == receipt.reviewer.id && it.startedAtMs == receipt.reviewer.startedAt &&
                it.kind.label == receipt.reviewer.kind && it.isRunning && !it.userClosed
        }
        if (reviewer == null) {
            Toast.makeText(this, "The reviewer session is no longer available. Captured response was not recorded.", Toast.LENGTH_LONG).show()
            showRepairReviewOutcome(patch, identity, failure, receipt)
            return
        }
        val transcript = synchronized(reviewer.emulator.lock) {
            val end = (reviewer.emulator.totalLines() - 1).coerceAtLeast(0)
            val start = (reviewer.emulator.totalLines() - TerminalService.SCROLLBACK_LINES).coerceAtLeast(0)
            reviewer.emulator.getText(start, 0, end, (reviewer.emulator.cols - 1).coerceAtLeast(0))
        }
        val handoff = RepairPeerReview.prompt(patch, identity)
        val evidence = handoff?.let { RepairPeerReview.captureResponse(transcript, identity, System.currentTimeMillis(), it) }
        val updated = evidence?.let { RepairPeerReview.attachResponse(readRepairReview(identity), receipt, it) }
        if (updated == null) {
            Toast.makeText(this, "Reviewer output did not cite the checked HEAD and patch digest outside the handoff prompt. Nothing was recorded.", Toast.LENGTH_LONG).show()
            showRepairReviewOutcome(patch, identity, failure, receipt)
            return
        }
        writeRepairReview(updated)
        AlertDialog.Builder(this).setTitle("Captured reviewer response (advisory)")
            .setMessage("This excerpt is bound to the checked patch identity. It does not prove the reviewer is independent, and it does not approve applying the patch.\n\n${updated.response?.verdict?.label ?: "No single verdict line was found."}\nExcerpt SHA-256: ${updated.response?.digest}")
            .setPositiveButton("Back") { _, _ -> showCheckedRepairPatch(patch, identity.head, failure) }
            .show()
    }

    private fun confirmRepairVerification(failure: TaskHistoryEntry, patch: ReviewedRepairPatch.Patch, head: String) {
        val identity = TaskReproductionPolicy.repairIdentity(head, patch.text) ?: return
        AlertDialog.Builder(this)
            .setTitle("Verify reviewed repair?")
            .setMessage("Re-run the project's configured ${failure.task} after checking HEAD and the presence of the reviewed patch. The task may generate files. Other changes may affect the result; an exit code of zero does not prove the defect is fixed.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Verify") { _, _ ->
                if (activeTaskName != null) {
                    Toast.makeText(this, "Stop the current IDE task before verification.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                launchProjectCommand(failure.task, reproductionOf = failure.id, repair = identity,
                    verificationPrefix = ReviewedRepairPatch.verificationPrefix(patch, head))
            }.show()
    }

    private fun showCheckpointDialog() {
        val input = EditText(this).apply {
            hint = "Before the next change"
            setSingleLine(true)
            setText("Before next change")
        }
        AlertDialog.Builder(this).setTitle("Create Git checkpoint")
            .setMessage("Save tracked and untracked changes using ClydeVibe’s Git checkpoint helper?")
            .setView(input)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Checkpoint") { _, _ ->
                val note = input.text.toString().trim().ifBlank { "Before next change" }
                runGitAction("clydevibe-git checkpoint ${shellQuote(note)}")
            }.show()
    }

    private fun showRestoreCheckpointDialog() {
        val input = EditText(this).apply { hint = "Type RESTORE"; setSingleLine(true) }
        AlertDialog.Builder(this).setTitle("Restore latest checkpoint")
            .setMessage("This reapplies the most recent checkpoint. Type RESTORE to continue.")
            .setView(input)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Restore") { _, _ ->
                if (input.text.toString().trim() == "RESTORE") runGitAction("printf 'RESTORE\\n' | clydevibe-git restore")
                else Toast.makeText(this, "Type RESTORE to confirm.", Toast.LENGTH_SHORT).show()
            }.show()
    }

    private fun runGitAction(command: String) {
        gitDiffText?.text = "Running Git command…"
        val output = StringBuilder()
        gitRunner.run(command, object : ProjectCommandRunner.Listener {
            override fun onOutput(text: String) {
                output.append(text)
                gitDiffText?.text = boundedText(output.toString())
            }
            override fun onFinished(exitCode: Int?, error: String?) {
                refreshGitChanges()
                gitDiffText?.text = error ?: output.toString().ifBlank { "Git command finished with exit code $exitCode." }
            }
        })
    }

    private fun taskPanelView(): View {
        val root = panelSurface()
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            addView(label("Build and test", 16f, 0xff83cfff.toInt()), LinearLayout.LayoutParams(0, -2, 1f))
            addView(button("Build") { launchTask("build") })
            addView(button("Test") { launchTask("test") })
            addView(button("Stop") {
                taskRunner.stop()
                finishActiveTask(null, "Stopped")
                taskStatus?.text = "Stopped"
            })
            addView(button("Clear") { taskOutput?.text = "" })
        }
        root.addView(header, LinearLayout.LayoutParams(-1, dp(48)))
        root.addView(actionItem("Workflow recipes") { showWorkflowRecipes() }, LinearLayout.LayoutParams(-1, dp(36)))
        root.addView(actionItem("Workspace resources") {
            val sample = WorkspaceResourceContext.collect(this, projectRoot)
            AlertDialog.Builder(this).setTitle("Current workspace resources")
                .setMessage(WorkspaceResourceContext.describe(sample) + "\n\nHost-wide point-in-time readings, not per-agent usage.")
                .setPositiveButton("Close", null).show()
        }, LinearLayout.LayoutParams(-1, dp(36)))
        root.addView(actionItem("Regression watch") { showRegressionWatch() }, LinearLayout.LayoutParams(-1, dp(36)))
        root.addView(actionItem("Workflow change budget") { editWorkflowChangeBudget() }, LinearLayout.LayoutParams(-1, dp(36)))
        root.addView(actionItem("Tool capture settings") { editRunToolCapture() }, LinearLayout.LayoutParams(-1, dp(36)))
        root.addView(actionItem("Required system tools") { editRequiredRunTools() }, LinearLayout.LayoutParams(-1, dp(36)))
        root.addView(label("Recent runs", 11f, 0xff91a4b8.toInt()).apply {
            setPadding(dp(10), dp(4), dp(10), dp(2))
        })
        val historyScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            taskHistoryContainer = LinearLayout(this@ProjectIdeActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
            }
            addView(taskHistoryContainer)
        }
        root.addView(historyScroll, LinearLayout.LayoutParams(-1, dp(42)))
        renderTaskHistory()
        taskStatus = label("Choose Build or Test to run a project task.", 12f, 0xffa9b8c9.toInt()).apply {
            setPadding(dp(10), dp(5), dp(10), dp(5))
        }
        root.addView(taskStatus)
        root.addView(actionItem("Prepare agent diagnosis") { copyLatestFailureDiagnosis() },
            LinearLayout.LayoutParams(-1, dp(36)))
        val artifactHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            addView(label("Build artifacts", 11f, 0xff91a4b8.toInt()), LinearLayout.LayoutParams(0, -2, 1f))
            addView(actionItem("Release Lab") { showReleaseLab() })
            addView(actionItem("Refresh") { refreshArtifacts() })
        }
        root.addView(artifactHeader, LinearLayout.LayoutParams(-1, dp(34)))
        val artifactScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            artifactRows = LinearLayout(this@ProjectIdeActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
            }
            addView(artifactRows)
        }
        root.addView(artifactScroll, LinearLayout.LayoutParams(-1, dp(42)))
        renderArtifacts()
        taskOutput = outputText("")
        val outputScroll = ScrollView(this).apply { addView(taskOutput) }
        root.addView(outputScroll, LinearLayout.LayoutParams(-1, 0, 1f))
        return root
    }

    private fun previewPanelView(): View {
        val root = panelSurface()
        val titleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            addView(label("Project preview", 16f, 0xff83cfff.toInt()), LinearLayout.LayoutParams(0, -2, 1f))
            addView(button("Back") { if (previewWebView?.canGoBack() == true) previewWebView?.goBack() })
            addView(button("Reload") { loadPreview() })
            addView(button("Source") { showPreviewSourceCandidates() })
            addView(button("Inspect") { beginPreviewPointInspection() })
        }
        root.addView(titleRow, LinearLayout.LayoutParams(-1, dp(44)))
        previewUrlField = EditText(this).apply {
            setSingleLine(true)
            textSize = 12f
            val detectedCommand = detectPreviewCommand()
            val detectedPort = Regex("(?:--port(?:=|\\s)|\\s-p\\s)(\\d{4,5})").find(detectedCommand)?.groupValues?.getOrNull(1)
                ?: when {
                    detectedCommand.contains("http.server 8000") -> "8000"
                    detectedCommand.contains("start") -> "3000"
                    else -> "5173"
                }
            hint = "http://127.0.0.1:$detectedPort"
            setText("http://127.0.0.1:$detectedPort")
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_GO
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_GO) { loadPreview(); true } else false
            }
        }
        val urlRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(previewUrlField, LinearLayout.LayoutParams(0, dp(44), 1f))
            addView(button("Connect") { loadPreview() })
        }
        root.addView(urlRow, LinearLayout.LayoutParams(-1, dp(44)))
        previewCommandField = EditText(this).apply {
            setSingleLine(true)
            textSize = 12f
            hint = "Dev server command"
            setText(detectPreviewCommand())
        }
        val commandRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(previewCommandField, LinearLayout.LayoutParams(0, dp(44), 1f))
            addView(button("Start server") { startPreviewServer() })
            addView(button("Stop") {
                previewRunner.stop()
                appendTo(previewLog, "\nPreview server stopped.\n")
            })
        }
        root.addView(commandRow, LinearLayout.LayoutParams(-1, dp(44)))
        previewLog = outputText("Connect to an existing server, or start the detected project command.").apply {
            textSize = 11f
            setPadding(dp(8), dp(4), dp(8), dp(4))
            maxLines = 4
        }
        root.addView(previewLog, LinearLayout.LayoutParams(-1, dp(64)))
        previewWebView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                    previewPointInspectActive = false
                }
            }
            setBackgroundColor(0xfff4f5f7.toInt())
            setOnTouchListener { view, event ->
                if (!previewPointInspectActive) return@setOnTouchListener false
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> true
                    MotionEvent.ACTION_UP -> {
                        previewPointInspectActive = false
                        val webView = view as WebView
                        val urlAtTap = webView.url.orEmpty()
                        // elementFromPoint uses viewport CSS pixels. Do not add scroll offsets.
                        val scale = webView.scale.takeIf { it > 0f } ?: 1f
                        val cssX = (event.x / scale).toInt()
                        val cssY = (event.y / scale).toInt()
                        inspectPreviewPoint(webView, urlAtTap, cssX, cssY, event.x, event.y)
                        true
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        previewPointInspectActive = false
                        true
                    }
                    else -> true
                }
            }
        }
        root.addView(previewWebView, LinearLayout.LayoutParams(-1, 0, 1f))
        return root
    }

    private fun parsePreviewPointJson(raw: String?): JSONObject? = runCatching {
        if (raw.isNullOrBlank() || raw == "null" || raw.length > 4096) return null
        when (val decoded = JSONTokener(raw).nextValue()) {
            is String -> JSONObject(decoded)
            is JSONObject -> decoded
            else -> null
        }
    }.getOrNull()

    private fun beginPreviewPointInspection() {
        val webView = previewWebView
        if (webView == null) {
            Toast.makeText(this, "Preview is not ready.", Toast.LENGTH_SHORT).show()
            return
        }
        previewPointInspectActive = true
        Toast.makeText(
            this,
            "Tap the preview once. The tap will not navigate.",
            Toast.LENGTH_LONG,
        ).show()
    }

    private fun inspectPreviewPoint(
        webView: WebView,
        urlAtTap: String,
        cssX: Int,
        cssY: Int,
        viewX: Float,
        viewY: Float,
    ) {
        val script = """
            (function(x, y) {
              var el = document.elementFromPoint(x, y);
              if (!el) return JSON.stringify({tag:'',id:'',text:''});
              var id = String(el.id || '');
              if (id.length > 128) id = '';
              var text = (el.innerText || el.textContent || '').replace(/\s+/g, ' ').trim();
              if (text.length > 80) text = text.substring(0, 80);
              var payload = {tag: String(el.tagName || '').toLowerCase(), id: id, text: text};
              var rect = el.getBoundingClientRect();
              function finiteNumber(value) {
                return (typeof value === 'number' && isFinite(value)) ? value : null;
              }
              var left = finiteNumber(rect.left);
              var top = finiteNumber(rect.top);
              var width = finiteNumber(rect.width);
              var height = finiteNumber(rect.height);
              if (left !== null && top !== null && width !== null && height !== null) {
                payload.bounds = {left: left, top: top, width: width, height: height};
              }
              return JSON.stringify(payload);
            })($cssX, $cssY)
        """.trimIndent()
        webView.evaluateJavascript(script) { raw ->
            if (webView.url.orEmpty() != urlAtTap) {
                return@evaluateJavascript
            }
            runOnUiThread { showPreviewPointInspectionResult(urlAtTap, raw, cssX, cssY, viewX, viewY) }
        }
    }

    private fun showPreviewPointInspectionResult(
        previewUrl: String,
        rawJson: String?,
        cssX: Int,
        cssY: Int,
        viewX: Float,
        viewY: Float,
    ) {
        val parsed = parsePreviewPointJson(rawJson)
        val tag = parsed?.optString("tag").orEmpty().takeIf { it.length <= 32 }.orEmpty().ifBlank { "(none)" }
        val elementId = parsed?.optString("id").orEmpty().takeIf { it.length <= 128 }.orEmpty()
        val text = parsed?.optString("text").orEmpty().take(80).ifBlank { "(none)" }
        val mapping = elementId.takeIf { it.isNotEmpty() }?.let { id ->
            PreviewPointInspection.mapElementId(projectRoot, previewUrl, id, tag)
        }
        val coordText = "Tap CSS $cssX,$cssY (view ${viewX.toInt()},${viewY.toInt()})"
        val viewportBounds = PreviewPointInspection.parseHitElementViewportBounds(parsed)
        val boundsText = viewportBounds?.let { bounds ->
            "Element bounds (viewport CSS px): left=${bounds.left}, top=${bounds.top}, " +
                "width=${bounds.width}, height=${bounds.height}"
        } ?: "Element bounds were unavailable."
        val limitation =
            "This does not map every rendered pixel, dynamic route, or generated page."
        val boundsLimitation =
            "Bounds are viewport CSS pixels and are not a source mapping."
        val body = buildString {
            appendLine("Tag: $tag")
            appendLine("Id: ${elementId.ifBlank { "(none)" }}")
            appendLine("Text: $text")
            appendLine(coordText)
            appendLine(boundsText)
            appendLine()
            if (mapping != null) {
                append("Mapped to ${mapping.sourceRelative} line ${mapping.line}.")
            } else {
                append("This rendered point is not mapped to a unique local source id.")
            }
            appendLine()
            appendLine(limitation)
            append(boundsLimitation)
        }
        val builder = AlertDialog.Builder(this)
            .setTitle("Preview point")
            .setMessage(body)
            .setNegativeButton("Close", null)
        if (mapping != null) {
            val file = PreviewSourceNavigation.resolve(projectRoot, mapping.sourceRelative)
            builder.setPositiveButton("Open source") { _, _ ->
                val current = PreviewPointInspection.mapElementId(projectRoot, previewUrl, elementId, tag)
                if (file == null || current != mapping) {
                    Toast.makeText(this, "Mapped source changed or is unavailable.", Toast.LENGTH_SHORT).show()
                } else {
                    runEditorAction { openFile(file, mapping.line) }
                }
            }
        }
        builder.show()
    }

    private fun showPreviewSourceCandidates() {
        val url = previewWebView?.url.orEmpty()
        val candidates = PreviewSourceNavigation.candidates(projectRoot, url)
        if (candidates.isEmpty()) {
            AlertDialog.Builder(this).setTitle("No direct preview source")
                .setMessage("Only existing local text files, directory index pages, and bounded existing route files can be offered. A numeric or UUID path segment is matched only when exactly one [param] file or directory exists. This does not map rendered preview pixels or a running framework router. Remote URLs and generated assets may not correspond to one source file.")
                .setNegativeButton("Close", null)
                .setPositiveButton("Find project source") { _, _ -> showProjectIntelligence() }.show()
            return
        }
        val primaryRelative = candidates.first()
        val primary = PreviewSourceNavigation.resolve(projectRoot, primaryRelative)
        val primaryText = primary?.takeIf { it.length() <= 512 * 1024 }?.let { source ->
            runCatching { String(source.readBytes(), Charsets.UTF_8) }.getOrNull()
        }
        val linked = if (primary != null && primaryText != null) {
            when (primary.extension.lowercase()) {
                "css" -> PreviewSourceNavigation.linkedCssCandidates(projectRoot, primaryRelative, primaryText)
                "html", "htm" -> PreviewSourceNavigation.linkedCandidates(projectRoot, primaryRelative, primaryText)
                else -> emptyList()
            }
        } else emptyList()
        val mapped = linkedSetOf<String>()
        fun collectMap(relative: String, text: String) {
            if (mapped.size >= 40) return
            PreviewSourceNavigation.sourceMapCandidates(projectRoot, relative, text).forEach { candidate ->
                if (mapped.size < 40) mapped += candidate
            }
        }
        if (primary != null && primaryText != null && primary.extension.lowercase() in PreviewSourceNavigation.mappedExtensions()) {
            collectMap(primaryRelative, primaryText)
        }
        for (relative in linked) {
            if (mapped.size >= 40) break
            val file = PreviewSourceNavigation.resolve(projectRoot, relative) ?: continue
            if (file.extension.lowercase() !in PreviewSourceNavigation.mappedExtensions() || file.length() > 512 * 1024) continue
            val text = runCatching { String(file.readBytes(), Charsets.UTF_8) }.getOrNull() ?: continue
            collectMap(relative, text)
        }
        val builder = AlertDialog.Builder(this).setTitle("Possible preview source")
            .setItems(candidates.toTypedArray()) { _, index ->
                val file = PreviewSourceNavigation.resolve(projectRoot, candidates[index])
                if (file == null) Toast.makeText(this, "Source candidate changed or is unavailable.", Toast.LENGTH_SHORT).show()
                else runEditorAction { openFile(file) }
            }.setNegativeButton("Cancel", null)
        if (linked.isNotEmpty()) builder.setNeutralButton("Linked local assets") { _, _ ->
            AlertDialog.Builder(this).setTitle("Linked local assets")
                .setMessage("Existing local text files referenced by $primaryRelative. No scripts were executed.")
                .setItems(linked.toTypedArray()) { _, index ->
                    val file = PreviewSourceNavigation.resolve(projectRoot, linked[index])
                    if (file == null) Toast.makeText(this, "Asset candidate changed or is unavailable.", Toast.LENGTH_SHORT).show()
                    else runEditorAction { openFile(file) }
                }.setNegativeButton("Close", null).show()
        }
        val generatedMapRelative = primaryRelative.takeIf {
            primary != null && primaryText != null &&
                primary.extension.lowercase() in PreviewSourceNavigation.mappedExtensions() &&
                PreviewSourceNavigation.hasUsableLocalSourceMap(projectRoot, it, primaryText)
        }
        if (generatedMapRelative != null) {
            builder.setPositiveButton("Map generated position") { _, _ ->
                promptMapGeneratedPosition(generatedMapRelative, primaryText!!)
            }
        } else if (mapped.isNotEmpty()) {
            builder.setPositiveButton("Source map files") { _, _ ->
                showSourceMapFileList(mapped)
            }
        }
        if (mapped.isNotEmpty() && generatedMapRelative != null && linked.isEmpty()) {
            builder.setNeutralButton("Source map files") { _, _ -> showSourceMapFileList(mapped) }
        }
        builder.show()
    }

    private fun sourceMapUserLimitationText(): String =
        "Maps a 1-based line and column in the generated file through a local source map. " +
            "It does not map rendered preview pixels, WebView touch points, or dynamic routes."

    private fun showSourceMapFileList(mapped: Set<String>) {
        AlertDialog.Builder(this).setTitle("Source map files")
            .setMessage(
                "Existing local text files listed by a local source map. ${sourceMapUserLimitationText()} No scripts were executed."
            )
            .setItems(mapped.toTypedArray()) { _, index ->
                val file = PreviewSourceNavigation.resolve(projectRoot, mapped.elementAt(index))
                if (file == null) Toast.makeText(this, "Source map candidate changed or is unavailable.", Toast.LENGTH_SHORT).show()
                else runEditorAction { openFile(file) }
            }.setNegativeButton("Close", null).show()
    }

    private fun promptMapGeneratedPosition(sourceRelative: String, content: String, defaultLine: Int? = null, defaultColumn: Int? = null) {
        val lineField = EditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            hint = "Generated line (1-based)"
            defaultLine?.let { setText(it.toString()) }
        }
        val columnField = EditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            hint = "Generated column (1-based)"
            defaultColumn?.let { setText(it.toString()) }
        }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(label("Generated file: $sourceRelative", 12f, 0xff91a4b8.toInt()))
            addView(lineField, LinearLayout.LayoutParams(-1, dp(48)))
            addView(columnField, LinearLayout.LayoutParams(-1, dp(48)))
        }
        AlertDialog.Builder(this).setTitle("Map generated position")
            .setMessage(sourceMapUserLimitationText())
            .setView(body)
            .setNegativeButton("Cancel", null)
            .setNeutralButton("Source map files") { _, _ ->
                val mappedFiles = PreviewSourceNavigation.sourceMapCandidates(projectRoot, sourceRelative, content)
                if (mappedFiles.isEmpty()) {
                    Toast.makeText(this, "No local source map files are available.", Toast.LENGTH_SHORT).show()
                } else {
                    showSourceMapFileList(mappedFiles.toSet())
                }
            }
            .setPositiveButton("Map") { _, _ ->
                val line = lineField.text.toString().trim().toIntOrNull()
                val column = columnField.text.toString().trim().toIntOrNull()
                if (line == null || column == null) {
                    Toast.makeText(this, "Enter a 1-based line and column.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                applyGeneratedPositionMapping(sourceRelative, content, line, column)
            }.show()
    }

    private fun applyGeneratedPositionMapping(sourceRelative: String, content: String, line: Int, column: Int) {
        val mapped = PreviewSourceNavigation.mapGeneratedPosition(projectRoot, sourceRelative, content, line, column)
        if (mapped == null) {
            Toast.makeText(this, "That generated line and column could not be mapped.", Toast.LENGTH_LONG).show()
            return
        }
        val file = PreviewSourceNavigation.resolve(projectRoot, mapped.sourceRelative)
        if (file == null) {
            Toast.makeText(this, "Mapped source file is unavailable.", Toast.LENGTH_LONG).show()
            return
        }
        runEditorAction { openFile(file, mapped.line, mapped.column) }
    }

    private fun mapEditorCursorToOriginalSource() {
        val file = activeFile ?: run {
            Toast.makeText(this, "Open a generated file with a local source map first.", Toast.LENGTH_SHORT).show()
            return
        }
        val relative = runCatching { file.relativeTo(projectRoot).invariantSeparatorsPath }.getOrNull() ?: run {
            Toast.makeText(this, "Could not resolve the open file in this project.", Toast.LENGTH_SHORT).show()
            return
        }
        val text = editor.text.toString()
        if (text != savedText) {
            Toast.makeText(this, "Save the generated file before mapping the cursor.", Toast.LENGTH_LONG).show()
            return
        }
        if (file.extension.lowercase() !in PreviewSourceNavigation.mappedExtensions() ||
            !PreviewSourceNavigation.hasUsableLocalSourceMap(projectRoot, relative, text)
        ) {
            Toast.makeText(this, "The open file does not have a usable local source map.", Toast.LENGTH_LONG).show()
            return
        }
        val cursor = editor.selectionStart.coerceAtLeast(0).coerceAtMost(text.length)
        val before = text.substring(0, cursor)
        val line = before.count { it == '\n' } + 1
        val column = cursor - before.lastIndexOf('\n')
        applyGeneratedPositionMapping(relative, text, line, column)
    }

    private fun loadPreview() {
        val field = previewUrlField ?: return
        val raw = field.text.toString().trim()
        if (raw.isBlank()) {
            Toast.makeText(this, "Enter a preview URL or localhost port.", Toast.LENGTH_SHORT).show()
            return
        }
        val normalized = if (raw.contains("://")) raw else "http://$raw"
        val uri = runCatching { Uri.parse(normalized) }.getOrNull()
        val host = uri?.host
        if (uri == null || uri.scheme !in setOf("http", "https") || host.isNullOrBlank()) {
            Toast.makeText(this, "Use an http:// or https:// preview URL.", Toast.LENGTH_LONG).show()
            return
        }
        if (uri.scheme == "http" && host.lowercase() !in setOf("localhost", "127.0.0.1")) {
            Toast.makeText(this, "HTTP previews are limited to localhost. Use HTTPS for a remote server.", Toast.LENGTH_LONG).show()
            return
        }
        field.setText(uri.toString())
        previewWebView?.loadUrl(uri.toString())
    }

    private fun startPreviewServer() {
        if (activeFile != null && editor.text.toString() != savedText) {
            AlertDialog.Builder(this).setTitle("Unsaved changes")
                .setMessage("Save your edits before starting the preview server?")
                .setNegativeButton("Cancel", null)
                .setNeutralButton("Use saved files") { _, _ -> startPreviewServerNow() }
                .setPositiveButton("Save and start") { _, _ -> if (saveCurrent()) startPreviewServerNow() }
                .show()
            return
        }
        startPreviewServerNow()
    }

    private fun startPreviewServerNow() {
        val command = previewCommandField?.text?.toString()?.trim().orEmpty()
        if (command.isBlank()) {
            Toast.makeText(this, "Enter a dev server command first.", Toast.LENGTH_LONG).show()
            previewCommandField?.requestFocus()
            return
        }
        showPanel(WorkspacePanel.PREVIEW)
        appendTo(previewLog, "\nStarting: $command\n")
        val serverOutput = StringBuilder()
        previewRunner.run(command, object : ProjectCommandRunner.Listener {
            override fun onOutput(text: String) {
                appendTo(previewLog, text)
                serverOutput.append(text)
                if (serverOutput.length > 12_000) serverOutput.delete(0, serverOutput.length - 12_000)
                val announced = Regex("https?://(?:localhost|127\\.0\\.0\\.1|0\\.0\\.0\\.0):[0-9]{2,5}")
                    .find(serverOutput.toString())?.value
                if (announced != null) {
                    val localAddress = announced.replace("localhost", "127.0.0.1").replace("0.0.0.0", "127.0.0.1")
                    previewUrlField?.setText(localAddress)
                    previewWebView?.loadUrl(localAddress)
                }
            }
            override fun onFinished(exitCode: Int?, error: String?) {
                appendTo(previewLog, error ?: "\nServer command exited ($exitCode).\n")
            }
        })
        previewWebView?.postDelayed({ loadPreview() }, 1800)
    }

    private fun detectPreviewCommand(): String {
        val packageJson = File(projectRoot, "package.json")
        if (packageJson.isFile) {
            val scripts = runCatching { JSONObject(packageJson.readText()).optJSONObject("scripts") }.getOrNull()
            val manager = when {
                File(projectRoot, "pnpm-lock.yaml").exists() -> "pnpm"
                File(projectRoot, "yarn.lock").exists() -> "yarn"
                else -> "npm"
            }
            if (scripts?.has("dev") == true) return when (manager) {
                    "npm" -> "npm run dev -- --host 0.0.0.0"
                    else -> "$manager dev --host 0.0.0.0"
                }
            if (scripts?.has("start") == true) return when (manager) {
                    "npm" -> "npm start -- --host 0.0.0.0"
                    else -> "$manager start --host 0.0.0.0"
                }
        }
        return if (File(projectRoot, "index.html").isFile) "python3 -m http.server 8000 --bind 0.0.0.0" else ""
    }

    private fun readWorkflowRecipes(): List<WorkflowRecipe.Recipe> =
        WorkflowRecipeStore.read(this, projectRoot.absolutePath)

    private fun writeWorkflowRecipes(recipes: List<WorkflowRecipe.Recipe>) {
        val previous = readWorkflowRecipes()
        val bounded = recipes.take(WorkflowRecipe.MAX_RECIPES)
        WorkflowRecipeStore.write(this, projectRoot.absolutePath, bounded)
        runCatching { WorkflowReminderScheduler.rescheduleProject(this, projectRoot.absolutePath, previous, bounded) }
        armedWorkflowRun?.let { arm ->
            if (!WorkflowForegroundArmPolicy.configurationMatches(arm, projectRoot.absolutePath,
                    bounded.firstOrNull { it.id == arm.recipeId })) armedWorkflowRun = null
        }
        foregroundWorkflowEventDueAt.entries.removeAll { (key, dueAt) ->
            val recipeId = key.substringAfter('\u0000', "")
            bounded.none { it.id == recipeId && it.trigger?.kind != WorkflowReviewTrigger.Kind.SCHEDULED &&
                it.trigger?.dueAt == dueAt }
        }
    }

    private fun showWorkflowRecipes() {
        val recipes = readWorkflowRecipes()
        val now = System.currentTimeMillis()
        val actions = recipes.map { recipe ->
            "${recipe.name}  ·  ${recipe.steps.joinToString(" → ") { task -> WorkflowRecipe.label(task) }}" +
                (if (recipe.reviewBetweenSteps) " · Review gates" else "") +
                (recipe.trigger?.let { if (it.isDue(now)) " · Review due" else " · ${it.kind.label}" }.orEmpty())
        } + "New recipe…"
        AlertDialog.Builder(this).setTitle("Workflow recipes")
            .setItems(actions.toTypedArray()) { _, index ->
                if (index == recipes.size) {
                    if (recipes.size >= WorkflowRecipe.MAX_RECIPES) Toast.makeText(this, "Remove a recipe before adding another.", Toast.LENGTH_SHORT).show()
                    else editWorkflowRecipe(null)
                } else recipes.getOrNull(index)?.let { recipe ->
                    val choices = mutableListOf("Dry run (no execution)", "Review and run", "Edit steps", "Delete recipe", "Review trigger")
                    if (recipe.trigger != null) choices += "Arm one foreground run"
                    if (armedWorkflowRun?.recipeId == recipe.id) choices += "Disarm pending run"
                    if (recipe.trigger?.isDue(System.currentTimeMillis()) == true) choices += "Dismiss due reminder"
                    AlertDialog.Builder(this).setTitle(recipe.name).setItems(choices.toTypedArray()) { _, option ->
                        when (choices.getOrNull(option)) {
                            "Dry run (no execution)" -> showWorkflowDryRun(recipe)
                            "Review and run" -> confirmWorkflowRecipe(recipe)
                            "Edit steps" -> editWorkflowRecipe(recipe)
                            "Delete recipe" -> AlertDialog.Builder(this).setTitle("Delete recipe?")
                                .setMessage("Remove this saved sequence? No project files or task history will be deleted.")
                                .setNegativeButton("Cancel", null)
                                .setPositiveButton("Delete") { _, _ -> writeWorkflowRecipes(readWorkflowRecipes().filterNot { it.id == recipe.id }); showWorkflowRecipes() }.show()
                            "Review trigger" -> configureWorkflowReviewTrigger(recipe.id)
                            "Arm one foreground run" -> armWorkflowRecipe(recipe)
                            "Disarm pending run" -> { disarmWorkflowRun("The armed run was cleared."); showWorkflowRecipes() }
                            "Dismiss due reminder" -> { acknowledgeWorkflowReview(recipe.id); showWorkflowRecipes() }
                        }
                    }.setNegativeButton("Back") { _, _ -> showWorkflowRecipes() }.show()
                }
            }.setNegativeButton("Close", null).show()
    }

    private fun configureWorkflowReviewTrigger(id: String) {
        val current = readWorkflowRecipes().firstOrNull { it.id == id } ?: return
        val options = WorkflowReviewTrigger.Kind.entries
        val date = current.trigger?.dueAt?.let { java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it)) }
        AlertDialog.Builder(this).setTitle("Review reminder · ${current.trigger?.kind?.label ?: "Off"}")
            .setNeutralButton("About") { _, _ ->
                AlertDialog.Builder(this).setTitle("Review reminders")
                    .setMessage("Current: ${current.trigger?.kind?.label ?: "Off"}${date?.let { " · $it" }.orEmpty()}\n" +
                        "Scheduled reminders post a private Android notification at the due time, including when this project is not open. Delivery is inexact by default and can be delayed under Doze/battery optimization; you can request exact timing when Android allows it. Delivery requires notification permission and is cleared by Android force-stop; reminders are restored after reboot, clock or timezone changes. Event reminders are highlighted while this project is open. No automatic build, task start, or replay occurs.\n\nTiming: ${reminderTimingSummary()}")
                    .setNegativeButton("Back") { _, _ -> configureWorkflowReviewTrigger(id) }
                    .setPositiveButton("Timing") { _, _ -> showWorkflowReminderTiming(id) }.show()
            }.setItems((listOf("Off") + options.map { it.label }).toTypedArray()) { _, index ->
                if (index == 0) saveWorkflowReviewTrigger(id, null)
                else {
                    val kind = options.getOrNull(index - 1) ?: return@setItems
                    if (kind == WorkflowReviewTrigger.Kind.SCHEDULED) {
                        val minutes = EditText(this).apply {
                            hint = "Minutes from now (1–10080)"
                            inputType = android.text.InputType.TYPE_CLASS_NUMBER
                            setText("60")
                            filters = arrayOf(android.text.InputFilter.LengthFilter(5))
                        }
                        val dialog = AlertDialog.Builder(this).setTitle("Schedule one review")
                            .setView(minutes).setMessage("Choose 1 minute to 7 days. A private Android notification is scheduled for the due time. Delivery uses inexact timing by default, or exact timing only when requested and allowed by Android; the recipe is highlighted when open. No task starts automatically.")
                            .setNegativeButton("Cancel", null).setPositiveButton("Schedule", null).create()
                        dialog.setOnShowListener {
                            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                                val trigger = minutes.text.toString().toIntOrNull()?.let { WorkflowReviewTrigger.schedule(System.currentTimeMillis(), it) }
                                if (trigger == null) minutes.error = "Enter a number from 1 to 10080."
                                else { dialog.dismiss(); saveWorkflowReviewTrigger(id, trigger) }
                            }
                        }
                        dialog.show()
                    } else saveWorkflowReviewTrigger(id, WorkflowReviewTrigger.Trigger(kind))
                }
            }.setNegativeButton("Cancel", null).show()
    }

    private fun reminderTimingSummary(): String {
        val requested = WorkflowReminderSettings.exactRequested(this)
        val allowed = WorkflowReminderScheduler.exactAlarmAllowed(this)
        return when {
            !requested -> "Inexact alarms (default). Exact timing is not requested."
            allowed -> "Exact alarms when supported (requested and allowed). Android can still delay delivery under Doze or battery rules."
            else -> "Exact timing is requested but not allowed by Android; reminders fall back to inexact alarms."
        }
    }

    private fun rescheduleReminderAlarms() {
        runCatching { WorkflowReminderScheduler.syncProject(this, projectRoot.absolutePath, readWorkflowRecipes()) }
    }

    private fun showWorkflowReminderTiming(id: String) {
        val requested = WorkflowReminderSettings.exactRequested(this)
        val allowed = WorkflowReminderScheduler.exactAlarmAllowed(this)
        val status = when {
            !requested -> "Reminders currently use inexact alarms."
            allowed -> "Reminders currently request exact alarms when supported. Android can still delay delivery under Doze or battery rules."
            else -> "Exact timing is requested, but Android exact-alarm access is not allowed. Reminders currently fall back to inexact alarms."
        }
        AlertDialog.Builder(this).setTitle("Reminder timing")
            .setMessage("$status\n\nExact alarms can deliver closer to the selected time. Android 12 and newer may require special exact-alarm access for ClydeVibe. If access is denied or unavailable, reminders stay inexact. Reminders never start tasks automatically.")
            .setNegativeButton("Cancel", null)
            .setNeutralButton("Use inexact") { _, _ ->
                WorkflowReminderSettings.setExactRequested(this, false)
                rescheduleReminderAlarms()
                Toast.makeText(this, "Scheduled reminders will use inexact alarms.", Toast.LENGTH_SHORT).show()
                showWorkflowReminderTiming(id)
            }
            .setPositiveButton("Use exact") { _, _ ->
                WorkflowReminderSettings.setExactRequested(this, true)
                rescheduleReminderAlarms()
                if (Build.VERSION.SDK_INT >= 31 && !allowed) {
                    val opened = runCatching {
                        startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
                    }.isSuccess
                    if (opened) {
                        awaitingExactAlarmAccess = true
                        Toast.makeText(this, "Allow exact alarms for ClydeVibe. Without access, reminders stay inexact.", Toast.LENGTH_LONG).show()
                    } else {
                        Toast.makeText(this, "Exact-alarm settings are unavailable. Reminders stay inexact.", Toast.LENGTH_LONG).show()
                        showWorkflowReminderTiming(id)
                    }
                } else {
                    Toast.makeText(this, "Exact timing is requested and allowed.", Toast.LENGTH_SHORT).show()
                    showWorkflowReminderTiming(id)
                }
            }.show()
    }

    private fun saveWorkflowReviewTrigger(id: String, trigger: WorkflowReviewTrigger.Trigger?) {
        val recipes = readWorkflowRecipes()
        if (recipes.none { it.id == id }) return
        if (armedWorkflowRun?.recipeId == id) armedWorkflowRun = null
        foregroundWorkflowEventDueAt.remove(workflowEventKey(id))
        writeWorkflowRecipes(recipes.map { if (it.id == id) it.copy(trigger = trigger) else it })
        announcedReviewReminders.removeAll { it.startsWith("$id:") }
        announceDueWorkflowReviews()
    }

    private fun acknowledgeWorkflowReview(id: String) {
        val recipes = readWorkflowRecipes()
        val recipe = recipes.firstOrNull { it.id == id } ?: return
        val trigger = recipe.trigger ?: return
        if (!trigger.isDue(System.currentTimeMillis())) return
        if (armedWorkflowRun?.recipeId == id) armedWorkflowRun = null
        foregroundWorkflowEventDueAt.remove(workflowEventKey(id))
        saveWorkflowReviewTrigger(id, trigger.acknowledge())
    }

    private fun workflowEventKey(recipeId: String): String = "${projectRoot.absolutePath}\u0000$recipeId"

    private fun announceDueWorkflowReviews() {
        if (!reviewRemindersVisible || !::projectRoot.isInitialized || isFinishing || isDestroyed) return
        val due = readWorkflowRecipes().filter { it.trigger?.isDue(System.currentTimeMillis()) == true }
        val keys = due.map { "${it.id}:${it.trigger?.dueAt}" }.toSet()
        announcedReviewReminders.retainAll(keys)
        val new = keys - announcedReviewReminders
        if (new.isNotEmpty()) {
            announcedReviewReminders.addAll(new)
            Toast.makeText(this, "${due.size} workflow review reminder(s) due. Open Workflow recipes to review; no task has started.", Toast.LENGTH_LONG).show()
        }
        reviewReminderHandler.post { advanceArmedWorkflowRun() }
    }

    private fun workflowEditorIsDirty(): Boolean = ::editor.isInitialized && activeFile != null && editor.text.toString() != savedText

    private fun disarmWorkflowRun(message: String? = null) {
        if (armedWorkflowRun == null) return
        armedWorkflowRun = null
        if (!message.isNullOrBlank() && !isFinishing && !isDestroyed) {
            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        }
    }

    private fun armWorkflowRecipe(reviewed: WorkflowRecipe.Recipe) {
        if (!reviewRemindersVisible || isFinishing || isDestroyed) {
            Toast.makeText(this, "Bring this project to the foreground before arming a run.", Toast.LENGTH_LONG).show()
            return
        }
        if (activeTaskName != null || workflowEditorIsDirty()) {
            Toast.makeText(this, "Save editor changes and finish the current task before arming a run.", Toast.LENGTH_LONG).show()
            return
        }
        val project = projectRoot.absolutePath
        val candidate = WorkflowForegroundArmPolicy.create(
            project, reviewed, System.currentTimeMillis(), android.os.SystemClock.elapsedRealtime(),
        ) ?: run {
            Toast.makeText(this, "Configure a trigger first, or wait for the foreground task event to become due.", Toast.LENGTH_LONG).show()
            return
        }
        val trigger = reviewed.trigger ?: return
        if (trigger.kind != WorkflowReviewTrigger.Kind.SCHEDULED && trigger.dueAt != null &&
            foregroundWorkflowEventDueAt[workflowEventKey(reviewed.id)] != trigger.dueAt) {
            Toast.makeText(this, "This event became due while the project was not foreground. Review or reconfigure the trigger first.", Toast.LENGTH_LONG).show()
            return
        }
        val triggerText = if (trigger.kind == WorkflowReviewTrigger.Kind.SCHEDULED) {
            val whenText = trigger.dueAt?.let { java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it)) } ?: "invalid time"
            "${trigger.kind.label} · $whenText"
        } else {
            "${trigger.kind.label} · due from a foreground standalone task event"
        }
        val steps = reviewed.steps.mapIndexed { index, task ->
            "${index + 1}. ${WorkflowRecipe.label(task)}" + if (index > 0 && reviewed.reviewBetweenSteps) " (approval required)" else ""
        }.joinToString("\n")
        AlertDialog.Builder(this).setTitle("Arm one foreground run?")
            .setMessage("Recipe: ${reviewed.name}\nTrigger: $triggerText\n\n$steps\n\n" +
                "Explicitly arm this exact plan for one run, expiring in five minutes. It starts only when the trigger is due while this project stays foreground and the editor is clean and idle. Backgrounding, edits, timeout or another task clears the arm. The first task starts only after this approval; later steps keep their existing approval gates.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Arm once") { _, _ ->
                val latest = readWorkflowRecipes().firstOrNull { it.id == reviewed.id }
                if (!reviewRemindersVisible || isFinishing || isDestroyed || activeTaskName != null || workflowEditorIsDirty() ||
                    !WorkflowForegroundArmPolicy.configurationMatches(candidate, projectRoot.absolutePath, latest)) {
                    Toast.makeText(this, "Project or recipe changed; review the current plan again.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                val currentTrigger = latest?.trigger
                if (currentTrigger?.kind != WorkflowReviewTrigger.Kind.SCHEDULED && currentTrigger?.dueAt != null &&
                    foregroundWorkflowEventDueAt[workflowEventKey(reviewed.id)] != currentTrigger.dueAt) {
                    Toast.makeText(this, "The event was not observed while this project was foreground.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                if (armedWorkflowRun != null) {
                    Toast.makeText(this, "Another recipe already has a one-shot arm. Disarm it first.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                armedWorkflowRun = latest?.let {
                    WorkflowForegroundArmPolicy.create(projectRoot.absolutePath, it, System.currentTimeMillis(),
                        android.os.SystemClock.elapsedRealtime())
                }
                taskStatus?.text = "Armed once · ${reviewed.name} · ${trigger.kind.label}"
                advanceArmedWorkflowRun()
            }.show()
    }

    private fun advanceArmedWorkflowRun() {
        val arm = armedWorkflowRun ?: return
        val recipe = readWorkflowRecipes().firstOrNull { it.id == arm.recipeId }
        val trigger = recipe?.trigger
        val eventDueAt = if (trigger != null && trigger.kind != WorkflowReviewTrigger.Kind.SCHEDULED) {
            foregroundWorkflowEventDueAt[workflowEventKey(arm.recipeId)]
        } else null
        when (WorkflowForegroundArmPolicy.decide(
            arm, projectRoot.absolutePath, recipe, System.currentTimeMillis(),
            android.os.SystemClock.elapsedRealtime(), reviewRemindersVisible, workflowEditorIsDirty(),
            activeTaskName != null, eventDueAt,
        )) {
            WorkflowForegroundArmPolicy.Decision.WAIT -> return
            WorkflowForegroundArmPolicy.Decision.DISARM -> {
                disarmWorkflowRun("The one-shot arm expired or its foreground plan changed.")
            }
            WorkflowForegroundArmPolicy.Decision.RUN -> {
                val current = recipe ?: return disarmWorkflowRun()
                armedWorkflowRun = null // consume before starting any task
                foregroundWorkflowEventDueAt.remove(workflowEventKey(current.id))
                acknowledgeWorkflowReview(current.id)
                val cursor = WorkflowRecipe.Cursor(java.util.UUID.randomUUID().toString(), current)
                launchProjectCommand(cursor.task, recipeCursor = cursor)
            }
        }
    }

    private fun recordWorkflowTaskEvent(task: String, exitCode: Int?, error: String?, standalone: Boolean) {
        if (!standalone) return
        val now = System.currentTimeMillis()
        val before = readWorkflowRecipes()
        val after = before.map { recipe -> recipe.copy(trigger = recipe.trigger?.afterTask(task, exitCode, error, standalone, now)) }
        if (reviewRemindersVisible) after.forEach { recipe ->
            val old = before.firstOrNull { it.id == recipe.id }?.trigger
            val trigger = recipe.trigger
            if (old?.kind != null && old.kind != WorkflowReviewTrigger.Kind.SCHEDULED && old.dueAt == null &&
                trigger?.kind == old.kind && trigger.dueAt != null) {
                foregroundWorkflowEventDueAt[workflowEventKey(recipe.id)] = trigger.dueAt
            }
        }
        if (after != before) {
            writeWorkflowRecipes(after)
            announceDueWorkflowReviews()
        }
    }

    private fun editWorkflowRecipe(existing: WorkflowRecipe.Recipe?) {
        val id = existing?.id ?: java.util.UUID.randomUUID().toString()
        val steps = existing?.steps?.toMutableList() ?: mutableListOf("build", "test")
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(8), dp(12), dp(8)) }
        val name = EditText(this).apply {
            hint = "Recipe name"
            setSingleLine(true)
            filters = arrayOf(android.text.InputFilter.LengthFilter(48))
            setText(existing?.name.orEmpty())
        }
        content.addView(name)
        val reviewGates = android.widget.CheckBox(this).apply {
            text = "Require approval before each subsequent step"
            isChecked = existing?.reviewBetweenSteps ?: false
        }
        content.addView(reviewGates)
        val rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(rows)
        fun refresh() {
            rows.removeAllViews()
            steps.forEachIndexed { index, task ->
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL }
                row.addView(label("${index + 1}. ${WorkflowRecipe.label(task)}", 12f, 0xffc5d3e2.toInt()), LinearLayout.LayoutParams(0, -2, 1f))
                if (index > 0) row.addView(actionItem("↑") { java.util.Collections.swap(steps, index, index - 1); refresh() })
                if (index < steps.lastIndex) row.addView(actionItem("↓") { java.util.Collections.swap(steps, index, index + 1); refresh() })
                row.addView(actionItem("Remove") { steps.removeAt(index); refresh() })
                rows.addView(row)
            }
        }
        content.addView(actionItem("Add step") {
            if (steps.size >= WorkflowRecipe.MAX_STEPS) Toast.makeText(this, "Maximum six steps.", Toast.LENGTH_SHORT).show()
            else AlertDialog.Builder(this).setTitle("Add IDE task").setItems(WorkflowRecipe.allowed.map(WorkflowRecipe::label).toTypedArray()) { _, index ->
                WorkflowRecipe.allowed.getOrNull(index)?.let { steps += it; refresh() }
            }.setNegativeButton("Cancel", null).show()
        })
        refresh()
        val dialog = AlertDialog.Builder(this).setTitle("Edit recipe")
            .setView(ScrollView(this).apply { addView(content) })
            .setNegativeButton("Cancel", null).setPositiveButton("Save", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val recipe = WorkflowRecipe.validate(id, name.text.toString(), steps, reviewGates.isChecked)
                val others = readWorkflowRecipes().filterNot { it.id == id }
                if (recipe == null || others.size >= WorkflowRecipe.MAX_RECIPES || others.any { it.name.equals(recipe.name, ignoreCase = true) }) {
                    Toast.makeText(this, "Enter a unique name and one to six supported tasks.", Toast.LENGTH_LONG).show()
                } else {
                    val latestTrigger = readWorkflowRecipes().firstOrNull { it.id == id }?.trigger
                    writeWorkflowRecipes(others + recipe.copy(trigger = latestTrigger))
                    dialog.dismiss()
                    showWorkflowRecipes()
                }
            }
        }
        dialog.show()
    }

    private fun reviewWorkflowPlan(recipe: WorkflowRecipe.Recipe): WorkflowRecipePreview.Plan? =
        WorkflowRecipePreview.inspect(projectRoot, recipe, workflowEditorIsDirty(), activeTaskName != null)

    private fun showWorkflowDryRun(recipe: WorkflowRecipe.Recipe) {
        val plan = reviewWorkflowPlan(recipe)
        val message = if (plan == null) "Recipe or project unavailable. No commands ran." else
            WorkflowRecipePreview.render(plan) + "\n\n" + budgetPreviewSummary()
        val report = TextView(this).apply {
            text = message
            setTextIsSelectable(true)
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        AlertDialog.Builder(this).setTitle("Dry run · ${recipe.name}")
            .setView(ScrollView(this).apply { addView(report) })
            .setPositiveButton("Back") { _, _ -> showWorkflowRecipes() }.show()
    }

    private fun confirmWorkflowRecipe(recipe: WorkflowRecipe.Recipe) {
        if (activeTaskName != null || (activeFile != null && editor.text.toString() != savedText)) {
            Toast.makeText(this, "Save editor changes and finish or stop the current task before running a recipe.", Toast.LENGTH_LONG).show()
            return
        }
        val plan = reviewWorkflowPlan(recipe)
        if (plan == null) {
            Toast.makeText(this, "Recipe or project unavailable.", Toast.LENGTH_LONG).show()
            return
        }
        AlertDialog.Builder(this).setTitle("Run ${recipe.name}?")
            .setMessage(WorkflowRecipePreview.render(plan) + "\n\n" + budgetPreviewSummary() +
                "\n\nTasks stop on nonzero or unknown exit, cancellation or unsaved editor changes. No install, upload, signing or publishing is initiated by the IDE itself.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Run recipe") { _, _ ->
                if (activeTaskName != null || (activeFile != null && editor.text.toString() != savedText)) {
                    Toast.makeText(this, "Project state changed; review the recipe again.", Toast.LENGTH_SHORT).show()
                } else {
                    val latest = readWorkflowRecipes().firstOrNull { it.id == recipe.id }
                    if (latest == null || reviewWorkflowPlan(latest) != plan) {
                        Toast.makeText(this, "Recipe or observed workspace state changed. Review the updated plan.", Toast.LENGTH_LONG).show()
                        return@setPositiveButton
                    }
                    acknowledgeWorkflowReview(recipe.id)
                    val cursor = WorkflowRecipe.Cursor(java.util.UUID.randomUUID().toString(), latest)
                    launchProjectCommand(cursor.task, recipeCursor = cursor)
                }
            }.show()
    }

    private fun budgetPreviewSummary(): String {
        val config = WorkflowChangeBudget.decode(budgetRaw()) ?: return "Change budget: invalid configuration; recipe will not run."
        if (!config.enabled) return "Change budget: disabled."
        return "Change budget: checked before each actual recipe step. No Git measurement ran during this preview.\n" +
            "Changed paths: ${config.files ?: "No limit"} · changed lines: ${config.lines ?: "No limit"} · protected: " +
            config.protectedAreas.joinToString().ifBlank { "None" }
    }

    private fun budgetPrefs() = getSharedPreferences("workflow_change_budget", MODE_PRIVATE)
    private fun budgetRaw() = budgetPrefs().getString(projectRoot.absolutePath, null)

    private fun runToolCaptureEnabled() = getSharedPreferences("run_tool_capture", MODE_PRIVATE)
        .getBoolean(projectRoot.absolutePath, false)

    private fun requiredRunTools(): Set<String> =
        getSharedPreferences("run_required_tools", MODE_PRIVATE).getStringSet(projectRoot.absolutePath, emptySet())
            .orEmpty().intersect(RunEnvironmentObservation.tools.toSet())

    private fun currentPortableProjectPreferences() = ProjectPortablePreferences.Settings(
        splitWorkspace, runToolCaptureEnabled(), requiredRunTools(), declaredRunTarget())

    private fun showPortableProjectPreferences() {
        AlertDialog.Builder(this).setTitle("Portable project preferences")
            .setItems(arrayOf("Copy current preferences", "Review pasted preferences")) { _, index ->
                when (index) {
                    0 -> {
                        val payload = ProjectPortablePreferences.encode(currentPortableProjectPreferences())
                        if (payload == null) {
                            Toast.makeText(this, "Current preferences cannot be represented.", Toast.LENGTH_LONG).show()
                        } else {
                            (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                                .setPrimaryClip(ClipData.newPlainText("ClydeVibe project preferences v3", payload))
                            Toast.makeText(this, "Copied layout and fixed tool preferences only.", Toast.LENGTH_SHORT).show()
                        }
                    }
                    1 -> reviewPortableProjectPreferences()
                }
            }.setNegativeButton("Close", null).show()
    }

    private fun reviewPortableProjectPreferences() {
        val input = EditText(this).apply {
            hint = "Paste project preference text"
            filters = arrayOf(android.text.InputFilter.LengthFilter(2049))
            isSaveEnabled = false
            minLines = 3
        }
        AlertDialog.Builder(this).setTitle("Review project preferences").setView(input)
            .setNegativeButton("Cancel", null).setPositiveButton("Review") { _, _ ->
                val candidate = ProjectPortablePreferences.decode(input.text.toString())
                if (candidate == null) {
                    Toast.makeText(this, "Unsupported or malformed project preference profile.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                val previous = currentPortableProjectPreferences()
                val root = projectRoot.absolutePath
                fun describe(settings: ProjectPortablePreferences.Settings) =
                    "Split on wide screens: ${settings.split}\nCapture tools: ${settings.captureTools}\n" +
                        "Required tools: ${settings.required.sorted().joinToString().ifEmpty { "None" }}\n" +
                        "Declared target: ${settings.target.name.lowercase()}"
                AlertDialog.Builder(this).setTitle("Apply to ${projectRoot.name}?")
                    .setMessage("Current\n${describe(previous)}\n\nProposed\n${describe(candidate)}\n\nRequired-tool checks may become stricter or weaker. Actual tools and target are unverified. No commands will run; no agent, files or credentials are changed.")
                    .setNegativeButton("Cancel", null).setPositiveButton("Apply") { _, _ ->
                        if (projectRoot.absolutePath != root || previous != currentPortableProjectPreferences() || activeTaskName != null ||
                            environmentRunner != null || budgetRunner != null) {
                            Toast.makeText(this, "Project preferences changed or a task is active; review again.", Toast.LENGTH_LONG).show()
                            return@setPositiveButton
                        }
                        // Invalidate any outstanding approval dialogs, even if their runner has finished.
                        taskLaunchEpoch++
                        // Each preference already has its own store. Report any partial save explicitly.
                        val captureSaved = getSharedPreferences("run_tool_capture", MODE_PRIVATE).edit()
                            .putBoolean(root, candidate.captureTools).commit()
                        val requiredSaved = getSharedPreferences("run_required_tools", MODE_PRIVATE).edit()
                            .putStringSet(root, candidate.required).commit()
                        val targetSaved = getSharedPreferences("run_declared_target", MODE_PRIVATE).edit()
                            .putString(root, candidate.target.name).commit()
                        splitWorkspace = candidate.split
                        val layoutSaved = workspaceLayoutPreferences().edit().putBoolean("split", splitWorkspace).commit()
                        renderWorkspace()
                        Toast.makeText(this,
                            if (captureSaved && requiredSaved && targetSaved && layoutSaved) "Project preferences saved."
                            else "Some preferences may not have been saved. Inspect current settings before running a task.",
                            Toast.LENGTH_LONG).show()
                    }.show()
            }.show()
    }

    private fun editRequiredRunTools() {
        val root = projectRoot.absolutePath
        val tools = RunEnvironmentObservation.tools
        val selected = requiredRunTools().toMutableSet()
        AlertDialog.Builder(this).setTitle("Required system tools · preflight")
            .setMultiChoiceItems(tools.toTypedArray(), tools.map { it in selected }.toBooleanArray()) { _, index, checked ->
                if (checked) selected.add(tools[index]) else selected.remove(tools[index])
            }.setNegativeButton("Cancel", null).setPositiveButton("Save") { _, _ ->
                taskLaunchEpoch++
                getSharedPreferences("run_required_tools", MODE_PRIVATE).edit().putStringSet(root, selected.toSet()).apply()
            }.show()
    }

    private fun declaredRunTarget(): RunEnvironmentObservation.Target {
        val raw = getSharedPreferences("run_declared_target", MODE_PRIVATE)
            .getString(projectRoot.absolutePath, null)
        return RunEnvironmentObservation.Target.entries.firstOrNull { it.name == raw }
            ?: RunEnvironmentObservation.Target.UNSPECIFIED
    }

    private fun selectDeclaredRunTarget() {
        val root = projectRoot.absolutePath
        val targets = RunEnvironmentObservation.Target.entries
        AlertDialog.Builder(this).setTitle("Declare target · label only")
            .setSingleChoiceItems(targets.map { it.name.lowercase().replace('_', ' ') }.toTypedArray(),
                targets.indexOf(declaredRunTarget())) { dialog, index ->
                taskLaunchEpoch++
                getSharedPreferences("run_declared_target", MODE_PRIVATE).edit()
                    .putString(root, targets[index].name).apply()
                dialog.dismiss()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun editRunToolCapture() {
        val root = projectRoot.absolutePath
        val enabled = runToolCaptureEnabled()
        AlertDialog.Builder(this).setTitle("Tool capture for this project")
            .setMessage("Capture fixed system tool versions before each IDE task and attach the timestamped result to run history. " +
                "This adds a short preflight. Allowlisted root Gradle declarations are recorded; arbitrary environment variables and command output are excluded. " +
                "The build target label is owner-declared and does not change or verify the command. " +
                "Currently ${if (enabled) "enabled" else "disabled"}.")
            .setNegativeButton("Cancel", null)
            .setNeutralButton("Build target") { _, _ -> selectDeclaredRunTarget() }
            .setPositiveButton(if (enabled) "Disable" else "Enable") { _, _ ->
                taskLaunchEpoch++
                getSharedPreferences("run_tool_capture", MODE_PRIVATE).edit().putBoolean(root, !enabled).apply()
            }.show()
    }

    private fun captureBeforeRun(callback: (RunEnvironmentObservation.Sample?) -> Unit) {
        val root = projectRoot
        val target = declaredRunTarget()
        environmentRunner?.close()
        val runner = ProjectCommandRunner(env, projectRoot)
        environmentRunner = runner
        val progress = AlertDialog.Builder(this).setTitle("Capturing system tool versions")
            .setMessage("Preparing the requested task after the tool check.")
            .setNegativeButton("Cancel", null).create()
        progress.setOnDismissListener {
            if (environmentRunner === runner) {
                environmentRunner = null
                runner.close()
                taskStatus?.text = "Task cancelled before launch."
            }
        }
        progress.show()
        val output = StringBuilder()
        var overflow = false
        runner.run("/usr/bin/python3 -I /usr/local/bin/clydevibe-handoff-snapshot --tool-versions",
            object : ProjectCommandRunner.Listener {
                override fun onOutput(text: String) {
                    if (output.length + text.length > 1024) overflow = true else if (!overflow) output.append(text)
                }
                override fun onFinished(exitCode: Int?, error: String?) {
                    if (environmentRunner !== runner) return
                    environmentRunner = null
                    runner.close()
                    progress.dismiss()
                    if (!isFinishing && !isDestroyed) callback(if (exitCode == 0 && error == null && !overflow)
                        RunEnvironmentObservation.parse(output.toString(), System.currentTimeMillis())?.copy(
                            target = target, buildSettings = ObservedBuildSettings.inspect(root)) else null)
                }
            })
    }

    private fun editWorkflowChangeBudget() {
        val raw = budgetRaw()
        val current = WorkflowChangeBudget.decode(raw)
        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(8), dp(12), dp(8)) }
        panel.addView(label("Optional per-project recipe-step check against Git index and worktree. Blank disables a limit. Native CLI commands are not restricted.", 13f, 0xffa9b8c9.toInt()))
        if (current == null) panel.addView(label("Stored budget is invalid; explicitly replace it to use recipes.", 12f, 0xffffc56d.toInt()))
        fun field(title: String, value: String, numeric: Boolean): EditText {
            panel.addView(label(title, 12f, 0xffa9b8c9.toInt()))
            return EditText(this).apply {
                setSingleLine(true)
                isSaveEnabled = false
                inputType = if (numeric) android.text.InputType.TYPE_CLASS_NUMBER else android.text.InputType.TYPE_CLASS_TEXT
                setText(value)
                panel.addView(this)
            }
        }
        val files = field("Changed paths limit (1–100000)", current?.files?.toString().orEmpty(), true)
        val lines = field("Added + removed lines limit (1–1000000000)", current?.lines?.toString().orEmpty(), true)
        val areas = field("Protected relative paths (up to five, comma separated)", current?.protectedAreas?.joinToString(",").orEmpty(), false)
        val dialog = AlertDialog.Builder(this).setTitle("Workflow change budget")
            .setView(ScrollView(this).apply { addView(panel) }).setNegativeButton("Cancel", null).setPositiveButton("Save", null).show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val fileText = files.text.toString().trim()
            val lineText = lines.text.toString().trim()
            val config = WorkflowChangeBudget.Config(fileText.toIntOrNull(), lineText.toLongOrNull(),
                areas.text.toString().trim().takeIf { it.isNotEmpty() }?.split(',')?.map { it.trim() }.orEmpty())
            if ((fileText.isNotEmpty() && config.files == null) || (lineText.isNotEmpty() && config.lines == null) ||
                !WorkflowChangeBudget.valid(config) || raw != budgetRaw()) {
                Toast.makeText(this, "Invalid budget or settings changed. Review again.", Toast.LENGTH_LONG).show()
            } else if (budgetPrefs().edit().putString(projectRoot.absolutePath, WorkflowChangeBudget.encode(config)).commit()) {
                dialog.dismiss()
            } else Toast.makeText(this, "Budget could not be saved.", Toast.LENGTH_LONG).show()
        }
    }

    private fun measureWorkflowBudget(config: WorkflowChangeBudget.Config, callback: (WorkflowChangeBudget.Measurement?) -> Unit) {
        budgetRunner?.close()
        val runner = ProjectCommandRunner(env, projectRoot)
        budgetRunner = runner
        val progress = AlertDialog.Builder(this).setTitle("Checking Git change budget")
            .setMessage("Measuring changed paths and bounded Git diff statistics without changing project files.")
            .setNegativeButton("Stop recipe", null).create()
        progress.setOnDismissListener {
            if (budgetRunner === runner) {
                budgetRunner = null
                runner.close()
                taskStatus?.text = "Recipe stopped before budget review."
            }
        }
        progress.show()
        val output = StringBuilder()
        var overflow = false
        val command = "/usr/bin/python3 -I /usr/local/bin/clydevibe-handoff-snapshot --change-budget" +
            config.protectedAreas.joinToString("") { " " + shellQuote(it) }
        runner.run(command, object : ProjectCommandRunner.Listener {
            override fun onOutput(text: String) {
                if (output.length + text.length > 256) overflow = true else if (!overflow) output.append(text)
            }
            override fun onFinished(exitCode: Int?, error: String?) {
                if (budgetRunner !== runner) return
                budgetRunner = null
                runner.close()
                progress.dismiss()
                if (!isFinishing && !isDestroyed) callback(if (exitCode == 0 && error == null && !overflow)
                    WorkflowChangeBudget.parse(output.toString()) else null)
            }
        })
    }

    private fun readWorkflowBudgetPaths(callback: (WorkflowBudgetPaths.Details?) -> Unit) {
        budgetRunner?.close()
        val runner = ProjectCommandRunner(env, projectRoot)
        budgetRunner = runner
        val progress = AlertDialog.Builder(this).setTitle("Reading changed paths")
            .setMessage("Collecting bounded local Git status for the budget review.")
            .setNegativeButton("Stop recipe", null).create()
        progress.setOnDismissListener {
            if (budgetRunner === runner) {
                budgetRunner = null
                runner.close()
                taskStatus?.text = "Recipe stopped before budget review."
            }
        }
        progress.show()
        val output = StringBuilder()
        var overflow = false
        runner.run(WorkflowBudgetPaths.command, object : ProjectCommandRunner.Listener {
            override fun onOutput(text: String) {
                if (output.length + text.length > WorkflowBudgetPaths.MAX_OUTPUT) overflow = true
                else if (!overflow) output.append(text)
            }
            override fun onFinished(exitCode: Int?, error: String?) {
                if (budgetRunner !== runner) return
                budgetRunner = null
                runner.close()
                progress.dismiss()
                if (!isFinishing && !isDestroyed) callback(
                    if (exitCode == 0 && error == null && !overflow) WorkflowBudgetPaths.parse(output.toString()) else null)
            }
        })
    }

    private fun checkRecipeBudget(cursor: WorkflowRecipe.Cursor, raw: String?, config: WorkflowChangeBudget.Config,
                                  proceed: () -> Unit) {
        val epoch = taskLaunchEpoch
        fun stillValid() = taskLaunchEpoch == epoch && activeTaskName == null && !workflowEditorIsDirty() &&
            reviewRemindersVisible && !isFinishing && !isDestroyed && raw == budgetRaw() &&
            readWorkflowRecipes().any { it.id == cursor.recipe.id && it.name == cursor.recipe.name &&
                it.steps == cursor.recipe.steps && it.reviewBetweenSteps == cursor.recipe.reviewBetweenSteps }
        fun stop() { taskStatus?.text = "Recipe stopped before ${cursor.display}; review current state." }
        measureWorkflowBudget(config) { measurement ->
            if (!stillValid()) { stop(); return@measureWorkflowBudget }
            val reasons = WorkflowChangeBudget.reasons(config, measurement)
            if (reasons.isEmpty()) {
                liveBudgetPrevious = measurement
                proceed()
            } else {
                taskStatus?.text = "Recipe paused for change-budget review · ${cursor.display}"
                fun showReview(details: WorkflowBudgetPaths.Details?) {
                    if (!stillValid()) { stop(); return }
                    val builder = AlertDialog.Builder(this).setTitle("Change budget review · ${cursor.display}")
                        .setMessage(WorkflowChangeBudget.describe(config, measurement) + "\n\n" +
                            (details?.let(WorkflowBudgetPaths::describe) ?: "Changed-path details unavailable.") +
                            "\nExisting changes may not belong to this recipe. Approval applies to one next step.")
                        .setNegativeButton("Stop recipe") { _, _ -> stop() }.setOnCancelListener { stop() }
                    if (measurement != null && details != null && details.count == measurement.files)
                        builder.setPositiveButton("Approve one step") { _, _ ->
                            if (!stillValid()) { stop(); return@setPositiveButton }
                            measureWorkflowBudget(config) { current ->
                                if (stillValid() && current == measurement) {
                                    liveBudgetPrevious = current
                                    proceed()
                                }
                                else {
                                    stop()
                                    Toast.makeText(this, "Budget, measurements or workspace changed. Start a new review.", Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    builder.show()
                }
                if (measurement == null) showReview(null) else readWorkflowBudgetPaths { details ->
                    if (!stillValid()) { stop(); return@readWorkflowBudgetPaths }
                    // Verify the status listing belongs to the same measured state before presenting it.
                    if (details == null || details.count != measurement.files) showReview(null)
                    else measureWorkflowBudget(config) { current ->
                        if (stillValid() && current == measurement) showReview(details)
                        else {
                            stop()
                            Toast.makeText(this, "Workspace changed while reading paths. Start a new review.", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        }
    }

    private fun launchProjectCommand(
        task: String, reproductionOf: String? = null,
        repair: TaskReproductionPolicy.RepairIdentity? = null, verificationPrefix: String? = null,
        recipeCursor: WorkflowRecipe.Cursor? = null, budgetChecked: Boolean = false,
        environmentChecked: Boolean = false, environment: RunEnvironmentObservation.Sample? = null,
    ) {
        val requiredTools = requiredRunTools()
        if (!environmentChecked && (runToolCaptureEnabled() || requiredTools.isNotEmpty())) {
            if (activeTaskName != null) {
                taskStatus?.text = "Stop the current task before capturing tool versions."
                return
            }
            val epoch = ++taskLaunchEpoch
            val root = projectRoot.absolutePath
            captureBeforeRun { sample ->
                if (taskLaunchEpoch != epoch || projectRoot.absolutePath != root || activeTaskName != null ||
                    requiredRunTools() != requiredTools || isFinishing || isDestroyed) return@captureBeforeRun
                fun proceed() = launchProjectCommand(task, reproductionOf, repair, verificationPrefix, recipeCursor,
                    environmentChecked = true, environment = sample)
                val missing = RunEnvironmentObservation.missingRequired(requiredTools, sample)
                if (sample != null && missing.isEmpty()) proceed()
                else if (sample != null) AlertDialog.Builder(this).setTitle("Required tools unavailable")
                    .setMessage("Required tools were missing or unknown on the IDE command PATH: ${missing.joinToString()}. " +
                        "Executable behavior remains unverified. Review before continuing.")
                    .setNegativeButton("Stop", null).setPositiveButton("Continue once") { _, _ ->
                        if (taskLaunchEpoch == epoch && projectRoot.absolutePath == root && activeTaskName == null &&
                            requiredRunTools() == requiredTools && !isFinishing && !isDestroyed) proceed()
                    }.show()
                else AlertDialog.Builder(this).setTitle("Tool capture unavailable")
                    .setMessage("The current system versions could not be captured. Continue this run without tool evidence?")
                    .setNegativeButton("Stop", null).setPositiveButton("Continue") { _, _ ->
                        if (taskLaunchEpoch == epoch && projectRoot.absolutePath == root && activeTaskName == null &&
                            requiredRunTools() == requiredTools && !isFinishing && !isDestroyed) proceed()
                    }.show()
            }
            return
        }
        if (recipeCursor != null && !budgetChecked) {
            val raw = budgetRaw()
            val config = WorkflowChangeBudget.decode(raw)
            if (config == null) {
                taskStatus?.text = "Recipe stopped: invalid change budget. Review budget settings."
                return
            }
            if (config.enabled) {
                checkRecipeBudget(recipeCursor, raw, config) {
                    launchProjectCommand(task, reproductionOf, repair, verificationPrefix, recipeCursor,
                        budgetChecked = true, environmentChecked = true, environment = environment)
                }
                return
            }
        }
        armedWorkflowRun = null
        taskLaunchEpoch++
        if (activeTaskName != null) finishActiveTask(null, "Cancelled")
        val command = verificationPrefix?.let { "$it\n${taskCommand(task)}" } ?: taskCommand(task)
        switchPanel(WorkspacePanel.TASKS)
        activeTaskName = task
        activeTaskReproductionOf = reproductionOf
        activeTaskRepair = repair
        activeRecipe = recipeCursor
        activeTaskStartedAt = System.currentTimeMillis()
        activeTaskResources = runCatching { WorkspaceResourceContext.collect(this, projectRoot) }.getOrNull()
        activeTaskCommandDigest = TaskRegressionWatch.commandDigest(command)
        activeTaskEnvironment = environment
        activeTaskOutput = TaskLogTriage.Capture()
        taskStatus?.text = recipeCursor?.let { "Running ${it.display} · ${WorkflowRecipe.label(task)}" } ?: "Running ${task.replaceFirstChar { it.uppercase() }}…"
        taskOutput?.text = ""
        renderTaskHistory()
        if (recipeCursor != null) {
            WorkflowChangeBudget.decode(budgetRaw())?.takeIf { it.enabled }?.let {
                liveBudgetConfig = it
                liveBudgetHandler.postDelayed(liveBudgetPoll, 15_000L)
            }
        }
        taskRunner.run(command, object : ProjectCommandRunner.Listener {
            override fun onOutput(text: String) {
                activeTaskOutput.append(text)
                appendTo(taskOutput, text)
            }
            override fun onFinished(exitCode: Int?, error: String?) {
                val cursor = activeRecipe
                val editorDirty = activeFile != null && editor.text.toString() != savedText
                finishActiveTask(exitCode, error)
                if (error != null) appendTo(taskOutput, "\n$error\n")
                refreshArtifacts()
                val next = cursor?.next(exitCode, error, editorDirty)
                if (next != null && !isFinishing && !isDestroyed) {
                    if (next.requiresApproval) reviewNextWorkflowStep(next)
                    else launchProjectCommand(next.task, recipeCursor = next)
                } else {
                    taskStatus?.text = if (cursor == null) error ?: "${task.replaceFirstChar { it.uppercase() }} finished with exit code $exitCode."
                        else if (exitCode == 0 && error == null && cursor.index == cursor.recipe.steps.lastIndex) "Recipe completed: ${cursor.recipe.name}."
                        else "Recipe stopped at ${cursor.display}: " + (error ?: if (editorDirty) "unsaved edits" else "exit $exitCode")
                }
            }
        })
    }

    /** The approval applies only to this foreground run; no pending work is persisted or replayed. */
    private fun reviewNextWorkflowStep(next: WorkflowRecipe.Cursor) {
        val epoch = taskLaunchEpoch
        taskStatus?.text = "Awaiting approval · ${next.display}"
        fun stopRecipe() {
            if (taskLaunchEpoch == epoch && activeTaskName == null) {
                taskStatus?.text = "Recipe stopped before ${next.display}."
            }
        }
        val lastOutput = taskHistory.firstOrNull()?.output.orEmpty()
        val excerpt = lastOutput.takeLast(2000).ifBlank { "(No captured output)" }
        val detail = TextView(this).apply {
            text = "Previous step completed successfully.\n\n" +
                "${next.display} · ${WorkflowRecipe.label(next.task)}\n\n" +
                "Recent redacted output:\n$excerpt\n\n" +
                "Continue only if you want this task to run. Closing this dialog stops the recipe."
            setTextIsSelectable(true)
            setPadding(dp(18), dp(12), dp(18), dp(12))
        }
        AlertDialog.Builder(this).setTitle("Approve next workflow step?")
            .setView(ScrollView(this).apply { addView(detail) })
            .setNegativeButton("Stop recipe") { _, _ -> stopRecipe() }
            .setOnCancelListener { stopRecipe() }
            .setPositiveButton("Approve and run") { _, _ ->
                if (taskLaunchEpoch != epoch || activeTaskName != null || isFinishing || isDestroyed ||
                    (activeFile != null && editor.text.toString() != savedText)) {
                    stopRecipe()
                    Toast.makeText(this, "Project state changed; review and start a new recipe.", Toast.LENGTH_LONG).show()
                } else launchProjectCommand(next.task, recipeCursor = next)
            }.show()
    }

    private fun finishActiveTask(exitCode: Int?, error: String?) {
        val task = activeTaskName ?: return
        stopLiveBudgetMonitor()
        val started = activeTaskStartedAt
        val standalone = activeRecipe == null && activeTaskReproductionOf == null && activeTaskRepair == null
        val status = when {
            error == "Stopped" -> "stopped"
            error == "Cancelled" -> "cancelled"
            error != null -> "failed"
            exitCode == 0 -> "success"
            else -> "failed"
        }
        taskHistory.add(0, TaskHistoryEntry(
            task = task,
            startedAt = started,
            durationMs = (System.currentTimeMillis() - started).coerceAtLeast(0),
            exitCode = exitCode,
            status = status,
            output = DebugAssist.safeHistoryOutput(activeTaskOutput.snapshot(), error),
            reproductionOf = activeTaskReproductionOf,
            repair = activeTaskRepair,
            recipeStep = activeRecipe?.display,
            workflowLink = activeRecipe?.let(WorkflowExecutionEvidence::fromCursor),
            resourcesBefore = activeTaskResources,
            resourcesAfter = runCatching { WorkspaceResourceContext.collect(this, projectRoot) }.getOrNull(),
            commandDigest = activeTaskCommandDigest,
            environment = activeTaskEnvironment,
        ))
        while (taskHistory.size > 8) taskHistory.removeAt(taskHistory.lastIndex)
        activeTaskName = null
        activeTaskReproductionOf = null
        activeTaskRepair = null
        activeRecipe = null
        activeTaskStartedAt = 0L
        activeTaskResources = null
        activeTaskCommandDigest = null
        activeTaskEnvironment = null
        activeTaskOutput = TaskLogTriage.Capture()
        saveTaskHistory()
        renderTaskHistory()
        recordWorkflowTaskEvent(task, exitCode, error, standalone)
    }

    private fun copyLatestFailureDiagnosis() {
        val failed = taskHistory.firstOrNull { it.status == "failed" }
        if (failed == null) {
            Toast.makeText(this, "No failed build or test run is available to diagnose.", Toast.LENGTH_SHORT).show()
            return
        }
        copyTaskDiagnosis(failed)
    }

    private fun showTaskLogTriage(entry: TaskHistoryEntry) {
        val analysis = TaskExecutionPath.analyze(entry.output)
        val report = TextView(this).apply {
            text = TaskExecutionPath.render(analysis) + "\n\n" + TaskLogTriage.summarize(entry.output) + "\n\n" +
                WorkspaceResourceContext.report(entry.resourcesBefore, entry.resourcesAfter)
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        val history = taskHistory.toList()
        val records = history.map { it.runLink() }
        val origin = history.indexOf(entry)
        val links = TaskReproductionPolicy.linkedRuns(records, origin)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            if (entry.workflowLink != null) addView(actionItem("Workflow execution evidence") { showWorkflowEvidence(entry) })
            addView(actionItem("Cross-task diagnostic graph") { showCrossTaskDiagnosticGraph() })
            if (links.isNotEmpty()) addView(actionItem("Compare linked runs (${links.size})") {
                val runs = links.map { history[it] }
                val labels = runs.mapIndexed { position, run ->
                    val depth = TaskReproductionPolicy.ancestors(records, links[position]).indexOf(origin) + 1
                    val kind = run.repair?.let { "Verification · ${it.digest.take(12)}" } ?: "Rerun"
                    "Step $depth · $kind · ${run.status} · ${android.text.format.DateFormat.format("MM-dd HH:mm:ss", run.startedAt)}"
                }
                AlertDialog.Builder(this@ProjectIdeActivity).setTitle("Linked runs · ${entry.task}")
                    .setItems(labels.toTypedArray()) { _, index -> showReproductionComparison(runs[index]) }
                    .setNegativeButton("Back", null).show()
            })
            addView(report)
        }
        val builder = AlertDialog.Builder(this).setTitle("Task log triage · ${entry.task}")
            .setView(ScrollView(this).apply { addView(content) })
            .setNegativeButton("Close", null)
            .setPositiveButton("Prepare diagnosis") { _, _ -> copyTaskDiagnosis(entry) }
        if (analysis.sourceLocations.isNotEmpty()) builder.setNeutralButton("Source locations") { _, _ ->
            val locations = analysis.sourceLocations
            val labels = locations.map { l -> l.path + ":" + l.line + (l.column?.let { c -> ":${c}" } ?: "") + " — " + l.clue }.toTypedArray()
            AlertDialog.Builder(this).setTitle("Task source locations")
                .setItems(labels) { _, index ->
                    val location = locations[index]
                    val entry = ProjectIntelligence.MapEntry(location.path, "Task source location", location.path)
                    val file = ProjectIntelligence.resolveMapFile(projectRoot, entry)
                    if (file == null) Toast.makeText(this, "Source location unavailable or outside the project.", Toast.LENGTH_SHORT).show()
                    else runEditorAction { openFile(file, location.line) }
                }.setNegativeButton("Close", null).show()
        }
        builder.show()
    }

    private fun showCrossTaskDiagnosticGraph() {
        val root = projectRoot
        val history = taskHistory.toList()
        val progress = AlertDialog.Builder(this).setTitle("Comparing retained task logs")
            .setMessage("Looking for exact shared diagnostic clues. No tasks are running.")
            .setNegativeButton("Cancel", null).show()
        Thread {
            val graph = CrossTaskDiagnosticGraph.graph(history.map {
                CrossTaskDiagnosticGraph.Run(it.id, it.task, it.status, it.exitCode, it.output)
            })
            val message = graph.render()
            runOnUiThread {
                if (isFinishing || isDestroyed || !progress.isShowing) return@runOnUiThread
                progress.dismiss()
                if (projectRoot != root || taskHistory.toList() != history) {
                    Toast.makeText(this, "Task history changed. Open the graph again.", Toast.LENGTH_LONG).show()
                    return@runOnUiThread
                }
                val report = TextView(this).apply {
                    text = message
                    setTextIsSelectable(true)
                    textSize = 12f
                    typeface = Typeface.MONOSPACE
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                }
                val dialog = AlertDialog.Builder(this).setTitle("Cross-task diagnostic graph")
                    .setView(ScrollView(this).apply { addView(report) })
                    .setNegativeButton("Close", null)
                if (graph.runs.isNotEmpty()) dialog.setPositiveButton("Inspect run") { _, _ ->
                    val labels = graph.runs.mapIndexed { index, run -> "${index + 1}. ${WorkflowRecipe.label(run.task)} · ${run.id.take(8)}" }
                    AlertDialog.Builder(this).setTitle("Inspect retained failure")
                        .setItems(labels.toTypedArray()) { _, index ->
                            val selected = history.singleOrNull { it.id == graph.runs[index].id }
                            if (selected != null && projectRoot == root && taskHistory.count { it.id == selected.id } == 1 &&
                                taskHistory.any { it == selected }) showTaskLogTriage(selected)
                            else Toast.makeText(this, "Run is no longer retained or changed.", Toast.LENGTH_LONG).show()
                        }.setNegativeButton("Back", null).show()
                }
                dialog.show()
            }
        }.start()
    }

    private fun copyTaskDiagnosis(failed: TaskHistoryEntry) {
        val prompt = DebugAssist.createPrompt(
            projectName = projectRoot.name,
            task = failed.task,
            exitCode = failed.exitCode ?: -1,
            error = null,
            output = failed.output,
            workflowEvidence = workflowEvidence(failed)?.render(),
        )
        if (prompt == null) {
            Toast.makeText(this, "The selected run did not contain a failure.", Toast.LENGTH_SHORT).show()
            return
        }
        showTaskDiagnosisPrompt(failed, prompt)
    }

    /** Let the user inspect the redacted prompt before copying or inserting it into an agent. */
    private fun showTaskDiagnosisPrompt(failed: TaskHistoryEntry, prompt: String) {
        val identity = DiagnosisPeerReview.identity(
            failed.task, failed.startedAt, failed.exitCode ?: -1, prompt,
        )
        val receipt = identity?.let(::readDiagnosisReview)
        val agents = diagnosisAgentSessions()
        val header = buildString {
            if (identity != null) {
                append("Task: ${failed.task}\nRun startedAt: ${failed.startedAt}\nExit code: ${failed.exitCode ?: -1}\n")
                append("Diagnosis prompt SHA-256: ${identity.digest}\n")
                receipt?.let {
                    val captured = it.response?.let { evidence ->
                        " · captured response ${evidence.verdict?.label ?: "without a single verdict"} · excerpt SHA-256 ${evidence.digest}"
                    }.orEmpty()
                    append("${it.outcome.label} · ${it.reviewer.kind} session #${it.reviewer.id} · ${it.transport.label}$captured (advisory)\n\n")
                } ?: append("No peer review recorded (advisory)\n\n")
            }
            append(prompt)
        }
        val preview = TextView(this).apply {
            text = header
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        val scroll = ScrollView(this).apply {
            addView(preview, ViewGroup.LayoutParams(-1, -2))
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            if (identity != null) {
                if (identity.task in WorkflowRecipe.allowed) addView(actionItem("Verify signed reviewer assertion…") {
                    SignedReviewDialog.show(this@ProjectIdeActivity) { verdict -> SignedReviewAssertion.diagnosis(identity, verdict) }
                })
                addView(actionItem(
                    if (receipt == null) "Peer review" else "Peer review outcome",
                ) {
                    if (receipt == null) requestDiagnosisPeerReview(failed, prompt, identity)
                    else showDiagnosisReviewOutcome(failed, prompt, identity, receipt)
                })
            }
            addView(scroll)
        }
        val builder = AlertDialog.Builder(this)
            .setTitle("Review secret-redacted diagnosis")
            .setView(content)
            .setNegativeButton("Close", null)
            .setNeutralButton("Copy prompt") { _, _ ->
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("ClydeVibe agent diagnosis", prompt))
                Toast.makeText(this, "Diagnosis prompt copied.", Toast.LENGTH_SHORT).show()
            }
        if (agents.isNotEmpty()) {
            builder.setPositiveButton("Choose agent") { _, _ -> chooseDiagnosisAgent(prompt) }
        } else {
            builder.setPositiveButton("Close", null)
        }
        builder.show()
    }

    private fun diagnosisReviewAgent(session: TerminalSession) =
        DiagnosisPeerReview.Agent(session.id, session.startedAtMs, session.kind.label)

    private fun diagnosisReviewStorageKey(identity: DiagnosisPeerReview.Identity): String =
        "${projectRoot.absolutePath}|${identity.task}|${identity.startedAt}|${identity.digest}"

    private fun requestDiagnosisPeerReview(failed: TaskHistoryEntry, diagnosisPrompt: String, identity: DiagnosisPeerReview.Identity) {
        val prompt = DiagnosisPeerReview.prompt(diagnosisPrompt, identity)
        if (prompt == null) {
            AlertDialog.Builder(this).setTitle("Peer handoff unavailable")
                .setMessage("The checked diagnosis prompt may contain credential-like content, unsupported characters, or excessive length. Review it manually; no review prompt was sent.")
                .setPositiveButton("Back") { _, _ -> showTaskDiagnosisPrompt(failed, diagnosisPrompt) }.show()
            return
        }
        val agents = diagnosisAgentSessions()
        if (agents.size < 2) {
            AlertDialog.Builder(this).setTitle("Two running agents required")
                .setMessage("Start a separate agent session and return to the diagnosis prompt. ClydeVibe will not label a self-review as independent.")
                .setPositiveButton("Back") { _, _ -> showTaskDiagnosisPrompt(failed, diagnosisPrompt) }.show()
            return
        }
        fun labelAgent(agent: TerminalSession) = "${agent.kind.label} #${agent.id} · ${agent.displayTitle}"
        AlertDialog.Builder(this).setTitle("Select the agent that supplied or received the diagnosis")
            .setItems(agents.map(::labelAgent).toTypedArray()) { _, index ->
                val author = agents.getOrNull(index) ?: return@setItems
                val reviewers = diagnosisAgentSessions()
                    .filter { DiagnosisPeerReview.distinct(diagnosisReviewAgent(author), diagnosisReviewAgent(it)) }
                    .sortedBy { it.kind == author.kind }
                if (reviewers.isEmpty()) {
                    showTaskDiagnosisPrompt(failed, diagnosisPrompt)
                    return@setItems
                }
                AlertDialog.Builder(this).setTitle("Select a separate reviewer")
                    .setItems(reviewers.map(::labelAgent).toTypedArray()) { _, which ->
                        val reviewer = reviewers.getOrNull(which) ?: return@setItems
                        val report = TextView(this).apply {
                            text = prompt
                            textSize = 12f
                            typeface = Typeface.MONOSPACE
                            setTextIsSelectable(true)
                            setPadding(dp(12), dp(10), dp(12), dp(10))
                        }
                        AlertDialog.Builder(this).setTitle("Diagnosis review handoff · ${labelAgent(reviewer)}")
                            .setMessage("Review this single-line prompt before inserting it into an empty agent prompt. No Enter is sent and no agent output is read. The review is advisory and does not apply a patch or prove reviewer origin.")
                            .setView(ScrollView(this).apply { addView(report) })
                            .setNegativeButton("Cancel") { _, _ -> showTaskDiagnosisPrompt(failed, diagnosisPrompt) }
                            .setPositiveButton("Insert for review") { _, _ ->
                                val stillRunning = terminalService?.sessions?.any { it === reviewer && it.isRunning && !it.userClosed } == true
                                val authorRunning = terminalService?.sessions?.any { it === author && it.isRunning && !it.userClosed } == true
                                val currentPrompt = DebugAssist.createPrompt(
                                    projectName = projectRoot.name,
                                    task = failed.task,
                                    exitCode = failed.exitCode ?: -1,
                                    error = null,
                                    output = failed.output,
                                    workflowEvidence = workflowEvidence(failed)?.render(),
                                )
                                val currentIdentity = currentPrompt?.let {
                                    DiagnosisPeerReview.identity(failed.task, failed.startedAt, failed.exitCode ?: -1, it)
                                }
                                if (!stillRunning || !authorRunning ||
                                    !DiagnosisPeerReview.distinct(diagnosisReviewAgent(author), diagnosisReviewAgent(reviewer)) ||
                                    currentIdentity != identity || currentPrompt != diagnosisPrompt ||
                                    DiagnosisPeerReview.prompt(diagnosisPrompt, identity) != prompt) {
                                    Toast.makeText(this, "The diagnosis or agent sessions changed; review them again.", Toast.LENGTH_LONG).show()
                                    return@setPositiveButton
                                }
                                val requested = DiagnosisPeerReview.Receipt(
                                    identity, diagnosisReviewAgent(author), diagnosisReviewAgent(reviewer),
                                    System.currentTimeMillis(), DiagnosisPeerReview.Outcome.REQUESTED, DiagnosisPeerReview.Transport.QUEUED,
                                )
                                writeDiagnosisReview(requested)
                                terminalService?.setActiveSession(reviewer)
                                reviewer.pasteWithTransportReceipt(prompt) { success ->
                                    DiagnosisPeerReview.updateTransport(readDiagnosisReview(identity), requested, success)?.let { updated ->
                                        writeDiagnosisReview(updated)
                                        if (!isDestroyed && !isFinishing) Toast.makeText(this,
                                            if (success) "Local PTY write confirmed. Check the prompt before submitting it yourself." else
                                                "PTY delivery is unconfirmed. Check the agent prompt before retrying or submitting.",
                                            Toast.LENGTH_LONG,
                                        ).show()
                                    }
                                }
                                startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
                                Toast.makeText(this, "Review prompt queued; check delivery in the agent terminal before submitting.", Toast.LENGTH_LONG).show()
                            }.show()
                    }.setNegativeButton("Cancel") { _, _ -> showTaskDiagnosisPrompt(failed, diagnosisPrompt) }.show()
            }.setNegativeButton("Cancel") { _, _ -> showTaskDiagnosisPrompt(failed, diagnosisPrompt) }.show()
    }

    private fun readDiagnosisReview(identity: DiagnosisPeerReview.Identity): DiagnosisPeerReview.Receipt? = runCatching {
        val key = diagnosisReviewStorageKey(identity)
        val item = JSONObject(getSharedPreferences("diagnosis_peer_review", MODE_PRIVATE).getString(key, null) ?: return@runCatching null)
        if (item.optString("task") != identity.task || item.optLong("startedAt") != identity.startedAt ||
            item.optInt("exitCode") != identity.exitCode || item.optString("digest") != identity.digest) return@runCatching null
        fun agent(prefix: String) = DiagnosisPeerReview.Agent(item.getInt(prefix + "Id"), item.getLong(prefix + "Start"), item.getString(prefix + "Kind"))
        val author = agent("author")
        val reviewer = agent("reviewer")
        if (!DiagnosisPeerReview.distinct(author, reviewer)) return@runCatching null
        val response = DiagnosisPeerReview.restoreResponse(
            item.optString("responseDigest"), item.optString("responseExcerpt"),
            item.optString("responseVerdict"), item.optLong("responseCapturedAt"), identity,
        )
        DiagnosisPeerReview.Receipt(identity, author, reviewer, item.getLong("requestedAt"), DiagnosisPeerReview.Outcome.valueOf(item.getString("outcome")),
            runCatching { DiagnosisPeerReview.Transport.valueOf(item.optString("transport")) }.getOrDefault(DiagnosisPeerReview.Transport.LEGACY),
            response)
    }.getOrNull()

    private fun writeDiagnosisReview(receipt: DiagnosisPeerReview.Receipt) {
        val item = JSONObject().apply {
            put("task", receipt.identity.task); put("startedAt", receipt.identity.startedAt)
            put("exitCode", receipt.identity.exitCode); put("digest", receipt.identity.digest)
            put("requestedAt", receipt.requestedAt); put("outcome", receipt.outcome.name); put("transport", receipt.transport.name)
            put("authorId", receipt.author.id); put("authorStart", receipt.author.startedAt); put("authorKind", receipt.author.kind)
            put("reviewerId", receipt.reviewer.id); put("reviewerStart", receipt.reviewer.startedAt); put("reviewerKind", receipt.reviewer.kind)
            receipt.response?.let { evidence ->
                put("responseDigest", evidence.digest)
                put("responseExcerpt", evidence.excerpt)
                put("responseCapturedAt", evidence.capturedAt)
                evidence.verdict?.let { put("responseVerdict", it.name) }
            }
        }
        getSharedPreferences("diagnosis_peer_review", MODE_PRIVATE).edit()
            .putString(diagnosisReviewStorageKey(receipt.identity), item.toString())
            .commit()
    }

    private fun showDiagnosisReviewOutcome(
        failed: TaskHistoryEntry,
        diagnosisPrompt: String,
        identity: DiagnosisPeerReview.Identity,
        receipt: DiagnosisPeerReview.Receipt,
    ) {
        val outcomes = listOf(DiagnosisPeerReview.Outcome.APPROVED, DiagnosisPeerReview.Outcome.CHANGES, DiagnosisPeerReview.Outcome.INCONCLUSIVE)
        val actions = outcomes.map { it.label } + listOf("Capture reviewer response", "Request new peer review")
        AlertDialog.Builder(this).setTitle("Record personally reviewed outcome (advisory)")
            .setItems(actions.toTypedArray()) { _, index ->
                when {
                    index == outcomes.size -> captureDiagnosisReviewResponse(failed, diagnosisPrompt, identity, receipt)
                    index == outcomes.size + 1 -> requestDiagnosisPeerReview(failed, diagnosisPrompt, identity)
                    else -> {
                        outcomes.getOrNull(index)?.let { outcome ->
                            val updated = DiagnosisPeerReview.updateOutcome(readDiagnosisReview(identity), receipt, outcome)
                            if (updated != null) writeDiagnosisReview(updated)
                            else Toast.makeText(this, "Review request changed. Reopen the current receipt before recording an outcome.", Toast.LENGTH_LONG).show()
                        }
                        showTaskDiagnosisPrompt(failed, diagnosisPrompt)
                    }
                }
            }.setNegativeButton("Back") { _, _ -> showTaskDiagnosisPrompt(failed, diagnosisPrompt) }.show()
    }

    private fun captureDiagnosisReviewResponse(
        failed: TaskHistoryEntry,
        diagnosisPrompt: String,
        identity: DiagnosisPeerReview.Identity,
        receipt: DiagnosisPeerReview.Receipt,
    ) {
        val reviewer = terminalService?.sessions?.firstOrNull {
            it.id == receipt.reviewer.id && it.startedAtMs == receipt.reviewer.startedAt &&
                it.kind.label == receipt.reviewer.kind && it.isRunning && !it.userClosed
        }
        if (reviewer == null) {
            Toast.makeText(this, "The reviewer session is no longer available. Captured response was not recorded.", Toast.LENGTH_LONG).show()
            showDiagnosisReviewOutcome(failed, diagnosisPrompt, identity, receipt)
            return
        }
        val transcript = synchronized(reviewer.emulator.lock) {
            val end = (reviewer.emulator.totalLines() - 1).coerceAtLeast(0)
            val start = (reviewer.emulator.totalLines() - TerminalService.SCROLLBACK_LINES).coerceAtLeast(0)
            reviewer.emulator.getText(start, 0, end, (reviewer.emulator.cols - 1).coerceAtLeast(0))
        }
        val handoff = DiagnosisPeerReview.prompt(diagnosisPrompt, identity)
        val evidence = handoff?.let { DiagnosisPeerReview.captureResponse(transcript, identity, System.currentTimeMillis(), it) }
        val updated = evidence?.let { DiagnosisPeerReview.attachResponse(readDiagnosisReview(identity), receipt, it) }
        if (updated == null) {
            Toast.makeText(this, "Reviewer output did not cite the checked task, startedAt, and diagnosis prompt digest outside the handoff prompt. Nothing was recorded.", Toast.LENGTH_LONG).show()
            showDiagnosisReviewOutcome(failed, diagnosisPrompt, identity, receipt)
            return
        }
        writeDiagnosisReview(updated)
        AlertDialog.Builder(this).setTitle("Captured reviewer response (advisory)")
            .setMessage("This excerpt is bound to the checked diagnosis identity. It does not prove the reviewer is independent, and it does not approve any patch.\n\n${updated.response?.verdict?.label ?: "No single verdict line was found."}\nExcerpt SHA-256: ${updated.response?.digest}")
            .setPositiveButton("Back") { _, _ -> showTaskDiagnosisPrompt(failed, diagnosisPrompt) }
            .show()
    }

    private fun diagnosisAgentSessions(): List<TerminalSession> =
        runningTerminalSessions()
            .filter { it.kind != SessionKind.SHELL && it.isRunning && !it.userClosed }
            .sortedByDescending { it.lastOutputAtMs }

    private fun chooseDiagnosisAgent(prompt: String, purpose: String = "diagnosis") {
        val agents = diagnosisAgentSessions()
        if (agents.isEmpty()) {
            Toast.makeText(this, "No running agent session is available. Copy the prompt or start an agent first.", Toast.LENGTH_LONG).show()
            return
        }
        val labels = agents.map { "${it.kind.label.uppercase()} · ${it.displayTitle}" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Choose an agent session")
            .setItems(labels) { _, which ->
                val target = agents.getOrNull(which) ?: return@setItems
                AlertDialog.Builder(this)
                    .setTitle("Insert $purpose into ${target.displayTitle}?")
                    .setMessage(
                        (if (purpose == "diagnosis") "The prompt is bounded and secret-redacted. It asks for analysis and a proposed diff only. "
                        else "This is a bounded, dated project inventory for context only. No file content or raw script bodies are included. ") +
                            "ClydeVibe will insert it into the agent's terminal input without pressing Enter. " +
                            "Make sure the agent is at an empty prompt, review the text, then press Enter yourself."
                    )
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Insert prompt") { _, _ ->
                        val stillRunning = terminalService?.sessions?.any {
                            it === target && it.isRunning && !it.userClosed
                        } == true
                        if (!stillRunning) {
                            Toast.makeText(this, "That agent session is no longer running.", Toast.LENGTH_LONG).show()
                            return@setPositiveButton
                        }
                        terminalService?.setActiveSession(target)
                        target.emulator.paste(DebugAssist.toAgentInput(prompt))
                        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
                        Toast.makeText(this, "Prompt inserted. Review it in the agent terminal and press Enter to submit.", Toast.LENGTH_LONG).show()
                    }
                    .show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    /** Reproduction is an explicit user action; build scripts may write project outputs. */
    private fun confirmTaskReproduction(entry: TaskHistoryEntry) {
        if (!TaskReproductionPolicy.canRerun(entry.task, entry.status)) return
        AlertDialog.Builder(this)
            .setTitle("Re-run failed ${entry.task}?")
            .setMessage("This will execute the project's configured ${entry.task} task again. Build scripts may write generated outputs. Any currently running IDE task will be cancelled first.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Re-run") { _, _ -> launchProjectCommand(entry.task, reproductionOf = entry.id) }
            .show()
    }

    private fun loadTaskHistory() {
        taskHistory.clear()
        val raw = getSharedPreferences("project_task_history", MODE_PRIVATE)
            .getString(projectRoot.absolutePath, "[]") ?: "[]"
        runCatching {
            val items = JSONArray(raw)
            for (index in 0 until minOf(items.length(), 8)) {
                val item = items.getJSONObject(index)
                taskHistory += TaskHistoryEntry(
                    task = item.optString("task", "task"),
                    startedAt = item.optLong("startedAt"),
                    durationMs = item.optLong("durationMs"),
                    exitCode = WorkflowExecutionEvidence.strictInt(item, "exitCode"),
                    status = item.optString("status", "failed"),
                    output = DebugAssist.safeHistoryOutput(item.optString("output"), null),
                    id = item.optString("id").takeIf { it.isNotBlank() } ?: java.util.UUID.randomUUID().toString(),
                    reproductionOf = item.optString("reproductionOf").takeIf { it.isNotBlank() && !item.isNull("reproductionOf") },
                    repair = TaskReproductionPolicy.restoreRepairIdentity(item.optString("repairHead"), item.optString("repairDigest")),
                    recipeStep = item.optString("recipeStep").take(100).takeIf { it.isNotBlank() && !item.isNull("recipeStep") },
                    workflowLink = WorkflowExecutionEvidence.readLink(item),
                    resourcesBefore = WorkspaceResourceContext.decode(item.optJSONObject("resourcesBefore")),
                    resourcesAfter = WorkspaceResourceContext.decode(item.optJSONObject("resourcesAfter")),
                    commandDigest = (item.opt("commandDigest") as? String)?.takeIf { it.matches(Regex("[0-9a-f]{64}")) },
                    environment = RunEnvironmentObservation.decode(item.optJSONObject("environment")),
                    environmentAfter = RunEnvironmentObservation.decode(item.optJSONObject("environmentAfter")),
                    buildSnapshotReviewed = item.opt("buildSnapshotReviewed") == true,
                )
            }
        }
    }

    private fun saveTaskHistory() {
        val items = JSONArray()
        taskHistory.take(8).forEach { entry ->
            items.put(JSONObject().apply {
                put("task", entry.task)
                put("id", entry.id)
                entry.reproductionOf?.let { put("reproductionOf", it) }
                entry.repair?.let { put("repairHead", it.head); put("repairDigest", it.digest) }
                entry.recipeStep?.let { put("recipeStep", it) }
                entry.workflowLink?.let { WorkflowExecutionEvidence.writeLink(this, it) }
                entry.resourcesBefore?.let { put("resourcesBefore", WorkspaceResourceContext.encode(it)) }
                entry.resourcesAfter?.let { put("resourcesAfter", WorkspaceResourceContext.encode(it)) }
                entry.commandDigest?.let { put("commandDigest", it) }
                entry.environment?.let { put("environment", RunEnvironmentObservation.encode(it)) }
                entry.environmentAfter?.let { put("environmentAfter", RunEnvironmentObservation.encode(it)) }
                if (entry.buildSnapshotReviewed) put("buildSnapshotReviewed", true)
                put("startedAt", entry.startedAt)
                put("durationMs", entry.durationMs)
                if (entry.exitCode == null) put("exitCode", JSONObject.NULL) else put("exitCode", entry.exitCode)
                put("status", entry.status)
                put("output", entry.output.takeLast(60_000))
            })
        }
        getSharedPreferences("project_task_history", MODE_PRIVATE).edit()
            .putString(projectRoot.absolutePath, items.toString()).apply()
    }

    private fun observedRegressionRun(entry: TaskHistoryEntry): TaskRegressionWatch.Run? {
        val raw = getSharedPreferences("project_task_history", MODE_PRIVATE).getString(projectRoot.absolutePath, null)
        val evidence = TaskAcceptance.fromHistory(raw, projectRoot.absolutePath, entry.id) ?: return null
        // Read the adjuncts from the same retained record, not merely an in-memory cached row.
        return runCatching {
            val rows = JSONArray(raw)
            val row = (0 until rows.length()).map { rows.getJSONObject(it) }.single { it.opt("id") == entry.id }
            TaskRegressionWatch.Run(evidence, (row.opt("commandDigest") as? String)?.takeIf { it.matches(Regex("[0-9a-f]{64}")) },
                WorkspaceResourceContext.decode(row.optJSONObject("resourcesBefore")),
                WorkspaceResourceContext.decode(row.optJSONObject("resourcesAfter"))).takeIf(TaskRegressionWatch::valid)
        }.getOrNull()
    }

    private fun showRegressionWatch() {
        val project = TaskAcceptance.projectId(projectRoot.absolutePath)
        val prefs = getSharedPreferences("project_regression_baselines", MODE_PRIVATE)
        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(8), dp(12), dp(8)) }
        val dialog = AlertDialog.Builder(this).setTitle("Regression watch")
            .setView(ScrollView(this).apply { addView(panel) }).setPositiveButton("Close", null).create()
        panel.addView(label("Select an observed build, test or bundle baseline. No tasks run automatically.", 13f, 0xffa9b8c9.toInt()))
        WorkflowRecipe.allowed.forEach { task ->
            val key = "$project:$task"
            val rawBaseline = prefs.getString(key, null)
            val baseline = TaskRegressionWatch.decode(rawBaseline, project, task)
            val candidates = taskHistory.filter { it.task == task }.mapNotNull { entry ->
                observedRegressionRun(entry)?.let { entry to it }
            }
            panel.addView(label(WorkflowRecipe.label(task), 15f, 0xff83cfff.toInt()))
            panel.addView(label(baseline?.let {
                "Baseline: ${it.evidence.status} · ${it.evidence.runId.take(8)} · " +
                    android.text.format.DateFormat.format("yyyy-MM-dd HH:mm", it.evidence.startedAt)
            } ?: if (rawBaseline == null) "No baseline selected" else "Stored baseline invalid; clear or replace explicitly.", 12f, 0xffa9b8c9.toInt()))
            if (candidates.isNotEmpty()) panel.addView(actionItem("Select baseline") {
                dialog.dismiss()
                AlertDialog.Builder(this).setTitle("Choose ${WorkflowRecipe.label(task)} baseline")
                    .setItems(candidates.map { (entry, _) -> "${entry.status} · ${android.text.format.DateFormat.format("yyyy-MM-dd HH:mm", entry.startedAt)} · ${entry.id.take(8)}" }.toTypedArray()) { _, index ->
                        val (entry, selected) = candidates[index]
                        AlertDialog.Builder(this).setTitle("Record baseline?")
                            .setMessage("Store the selected run fingerprint, result and available resource readings. This replaces only this task's previous baseline, not project files or run history.")
                            .setNegativeButton("Back") { _, _ -> showRegressionWatch() }
                            .setPositiveButton("Record") { _, _ ->
                                if (prefs.getString(key, null) != rawBaseline || observedRegressionRun(entry) != selected ||
                                    !prefs.edit().putString(key, TaskRegressionWatch.encode(selected)).commit()) {
                                    Toast.makeText(this, "Baseline or run changed; nothing was replaced.", Toast.LENGTH_LONG).show()
                                }
                                showRegressionWatch()
                            }.show()
                    }.setNegativeButton("Back") { _, _ -> showRegressionWatch() }.show()
            })
            if (baseline != null) {
                val latest = candidates.map { it.second }.filter { TaskRegressionWatch.compare(baseline, it) != null }
                    .maxByOrNull { it.evidence.startedAt }
                if (latest != null) {
                    val outcome = TaskRegressionWatch.compare(baseline, latest)
                    val outcomeLabel = when (outcome) {
                        TaskRegressionWatch.Outcome.REGRESSION_WARNING -> "Regression warning: latest run failed after successful baseline."
                        TaskRegressionWatch.Outcome.RECOVERY_OBSERVED -> "Recovery observed: latest run succeeded after failed baseline."
                        TaskRegressionWatch.Outcome.SAME_RESULT -> "Same observed result category."
                        else -> "Comparison inconclusive."
                    }
                    panel.addView(label(outcomeLabel, 12f, 0xffa9b8c9.toInt()))
                    panel.addView(actionItem("Compare latest newer run") {
                        val report = TaskRegressionWatch.render(baseline, latest) ?: return@actionItem
                        AlertDialog.Builder(this).setTitle("Observed run comparison").setMessage(report).setPositiveButton("Close", null).show()
                    })
                } else panel.addView(label("No newer matching retained run.", 12f, 0xffa9b8c9.toInt()))
            }
            if (rawBaseline != null) panel.addView(actionItem("Clear baseline") {
                dialog.dismiss()
                AlertDialog.Builder(this).setTitle("Clear ${WorkflowRecipe.label(task)} baseline?")
                    .setMessage("Only the private comparison reference will be removed.")
                    .setNegativeButton("Back") { _, _ -> showRegressionWatch() }
                    .setPositiveButton("Clear") { _, _ ->
                        if (prefs.getString(key, null) == rawBaseline) prefs.edit().remove(key).commit()
                        showRegressionWatch()
                    }.show()
            })
        }
        dialog.show()
    }

    private fun linkTaskAcceptanceEvidence(entry: TaskHistoryEntry) {
        fun observed() = TaskAcceptance.fromHistory(
            getSharedPreferences("project_task_history", MODE_PRIVATE).getString(projectRoot.absolutePath, null),
            projectRoot.absolutePath, entry.id)
        val evidence = observed()
        if (evidence == null) {
            Toast.makeText(this, "Run evidence is unavailable or ambiguous. Refresh task history.", Toast.LENGTH_LONG).show()
            return
        }
        val tasks = TaskInboxStore.load(this).orEmpty().filter {
            it.state !in setOf(TaskInbox.State.PREPARING, TaskInbox.State.COMPLETE) &&
                (it.evidenceProject == null || it.evidenceProject == evidence.project)
        }
        val options = tasks.flatMap { task -> task.criteria.map { task to it } }
        if (options.isEmpty()) {
            Toast.makeText(this, "Create an acceptance criterion in the task inbox first.", Toast.LENGTH_LONG).show()
            return
        }
        AlertDialog.Builder(this).setTitle("Link retained run to criterion")
            .setItems(options.map { (task, criterion) ->
                "${task.text.take(80)} · ${criterion.description.take(100)}"
            }.toTypedArray()) { _, index ->
                val (task, criterion) = options[index]
                AlertDialog.Builder(this).setTitle("Review evidence link")
                    .setMessage("${projectRoot.name} · ${evidence.task} · ${evidence.status} · exit ${evidence.exitCode ?: "unknown"}\n" +
                        "Run ${evidence.runId} · ${java.text.DateFormat.getDateTimeInstance().format(java.util.Date(evidence.startedAt))}\n" +
                        "Fingerprint: ${evidence.digest}\n\nCriterion: ${criterion.description}\n" +
                        "Store exact retained runner metadata and fingerprint, not the log. This resets criterion review to Pending; evaluate the evidence yourself.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Link for review") { _, _ ->
                        val next = if (observed() == evidence) TaskInbox.linkEvidence(task, criterion.id, evidence, System.currentTimeMillis()) else null
                        if (next == null || !TaskInboxStore.replace(this, task, next)) {
                            Toast.makeText(this, "Run or task changed; no evidence was linked.", Toast.LENGTH_LONG).show()
                        } else Toast.makeText(this, "Evidence linked; review the criterion in Task inbox.", Toast.LENGTH_LONG).show()
                    }.show()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun renderTaskHistory() {
        val container = taskHistoryContainer ?: return
        container.removeAllViews()
        if (taskHistory.isEmpty()) {
            container.addView(label("No previous runs", 11f, 0xff718096.toInt()).apply {
                setPadding(dp(10), 0, dp(10), 0)
            })
            return
        }
        taskHistory.forEach { entry ->
            val marker = when (entry.status) {
                "success" -> "✓"
                "stopped" -> "■"
                "cancelled" -> "↻"
                else -> "!"
            }
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
            }
            val rerunMarker = if (entry.repair != null) " · verification" else if (entry.reproductionOf != null) " · rerun" else if (entry.recipeStep != null) " · recipe" else ""
            row.addView(actionItem("$marker ${entry.task.uppercase()} · ${android.text.format.DateFormat.format("HH:mm", entry.startedAt)}$rerunMarker") {
                taskOutput?.text = entry.output
                val elapsed = (entry.durationMs / 1000).coerceAtLeast(0)
                taskStatus?.text = "${entry.task.replaceFirstChar { it.uppercase() }} · ${entry.status} · ${elapsed}s" +
                    (entry.exitCode?.let { " · exit $it" } ?: "") + (entry.recipeStep?.let { " · $it" } ?: "")
            }, LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (entry.task in WorkflowRecipe.allowed) {
                row.addView(actionItem("Link") { linkTaskAcceptanceEvidence(entry) }.apply {
                    contentDescription = "Link retained run to task acceptance criterion"
                })
            }
            if (entry.resourcesBefore != null || entry.resourcesAfter != null) {
                row.addView(actionItem("Resources") {
                    AlertDialog.Builder(this).setTitle("Run resource context")
                        .setMessage(WorkspaceResourceContext.report(entry.resourcesBefore, entry.resourcesAfter))
                        .setPositiveButton("Close", null).show()
                })
            }
            row.addView(actionItem("Tools") { reviewRunEnvironment(entry) })
            row.addView(actionItem("Snapshot") { reviewBuildSnapshot(entry) })
            if (entry.status == "failed") {
                row.addView(actionItem("Triage") { showTaskLogTriage(entry) })
                row.addView(actionItem("Diagnose") { copyTaskDiagnosis(entry) })
                if (TaskReproductionPolicy.canRerun(entry.task, entry.status)) {
                    row.addView(actionItem("Re-run") { confirmTaskReproduction(entry) })
                    row.addView(actionItem("Repair") { showRepairPatchInput(entry) })
                }
            }
            if (entry.reproductionOf != null) {
                row.addView(actionItem("Compare") { showReproductionComparison(entry) })
            }
            if (entry.workflowLink != null && entry.status != "failed") {
                row.addView(actionItem("Workflow") { showWorkflowEvidence(entry) })
            }
            container.addView(row)
        }
    }

    private fun workflowEvidence(entry: TaskHistoryEntry): WorkflowExecutionEvidence.Graph? =
        WorkflowExecutionEvidence.graph(taskHistory.map {
            WorkflowExecutionEvidence.Run(it.id, it.task, it.status, it.exitCode, it.workflowLink)
        }, taskHistory.indexOf(entry))

    private fun reviewBuildSnapshot(entry: TaskHistoryEntry) {
        val outcome = IdeBuildEnvironmentSnapshot.outcomeFor(entry.status, entry.exitCode)
        val before = IdeBuildEnvironmentSnapshot.from(entry.id, entry.startedAt, entry.environment, entry.buildSnapshotReviewed, outcome)
        val after = IdeBuildEnvironmentSnapshot.from(entry.id, entry.startedAt, entry.environmentAfter, runOutcome = outcome)
        if (before == null && after == null) {
            AlertDialog.Builder(this).setTitle("Build environment snapshot")
                .setMessage("No usable observation was retained for this run. Enable tool capture before running a task, or use Tools to capture a later observation.")
                .setPositiveButton("Close", null).show()
            return
        }
        val report = buildString {
            appendLine("Run result: ${entry.status} · exit ${entry.exitCode ?: "unknown"}")
            appendLine("This is the IDE task result. No CI result is inferred.")
            appendLine()
            appendLine("Run-associated observation")
            appendLine(before?.let(IdeBuildEnvironmentSnapshot::describe) ?: "Unavailable")
            appendLine()
            appendLine("Later observation")
            append(after?.let(IdeBuildEnvironmentSnapshot::describe) ?: "Unavailable")
        }
        val dialog = AlertDialog.Builder(this).setTitle("Build environment snapshot")
            .setMessage(report).setNegativeButton("Close", null)
        if (before != null && after != null) dialog.setNeutralButton("Compare") { _, _ ->
            AlertDialog.Builder(this).setTitle("Build snapshot comparison")
                .setMessage(IdeBuildEnvironmentSnapshot.compare(before, after) ?: "Comparison unavailable.")
                .setPositiveButton("Close", null).show()
        }
        if (before != null && !entry.buildSnapshotReviewed) dialog.setPositiveButton("Mark reviewed") { _, _ ->
            val index = taskHistory.indexOf(entry)
            if (index >= 0) {
                taskHistory[index] = entry.copy(buildSnapshotReviewed = true)
                saveTaskHistory()
                renderTaskHistory()
            }
        }
        dialog.show()
    }

    private fun reviewRunEnvironment(entry: TaskHistoryEntry) {
        val dialog = AlertDialog.Builder(this).setTitle("Run tool observations")
            .setMessage("Run-associated observation\n" +
                (entry.environment?.let(RunEnvironmentObservation::describe) ?: "None") +
                "\n\nLater observation\n" + (entry.environmentAfter?.let(RunEnvironmentObservation::describe) ?: "None") +
                "\n\nCapture current system versions for Python, Git, Node, Go, Cargo, Rust and Java? " +
                "This runs fixed version commands outside the project and may take several seconds. " +
                "The observation is made now and does not verify the environment of the earlier run. " +
                "Saving replaces only the later observation.")
            .setNegativeButton("Close", null).setPositiveButton("Capture now") { _, _ ->
                captureRunEnvironment(entry)
            }.also { builder ->
                if ((entry.environment != null || entry.environmentAfter != null) &&
                    (entry.environment != null && entry.environmentAfter != null ||
                        taskHistory.any { it.id != entry.id && (it.environment != null || it.environmentAfter != null) })) {
                    builder.setNeutralButton("Compare") { _, _ -> compareRunEnvironments(entry) }
                }
            }.show()
    }

    private fun compareRunEnvironments(entry: TaskHistoryEntry) {
        val current = entry.environment ?: entry.environmentAfter ?: return
        val candidates = buildList {
            if (entry.environment != null && entry.environmentAfter != null)
                add("This run · later observation" to entry.environmentAfter)
            taskHistory.filter { it.id != entry.id }.forEach { run ->
                val label = "${run.task} · ${android.text.format.DateFormat.format("MM-dd HH:mm", run.startedAt)}"
                run.environment?.let { add("$label · run-associated" to it) }
                run.environmentAfter?.let { add("$label · later" to it) }
            }
        }
        if (candidates.isEmpty()) return
        AlertDialog.Builder(this).setTitle("Choose another observation")
            .setItems(candidates.map { it.first }.toTypedArray()) { _, index ->
                val other = candidates[index].second
                AlertDialog.Builder(this).setTitle("Tool version comparison")
                    .setMessage(RunEnvironmentObservation.compare(other, current))
                    .setPositiveButton("Close", null).show()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun captureRunEnvironment(entry: TaskHistoryEntry) {
        environmentRunner?.close()
        val root = projectRoot.absolutePath
        val target = declaredRunTarget()
        val runner = ProjectCommandRunner(env, projectRoot)
        environmentRunner = runner
        val progress = AlertDialog.Builder(this).setTitle("Checking system tool versions")
            .setMessage("Running the reviewed version checks.")
            .setNegativeButton("Cancel", null).create()
        progress.setOnDismissListener {
            if (environmentRunner === runner) {
                environmentRunner = null
                runner.close()
            }
        }
        progress.show()
        val output = StringBuilder()
        var overflow = false
        runner.run("/usr/bin/python3 -I /usr/local/bin/clydevibe-handoff-snapshot --tool-versions",
            object : ProjectCommandRunner.Listener {
                override fun onOutput(text: String) {
                    if (output.length + text.length > 1024) overflow = true else if (!overflow) output.append(text)
                }
                override fun onFinished(exitCode: Int?, error: String?) {
                    if (environmentRunner !== runner) return
                    environmentRunner = null
                    runner.close()
                    progress.dismiss()
                    if (isFinishing || isDestroyed || projectRoot.absolutePath != root) return
                    val sample = if (exitCode == 0 && error == null && !overflow)
                        RunEnvironmentObservation.parse(output.toString(), System.currentTimeMillis())?.copy(
                            target = target, buildSettings = ObservedBuildSettings.inspect(projectRoot)) else null
                    val index = taskHistory.indexOf(entry)
                    if (sample == null || index < 0) {
                        Toast.makeText(this@ProjectIdeActivity, "Tool observation unavailable or run changed.", Toast.LENGTH_LONG).show()
                        return
                    }
                    AlertDialog.Builder(this@ProjectIdeActivity).setTitle("Review current tool observation")
                        .setMessage(RunEnvironmentObservation.describe(sample))
                        .setNegativeButton("Discard", null).setPositiveButton("Save later observation") { _, _ ->
                            val current = taskHistory.indexOf(entry)
                            if (current >= 0 && projectRoot.absolutePath == root) {
                                taskHistory[current] = entry.copy(environmentAfter = sample)
                                saveTaskHistory()
                                renderTaskHistory()
                            }
                        }.show()
                }
            })
    }

    private fun showWorkflowEvidence(entry: TaskHistoryEntry) {
        val graph = workflowEvidence(entry)
        val report = TextView(this).apply {
            text = graph?.render() ?: "Workflow evidence unavailable or ambiguous. No links were inferred."
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        AlertDialog.Builder(this).setTitle("Workflow execution evidence")
            .setView(ScrollView(this).apply { addView(report) })
            .setNegativeButton("Close", null).show()
    }

    private fun TaskHistoryEntry.runLink() = TaskReproductionPolicy.RunLink(id, task, status, reproductionOf)

    /** Comparison is read-only and uses only retained, redacted task history. */
    private fun showReproductionComparison(rerun: TaskHistoryEntry) {
        val ancestors = TaskReproductionPolicy.ancestors(taskHistory.map { it.runLink() }, taskHistory.indexOf(rerun))
        val original = ancestors.firstOrNull()?.let { taskHistory[it] }
        val comparison = buildString {
            appendLine(TaskReproductionPolicy.rerunOutcome(rerun.status, rerun.exitCode))
            if (ancestors.size > 1) {
                appendLine("Retained failure chain · oldest first")
                ancestors.asReversed().forEach { index ->
                    val run = taskHistory[index]
                    val label = run.repair?.let { "Verification ${it.digest.take(12)}" }
                        ?: if (run.reproductionOf == null) "Original" else "Rerun"
                    appendLine("${android.text.format.DateFormat.format("MM-dd HH:mm:ss", run.startedAt)} · $label · exit ${run.exitCode ?: "unknown"}")
                }
                appendLine("Output below compares the selected run with its immediate parent.")
            }
            rerun.repair?.let {
                appendLine("Reviewed repair · HEAD ${it.head}")
                appendLine("Patch SHA-256: ${it.digest}")
                appendLine("Verification checks patch presence and HEAD before running the configured task. A preflight failure prevents execution.")
            }
            appendLine("The configured task may have changed since the original run. A successful exit is not proof that a patch fixed the cause.")
            appendLine()
            if (original == null) {
                appendLine("Original failure is unavailable or its history link is ambiguous.")
            } else {
                appendLine("Parent failure · ${android.text.format.DateFormat.format("yyyy-MM-dd HH:mm", original.startedAt)}")
                appendLine("Exit: ${original.exitCode?.toString() ?: "unavailable"}")
                appendLine(DebugAssist.safeHistoryOutput(original.output, null).takeLast(12_000).ifBlank { "(no output captured)" })
            }
            appendLine()
            appendLine("Rerun · ${android.text.format.DateFormat.format("yyyy-MM-dd HH:mm", rerun.startedAt)}")
            appendLine("Exit: ${rerun.exitCode?.toString() ?: "unavailable"}")
            appendLine(DebugAssist.safeHistoryOutput(rerun.output, null).takeLast(12_000).ifBlank { "(no output captured)" })
        }
        val preview = TextView(this).apply {
            text = comparison
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        AlertDialog.Builder(this)
            .setTitle("Compare ${rerun.task} ${if (rerun.repair != null) "verification" else "rerun"}")
            .setView(ScrollView(this).apply { addView(preview, ViewGroup.LayoutParams(-1, -2)) })
            .setPositiveButton("Close", null)
            .show()
    }

    private fun releaseHistory(): List<ReleaseLabHistory.Record> =
        ReleaseLabHistory.decode(getSharedPreferences("release_lab_history", MODE_PRIVATE)
            .getString(projectRoot.absolutePath, "").orEmpty())

    private fun saveReleaseHistory(record: ReleaseLabHistory.Record): Boolean {
        // Invalid metadata should not prevent a read-only inspection report from opening.
        val updated = runCatching { ReleaseLabHistory.add(releaseHistory(), record) }.getOrNull() ?: return false
        getSharedPreferences("release_lab_history", MODE_PRIVATE).edit()
            .putString(projectRoot.absolutePath, ReleaseLabHistory.encode(updated)).apply()
        return true
    }

    private fun showProjectSigningSetup() {
        val input = EditText(this).apply {
            hint = "New key alias"
            setSingleLine(true)
            filters = arrayOf(android.text.InputFilter.LengthFilter(64))
        }
        val dialog = AlertDialog.Builder(this).setTitle("New Android project signing key")
            .setMessage("For a new app or a separately managed upload key only. Do not generate a replacement for an app already signed with another key. " +
                "The Java keytool opens in a new persistent terminal, prompts for the password without putting it in a command, and creates a private PKCS12 keystore under ~/.clydevibe/signing. " +
                "Back up the keystore and password separately. No Gradle file or ClydeVibe release signing is changed.")
            .setView(input).setNegativeButton("Cancel", null).setPositiveButton("Open keytool", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val alias = input.text.toString().trim()
                if (!alias.matches(Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,63}"))) {
                    input.error = "Use 1–64 letters, digits, dots, underscores or hyphens, starting with a letter or digit."
                    return@setOnClickListener
                }
                val service = terminalService
                if (service == null) {
                    Toast.makeText(this, "Terminal service is still starting.", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val linuxPath = "/" + projectRoot.relativeTo(env.rootfs).path
                val session = service.createSession(SessionKind.SHELL, terminalView.gridCols, terminalView.gridRows, workingDirectory = linuxPath)
                if (session == null) {
                    Toast.makeText(this, "Could not start the dedicated signing terminal.", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                session.customName = "Project key setup"
                service.saveSessionProfile(session)
                terminalDock.visibility = View.VISIBLE
                attachTerminalSession(session)
                session.write("clydevibe-android signing-key ${shellQuote(alias)}\r")
                terminalView.requestFocus()
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    /** Reviews an additive Gradle signing script that reads passwords only from environment variables. */
    private fun showGradleSigningSetup() {
        val alias = EditText(this).apply {
            hint = "Key alias"
            setText("release")
            setSingleLine(true)
            filters = arrayOf(android.text.InputFilter.LengthFilter(64))
        }
        val keystore = EditText(this).apply {
            hint = "/root/.clydevibe/signing/key.../project-signing.p12"
            setSingleLine(true)
            filters = arrayOf(android.text.InputFilter.LengthFilter(400))
        }
        val fields = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), 0)
            addView(label("Signing key alias", 12f))
            addView(alias)
            addView(label("Keystore path inside the Linux environment", 12f).apply { setPadding(0, dp(10), 0, 0) })
            addView(keystore)
        }
        val dialog = AlertDialog.Builder(this).setTitle("Reviewed Android release signing")
            .setMessage("ClydeVibe can create app/clydevibe-signing.gradle and append one apply line to the app module build file. " +
                "Existing signing configuration is never overwritten. Passwords are read only from ${"CLYDEVIBE_SIGNING_STORE_PASSWORD"} and " +
                "${"CLYDEVIBE_SIGNING_KEY_PASSWORD"} environment variables in the Linux environment and are never written to project files. " +
                "This does not sign, build or publish anything, and does not change ClydeVibe release signing.")
            .setView(fields).setNegativeButton("Cancel", null).setPositiveButton("Inspect", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val keyAlias = alias.text.toString().trim()
                val keyPath = keystore.text.toString().trim()
                val root = projectRoot
                val progress = AlertDialog.Builder(this).setTitle("Inspecting signing setup")
                    .setMessage("Reading the bounded app module build file…").setNegativeButton("Cancel", null).show()
                Thread {
                    val result = GradleSigningConfig.inspect(root, keyAlias, keyPath)
                    runOnUiThread {
                        if (isFinishing || isDestroyed || !progress.isShowing) return@runOnUiThread
                        progress.dismiss()
                        val plan = result.plan
                        if (result.status != GradleSigningConfig.Status.READY || plan == null) {
                            AlertDialog.Builder(this).setTitle("Signing setup not ready")
                                .setMessage(result.message).setPositiveButton("Close", null).show()
                            return@runOnUiThread
                        }
                        dialog.dismiss()
                        showGradleSigningReview(root, plan, result.message)
                    }
                }.start()
            }
        }
        dialog.show()
    }

    private fun showGradleSigningReview(root: File, plan: GradleSigningConfig.Plan, explanation: String) {
        val preview = TextView(this).apply {
            text = buildString {
                appendLine(explanation)
                appendLine()
                appendLine("New file: ${plan.scriptFileRelative}")
                appendLine(plan.scriptContent)
                appendLine("Appended to ${plan.buildFileRelative}:")
                appendLine(plan.buildFileAddition.trim())
                appendLine()
                appendLine("Review the exact script and apply line. The build file is rechecked before writing. No password is stored in either file.")
            }
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        val review = AlertDialog.Builder(this).setTitle("Review signing configuration")
            .setView(ScrollView(this).apply { addView(preview) })
            .setNegativeButton("Cancel", null).setPositiveButton("Apply reviewed config", null).create()
        review.setOnShowListener {
            review.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val progress = AlertDialog.Builder(this).setTitle("Applying signing configuration")
                    .setMessage("Creating the reviewed script and apply line…").setNegativeButton("Cancel", null).show()
                Thread {
                    val applied = GradleSigningConfig.applyPlan(root, plan)
                    runOnUiThread {
                        if (isFinishing || isDestroyed || !progress.isShowing) return@runOnUiThread
                        progress.dismiss()
                        review.dismiss()
                        AlertDialog.Builder(this).setTitle(if (applied.status == GradleSigningConfig.Status.APPLIED) "Signing configuration applied" else "Signing configuration not applied")
                            .setMessage(applied.message + "\n\nReview the diff in Git changes and set the two password environment variables before a release build. A release build was not run.")
                            .setPositiveButton("Close", null).show()
                        refreshExplorer()
                    }
                }.start()
            }
        }
        review.show()
    }

    private fun showReleaseLab() {
        val apks = discoveredArtifacts.filter { it.extension.equals("apk", true) }
        val dialog = AlertDialog.Builder(this).setTitle("Release Lab · select APK")
            .setNegativeButton("Close", null)
            .setNeutralButton("History") { _, _ -> showReleaseHistory() }
        if (apks.isEmpty()) dialog.setMessage("Build or download an APK into this project first. Previously inspected artifacts remain in History.")
        else dialog.setItems(apks.map { it.relativeTo(projectRoot).path }.toTypedArray()) { _, index ->
            apks.getOrNull(index)?.let { inspectReleaseApks(listOf(it)) }
        }
        dialog.show()
    }

    private fun showReleaseHistory() {
        val records = releaseHistory()
        val dialog = AlertDialog.Builder(this).setTitle("Release Lab history")
            .setNegativeButton("Close", null)
        if (records.isEmpty()) dialog.setMessage("No artifact inspections or user-reported results recorded.")
        else {
            dialog.setItems(records.map { item ->
                val date = android.text.format.DateFormat.format("yyyy-MM-dd HH:mm", item.atMs)
                val origin = when (item.source) {
                    ReleaseLabHistory.Source.USER -> "reported"
                    ReleaseLabHistory.Source.AUTOMATED_SMOKE_SCREENSHOT -> "verified capture"
                    ReleaseLabHistory.Source.AUTOMATED_SMOKE_REPORT -> "report file"
                    else -> "command exit"
                }
                val kind = item.check?.let { "${it.label} · ${item.outcome?.label} ($origin)" } ?: "Inspected"
                "$date · $kind\n${item.path} · ${item.digest.take(12)}"
            }.toTypedArray()) { _, index ->
                records.getOrNull(index)?.let { item ->
                    val text = buildString {
                        appendLine(item.path)
                        appendLine("SHA-256: ${item.digest}")
                        appendLine("Size: ${item.size} bytes")
                        appendLine("Application ID: ${item.packageId ?: "unavailable"}")
                        appendLine("Version: ${item.versionName ?: "unavailable"} (${item.versionCode ?: "unavailable"})")
                        if (item.source == ReleaseLabHistory.Source.AUTOMATED_SMOKE_COMMAND) {
                            appendLine("Automated smoke command (install, launch, screenshot): ${item.outcome?.label}")
                            appendLine("Captured from the clydevibe-android smoke process exit status for the exact reviewed APK. " +
                                "This records only command completion: a zero exit does not prove screenshot contents, UI behavior, hardware acceptance, signing trust or release approval.")
                        } else if (item.source == ReleaseLabHistory.Source.AUTOMATED_SMOKE_SCREENSHOT) {
                            appendLine("Automated smoke screenshot content: ${item.outcome?.label}")
                            appendLine("Sampled PNG status: ${item.screenshotStatus?.label}")
                            appendLine("Bound to the successful smoke command's exact reviewed APK SHA-256 and this capture path.")
                            appendLine("Screenshot path: ${item.screenshotPath}")
                            appendLine("Screenshot SHA-256: ${item.screenshotDigest}")
                            appendLine("This checks PNG integrity and sampled pixel variation only. It does not verify expected-screen contents, UI behavior, hardware acceptance or release approval.")
                        } else if (item.source == ReleaseLabHistory.Source.AUTOMATED_SMOKE_REPORT) {
                            appendLine("Automated smoke report file: ${item.outcome?.label}")
                            item.smokeReportPath?.let { appendLine("Report path: $it") }
                            appendLine("Captured from the bounded smoke report emitted after a successful reviewed smoke command. " +
                                "This records install, launch and screenshot transport lines bound to the reviewed APK and " +
                                "screenshot digests. It does not verify UI behavior, hardware acceptance or release approval.")
                        } else if (item.source == ReleaseLabHistory.Source.AUTOMATED_INSTALL_COMMAND) {
                            appendLine("Automated reviewed install command: ${item.outcome?.label}")
                            appendLine("Captured from the clydevibe-android install-reviewed process exit status for the exact reviewed APK. " +
                                "This records only install-command completion: a zero exit does not prove app launch, runtime behavior, hardware acceptance, signing trust or release approval.")
                        } else if (item.check != null) {
                            appendLine("User-reported ${item.check.label}: ${item.outcome?.label}")
                            appendLine("This does not verify installation, hardware results, signing or release approval.")
                        } else appendLine("Historical inspection only; the file may have changed or been removed.")
                    }
                    AlertDialog.Builder(this).setTitle("Historical artifact record").setMessage(text)
                        .setNegativeButton("Close", null)
                        .setPositiveButton("Back to history") { _, _ -> showReleaseHistory() }.show()
                }
            }
            dialog.setNeutralButton("Clear history") { _, _ ->
                AlertDialog.Builder(this).setTitle("Clear Release Lab history?")
                    .setMessage("This removes saved metadata and user-reported results for this project only. APK files will not be deleted.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Clear") { _, _ ->
                        getSharedPreferences("release_lab_history", MODE_PRIVATE).edit()
                            .remove(projectRoot.absolutePath).apply()
                    }.show()
            }
        }
        dialog.show()
    }

    private fun recordReleaseResult(item: ApkReleaseLab.Metadata) {
        val checks = ReleaseLabHistory.Check.values().filterNot {
            it == ReleaseLabHistory.Check.SMOKE_COMMAND || it == ReleaseLabHistory.Check.SMOKE_SCREENSHOT_CONTENT ||
                it == ReleaseLabHistory.Check.SMOKE_REPORT || it == ReleaseLabHistory.Check.INSTALL_COMMAND
        }
        AlertDialog.Builder(this).setTitle("Record user-reported result")
            .setItems(checks.map { it.label }.toTypedArray()) { _, index ->
                val check = checks.getOrNull(index) ?: return@setItems
                val outcomes = ReleaseLabHistory.Outcome.values()
                AlertDialog.Builder(this).setTitle(check.label)
                    .setItems(outcomes.map { it.label }.toTypedArray()) outcomeChoice@{ _, outcomeIndex ->
                        val outcome = outcomes.getOrNull(outcomeIndex) ?: return@outcomeChoice
                        AlertDialog.Builder(this).setTitle("Save reported result?")
                            .setMessage("${check.label}: ${outcome.label}\nAPK SHA-256: ${item.fingerprint.sha256}\n\nOnly report a result for the exact inspected APK. This is a user report, not automated verification or stable-release approval.")
                            .setNegativeButton("Cancel", null)
                            .setPositiveButton("Save report") { _, _ ->
                                if (saveReleaseHistory(ReleaseLabHistory.fromMetadata(item, System.currentTimeMillis())
                                        .copy(check = check, outcome = outcome))) showReleaseHistory()
                                else Toast.makeText(this, "Artifact metadata could not be saved.", Toast.LENGTH_LONG).show()
                            }.show()
                    }.setNegativeButton("Cancel", null).show()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun inspectReleaseApks(files: List<File>) {
        val generation = ++releaseInspectionGeneration
        var work: java.util.concurrent.Future<*>? = null
        val progress = AlertDialog.Builder(this)
            .setTitle("Inspecting APK metadata")
            .setMessage("Reading package details and computing SHA-256. No APK will be installed or changed.")
            .setCancelable(false)
            .setNegativeButton("Cancel") { _, _ ->
                releaseInspectionGeneration++
                work?.cancel(true)
            }.show()
        work = releaseLabWorker.submit {
            val result = runCatching { files.map { ApkReleaseLab.inspect(projectRoot, it, packageManager) } }
            runOnUiThread {
                if (isFinishing || isDestroyed || generation != releaseInspectionGeneration) return@runOnUiThread
                progress.dismiss()
                val metadata = result.getOrNull()
                if (metadata == null) {
                    AlertDialog.Builder(this).setTitle("APK inspection unavailable")
                        .setMessage(result.exceptionOrNull()?.message ?: "Could not inspect the APK.")
                        .setPositiveButton("Close", null).show()
                } else {
                    metadata.forEach { saveReleaseHistory(ReleaseLabHistory.fromMetadata(it, System.currentTimeMillis())) }
                    showReleaseMetadata(files, metadata)
                }
            }
        }
    }

    private fun showReleaseMetadata(files: List<File>, metadata: List<ApkReleaseLab.Metadata>) {
        val report = buildString {
            if (metadata.size == 2) {
                val comparison = ApkReleaseLab.compare(metadata[0], metadata[1])
                appendLine("A versus B")
                appendLine("APK SHA-256: ${comparison.bytes.name.lowercase()}")
                appendLine("Application ID: ${comparison.packageId.name.lowercase()}")
                appendLine("Version code: ${comparison.version.name.lowercase()}")
                appendLine("Reported current signer certificates: ${comparison.signer.name.lowercase()}")
                val lineage = ApkReleaseLab.signingLineage(metadata[0].signingCertificates, metadata[1].signingCertificates)
                appendLine("Signing-lineage fingerprint comparison: ${lineage.match.name.lowercase()}")
                appendLine(lineage.explanation)
                appendLine()
            }
            metadata.forEachIndexed { index, item ->
                if (metadata.size == 2) appendLine(if (index == 0) "APK A" else "APK B")
                appendLine(item.relativePath)
                appendLine("Size: ${item.fingerprint.size} bytes")
                appendLine("Modified: ${android.text.format.DateFormat.format("yyyy-MM-dd HH:mm", item.fingerprint.modifiedAt)}")
                appendLine("SHA-256: ${item.fingerprint.sha256}")
                appendLine("Application ID: ${item.packageName ?: "unavailable"}")
                appendLine("Version: ${item.versionName ?: "unavailable"} (code ${item.versionCode ?: "unavailable"})")
                appendLine("SDK: min ${item.minSdk ?: "unavailable"} · target ${item.targetSdk ?: "unavailable"}")
                appendLine("Reported signer SHA-256:")
                if (item.signingCertificates.isEmpty()) appendLine("Unavailable (not proof that the APK is unsigned).")
                else item.signingCertificates.forEach { appendLine(it) }
                appendLine()
            }
            if (metadata.size == 1) {
                val item = metadata.first()
                appendLine(signingReferenceSummary(item, detailed = false))
            }
            appendLine("Signer metadata reported by Android is not full APK signature verification, proof of signing-key rotation, or a guarantee that an update can install. Open Signing lineage report → Verify rotation proof for cryptographic v3/v3.1 proof-of-rotation verification across v2/v3/v3.1 signers.")
        }
        val preview = TextView(this).apply {
            text = report
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(if (files.size == 2) "APK comparison" else "APK metadata")
            .setView(ScrollView(this).apply { addView(preview, ViewGroup.LayoutParams(-1, -2)) })
            .setNeutralButton("Copy report") { _, _ ->
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("ClydeVibe APK inspection", report))
                Toast.makeText(this, "Inspection report copied.", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Close", null)
        val otherApks = discoveredArtifacts.filter { it.extension.equals("apk", true) && it != files.first() }
        if (files.size == 1) dialog.setPositiveButton("Actions") { _, _ ->
            val actions = listOf("Record test result", "Verify APK signature", "Signing lineage report", "Combined signature + lineage report") +
                if (otherApks.isNotEmpty()) listOf("Compare another APK") else emptyList()
            AlertDialog.Builder(this).setTitle("APK actions").setItems(actions.toTypedArray()) { _, index ->
                when (index) {
                    0 -> recordReleaseResult(metadata.first())
                    1 -> verifyReleaseApk(files.first(), metadata.first())
                    2 -> showSigningLineageReport(files.first(), metadata.first())
                    3 -> runCombinedSignatureReport(files.first(), metadata.first())
                    4 -> AlertDialog.Builder(this).setTitle("Select APK B")
                        .setItems(otherApks.map { it.relativeTo(projectRoot).path }.toTypedArray()) { _, which ->
                            otherApks.getOrNull(which)?.let { inspectReleaseApks(listOf(files.first(), it)) }
                        }.setNegativeButton("Cancel", null).show()
                }
            }.setNegativeButton("Cancel", null).show()
        }
        dialog.show()
    }

    private fun signingReferenceSummary(item: ApkReleaseLab.Metadata, detailed: Boolean): String = buildString {
        if (item.packageName == packageName) {
            val installed = ApkReleaseLab.installedCertificates(packageManager, packageName)
            val comparison = ApkReleaseLab.signingLineage(item.signingCertificates, installed)
            appendLine("Versus installed ClydeVibe: ${comparison.match.name.lowercase()} (${installed.size} reference certificate(s))")
            appendLine(comparison.explanation)
        } else {
            appendLine("Installed ClydeVibe update comparison does not apply: the application ID is different or unavailable.")
        }
        val previous = ReleaseLabHistory.comparePrevious(releaseHistory(), item.packageName,
            item.fingerprint.sha256, item.signingCertificates)
        val same = previous.count { it.match == ApkReleaseLab.Match.SAME }
        val different = previous.count { it.match == ApkReleaseLab.Match.DIFFERENT }
        val unavailable = previous.count { it.match == ApkReleaseLab.Match.UNAVAILABLE }
        if (previous.isEmpty()) {
            appendLine("No earlier distinct APKs with this known application ID.")
        } else {
            appendLine("Earlier same-package APKs: $same matching, $different differing, $unavailable unavailable.")
            if (detailed) previous.forEach { reference ->
                appendLine("  ${reference.match.name.lowercase()} · ${reference.record.path}")
                appendLine("  APK SHA-256: ${reference.record.digest}")
                reference.record.signers.forEach { appendLine("  Signer: $it") }
            }
        }
        appendLine("Comparisons are evidence of observed current certificates only; they do not prove key rotation lineage, verify an APK signature, or authorize installation.")
    }

    private fun showSigningLineageReport(file: File, item: ApkReleaseLab.Metadata) {
        val report = buildString {
            appendLine("Reviewed APK: ${item.relativePath}")
            appendLine("SHA-256: ${item.fingerprint.sha256}")
            appendLine()
            appendLine("Reviewed signer SHA-256 fingerprints (${item.signingCertificates.size}):")
            if (item.signingCertificates.isEmpty()) appendLine("  Unavailable")
            else item.signingCertificates.forEach { appendLine("  $it") }
            appendLine()
            appendLine(signingReferenceSummary(item, detailed = true))
            appendLine("Cryptographic proof-of-rotation lineage: not checked in this fingerprint report. " +
                "Use Verify rotation proof to read the reviewed APK's v2/v3/v3.1 signers and check each parent signature and SDK-targeted signer binding in the lineage.")
            appendLine("Stable updates require the same signing key and a configured signing lineage. " +
                "Inspecting certificates does not run apksigner, prove key continuity, or authorize publishing.")
        }
        val view = TextView(this).apply {
            text = report
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        AlertDialog.Builder(this)
            .setTitle("Signing lineage report")
            .setView(ScrollView(this).apply { addView(view, ViewGroup.LayoutParams(-1, -2)) })
            .setNeutralButton("Copy report") { _, _ ->
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("ClydeVibe signing lineage", report))
                Toast.makeText(this, "Signing lineage report copied.", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Close", null)
            .setPositiveButton("Verify rotation proof") { _, _ -> verifyApkRotationLineage(file, item) }
            .show()
    }

    private fun verifyApkRotationLineage(file: File, item: ApkReleaseLab.Metadata) {
        val apk = runCatching { ApkReleaseLab.safeApk(projectRoot, file) }.getOrElse {
            Toast.makeText(this, "APK is no longer available. Refresh Release Lab.", Toast.LENGTH_LONG).show()
            return
        }
        val path = apk.relativeTo(projectRoot.canonicalFile).path
        AlertDialog.Builder(this).setTitle("Verify proof of rotation?")
            .setMessage("$path\nSHA-256: ${item.fingerprint.sha256}\n\nReads the APK Signing Block v2/v3/v3.1 signers and the v3/v3.1 proof-of-rotation certificates, checks each parent signature against the child certificate, and checks SDK-targeted signer consistency. " +
                "The result is bound to the reviewed SHA-256 and Android-reported current signer fingerprints. " +
                "This does not verify the APK content signature, approve installation, or establish signing trust.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Verify") { _, _ ->
                val generation = ++releaseInspectionGeneration
                var work: java.util.concurrent.Future<*>? = null
                val progress = AlertDialog.Builder(this)
                    .setTitle("Verifying proof of rotation")
                    .setMessage("Checking proof-of-rotation lineage signatures on the reviewed APK…")
                    .setCancelable(false)
                    .setNegativeButton("Cancel") { _, _ ->
                        releaseInspectionGeneration++
                        work?.cancel(true)
                    }.show()
                work = releaseLabWorker.submit {
                    val result = ApkSigningLineage.verify(projectRoot, apk,
                        item.signingCertificates.toSet(), item.fingerprint.sha256)
                    runOnUiThread {
                        if (isFinishing || isDestroyed || generation != releaseInspectionGeneration) return@runOnUiThread
                        progress.dismiss()
                        showRotationLineageResult(result)
                    }
                }
            }.show()
    }

    private fun showRotationLineageResult(result: ApkSigningLineage.Result) {
        val report = ApkSigningLineage.format(result)
        val details = TextView(this).apply {
            text = report
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        AlertDialog.Builder(this)
            .setTitle("APK proof-of-rotation")
            .setView(ScrollView(this).apply { addView(details, ViewGroup.LayoutParams(-1, -2)) })
            .setNeutralButton("Copy report") { _, _ ->
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("ClydeVibe proof-of-rotation", report))
                Toast.makeText(this, "Proof-of-rotation report copied.", Toast.LENGTH_SHORT).show()
            }
            .setPositiveButton("Close", null)
            .show()
    }

    private fun runCombinedSignatureReport(file: File, item: ApkReleaseLab.Metadata) {
        val apk = runCatching { ApkReleaseLab.safeApk(projectRoot, file) }.getOrElse {
            Toast.makeText(this, "APK is no longer available. Refresh Release Lab.", Toast.LENGTH_LONG).show()
            return
        }
        val path = apk.relativeTo(projectRoot.canonicalFile).path
        AlertDialog.Builder(this).setTitle("Run combined signature review?")
            .setMessage("$path\nSHA-256: ${item.fingerprint.sha256}\n\nRuns installed Android SDK apksigner on a digest-matched temporary copy, then checks the v3/v3.1 proof-of-rotation lineage and v2/v3/v3.1 signer bindings on the reviewed APK. " +
                "No APK is installed, signed, or published. The combined report does not establish signer trust, update acceptance, or release approval.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Run review") { _, _ ->
                val generation = ++releaseInspectionGeneration
                var lineageWork: java.util.concurrent.Future<*>? = null
                var progressDialog: AlertDialog? = null
                progressDialog = AlertDialog.Builder(this)
                    .setTitle("Checking signature and lineage")
                    .setMessage("Running apksigner on a temporary copy, then verifying proof-of-rotation lineage…")
                    .setCancelable(false)
                    .setNegativeButton("Stop") { _, _ ->
                        releaseInspectionGeneration++
                        apkVerificationRunner.stop()
                        lineageWork?.cancel(true)
                        progressDialog?.dismiss()
                    }.show()
                val output = TaskLogTriage.Capture()
                apkVerificationRunner.run(
                    "clydevibe-android verify-apk ${shellQuote("./$path")} ${shellQuote(item.fingerprint.sha256)}",
                    object : ProjectCommandRunner.Listener {
                        override fun onOutput(text: String) { output.append(text) }
                        override fun onFinished(exitCode: Int?, error: String?) {
                            if (isFinishing || isDestroyed || generation != releaseInspectionGeneration) return
                            lineageWork = releaseLabWorker.submit {
                                val lineage = runCatching {
                                    ApkSigningLineage.verify(projectRoot, apk, item.signingCertificates.toSet(), item.fingerprint.sha256)
                                }.getOrElse {
                                    ApkSigningLineage.Result(ApkSigningLineage.Status.UNAVAILABLE,
                                        item.fingerprint.sha256, null, null,
                                        it.message ?: "Could not verify proof-of-rotation lineage.")
                                }
                                runOnUiThread {
                                    if (isFinishing || isDestroyed || generation != releaseInspectionGeneration) return@runOnUiThread
                                    progressDialog?.dismiss()
                                    val passed = exitCode == 0 && error == null
                                    val assessment = ApkUpdateEvidence.assess(item.fingerprint.sha256, passed, lineage)
                                    val base = ApkUpdateEvidence.format(assessment, lineage, exitCode, error, output.snapshot())
                                    val report = base + "\n\nObserved reference comparison:\n" + signingReferenceSummary(item, detailed = true)
                                    showCombinedSignatureReport(report)
                                }
                            }
                        }
                    })
            }.show()
    }

    private fun showCombinedSignatureReport(report: String) {
        val view = TextView(this).apply {
            text = report
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        AlertDialog.Builder(this)
            .setTitle("APK update evidence")
            .setView(ScrollView(this).apply { addView(view, ViewGroup.LayoutParams(-1, -2)) })
            .setNeutralButton("Copy report") { _, _ ->
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("ClydeVibe update evidence", report))
                Toast.makeText(this, "Update evidence report copied.", Toast.LENGTH_SHORT).show()
            }
            .setPositiveButton("Close", null)
            .show()
    }

    private fun verifyReleaseApk(file: File, metadata: ApkReleaseLab.Metadata) {
        val apk = runCatching { ApkReleaseLab.safeApk(projectRoot, file) }.getOrElse {
            Toast.makeText(this, "APK is no longer available. Refresh Release Lab.", Toast.LENGTH_LONG).show()
            return
        }
        val path = apk.relativeTo(projectRoot.canonicalFile).path
        AlertDialog.Builder(this).setTitle("Verify reviewed APK?")
            .setMessage("$path\nSHA-256: ${metadata.fingerprint.sha256}\n\nRuns installed Android SDK apksigner on a temporary copy (up to 512 MiB). No APK is installed, signed, or published. A pass does not establish signer trust, update compatibility, or hardware acceptance.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Verify") { _, _ ->
                val progress = AlertDialog.Builder(this).setTitle("Verifying APK signature")
                    .setMessage("Checking a digest-matched copy inside Ubuntu…")
                    .setCancelable(false)
                    .setNegativeButton("Stop") { _, _ -> apkVerificationRunner.stop() }.show()
                val output = TaskLogTriage.Capture()
                apkVerificationRunner.run(
                    "clydevibe-android verify-apk ${shellQuote("./$path")} ${shellQuote(metadata.fingerprint.sha256)}",
                    object : ProjectCommandRunner.Listener {
                        override fun onOutput(text: String) { output.append(text) }
                        override fun onFinished(exitCode: Int?, error: String?) {
                            if (isFinishing || isDestroyed) return
                            progress.dismiss()
                            val report = buildString {
                                appendLine("Reviewed SHA-256: ${metadata.fingerprint.sha256}")
                                appendLine(if (exitCode == 0 && error == null) "Signature verification passed for the reviewed copy."
                                    else "Signature not verified (exit ${exitCode ?: "unknown"}).")
                                if (error != null) appendLine(error)
                                appendLine()
                                appendLine(DebugAssist.redact(output.snapshot()))
                                appendLine("This result does not establish signer trust, signing lineage, update compatibility, or release approval.")
                            }
                            val details = TextView(this@ProjectIdeActivity).apply {
                                text = report
                                textSize = 12f
                                typeface = Typeface.MONOSPACE
                                setTextIsSelectable(true)
                                setPadding(dp(12), dp(8), dp(12), dp(8))
                            }
                            AlertDialog.Builder(this@ProjectIdeActivity).setTitle("APK signature verification")
                                .setView(ScrollView(this@ProjectIdeActivity).apply { addView(details) })
                                .setPositiveButton("Close", null).show()
                        }
                    })
            }.show()
    }

    private fun refreshArtifacts() {
        val roots = listOf(
            File(projectRoot, "app/build/outputs"),
            File(projectRoot, "build/outputs"),
            File(projectRoot, "dist"),
        )
        val found = mutableListOf<File>()
        var visited = 0
        fun contained(file: File): Boolean {
            val canonical = runCatching { file.canonicalFile }.getOrNull() ?: return false
            return canonical == file.absoluteFile && canonical.path.startsWith(projectRoot.path + File.separator)
        }
        fun visit(directory: File, depth: Int) {
            if (depth > 5 || visited >= 10_000 || !contained(directory) ||
                directory.name in setOf(".git", "node_modules", ".gradle")) return
            directory.listFiles()?.forEach { child ->
                if (++visited > 10_000) return
                if (!contained(child)) return@forEach
                if (child.isDirectory) visit(child, depth + 1)
                else if (child.isFile && child.extension.lowercase() in setOf("apk", "aab")) found += child
            }
        }
        roots.filter { it.isDirectory }.forEach { visit(it, 0) }
        discoveredArtifacts.clear()
        discoveredArtifacts.addAll(found.distinctBy { it.absolutePath }.sortedByDescending { it.lastModified() }.take(8))
        renderArtifacts()
    }

    private fun renderArtifacts() {
        val container = artifactRows ?: return
        container.removeAllViews()
        if (discoveredArtifacts.isEmpty()) {
            container.addView(label("No APK/AAB artifacts found in common build output folders.", 11f, 0xff718096.toInt()).apply {
                setPadding(dp(10), 0, dp(10), 0)
            })
            return
        }
        discoveredArtifacts.forEach { file ->
            val size = when {
                file.length() >= 1_048_576 -> "%.1f MB".format(file.length() / 1_048_576f)
                else -> "%.0f KB".format(file.length() / 1024f)
            }
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                addView(label("${file.name} · $size", 11f, 0xffc5d3e2.toInt()).apply {
                    maxLines = 1
                    setPadding(dp(8), 0, dp(8), 0)
                    tooltipText = file.absolutePath
                }, LinearLayout.LayoutParams(0, -2, 1f))
                if (file.extension.equals("apk", true)) {
                    addView(actionItem("Install") { installProjectArtifact(file) })
                }
                addView(actionItem("Copy path") {
                    val linuxPath = "/" + file.canonicalFile.relativeTo(env.rootfs.canonicalFile).path
                    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("ClydeVibe build artifact", linuxPath))
                    Toast.makeText(this@ProjectIdeActivity, "Artifact path copied.", Toast.LENGTH_SHORT).show()
                })
            }
            container.addView(row)
        }
    }

    private fun installProjectArtifact(artifact: File) {
        if (runCatching { ApkReleaseLab.safeApk(projectRoot, artifact) }.isFailure) {
            Toast.makeText(this, "APK must be a regular file inside this project.", Toast.LENGTH_LONG).show()
            return
        }
        if (Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()) {
            startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).setData(Uri.parse("package:$packageName")))
            Toast.makeText(this, "Allow installs from ClydeVibe, then tap Install again.", Toast.LENGTH_LONG).show()
            return
        }
        runCatching {
            val cached = File(cacheDir, "project-artifact-${System.currentTimeMillis()}-${artifact.name}")
            artifact.copyTo(cached, overwrite = true)
            val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", cached)
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(intent)
        }.onFailure { error ->
            AlertDialog.Builder(this)
                .setTitle("Could not open APK installer")
                .setMessage(error.message ?: "Android could not open this APK.")
                .setPositiveButton("OK", null)
                .show()
        }
    }

    private fun taskCommand(task: String): String = WorkflowRecipePreview.command(task)

    private fun appendTo(view: TextView?, text: String) {
        view ?: return
        view.text = boundedText(view.text.toString() + text)
    }

    private fun boundedText(text: String): String = if (text.length > 120_000) text.takeLast(120_000) else text

    private fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

    /** Keyboard-first command search for DeX; the phone toolbar exposes the same core actions. */
    /** Searchable keyboard-first command palette for DeX and touch navigation. */
    private fun showCommandPalette() {
        val commands = listOf<Pair<String, () -> Unit>>(
            "Back to terminal" to { leaveIde() },
            "Open project files" to { runEditorAction { showFilePicker() } },
            "Create new file" to { runEditorAction { showNewFileDialog() } },
            "Quick open file" to { runEditorAction { showQuickOpen() } },
            "Search project contents" to { runEditorAction { showProjectSearch() } },
            "Find in current file" to { runEditorAction { showFind() } },
            "Save current file" to { runEditorAction { saveCurrent() } },
            "Close current editor tab" to { runEditorAction { closeActiveTab() } },
            "Next editor tab" to { runEditorAction { cycleOpenTab(1) } },
            "Previous editor tab" to { runEditorAction { cycleOpenTab(-1) } },
            "Build project" to { launchTask("build") },
            "Build Android App Bundle" to { launchTask("bundle") },
            "Generate new Android project signing key" to { showProjectSigningSetup() },
            "Configure reviewed Android release signing" to { showGradleSigningSetup() },
            "Run project tests" to { launchTask("test") },
            "Workflow recipes" to { showWorkflowRecipes() },
            "Compare npm dependency declarations" to { showNpmDependencyAudit() },
            "Review lockfile consistency" to { showLockfileConsistencyCheck() },
            "Resolve a root lockfile" to { showLockfileResolution() },
            "Review npm dependency declaration change" to { showNpmDependencyMutation() },
            "Review Python requirements pin change" to { showPythonRequirementMutation() },
            "Review Go dependency declaration change" to { showGoDependencyMutation() },
            "Review Cargo dependency declaration change" to { showCargoDependencyMutation() },
            "Review Gradle version catalog change" to { showGradleCatalogMutation() },
            "Review Maven dependency change" to { showMavenDependencyMutation() },
            "Review Composer dependency change" to { showComposerDependencyMutation() },
            "Review Gemfile gem change" to { showRubygemMutation() },
            "Review pubspec.yaml dependency change" to { showPubspecDependencyMutation() },
            "Review NuGet PackageReference change" to { showNuGetDependencyMutation() },
            "Review deno.json import change" to { showDenoDependencyMutation() },
            "Review mix.exs dependency change" to { showMixDependencyMutation() },
            "Review shard.yml dependency change" to { showCrystalDependencyMutation() },
            "Review Pipfile dependency change" to { showPipfileDependencyMutation() },
            "Review pyproject.toml dependency change" to { showPyprojectDependencyMutation() },
            "Inspect Go dependency checksum records" to { showGoChecksumInventory() },
            "Review Git changes" to { showPanel(WorkspacePanel.CHANGES) },
            "Open project preview" to { showPanel(WorkspacePanel.PREVIEW); loadPreview() },
            "Find current preview source" to { showPreviewSourceCandidates() },
            "Open Android device testing" to { showPanel(WorkspacePanel.ANDROID) },
            "Toggle split workspace" to { toggleSplitWorkspace() },
            "Show terminal" to { toggleTerminalDock() },
            "Open independent split terminal pane" to { showSplitTerminalDock() },
            "Create split terminal shell" to { if (splitTerminalPane == null) showSplitTerminalDock() else createSplitShell() },
            "Close split terminal pane" to { closeSplitTerminalPane() },
            "Open AI agent operations" to {
                startActivity(Intent().setClassName(this, "dev.clydevibe.MainActivity")
                    .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                    .putExtra(EXTRA_OPEN_COMMAND_CENTER, true))
            },
        )
        val search = EditText(this).apply {
            hint = "Search commands…"
            setSingleLine(true)
            textSize = 14f
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        val list = android.widget.ListView(this).apply {
            isTextFilterEnabled = true
            dividerHeight = dp(1)
        }
        val adapter = android.widget.ArrayAdapter(
            this,
            android.R.layout.simple_list_item_1,
            commands.map { it.first },
        )
        list.adapter = adapter
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(text: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(text: CharSequence?, start: Int, before: Int, count: Int) {
                adapter.filter.filter(text)
            }
            override fun afterTextChanged(editable: Editable?) = Unit
        })
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(search, LinearLayout.LayoutParams(-1, android.view.ViewGroup.LayoutParams.WRAP_CONTENT))
            val listHeight = minOf(dp(420), (resources.displayMetrics.heightPixels * 0.55f).toInt())
                .coerceAtLeast(dp(220))
            addView(list, LinearLayout.LayoutParams(-1, listHeight))
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Command palette")
            .setView(content)
            .setNegativeButton("Close", null)
            .create()
        list.setOnItemClickListener { _, _, position, _ ->
            val label = adapter.getItem(position) ?: return@setOnItemClickListener
            dialog.dismiss()
            commands.firstOrNull { it.first == label }?.second?.invoke()
        }
        dialog.setOnShowListener {
            search.requestFocus()
            search.post {
                val imm = getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
                imm.showSoftInput(search, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
            }
        }
        dialog.show()
    }

    private fun showIdeMenu(anchor: View) {
        val menu = PopupMenu(this, anchor)
        menu.menu.add("Command palette")
        menu.menu.add("Back to terminal")
        menu.menu.add("Project files")
        menu.menu.add("New file")
        menu.menu.add("Quick open")
        menu.menu.add("Search project")
        menu.menu.add("Find in file")
        menu.menu.add("Save current file")
        menu.menu.add("Build project")
        menu.menu.add("Test project")
        menu.menu.add("Release signing config")
        menu.menu.add("Git changes")
        menu.menu.add("Project preview")
        menu.menu.add("Toggle split workspace")
        menu.menu.add("Portable project preferences")
        menu.menu.add("Open terminal")
        menu.menu.add("Open split terminal pane")
        menu.menu.add("Close split terminal pane")
        menu.menu.add("Close IDE")
        menu.setOnMenuItemClickListener { item ->
            when (item.title.toString()) {
                "Command palette" -> showCommandPalette()
                "Back to terminal" -> leaveIde()
                "Project files" -> runEditorAction { showFilePicker() }
                "New file" -> runEditorAction { showNewFileDialog() }
                "Quick open" -> runEditorAction { showQuickOpen() }
                "Search project" -> runEditorAction { showProjectSearch() }
                "Find in file" -> runEditorAction { showFind() }
                "Save current file" -> runEditorAction { saveCurrent() }
                "Build project" -> launchTask("build")
                "Test project" -> launchTask("test")
                "Release signing config" -> showGradleSigningSetup()
                "Git changes" -> showPanel(WorkspacePanel.CHANGES)
                "Project preview" -> showPanel(WorkspacePanel.PREVIEW)
                "Toggle split workspace" -> toggleSplitWorkspace()
                "Portable project preferences" -> showPortableProjectPreferences()
                "Open terminal" -> toggleTerminalDock()
                "Open split terminal pane" -> showSplitTerminalDock()
                "Close split terminal pane" -> closeSplitTerminalPane()
                "Close IDE" -> leaveIde()
            }
            true
        }
        menu.show()
    }

    private fun refreshExplorer() {
        if (!::explorer.isInitialized) return
        // Keep the first child as the heading.
        while (explorer.childCount > 0) explorer.removeViewAt(0)
        explorer.addView(label("PROJECT  /  " + projectRoot.name, 11f, 0xff83cfff.toInt()).apply {
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(10), dp(12), dp(8), dp(10))
        })
        addDirectory(projectRoot, 0, 4)
    }

    private fun addDirectory(dir: File, depth: Int, remaining: Int) {
        if (remaining < 0) return
        val children = dir.listFiles()?.filter { it.name != ".git" && it.name != "node_modules" &&
            it.name != "build" && it.name != ".gradle" }?.sortedWith(
            compareBy<File> { it.isFile }.thenBy { it.name.lowercase() }
        ) ?: return
        children.take(250).forEach { file ->
            if (file.isDirectory) {
                explorer.addView(label("▸  " + file.name, 12f).apply {
                    setPadding(dp(10 + depth * 12), dp(7), dp(5), dp(7))
                    setOnClickListener {
                        val nested = file.listFiles()?.filter { it.name != ".git" && it.name != "node_modules" }
                            ?.sortedWith(compareBy<File> { it.isFile }.thenBy { it.name.lowercase() }).orEmpty()
                        if (nested.isEmpty()) Toast.makeText(this@ProjectIdeActivity, "Empty folder", Toast.LENGTH_SHORT).show()
                        else showDirectory(file)
                    }
                })
            } else if (file.length() <= MAX_EDIT_BYTES && isTextFile(file)) {
                explorer.addView(label("  " + file.name, 12f, 0xffb8c8d9.toInt()).apply {
                    setPadding(dp(10 + depth * 12), dp(7), dp(5), dp(7))
                    setOnClickListener { openFile(file) }
                })
            }
        }
    }

    private fun showDirectory(dir: File) {
        val items = dir.listFiles()?.filter { it.name != ".git" && it.name != "node_modules" }
            ?.sortedWith(compareBy<File> { it.isFile }.thenBy { it.name.lowercase() }).orEmpty()
        val names = items.map { if (it.isDirectory) "▸  ${it.name}/" else it.name }.toTypedArray()
        AlertDialog.Builder(this).setTitle(dir.relativeTo(projectRoot).path.ifBlank { projectRoot.name })
            .setItems(names) { _, which ->
                val selected = items[which]
                if (selected.isDirectory) showDirectory(selected) else openFile(selected)
            }.setNegativeButton("Close", null).show()
    }

    private fun showFilePicker() = showDirectory(projectRoot)

    private fun showNewFileDialog() {
        val input = EditText(this).apply {
            hint = "src/NewFile.kt"
            setSingleLine()
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        AlertDialog.Builder(this).setTitle("New project file")
            .setMessage("Enter a project-relative path. Parent folders must already exist.")
            .setView(input)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Create") { _, _ ->
                val relativePath = input.text.toString().trim().replace('\\', '/')
                if (relativePath.isBlank() || relativePath.startsWith("/") ||
                    relativePath.split('/').any { it.isBlank() || it == "." || it == ".." }) {
                    Toast.makeText(this, "Enter a valid project-relative file path.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                val target = runCatching { File(projectRoot, relativePath).canonicalFile }.getOrNull()
                if (target == null || !target.path.startsWith(projectRoot.path + File.separator)) {
                    Toast.makeText(this, "File path is outside the project.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                if (!isTextFile(target)) {
                    Toast.makeText(this, "Choose a supported text/source file extension.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                if (target.exists()) {
                    Toast.makeText(this, "That file already exists.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                if (target.parentFile?.isDirectory != true) {
                    Toast.makeText(this, "The parent folder does not exist.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                runCatching {
                    if (!target.createNewFile()) error("Could not create file")
                }.onSuccess {
                    refreshExplorer()
                    openFile(target)
                }.onFailure {
                    Toast.makeText(this, "Could not create file: ${it.message}", Toast.LENGTH_LONG).show()
                }
            }.show()
    }

    private fun showQuickOpen() {
        val files = collectFiles(projectRoot, 5).take(500)
        val input = EditText(this).apply { hint = "Type a file name"; setSingleLine() }
        val dialog = AlertDialog.Builder(this).setTitle("Quick Open")
            .setView(input).setNegativeButton("Close", null).create()
        input.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val query = s.toString().trim()
                if (query.length >= 2) {
                    val matches = files.filter { it.name.contains(query, true) }.take(8)
                    input.hint = matches.joinToString("  •  ") { it.relativeTo(projectRoot).path }
                }
            }
            override fun afterTextChanged(s: android.text.Editable?) = Unit
        })
        dialog.setButton(AlertDialog.BUTTON_POSITIVE, "Open") { _, _ ->
            val query = input.text.toString().trim()
            val match = files.firstOrNull { it.name.equals(query, true) }
                ?: files.firstOrNull { it.relativeTo(projectRoot).path.contains(query, true) }
            if (match != null) openFile(match) else Toast.makeText(this, "No matching file", Toast.LENGTH_SHORT).show()
        }
        dialog.show()
    }

    private fun showProjectSearch(initialQuery: String? = null) {
        val input = EditText(this).apply {
            hint = "Search source contents"
            setSingleLine()
            initialQuery?.let { setText(it) }
        }
        AlertDialog.Builder(this).setTitle("Search in project").setView(input)
            .setNegativeButton("Cancel", null).setPositiveButton("Search") { _, _ ->
                val query = input.text.toString()
                if (query.isNotBlank()) {
                    val matches = collectFiles(projectRoot, 5).asSequence()
                        .filter { it.length() <= MAX_EDIT_BYTES && isTextFile(it) }
                        .mapNotNull { file -> runCatching {
                            val line = file.readLines().indexOfFirst { it.contains(query, true) }
                            if (line >= 0) "${file.relativeTo(projectRoot).path}: ${line + 1}" to file else null
                        }.getOrNull() }.take(30).toList()
                    val labels = matches.map { it.first }.toTypedArray()
                    AlertDialog.Builder(this).setTitle("Matches (${matches.size})")
                        .setItems(labels) { _, which -> openFile(matches[which].second) }
                        .setPositiveButton("Close", null).show()
                }
            }.show()
    }

    private fun showFind(prefill: String = "") {
        val input = EditText(this).apply {
            hint = "Find text"
            setSingleLine()
            if (prefill.isNotEmpty()) setText(prefill)
        }
        AlertDialog.Builder(this).setTitle("Find in current file").setView(input)
            .setNegativeButton("Cancel", null).setPositiveButton("Find") { _, _ ->
                val query = input.text.toString()
                if (query.isNotEmpty()) {
                    val start = editor.text.toString().indexOf(query, editor.selectionStart.coerceAtLeast(0), true)
                        .takeIf { it >= 0 } ?: editor.text.toString().indexOf(query, ignoreCase = true)
                    if (start >= 0) {
                        editor.requestFocus()
                        editor.setSelection(start, start + query.length)
                    } else Toast.makeText(this, "No match", Toast.LENGTH_SHORT).show()
                }
            }.show()
    }

    private fun openFile(file: File, line: Int? = null, column: Int? = null) {
        val canonical = runCatching { file.canonicalFile }.getOrNull() ?: return
        if (!canonical.path.startsWith(projectRoot.path + File.separator) || !canonical.isFile) {
            Toast.makeText(this, "File is outside the project", Toast.LENGTH_SHORT).show()
            return
        }
        if (canonical.length() > MAX_EDIT_BYTES || !isTextFile(canonical)) {
            Toast.makeText(this, "This file is binary or too large to edit here", Toast.LENGTH_LONG).show()
            return
        }
        if (canonical == activeFile) {
            if (line != null && activePanel != WorkspacePanel.EDITOR) {
                activePanel = WorkspacePanel.EDITOR
                renderWorkspace()
            }
            selectEditorLine(line, column)
            return
        }
        if (activeFile != null && editor.text.toString() != savedText) {
            AlertDialog.Builder(this).setTitle("Unsaved changes")
                .setMessage("Save your current file before opening ${canonical.name}?")
                .setNegativeButton("Cancel", null)
                .setNeutralButton("Open without saving") { _, _ -> openFileAfterGuard(canonical, line, column) }
                .setPositiveButton("Save and open") { _, _ -> if (saveCurrent()) openFileAfterGuard(canonical, line, column) }
                .show()
            return
        }
        openFileAfterGuard(canonical, line, column)
    }

    private fun selectEditorLine(line: Int?, column: Int? = null) {
        val number = line ?: return
        val text = editor.text?.toString() ?: return
        if (number !in 1..10_000_000) return
        var offset = 0
        var current = 1
        while (current < number && offset < text.length) {
            val next = text.indexOf('\n', offset)
            if (next < 0) { offset = text.length; break }
            offset = next + 1
            current++
        }
        val end = text.indexOf('\n', offset).let { if (it < 0) text.length else it }
        val lineEnd = if (end > offset && text[end - 1] == '\r') end - 1 else end
        val position = offset + ((column ?: 1).coerceIn(1, 1_000_001) - 1).coerceAtMost(lineEnd - offset)
        editor.setSelection(position)
        editor.bringPointIntoView(position)
    }

    private fun openFileAfterGuard(canonical: File, line: Int? = null, column: Int? = null) {
        if (activePanel != WorkspacePanel.EDITOR) {
            activePanel = WorkspacePanel.EDITOR
            renderWorkspace()
        }
        val text = openFiles[canonical.path] ?: runCatching {
            canonical.readText(StandardCharsets.UTF_8)
        }.getOrElse {
            Toast.makeText(this, "Could not read file: ${it.message}", Toast.LENGTH_LONG).show()
            return
        }
        activeFile = canonical
        savedText = text
        editor.setText(text)
        editor.setSelection(editor.text.length.coerceAtMost(text.length))
        selectEditorLine(line, column)
        refreshTabs()
        updateStatus()
    }

    private fun refreshTabs() {
        if (!::tabStrip.isInitialized) return
        tabStrip.removeAllViews()
        openFiles.keys.toList().forEach { path ->
            val file = File(path)
            val active = file == activeFile
            tabStrip.addView(label((if (active) "● " else "") + file.name +
                if (active && editor.text.toString() != savedText) "  •" else "", 12f,
                if (active) 0xff83cfff.toInt() else 0xffa9b8c9.toInt()).apply {
                setPadding(dp(12), dp(12), dp(12), dp(8))
                setOnClickListener { openFile(file) }
                setOnLongClickListener {
                    PopupMenu(this@ProjectIdeActivity, this).apply {
                        menu.add("Close tab")
                        menu.add("Close other tabs")
                        setOnMenuItemClickListener { item ->
                            when (item.title.toString()) {
                                "Close tab" -> closeTab(path)
                                "Close other tabs" -> closeOtherTabs(path)
                            }
                            true
                        }
                    }.show()
                    true
                }
            })
        }
        activeFile?.let { openFiles[it.path] = editor.text.toString() }
    }

    private fun closeTab(path: String) {
        if (activeFile?.path == path && editor.text.toString() != savedText) {
            AlertDialog.Builder(this).setTitle("Unsaved changes")
                .setMessage("Save changes to ${File(path).name} before closing this tab?")
                .setNegativeButton("Cancel", null)
                .setNeutralButton("Discard") { _, _ -> closeTabNow(path) }
                .setPositiveButton("Save and close") { _, _ ->
                    if (saveCurrent()) closeTabNow(path)
                }.show()
            return
        }
        closeTabNow(path)
    }

    private fun closeTabNow(path: String) {
        val wasActive = activeFile?.path == path
        openFiles.remove(path)
        if (wasActive) {
            activeFile = null
            savedText = ""
            editor.setText("")
            val nextPath = openFiles.keys.lastOrNull()
            if (nextPath != null) openFile(File(nextPath))
            else {
                refreshTabs()
                updateStatus()
            }
        } else refreshTabs()
    }

    private fun closeOtherTabs(keepPath: String) {
        val hasUnsavedActive = activeFile?.path != keepPath && editor.text.toString() != savedText
        if (hasUnsavedActive) {
            AlertDialog.Builder(this).setTitle("Unsaved changes")
                .setMessage("Save the current file before closing the other tabs?")
                .setNegativeButton("Cancel", null)
                .setNeutralButton("Discard") { _, _ -> closeOtherTabsNow(keepPath) }
                .setPositiveButton("Save and close") { _, _ ->
                    if (saveCurrent()) closeOtherTabsNow(keepPath)
                }.show()
        } else closeOtherTabsNow(keepPath)
    }

    private fun closeOtherTabsNow(keepPath: String) {
        val keep = openFiles[keepPath] ?: return
        openFiles.clear()
        openFiles[keepPath] = keep
        if (activeFile?.path != keepPath) {
            activeFile = null
            savedText = ""
            editor.setText("")
            openFile(File(keepPath))
        } else refreshTabs()
    }

    private fun cycleOpenTab(direction: Int) {
        val paths = openFiles.keys.toList()
        if (paths.size < 2) return
        val current = activeFile?.path?.let(paths::indexOf)?.takeIf { it >= 0 } ?: 0
        val next = (current + direction + paths.size) % paths.size
        openFile(File(paths[next]))
    }

    private fun closeActiveTab() {
        val path = activeFile?.path ?: return
        closeTab(path)
    }

    private fun saveCurrent(): Boolean {
        val file = activeFile ?: run {
            Toast.makeText(this, "Open a file first", Toast.LENGTH_SHORT).show()
            return false
        }
        return runCatching {
            file.writeText(editor.text.toString(), StandardCharsets.UTF_8)
            savedText = editor.text.toString()
            openFiles[file.path] = savedText
            updateStatus()
            refreshTabs()
            Toast.makeText(this, "Saved ${file.name}", Toast.LENGTH_SHORT).show()
            true
        }.getOrElse {
            Toast.makeText(this, "Save failed: ${it.message}", Toast.LENGTH_LONG).show()
            false
        }
    }

    private fun applySyntaxHighlighting(editable: android.text.Editable?) {
        val text = editable ?: return
        val extension = activeFile?.extension?.lowercase().orEmpty()
        if (extension !in setOf("kt", "kts", "java", "js", "jsx", "ts", "tsx", "py", "rs", "go", "json", "xml", "html", "css", "sh")) return
        text.getSpans(0, text.length, android.text.style.ForegroundColorSpan::class.java).forEach { text.removeSpan(it) }
        fun paint(pattern: String, color: Int) {
            Regex(pattern).findAll(text).forEach { match ->
                text.setSpan(android.text.style.ForegroundColorSpan(color), match.range.first,
                    match.range.last + 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        paint("""("(?:\\\\.|[^"\\\\])*"|'(?:\\\\.|[^'\\\\])*')""", 0xffb8d7a8.toInt())
        paint("\\b(?:fun|val|var|class|object|interface|enum|return|if|else|when|for|while|try|catch|throw|import|package|public|private|protected|static|final|new|const|let|async|await|def|from|as|true|false|null|None|self|extends|implements)\\b", 0xff82b6ff.toInt())
        paint("//[^\\n]*|#[^\\n]*", 0xff718096.toInt())
    }

    private fun updateLineNumbers() {
        if (!::lineNumbers.isInitialized || !::editor.isInitialized) return
        val count = editor.text.count { it == '\n' } + 1
        lineNumbers.text = (1..count).joinToString("\n")
    }

    private fun updateStatus() {
        if (!::status.isInitialized) return
        val text = editor.text.toString()
        val cursor = editor.selectionStart.coerceAtLeast(0).coerceAtMost(text.length)
        val line = text.substring(0, cursor).count { it == '\n' } + 1
        val column = cursor - (text.lastIndexOf('\n', (cursor - 1).coerceAtLeast(0)) + 1) + 1
        status.text = "${activeFile?.relativeTo(projectRoot)?.path ?: "No file"}   Ln $line, Col $column" +
            if (text != savedText) "   • Modified" else "   • Saved"
    }

    private fun launchTask(task: String) {
        if (activeFile != null && editor.text.toString() != savedText) {
            AlertDialog.Builder(this).setTitle("Unsaved changes")
                .setMessage("Save before starting the task?")
                .setNegativeButton("Cancel", null)
                .setNeutralButton("Run without saving") { _, _ -> startTask(task) }
                .setPositiveButton("Save and run") { _, _ -> if (saveCurrent()) startTask(task) }.show()
        } else startTask(task)
    }

    private fun startTask(task: String) {
        if (task != "shell") {
            launchProjectCommand(task)
            return
        }
        toggleTerminalDock()
    }

    private fun runningTerminalSessions(): List<TerminalSession> =
        terminalService?.sessions?.filter { it.isRunning && !it.userClosed }.orEmpty()

    private fun toggleTerminalDock() {
        if (!::terminalDock.isInitialized) return
        val opening = terminalDock.visibility != View.VISIBLE
        terminalDock.visibility = if (opening) View.VISIBLE else View.GONE
        if (opening) {
            val sessions = runningTerminalSessions()
            val savedSplit = terminalService?.savedSplitSession()?.takeIf { it in sessions }
            val primary = terminalService?.savedActiveSession()?.takeIf { it in sessions && it !== savedSplit }
                ?: sessions.lastOrNull { it !== savedSplit }
            if (terminalSession == null || terminalSession?.isRunning != true) attachTerminalSession(primary)
            if (terminalSession == null) createDockShell()
            if (savedSplit != null) createSplitTerminalPane(savedSplit)
            terminalView.requestFocus()
        }
    }

    private fun createDockShell() {
        val service = terminalService
        if (service == null) {
            Toast.makeText(this, "Terminal service is still starting.", Toast.LENGTH_SHORT).show()
            return
        }
        val linuxPath = "/" + projectRoot.relativeTo(env.rootfs).path
        val session = service.createSession(
            SessionKind.SHELL, terminalView.gridCols, terminalView.gridRows, workingDirectory = linuxPath,
        )
        if (session == null) {
            Toast.makeText(this, "Could not start a shell session.", Toast.LENGTH_LONG).show()
            return
        }
        attachTerminalSession(session)
        session.write("clear\r")
    }

    private fun createSplitShell() {
        val service = terminalService
        val view = splitTerminalView
        if (service == null || view == null) {
            Toast.makeText(this, "Open the split terminal pane first.", Toast.LENGTH_SHORT).show()
            return
        }
        val linuxPath = "/" + projectRoot.relativeTo(env.rootfs).path
        val session = service.createSession(
            SessionKind.SHELL, view.gridCols, view.gridRows, workingDirectory = linuxPath,
        )
        if (session == null) {
            Toast.makeText(this, "Could not start a second shell session.", Toast.LENGTH_LONG).show()
            return
        }
        attachSplitTerminalSession(session)
        session.write("clear\r")
    }

    private fun attachTerminalSession(session: TerminalSession?) {
        terminalSession = session
        terminalService?.setActiveSession(session)
        if (::terminalView.isInitialized) terminalView.session = session
        refreshTerminalSessions()
    }

    private fun attachSplitTerminalSession(session: TerminalSession?) {
        if (session === terminalSession) return
        splitTerminalSession = session
        terminalService?.setSplitSession(session)
        splitTerminalView?.session = session
        refreshTerminalSessions()
    }

    private fun showSplitTerminalDock() {
        if (terminalDock.visibility != View.VISIBLE) toggleTerminalDock()
        if (terminalSession == null || terminalSession?.isRunning != true) {
            val sessions = runningTerminalSessions()
            val savedSplit = terminalService?.savedSplitSession()?.takeIf { it in sessions }
            val primary = terminalService?.savedActiveSession()?.takeIf { it in sessions && it !== savedSplit }
                ?: sessions.lastOrNull { it !== savedSplit }
            if (primary != null) attachTerminalSession(primary) else createDockShell()
        }
        openSplitTerminalPane()
    }

    private fun openSplitTerminalPane() {
        if (splitTerminalPane != null) {
            splitTerminalView?.requestFocus()
            return
        }
        val service = terminalService
        if (service == null) {
            Toast.makeText(this, "Terminal service is still starting.", Toast.LENGTH_SHORT).show()
            return
        }
        val running = runningTerminalSessions()
        val saved = service.savedSplitSession()?.takeIf { it in running && it !== terminalSession }
        val session = saved ?: running.lastOrNull { it !== terminalSession }
        createSplitTerminalPane(session)
        if (session == null) createSplitShell() else splitTerminalView?.requestFocus()
    }

    private fun createSplitTerminalPane(session: TerminalSession?) {
        if (splitTerminalPane != null) {
            if (session != null) attachSplitTerminalSession(session)
            return
        }
        val pane = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xff0d151f.toInt())
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(dp(8), 0, dp(6), 0)
            setBackgroundColor(0xff142131.toInt())
            addView(label("SPLIT", 10f, 0xff83cfff.toInt()).apply {
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(4), 0, dp(8), 0)
            })
            val sessionsScroll = HorizontalScrollView(this@ProjectIdeActivity).apply {
                isHorizontalScrollBarEnabled = false
                addView(LinearLayout(this@ProjectIdeActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    splitTerminalSessionsRow = this
                })
            }
            addView(sessionsScroll, LinearLayout.LayoutParams(0, dp(36), 1f))
            addView(actionItem("New shell") { createSplitShell() })
            addView(actionItem("Close pane") { closeSplitTerminalPane() })
        }
        pane.addView(header, LinearLayout.LayoutParams(-1, dp(36)))
        val view = TerminalView(this).apply {
            callbacks = this@ProjectIdeActivity
            fontSizeSp = env.fontSizeSp
        }
        splitTerminalView = view
        pane.addView(view, LinearLayout.LayoutParams(-1, 0, 1f))
        val extraKeys = ExtraKeysView(this, view).apply {
            visibility = if (showDockExtraKeys()) View.VISIBLE else View.GONE
        }
        splitTerminalExtraKeys = extraKeys
        pane.addView(extraKeys, LinearLayout.LayoutParams(-1, -2))
        splitTerminalPane = pane
        splitTerminalDivider = View(this).apply {
            setBackgroundColor(0xff34485d.toInt())
            contentDescription = "Resize the two terminal panes"
            pointerIcon = android.view.PointerIcon.getSystemIcon(this@ProjectIdeActivity,
                if (wide) android.view.PointerIcon.TYPE_HORIZONTAL_DOUBLE_ARROW else android.view.PointerIcon.TYPE_VERTICAL_DOUBLE_ARROW)
            setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> true
                    android.view.MotionEvent.ACTION_MOVE -> {
                        val location = IntArray(2)
                        terminalPaneContainer.getLocationOnScreen(location)
                        val total = if (wide) terminalPaneContainer.width else terminalPaneContainer.height
                        val position = if (wide) event.rawX - location[0] else event.rawY - location[1]
                        terminalSplitRatio = WorkspacePanelSizing.split(position / total.coerceAtLeast(1))
                        (primaryTerminalPane.layoutParams as LinearLayout.LayoutParams).weight = terminalSplitRatio
                        (pane.layoutParams as LinearLayout.LayoutParams).weight = 1f - terminalSplitRatio
                        terminalPaneContainer.requestLayout()
                        true
                    }
                    android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                        saveWorkspaceLayout()
                        true
                    }
                    else -> false
                }
            }
        }
        terminalPaneContainer.orientation = if (wide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        if (wide) {
            terminalPaneContainer.addView(splitTerminalDivider, LinearLayout.LayoutParams(dp(8), -1))
            terminalPaneContainer.addView(pane, LinearLayout.LayoutParams(0, -1, 1f - terminalSplitRatio))
            primaryTerminalPane.layoutParams = LinearLayout.LayoutParams(0, -1, terminalSplitRatio)
        } else {
            terminalPaneContainer.addView(splitTerminalDivider, LinearLayout.LayoutParams(-1, dp(8)))
            terminalPaneContainer.addView(pane, LinearLayout.LayoutParams(-1, 0, 1f - terminalSplitRatio))
            primaryTerminalPane.layoutParams = LinearLayout.LayoutParams(-1, 0, terminalSplitRatio)
        }
        attachSplitTerminalSession(session)
        pane.requestFocus()
    }

    private fun closeSplitTerminalPane() {
        val session = splitTerminalSession
        terminalService?.setSplitSession(null)
        splitTerminalSession = null
        splitTerminalPane?.let { terminalPaneContainer.removeView(it) }
        splitTerminalDivider?.let { terminalPaneContainer.removeView(it) }
        splitTerminalPane = null
        splitTerminalDivider = null
        splitTerminalSessionsRow = null
        splitTerminalView?.session = null
        splitTerminalView = null
        splitTerminalExtraKeys = null
        terminalPaneContainer.orientation = LinearLayout.VERTICAL
        primaryTerminalPane.layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
        if (session != null) {
            Toast.makeText(this, "Split pane closed; its terminal session remains running.", Toast.LENGTH_SHORT).show()
        }
        refreshTerminalSessions()
        terminalView.requestFocus()
    }

    private fun refreshTerminalSessions() {
        if (!::terminalSessionsRow.isInitialized) return
        val sessions = runningTerminalSessions()
        if (terminalSession !in sessions || terminalSession === splitTerminalSession) {
            val saved = terminalService?.savedActiveSession()?.takeIf { it in sessions && it !== splitTerminalSession }
            terminalSession = saved ?: sessions.lastOrNull { it !== splitTerminalSession }
            if (::terminalView.isInitialized) terminalView.session = terminalSession
            terminalService?.setActiveSession(terminalSession)
        }
        terminalSessionsRow.removeAllViews()
        val primarySessions = sessions.filter { it !== splitTerminalSession }
        if (primarySessions.isEmpty()) {
            terminalSessionsRow.addView(label("No active sessions", 11f, 0xff91a4b8.toInt()).apply {
                gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding(dp(8), 0, dp(8), 0)
            })
        } else {
            primarySessions.forEach { session ->
                terminalSessionsRow.addView(actionItem(
                    (if (session === terminalSession) "● " else "") + session.displayTitle,
                ) { attachTerminalSession(session) })
            }
        }

        if (splitTerminalPane != null) {
            val splitSessions = sessions.filter { it !== terminalSession }
            if (splitTerminalSession !in splitSessions) {
                val saved = terminalService?.savedSplitSession()?.takeIf { it in splitSessions }
                splitTerminalSession = saved ?: splitSessions.lastOrNull()
                splitTerminalView?.session = splitTerminalSession
                terminalService?.setSplitSession(splitTerminalSession)
            }
            splitTerminalSessionsRow?.removeAllViews()
            if (splitSessions.isEmpty()) {
                splitTerminalSessionsRow?.addView(label("No second session", 10f, 0xff91a4b8.toInt()).apply {
                    gravity = android.view.Gravity.CENTER_VERTICAL
                })
            } else {
                splitSessions.forEach { session ->
                    splitTerminalSessionsRow?.addView(actionItem(
                        (if (session === splitTerminalSession) "● " else "") + session.displayTitle,
                    ) { attachSplitTerminalSession(session) })
                }
            }
        }
    }

    override fun onSessionChanged(s: TerminalSession) {
        if (s === terminalSession && ::terminalView.isInitialized) terminalView.onSessionChanged()
        if (s === splitTerminalSession) splitTerminalView?.onSessionChanged()
    }

    override fun onSessionTitle(s: TerminalSession) {
        refreshTerminalSessions()
    }

    override fun onSessionBell(s: TerminalSession) {
        if (s === terminalSession) terminalView.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
        if (s === splitTerminalSession) splitTerminalView?.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
    }

    override fun onSessionClipboard(s: TerminalSession, text: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("terminal", text))
        Toast.makeText(this, "Copied to clipboard", Toast.LENGTH_SHORT).show()
    }

    override fun onSessionOpenUrl(s: TerminalSession, url: String) {
        confirmTerminalUrl(url)
    }

    override fun onSessionFinished(s: TerminalSession, exitCode: Int) {
        val sessions = runningTerminalSessions()
        if (s === terminalSession) {
            val next = sessions.lastOrNull { it !== splitTerminalSession }
            attachTerminalSession(next)
        }
        if (s === splitTerminalSession) {
            val next = sessions.lastOrNull { it !== terminalSession }
            attachSplitTerminalSession(next)
        } else {
            refreshTerminalSessions()
        }
    }

    private fun showDockExtraKeys(): Boolean =
        if (LayoutPolicy.showPhoneExtraKeys(wide, resources.configuration.smallestScreenWidthDp))
            env.showExtraKeys else env.showExtraKeysInDesktop

    override fun onCaptureTask(text: String) {
        val draft = TaskIntake.initialDraft(text)
        val form = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(8), dp(12), dp(8)) }
        form.addView(label(if (draft == null) "Selected source is unsuitable for a one-line task. Write a new nonsecret request; raw source is not retained."
            else "Review selected text before saving. No terminal or agent receives it automatically.", 13f, 0xffa9b8c9.toInt()))
        val input = EditText(this).apply { setSingleLine(true); isSaveEnabled = false; hint = "Task request (no credentials)"; setText(draft.orEmpty()) }
        val priorities = TaskInbox.Priority.entries
        val priority = android.widget.Spinner(this).apply {
            contentDescription = "Task priority"
            adapter = android.widget.ArrayAdapter(this@ProjectIdeActivity, android.R.layout.simple_spinner_dropdown_item, priorities.map { it.name.lowercase() })
            setSelection(priorities.indexOf(TaskInbox.Priority.NORMAL))
        }
        form.addView(input); form.addView(priority)
        val dialog = AlertDialog.Builder(this).setTitle("Capture queued task")
            .setView(form).setNegativeButton("Cancel", null).setPositiveButton("Save", null).show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val task = TaskInbox.create(input.text.toString().trim(), priorities[priority.selectedItemPosition], System.currentTimeMillis())
            if (task == null || !TaskInboxStore.replace(this, null, task)) {
                Toast.makeText(this, "Request not saved. Enter a bounded nonsecret one-line task; check queue capacity.", Toast.LENGTH_LONG).show()
            } else {
                dialog.dismiss()
                Toast.makeText(this, "Request saved in private task inbox.", Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun contextActions(view: TerminalView): Set<TerminalContextMenu.Action> = buildSet {
        add(TerminalContextMenu.Action.CAPTURE_TASK)
        add(TerminalContextMenu.Action.FIND_OUTPUT)
        add(TerminalContextMenu.Action.EXPORT_TRANSCRIPT)
        if (terminalService != null) {
            if (view.session?.emulator?.altScreen == false) add(TerminalContextMenu.Action.BOOKMARK)
            add(TerminalContextMenu.Action.SPLIT_PANE)
            add(TerminalContextMenu.Action.CLOSE_SESSION)
        }
    }

    override fun onContextAction(action: TerminalContextMenu.Action, link: String?, view: TerminalView) {
        val session = view.session ?: return
        when (action) {
            TerminalContextMenu.Action.FIND_OUTPUT -> {
                val input = EditText(this).apply { hint = "Text to find"; setSingleLine(true) }
                fun search(forward: Boolean) {
                    val query = input.text.toString().trim()
                    if (view.session === session && query.isNotEmpty() && !view.findInTerminal(query, forward)) {
                        Toast.makeText(this, "No match found", Toast.LENGTH_SHORT).show()
                    }
                }
                AlertDialog.Builder(this).setTitle("Find in terminal").setView(input)
                    .setPositiveButton("Next") { _, _ -> search(true) }
                    .setNeutralButton("Previous") { _, _ -> search(false) }
                    .setNegativeButton("Close", null).show()
            }
            TerminalContextMenu.Action.BOOKMARK -> {
                if (session.emulator.altScreen) return
                val position = view.visibleTopBookmarkPosition()
                val input = EditText(this).apply { hint = "Bookmark label"; setSingleLine(true) }
                AlertDialog.Builder(this).setTitle("Bookmark terminal position").setView(input)
                    .setPositiveButton("Save") { _, _ ->
                        val accepted = terminalService?.addTerminalBookmark(session, input.text.toString(), position.first, position.second) == true
                        Toast.makeText(this, if (accepted) "Terminal bookmark saved." else "Bookmark unavailable or label invalid.", Toast.LENGTH_SHORT).show()
                    }.setNegativeButton("Cancel", null).show()
            }
            TerminalContextMenu.Action.EXPORT_TRANSCRIPT -> {
                val emulator = session.emulator
                val transcript = synchronized(emulator.lock) {
                    val end = (emulator.totalLines() - 1).coerceAtLeast(0)
                    val start = (emulator.totalLines() - TerminalService.SCROLLBACK_LINES).coerceAtLeast(0)
                    TerminalTranscriptSnapshot.boundedExport(
                        emulator.getText(start, 0, end, (emulator.cols - 1).coerceAtLeast(0)),
                    )
                }
                if (transcript.isBlank()) {
                    Toast.makeText(this, "There is no terminal output to export.", Toast.LENGTH_SHORT).show()
                    return
                }
                if (pendingTerminalTranscript != null) {
                    Toast.makeText(this, "Finish the pending transcript export first.", Toast.LENGTH_SHORT).show()
                    return
                }
                val snapshot = runCatching { TerminalTranscriptSnapshot.create(cacheDir, transcript) }.getOrElse {
                    Toast.makeText(this, "Could not prepare transcript export.", Toast.LENGTH_LONG).show()
                    return
                }
                pendingTerminalTranscript = snapshot.name
                val safeName = session.displayTitle.replace(Regex("[^A-Za-z0-9._-]"), "_").take(48).ifBlank { "terminal" }
                runCatching {
                    startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TITLE, "clydevibe-$safeName-transcript.txt")
                    }, transcriptRequestCode)
                }.onFailure {
                    pendingTerminalTranscript = null
                    snapshot.delete()
                    Toast.makeText(this, "Could not open document picker.", Toast.LENGTH_SHORT).show()
                }
            }
            TerminalContextMenu.Action.SPLIT_PANE -> openSplitTerminalPane()
            TerminalContextMenu.Action.CLOSE_SESSION -> AlertDialog.Builder(this)
                .setTitle("Close ${session.displayTitle}?")
                .setMessage("The terminal process in this pane will be stopped.")
                .setPositiveButton("Close") { _, _ -> terminalService?.closeSession(session) }
                .setNegativeButton("Cancel", null).show()
            else -> Unit
        }
    }

    override fun onUrlTapped(url: String) {
        confirmTerminalUrl(url)
    }

    override fun onModifiersChanged() {
        if (::terminalExtraKeys.isInitialized) terminalExtraKeys.refresh()
        splitTerminalExtraKeys?.refresh()
    }

    override fun onFontSizeChanged(sp: Float) {
        env.fontSizeSp = sp
        if (::terminalView.isInitialized && terminalView.fontSizeSp != sp) terminalView.fontSizeSp = sp
        if (splitTerminalView?.fontSizeSp != sp) splitTerminalView?.fontSizeSp = sp
    }

    private fun confirmTerminalUrl(url: String) {
        if (!(url.startsWith("https://") || url.startsWith("http://"))) return
        AlertDialog.Builder(this).setTitle("Open link?")
            .setMessage(url)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Open") { _, _ ->
                runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                    .onFailure { Toast.makeText(this, "No browser is available.", Toast.LENGTH_SHORT).show() }
            }.show()
    }

    private fun collectFiles(root: File, depth: Int): List<File> {
        val files = mutableListOf<File>()
        var visited = 0
        val boundary = root.canonicalFile
        val excluded = setOf(".git", "node_modules", "build", ".gradle")
        fun visit(directory: File, remaining: Int) {
            if (remaining < 0 || visited >= 5_000) return
            directory.listFiles()?.forEach { child ->
                if (++visited > 5_000) return
                if (child.name in excluded) return@forEach
                val canonical = runCatching { child.canonicalFile }.getOrNull() ?: return@forEach
                if (canonical != child.absoluteFile || !canonical.path.startsWith(boundary.path + File.separator)) return@forEach
                if (canonical.isDirectory) visit(canonical, remaining - 1)
                else if (canonical.isFile) files.add(canonical)
            }
        }
        visit(boundary, depth)
        return files
    }

    private fun isTextFile(file: File): Boolean {
        val ext = file.extension.lowercase()
        return ext in setOf("kt","kts","java","xml","json","md","txt","gradle","properties","toml",
            "yaml","yml","py","js","jsx","ts","tsx","html","htm","svg","vue","svelte","css","scss","sh","bash","c","h","cpp",
            "hpp","rs","go","sql","gitignore","env","lock") || file.name in setOf("Dockerfile","Makefile","README")
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val decision = ProjectIdeShortcuts.resolve(keyCode, event.isCtrlPressed, event.isShiftPressed,
            event.isAltPressed, event.isMetaPressed, event.action, event.repeatCount)
            ?: return super.onKeyDown(keyCode, event)
        if (!decision.execute) return true
        when (decision.action) {
            ProjectIdeShortcuts.Action.COMMAND_PALETTE -> showCommandPalette()
            ProjectIdeShortcuts.Action.PREVIOUS_TAB -> runEditorAction { cycleOpenTab(-1) }
            ProjectIdeShortcuts.Action.LEAVE_IDE -> leaveIde()
            ProjectIdeShortcuts.Action.SAVE -> runEditorAction { saveCurrent() }
            ProjectIdeShortcuts.Action.QUICK_OPEN -> runEditorAction { showQuickOpen() }
            ProjectIdeShortcuts.Action.FIND -> runEditorAction { showFind() }
            ProjectIdeShortcuts.Action.CLOSE_TAB -> runEditorAction { closeActiveTab() }
            ProjectIdeShortcuts.Action.NEXT_TAB -> runEditorAction { cycleOpenTab(1) }
            ProjectIdeShortcuts.Action.SHELL -> launchTask("shell")
            ProjectIdeShortcuts.Action.BUILD -> launchTask("build")
            ProjectIdeShortcuts.Action.PREVIEW -> { showPanel(WorkspacePanel.PREVIEW); loadPreview() }
        }
        return true
    }

    private fun runEditorAction(action: () -> Unit) {
        if (activePanel != WorkspacePanel.EDITOR) switchPanel(WorkspacePanel.EDITOR)
        action()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_TERMINAL_TRANSCRIPT, pendingTerminalTranscript)
        outState.putString(STATE_ACTIVE_FILE, activeFile?.path)
        outState.putString(STATE_BUFFER, if (::editor.isInitialized) editor.text.toString() else null)
        outState.putString(STATE_SAVED_TEXT, savedText)
        outState.putString(STATE_PANEL, activePanel.name)
        outState.putBoolean(STATE_SPLIT, splitWorkspace)
        outState.putFloat(STATE_SPLIT_RATIO, splitRatio)
    }

    override fun onBackPressed() {
        if (activePanel == WorkspacePanel.PREVIEW && previewWebView?.canGoBack() == true) {
            previewWebView?.goBack()
            return
        }
        leaveIde()
    }

    private fun leaveIde() {
        if (activeFile != null && editor.text.toString() != savedText) {
            AlertDialog.Builder(this).setTitle("Unsaved changes")
                .setMessage("Discard unsaved edits and leave the project?")
                .setNegativeButton("Stay", null).setPositiveButton("Discard") { _, _ -> finish() }.show()
        } else super.onBackPressed()
    }

    override fun onDestroy() {
        armedWorkflowRun = null
        foregroundWorkflowEventDueAt.clear()
        localDictation.cancel()
        if (isFinishing) {
            TerminalTranscriptSnapshot.resolve(cacheDir, pendingTerminalTranscript)?.delete()
            pendingTerminalTranscript = null
        }
        releaseInspectionGeneration++
        releaseLabWorker.shutdownNow()
        if (::taskRunner.isInitialized && activeTaskName != null) {
            taskRunner.stop()
            finishActiveTask(null, "Stopped")
        }
        stopLiveBudgetMonitor()
        budgetRunner?.close()
        budgetRunner = null
        environmentRunner?.close()
        environmentRunner = null
        resolutionRunner?.close()
        resolutionRunner = null
        if (::taskRunner.isInitialized) taskRunner.close()
        if (::gitRunner.isInitialized) gitRunner.close()
        if (::repairRunner.isInitialized) repairRunner.close()
        if (::snapshotRunner.isInitialized) snapshotRunner.close()
        if (::previewRunner.isInitialized) previewRunner.close()
        if (::worktreeRunner.isInitialized) worktreeRunner.close()
        if (::deviceRunner.isInitialized) deviceRunner.close()
        if (::apkVerificationRunner.isInitialized) apkVerificationRunner.close()
        previewWebView?.apply {
            stopLoading()
            destroy()
        }
        previewWebView = null
        super.onDestroy()
    }

    companion object {
        const val EXTRA_PROJECT = "dev.clydevibe.ide.PROJECT"
        const val EXTRA_FILE = "dev.clydevibe.ide.FILE"
        const val EXTRA_COMMAND = "dev.clydevibe.ide.COMMAND"
        const val EXTRA_OPEN_COMMAND_CENTER = "dev.clydevibe.ide.OPEN_COMMAND_CENTER"
        const val EXTRA_SEARCH_QUERY = "dev.clydevibe.ide.SEARCH_QUERY"
        const val EXTRA_VOICE_ACTION = "dev.clydevibe.ide.VOICE_ACTION"
        const val EXTRA_VOICE_TEXT = "dev.clydevibe.ide.VOICE_TEXT"
        const val EXTRA_WORKING_DIRECTORY = "dev.clydevibe.ide.WORKING_DIRECTORY"
        private const val MAX_EDIT_BYTES = 2L * 1024 * 1024
        private const val STATE_TERMINAL_TRANSCRIPT = "ide.terminal_transcript_snapshot"
        private const val STATE_ACTIVE_FILE = "ide.active_file"
        private const val STATE_BUFFER = "ide.buffer"
        private const val STATE_SAVED_TEXT = "ide.saved_text"
        private const val STATE_PANEL = "ide.panel"
        private const val STATE_SPLIT = "ide.split"
        private const val STATE_SPLIT_RATIO = "ide.split_ratio"
    }
}

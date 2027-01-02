package dev.clydevibe.ui

import android.app.Activity
import dev.clydevibe.voice.WorkbenchWakeNavigation
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import android.graphics.Typeface
import android.view.Gravity
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.HorizontalScrollView
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import dev.clydevibe.MainActivity
import dev.clydevibe.env.AppEnv
import dev.clydevibe.env.SessionKind
import dev.clydevibe.service.TerminalService
import dev.clydevibe.term.TerminalSession
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/** In-app view of the Ubuntu toolchain with explicit, user-triggered installs. */
class EnvironmentWorkbenchActivity : Activity() {
    private val workbenchWake = WorkbenchWakeNavigation(this) { "/" + projectRoot.relativeTo(env.rootfs.canonicalFile).path }
    private lateinit var runner: ProjectCommandRunner
    private lateinit var browseRunner: ProjectCommandRunner
    private lateinit var organizationRunner: ProjectCommandRunner
    @Volatile private var remoteOrganizationActive = false
    private lateinit var remoteTaskRunner: ProjectCommandRunner
    private var activeRemoteTask: RemoteTaskHistory.Entry? = null
    private lateinit var env: AppEnv
    private lateinit var projectRoot: File
    private var lastPreviewFingerprint: String? = null
    private var lastPreviewSessionId: Int? = null
    private var lastPreviewStartedAtMs: Long? = null
    private lateinit var output: TextView
    private lateinit var status: TextView
    private lateinit var hostSummary: TextView
    private lateinit var remoteHost: EditText
    private lateinit var remoteUser: EditText
    private lateinit var remotePort: EditText
    private lateinit var remotePath: EditText
    private lateinit var remoteTaskCommand: EditText
    private var terminalService: TerminalService? = null
    private var terminalBound = false
    private var processInventory: List<ProcessInventoryRules.Entry> = emptyList()
    private var remoteExpanded = false

    private val terminalConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            terminalService = (binder as TerminalService.LocalBinder).service
        }
        override fun onServiceDisconnected(name: ComponentName) {
            terminalService = null
        }
    }

    override fun onPause() { workbenchWake.pause(); super.onPause() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        env = AppEnv(this)
        val linuxPath = intent.getStringExtra(EXTRA_PROJECT).orEmpty().ifBlank { "/root" }
        val root = env.rootfs.canonicalFile
        val requested = File(root, linuxPath.trimStart('/')).canonicalFile
        projectRoot = if (requested == root || requested.path.startsWith(root.path + File.separator)) requested
            else File(root, "root")
        remoteExpanded = savedInstanceState?.getBoolean("ssh.expanded") ?: intent.getBooleanExtra(EXTRA_OPEN_REMOTE, false)
        runner = ProjectCommandRunner(env, projectRoot)
        browseRunner = ProjectCommandRunner(env, projectRoot)
        organizationRunner = ProjectCommandRunner(env, projectRoot)
        remoteTaskRunner = ProjectCommandRunner(env, projectRoot)
        buildUi()
        refreshHostSummary()
        runTool("doctor")
        if (savedInstanceState == null && intent.getBooleanExtra(EXTRA_RECOVERY, false)) {
            showSavedRemoteProfiles(recovery = true)
        }
    }

    override fun onResume() {
        super.onResume()
        workbenchWake.resume()
        if (::hostSummary.isInitialized) refreshHostSummary()
    }

    override fun onStart() {
        super.onStart()
        if (!terminalBound) {
            terminalBound = bindService(Intent(this, TerminalService::class.java), terminalConnection, Context.BIND_AUTO_CREATE)
        }
    }

    override fun onStop() {
        if (terminalBound) {
            try { unbindService(terminalConnection) } catch (_: IllegalArgumentException) {}
            terminalBound = false
            terminalService = null
        }
        super.onStop()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(10))
            setBackgroundColor(0xff0b0f14.toInt())
        }
        root.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(action("‹ Back") { finish() }, LinearLayout.LayoutParams(dp(66), dp(36)))
            addView(TextView(this@EnvironmentWorkbenchActivity).apply {
                text = "Ubuntu environment & toolchains"
                textSize = 17f
                setTextColor(0xff83cfff.toInt())
                gravity = Gravity.CENTER_VERTICAL
            }, LinearLayout.LayoutParams(0, dp(40), 1f))
        })
        val hostRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(2), 0, dp(6))
        }
        hostSummary = TextView(this).apply {
            text = "Checking Android host…"
            textSize = 11f
            setTextColor(0xffaebdca.toInt())
            maxLines = 2
        }
        hostRow.addView(hostSummary, LinearLayout.LayoutParams(0, -2, 1f))
        hostRow.addView(action("Host details") { showHostDetails() }, LinearLayout.LayoutParams(dp(96), dp(34)))
        root.addView(hostRow)
        status = TextView(this).apply {
            text = "Checking environment…"
            textSize = 12f
            setTextColor(0xffaebdca.toInt())
        }
        root.addView(status)
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(action("Run doctor") { runTool("doctor") }, LinearLayout.LayoutParams(0, dp(38), 1f))
        actions.addView(action("List tools") { runTool("list") }, LinearLayout.LayoutParams(0, dp(38), 1f))
        actions.addView(action("Processes") { showProcessInventory() }, LinearLayout.LayoutParams(0, dp(38), 1f))
        actions.addView(action("Stop") { runner.stop(); status.text = "Stopping command…" }, LinearLayout.LayoutParams(0, dp(38), 1f))
        root.addView(actions)
        val remoteToggle = action(if (remoteExpanded) "SSH ▾" else "SSH ▸") { }
        root.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(action("Toolchains…") { showToolchainPacks() }, LinearLayout.LayoutParams(0, dp(34), 1f))
            addView(action("Stop process…") { showStopProcessDialog() }, LinearLayout.LayoutParams(0, dp(34), 1f))
            addView(remoteToggle, LinearLayout.LayoutParams(0, dp(34), 1f))
        })
        val remoteControls = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val remoteScroll = ScrollView(this).apply {
            addView(remoteControls)
            visibility = if (remoteExpanded) android.view.View.VISIBLE else android.view.View.GONE
        }
        root.addView(remoteScroll, LinearLayout.LayoutParams(-1, 0, 1f))
        remoteToggle.setOnClickListener {
            remoteExpanded = !remoteExpanded
            remoteScroll.visibility = if (remoteExpanded) android.view.View.VISIBLE else android.view.View.GONE
            remoteToggle.text = if (remoteExpanded) "SSH ▾" else "SSH ▸"
        }
        remoteControls.addView(TextView(this).apply {
            text = "Profiles store only host, user, port, and remote path. Passwords and private keys are never saved. SSH host-key approval and key passphrase prompts stay interactive in the terminal."
            textSize = 11f
            setTextColor(0xff9eafbf.toInt())
            setPadding(0, 0, 0, dp(6))
        })
        remoteHost = remoteInput("Host or IP address")
        remoteUser = remoteInput("SSH username")
        remotePort = remoteInput("Port").apply { setText("22"); inputType = android.text.InputType.TYPE_CLASS_NUMBER }
        remotePath = remoteInput("Remote project path").apply { setText("/root") }
        remoteTaskCommand = remoteInput("Remote build/test command").apply { setText("npm test") }
        addRemoteField(remoteControls, "Host", remoteHost)
        addRemoteField(remoteControls, "User", remoteUser)
        addRemoteField(remoteControls, "Port", remotePort)
        addRemoteField(remoteControls, "Path", remotePath)
        addRemoteField(remoteControls, "Task", remoteTaskCommand)
        remoteControls.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(action("Run remote task") { runRemoteTask(readRemoteProfile()) }, LinearLayout.LayoutParams(0, dp(38), 1f))
            addView(action("Browse remote") { browseRemote(readRemoteProfile()) }, LinearLayout.LayoutParams(0, dp(38), 1f))
        })
        remoteControls.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(action("Remote task history") { showRemoteTaskHistory() }, LinearLayout.LayoutParams(0, dp(34), 1f))
            addView(action("Task sequence") { showRemoteSequence(readRemoteProfile()) }, LinearLayout.LayoutParams(0, dp(34), 1f))
            addView(action("Saved recipes") { showSavedRemoteRecipes() }, LinearLayout.LayoutParams(0, dp(34), 1f))
        })
        val remoteActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        remoteActions.addView(action("Connect SSH") { connectRemote(readRemoteProfile()) }, LinearLayout.LayoutParams(0, dp(38), 1f))
        remoteActions.addView(action("Save profile") { saveRemoteProfile(readRemoteProfile()) }, LinearLayout.LayoutParams(0, dp(38), 1f))
        remoteActions.addView(action("Saved profiles") { showSavedRemoteProfiles() }, LinearLayout.LayoutParams(0, dp(38), 1f))
        remoteActions.addView(action("SSH key help") { showRemoteKeyHelp() }, LinearLayout.LayoutParams(0, dp(38), 1f))
        remoteControls.addView(remoteActions)
        remoteControls.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(action("Check SSH connection") { showRemoteConnectionCheck(readRemoteProfile()) }, LinearLayout.LayoutParams(0, dp(38), 1f))
            addView(action("SSH check history") { showRemoteConnectionHistory(readRemoteProfile()) }, LinearLayout.LayoutParams(0, dp(38), 1f))
        })
        remoteControls.addView(action("Compare Git revisions") { compareRemoteGitRevision(readRemoteProfile()) },
            LinearLayout.LayoutParams(-1, dp(38)))
        remoteControls.addView(action("Remote Git status summary") { showRemoteGitStatus(readRemoteProfile()) },
            LinearLayout.LayoutParams(-1, dp(38)))


        val pushActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        pushActions.addView(action("Preview push") { runRemoteSync(readRemoteProfile(), RemoteSyncDirection.PUSH, preview = true) },
            LinearLayout.LayoutParams(0, dp(38), 1f))
        pushActions.addView(action("Apply push") { runRemoteSync(readRemoteProfile(), RemoteSyncDirection.PUSH, preview = false) },
            LinearLayout.LayoutParams(0, dp(38), 1f))
        remoteControls.addView(pushActions)
        val pullActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        pullActions.addView(action("Preview pull") { runRemoteSync(readRemoteProfile(), RemoteSyncDirection.PULL, preview = true) },
            LinearLayout.LayoutParams(0, dp(38), 1f))
        pullActions.addView(action("Apply pull") { runRemoteSync(readRemoteProfile(), RemoteSyncDirection.PULL, preview = false) },
            LinearLayout.LayoutParams(0, dp(38), 1f))
        remoteControls.addView(pullActions)
        remoteControls.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(action("Verify signed artifact…") { showSignedArtifactVerification() },
                LinearLayout.LayoutParams(0, dp(38), 1f))
            addView(action("Retained proofs…") { showRetainedSignedProofs() },
                LinearLayout.LayoutParams(0, dp(38), 1f))
        })
        output = TextView(this).apply {
            text = "Inspect installed tools or choose a toolchain pack. Installs use a separate persistent Linux terminal."
            textSize = 12f
            typeface = android.graphics.Typeface.MONOSPACE
            setTextColor(0xffd5e0eb.toInt())
            setTextIsSelectable(true)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setBackgroundColor(0xff111923.toInt())
        }
        root.addView(ScrollView(this).apply { addView(output) },
            LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    private fun showToolchainPacks() {
        val packs = ToolchainPacks.all
        AlertDialog.Builder(this)
            .setTitle("Ubuntu toolchain packs")
            .setItems(packs.map { "${it.label} — ${it.description}" }.toTypedArray()) { _, index ->
                val pack = packs.getOrNull(index) ?: return@setItems
                AlertDialog.Builder(this)
                    .setTitle("${pack.label} toolchain")
                    .setMessage("${pack.description}\n\nDownloads and package changes happen inside the shared Ubuntu PRoot environment, not Android. A separate Linux terminal shows progress and remains available when this workbench closes. Avoid running concurrent package installers.")
                    .setNegativeButton("Cancel", null)
                    .setNeutralButton("Check presence") { _, _ ->
                        ToolchainPacks.checkCommand(pack.id)?.let(::runTool)
                    }
                    .setPositiveButton("Install") { _, _ -> startToolchainInstall(pack.id) }
                    .show()
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun startToolchainInstall(id: String) {
        val command = ToolchainPacks.installCommand(id) ?: return
        val service = terminalService
        if (service == null) {
            Toast.makeText(this, "Terminal service is starting. Try again.", Toast.LENGTH_LONG).show()
            return
        }
        val session = service.createSession(SessionKind.SHELL, 100, 30, workingDirectory = "/root")
        if (session == null) {
            Toast.makeText(this, "Could not open a toolchain installation terminal.", Toast.LENGTH_LONG).show()
            return
        }
        session.customName = "Install $id"
        service.saveSessionProfile(session)
        service.setActiveSession(session)
        session.write(command + "\r")
        status.text = "Installation started in its own terminal; return here to run doctor after it finishes."
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
    }

    private fun refreshHostSummary() {
        val abis = android.os.Build.SUPPORTED_ABIS.toList()
        hostSummary.text = "Android host: " + android.os.Build.MODEL + " · " +
            AndroidHostDiagnostics.compatibilitySummary(abis, android.os.Build.VERSION.SDK_INT)
    }

    private fun showHostDetails() {
        AlertDialog.Builder(this)
            .setTitle("Android device compatibility")
            .setMessage(AndroidHostDiagnostics.collect(this, env.rootfs))
            .setPositiveButton("Close", null)
            .show()
    }

    private fun remoteInput(hintText: String) = EditText(this).apply {
        hint = hintText
        isSingleLine = true
        textSize = 12f
        setTextColor(0xffdce6f2.toInt())
        setHintTextColor(0xff71849a.toInt())
        setPadding(dp(8), dp(4), dp(8), dp(4))
    }

    private fun addRemoteField(root: LinearLayout, caption: String, field: EditText) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(this@EnvironmentWorkbenchActivity).apply {
                text = caption
                textSize = 11f
                setTextColor(0xff91a4b8.toInt())
            }, LinearLayout.LayoutParams(dp(58), dp(38)))
            addView(field, LinearLayout.LayoutParams(0, dp(38), 1f))
        }
        root.addView(row, LinearLayout.LayoutParams(-1, dp(40)))
    }

    private fun readRemoteProfile(): RemoteSshProfile? {
        val port = remotePort.text.toString().trim().toIntOrNull()
        if (port == null) {
            Toast.makeText(this, "Enter a valid SSH port.", Toast.LENGTH_SHORT).show()
            return null
        }
        val profile = RemoteSshProfile(
            host = remoteHost.text.toString().trim(),
            username = remoteUser.text.toString().trim(),
            port = port,
            remotePath = remotePath.text.toString().trim(),
        )
        val error = profile.validationError()
        if (error != null) {
            Toast.makeText(this, error, Toast.LENGTH_LONG).show()
            return null
        }
        return profile
    }

    private fun connectRemote(profile: RemoteSshProfile?) {
        if (profile == null) return
        if (!File(env.rootfs, "usr/bin/ssh").isFile) {
            showRemoteInstallRequired()
            return
        }
        startRemoteTerminalCommand(
            profile,
            "SSH ${profile.username}@${profile.host}",
            profile.command(),
            "Connecting to ${profile.displayName}… Host-key approval and key passphrase prompts appear in the terminal.",
        )
    }

    private fun showRemoteInstallRequired() {
        AlertDialog.Builder(this)
            .setTitle("Remote tools are not installed")
            .setMessage("Install the Remote SSH toolchain to add OpenSSH and rsync locally. The remote Linux host must also have rsync installed. This does not create or store a private key.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Install") { _, _ -> startToolchainInstall("remote") }
            .show()
    }

    private fun recoveryProjectCurrent(): Boolean = !intent.getBooleanExtra(EXTRA_RECOVERY, false) ||
        dev.clydevibe.term.SessionRecoveryPolicy.reviewedRemoteProjectCurrent(
            env.rootfs, intent.getStringExtra(EXTRA_PROJECT), projectRoot)

    private fun startRemoteTerminalCommand(
        profile: RemoteSshProfile,
        title: String,
        command: String,
        message: String,
    ): dev.clydevibe.term.TerminalSession? {
        if (!recoveryProjectCurrent()) {
            Toast.makeText(this, "Local project changed. Reopen recovery.", Toast.LENGTH_LONG).show()
            return null
        }
        val service = terminalService
        if (service == null) {
            Toast.makeText(this, "Terminal service is still starting. Try again in a moment.", Toast.LENGTH_LONG).show()
            return null
        }
        val session = service.createSession(SessionKind.SHELL, 100, 30, workingDirectory = "/root", remoteLaunchRequiresReview = true)
        if (session == null) {
            Toast.makeText(this, "Could not start the remote terminal session.", Toast.LENGTH_LONG).show()
            return null
        }
        session.customName = title
        session.remoteProfileBinding = RemoteTaskRecipePolicy.profileBinding(profile)
        session.remoteProjectPath = if (projectRoot == env.rootfs.canonicalFile) "/" else "/" + projectRoot.relativeTo(env.rootfs.canonicalFile).path
        session.workspaceName = "Remote"
        service.rememberWorkspace("Remote")
        service.saveSessionProfile(session)
        service.setActiveSession(session)
        session.write(command + "\r")
        output.text = message
        status.text = "Remote command started in a separate terminal session."
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        return session
    }

    private fun showRemoteGitStatus(profile: RemoteSshProfile?) {
        if (profile == null) return
        if (!File(env.rootfs, "usr/bin/ssh").isFile) {
            showRemoteInstallRequired()
            return
        }
        AlertDialog.Builder(this).setTitle("Review remote Git status")
            .setMessage("Read the Git status summary on ${profile.displayName}? Existing SSH trust and noninteractive authentication are required. Only counts are returned.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Read status") { _, _ ->
                if (readRemoteProfile() != profile) {
                    Toast.makeText(this, "SSH profile changed. Review again.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                var cancelled = false
                val progress = AlertDialog.Builder(this).setTitle("Reading remote Git status")
                    .setMessage("Checking the selected remote repository…").setCancelable(false)
                    .setNegativeButton("Stop") { _, _ -> cancelled = true; browseRunner.stop() }.show()
                val output = StringBuilder()
                var overflow = false
                browseRunner.run(RemoteGitStatus.remoteCommand(profile), object : ProjectCommandRunner.Listener {
                    override fun onOutput(text: String) {
                        if (output.length + text.length > RemoteGitStatus.MAX_OUTPUT) overflow = true
                        val remaining = RemoteGitStatus.MAX_OUTPUT - output.length
                        if (remaining > 0) output.append(text.take(remaining))
                    }
                    override fun onFinished(exitCode: Int?, error: String?) {
                        if (cancelled || isFinishing || isDestroyed) return
                        progress.dismiss()
                        val summary = RemoteGitStatus.parse(output.toString(), exitCode, error, overflow)
                        val message = if (summary == null) {
                            "Status unavailable. Check SSH trust, authentication, Bash, Git and the remote repository."
                        } else {
                            "Staged: ${summary.staged}\nUnstaged: ${summary.unstaged}\n" +
                                "Untracked entries: ${summary.untracked}\nConflicts: ${summary.conflicts}" +
                                "\n\nA tracked entry can be both staged and unstaged. Untracked directories may count as one entry."
                        }
                        AlertDialog.Builder(this@EnvironmentWorkbenchActivity).setTitle("Remote Git status")
                            .setMessage(message).setPositiveButton("Close", null).show()
                    }
                })
            }.show()
    }

    private fun compareRemoteGitRevision(profile: RemoteSshProfile?) {
        if (profile == null) return
        if (!File(env.rootfs, "usr/bin/ssh").isFile) {
            showRemoteInstallRequired()
            return
        }
        AlertDialog.Builder(this).setTitle("Review Git revision comparison")
            .setMessage("Read the current local and ${profile.displayName} Git HEAD commits? " +
                "This uses existing SSH trust and noninteractive authentication. Working tree changes are not compared.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Compare") { _, _ ->
                if (readRemoteProfile() != profile) {
                    Toast.makeText(this, "SSH profile changed. Review again.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                var cancelled = false
                val progress = AlertDialog.Builder(this).setTitle("Comparing Git revisions")
                    .setMessage("Reading local and remote commit IDs…").setCancelable(false)
                    .setNegativeButton("Stop") { _, _ -> cancelled = true; browseRunner.stop() }.show()
                fun read(command: String, done: (String, Int?, String?, Boolean) -> Unit) {
                    val output = StringBuilder()
                    var overflow = false
                    browseRunner.run(command, object : ProjectCommandRunner.Listener {
                        override fun onOutput(text: String) {
                            if (output.length + text.length > RemoteGitRevision.MAX_OUTPUT) overflow = true
                            val remaining = RemoteGitRevision.MAX_OUTPUT - output.length
                            if (remaining > 0) output.append(text.take(remaining))
                        }
                        override fun onFinished(exitCode: Int?, error: String?) {
                            if (!cancelled && !isFinishing && !isDestroyed) done(output.toString(), exitCode, error, overflow)
                        }
                    })
                }
                read("git rev-parse --verify HEAD") { output, code, error, overflow ->
                    val local = RemoteGitRevision.localHead(output, code, error, overflow)
                    if (local == null || readRemoteProfile() != profile) {
                        progress.dismiss()
                        Toast.makeText(this, "Local HEAD unavailable or profile changed. Compare again.", Toast.LENGTH_LONG).show()
                    } else {
                        read(RemoteGitRevision.remoteCommand(profile)) { remoteOutput, remoteCode, remoteError, remoteOverflow ->
                            progress.dismiss()
                            val remote = RemoteGitRevision.remoteHead(remoteOutput, remoteCode, remoteError, remoteOverflow)
                            val outcome = when (RemoteGitRevision.compare(local, remote)) {
                                RemoteGitRevision.Comparison.SAME -> "Local and remote HEAD match."
                                RemoteGitRevision.Comparison.DIFFERENT -> "Local and remote HEAD differ."
                                RemoteGitRevision.Comparison.UNKNOWN -> "Remote HEAD unavailable. Check SSH trust, authentication and the remote Git repository."
                            }
                            AlertDialog.Builder(this@EnvironmentWorkbenchActivity).setTitle("Git revision comparison")
                                .setMessage("$outcome\n\nLocal: $local\n${profile.displayName}: ${remote ?: "unknown"}" +
                                    "\n\nCommits were observed sequentially. This comparison does not include uncommitted changes.")
                                .setPositiveButton("Close", null).show()
                        }
                    }
                }
            }.show()
    }

    private fun connectionHistory(): List<RemoteConnectionHistory.Record>? =
        getSharedPreferences("remote_connection_checks", MODE_PRIVATE).getString("records", "").orEmpty()
            .let(RemoteConnectionHistory::decode)

    private fun saveConnectionHistory(records: List<RemoteConnectionHistory.Record>): Boolean =
        getSharedPreferences("remote_connection_checks", MODE_PRIVATE).edit()
            .putString("records", RemoteConnectionHistory.encode(records)).commit()

    private fun showRemoteConnectionHistory(profile: RemoteSshProfile?) {
        if (profile == null) return
        val binding = RemoteTaskRecipePolicy.profileBinding(profile)
        val history = connectionHistory()
        if (history == null) {
            Toast.makeText(this, "Stored SSH history is invalid and was preserved.", Toast.LENGTH_LONG).show()
            return
        }
        val records = RemoteConnectionHistory.forDestination(history, binding)
        if (records.isEmpty()) {
            AlertDialog.Builder(this).setTitle("SSH check history · ${profile.displayName}")
                .setMessage("No successful checks retained for this profile.")
                .setPositiveButton("Close", null).show()
            return
        }
        fun describe(record: RemoteConnectionHistory.Record): String {
            val e = record.evidence
            val date = java.text.DateFormat.getDateTimeInstance().format(java.util.Date(record.atMs))
            fun presence(value: Boolean) = if (value) "present" else "not found"
            return "$date · directory ${presence(e.directory)}, Git ${presence(e.git)}, " +
                "Bash ${presence(e.bash)}, rsync ${presence(e.rsync)}"
        }
        AlertDialog.Builder(this).setTitle("SSH check history · ${profile.displayName}")
            .setItems(records.map(::describe).toTypedArray()) { _, index ->
                val record = records[index]
                val older = records.getOrNull(index + 1)
                AlertDialog.Builder(this).setTitle("Recorded SSH check")
                    .setMessage(describe(record) + "\n\n" + when {
                        older == null -> "No earlier retained check for comparison."
                        older.evidence == record.evidence -> "No presence change from the preceding check."
                        else -> "Presence differs from the preceding check.\n" + describe(older)
                    } + "\n\nHistorical evidence only. Run a check for current state.")
                    .setPositiveButton("Close", null)
                    .setNegativeButton("Back") { _, _ -> showRemoteConnectionHistory(profile) }.show()
            }
            .setNeutralButton("Clear history") { _, _ ->
                AlertDialog.Builder(this).setTitle("Clear saved SSH checks?")
                    .setMessage("Remove only local observations for this profile.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Clear") { _, _ ->
                        val latest = connectionHistory()
                        if (latest != history || !saveConnectionHistory(history.filterNot { it.binding == binding }))
                            Toast.makeText(this, "History changed or storage failed. Review again.", Toast.LENGTH_LONG).show()
                    }.show()
            }
            .setNegativeButton("Close", null).show()
    }

    private fun showRemoteConnectionCheck(profile: RemoteSshProfile?) {
        if (profile == null) return
        if (!File(env.rootfs, "usr/bin/ssh").isFile) {
            showRemoteInstallRequired()
            return
        }
        AlertDialog.Builder(this).setTitle("Review SSH connection check")
            .setMessage("Connect to ${profile.displayName} using existing host trust and noninteractive authentication? " +
                "The check tests directory and tool presence only. It does not run a build or change remote files.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Check connection") { _, _ ->
                if (readRemoteProfile() != profile) {
                    Toast.makeText(this, "SSH profile changed. Review again.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                val progress = AlertDialog.Builder(this).setTitle("Checking SSH connection")
                    .setMessage("Checking the selected host with existing SSH trust…")
                    .setCancelable(false)
                    .setNegativeButton("Stop") { _, _ -> browseRunner.stop() }.show()
                val output = StringBuilder()
                var overflow = false
                browseRunner.run(RemoteConnectionProbe.command(profile), object : ProjectCommandRunner.Listener {
                    override fun onOutput(text: String) {
                        if (output.length + text.length > RemoteConnectionProbe.MAX_OUTPUT) overflow = true
                        val remaining = RemoteConnectionProbe.MAX_OUTPUT - output.length
                        if (remaining > 0) output.append(text.take(remaining))
                    }
                    override fun onFinished(exitCode: Int?, error: String?) {
                        if (isFinishing || isDestroyed) return
                        progress.dismiss()
                        val evidence = RemoteConnectionProbe.parse(output.toString(), exitCode, error, overflow)
                        fun presence(value: Boolean) = if (value) "present" else "not found"
                        val binding = RemoteTaskRecipePolicy.profileBinding(profile)
                        val history = connectionHistory()
                        val previous = RemoteConnectionHistory.forDestination(history.orEmpty(), binding).firstOrNull()
                        val saved = evidence != null && history != null &&
                            saveConnectionHistory(RemoteConnectionHistory.update(history,
                                RemoteConnectionHistory.Record(binding, System.currentTimeMillis(), evidence)))
                        val message = if (evidence == null) {
                            "Connection or probe result unavailable. Check network access, SSH host trust and key authentication in an interactive SSH session. No remote state was verified."
                        } else {
                            "Project directory: ${presence(evidence.directory)}\nGit: ${presence(evidence.git)}" +
                                "\nBash: ${presence(evidence.bash)}\nRsync: ${presence(evidence.rsync)}" +
                                "\n\nTool presence does not verify versions or build readiness." +
                                when {
                                    !saved -> "\nCheck not retained; history unavailable or storage failed."
                                    previous == null -> "\nFirst successful check retained locally."
                                    previous.evidence == evidence -> "\nNo change from the previous successful check."
                                    else -> "\nPresence changed since the previous successful check."
                                }
                        }
                        val result = AlertDialog.Builder(this@EnvironmentWorkbenchActivity)
                            .setTitle("SSH check · ${profile.displayName}").setMessage(message)
                            .setPositiveButton("Close", null)
                        if (evidence == null && readRemoteProfile() == profile) {
                            result.setNeutralButton("Connect SSH") { _, _ -> connectRemote(profile) }
                        }
                        result.show()
                    }
                })
            }.show()
    }

    private fun browseRemote(
        profile: RemoteSshProfile?, segments: List<String> = emptyList(), file: Boolean = false,
        query: String = "", page: Int = 0, recursive: Boolean = false, returnSegments: List<String>? = null,
    ) {
        if (profile == null) return
        if (!File(env.rootfs, "usr/bin/ssh").isFile) {
            showRemoteInstallRequired()
            return
        }
        val command = runCatching { RemoteReadBrowser.command(profile, segments, file, if (file) "" else query, if (file) 0 else page, !file && recursive) }.getOrElse {
            Toast.makeText(this, it.message ?: "Invalid remote path.", Toast.LENGTH_LONG).show()
            return
        }
        val progress = AlertDialog.Builder(this)
            .setTitle("Reading remote project")
            .setMessage("Connecting to ${profile.displayName} with existing SSH trust and noninteractive authentication…")
            .setCancelable(false)
            .setNegativeButton("Stop") { _, _ -> browseRunner.stop() }
            .show()
        val captured = StringBuilder()
        var overflow = false
        browseRunner.run(command, object : ProjectCommandRunner.Listener {
            override fun onOutput(text: String) {
                if (captured.length + text.length > RemoteReadBrowser.MAX_OUTPUT_CHARS) overflow = true
                val remaining = RemoteReadBrowser.MAX_OUTPUT_CHARS - captured.length
                if (remaining > 0) captured.append(text.take(remaining))
            }
            override fun onFinished(exitCode: Int?, error: String?) {
                if (isFinishing || isDestroyed) return
                progress.dismiss()
                if (overflow || exitCode != 0 || error != null) {
                    val detail = if (overflow) "Remote response exceeded the size limit." else
                        DebugAssist.safeHistoryOutput(captured.toString(), error).takeLast(1_500)
                    AlertDialog.Builder(this@EnvironmentWorkbenchActivity)
                        .setTitle("Remote browse unavailable")
                        .setMessage("Check the network and verify the host key in an interactive SSH session first. Browsing requires noninteractive key authentication and cannot prompt for a password.\n\n$detail")
                        .setNeutralButton("Connect SSH") { _, _ -> connectRemote(profile) }
                        .setPositiveButton("Close", null).show()
                    return
                }
                if (file) {
                    val result = RemoteReadBrowser.preview(captured.toString())
                    val preview = result.getOrNull()
                    if (preview != null) {
                        val panel = LinearLayout(this@EnvironmentWorkbenchActivity).apply {
                            orientation = LinearLayout.VERTICAL
                            setPadding(dp(8), dp(4), dp(8), dp(4))
                        }
                        val findRow = LinearLayout(this@EnvironmentWorkbenchActivity).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                        }
                        val findHint = TextView(this@EnvironmentWorkbenchActivity).apply {
                            text = "Preview search is literal and case-sensitive."
                            textSize = 11f
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        }
                        findRow.addView(findHint)
                        findRow.addView(action("Find…") {
                            if (isFinishing || isDestroyed) return@action
                            showRemotePreviewSearch(preview)
                        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                        findRow.addView(action("Line…") {
                            if (isFinishing || isDestroyed) return@action
                            showRemotePreviewLineJump(preview)
                        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                        panel.addView(findRow)
                        RemoteReadBrowser.previewLineNumbersNotice(preview.truncated)?.let { notice ->
                            panel.addView(TextView(this@EnvironmentWorkbenchActivity).apply {
                                text = notice
                                textSize = 11f
                            })
                        }
                        val gutter = TextView(this@EnvironmentWorkbenchActivity).apply {
                            text = RemoteReadBrowser.formatPreviewLineNumbers(preview.text)
                            typeface = android.graphics.Typeface.MONOSPACE
                            textSize = 12f
                            gravity = Gravity.TOP or Gravity.END
                            setTextColor(0xff66788c.toInt())
                            setHorizontallyScrolling(true)
                            setPadding(dp(6), dp(10), dp(4), dp(10))
                        }
                        val viewer = TextView(this@EnvironmentWorkbenchActivity).apply {
                            text = RemoteReadBrowser.previewDisplayText(preview.text)
                            typeface = android.graphics.Typeface.MONOSPACE
                            textSize = 12f
                            setTextIsSelectable(true)
                            setHorizontallyScrolling(true)
                            setPadding(dp(4), dp(10), dp(10), dp(10))
                        }
                        val bodyRow = LinearLayout(this@EnvironmentWorkbenchActivity).apply {
                            orientation = LinearLayout.HORIZONTAL
                            addView(gutter, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                            addView(viewer, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                        }
                        val horizontalBody = HorizontalScrollView(this@EnvironmentWorkbenchActivity).apply {
                            addView(bodyRow)
                        }
                        val scrollBody = LinearLayout(this@EnvironmentWorkbenchActivity).apply {
                            orientation = LinearLayout.VERTICAL
                            addView(horizontalBody)
                            if (preview.truncated) {
                                addView(TextView(this@EnvironmentWorkbenchActivity).apply {
                                    text = RemoteReadBrowser.PREVIEW_TRUNCATED_LABEL
                                    typeface = android.graphics.Typeface.MONOSPACE
                                    textSize = 12f
                                    setPadding(dp(10), dp(8), dp(10), dp(10))
                                })
                            }
                        }
                        panel.addView(ScrollView(this@EnvironmentWorkbenchActivity).apply { addView(scrollBody) },
                            LinearLayout.LayoutParams(-1, minOf(dp(480), (resources.displayMetrics.heightPixels * 0.55f).toInt()).coerceAtLeast(dp(120))))
                        val builder = AlertDialog.Builder(this@EnvironmentWorkbenchActivity)
                            .setTitle(segments.last())
                            .setView(panel)
                            .setNegativeButton("Close", null)
                            .setPositiveButton("Back to folder") { _, _ -> browseRemote(profile, returnSegments ?: segments.dropLast(1), query = query, page = page, recursive = recursive) }
                        val tasks = RemoteReadBrowser.declaredTasks(segments.last(), preview)
                        val folder = runCatching { RemoteReadBrowser.taskFolder(profile, segments.dropLast(1)) }.getOrNull()
                        val canEdit = RemoteTextEdit.editable(segments, preview)
                        val canRetrieve = RemoteArtifactTransfer.eligible(segments)
                        if (canEdit || canRetrieve || (tasks.isNotEmpty() && folder != null)) builder.setNeutralButton("File actions") { _, _ ->
                            val options = mutableListOf<Pair<String, () -> Unit>>()
                            if (canEdit) options += "Edit remote text…" to { editRemoteText(profile, segments, preview) }
                            if (canEdit) options += "Rename remote file…" to { organizeRemote(profile, segments.dropLast(1), segments, preview) }
                            if (canEdit) options += "Compare local counterpart…" to { compareLocalRemoteText(segments, preview) }
                            if (canRetrieve) options += "Retrieve file…" to { promptRemoteArtifactRetrieval(profile, segments) }
                            if (tasks.isNotEmpty() && folder != null) options += "Declared tasks" to { showRemoteTaskSuggestions(folder, tasks) }
                            AlertDialog.Builder(this@EnvironmentWorkbenchActivity).setTitle(segments.last())
                                .setItems(options.map { it.first }.toTypedArray()) { _, index -> options.getOrNull(index)?.second?.invoke() }
                                .setNegativeButton("Cancel", null).show()
                        }
                        builder.show()
                    } else {
                        val failure = AlertDialog.Builder(this@EnvironmentWorkbenchActivity).setTitle("Preview unavailable")
                            .setMessage((result.exceptionOrNull()?.message ?: "Remote file is not supported text.") +
                                "\n\nText preview is limited to 16,000 bytes. A regular non-sensitive file up to 8 MiB can still be retrieved into the local project.")
                            .setPositiveButton("Back to folder") { _, _ -> browseRemote(profile, returnSegments ?: segments.dropLast(1), query = query, page = page, recursive = recursive) }
                        if (RemoteArtifactTransfer.eligible(segments)) failure.setNeutralButton("Retrieve file") { _, _ ->
                            promptRemoteArtifactRetrieval(profile, segments)
                        }
                        failure.show()
                    }
                } else {
                    val result = RemoteReadBrowser.listing(captured.toString(), recursive)
                    val listing = result.getOrNull()
                    if (listing != null) showRemoteListing(profile, segments, listing, query, page, recursive)
                    else AlertDialog.Builder(this@EnvironmentWorkbenchActivity).setTitle("Remote listing unavailable")
                        .setMessage(result.exceptionOrNull()?.message ?: "Could not read directory.")
                        .setPositiveButton("Close", null).show()
                }
            }
        })
    }

    private fun showRemoteListing(
        profile: RemoteSshProfile, segments: List<String>, listing: RemoteReadBrowser.Listing,
        query: String, page: Int, recursive: Boolean,
    ) {
        val title = "Remote · /${segments.joinToString("/")}"
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(4), dp(12), dp(4))
        }
        val summary = TextView(this).apply {
            text = buildString {
                append("Page ${page + 1} · ${listing.entries.size} entries")
                if (query.isNotEmpty()) append(" · Search: $query")
                if (recursive) append(" · Nested search (up to ${RemoteReadBrowser.MAX_SEARCH_DEPTH} levels)")
                if (listing.skipped > 0) append(" · ${listing.skipped} unsupported names skipped")
                if (listing.truncated && page + 1 == RemoteReadBrowser.MAX_PAGES)
                    append("\nListing limit reached. Narrow your search.")
                if (listing.entries.isEmpty()) append("\nNo matching regular files or directories.")
            }
            textSize = 12f
        }
        val list = android.widget.ListView(this)
        list.adapter = android.widget.ArrayAdapter(this, android.R.layout.simple_list_item_1,
            listing.entries.map { if (it.directory) "[Folder] ${it.name}" else it.name })
        panel.addView(summary)
        panel.addView(list, LinearLayout.LayoutParams(-1,
            minOf(dp(400), (resources.displayMetrics.heightPixels * 0.45f).toInt()).coerceAtLeast(dp(96))))
        val dialog = AlertDialog.Builder(this).setTitle(title).setView(panel)
            .setNegativeButton("Close", null)
            .setPositiveButton("Browse options", null).create()
        list.setOnItemClickListener { _, _, index, _ ->
            val entry = listing.entries.getOrNull(index) ?: return@setOnItemClickListener
            dialog.dismiss()
            val target = segments + entry.name.split('/')
            if (entry.directory) browseRemote(profile, target)
            else browseRemote(profile, target, file = true, query = query, page = page,
                recursive = recursive, returnSegments = segments)
        }
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val options = mutableListOf<Pair<String, () -> Unit>>()
                fun option(label: String, action: () -> Unit) { options.add(label to action) }
                fun search(nested: Boolean) {
                    val input = EditText(this).apply {
                        setSingleLine(true)
                        hint = "Literal filename substring"
                        filters = arrayOf(android.text.InputFilter.LengthFilter(RemoteReadBrowser.MAX_QUERY_CHARS))
                        setText(query)
                    }
                    AlertDialog.Builder(this).setTitle(if (nested) "Search nested folders" else "Search remote folder")
                        .setMessage(if (nested) "Search names up to 8 levels deep, skipping common generated folders. Long paths are omitted. No files are edited."
                            else "Search regular files and immediate subfolders by name. No files are edited.")
                        .setView(input).setNegativeButton("Cancel", null)
                        .setPositiveButton("Search") { _, _ ->
                            val term = input.text.toString().trim()
                            if (nested && term.isBlank()) {
                                Toast.makeText(this, "Enter a filename to search.", Toast.LENGTH_SHORT).show()
                            } else {
                                dialog.dismiss()
                                browseRemote(profile, segments, query = term, recursive = nested)
                            }
                        }.show()
                }
                val candidates = RemoteArtifactTransfer.candidates(segments, listing.entries)
                if (candidates.isNotEmpty()) option("Select files to retrieve…") {
                    dialog.dismiss()
                    selectArtifacts(profile, candidates)
                }
                if (!recursive && query.isEmpty()) option("Create folder…") {
                    dialog.dismiss()
                    organizeRemote(profile, segments)
                }
                if (!recursive && query.isEmpty()) option("Create text file…") {
                    dialog.dismiss()
                    createRemoteText(profile, segments)
                }
                option("Search this folder") { search(false) }
                option("Search nested folders") { search(true) }
                if (query.isNotEmpty()) option("Clear search") {
                    dialog.dismiss(); browseRemote(profile, segments)
                }
                if (page > 0) option("Previous page") {
                    dialog.dismiss(); browseRemote(profile, segments, query = query, page = page - 1, recursive = recursive)
                }
                if (listing.truncated && page + 1 < RemoteReadBrowser.MAX_PAGES) option("Next page") {
                    dialog.dismiss(); browseRemote(profile, segments, query = query, page = page + 1, recursive = recursive)
                }
                option("Refresh page") {
                    dialog.dismiss(); browseRemote(profile, segments, query = query, page = page, recursive = recursive)
                }
                if (segments.isNotEmpty()) option("Parent folder") {
                    dialog.dismiss(); browseRemote(profile, segments.dropLast(1))
                }
                if (!recursive && query.isEmpty()) {
                    val tasks = RemoteReadBrowser.suggestedTasks(listing.entries)
                    val folder = runCatching { RemoteReadBrowser.taskFolder(profile, segments) }.getOrNull()
                    if (tasks.isNotEmpty() && folder != null) option("Suggested tasks") {
                        dialog.dismiss()
                        showRemoteTaskSuggestions(folder, tasks)
                    }
                }
                AlertDialog.Builder(this).setTitle("Remote browser")
                    .setItems(options.map { it.first }.toTypedArray()) { _, index -> options.getOrNull(index)?.second?.invoke() }
                    .setNegativeButton("Back", null).show()
            }
        }
        dialog.show()
    }

    private fun showRemotePreviewSearch(preview: RemoteReadBrowser.Preview) {
        if (isFinishing || isDestroyed) return
        val input = EditText(this).apply {
            hint = "Find text"
            setSingleLine()
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Find in preview")
            .setMessage("Literal, case-sensitive search in the already loaded preview. This does not read or change the remote file.")
            .setView(input)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Find", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val query = input.text.toString()
                RemoteReadBrowser.previewSearchQueryError(query)?.let { message ->
                    Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                val result = RemoteReadBrowser.searchPreview(preview, query).getOrElse {
                    Toast.makeText(this, it.message ?: "Preview search failed.", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                if (isFinishing || isDestroyed) return@setOnClickListener
                dialog.dismiss()
                showRemotePreviewSearchResults(preview, result)
            }
        }
        dialog.show()
    }

    private fun showRemotePreviewSearchResults(
        preview: RemoteReadBrowser.Preview,
        result: RemoteReadBrowser.PreviewSearchResult,
    ) {
        if (isFinishing || isDestroyed) return
        val summaryText = RemoteReadBrowser.formatPreviewSearchResult(result)
        if (!RemoteReadBrowser.previewSearchResultHasJumpTargets(result)) {
            val viewer = TextView(this).apply {
                text = summaryText
                typeface = android.graphics.Typeface.MONOSPACE
                textSize = 12f
                setTextIsSelectable(true)
                setPadding(dp(10), dp(10), dp(10), dp(10))
            }
            AlertDialog.Builder(this)
                .setTitle("Preview search")
                .setView(ScrollView(this).apply { addView(viewer) })
                .setPositiveButton("Close", null)
                .show()
            return
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(4), dp(12), dp(4))
        }
        val summary = TextView(this).apply {
            text = summaryText
            typeface = android.graphics.Typeface.MONOSPACE
            textSize = 12f
            setTextIsSelectable(true)
        }
        val list = android.widget.ListView(this)
        val options = result.matches.map { RemoteReadBrowser.formatPreviewSearchMatchOption(it) }
        list.adapter = android.widget.ArrayAdapter(this, android.R.layout.simple_list_item_1, options)
        panel.addView(summary)
        panel.addView(list, LinearLayout.LayoutParams(-1,
            minOf(dp(400), (resources.displayMetrics.heightPixels * 0.45f).toInt()).coerceAtLeast(dp(96))))
        val dialog = AlertDialog.Builder(this)
            .setTitle("Preview search")
            .setMessage("Tap a match, or use Next and Previous, to open that line in the preview.")
            .setView(panel)
            .setNegativeButton("Close", null)
            .create()
        dialog.setOnShowListener {
            if (!RemoteReadBrowser.previewSearchResultHasNavigationTargets(result)) return@setOnShowListener
            dialog.setButton(AlertDialog.BUTTON_NEUTRAL, "Previous") { _, _ ->
                navigatePreviewSearchMatch(preview, result, null, RemoteReadBrowser.PreviewSearchNavigationDirection.PREVIOUS)
                dialog.dismiss()
            }
            dialog.setButton(AlertDialog.BUTTON_POSITIVE, "Next") { _, _ ->
                navigatePreviewSearchMatch(preview, result, null, RemoteReadBrowser.PreviewSearchNavigationDirection.NEXT)
                dialog.dismiss()
            }
        }
        list.setOnItemClickListener { _, _, index, _ ->
            if (isFinishing || isDestroyed) return@setOnItemClickListener
            if (openPreviewSearchListedMatch(preview, result, index)) dialog.dismiss()
        }
        dialog.show()
    }

    private fun navigatePreviewSearchMatch(
        preview: RemoteReadBrowser.Preview,
        searchResult: RemoteReadBrowser.PreviewSearchResult,
        listedMatchIndex: Int?,
        direction: RemoteReadBrowser.PreviewSearchNavigationDirection,
    ) {
        if (isFinishing || isDestroyed) return
        val nextIndex = RemoteReadBrowser.resolvePreviewSearchMatchIndex(
            searchResult.matches.size,
            listedMatchIndex,
            direction,
        ) ?: run {
            Toast.makeText(this, "That search match is no longer listed.", Toast.LENGTH_LONG).show()
            return
        }
        openPreviewSearchListedMatch(preview, searchResult, nextIndex)
    }

    private fun openPreviewSearchListedMatch(
        preview: RemoteReadBrowser.Preview,
        searchResult: RemoteReadBrowser.PreviewSearchResult,
        matchIndex: Int,
    ): Boolean {
        if (isFinishing || isDestroyed) return false
        val match = searchResult.matches.getOrNull(matchIndex) ?: return false
        RemoteReadBrowser.previewSearchMatchJumpError(preview, match)?.let { message ->
            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
            return false
        }
        val jump = RemoteReadBrowser.jumpToPreviewLineFromSearchMatch(preview, match).getOrElse {
            Toast.makeText(this, it.message ?: "Line jump failed.", Toast.LENGTH_LONG).show()
            return false
        }
        if (isFinishing || isDestroyed) return false
        showRemotePreviewLineJumpFromSearch(preview, searchResult, matchIndex, jump)
        return true
    }

    private fun showRemotePreviewLineJump(preview: RemoteReadBrowser.Preview) {
        if (isFinishing || isDestroyed) return
        val input = EditText(this).apply {
            hint = "Line number"
            setSingleLine()
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Go to line in preview")
            .setMessage("Jump to one 1-based line in the already loaded preview. This does not read or change the remote file.")
            .setView(input)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Go", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val lineInput = input.text.toString()
                RemoteReadBrowser.previewLineJumpInputError(lineInput, preview)?.let { message ->
                    Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                val result = RemoteReadBrowser.jumpToPreviewLine(preview, lineInput).getOrElse {
                    Toast.makeText(this, it.message ?: "Line jump failed.", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                if (isFinishing || isDestroyed) return@setOnClickListener
                dialog.dismiss()
                showRemotePreviewLineJumpResult(result)
            }
        }
        dialog.show()
    }

    private fun showRemotePreviewLineJumpResult(result: RemoteReadBrowser.PreviewLineJumpResult) {
        showRemotePreviewLineJumpFromSearch(null, null, -1, result)
    }

    private fun showRemotePreviewLineJumpFromSearch(
        preview: RemoteReadBrowser.Preview?,
        searchResult: RemoteReadBrowser.PreviewSearchResult?,
        listedMatchIndex: Int,
        result: RemoteReadBrowser.PreviewLineJumpResult,
    ) {
        if (isFinishing || isDestroyed) return
        val viewer = TextView(this).apply {
            text = buildString {
                append(RemoteReadBrowser.formatPreviewLineJumpResult(result))
                if (preview != null && searchResult != null) {
                    RemoteReadBrowser.previewSearchNavigationScopeNotice(searchResult)?.let {
                        append("\n\n").append(it)
                    }
                }
            }
            typeface = android.graphics.Typeface.MONOSPACE
            textSize = 12f
            setTextIsSelectable(true)
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Preview line")
            .setView(ScrollView(this).apply { addView(viewer) })
            .setNegativeButton("Close", null)
            .create()
        val fromSearch = preview != null && searchResult != null &&
            RemoteReadBrowser.previewSearchResultHasNavigationTargets(searchResult) &&
            listedMatchIndex in searchResult.matches.indices
        dialog.setOnShowListener {
            if (!fromSearch) return@setOnShowListener
            dialog.setButton(AlertDialog.BUTTON_NEUTRAL, "Previous") { _, _ ->
                dialog.dismiss()
                navigatePreviewSearchMatch(
                    preview!!,
                    searchResult!!,
                    listedMatchIndex,
                    RemoteReadBrowser.PreviewSearchNavigationDirection.PREVIOUS,
                )
            }
            dialog.setButton(AlertDialog.BUTTON_POSITIVE, "Next") { _, _ ->
                dialog.dismiss()
                navigatePreviewSearchMatch(
                    preview!!,
                    searchResult!!,
                    listedMatchIndex,
                    RemoteReadBrowser.PreviewSearchNavigationDirection.NEXT,
                )
            }
        }
        dialog.show()
    }

    private fun editRemoteText(
        profile: RemoteSshProfile,
        segments: List<String>,
        preview: RemoteReadBrowser.Preview,
        draft: String? = null,
    ) {
        val editor = EditText(this).apply {
            setText(draft ?: preview.text)
            typeface = android.graphics.Typeface.MONOSPACE
            textSize = 12f
            gravity = Gravity.TOP or Gravity.START
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            minLines = 8
            maxLines = 18
            filters = arrayOf(android.text.InputFilter.LengthFilter(RemoteTextEdit.MAX_BYTES))
            setHorizontallyScrolling(true)
        }
        val dialog = AlertDialog.Builder(this).setTitle("Edit · ${segments.last()}")
            .setMessage("Existing UTF-8 files only, up to 16,000 bytes. Don't edit credentials here.")
            .setView(editor).setNegativeButton("Cancel", null).setPositiveButton("Review", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val replacement = editor.text.toString()
                val command = runCatching { RemoteTextEdit.command(profile, segments, preview, replacement) }.getOrElse {
                    Toast.makeText(this, it.message ?: "Invalid edit.", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                dialog.dismiss()
                showRemoteReplacementReview(profile, segments, preview, replacement, command)
            }
        }
        dialog.show()
    }

    private fun showRemoteReplacementReview(
        profile: RemoteSshProfile,
        segments: List<String>,
        preview: RemoteReadBrowser.Preview,
        after: String,
        command: String,
    ) {
        val before = preview.text
        val editIdentity = RemoteEditPeerReview.identity(profile, segments, before, after)
        if (editIdentity == null) {
            Toast.makeText(this, "Invalid replacement review.", Toast.LENGTH_LONG).show()
            return
        }
        val receipt = readRemoteEditPeerReview(editIdentity)
        val reviewNote = receipt?.let {
            "${it.outcome.label} · ${it.reviewer.kind} session #${it.reviewer.id} · ${it.transport.label} (advisory; does not save or prove reviewer origin)"
        } ?: "No peer review recorded"
        val comparison = RemoteEditLineReview.compare(before, after)
        val header = "Host: ${profile.displayName}\nPath: ${editIdentity.remotePath}\n" +
            "Original SHA-256: ${editIdentity.beforeDigest}\nReplacement SHA-256: ${editIdentity.afterDigest}\n" +
            "$reviewNote\n\n"
        val report = TextView(this).apply {
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            text = header + "${comparison.removed} removed · ${comparison.added} added\n" + comparison.text
        }
        val reviewBody = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(CheckBox(this@EnvironmentWorkbenchActivity).apply {
                text = "Show complete before and after"
                setOnCheckedChangeListener { _, checked ->
                    report.text = if (checked) header + "BEFORE\n$before\n\nAFTER\n$after"
                    else header + "${comparison.removed} removed · ${comparison.added} added\n" + comparison.text
                }
            })
            addView(report)
        }
        AlertDialog.Builder(this).setTitle("Review remote replacement")
            .setMessage("Requires Python 3 on the SSH host. The original digest and file identity are checked again before atomic replacement. Avoid concurrent edits; saving replaces the entire file. Peer review is advisory and does not save the remote file.")
            .setView(ScrollView(this).apply { addView(reviewBody) })
            .setNegativeButton("Back") { _, _ -> editRemoteText(profile, segments, preview, after) }
            .setNeutralButton("Peer review") { _, _ ->
                if (receipt == null) requestRemoteEditPeerReview(profile, segments, preview, after, command)
                else showRemoteEditReviewOutcome(profile, segments, preview, after, command, receipt)
            }
            .setPositiveButton("Save remote file") { _, _ -> saveRemoteText(profile, segments, command, editIdentity.afterDigest) }
            .show()
    }

    private fun reviewAgent(session: TerminalSession) =
        RepairPeerReview.Agent(session.id, session.startedAtMs, session.kind.label)

    private fun diagnosisAgentSessions(): List<TerminalSession> =
        terminalService?.sessions.orEmpty()
            .filter { it.kind != SessionKind.SHELL && it.isRunning && !it.userClosed }
            .sortedByDescending { it.lastOutputAtMs }

    private fun requestRemoteEditPeerReview(
        profile: RemoteSshProfile,
        segments: List<String>,
        preview: RemoteReadBrowser.Preview,
        after: String,
        command: String,
    ) {
        val before = preview.text
        val editIdentity = RemoteEditPeerReview.identity(profile, segments, before, after) ?: return
        val prompt = RemoteEditPeerReview.prompt(before, after, editIdentity)
        if (prompt == null) {
            AlertDialog.Builder(this).setTitle("Peer handoff unavailable")
                .setMessage("The before or after text may contain credential-like content, unsupported characters, or excessive encoded length. Review manually; nothing was sent.")
                .setPositiveButton("Back") { _, _ -> showRemoteReplacementReview(profile, segments, preview, after, command) }.show()
            return
        }
        val agents = diagnosisAgentSessions()
        if (agents.size < 2) {
            AlertDialog.Builder(this).setTitle("Two running agents required")
                .setMessage("Start a separate agent session and return to the reviewed replacement. ClydeVibe will not label a self-review as independent.")
                .setPositiveButton("Back") { _, _ -> showRemoteReplacementReview(profile, segments, preview, after, command) }.show()
            return
        }
        fun labelAgent(agent: TerminalSession) = "${agent.kind.label} #${agent.id} · ${agent.displayTitle}"
        AlertDialog.Builder(this).setTitle("Select the agent context for this edit")
            .setItems(agents.map(::labelAgent).toTypedArray()) { _, index ->
                val author = agents.getOrNull(index) ?: return@setItems
                val reviewers = diagnosisAgentSessions().filter { RepairPeerReview.distinct(reviewAgent(author), reviewAgent(it)) }
                    .sortedBy { it.kind == author.kind }
                if (reviewers.isEmpty()) {
                    showRemoteReplacementReview(profile, segments, preview, after, command)
                    return@setItems
                }
                AlertDialog.Builder(this).setTitle("Select a separate reviewer")
                    .setItems(reviewers.map(::labelAgent).toTypedArray()) { _, which ->
                        val reviewer = reviewers.getOrNull(which) ?: return@setItems
                        val promptView = TextView(this).apply {
                            text = prompt
                            textSize = 12f
                            typeface = Typeface.MONOSPACE
                            setTextIsSelectable(true)
                            setPadding(dp(12), dp(10), dp(12), dp(10))
                        }
                        AlertDialog.Builder(this).setTitle("Review handoff · ${labelAgent(reviewer)}")
                            .setMessage("The before and after text are included as single-line escaped strings. Review before inserting into an empty agent prompt. No Enter is sent, nothing is saved on the host, and no agent output is read. The review is advisory and does not prove reviewer origin.")
                            .setView(ScrollView(this).apply { addView(promptView, ViewGroup.LayoutParams(-1, -2)) })
                            .setNegativeButton("Cancel") { _, _ -> showRemoteReplacementReview(profile, segments, preview, after, command) }
                            .setPositiveButton("Insert for review") { _, _ ->
                                val stillRunning = terminalService?.sessions?.any { it === reviewer && it.isRunning && !it.userClosed } == true
                                val authorRunning = terminalService?.sessions?.any { it === author && it.isRunning && !it.userClosed } == true
                                if (!stillRunning || !authorRunning ||
                                    !RepairPeerReview.distinct(reviewAgent(author), reviewAgent(reviewer))) {
                                    Toast.makeText(this, "Agent sessions changed; select them again.", Toast.LENGTH_LONG).show()
                                    return@setPositiveButton
                                }
                                val requested = RemoteEditPeerReview.Receipt(
                                    editIdentity, reviewAgent(author), reviewAgent(reviewer),
                                    System.currentTimeMillis(), RepairPeerReview.Outcome.REQUESTED, RepairPeerReview.Transport.QUEUED,
                                )
                                if (!writeRemoteEditPeerReview(requested)) {
                                    Toast.makeText(this, "Review receipt could not be saved. Nothing was sent.", Toast.LENGTH_LONG).show()
                                    return@setPositiveButton
                                }
                                terminalService?.setActiveSession(reviewer)
                                reviewer.pasteWithTransportReceipt(prompt) { success ->
                                    RemoteEditPeerReview.updateTransport(readRemoteEditPeerReview(editIdentity), requested, success)?.let { updated ->
                                        if (!writeRemoteEditPeerReview(updated)) {
                                            if (!isDestroyed && !isFinishing) Toast.makeText(
                                                this, "PTY delivery was observed, but the review receipt could not be saved.", Toast.LENGTH_LONG,
                                            ).show()
                                            return@let
                                        }
                                        if (!isDestroyed && !isFinishing) Toast.makeText(
                                            this,
                                            if (success) "Local PTY write confirmed. Check the prompt and press Enter yourself. Saving still requires your explicit confirmation."
                                            else "PTY delivery is unconfirmed. Check the agent prompt before retrying.",
                                            Toast.LENGTH_LONG,
                                        ).show()
                                    }
                                }
                                startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
                                Toast.makeText(this, "Advisory review prompt queued; it does not save the remote file.", Toast.LENGTH_LONG).show()
                                showRemoteReplacementReview(profile, segments, preview, after, command)
                            }.show()
                    }.setNegativeButton("Cancel") { _, _ -> showRemoteReplacementReview(profile, segments, preview, after, command) }.show()
            }.setNegativeButton("Cancel") { _, _ -> showRemoteReplacementReview(profile, segments, preview, after, command) }.show()
    }

    private fun showRemoteEditReviewOutcome(
        profile: RemoteSshProfile,
        segments: List<String>,
        preview: RemoteReadBrowser.Preview,
        after: String,
        command: String,
        receipt: RemoteEditPeerReview.Receipt,
    ) {
        val outcomes = listOf(RepairPeerReview.Outcome.APPROVED, RepairPeerReview.Outcome.CHANGES, RepairPeerReview.Outcome.INCONCLUSIVE)
        val actions = outcomes.map { it.label } + listOf("Request new peer review")
        AlertDialog.Builder(this).setTitle("Record personally reviewed outcome (advisory)")
            .setMessage("This records what you observed. It does not save the remote file, prove reviewer origin, or replace your save confirmation.")
            .setItems(actions.toTypedArray()) { _, index ->
                when {
                    index < outcomes.size -> {
                        val updated = RemoteEditPeerReview.updateOutcome(readRemoteEditPeerReview(receipt.identity), receipt, outcomes[index])
                        if (updated == null || !writeRemoteEditPeerReview(updated)) {
                            Toast.makeText(this, "Review request changed or the outcome could not be saved.", Toast.LENGTH_LONG).show()
                        }
                    }
                    else -> requestRemoteEditPeerReview(profile, segments, preview, after, command)
                }
                showRemoteReplacementReview(profile, segments, preview, after, command)
            }.setNegativeButton("Back") { _, _ -> showRemoteReplacementReview(profile, segments, preview, after, command) }.show()
    }

    private fun readRemoteEditPeerReview(identity: RemoteEditPeerReview.Identity): RemoteEditPeerReview.Receipt? = runCatching {
        val projectPath = runCatching { projectRoot.canonicalPath }.getOrNull() ?: return@runCatching null
        val item = JSONObject(getSharedPreferences("remote_edit_peer_review", MODE_PRIVATE)
            .getString(RemoteEditPeerReview.receiptKey(projectPath, identity), null) ?: return@runCatching null)
        val remoteRoot = item.optString("remoteRoot")
        val array = item.optJSONArray("segments") ?: return@runCatching null
        val segments = ArrayList<String>(array.length())
        for (i in 0 until array.length()) {
            val part = array.optString(i)
            if (part.isBlank()) return@runCatching null
            segments.add(part)
        }
        if (segments.isEmpty()) return@runCatching null
        val stored = RemoteEditPeerReview.Identity(
            remoteRoot, segments,
            item.optString("beforeDigest"), item.optString("afterDigest"), item.optString("profileBinding"),
        )
        if (!RemoteEditPeerReview.sameIdentity(stored, identity) ||
            !stored.beforeDigest.matches(Regex("[0-9a-f]{64}")) ||
            !stored.afterDigest.matches(Regex("[0-9a-f]{64}"))) return@runCatching null
        fun agent(prefix: String) = RepairPeerReview.Agent(item.getInt(prefix + "Id"), item.getLong(prefix + "Start"), item.getString(prefix + "Kind"))
        val author = agent("author")
        val reviewer = agent("reviewer")
        if (!RepairPeerReview.distinct(author, reviewer)) return@runCatching null
        val requestedAt = item.getLong("requestedAt")
        if (requestedAt <= 0L) return@runCatching null
        val outcome = runCatching { RepairPeerReview.Outcome.valueOf(item.getString("outcome")) }.getOrNull()
            ?: return@runCatching null
        val transport = runCatching { RepairPeerReview.Transport.valueOf(item.optString("transport")) }
            .getOrDefault(RepairPeerReview.Transport.LEGACY)
        RemoteEditPeerReview.Receipt(stored, author, reviewer, requestedAt, outcome, transport)
    }.getOrNull()

    private fun writeRemoteEditPeerReview(receipt: RemoteEditPeerReview.Receipt): Boolean {
        val projectPath = runCatching { projectRoot.canonicalPath }.getOrNull() ?: return false
        val item = JSONObject().apply {
            put("remoteRoot", receipt.identity.remoteRoot)
            put("profileBinding", receipt.identity.profileBinding)
            put("segments", JSONArray(receipt.identity.segments))
            put("beforeDigest", receipt.identity.beforeDigest)
            put("afterDigest", receipt.identity.afterDigest)
            put("requestedAt", receipt.requestedAt)
            put("outcome", receipt.outcome.name)
            put("transport", receipt.transport.name)
            put("authorId", receipt.author.id)
            put("authorStart", receipt.author.startedAt)
            put("authorKind", receipt.author.kind)
            put("reviewerId", receipt.reviewer.id)
            put("reviewerStart", receipt.reviewer.startedAt)
            put("reviewerKind", receipt.reviewer.kind)
        }
        return getSharedPreferences("remote_edit_peer_review", MODE_PRIVATE)
            .edit().putString(RemoteEditPeerReview.receiptKey(projectPath, receipt.identity), item.toString()).commit()
    }

    private fun compareLocalRemoteText(segments: List<String>, preview: RemoteReadBrowser.Preview) {
        val root = projectRoot
        val progress = AlertDialog.Builder(this).setTitle("Comparing local counterpart")
            .setMessage("Reading the bounded local file. No remote connection or write is made.")
            .setNegativeButton("Cancel", null).show()
        Thread {
            val result = runCatching { RemoteLocalTextComparison.compare(root, segments, preview) }
            runOnUiThread {
                if (isFinishing || isDestroyed || !progress.isShowing) return@runOnUiThread
                progress.dismiss()
                if (root != projectRoot || !RemoteArtifactTransfer.projectCurrent(root)) return@runOnUiThread
                result.fold(onSuccess = { comparison ->
                    val header = "Path: ${segments.joinToString("/")}\nLocal SHA-256: ${comparison.localDigest}\n" +
                        "Loaded remote preview SHA-256: ${comparison.remoteDigest}\n\n"
                    val report = TextView(this).apply {
                        text = header + if (comparison.localDigest == comparison.remoteDigest) "Observed bytes match."
                            else "${comparison.lines.removed} local lines removed · ${comparison.lines.added} remote lines added\n" + comparison.lines.text
                        textSize = 12f
                        typeface = Typeface.MONOSPACE
                        setTextIsSelectable(true)
                    }
                    val body = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        addView(CheckBox(this@EnvironmentWorkbenchActivity).apply {
                            text = "Show full local and remote text"
                            setOnCheckedChangeListener { _, checked ->
                                report.text = header + if (checked) "LOCAL\n${comparison.local}\n\nREMOTE PREVIEW\n${comparison.remote}"
                                    else if (comparison.localDigest == comparison.remoteDigest) "Observed bytes match."
                                    else "${comparison.lines.removed} local lines removed · ${comparison.lines.added} remote lines added\n" + comparison.lines.text
                            }
                        })
                        addView(report)
                    }
                    AlertDialog.Builder(this).setTitle("Local ↔ remote text comparison")
                        .setMessage("Read-only, point-in-time local observation against the already loaded remote preview. This does not recheck the server or synchronize files.")
                        .setView(ScrollView(this).apply { addView(body) }).setPositiveButton("Close", null).show()
                }, onFailure = {
                    Toast.makeText(this, "Local counterpart is missing, changed, redirected, or not bounded UTF-8 text.", Toast.LENGTH_LONG).show()
                })
            }
        }.start()
    }

    private fun organizeRemote(profile: RemoteSshProfile, directory: List<String>,
                               source: List<String>? = null, preview: RemoteReadBrowser.Preview? = null) {
        if (remoteOrganizationActive) {
            Toast.makeText(this, "A remote file change is still being checked. Wait for its result before starting another.", Toast.LENGTH_LONG).show()
            return
        }
        val rename = source != null
        val input = EditText(this).apply {
            hint = if (rename) "New filename" else "New folder name"
            isSingleLine = true
            filters = arrayOf(android.text.InputFilter.LengthFilter(128))
            isSaveEnabled = false
            if (source != null) setText(source.last())
        }
        AlertDialog.Builder(this).setTitle(if (rename) "Rename remote file" else "Create remote folder")
            .setView(input).setNegativeButton("Cancel", null).setPositiveButton("Review") { _, _ ->
                val name = input.text.toString()
                val command = runCatching { RemoteFileOrganization.command(profile, directory, name, source, preview) }.getOrNull()
                if (command == null) {
                    Toast.makeText(this, "Invalid or unsupported destination.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                AlertDialog.Builder(this).setTitle("Confirm remote change")
                    .setMessage("Host: ${profile.displayName}\n" +
                        (source?.let { "From: ${profile.remotePath}/${it.joinToString("/")}\nSHA-256: ${RemoteTextEdit.digest(preview!!.text)}\n" } ?: "") +
                        "Destination: ${profile.remotePath}/${(directory + name).joinToString("/")}\n\n" +
                        "Existing destinations are protected. Linux/Python support is required. A lost connection leaves the outcome uncertain.")
                    .setNegativeButton("Cancel", null).setPositiveButton(if (rename) "Rename" else "Create") { _, _ ->
                        if (readRemoteProfile() != profile || !RemoteArtifactTransfer.projectCurrent(projectRoot)) {
                            Toast.makeText(this, "Project or SSH profile changed. Review again.", Toast.LENGTH_LONG).show()
                            return@setPositiveButton
                        }
                        val progress = AlertDialog.Builder(this).setTitle("Organizing remote files")
                            .setMessage("Applying the reviewed remote change. Keep this screen open until the result is reported; if the connection is lost, inspect the folder before retrying.")
                            .setCancelable(false).show()
                        val output = StringBuilder()
                        var overflow = false
                        remoteOrganizationActive = true
                        organizationRunner.run(command, object : ProjectCommandRunner.Listener {
                            override fun onOutput(text: String) {
                                if (output.length + text.length > 4096) overflow = true
                                else if (!overflow) output.append(text)
                            }
                            override fun onFinished(exitCode: Int?, error: String?) {
                                remoteOrganizationActive = false
                                if (isFinishing || isDestroyed) {
                                    Toast.makeText(this@EnvironmentWorkbenchActivity,
                                        "Remote file change outcome is uncertain. Inspect the remote folder before retrying.",
                                        Toast.LENGTH_LONG).show()
                                    return
                                }
                                progress.dismiss()
                                val confirmed = !overflow && exitCode == 0 && error == null &&
                                    RemoteFileOrganization.confirmed(output.toString(), rename)
                                AlertDialog.Builder(this@EnvironmentWorkbenchActivity)
                                    .setTitle(if (confirmed) "Remote change confirmed" else "Remote change not confirmed")
                                    .setMessage(if (confirmed) "Refresh the folder to inspect the result." else
                                        "The remote change may have completed. Inspect the folder before retrying. No automatic retry was made.")
                                    .setNegativeButton("Close", null)
                                    .setPositiveButton("Refresh folder") { _, _ -> browseRemote(profile, directory) }.show()
                            }
                        })
                    }.show()
            }.show()
    }

    private fun createRemoteText(profile: RemoteSshProfile, directory: List<String>) {
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val name = EditText(this).apply {
            hint = "New filename"
            isSingleLine = true
            filters = arrayOf(android.text.InputFilter.LengthFilter(128))
        }
        val content = EditText(this).apply {
            hint = "UTF-8 text (up to 16,000 bytes)"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 8
            maxLines = 16
            typeface = Typeface.MONOSPACE
            filters = arrayOf(android.text.InputFilter.LengthFilter(RemoteTextEdit.MAX_BYTES))
        }
        body.addView(name); body.addView(content)
        val dialog = AlertDialog.Builder(this).setTitle("Create remote text file")
            .setMessage("Creates only a new non-sensitive regular file, never overwrites an existing path. Requires an existing trusted SSH host and Python 3.")
            .setView(ScrollView(this).apply { addView(body) })
            .setNegativeButton("Cancel", null).setPositiveButton("Review", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val segments = directory + name.text.toString()
                val text = content.text.toString()
                val reviewed = runCatching { RemoteTextEdit.createCommand(profile, segments, text) to RemoteTextEdit.digest(text) }
                    .getOrElse {
                        Toast.makeText(this, it.message ?: "Invalid file.", Toast.LENGTH_LONG).show()
                        return@setOnClickListener
                    }
                dialog.dismiss()
                val report = TextView(this).apply {
                    this.text = "Host: ${profile.displayName}\nPath: ${profile.remotePath.trimEnd('/')}/${segments.joinToString("/")}\nSHA-256: ${reviewed.second}\n\n$text"
                    typeface = Typeface.MONOSPACE
                    setTextIsSelectable(true)
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                }
                AlertDialog.Builder(this).setTitle("Review new remote file")
                    .setMessage("The complete reviewed text will be published only if the destination does not exist. It will not be executed.")
                    .setView(ScrollView(this).apply { addView(report) })
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Create file") { _, _ -> saveRemoteText(profile, segments, reviewed.first, reviewed.second, creating = true) }.show()
            }
        }
        dialog.show()
    }

    private fun saveRemoteText(profile: RemoteSshProfile, segments: List<String>, command: String, expected: String, creating: Boolean = false) {
        if (readRemoteProfile() != profile || !RemoteArtifactTransfer.projectCurrent(projectRoot)) {
            Toast.makeText(this, "Project or SSH profile changed. Review the replacement again.", Toast.LENGTH_LONG).show()
            return
        }
        val progress = AlertDialog.Builder(this).setTitle(if (creating) "Creating remote file" else "Saving remote file")
            .setMessage(if (creating) "Publishing new reviewed text without overwriting any existing path…" else
                "Rechecking the reviewed file and saving through the trusted SSH connection…")
            .setCancelable(false).show()
        val result = StringBuilder()
        var overflow = false
        browseRunner.run(command, object : ProjectCommandRunner.Listener {
            override fun onOutput(text: String) {
                if (result.length + text.length > 4096) overflow = true
                if (result.length < 4096) result.append(text.take(4096 - result.length))
            }
            override fun onFinished(exitCode: Int?, error: String?) {
                if (isFinishing || isDestroyed) return
                progress.dismiss()
                val saved = !overflow && exitCode == 0 && error == null &&
                    (if (creating) RemoteTextEdit.confirmedCreation(result.toString(), expected) else RemoteTextEdit.confirmed(result.toString(), expected))
                AlertDialog.Builder(this@EnvironmentWorkbenchActivity)
                    .setTitle(if (saved) if (creating) "Remote file created" else "Remote file saved" else "Remote write not confirmed")
                    .setMessage(if (saved) "The host confirmed the reviewed digest. Reopen the file to review."
                        else "The file may have changed, the host may not support editing, or the connection may have failed. Reopen and verify the remote contents before retrying. No automatic retry was made.")
                    .setPositiveButton("Reopen file") { _, _ -> browseRemote(profile, segments, file = true) }
                    .setNegativeButton("Close", null).show()
            }
        })
    }

    private fun selectArtifacts(profile: RemoteSshProfile, paths: List<List<String>>) {
        val checked = BooleanArray(paths.size)
        val picker = AlertDialog.Builder(this).setTitle("Select up to ${RemoteArtifactTransfer.MAX_SELECTION} files")
            .setMultiChoiceItems(paths.map { it.joinToString("/") }.toTypedArray(), checked) { _, i, value ->
                checked[i] = value
            }.setNegativeButton("Cancel", null).setPositiveButton("Review", null).create()
        picker.setOnShowListener {
            picker.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val queue = RemoteArtifactTransfer.selection(paths, checked.indices.filter { checked[it] })
                if (queue == null) {
                    Toast.makeText(this, "Select 1–${RemoteArtifactTransfer.MAX_SELECTION} files.", Toast.LENGTH_SHORT).show()
                } else {
                    picker.dismiss()
                    promptRemoteArtifactRetrieval(profile, queue.first(), queue.drop(1))
                }
            }
        }
        picker.show()
    }

    private fun promptRemoteArtifactRetrieval(profile: RemoteSshProfile, segments: List<String>,
                                              remainingFiles: List<List<String>> = emptyList()) {
        if (!RemoteArtifactTransfer.eligible(segments)) {
            Toast.makeText(this, "That remote file is not eligible for retrieval.", Toast.LENGTH_LONG).show()
            return
        }
        val reviewedSegments = segments.toList()
        val reviewedRoot = projectRoot.absoluteFile
        if (!RemoteArtifactTransfer.projectCurrent(reviewedRoot) || readRemoteProfile() != profile) {
            Toast.makeText(this, "Local project or SSH profile changed. Reopen the remote browser.", Toast.LENGTH_LONG).show()
            return
        }
        val command = runCatching { RemoteArtifactTransfer.previewCommand(profile, reviewedSegments) }.getOrElse {
            Toast.makeText(this, it.message ?: "Invalid remote file.", Toast.LENGTH_LONG).show()
            return
        }
        val progress = AlertDialog.Builder(this).setTitle("Inspecting remote artifact")
            .setMessage("Checking its size and SHA-256 on the trusted SSH host. No local file is written.")
            .setCancelable(false).setNegativeButton("Stop") { _, _ -> browseRunner.stop() }.show()
        val captured = StringBuilder()
        var overflow = false
        browseRunner.run(command, object : ProjectCommandRunner.Listener {
            override fun onOutput(text: String) {
                val remaining = RemoteArtifactTransfer.MAX_PREVIEW_CHARS - captured.length
                if (text.length > remaining) overflow = true
                if (remaining > 0) captured.append(text.take(remaining))
            }
            override fun onFinished(exitCode: Int?, error: String?) {
                if (isFinishing || isDestroyed) return
                progress.dismiss()
                val preview = if (!overflow && exitCode == 0 && error == null)
                    RemoteArtifactTransfer.parsePreview(captured.toString()).getOrNull() else null
                if (preview == null) {
                    AlertDialog.Builder(this@EnvironmentWorkbenchActivity).setTitle("Artifact inspection unavailable")
                        .setMessage("The host did not return valid bounded size and digest evidence. No local file was written.")
                        .setPositiveButton("Close", null).show()
                    return
                }
                reviewRemoteArtifact(profile, reviewedSegments, reviewedRoot, preview, android.os.SystemClock.elapsedRealtime(), remainingFiles)
            }
        })
    }

    private fun reviewRemoteArtifact(
        profile: RemoteSshProfile, segments: List<String>, reviewedRoot: File,
        preview: RemoteArtifactTransfer.Preview, reviewedAt: Long, remainingFiles: List<List<String>>,
    ) {
        val name = EditText(this).apply {
            setText(segments.last())
            setSingleLine(true)
            hint = "Local artifact file name"
            filters = arrayOf(android.text.InputFilter.LengthFilter(128))
        }
        val dialog = AlertDialog.Builder(this).setTitle("Retrieve remote file")
            .setMessage("Host: ${profile.displayName}\nRemote path: ${profile.remotePath.trimEnd('/')}/${segments.joinToString("/")}\n\n" +
                "Reviewed size: ${preview.size} bytes\nSHA-256: ${preview.sha256}\n\nSaves only bytes matching this reviewed identity into this project's .clydevibe/remote-artifacts folder. A successful save also writes a local advisory provenance record. Existing files are never overwritten; this does not establish authenticated build provenance or executable safety.")
            .setView(name).setNegativeButton("Cancel", null).setPositiveButton("Retrieve", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val requested = name.text.toString().trim()
                if (!RemoteArtifactTransfer.validName(requested)) {
                    name.error = "Enter a simple file name up to 128 characters (letters, digits, dots, underscores, hyphens)."
                } else if (!RemoteArtifactTransfer.projectCurrent(reviewedRoot) || readRemoteProfile() != profile ||
                    android.os.SystemClock.elapsedRealtime() - reviewedAt !in 0..RemoteArtifactTransfer.MAX_PREVIEW_AGE_MS) {
                    dialog.dismiss()
                    Toast.makeText(this, "Artifact review expired or project or SSH profile changed. Inspect again.", Toast.LENGTH_LONG).show()
                } else {
                    dialog.dismiss()
                    retrieveRemoteFile(profile, segments, requested, reviewedRoot, preview, remainingFiles)
                }
            }
        }
        dialog.show()
    }

    private fun retrieveRemoteFile(
        profile: RemoteSshProfile, segments: List<String>, requestedName: String, reviewedRoot: File,
        preview: RemoteArtifactTransfer.Preview, remainingFiles: List<List<String>>,
    ) {
        val command = runCatching { RemoteArtifactTransfer.command(profile, segments, preview) }.getOrElse {
            Toast.makeText(this, it.message ?: "Invalid remote file.", Toast.LENGTH_LONG).show()
            return
        }
        val progress = AlertDialog.Builder(this).setTitle("Retrieving remote file")
            .setMessage("Reading ${segments.last()} through the trusted SSH connection and verifying its digest…")
            .setCancelable(false).setNegativeButton("Stop") { _, _ -> browseRunner.stop() }.show()
        val captured = StringBuilder()
        var overflow = false
        browseRunner.run(command, object : ProjectCommandRunner.Listener {
            override fun onOutput(text: String) {
                if (captured.length + text.length > RemoteArtifactTransfer.MAX_OUTPUT_CHARS) overflow = true
                val remaining = RemoteArtifactTransfer.MAX_OUTPUT_CHARS - captured.length
                if (remaining > 0) captured.append(text.take(remaining))
            }
            override fun onFinished(exitCode: Int?, error: String?) {
                if (isFinishing || isDestroyed) return
                progress.dismiss()
                if (overflow || exitCode != 0 || error != null) {
                    // A partial response may contain arbitrary file bytes encoded as base64.
                    // Do not display or copy that payload into diagnostics.
                    val detail = if (overflow) "Remote response exceeded the retrieval limit."
                        else "Transfer did not complete (exit code: ${exitCode ?: "unavailable"})."
                    AlertDialog.Builder(this@EnvironmentWorkbenchActivity).setTitle("Remote retrieval unavailable")
                        .setMessage("The file may have changed since review, may be larger than 8 MiB, not a regular file, missing, or the host may lack Python 3. SSH needs existing trust and noninteractive authentication.\n\n$detail")
                        .setPositiveButton("Close", null).show()
                    return
                }
                Thread {
                    // Decode and hash potentially multi-megabyte payloads off the Android UI thread.
                    val transfer = RemoteArtifactTransfer.parse(captured.toString()).getOrElse { failure ->
                        runOnUiThread {
                            if (isFinishing || isDestroyed) return@runOnUiThread
                            AlertDialog.Builder(this@EnvironmentWorkbenchActivity).setTitle("Remote response rejected")
                                .setMessage(failure.message ?: "Remote transfer could not be verified.")
                                .setPositiveButton("Close", null).show()
                        }
                        return@Thread
                    }
                    val saved = if (transfer.sha256 != preview.sha256 || transfer.size != preview.size ||
                        !RemoteArtifactTransfer.projectCurrent(reviewedRoot))
                        Result.failure(IllegalStateException("Artifact or project changed after review. Inspect again."))
                    else RemoteArtifactTransfer.save(reviewedRoot, requestedName, transfer, RemoteArtifactTransfer.Provenance(
                        segments.joinToString("/"),
                        RemoteTaskRecipePolicy.projectBinding(reviewedRoot.canonicalPath),
                        RemoteTaskRecipePolicy.profileBinding(profile),
                        System.currentTimeMillis(),
                    ))
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        saved.fold(onSuccess = { file ->
                            val report = TextView(this@EnvironmentWorkbenchActivity).apply {
                                textSize = 12f
                                typeface = android.graphics.Typeface.MONOSPACE
                                setTextIsSelectable(true)
                                setPadding(dp(10), dp(10), dp(10), dp(10))
                                text = "Local path: ${file.relativeTo(projectRoot).invariantSeparatorsPath}\n" +
                                    "Source: ${profile.displayName}:${profile.remotePath.trimEnd('/')}/${segments.joinToString("/")}\n" +
                                    "Size: ${transfer.size} bytes\nSHA-256: ${transfer.sha256}\n\n" +
                                    "The saved file was written without overwriting and its local digest matches the remote digest. A local provenance record names the reviewed remote path, digest, project binding and SSH profile binding. That record is advisory and does not verify trust, authenticated build provenance or executable safety."
                            }
                            val receipt = AlertDialog.Builder(this@EnvironmentWorkbenchActivity).setTitle("Remote file retrieved")
                                .setView(ScrollView(this@EnvironmentWorkbenchActivity).apply { addView(report) })
                                .setNegativeButton("Close", null)
                            if (remainingFiles.isNotEmpty()) receipt.setPositiveButton("Review next (${remainingFiles.size})") { _, _ ->
                                if (RemoteArtifactTransfer.projectCurrent(reviewedRoot) && readRemoteProfile() == profile) {
                                    promptRemoteArtifactRetrieval(profile, remainingFiles.first(), remainingFiles.drop(1))
                                } else Toast.makeText(this@EnvironmentWorkbenchActivity, "Project or SSH profile changed. Selection stopped.", Toast.LENGTH_LONG).show()
                            }
                            receipt.show()
                        }, onFailure = { failure ->
                            AlertDialog.Builder(this@EnvironmentWorkbenchActivity).setTitle("Artifact not saved")
                                .setMessage(failure.message ?: "The artifact could not be saved.")
                                .setPositiveButton("Close", null).show()
                        })
                    }
                }.start()
            }
        })
    }

    private fun signedProofKey(root: File): String = RemoteTaskRecipePolicy.projectBinding(root.path)

    private fun readSignedProofs(root: File): List<SignedArtifactProofStore.Proof>? = runCatching {
        SignedArtifactProofStore.read(getSharedPreferences("remote_signed_artifact_proofs", MODE_PRIVATE)
            .getString(signedProofKey(root), null))
    }.getOrNull()

    private fun writeSignedProofs(root: File, proofs: List<SignedArtifactProofStore.Proof>): Boolean = runCatching {
        require(root == projectRoot && RemoteArtifactTransfer.projectCurrent(root))
        getSharedPreferences("remote_signed_artifact_proofs", MODE_PRIVATE).edit()
            .putString(signedProofKey(root), SignedArtifactProofStore.encode(proofs)).commit()
    }.getOrDefault(false)

    private fun showRetainedSignedProofs() {
        val root = projectRoot
        val proofs = readSignedProofs(root)
        if (proofs == null) {
            Toast.makeText(this, "Proof storage is invalid; it was not changed.", Toast.LENGTH_LONG).show()
            return
        }
        if (proofs.isEmpty()) {
            Toast.makeText(this, "No retained signed proofs.", Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(this).setTitle("Retained signed proofs (not current trust)")
            .setItems(proofs.map { "${it.localName} · ${it.buildReference}" }.toTypedArray()) { _, index ->
                val proof = proofs[index]
                AlertDialog.Builder(this).setTitle(proof.localName)
                    .setMessage("Signed path: ${proof.relativePath}\nBuild: ${proof.buildReference}\nPreviously observed size: ${proof.observedSize} bytes\nPreviously observed SHA-256: ${proof.observedSha256}\nPreviously supplied fingerprint: ${proof.observedFingerprint}\n\nReverify against the current local bytes and an independently trusted fingerprint. The stored fingerprint is not used automatically.")
                    .setNegativeButton("Back", null)
                    .setNeutralButton("Remove…") { _, _ ->
                        AlertDialog.Builder(this).setTitle("Remove retained proof?")
                            .setMessage("Only this local proof record is removed; the artifact is unchanged.")
                            .setNegativeButton("Cancel", null).setPositiveButton("Remove") { _, _ ->
                                val current = readSignedProofs(root)
                                if (current != null && current == proofs && writeSignedProofs(root, current.filterNot { it == proof }))
                                    Toast.makeText(this, "Proof removed.", Toast.LENGTH_SHORT).show()
                                else Toast.makeText(this, "Proof storage changed or could not be saved.", Toast.LENGTH_LONG).show()
                            }.show()
                    }
                    .setPositiveButton("Reverify") { _, _ ->
                        if (root == projectRoot && RemoteArtifactTransfer.projectCurrent(root) && readSignedProofs(root) == proofs)
                            showSignedArtifactVerification(proof)
                        else Toast.makeText(this, "Project or proof storage changed.", Toast.LENGTH_LONG).show()
                    }.show()
            }.setNegativeButton("Close", null).show()
    }

    private fun showSignedArtifactVerification(previous: SignedArtifactProofStore.Proof? = null) {
        val fields = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(6), dp(12), dp(6))
        }
        fun field(hint: String, max: Int, multiline: Boolean = false): EditText = EditText(this).apply {
            this.hint = hint
            isSingleLine = !multiline
            if (multiline) maxLines = 5
            filters = arrayOf(android.text.InputFilter.LengthFilter(max))
            isSaveEnabled = false
            fields.addView(this)
        }
        val name = field("Saved artifact filename", 128)
        val path = field("Signed remote-relative path", 1024)
        val build = field("Signed build reference", 256)
        val fingerprint = field("Trusted key SHA-256 (lowercase hex)", 64)
        val key = field("RSA public key (base64 DER SPKI)", 4096, true)
        val signature = field("Detached signature (base64)", 1024, true)
        previous?.let {
            name.setText(it.localName)
            path.setText(it.relativePath)
            build.setText(it.buildReference)
            key.setText(it.publicKey)
            signature.setText(it.signature)
            // The owner must supply the independently trusted fingerprint again.
        }
        val dialog = AlertDialog.Builder(this).setTitle("Verify signed artifact")
            .setMessage("Verify a builder's ClydeVibe-artifact-v1 statement using an independently trusted public-key fingerprint. The local file is read from this project's remote-artifacts folder. Nothing is executed or transferred. Use a fingerprint obtained separately from the artifact and signature.")
            .setView(ScrollView(this).apply { addView(fields) })
            .setNegativeButton("Cancel", null).setPositiveButton("Verify", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val local = name.text.toString().trim()
                val relative = path.text.toString().trim()
                val reference = build.text.toString().trim()
                val trusted = fingerprint.text.toString().trim()
                val publicKey = key.text.toString()
                val detached = signature.text.toString()
                val root = projectRoot
                dialog.dismiss()
                Thread {
                    val result = runCatching {
                        val observation = RemoteSignedArtifact.observe(root, local)
                        val statement = RemoteSignedArtifact.statement(observation, relative, reference)
                        val verified = RemoteSignedArtifact.verify(statement, publicKey, trusted, detached)
                        Triple(verified, statement.toString(Charsets.UTF_8), observation)
                    }
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        result.fold(onSuccess = { (verified, statement, observation) ->
                            val report = TextView(this).apply {
                                text = "Local file: $local\nSigner key SHA-256: $trusted\n\n$statement\n" +
                                    if (verified) "The supplied signature matches this observed file and statement under the independently supplied key fingerprint. This authenticates the signer's assertion, not how the build occurred or whether the artifact is safe."
                                    else "Signature does not match. Do not treat this artifact or statement as verified."
                                setTextIsSelectable(true)
                                typeface = Typeface.MONOSPACE
                                setPadding(dp(12), dp(10), dp(12), dp(10))
                            }
                            val resultDialog = AlertDialog.Builder(this).setTitle(if (verified) "Signature verified" else "Signature mismatch")
                                .setView(ScrollView(this).apply { addView(report) })
                                .setNegativeButton("Close", null)
                            if (verified) resultDialog.setPositiveButton("Retain proof…") { _, _ ->
                                val proof = SignedArtifactProofStore.Proof(local, relative, reference,
                                    publicKey.filterNot { it in " \r\n\t" }, detached.filterNot { it in " \r\n\t" }, trusted,
                                    observation.size, observation.sha256)
                                AlertDialog.Builder(this).setTitle("Retain signed proof?")
                                    .setMessage("Save the public key, signature, signed path and build reference in this project's local app settings. The supplied fingerprint is retained for reference only. Future verification requires an independent trusted fingerprint and fresh artifact digest.")
                                    .setNegativeButton("Cancel", null).setPositiveButton("Retain") { _, _ ->
                                        val current = readSignedProofs(root)
                                        val next = current?.let { SignedArtifactProofStore.append(it, proof) }
                                        if (next != null && writeSignedProofs(root, next))
                                            Toast.makeText(this, "Signed proof retained.", Toast.LENGTH_SHORT).show()
                                        else Toast.makeText(this, "Proof could not be retained. Remove an existing record if the limit is reached.", Toast.LENGTH_LONG).show()
                                    }.show()
                            }
                            resultDialog.show()
                        }, onFailure = {
                            AlertDialog.Builder(this).setTitle("Verification failed")
                                .setMessage("The file, statement, key or signature could not be validated. Check the input and independently trusted fingerprint.")
                                .setPositiveButton("Close", null).show()
                        })
                    }
                }.start()
            }
        }
        dialog.show()
    }

    private fun showRemoteTaskSuggestions(profile: RemoteSshProfile, tasks: List<String>) {
        AlertDialog.Builder(this).setTitle("Task suggestions · ${profile.remotePath}")
            .setItems(tasks.toTypedArray()) { _, index ->
                val task = tasks.getOrNull(index) ?: return@setItems
                remoteHost.setText(profile.host)
                remoteUser.setText(profile.username)
                remotePort.setText(profile.port.toString())
                remotePath.setText(profile.remotePath)
                remoteTaskCommand.setText(task)
                Toast.makeText(this, "Task suggested only. Review the folder and command before Run remote task.", Toast.LENGTH_LONG).show()
            }.setNegativeButton("Close", null).show()
    }

    private fun runRemoteTask(profile: RemoteSshProfile?) {
        if (profile == null) return
        if (!File(env.rootfs, "usr/bin/ssh").isFile) {
            showRemoteInstallRequired()
            return
        }
        val task = remoteTaskCommand.text.toString().trim()
        val command = runCatching { profile.taskCommand(task) }.getOrElse {
            Toast.makeText(this, it.message ?: "Invalid remote task.", Toast.LENGTH_LONG).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Run remote build/test task?")
            .setMessage(
                "Host: ${profile.displayName}\nProject: ${profile.remotePath}\nCommand: $task\n\n" +
                    "This executes the command on the remote Linux host in the configured project directory. " +
                    "Track in workbench requires an already trusted host and noninteractive authentication; use the terminal for SSH prompts."
            )
            .setNegativeButton("Cancel", null)
            .setNeutralButton("Track in workbench") { _, _ -> runTrackedRemoteTask(profile, task) }
            .setPositiveButton("Run in terminal") { _, _ ->
                startRemoteTerminalCommand(
                    profile,
                    "Remote task · ${profile.host}",
                    command,
                    "Remote task started. Review its output and exit status in the terminal.",
                )
            }
            .show()
    }

    private fun showRemoteSequence(profile: RemoteSshProfile?) {
        if (profile == null || activeRemoteTask != null) return
        if (!File(env.rootfs, "usr/bin/ssh").isFile) { showRemoteInstallRequired(); return }
        val input = EditText(this).apply {
            hint = "One command per line, e.g.\nnpm run build\nnpm test"
            minLines = 3
            maxLines = 8
            filters = arrayOf(android.text.InputFilter.LengthFilter(8192))
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
        }
        val dialog = AlertDialog.Builder(this).setTitle("Prepare remote task sequence")
            .setMessage("Enter 2–5 commands for ${profile.displayName} · ${profile.remotePath}. Each next command requires fresh approval after a successful result. Nothing is stored unless you explicitly save an encrypted recipe.")
            .setView(input).setNegativeButton("Cancel", null).setNeutralButton("Save encrypted", null)
            .setPositiveButton("Review", null).create()
        input.isSaveEnabled = false
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                // Preserve the existing unsaved sequence parser and behavior exactly.
                val sequence = RemoteTaskSequence.review(profile, input.text.toString())
                if (sequence == null) input.error = "Enter 2–5 valid single-line commands."
                else {
                    dialog.dismiss()
                    reviewRemoteSequenceStep(sequence, first = true)
                }
            }
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                val commands = RemoteTaskRecipePolicy.parseCommands(profile, input.text.toString())
                if (commands == null) {
                    input.error = "Enter 2–5 valid single-line commands."
                } else {
                    dialog.dismiss()
                    promptRemoteRecipeName(profile, commands)
                }
            }
        }
        dialog.show()
    }

    private fun promptRemoteRecipeName(profile: RemoteSshProfile, commands: List<String>) {
        val name = EditText(this).apply {
            hint = "Recipe name"
            filters = arrayOf(android.text.InputFilter.LengthFilter(RemoteTaskRecipePolicy.MAX_NAME_LENGTH))
            setSingleLine(true)
        }
        val dialog = AlertDialog.Builder(this).setTitle("Save encrypted SSH recipe")
            .setMessage("Commands will be encrypted with Android Keystore and bound to this project and the exact SSH profile identity. Saving does not run them.")
            .setView(name).setNegativeButton("Cancel", null).setPositiveButton("Save", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val normalized = RemoteTaskRecipePolicy.normalizeName(name.text.toString())
                if (normalized == null) {
                    name.error = "Use a name of 1–48 characters without control or formatting characters."
                    return@setOnClickListener
                }
                val existing = readRemoteRecipes()
                if (existing == null) {
                    Toast.makeText(this, "Saved recipe data could not be read safely. Nothing was overwritten.", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                val saved = runCatching {
                    RemoteTaskRecipePolicy.save(existing, normalized,
                        RemoteTaskRecipePolicy.projectBinding(projectRoot.canonicalPath), profile, commands,
                        System.currentTimeMillis(), RemoteTaskRecipeKey.get())
                }.getOrNull()
                if (saved == null) {
                    name.error = if (existing.size >= RemoteTaskRecipePolicy.MAX_RECIPES)
                        "The project already has the maximum number of saved recipes. Delete one first."
                    else "That name is already used, or the recipe could not be encrypted."
                    return@setOnClickListener
                }
                if (!writeRemoteRecipes(saved)) {
                    Toast.makeText(this, "Recipe could not be saved durably. No success was reported.", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                dialog.dismiss()
                Toast.makeText(this, "Encrypted recipe saved. No remote command was run.", Toast.LENGTH_LONG).show()
            }
        }
        dialog.show()
    }

    private fun readRemoteRecipes(): List<RemoteTaskRecipePolicy.Record>? = runCatching {
        RemoteTaskRecipePolicy.decodeStrict(getSharedPreferences("remote_task_recipes", MODE_PRIVATE)
            .getString(projectRoot.canonicalPath, "").orEmpty())
    }.getOrNull()

    private fun writeRemoteRecipes(records: List<RemoteTaskRecipePolicy.Record>): Boolean {
        val encoded = RemoteTaskRecipePolicy.encode(records)
        if (records.isNotEmpty() && encoded.isEmpty()) return false
        return runCatching {
            getSharedPreferences("remote_task_recipes", MODE_PRIVATE).edit()
                .putString(projectRoot.canonicalPath, encoded).commit()
        }.getOrDefault(false)
    }

    private fun showSavedRemoteRecipes() {
        val recipes = readRemoteRecipes() ?: run {
            Toast.makeText(this, "Saved recipe data is malformed or unreadable. No changes were made.", Toast.LENGTH_LONG).show()
            return
        }
        val currentProfile = readRemoteProfile()
        val currentBinding = currentProfile?.let(RemoteTaskRecipePolicy::profileBinding)
        val labels = recipes.map { recipe ->
            val profileState = if (recipe.profileBinding == currentBinding) "current SSH profile"
                else "different SSH profile · ${recipe.profileBinding.take(8)}"
            "${recipe.name} · $profileState"
        }
        AlertDialog.Builder(this).setTitle("Saved encrypted SSH recipes")
            .setItems(labels.toTypedArray()) { _, index ->
                val recipe = recipes.getOrNull(index) ?: return@setItems
                val profile = readRemoteProfile()
                if (profile == null || recipe.profileBinding != RemoteTaskRecipePolicy.profileBinding(profile)) {
                    AlertDialog.Builder(this).setTitle("SSH profile identity changed")
                        .setMessage("This recipe is bound to a different nonsecret SSH profile identity. Restore the exact host, user, port and remote path to load it, review and rebind it to the current SSH profile for this project, or delete the stale recipe.")
                        .setNegativeButton("Close", null)
                        .setNeutralButton("Review and rebind") { _, _ -> beginRecipeRebind(recipe) }
                        .setPositiveButton("Delete recipe") { _, _ -> deleteRemoteRecipe(recipe) }
                        .show()
                    return@setItems
                }
                AlertDialog.Builder(this).setTitle(recipe.name)
                    .setItems(arrayOf("Load and review", "Copy to another project", "Export encrypted recipe", "Delete recipe")) { _, action ->
                        when (action) {
                            0 -> loadSavedRemoteRecipe(recipe)
                            1 -> promptRecipeCopyDestination(recipe)
                            2 -> exportPortableRecipe(recipe)
                            3 -> deleteRemoteRecipe(recipe)
                        }
                    }.show()
            }
            .setNeutralButton("Import encrypted recipe") { _, _ -> importPortableRecipe() }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun portableRecipeMessage(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun portableRecipeBinding(): String? = runCatching {
        val root = env.rootfs.canonicalFile
        val project = projectRoot.canonicalFile
        if (!project.isDirectory || project != projectRoot.absoluteFile ||
            (project != root && !project.path.startsWith(root.path + File.separator))) null
        else RemoteTaskRecipePolicy.projectBinding(project.path)
    }.getOrNull()

    private fun <T> processPortableRecipe(password: CharArray, operation: (CharArray) -> T?, result: (T?) -> Unit) {
        val progress = AlertDialog.Builder(this).setTitle("Processing encrypted recipe")
            .setMessage("Deriving the portable encryption key.")
            .setNegativeButton("Cancel", null).create()
        var cancelled = false
        progress.setOnDismissListener { cancelled = true }
        progress.show()
        Thread {
            val value = try { runCatching { operation(password) }.getOrNull() }
            finally { password.fill('\u0000') }
            runOnUiThread {
                if (cancelled || isFinishing || isDestroyed) return@runOnUiThread
                progress.setOnDismissListener(null)
                progress.dismiss()
                result(value)
            }
        }.start()
    }

    private fun recipePassphrase(title: String, onSubmit: (CharArray) -> Unit) {
        val input = EditText(this).apply {
            hint = "Passphrase (16–256 characters)"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            isSaveEnabled = false
            filters = arrayOf(android.text.InputFilter.LengthFilter(256))
        }
        val dialog = AlertDialog.Builder(this).setTitle(title).setView(input)
            .setMessage("Use a strong, unique passphrase and transfer it separately. ClydeVibe cannot recover it.")
            .setNegativeButton("Cancel", null).setPositiveButton("Continue", null).create()
        dialog.setOnDismissListener { input.text.clear() }
        dialog.show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            if (input.length() < 16) {
                input.error = "Enter at least 16 characters."
                return@setOnClickListener
            }
            val password = CharArray(input.length()) { input.text[it] }
            dialog.dismiss()
            onSubmit(password)
        }
    }

    private fun exportPortableRecipe(record: RemoteTaskRecipePolicy.Record) {
        val profile = readRemoteProfile() ?: return portableRecipeMessage("Enter the matching SSH profile first.")
        val binding = portableRecipeBinding() ?: return portableRecipeMessage("Local project is unavailable.")
        val commands = runCatching {
            if (readRemoteRecipes()?.singleOrNull { it.id == record.id } != record) null
            else RemoteTaskRecipePolicy.decrypt(record, binding, profile, RemoteTaskRecipeKey.get())
        }.getOrNull() ?: return portableRecipeMessage("Recipe or profile changed. Review again.")
        AlertDialog.Builder(this).setTitle("Review encrypted recipe export")
            .setMessage("Name: ${record.name}\n\n" + commands.joinToString("\n") +
                "\n\nOnly the name and commands are encrypted for transfer. Commands may contain sensitive values. " +
                "The SSH profile and local project binding are excluded. No command runs.")
            .setNegativeButton("Cancel", null).setPositiveButton("Set passphrase") { _, _ ->
                recipePassphrase("Protect recipe export") { password ->
                    if (portableRecipeBinding() != binding || readRemoteProfile() != profile ||
                        readRemoteRecipes()?.singleOrNull { it.id == record.id } != record) {
                        password.fill('\u0000')
                        portableRecipeMessage("Recipe or project changed. Nothing was exported.")
                        return@recipePassphrase
                    }
                    processPortableRecipe(password, { PortableRemoteRecipe.seal(PortableRemoteRecipe.Recipe(record.name, commands), profile, it) }) { sealed ->
                            if (sealed == null || portableRecipeBinding() != binding || readRemoteProfile() != profile ||
                                readRemoteRecipes()?.singleOrNull { it.id == record.id } != record) {
                                portableRecipeMessage("Export failed or recipe changed.")
                            } else {
                                val share = Intent(Intent.ACTION_SEND).setType("text/plain")
                                    .putExtra(Intent.EXTRA_TEXT, sealed)
                                startActivity(Intent.createChooser(share, "Share encrypted recipe"))
                            }
                    }
                }
            }.show()
    }

    private fun importPortableRecipe() {
        val profile = readRemoteProfile() ?: return portableRecipeMessage("Enter the destination SSH profile first.")
        val binding = portableRecipeBinding() ?: return portableRecipeMessage("Local project is unavailable.")
        val input = EditText(this).apply {
            hint = "Paste encrypted recipe"
            isSaveEnabled = false
            filters = arrayOf(android.text.InputFilter.LengthFilter(PortableRemoteRecipe.MAX_TEXT + 1))
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        }
        val dialog = AlertDialog.Builder(this).setTitle("Import encrypted recipe")
            .setView(input).setNegativeButton("Cancel", null).setPositiveButton("Decrypt for review") { _, _ ->
                val sealed = input.text.toString().trim()
                if (sealed.length > PortableRemoteRecipe.MAX_TEXT) return@setPositiveButton portableRecipeMessage("Recipe is too large.")
                recipePassphrase("Unlock recipe for review") { password ->
                    processPortableRecipe(password, { PortableRemoteRecipe.open(sealed, profile, it) }) { recipe ->
                            if (recipe == null || portableRecipeBinding() != binding || readRemoteProfile() != profile) {
                                portableRecipeMessage("Decryption failed or destination changed.")
                            } else AlertDialog.Builder(this).setTitle("Review imported recipe")
                                .setMessage("Name: ${recipe.name}\n" + buildRecipePortabilitySummary(projectRoot.canonicalPath, profile, recipe.commands) +
                                    "\n\nSave a new locally encrypted recipe? No command will run.")
                                .setNegativeButton("Discard", null).setPositiveButton("Save encrypted recipe") { _, _ ->
                                    if (portableRecipeBinding() != binding || readRemoteProfile() != profile)
                                        return@setPositiveButton portableRecipeMessage("Destination changed. Review again.")
                                    val records = readRemoteRecipes()
                                    val updated = records?.let { runCatching {
                                        RemoteTaskRecipePolicy.save(it, recipe.name, binding, profile, recipe.commands,
                                            System.currentTimeMillis(), RemoteTaskRecipeKey.get())
                                    }.getOrNull() }
                                    if (updated == null || readRemoteRecipes() != records || !writeRemoteRecipes(updated))
                                        portableRecipeMessage("Could not save recipe. Check duplicate name, store capacity or authentication.")
                                    else portableRecipeMessage("Encrypted recipe imported. No remote command ran.")
                                }.show()
                    }
                }
            }.create()
        dialog.setOnDismissListener { input.text.clear() }
        dialog.show()
    }

    private fun loadSavedRemoteRecipe(recipe: RemoteTaskRecipePolicy.Record) {
        val latestProfile = readRemoteProfile()
        val projectBinding = currentRecipeProjectBinding()
        if (projectBinding == null || latestProfile == null || recipe.profileBinding != RemoteTaskRecipePolicy.profileBinding(latestProfile) ||
            recipe.projectBinding != projectBinding) {
            Toast.makeText(this, "Project or SSH profile changed. No command was loaded.", Toast.LENGTH_LONG).show()
            return
        }
        val commands = runCatching {
            RemoteTaskRecipePolicy.decrypt(recipe, projectBinding, latestProfile, RemoteTaskRecipeKey.get())
        }.getOrNull()
        val sequence = commands?.let { RemoteTaskSequence.review(latestProfile, it.joinToString("\n")) }
            ?.bindTo(projectBinding, recipe.profileBinding)
        if (sequence == null) {
            Toast.makeText(this, "Recipe authentication failed or stored commands are invalid. No command was run.", Toast.LENGTH_LONG).show()
        } else reviewRemoteSequenceStep(sequence, first = true)
    }

    private fun beginRecipeRebind(recipe: RemoteTaskRecipePolicy.Record) {
        val profile = readRemoteProfile() ?: run {
            Toast.makeText(this, "Enter a valid SSH profile before rebinding a recipe.", Toast.LENGTH_LONG).show()
            return
        }
        val projectBinding = currentRecipeProjectBinding() ?: run {
            Toast.makeText(this, "Local project identity changed. Nothing was decrypted.", Toast.LENGTH_LONG).show()
            return
        }
        if (recipe.projectBinding != projectBinding) {
            Toast.makeText(this, "Local project binding no longer matches this recipe.", Toast.LENGTH_LONG).show()
            return
        }
        val commands = runCatching {
            RemoteTaskRecipePolicy.decryptForRebind(recipe, projectBinding, profile, RemoteTaskRecipeKey.get())
        }.getOrNull()
        if (commands == null) {
            Toast.makeText(this, "Recipe authentication failed or commands are invalid for the current SSH profile.", Toast.LENGTH_LONG).show()
            return
        }
        reviewRecipePortability(
            title = "Rebind encrypted recipe",
            confirmation = "Write a new encrypted recipe for this project and the current SSH profile, then remove the stale binding? No remote command will run.",
            source = recipe, commands = commands, destinationProject = projectRoot.canonicalFile,
            destinationProfile = profile, replaceSourceInSameStore = true,
        )
    }

    private fun promptRecipeCopyDestination(recipe: RemoteTaskRecipePolicy.Record) {
        val input = EditText(this).apply {
            hint = "Absolute local project path"
            setSingleLine(true)
        }
        AlertDialog.Builder(this).setTitle("Copy recipe to another project")
            .setMessage("Enter the absolute canonical path of an existing local project under the Ubuntu rootfs. ClydeVibe will not create directories.")
            .setView(input).setNegativeButton("Cancel", null)
            .setPositiveButton("Continue") { _, _ ->
                val destination = resolveRecipeCopyDestination(input.text.toString().trim())
                if (destination == null) {
                    Toast.makeText(this, "Enter an existing canonical project directory under the Ubuntu rootfs that is not this project.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                val profile = readRemoteProfile() ?: run {
                    Toast.makeText(this, "Enter a valid SSH profile before copying a recipe.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                val projectBinding = currentRecipeProjectBinding() ?: run {
                    Toast.makeText(this, "Local project identity changed. Nothing was decrypted.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                if (recipe.projectBinding != projectBinding || recipe.profileBinding != RemoteTaskRecipePolicy.profileBinding(profile)) {
                    Toast.makeText(this, "Project or SSH profile changed before copy could continue.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                val commands = runCatching {
                    RemoteTaskRecipePolicy.decrypt(recipe, projectBinding, profile, RemoteTaskRecipeKey.get())
                }.getOrNull()
                if (commands == null) {
                    Toast.makeText(this, "Recipe authentication failed or stored commands are invalid.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                reviewRecipePortability(
                    title = "Copy encrypted recipe",
                    confirmation = "Write a new encrypted recipe to the destination project and keep the source recipe unchanged? No remote command will run.",
                    source = recipe, commands = commands, destinationProject = destination,
                    destinationProfile = profile, replaceSourceInSameStore = false,
                )
            }.show()
    }

    private fun reviewRecipePortability(
        title: String, confirmation: String, source: RemoteTaskRecipePolicy.Record, commands: List<String>,
        destinationProject: File, destinationProfile: RemoteSshProfile, replaceSourceInSameStore: Boolean,
    ) {
        val body = buildRecipePortabilitySummary(destinationProject.canonicalPath, destinationProfile, commands) +
            "\n\nThis review does not run commands, start SSH, or store credentials."
        AlertDialog.Builder(this).setTitle(title).setMessage(body).setNegativeButton("Cancel", null)
            .setPositiveButton("Continue") { _, _ ->
                AlertDialog.Builder(this).setTitle("Confirm encrypted recipe write")
                    .setMessage("$confirmation\n\n${buildRecipePortabilitySummary(destinationProject.canonicalPath, destinationProfile, commands)}")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Write recipe") { _, _ ->
                        commitRecipePortability(source, commands, destinationProject, destinationProfile, replaceSourceInSameStore)
                    }.show()
            }.show()
    }

    private fun buildRecipePortabilitySummary(
        destinationProjectPath: String, profile: RemoteSshProfile, commands: List<String>,
    ) = buildString {
        appendLine("Destination local project: $destinationProjectPath")
        appendLine("SSH profile: ${profile.displayName}")
        appendLine("Host: ${profile.host}")
        appendLine("User: ${profile.username}")
        appendLine("Port: ${profile.port}")
        appendLine("Remote path: ${profile.remotePath}")
        appendLine("\nCommands:")
        commands.forEachIndexed { index, command -> appendLine("${index + 1}. $command") }
    }

    private fun commitRecipePortability(
        source: RemoteTaskRecipePolicy.Record, commands: List<String>, destinationProject: File,
        destinationProfile: RemoteSshProfile, replaceSourceInSameStore: Boolean,
    ) {
        val currentBinding = currentRecipeProjectBinding()
        if (currentBinding == null || source.projectBinding != currentBinding) {
            Toast.makeText(this, "Local project binding changed. No recipe was written.", Toast.LENGTH_LONG).show()
            return
        }
        val latestProfile = readRemoteProfile()
        if (latestProfile == null || RemoteTaskRecipePolicy.profileBinding(latestProfile) != RemoteTaskRecipePolicy.profileBinding(destinationProfile) ||
            latestProfile.host != destinationProfile.host || latestProfile.username != destinationProfile.username ||
            latestProfile.port != destinationProfile.port || latestProfile.remotePath != destinationProfile.remotePath) {
            Toast.makeText(this, "SSH profile identity changed. No recipe was written.", Toast.LENGTH_LONG).show()
            return
        }
        val validated = RemoteTaskRecipePolicy.parseCommands(latestProfile, commands.joinToString("\n"))
        if (validated == null) {
            Toast.makeText(this, "Stored commands are invalid for the destination SSH profile. No recipe was written.", Toast.LENGTH_LONG).show()
            return
        }
        val destinationCanonical = runCatching { destinationProject.canonicalFile }.getOrNull()
        val resolvedDestination = destinationCanonical?.takeIf { it.isDirectory && it == destinationProject.absoluteFile }
        if (resolvedDestination == null || !recipeDestinationAllowed(resolvedDestination)) {
            Toast.makeText(this, "Destination project path is missing, not canonical, or outside the Ubuntu rootfs.", Toast.LENGTH_LONG).show()
            return
        }
        val destinationBinding = RemoteTaskRecipePolicy.projectBinding(resolvedDestination.canonicalPath)
        val sameStore = replaceSourceInSameStore && resolvedDestination.canonicalPath == projectRoot.canonicalPath
        if (replaceSourceInSameStore && !sameStore) {
            Toast.makeText(this, "Rebind must stay on the current project store.", Toast.LENGTH_LONG).show()
            return
        }
        val destinationRecords = readRemoteRecipesFor(resolvedDestination.canonicalPath)
        if (destinationRecords == null) {
            Toast.makeText(this, "Destination recipe store is malformed or unreadable. Nothing was written.", Toast.LENGTH_LONG).show()
            return
        }
        if (!replaceSourceInSameStore && destinationRecords.size >= RemoteTaskRecipePolicy.MAX_RECIPES) {
            Toast.makeText(this, "The destination project already has the maximum number of saved recipes.", Toast.LENGTH_LONG).show()
            return
        }
        val key = RemoteTaskRecipeKey.get()
        val currentRecords = readRemoteRecipes()
        val liveSource = currentRecords?.singleOrNull { it.id == source.id }
        if (currentRecords == null || liveSource == null || liveSource != source) {
            Toast.makeText(this, "Saved recipe data changed or could not be read safely. Nothing was written.", Toast.LENGTH_LONG).show()
            return
        }
        val liveCommands = runCatching {
            if (replaceSourceInSameStore) RemoteTaskRecipePolicy.decryptForRebind(liveSource, currentBinding, latestProfile, key)
            else RemoteTaskRecipePolicy.decrypt(liveSource, currentBinding, latestProfile, key)
        }.getOrNull()
        if (liveCommands == null || liveCommands != validated) {
            Toast.makeText(this, "Recipe authentication failed or the reviewed commands changed. Nothing was written.", Toast.LENGTH_LONG).show()
            return
        }
        val updated = if (replaceSourceInSameStore) {
            RemoteTaskRecipePolicy.rebind(
                currentRecords, source.id, source.name, destinationBinding, latestProfile, validated,
                System.currentTimeMillis(), key,
            )
        } else {
            RemoteTaskRecipePolicy.save(
                destinationRecords, source.name, destinationBinding, latestProfile, validated,
                System.currentTimeMillis(), key,
            )
        }
        if (updated == null) {
            Toast.makeText(this, "The recipe could not be encrypted for the destination binding.", Toast.LENGTH_LONG).show()
            return
        }
        val written = if (sameStore) writeRemoteRecipes(updated)
        else writeRemoteRecipesFor(resolvedDestination.canonicalPath, updated)
        if (!written) {
            Toast.makeText(this, "Recipe write failed. The source recipe was left unchanged.", Toast.LENGTH_LONG).show()
            return
        }
        Toast.makeText(this,
            if (replaceSourceInSameStore) "Recipe rebound to the current SSH profile. No remote command was run."
            else "Recipe copied to the destination project. No remote command was run.",
            Toast.LENGTH_LONG).show()
    }

    private fun currentRecipeProjectBinding(): String? = runCatching {
        RemoteTaskRecipePolicy.projectBinding(projectRoot.canonicalPath)
    }.getOrNull()

    private fun recipeDestinationAllowed(destination: File): Boolean {
        val root = env.rootfs.canonicalFile
        val current = projectRoot.canonicalFile
        return destination != current && (destination == root || destination.path.startsWith(root.path + File.separator))
    }

    private fun resolveRecipeCopyDestination(rawPath: String): File? = runCatching {
        if (rawPath.isEmpty()) return null
        val requested = File(rawPath)
        val canonical = requested.canonicalFile
        if (!canonical.isDirectory || canonical != requested.absoluteFile) return null
        canonical.takeIf(::recipeDestinationAllowed)
    }.getOrNull()

    private fun readRemoteRecipesFor(canonicalProjectPath: String): List<RemoteTaskRecipePolicy.Record>? = runCatching {
        RemoteTaskRecipePolicy.decodeStrict(getSharedPreferences("remote_task_recipes", MODE_PRIVATE)
            .getString(canonicalProjectPath, "").orEmpty())
    }.getOrNull()

    private fun writeRemoteRecipesFor(canonicalProjectPath: String, records: List<RemoteTaskRecipePolicy.Record>): Boolean {
        val encoded = RemoteTaskRecipePolicy.encode(records)
        if (records.isNotEmpty() && encoded.isEmpty()) return false
        return runCatching {
            getSharedPreferences("remote_task_recipes", MODE_PRIVATE).edit()
                .putString(canonicalProjectPath, encoded).commit()
        }.getOrDefault(false)
    }

    private fun deleteRemoteRecipe(recipe: RemoteTaskRecipePolicy.Record) {
        AlertDialog.Builder(this).setTitle("Delete encrypted recipe?")
            .setMessage("Delete ${recipe.name} from this project? No remote files or processes are affected.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Delete") { _, _ ->
                val records = readRemoteRecipes()
                if (records == null) {
                    Toast.makeText(this, "Saved recipe data could not be read safely. Nothing was deleted.", Toast.LENGTH_LONG).show()
                } else if (writeRemoteRecipes(RemoteTaskRecipePolicy.delete(records, recipe.id))) {
                    Toast.makeText(this, "Recipe deleted.", Toast.LENGTH_SHORT).show()
                } else Toast.makeText(this, "Recipe deletion could not be saved.", Toast.LENGTH_LONG).show()
            }.show()
    }

    private fun reviewRemoteSequenceStep(sequence: RemoteTaskSequence, first: Boolean = false) {
        if (activeRemoteTask != null || isFinishing || isDestroyed) return
        if (!sequenceBindingsCurrent(sequence)) {
            Toast.makeText(this, "Project or SSH profile changed. No remote command was started.", Toast.LENGTH_LONG).show()
            return
        }
        val message = buildString {
            appendLine("Host: ${sequence.profile.displayName}")
            appendLine("Project: ${sequence.profile.remotePath}")
            if (first) {
                appendLine("\nReviewed order:")
                sequence.commands.forEachIndexed { i, command -> appendLine("${i + 1}. $command") }
            } else appendLine("\nCommand: ${sequence.command}")
            appendLine("\nOnly step ${sequence.step} starts now using a trusted noninteractive SSH host. Dismissing this review stops the sequence.")
        }
        AlertDialog.Builder(this).setTitle("Approve remote step ${sequence.step}/${sequence.total}")
            .setMessage(message).setNegativeButton("Stop sequence", null)
            .setPositiveButton("Run step") { _, _ ->
                if (activeRemoteTask == null && !isFinishing && !isDestroyed)
                    if (sequenceBindingsCurrent(sequence)) runTrackedRemoteTask(sequence.profile, sequence.command, sequence)
                    else Toast.makeText(this, "Project or SSH profile changed. No remote command was started.", Toast.LENGTH_LONG).show()
            }.show()
    }

    private fun sequenceBindingsCurrent(sequence: RemoteTaskSequence): Boolean {
        val expectedProject = sequence.requiredProjectBinding ?: return true
        val expectedProfile = sequence.requiredProfileBinding ?: return false
        val current = readRemoteProfile() ?: return false
        return runCatching {
            expectedProject == RemoteTaskRecipePolicy.projectBinding(projectRoot.canonicalPath) &&
                expectedProfile == RemoteTaskRecipePolicy.profileBinding(current) &&
                expectedProfile == RemoteTaskRecipePolicy.profileBinding(sequence.profile)
        }.getOrDefault(false)
    }

    private fun readRemoteTaskHistory(): List<RemoteTaskHistory.Entry> = RemoteTaskHistory.decode(
        getSharedPreferences("remote_task_history", MODE_PRIVATE).getString(projectRoot.path, "[]").orEmpty())

    private fun storeRemoteTask(entry: RemoteTaskHistory.Entry) {
        val entries = RemoteTaskHistory.update(readRemoteTaskHistory(), entry)
        getSharedPreferences("remote_task_history", MODE_PRIVATE).edit()
            .putString(projectRoot.path, RemoteTaskHistory.encode(entries)).apply()
    }

    private fun finishTrackedRemoteTask(code: Int?, error: Boolean, stopped: Boolean = false): RemoteTaskHistory.Entry? {
        val active = activeRemoteTask ?: return null
        activeRemoteTask = null
        return RemoteTaskHistory.finish(active, System.currentTimeMillis(), code, error, stopped).also(::storeRemoteTask)
    }

    private fun showRemoteTaskHistory() {
        val records = readRemoteTaskHistory()
        val labels = records.map {
            val date = java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it.started))
            val outcome = if (it.outcome == RemoteTaskHistory.Outcome.PENDING && activeRemoteTask?.id != it.id)
                "result unavailable (interrupted)" else it.outcome.name.lowercase()
            val sequence = it.sequenceId?.let { id -> " · sequence ${id.take(8)} step ${it.step}/${it.total}" }.orEmpty()
            "$date · ${it.profile.take(8)} · $outcome · ${it.duration / 1000}s · exit ${it.exitCode ?: "unknown"}$sequence"
        }
        AlertDialog.Builder(this).setTitle("Tracked remote runs")
            .setMessage(if (labels.isEmpty()) "No tracked runs yet." else labels.joinToString("\n") +
                "\n\nThe short profile identifier distinguishes endpoints without displaying their addresses. Commands and output are not retained.")
            .setNeutralButton("Clear history") { _, _ ->
                AlertDialog.Builder(this).setTitle("Clear tracked remote history?")
                    .setMessage("Only saved result metadata for this project will be removed. No remote files or processes are affected.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Clear") { _, _ ->
                        if (activeRemoteTask == null) getSharedPreferences("remote_task_history", MODE_PRIVATE)
                            .edit().remove(projectRoot.path).apply()
                    }.show()
            }
            .setNegativeButton("Close", null).show()
    }

    private fun runTrackedRemoteTask(profile: RemoteSshProfile, task: String, sequence: RemoteTaskSequence? = null) {
        if (activeRemoteTask != null) return
        if (sequence != null && !sequenceBindingsCurrent(sequence)) {
            Toast.makeText(this, "Project or SSH profile changed. No remote command was started.", Toast.LENGTH_LONG).show()
            return
        }
        val command = runCatching { profile.nativeTaskCommand(task) }.getOrElse {
            Toast.makeText(this, "Invalid remote task.", Toast.LENGTH_LONG).show()
            return
        }
        val entry = RemoteTaskHistory.begin(profile, System.currentTimeMillis(), sequence)
        activeRemoteTask = entry
        storeRemoteTask(entry)
        val capture = TaskLogTriage.Capture()
        val report = TextView(this).apply {
            text = "Connecting to trusted SSH host…"
            textSize = 12f
            setTextIsSelectable(true)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        val dialog = AlertDialog.Builder(this).setTitle(if (sequence == null) "Tracked remote task" else "Remote step ${sequence.step}/${sequence.total}")
            .setView(ScrollView(this).apply { addView(report) })
            .setCancelable(false)
            .setNegativeButton("Stop connection", null)
            .setPositiveButton("Review next", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).apply {
                visibility = android.view.View.GONE
                isEnabled = false
            }
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener {
                if (activeRemoteTask?.id == entry.id) {
                    remoteTaskRunner.stop()
                    finishTrackedRemoteTask(null, false, stopped = true)
                    report.text = "Connection stopped locally. The remote task may still be running.\n\n" +
                        DebugAssist.safeHistoryOutput(capture.snapshot(), null)
                    dialog.getButton(AlertDialog.BUTTON_NEGATIVE).text = "Close"
                } else dialog.dismiss()
            }
        }
        dialog.show()
        remoteTaskRunner.run(command, object : ProjectCommandRunner.Listener {
            override fun onOutput(text: String) {
                if (activeRemoteTask?.id != entry.id) return
                capture.append(text)
                report.text = DebugAssist.safeHistoryOutput(capture.snapshot(), null)
            }
            override fun onFinished(exitCode: Int?, error: String?) {
                if (activeRemoteTask?.id != entry.id) return
                val result = finishTrackedRemoteTask(exitCode, error != null) ?: return
                report.text = "Result: ${result.outcome.name.lowercase()} · exit ${exitCode ?: "unknown"}\n\n" +
                    DebugAssist.safeHistoryOutput(capture.snapshot(), error)
                dialog.getButton(AlertDialog.BUTTON_NEGATIVE).text = "Close"
                val next = sequence?.next(result.outcome)
                if (next == null && RemoteTaskHistory.canBrowseOutputs(result) &&
                    dialog.isShowing && !isFinishing && !isDestroyed) {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).apply {
                        text = "Browse outputs"
                        visibility = android.view.View.VISIBLE
                        isEnabled = true
                        setOnClickListener {
                            if (!RemoteArtifactTransfer.projectCurrent(projectRoot) || readRemoteProfile() != profile) {
                                Toast.makeText(this@EnvironmentWorkbenchActivity, "Project or SSH profile changed. Open the remote browser again.", Toast.LENGTH_LONG).show()
                            } else {
                                dialog.dismiss()
                                browseRemote(profile)
                            }
                        }
                    }
                } else if (next != null && dialog.isShowing && !isFinishing && !isDestroyed) {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).apply {
                        visibility = android.view.View.VISIBLE
                        isEnabled = true
                        setOnClickListener {
                            dialog.dismiss()
                            reviewRemoteSequenceStep(next)
                        }
                    }
                }
            }
        })
    }

    private fun runRemoteSync(profile: RemoteSshProfile?, direction: RemoteSyncDirection, preview: Boolean) {
        if (profile == null) return
        if (!File(env.rootfs, "usr/bin/ssh").isFile || !File(env.rootfs, "usr/bin/rsync").isFile) {
            showRemoteInstallRequired()
            return
        }
        val localPath = "/" + projectRoot.relativeTo(env.rootfs).path
        val applyCommand = runCatching {
            profile.rsyncCommand(localPath, direction, dryRun = false)
        }.getOrElse {
            Toast.makeText(this, it.message ?: "Could not prepare remote sync.", Toast.LENGTH_LONG).show()
            return
        }
        val command = if (preview) {
            runCatching { profile.rsyncCommand(localPath, direction, dryRun = true) }.getOrElse {
                Toast.makeText(this, it.message ?: "Could not prepare remote preview.", Toast.LENGTH_LONG).show()
                return
            }
        } else applyCommand
        val directionLabel = if (direction == RemoteSyncDirection.PUSH) "push" else "pull"
        if (preview) {
            lastPreviewFingerprint = null
            lastPreviewSessionId = null
            lastPreviewStartedAtMs = null
            val session = startRemoteTerminalCommand(
                profile,
                "Sync preview · $directionLabel · ${profile.host}",
                command,
                "Rsync dry-run preview started. Review every listed file in the terminal. Apply remains locked until this exact preview finishes successfully.",
            ) ?: return
            lastPreviewFingerprint = applyCommand
            lastPreviewSessionId = session.id
            lastPreviewStartedAtMs = session.startedAtMs
            return
        }
        val previewSession = terminalService?.sessions?.firstOrNull {
            it.id == lastPreviewSessionId && it.startedAtMs == lastPreviewStartedAtMs
        }
        val completedPreviewExitCode = if (previewSession == null) {
            val id = lastPreviewSessionId
            val startedAt = lastPreviewStartedAtMs
            if (id != null && startedAt != null) terminalService?.completedSessionExitCode(id, startedAt) else null
        } else null
        val previewMatches = RemoteSyncPreviewGate.canApply(
            lastPreviewFingerprint,
            applyCommand,
            lastPreviewSessionId,
            previewSession?.id ?: lastPreviewSessionId?.takeIf { completedPreviewExitCode != null },
            lastPreviewStartedAtMs,
            previewSession?.startedAtMs ?: lastPreviewStartedAtMs?.takeIf { completedPreviewExitCode != null },
            previewSession?.isRunning ?: (completedPreviewExitCode == null),
            previewSession?.exitCode ?: completedPreviewExitCode,
            System.currentTimeMillis(),
        )
        if (!previewMatches) {
            Toast.makeText(this, "Run and review a successful, recent preview for this exact host, path, project, and direction before applying.", Toast.LENGTH_LONG).show()
            return
        }
        val approval = CheckBox(this).apply {
            text = "I reviewed the rsync preview and approve overwriting matching files."
            setTextColor(0xffdce6f2.toInt())
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        val details = TextView(this).apply {
            text = if (direction == RemoteSyncDirection.PUSH) {
                "This copies the local project to the remote directory and can overwrite remote files with matching paths."
            } else {
                "This copies the remote project into the local workspace and can overwrite local files with matching paths."
            } + "\n\nNo destination files are deleted. Git metadata, build output, APKs, SSH material, and .env files are excluded."
            textSize = 12f
            setTextColor(0xffaebdca.toInt())
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(details)
            addView(approval)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Apply remote project $directionLabel?")
            .setView(content)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Apply", null)
            .create()
        dialog.setOnShowListener {
            val apply = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            apply.isEnabled = false
            approval.setOnCheckedChangeListener { _, checked -> apply.isEnabled = checked }
            apply.setOnClickListener {
                dialog.dismiss()
                lastPreviewFingerprint = null
                lastPreviewSessionId = null
                lastPreviewStartedAtMs = null
                startRemoteTerminalCommand(
                    profile,
                    "Sync $directionLabel · ${profile.host}",
                    command,
                    "Applying the reviewed rsync transfer. Check the terminal for progress and any SSH prompts.",
                )
            }
        }
        dialog.show()
    }

    private fun saveRemoteProfile(profile: RemoteSshProfile?) {
        if (profile == null) return
        val prefs = getSharedPreferences("remote_development", MODE_PRIVATE)
        val profiles = loadRemoteProfiles().filterNot {
            it.host == profile.host && it.username == profile.username && it.port == profile.port && it.remotePath == profile.remotePath
        }.toMutableList()
        profiles.add(profile)
        val encoded = profiles.map { item ->
            org.json.JSONObject()
                .put("host", item.host)
                .put("username", item.username)
                .put("port", item.port)
                .put("remotePath", item.remotePath)
                .toString()
        }.toSet()
        prefs.edit().putStringSet("ssh_profiles", encoded).apply()
        status.text = "Saved SSH profile ${profile.displayName}. No credentials were stored."
    }

    private fun loadRemoteProfiles(): List<RemoteSshProfile> {
        val encoded = getSharedPreferences("remote_development", MODE_PRIVATE)
            .getStringSet("ssh_profiles", emptySet()).orEmpty().toList()
        return encoded.mapNotNull { raw ->
            runCatching {
                val item = org.json.JSONObject(raw)
                RemoteSshProfile(
                    host = item.getString("host"),
                    username = item.getString("username"),
                    port = item.optInt("port", 22),
                    remotePath = item.optString("remotePath", "/root"),
                ).takeIf { it.validationError() == null }
            }.getOrNull()
        }
    }

    private fun showRemoteKeyHelp() {
        AlertDialog.Builder(this)
            .setTitle("SSH key authentication")
            .setMessage(
                "1. In the local ClydeVibe terminal, run: ssh-keygen -t ed25519 -C clydevibe\n\n" +
                    "2. Keep the private key inside Ubuntu at ~/.ssh/id_ed25519 and protect it with a passphrase. ClydeVibe does not read or copy the private key into a profile.\n\n" +
                    "3. Add ~/.ssh/id_ed25519.pub to the remote account's ~/.ssh/authorized_keys using your server's approved access method.\n\n" +
                    "4. Connect from this panel. SSH will ask you to verify the server host key and, when needed, enter your key passphrase in the terminal. Never share the private key."
            )
            .setPositiveButton("Close", null)
            .show()
    }

    private fun showSavedRemoteProfiles(recovery: Boolean = intent.getBooleanExtra(EXTRA_RECOVERY, false)) {
        val binding = intent.getStringExtra(EXTRA_PROFILE_BINDING)
        val profiles = RemoteReconnectPicker.choices(loadRemoteProfiles(), binding)
        if (profiles.isEmpty()) {
            Toast.makeText(this, "No saved SSH profiles yet.", Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle(if (recovery) "Choose an SSH profile to review" else "Saved remote environments")
            .setItems(profiles.map {
                (if (it.original) "Original · " else "") + it.profile.displayName + " · " + it.profile.remotePath
            }.toTypedArray()) { _, index ->
                val selected = profiles[index].profile
                fun load(connect: Boolean) {
                    if (recovery && !recoveryProjectCurrent()) {
                        Toast.makeText(this, "Local project changed. Reopen recovery.", Toast.LENGTH_LONG).show()
                        return
                    }
                    if (selected !in loadRemoteProfiles()) {
                        Toast.makeText(this, "Saved profile changed. Choose again.", Toast.LENGTH_LONG).show()
                        return
                    }
                    remoteHost.setText(selected.host)
                    remoteUser.setText(selected.username)
                    remotePort.setText(selected.port.toString())
                    remotePath.setText(selected.remotePath)
                    if (connect) connectRemote(selected)
                }
                if (!recovery) load(true)
                else AlertDialog.Builder(this).setTitle("Review SSH connection")
                    .setMessage("${selected.displayName}\nRemote folder: ${selected.remotePath}\nLocal project: ${intent.getStringExtra(EXTRA_PROJECT)}\n\nA fresh SSH shell will open. No previous command or transfer will be replayed. Remote jobs may still be running.")
                    .setPositiveButton("Connect SSH") { _, _ -> load(true) }
                    .setNeutralButton("Load only") { _, _ -> load(false) }
                    .setNegativeButton("Back") { _, _ -> showSavedRemoteProfiles(true) }.show()
            }
            .setNegativeButton(if (recovery) "Enter manually" else "Close", null)
            .show()
    }

    /** Inspect Linux processes inside the selected Ubuntu/PRoot project environment. */
    private fun showProcessInventory() {
        processInventory = emptyList()
        status.text = "Inspecting Ubuntu processes…"
        output.text = ""
        val captured = StringBuilder()
        runner.run(
            ProcessInventoryRules.SNAPSHOT_COMMAND,
            object : ProjectCommandRunner.Listener {
                override fun onOutput(text: String) {
                    if (captured.length < 32_000) captured.append(text.take(32_000 - captured.length))
                    output.text = DebugAssist.redact(captured.toString())
                }
                override fun onFinished(exitCode: Int?, error: String?) {
                    processInventory = if (exitCode == 0 && error == null) {
                        ProcessInventoryRules.parse(captured.toString())
                    } else emptyList()
                    status.text = error ?: if (exitCode == 0) {
                        "Process inventory refreshed · ${processInventory.size} entries · read-only"
                    } else {
                        "Process inventory failed (exit ${exitCode ?: "unknown"})."
                    }
                }
            },
        )
    }

    private fun showStopProcessDialog() {
        val candidates = processInventory.filter(ProcessInventoryRules::canStop)
        if (candidates.isEmpty()) {
            Toast.makeText(this, "Refresh the process inventory first; no safe stop candidates were found.", Toast.LENGTH_LONG).show()
            return
        }
        val labels = candidates.map { entry ->
            "${entry.pid} · ${entry.comm} · ${DebugAssist.redact(entry.commandLine).take(90)}"
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Select a Linux process")
            .setItems(labels) { _, index -> confirmStopProcess(candidates[index]) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun confirmStopProcess(entry: ProcessInventoryRules.Entry) {
        AlertDialog.Builder(this)
            .setTitle("Send SIGTERM to process?")
            .setMessage(
                "PID: ${entry.pid}\nParent: ${entry.ppid}\nState: ${entry.state}\nElapsed: ${entry.elapsed}\n\n${DebugAssist.redact(entry.commandLine)}\n\nClydeVibe will re-check the PID, start time, command name and command line before sending SIGTERM. It will not force-kill the process."
            )
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Send SIGTERM") { _, _ -> stopListedProcess(entry) }
            .show()
    }

    private fun stopListedProcess(entry: ProcessInventoryRules.Entry) {
        status.text = "Requesting graceful stop for PID ${entry.pid}…"
        output.text = ""
        runner.run(ProcessInventoryRules.stopCommand(entry), object : ProjectCommandRunner.Listener {
            override fun onOutput(text: String) { output.text = (output.text.toString() + text).takeLast(120_000) }
            override fun onFinished(exitCode: Int?, error: String?) {
                status.text = error ?: if (exitCode == 0) {
                    "SIGTERM request sent to PID ${entry.pid}. Refresh the inventory to confirm it exited."
                } else {
                    "Could not stop PID ${entry.pid} (exit ${exitCode ?: "unknown"})."
                }
            }
        })
    }

    private fun runTool(arguments: String) {
        status.text = "Running clydevibe-tools $arguments…"
        output.text = ""
        runner.run("clydevibe-tools $arguments", object : ProjectCommandRunner.Listener {
            override fun onOutput(text: String) { output.text = (output.text.toString() + text).takeLast(120_000) }
            override fun onFinished(exitCode: Int?, error: String?) {
                status.text = error ?: "Finished with exit code ${exitCode ?: "unknown"}"
            }
        })
    }

    private fun action(label: String, callback: () -> Unit) = TextView(this).apply {
        text = label
        textSize = 11f
        gravity = Gravity.CENTER
        setTextColor(0xffdceeff.toInt())
        setPadding(dp(5), dp(5), dp(5), dp(5))
        setBackgroundColor(0xff1b3448.toInt())
        isClickable = true
        isFocusable = true
        setOnClickListener { callback() }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("ssh.expanded", remoteExpanded)
    }

    override fun onDestroy() {
        if (remoteOrganizationActive) {
            Toast.makeText(this, "Remote file change outcome is uncertain. Inspect the remote folder before retrying.", Toast.LENGTH_LONG).show()
            remoteOrganizationActive = false
        }
        runner.close()
        browseRunner.close()
        organizationRunner.close()
        remoteTaskRunner.close()
        finishTrackedRemoteTask(null, true)
        super.onDestroy()
    }

    companion object {
        const val EXTRA_PROJECT = "dev.clydevibe.ENVIRONMENT_PROJECT"
        const val EXTRA_RECOVERY = "dev.clydevibe.REMOTE_RECOVERY"
        const val EXTRA_PROFILE_BINDING = "dev.clydevibe.REMOTE_PROFILE_BINDING"
        const val EXTRA_OPEN_REMOTE = "dev.clydevibe.OPEN_REMOTE_WORKBENCH"
    }
}

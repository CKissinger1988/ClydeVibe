package dev.clydevibe

import android.Manifest
import android.app.Activity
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
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.provider.Settings
import android.content.res.Configuration
import android.view.Gravity
import dev.clydevibe.GitSidebar
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ScrollView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Switch
import android.widget.Spinner
import android.widget.Toast
import android.widget.EditText
import java.io.File
import dev.clydevibe.env.AppEnv
import dev.clydevibe.env.AgentProfile
import dev.clydevibe.env.AgentProfileStore
import dev.clydevibe.env.AppUpdateManager
import dev.clydevibe.env.FileUtil
import dev.clydevibe.env.Installer
import dev.clydevibe.env.LinuxWorkingDirectory
import dev.clydevibe.env.SessionKind
import dev.clydevibe.env.SessionLaunchAuthority
import dev.clydevibe.service.TerminalService
import dev.clydevibe.term.AgentTaskState
import dev.clydevibe.term.TaskAttentionPolicy
import dev.clydevibe.term.ProviderOrder
import dev.clydevibe.term.TaskDispatchPreview
import dev.clydevibe.term.AutoFailoverPolicy
import dev.clydevibe.term.WorkspaceProfileV3
import dev.clydevibe.term.WorkspaceAgentOrder
import dev.clydevibe.term.RecoveryBundleExport
import dev.clydevibe.term.RecoveryExportMarker
import dev.clydevibe.term.RecoveryChoiceHistory
import dev.clydevibe.term.RecoveryChoicePolicy
import dev.clydevibe.term.ProviderCapabilityPolicy
import dev.clydevibe.term.UsageAwareModelPolicy
import dev.clydevibe.term.ProviderFailoverCheckpoint
import dev.clydevibe.term.ProviderFailoverPolicy
import dev.clydevibe.term.ProviderFailoverState
import dev.clydevibe.term.ProviderFailoverSimulation
import dev.clydevibe.term.AgentTaskIdentity
import dev.clydevibe.term.AgentTaskHealth
import dev.clydevibe.term.TaskHealthSignals
import dev.clydevibe.term.AgentActivityJournal
import dev.clydevibe.term.AgentProfileRules
import dev.clydevibe.term.HandoffGitSnapshot
import dev.clydevibe.term.HandoffResumeReview
import dev.clydevibe.term.RestorePointIndex
import dev.clydevibe.term.ProviderLocalStatus
import dev.clydevibe.term.ProviderSetupAssistant
import dev.clydevibe.term.TaskProviderVersions
import dev.clydevibe.term.ProviderInventoryHistory
import dev.clydevibe.term.ProviderHealthRecords
import dev.clydevibe.term.ProviderHealthSummary
import dev.clydevibe.term.TaskInbox
import dev.clydevibe.term.OfflineRequestQueue
import dev.clydevibe.term.TaskDependencyImpact
import dev.clydevibe.term.TaskWorkWindow
import dev.clydevibe.term.TaskRepeat
import dev.clydevibe.term.TaskTemplates
import dev.clydevibe.term.IndependentReview
import dev.clydevibe.term.TaskArtifactReceipt
import dev.clydevibe.term.TaskOverrideHistory
import dev.clydevibe.term.TaskDecisionLog
import dev.clydevibe.term.PortableTaskMetadata
import dev.clydevibe.term.EncryptedTaskMetadata
import dev.clydevibe.term.TaskRecoveryBundle
import dev.clydevibe.term.HandoffRehearsalPolicy
import dev.clydevibe.term.HandoffRehearsalReview
import dev.clydevibe.term.CheckpointCommittedTree
import dev.clydevibe.term.CheckpointRecoveryDrill
import dev.clydevibe.term.LiveQuotaSignalDetector
import dev.clydevibe.term.SourceSessionEvidence
import dev.clydevibe.term.QuotaReviewWatch
import dev.clydevibe.term.OptInRetryPolicy
import dev.clydevibe.term.OwnershipFailoverGuard
import dev.clydevibe.term.WorkspaceStatePreflight
import dev.clydevibe.term.WorkspaceUxPolicy
import dev.clydevibe.term.TaskTimeSummary
import dev.clydevibe.term.SchedulePolicy
import dev.clydevibe.term.DeadlinePolicy
import dev.clydevibe.term.ChangeBudgetPolicy
import dev.clydevibe.term.TaskIntake
import dev.clydevibe.term.TaskReadiness
import dev.clydevibe.term.TaskInboxStore
import dev.clydevibe.term.TaskAcceptance
import dev.clydevibe.term.TerminalBookmarkRules
import dev.clydevibe.term.TerminalSession
import dev.clydevibe.term.SessionActivityFormatter
import dev.clydevibe.ui.WorkspaceResourceContext
import dev.clydevibe.ui.ExtraKeysView
import dev.clydevibe.ui.LayoutPolicy
import dev.clydevibe.ui.KeyboardShortcutBindings
import dev.clydevibe.ui.TerminalContextMenu
import dev.clydevibe.ui.TerminalView
import dev.clydevibe.ui.TerminalTranscriptSnapshot
import dev.clydevibe.ui.ExternalLaunchReview
import dev.clydevibe.term.PortableWorkspaceProfiles
import dev.clydevibe.ui.ProjectIdeActivity
import dev.clydevibe.ui.ProjectCommandRunner
import dev.clydevibe.ui.RunEnvironmentObservation
import dev.clydevibe.ui.ApiWorkbenchActivity
import dev.clydevibe.ui.DatabaseWorkbenchActivity
import dev.clydevibe.ui.EnvironmentWorkbenchActivity
import dev.clydevibe.ui.LinuxDesktopActivity
import dev.clydevibe.obd.ObdWorkbenchActivity
import dev.clydevibe.obd.CalibrationWorkbenchActivity
import dev.clydevibe.voice.HeyClydeWakeService
import dev.clydevibe.voice.VoiceCommandRouter
import dev.clydevibe.voice.VoiceRecognitionSettings
import dev.clydevibe.voice.OnDeviceModelReadiness
import dev.clydevibe.voice.OnDeviceDictation
import dev.clydevibe.voice.VoiceFeedback

class MainActivity : Activity(), TerminalSession.Listener, TerminalView.Callbacks {
    private companion object {
        const val REQUEST_BLUETOOTH_CONNECT = 2
        const val REQUEST_BLE_SCAN = 3
        const val REQUEST_NOTIFICATION_PERMISSION = 4
        const val REQUEST_APP_INSTALL_PERMISSION = 5
        const val REQUEST_VOICE_INPUT = 6
        const val REQUEST_WAKE_MICROPHONE = 7
        const val REQUEST_EXPORT_TRANSCRIPT = 8
        const val REQUEST_DICTATION_MICROPHONE = 9
        const val REQUEST_EXPORT_WORKSPACE = 10
        const val REQUEST_IMPORT_WORKSPACE = 11
        const val REQUEST_EXPORT_TASKS = 12
        const val REQUEST_IMPORT_TASKS = 13
        const val REQUEST_TASK_ARTIFACT = 14
        const val REQUEST_VERIFY_ARTIFACT = 15
        const val REQUEST_PREREQUISITE_ARTIFACT = 16
        const val REQUEST_RECOVERY_METADATA_EXPORT = 17
        const val REQUEST_IMPORT_ENCRYPTED_TASKS = 18
    }

    private val localDictation = OnDeviceDictation(this)
    private val modelReadiness = OnDeviceModelReadiness(this)

    private data class GitOperation(
        val session: TerminalSession,
        val action: String,
        val outputFile: java.io.File,
        val exitFile: java.io.File,
    )

    private lateinit var env: AppEnv
    private lateinit var agentProfiles: AgentProfileStore
    private lateinit var termView: TerminalView
    private lateinit var terminalPanes: LinearLayout
    private var splitTerminalView: TerminalView? = null
    private var splitPaneContainer: LinearLayout? = null
    private var splitPaneTitle: TextView? = null
    private var splitSession: TerminalSession? = null
    private var focusedTerminalView: TerminalView? = null
    private lateinit var extraKeys: ExtraKeysView
    private lateinit var tabsRow: LinearLayout
    private lateinit var sessionRail: LinearLayout
    private lateinit var statusDot: TextView
    private lateinit var statusLabel: TextView
    private lateinit var statusGrid: TextView
    private lateinit var quotaWatchAction: TextView
    private var quotaWatchSource: TerminalSession? = null
    private var quotaWatch: QuotaReviewWatch.Watch? = null
    private var quotaWatchForeground = false
    private var quotaWatchOffered = false
    private var quotaWatchLastCheckElapsed = 0L
    private val quotaWatchTick = Runnable { refreshQuotaWatch() }
    private lateinit var overlay: LinearLayout
    private lateinit var gitSidebar: GitSidebar
    private lateinit var overlayStage: TextView
    private lateinit var overlayBar: ProgressBar
    private lateinit var overlayRetry: Button

    private var service: TerminalService? = null
    private var current: TerminalSession? = null
    private var installing = false
    private var pendingKind: SessionKind? = null
    private var pendingInitCommand: String? = null
    private var pendingWorkingDirectory: String? = null
    private var pendingAgentBudgetReview = false
    private var pendingCommandCenter = false
    private var pendingVoiceAction: String? = null
    private var pendingExternalCommand: String? = null
    private var pendingExternalVoice: String? = null
    private var pendingExternalSession: Pair<SessionKind, String>? = null
    private var pendingMalformedSessionRequest = false
    private var externalReviewDialog: AlertDialog? = null
    private var pendingAppUpdateUrl: String? = null
    private var pendingTranscriptExport: String? = null
    private var pendingWorkspaceExport: String? = null
    private data class TaskExport(val entries: List<TaskInbox.Entry>, val payload: String,
                                  val checkpoints: Map<String, ProviderFailoverState.StoredCheckpoint>? = null, val encrypted: Boolean = false)
    private fun taskExportCurrent(reviewed: TaskExport): Boolean =
        TaskInboxStore.load(this) == reviewed.entries &&
            (reviewed.checkpoints == null || TaskRecoveryBundle.unchanged(reviewed.checkpoints,
                ProviderFailoverState.retainedCheckpoints(handoffPreferences.getString(ProviderFailoverState.KEY_CHECKPOINT, null))))
    private data class RecoveryMetadataExport(
        val checkpoint: ProviderFailoverState.StoredCheckpoint, val payload: String,
    )
    private var pendingRecoveryMetadataExport: RecoveryMetadataExport? = null
    private var pendingTaskExport: TaskExport? = null
    private var suppressAutoOpen = false
    private var isDesktopLayout = false
    private var attentionBar: TextView? = null
    private var pendingGitOperation: GitOperation? = null
    private var dashboardGuidance: LinearLayout? = null
    private var dashboardProject: TextView? = null
    private var dashboardAgent: TextView? = null
    private var dashboardSessions: TextView? = null
    private var dashboardGitStatus: TextView? = null
    private var dashboardEnvironment: TextView? = null
    private var dashboardSavedProfiles: LinearLayout? = null
    private var dashboardRunner: ProjectCommandRunner? = null
    private var handoffSnapshotRunner: ProjectCommandRunner? = null
    private var providerStatusRunner: ProjectCommandRunner? = null
    private var taskReadinessRunner: ProjectCommandRunner? = null
    private var templateRunner: ProjectCommandRunner? = null

    private val dp get() = resources.displayMetrics.density

    private val heyClydeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val phrase = intent?.getStringExtra(HeyClydeWakeService.EXTRA_UTTERANCE).orEmpty()
            val tail = VoiceCommandRouter.wakeTail(phrase) ?: return
            if (!HeyClydeWakeService.claim(this@MainActivity, intent)) return
            if (tail.isNotBlank()) {
                val stopped = handleVoiceText(tail)
                if (!stopped) resumeHeyClydeListener()
            } else {
                VoiceFeedback.speak(this@MainActivity, "I'm listening.")
                startVoiceCodingInput()
            }
        }
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            try {
                val svc = (binder as TerminalService.LocalBinder).service
                service = svc
                svc.startupFailure?.let { failure ->
                    showStartupFailure(failure)
                    return
                }
                svc.uiListener = this@MainActivity
                svc.onSessionsChanged = { refreshTabs(); refreshSplitTerminal() }
                svc.onAttentionChanged = { refreshAttentionBar() }
                svc.refreshTaskAttention()
                refreshAttentionBar()
                svc.onExitRequested = { finish() }
                if (current?.let { candidate -> candidate in svc.sessions && candidate.isRunning } != true) {
                    current = svc.savedActiveSession() ?: svc.sessions.lastOrNull { !it.userClosed }
                }
                val restoredSplit = svc.savedSplitSession()
                if (restoredSplit != null && current === restoredSplit) {
                    current = svc.sessions.firstOrNull { it !== restoredSplit && !it.userClosed } ?: restoredSplit
                }
                splitSession = restoredSplit?.takeIf { it !== current }
                if (restoredSplit != null && splitSession == null) svc.setSplitSession(null)
                attachCurrent()
                renderSplitTerminal()
                maybeStartFirstSession()
                pendingInitCommand?.let { command ->
                    pendingInitCommand = null
                    openSession(SessionKind.SHELL, initCommand = command + "\r")
                }
                if (pendingAgentBudgetReview) {
                    pendingAgentBudgetReview = false
                    showAgentBudgets()
                }
                if (pendingCommandCenter) {
                    pendingCommandCenter = false
                    showVibeCodingCommandCenter()
                }
                pendingVoiceAction?.let { action ->
                    pendingVoiceAction = null
                    dispatchMainVoiceAction(action)
                }
                showPendingExternalLaunchReview()
                if (svc.sessions.isNotEmpty()) suppressAutoOpen = false
            } catch (e: Exception) {
                showStartupFailure(e)
            } catch (e: LinkageError) {
                showStartupFailure(e)
            }
        }

        override fun onServiceDisconnected(name: ComponentName) {
            service = null
            splitSession = null
            renderSplitTerminal()
        }
    }

    // =========================================================================================
    // Lifecycle
    // =========================================================================================

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingAgentBudgetReview = intent.action == dev.clydevibe.service.AgentBudgetMonitor.REVIEW_ACTION
        pendingTranscriptExport = savedInstanceState?.getString("main.terminal_transcript_snapshot")
        pendingWorkspaceExport = savedInstanceState?.getString("main.portable_workspace")
        TerminalTranscriptSnapshot.prune(cacheDir, pendingTranscriptExport)
        try {
            env = AppEnv(this)
            agentProfiles = AgentProfileStore(this)
            buildUi()
            requestNotificationPermissionIfNeeded()
            pendingKind = if (savedInstanceState != null || intent.hasExtra(ProjectIdeActivity.EXTRA_COMMAND)) null
                else SessionLaunchAuthority.verified(intent)
            pendingWorkingDirectory = if (pendingKind != null)
                intent.getStringExtra(SessionLaunchAuthority.EXTRA_WORKING_DIRECTORY) else null
            if (savedInstanceState == null && !intent.hasExtra(ProjectIdeActivity.EXTRA_COMMAND) &&
                intent.action == SessionLaunchAuthority.ACTION && pendingKind == null) {
                pendingExternalSession = SessionLaunchAuthority.reviewedCandidate(intent)
                pendingMalformedSessionRequest = pendingExternalSession == null
            }
            SessionLaunchAuthority.clear(intent)
            pendingCommandCenter = intent.getBooleanExtra(ProjectIdeActivity.EXTRA_OPEN_COMMAND_CENTER, false)
            if (savedInstanceState == null) takeExternalLaunchExtras(intent)
            else clearExternalLaunchExtras(intent)
            handlePendingSendIntent(intent)
            if (env.autoUpdate) maybeCheckAppUpdate()

            val svcIntent = Intent(this, TerminalService::class.java)
            startForegroundService(svcIntent)
            bindService(svcIntent, connection, Context.BIND_AUTO_CREATE)

            if (!env.isInstalled()) startInstall() else maybeStartFirstSession()
        } catch (e: Exception) {
            android.util.Log.e("ClydeVibe.Startup", "Application startup failed", e)
            showStartupFailure(e)
        } catch (e: LinkageError) {
            android.util.Log.e("ClydeVibe.Startup", "Native or runtime component failed during startup", e)
            showStartupFailure(e)
        }
    }

    /**
     * Keep the Activity visible when initialization fails. Closing immediately hid the
     * underlying cause and made a launch failure indistinguishable from an app that never starts.
     */
    private fun showStartupFailure(error: Throwable) {
        val details = buildString {
            appendLine("ClydeVibe could not finish starting.")
            appendLine()
            appendLine("Error: ${error.javaClass.name}")
            appendLine(error.message ?: "No additional error message.")
            var cause = error.cause
            var depth = 0
            while (cause != null && depth < 5) {
                appendLine()
                appendLine("Caused by: ${cause.javaClass.name}")
                appendLine(cause.message ?: "No additional error message.")
                cause = cause.cause
                depth++
            }
            appendLine()
            appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Supported ABIs: ${Build.SUPPORTED_ABIS.joinToString()}")
            appendLine()
            appendLine("Stack trace:")
            error.stackTrace.take(40).forEach { appendLine("  at $it") }
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((24 * resources.displayMetrics.density).toInt(), (28 * resources.displayMetrics.density).toInt(),
                (24 * resources.displayMetrics.density).toInt(), (24 * resources.displayMetrics.density).toInt())
            setBackgroundColor(0xFF0B0F14.toInt())
        }
        content.addView(TextView(this).apply {
            text = "ClydeVibe startup failed"
            textSize = 22f
            setTextColor(0xFFFFB86B.toInt())
            typeface = Typeface.DEFAULT_BOLD
        })
        content.addView(TextView(this).apply {
            text = "The app stayed open so the failure can be identified. Copy the details below and share them in this chat."
            textSize = 14f
            setTextColor(0xFFB8C6D6.toInt())
            setPadding(0, (12 * resources.displayMetrics.density).toInt(), 0, (16 * resources.displayMetrics.density).toInt())
        })
        val scroll = android.widget.ScrollView(this)
        scroll.addView(TextView(this).apply {
            text = details
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextColor(0xFFE3EAF2.toInt())
            setTextIsSelectable(true)
        })
        content.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f,
        ))
        content.addView(Button(this).apply {
            text = "Copy startup details"
            setOnClickListener {
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("ClydeVibe startup failure", details))
                Toast.makeText(this@MainActivity, "Startup details copied", Toast.LENGTH_SHORT).show()
            }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        setContentView(content)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == dev.clydevibe.service.AgentBudgetMonitor.REVIEW_ACTION) {
            if (service == null) pendingAgentBudgetReview = true else showAgentBudgets()
        }
        val hasCommand = intent.hasExtra(ProjectIdeActivity.EXTRA_COMMAND)
        if (!hasCommand && intent.action == SessionLaunchAuthority.ACTION) {
            val trustedKind = SessionLaunchAuthority.verified(intent)
            if (trustedKind != null) {
                openSession(trustedKind, workingDirectory = intent.getStringExtra(SessionLaunchAuthority.EXTRA_WORKING_DIRECTORY))
            } else {
                pendingExternalSession = SessionLaunchAuthority.reviewedCandidate(intent)
                pendingMalformedSessionRequest = pendingExternalSession == null
            }
        }
        SessionLaunchAuthority.clear(intent)
        takeExternalLaunchExtras(intent)
        if (intent.getBooleanExtra(ProjectIdeActivity.EXTRA_OPEN_COMMAND_CENTER, false)) {
            if (service == null) pendingCommandCenter = true else showVibeCodingCommandCenter()
        }
        showPendingExternalLaunchReview()
        handlePendingSendIntent(intent)
    }

    private fun clearExternalLaunchExtras(source: Intent) {
        source.removeExtra(ProjectIdeActivity.EXTRA_COMMAND)
        source.removeExtra(ExternalLaunchReview.EXTRA_VOICE_ACTION)
        source.removeExtra(ExternalLaunchReview.EXTRA_INTERNAL_VOICE_TOKEN)
    }

    private fun takeExternalLaunchExtras(source: Intent) {
        val command = runCatching { source.getStringExtra(ProjectIdeActivity.EXTRA_COMMAND) }.getOrNull()
        val voice = runCatching { source.getStringExtra(ExternalLaunchReview.EXTRA_VOICE_ACTION) }.getOrNull()
        val token = runCatching { source.getStringExtra(ExternalLaunchReview.EXTRA_INTERNAL_VOICE_TOKEN) }.getOrNull()
        clearExternalLaunchExtras(source)
        if (command != null) {
            val reviewed = ExternalLaunchReview.command(command)
            if (reviewed == null) Toast.makeText(this, "External command rejected: invalid or over 4096 characters.", Toast.LENGTH_LONG).show()
            else pendingExternalCommand = reviewed
        }
        if (voice != null && voice in ExternalLaunchReview.voiceActions) {
            if (ExternalLaunchReview.voiceHandoffs.consume(token, voice, android.os.SystemClock.elapsedRealtime())) {
                if (service != null) dispatchMainVoiceAction(voice) else pendingVoiceAction = voice
            } else pendingExternalVoice = voice
        }
    }

    private fun showPendingExternalLaunchReview() {
        if (isFinishing || isDestroyed || service == null || !env.isInstalled() || !env.firstRunComplete ||
            externalReviewDialog?.isShowing == true) return
        val command = pendingExternalCommand
        val voice = if (command == null) pendingExternalVoice else null
        val session = if (command == null && voice == null) pendingExternalSession else null
        val malformedSession = command == null && voice == null && session == null && pendingMalformedSessionRequest
        if (command == null && voice == null && session == null && !malformedSession) return
        when {
            command != null -> pendingExternalCommand = null
            voice != null -> pendingExternalVoice = null
            session != null -> pendingExternalSession = null
            else -> pendingMalformedSessionRequest = false
        }
        val preview = TextView(this).apply {
            text = command ?: voice?.replace('_', ' ') ?: session?.let { "${it.first.label}\n${it.second}" }
                ?: "Malformed session request was ignored."
            setTextIsSelectable(true)
            typeface = Typeface.MONOSPACE
            setPadding((16 * dp).toInt(), (12 * dp).toInt(), (16 * dp).toInt(), (12 * dp).toInt())
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(when {
                command != null -> "Review external shell command"
                session != null -> "Review external session launch"
                malformedSession -> "External session request rejected"
                else -> "Review external action"
            })
            .setMessage(when {
                command != null -> "An outside launch requested terminal execution. Review the complete command. Approval runs it in a new shell; it may change files or contact services."
                session != null -> "An outside launch requested a new terminal session in the shown directory. Start it only if you intended this request."
                malformedSession -> "The external session request contained malformed or unsafe values. No session can be started from it."
                else -> "An outside launch requested this IDE action. Approve only if you intended it."
            })
            .setView(ScrollView(this).apply { addView(preview) })
            .setNegativeButton("Cancel", null)
            .setPositiveButton(when {
                command != null -> "Run command"
                session != null -> "Start session"
                malformedSession -> "Close"
                else -> "Continue"
            }) { _, _ ->
                if (service == null || !env.isInstalled() || isFinishing || isDestroyed) {
                    if (!malformedSession) Toast.makeText(this, "Environment unavailable; no request was executed.", Toast.LENGTH_LONG).show()
                } else if (command != null) openSession(SessionKind.SHELL, initCommand = command + "\r")
                else if (session != null) {
                    val directory = runCatching { LinuxWorkingDirectory.resolve(env.rootfs, session.second) }.getOrNull()
                    if (directory == null) Toast.makeText(this, "Requested working directory is unavailable; no session was started.", Toast.LENGTH_LONG).show()
                    else openSession(session.first, workingDirectory = directory)
                }
                else if (voice != null) dispatchMainVoiceAction(voice)
            }.create()
        val rejectedMalformedSession = malformedSession
        externalReviewDialog = dialog
        dialog.setOnDismissListener {
            externalReviewDialog = null
            showPendingExternalLaunchReview()
            if (!rejectedMalformedSession && pendingExternalSession == null && !pendingMalformedSessionRequest) maybeStartFirstSession()
        }
        dialog.show()
    }

    private fun dispatchMainVoiceAction(action: String) {
        when (action) {
            "open_ide" -> openProjectIde()
            "agent_center" -> showAgentOperationsCenter()
            "task_board" -> showTaskBoard()
            "task_inbox" -> showTaskInbox()
            "provider_status" -> showProviderLocalStatus(refreshOnOpen = false)
            "failover_simulation" -> showFailoverSimulation()
            "linux_desktop" -> {
                startActivity(Intent(this, LinuxDesktopActivity::class.java))
            }
            "split_terminal" -> showSplitTerminalDialog()
            "database_workbench" -> {
                val project = agentProfiles.active()?.projectPath?.takeIf { it.isNotBlank() } ?: "/root"
                startActivity(Intent(this@MainActivity, DatabaseWorkbenchActivity::class.java)
                    .putExtra(DatabaseWorkbenchActivity.EXTRA_PROJECT, project))
            }
            "open_obd" -> startActivity(Intent(this, ObdWorkbenchActivity::class.java))
            "external_devices" -> showExternalDevices()
            "settings" -> showSettingsDialog()
            "shortcuts" -> showKeyboardShortcuts()
            "new_opencode" -> openSession(SessionKind.OPENCODE)
            "new_codex" -> openSession(SessionKind.CODEX)
            "new_claude" -> openSession(SessionKind.CLAUDE)
            "new_grok" -> openSession(SessionKind.GROK)
            "new_freebuff" -> openSession(SessionKind.FREEBUFF)
            "new_shell" -> openSession(SessionKind.SHELL)
            "obd_live" -> openObdVoiceAction("live")
            "obd_vin" -> openObdVoiceAction("vin")
            "obd_readiness" -> openObdVoiceAction("readiness")
            "obd_stored" -> openObdVoiceAction("stored")
            "obd_pending" -> openObdVoiceAction("pending")
            "obd_permanent" -> openObdVoiceAction("permanent")
            "obd_clear" -> openObdVoiceAction("clear")
            "obd_log" -> openObdVoiceAction("log")
            "obd_stoplog" -> openObdVoiceAction("stoplog")
            "obd_pids" -> openObdVoiceAction("pids")
            "obd_freeze" -> openObdVoiceAction("freeze")
            "obd_monitor" -> openObdVoiceAction("monitor")
            "obd_stopmonitor" -> openObdVoiceAction("stopmonitor")
            "calibration" -> startActivity(Intent(this, CalibrationWorkbenchActivity::class.java))
        }
    }

    private fun openObdVoiceAction(action: String) {
        VoiceFeedback.speak(this, "Opening vehicle diagnostics.")
        startActivity(Intent(this, ObdWorkbenchActivity::class.java)
            .putExtra("dev.clydevibe.obd.VOICE_ACTION", action))
    }

    @Deprecated("Uses the system package installer permission activity")
    private var pendingReceiptVerification: TaskArtifactReceipt.Receipt? = null

    private fun verifyArtifactReceipt(receipt: TaskArtifactReceipt.Receipt) {
        pendingReceiptVerification = receipt
        runCatching {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
            }, REQUEST_VERIFY_ARTIFACT)
        }.onFailure {
            pendingReceiptVerification = null
            Toast.makeText(this, "Document picker unavailable.", Toast.LENGTH_LONG).show()
        }
    }

    private var pendingPrerequisiteVerification: Pair<TaskInbox.ArtifactRequirement, (Boolean) -> Unit>? = null

    private fun verifyPrerequisiteArtifact(requirement: TaskInbox.ArtifactRequirement, result: (Boolean) -> Unit) {
        if (pendingPrerequisiteVerification != null || isFinishing || isDestroyed) {
            result(false)
            return
        }
        AlertDialog.Builder(this).setTitle("Verify prerequisite artifact")
            .setMessage("Task ${requirement.taskId}\n${requirement.receipt.kind} · ${requirement.receipt.bytes} bytes\nSHA-256: ${requirement.receipt.digest}\nChoose the exact file. Source identity is owner-reported.")
            .setNegativeButton("Cancel") { _, _ -> result(false) }
            .setOnCancelListener { result(false) }
            .setPositiveButton("Choose file") { _, _ ->
                pendingPrerequisiteVerification = requirement to result
                runCatching {
                    startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "*/*"
                    }, REQUEST_PREREQUISITE_ARTIFACT)
                }.onFailure {
                    pendingPrerequisiteVerification = null
                    result(false)
                }
            }.show()
    }

    private data class ArtifactSelection(val entry: TaskInbox.Entry, val kind: TaskArtifactReceipt.Kind, val source: String)
    private var pendingArtifact: ArtifactSelection? = null

    private fun selectTaskArtifact(entry: TaskInbox.Entry) {
        AlertDialog.Builder(this).setTitle("Select artifact type")
            .setItems(TaskArtifactReceipt.Kind.entries.map { it.name }.toTypedArray()) { _, index ->
                val source = EditText(this).apply {
                    hint = "Source session identifier"
                    setSingleLine(true)
                }
                AlertDialog.Builder(this).setTitle("Identify source session").setView(source)
                    .setNegativeButton("Cancel", null).setPositiveButton("Choose file") { _, _ ->
                        val name = source.text.toString().trim()
                        if (name.length > 100 || !TaskInbox.validText(name)) {
                            Toast.makeText(this, "Enter a nonsecret session identifier.", Toast.LENGTH_LONG).show()
                        } else {
                            pendingArtifact = ArtifactSelection(entry, TaskArtifactReceipt.Kind.entries[index], name)
                            runCatching { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                                addCategory(Intent.CATEGORY_OPENABLE)
                                type = "*/*"
                            }, REQUEST_TASK_ARTIFACT) }.onFailure {
                                pendingArtifact = null
                                Toast.makeText(this, "Document picker unavailable.", Toast.LENGTH_LONG).show()
                            }
                        }
                    }.show()
            }.setNegativeButton("Cancel", null).show()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_PREREQUISITE_ARTIFACT) {
            val pending = pendingPrerequisiteVerification
            pendingPrerequisiteVerification = null
            val uri = data?.data
            if (pending != null) {
                if (resultCode != RESULT_OK || uri == null) pending.second(false)
                else Thread {
                    val matches = runCatching {
                        contentResolver.openInputStream(uri)?.use { TaskArtifactReceipt.verify(it, pending.first.receipt) } == true
                    }.getOrDefault(false)
                    runOnUiThread { if (!isFinishing && !isDestroyed) pending.second(matches) }
                }.start()
            }
            return
        }
        if (requestCode == REQUEST_VERIFY_ARTIFACT) {
            val receipt = pendingReceiptVerification
            pendingReceiptVerification = null
            val uri = data?.data
            if (resultCode == RESULT_OK && receipt != null && uri != null) Thread {
                val matches = runCatching {
                    contentResolver.openInputStream(uri)?.use { TaskArtifactReceipt.verify(it, receipt) } == true
                }.getOrDefault(false)
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) AlertDialog.Builder(this).setTitle("Artifact verification")
                        .setMessage(if (matches) "File size and SHA-256 match the saved receipt. Source identity remains owner-reported."
                            else "The file could not be verified against the saved receipt.")
                        .setPositiveButton("Close") { _, _ -> showTaskInbox() }.show()
                }
            }.start()
            return
        }
        if (requestCode == REQUEST_TASK_ARTIFACT) {
            val selection = pendingArtifact
            pendingArtifact = null
            val uri = data?.data
            if (resultCode == RESULT_OK && selection != null && uri != null) Thread {
                val fingerprint = runCatching { contentResolver.openInputStream(uri)?.use(TaskArtifactReceipt::fingerprint) }.getOrNull()
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    if (fingerprint == null) Toast.makeText(this, "File unavailable, empty or larger than 8 MiB.", Toast.LENGTH_LONG).show()
                    else {
                        val receipt = TaskArtifactReceipt.Receipt(selection.kind, selection.source, fingerprint.first,
                            fingerprint.second, System.currentTimeMillis())
                        val updated = TaskInbox.addArtifact(selection.entry, receipt)
                        AlertDialog.Builder(this).setTitle("Review artifact receipt")
                            .setMessage("${receipt.kind} · ${receipt.bytes} bytes\nSource: ${receipt.sourceSession} (owner supplied)\nSHA-256: ${receipt.digest}\nOnly the fingerprint is saved.")
                            .setNegativeButton("Cancel", null).setPositiveButton("Save") { _, _ ->
                                if (updated == null || !updateInbox(selection.entry, updated))
                                    Toast.makeText(this, "Task changed or receipt invalid.", Toast.LENGTH_LONG).show()
                                showTaskInbox()
                            }.show()
                    }
                }
            }.start()
            return
        }
        if (requestCode == REQUEST_VOICE_INPUT) {
            if (resultCode == RESULT_OK) {
                val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                    ?.firstOrNull()?.trim().orEmpty()
                if (spoken.isNotBlank()) {
                    val stopped = handleVoiceText(spoken)
                    if (!stopped) resumeHeyClydeListener()
                } else resumeHeyClydeListener()
            } else resumeHeyClydeListener()
            return
        }
        if (requestCode == REQUEST_RECOVERY_METADATA_EXPORT) {
            val reviewed = pendingRecoveryMetadataExport
            pendingRecoveryMetadataExport = null
            val destination = data?.data
            if (resultCode == RESULT_OK && destination != null) {
                if (reviewed == null || !recoveryMetadataCurrent(reviewed)) {
                    Toast.makeText(this, "Checkpoint changed. No data was written.", Toast.LENGTH_LONG).show()
                } else AlertDialog.Builder(this).setTitle("Write reviewed metadata?")
                    .setMessage("Destination: $destination\n\nThe document provider may store or sync this unencrypted metadata.")
                    .setNegativeButton("Cancel", null).setPositiveButton("Write reviewed file") { _, _ ->
                        if (!recoveryMetadataCurrent(reviewed)) {
                            Toast.makeText(this, "Checkpoint changed. No data was written.", Toast.LENGTH_LONG).show()
                        } else if (!RecoveryExportMarker.begin(this, System.currentTimeMillis())) {
                            Toast.makeText(this, "An export is pending or its outcome is uncertain. Review the export status first.", Toast.LENGTH_LONG).show()
                        } else Thread {
                            val saved = runCatching {
                                contentResolver.openOutputStream(destination, "wt")?.use {
                                    it.write(reviewed.payload.toByteArray(Charsets.UTF_8))
                                } ?: error("Document unavailable")
                            }.isSuccess
                            val cleared = RecoveryExportMarker.finish(applicationContext, saved)
                            runOnUiThread {
                                if (!isFinishing && !isDestroyed) Toast.makeText(this,
                                    if (saved && cleared) "Reviewed metadata written." else
                                        "Export outcome uncertain. Inspect the document and review export status before retrying.",
                                    Toast.LENGTH_LONG).show()
                            }
                        }.start()
                    }.show()
            }
            return
        }
        if (requestCode == REQUEST_EXPORT_TASKS) {
            val reviewed = pendingTaskExport
            pendingTaskExport = null
            val destination = data?.data
            if (resultCode == RESULT_OK && destination != null) {
                if (reviewed == null || !taskExportCurrent(reviewed)) {
                    Toast.makeText(this, "Export review expired or queue changed. No data was written.", Toast.LENGTH_LONG).show()
                } else AlertDialog.Builder(this).setTitle("Write reviewed export?")
                     .setMessage("Destination: $destination\n\n" + if (reviewed.encrypted)
                        "The selected provider may store or sync the encrypted file. Keep the passphrase separately. Write the reviewed tasks?"
                    else "The selected document provider may store or sync this unencrypted data. Write the exact reviewed contents? No project files or session authority are included. Confirm that all free-form notes are safe to share.")
                    .setNegativeButton("Cancel", null).setPositiveButton("Write reviewed file") { _, _ ->
                        if (!taskExportCurrent(reviewed)) {
                            Toast.makeText(this, "Queue or selected checkpoint changed. No data was written.", Toast.LENGTH_LONG).show()
                        } else Thread {
                            val saved = runCatching {
                                contentResolver.openOutputStream(destination, "wt")?.use {
                                    it.write(reviewed.payload.toByteArray(Charsets.UTF_8))
                                } ?: error("Document unavailable")
                            }.isSuccess
                            runOnUiThread {
                                if (!isFinishing && !isDestroyed) Toast.makeText(this,
                                    if (saved) "Reviewed export written." else "Export failed or incomplete; inspect the document before retrying.", Toast.LENGTH_LONG).show()
                            }
                        }.start()
                    }.show()
            }
            return
        }
        if (requestCode == REQUEST_IMPORT_ENCRYPTED_TASKS) {
            val source = data?.data
            if (resultCode == RESULT_OK && source != null) Thread {
                val envelope = runCatching { contentResolver.openInputStream(source)?.use(EncryptedTaskMetadata::readEnvelope) }.getOrNull()
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    if (envelope == null) Toast.makeText(this, "Invalid encrypted task file.", Toast.LENGTH_LONG).show()
                    else requestTaskPassphrase("Unlock task metadata") { password ->
                        Thread {
                            val rows = try { EncryptedTaskMetadata.open(envelope, password) } finally { password.fill('\u0000') }
                            runOnUiThread {
                                if (isFinishing || isDestroyed) return@runOnUiThread
                                if (rows == null) Toast.makeText(this, "Incorrect passphrase or invalid encrypted file.", Toast.LENGTH_LONG).show()
                                else reviewImportedTasks(rows, source.toString())
                            }
                        }.start()
                    }
                }
            }.start()
            return
        }
        if (requestCode == REQUEST_IMPORT_TASKS) {
            val source = data?.data
            if (resultCode == RESULT_OK && source != null) Thread {
                val rows = runCatching { contentResolver.openInputStream(source)?.use(PortableTaskMetadata::read) }.getOrNull()
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    if (rows == null) Toast.makeText(this, "Invalid or unsupported task metadata file.", Toast.LENGTH_LONG).show()
                    else reviewImportedTasks(rows, source.toString())
                }
            }.start()
            return
        }
        if (requestCode == REQUEST_EXPORT_WORKSPACE) {
            val payload = pendingWorkspaceExport
            pendingWorkspaceExport = null
            if (resultCode == RESULT_OK) {
                val destination = data?.data
                Thread {
                    val saved = runCatching {
                        require(destination != null && payload != null && PortableWorkspaceProfiles.decode(payload) != null)
                        contentResolver.openOutputStream(destination, "wt")?.use { it.write(payload.toByteArray(Charsets.US_ASCII)) }
                            ?: error("Document unavailable")
                    }.isSuccess
                    runOnUiThread {
                        if (!isFinishing && !isDestroyed) Toast.makeText(this, if (saved) "Workspace launch profiles exported." else
                            "Workspace export failed. Choose a new document and retry.", Toast.LENGTH_LONG).show()
                    }
                }.start()
            }
            return
        }
        if (requestCode == REQUEST_IMPORT_WORKSPACE) {
            val source = data?.data
            if (resultCode == RESULT_OK && source != null) Thread {
                val entries = runCatching { contentResolver.openInputStream(source)?.use(PortableWorkspaceProfiles::read) }.getOrNull()
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    if (entries == null) Toast.makeText(this, "Invalid or unsupported workspace profile bundle.", Toast.LENGTH_LONG).show()
                    else reviewPortableWorkspace(entries)
                }
            }.start()
            return
        }
        if (requestCode == REQUEST_EXPORT_TRANSCRIPT) {
            val snapshot = TerminalTranscriptSnapshot.resolve(cacheDir, pendingTranscriptExport)
            pendingTranscriptExport = null
            if (resultCode == RESULT_OK) {
                runCatching {
                    val destination = data?.data ?: error("No document selected.")
                    val transcript = snapshot ?: error("The saved transcript is no longer available.")
                    contentResolver.openOutputStream(destination)?.use { output ->
                        transcript.inputStream().use { it.copyTo(output) }
                    } ?: error("Could not open the selected document.")
                }.onSuccess {
                    Toast.makeText(this, "Terminal transcript saved.", Toast.LENGTH_LONG).show()
                }.onFailure {
                    Toast.makeText(this, "Transcript export failed: ${it.message}", Toast.LENGTH_LONG).show()
                }
            }
            snapshot?.delete()
            return
        }
        if (requestCode != REQUEST_APP_INSTALL_PERMISSION) return
        val apkUrl = pendingAppUpdateUrl
        pendingAppUpdateUrl = null
        if (apkUrl == null) return
        if (Build.VERSION.SDK_INT < 26 || packageManager.canRequestPackageInstalls()) {
            downloadAppUpdate(apkUrl)
        } else {
            Toast.makeText(this, "Install permission wasn’t granted. ClydeVibe wasn’t updated.", Toast.LENGTH_LONG).show()
        }
    }

    /**
     * Uses the device's configured speech-recognition service (Google Speech Services when
     * selected by Android). Recognized text is pasted, never executed automatically.
     */
    private fun startVoiceCodingInput() {
        if (localDictation.isActive) return
        val strict = VoiceRecognitionSettings.read(this).onDeviceOnlyDictation
        if (strict) {
            when (VoiceRecognitionSettings.dictationRoute(true, OnDeviceDictation.isAvailable(this))) {
                VoiceRecognitionSettings.DictationRoute.UNAVAILABLE -> {
                    Toast.makeText(this, "On-device recognition is unavailable; no system fallback was used.", Toast.LENGTH_LONG).show()
                    resumeHeyClydeListener()
                    return
                }
                else -> Unit
            }
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_DICTATION_MICROPHONE)
                return
            }
        }
        if (HeyClydeWakeService.isEnabled(this)) {
            startService(Intent(this, HeyClydeWakeService::class.java).setAction(HeyClydeWakeService.ACTION_PAUSE))
        }
        if (strict) {
            localDictation.start { text, error ->
                error?.let { Toast.makeText(this, it, Toast.LENGTH_LONG).show() }
                if (text == null || !handleVoiceText(text)) resumeHeyClydeListener()
            }
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            VoiceRecognitionSettings.applyDictation(this@MainActivity, this)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak a coding prompt or terminal command")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }
        try {
            if (intent.resolveActivity(packageManager) == null) {
                Toast.makeText(this, "No speech-recognition service is available. Install or enable one in Android settings.", Toast.LENGTH_LONG).show()
                resumeHeyClydeListener()
                return
            }
            startActivityForResult(intent, REQUEST_VOICE_INPUT)
        } catch (_: Exception) {
            Toast.makeText(this, "Could not start speech recognition. Check the Android voice-input settings.", Toast.LENGTH_LONG).show()
            resumeHeyClydeListener()
        }
    }

    private fun showVoiceRecognitionSettings() {
        val current = VoiceRecognitionSettings.read(this)
        val providers = VoiceRecognitionSettings.WakeProvider.values()
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * dp).toInt(), (8 * dp).toInt(), (16 * dp).toInt(), (8 * dp).toInt())
        }
        fun label(text: String) = TextView(this).apply {
            this.text = text
            textSize = 12f
            setPadding(0, (8 * dp).toInt(), 0, (4 * dp).toInt())
        }
        content.addView(label("Speech language (BCP 47; blank follows Android)"))
        val language = EditText(this).apply {
            setSingleLine(true)
            hint = "System default or en-US"
            setText(current.languageTag)
        }
        content.addView(language)
        content.addView(label("Wake recognition provider"))
        val provider = android.widget.Spinner(this).apply {
            adapter = android.widget.ArrayAdapter(this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item, providers.map { it.label })
            setSelection(current.wakeProvider.ordinal)
        }
        content.addView(provider)
        val offline = android.widget.CheckBox(this).apply {
            text = "Prefer offline for push-to-talk (Android provider may ignore)"
            isChecked = current.preferOfflineDictation
        }
        content.addView(offline)
        val strictDictation = android.widget.CheckBox(this).apply {
            text = "On-device only for push-to-talk (no system fallback)"
            isChecked = current.onDeviceOnlyDictation
        }
        content.addView(strictDictation)
        content.addView(Button(this).apply {
            text = "Check on-device model readiness"
            setOnClickListener {
                val tag = VoiceRecognitionSettings.normalizeLanguageTag(language.text.toString())
                if (tag == null) language.error = "Enter a valid language tag."
                else modelReadiness.show(VoiceRecognitionSettings.effectiveLanguage(current.copy(languageTag = tag)))
            }
        })
        content.addView(label("Voice commands use English phrases. Other supported recognition languages can be used for dictation. Strict dictation requires Android 12+ and an installed on-device model. Saving changes stops an active wake listener; enable it again when ready."))
        VoiceRecognitionSettings.lastWakeError(this)?.let { content.addView(label("Last wake issue: $it")) }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Voice recognition settings")
            .setView(android.widget.ScrollView(this).apply { addView(content) })
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val tag = VoiceRecognitionSettings.normalizeLanguageTag(language.text.toString())
                if (tag == null) {
                    language.error = "Enter a valid language tag, such as en-US."
                    return@setOnClickListener
                }
                val updated = VoiceRecognitionSettings.Config(tag, providers[provider.selectedItemPosition], offline.isChecked, strictDictation.isChecked)
                val wasListening = HeyClydeWakeService.isEnabled(this)
                VoiceRecognitionSettings.save(this, updated)
                if (wasListening && updated != current) {
                    startService(Intent(this, HeyClydeWakeService::class.java).setAction(HeyClydeWakeService.ACTION_STOP))
                }
                Toast.makeText(this, if (wasListening && updated != current)
                    "Settings saved. Enable Hey Clyde again to use the new provider."
                    else "Voice recognition settings saved.", Toast.LENGTH_LONG).show()
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun toggleHeyClydeListener() {
        if (HeyClydeWakeService.isEnabled(this)) {
            startService(Intent(this, HeyClydeWakeService::class.java).setAction(HeyClydeWakeService.ACTION_STOP))
            Toast.makeText(this, "Hey Clyde listener stopped.", Toast.LENGTH_SHORT).show()
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_WAKE_MICROPHONE)
            return
        }
        confirmEnableHeyClyde()
    }

    private fun confirmEnableHeyClyde() {
        AlertDialog.Builder(this)
            .setTitle("Enable “Hey Clyde”?")
            .setMessage("ClydeVibe will keep the microphone active in a foreground service while the wake listener is enabled. A persistent notification and Stop action remain visible. The wake listener uses your selected voice recognition setting. On-device-only mode never falls back to a system provider; other modes may use a provider that processes speech remotely. You can stop listening at any time.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Enable") { _, _ -> startHeyClydeListener() }
            .show()
    }

    private fun startHeyClydeListener() {
        try {
            val intent = Intent(this, HeyClydeWakeService::class.java)
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
            Toast.makeText(this, "Hey Clyde enabled. A persistent notification shows when the microphone is active.", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Could not enable Hey Clyde: ${e.message ?: "service unavailable"}", Toast.LENGTH_LONG).show()
        }
    }

    private fun resumeHeyClydeListener() {
        if (HeyClydeWakeService.isEnabled(this)) {
            startService(Intent(this, HeyClydeWakeService::class.java).setAction(HeyClydeWakeService.ACTION_RESUME))
        }
    }

    /** Route only explicit allow-listed IDE actions. Everything else remains editable dictation. */
    private fun handleVoiceText(spoken: String): Boolean {
        val action = VoiceCommandRouter.parse(spoken)
        VoiceCommandRouter.agentNavigationRoute(action)?.let {
            dispatchMainVoiceAction(it)
            return false
        }
        VoiceCommandRouter.ideRoute(action)?.let { route ->
            openProjectIde(voiceAction = route, voiceText = spoken)
            return false
        }
        return when (action) {
            VoiceCommandRouter.Action.OPEN_API_WORKBENCH -> { val project = agentProfiles.active()?.projectPath?.takeIf { it.isNotBlank() } ?: "/root"; startActivity(Intent(this, ApiWorkbenchActivity::class.java).putExtra(ApiWorkbenchActivity.EXTRA_PROJECT, project)); false }
            VoiceCommandRouter.Action.OPEN_DATABASE_WORKBENCH -> { VoiceFeedback.speak(this, "Opening the read-only database browser."); val project = agentProfiles.active()?.projectPath?.takeIf { it.isNotBlank() } ?: "/root"; startActivity(Intent(this, DatabaseWorkbenchActivity::class.java).putExtra(DatabaseWorkbenchActivity.EXTRA_PROJECT, project)); false }
            VoiceCommandRouter.Action.OPEN_LINUX_DESKTOP -> { VoiceFeedback.speak(this, "Opening the LXQt Linux desktop."); startActivity(Intent(this, LinuxDesktopActivity::class.java)); false }
            VoiceCommandRouter.Action.OPEN_SPLIT_TERMINAL -> { VoiceFeedback.speak(this, "Opening split terminal options."); showSplitTerminalDialog(); false }
            VoiceCommandRouter.Action.OPEN_ENVIRONMENT_WORKBENCH -> { VoiceFeedback.speak(this, "Opening Ubuntu environment and toolchains."); val project = agentProfiles.active()?.projectPath?.takeIf { it.isNotBlank() } ?: "/root"; startActivity(Intent(this, EnvironmentWorkbenchActivity::class.java).putExtra(EnvironmentWorkbenchActivity.EXTRA_PROJECT, project)); false }
            VoiceCommandRouter.Action.OPEN_IDE -> { VoiceFeedback.speak(this, "Opening the project IDE."); openProjectIde(); false }
            VoiceCommandRouter.Action.OPEN_OBD -> { VoiceFeedback.speak(this, "Opening vehicle diagnostics."); startActivity(Intent(this, ObdWorkbenchActivity::class.java)); false }
            VoiceCommandRouter.Action.OPEN_EXTERNAL_DEVICES -> { VoiceFeedback.speak(this, "Opening external device connections."); showExternalDevices(); false }
            VoiceCommandRouter.Action.OPEN_SETTINGS -> { VoiceFeedback.speak(this, "Opening settings."); showSettingsDialog(); false }
            VoiceCommandRouter.Action.SHOW_SHORTCUTS -> { VoiceFeedback.speak(this, "Showing keyboard shortcuts."); showKeyboardShortcuts(); false }
            VoiceCommandRouter.Action.NEW_OPENCODE -> { VoiceFeedback.speak(this, "Starting a new OpenCode session."); openSession(SessionKind.OPENCODE); false }
            VoiceCommandRouter.Action.NEW_CODEX -> { VoiceFeedback.speak(this, "Starting a new Codex session."); openSession(SessionKind.CODEX); false }
            VoiceCommandRouter.Action.NEW_CLAUDE -> { VoiceFeedback.speak(this, "Starting a new Claude Code session."); openSession(SessionKind.CLAUDE); false }
            VoiceCommandRouter.Action.NEW_GROK -> { VoiceFeedback.speak(this, "Starting a new Grok session."); openSession(SessionKind.GROK); false }
            VoiceCommandRouter.Action.NEW_FREEBUFF -> { VoiceFeedback.speak(this, "Starting a new Freebuff session."); openSession(SessionKind.FREEBUFF); false }
            VoiceCommandRouter.Action.NEW_SHELL -> { VoiceFeedback.speak(this, "Starting a new shell session."); openSession(SessionKind.SHELL); false }
            VoiceCommandRouter.Action.DISCOVER_SUPPORTED_PIDS -> { openObdVoiceAction("pids"); false }
            VoiceCommandRouter.Action.READ_FREEZE_FRAME -> { openObdVoiceAction("freeze"); false }
            VoiceCommandRouter.Action.READ_LIVE_DATA -> { openObdVoiceAction("live"); false }
            VoiceCommandRouter.Action.READ_VIN -> { openObdVoiceAction("vin"); false }
            VoiceCommandRouter.Action.READ_READINESS -> { openObdVoiceAction("readiness"); false }
            VoiceCommandRouter.Action.READ_STORED_CODES -> { openObdVoiceAction("stored"); false }
            VoiceCommandRouter.Action.READ_PENDING_CODES -> { openObdVoiceAction("pending"); false }
            VoiceCommandRouter.Action.READ_PERMANENT_CODES -> { openObdVoiceAction("permanent"); false }
            VoiceCommandRouter.Action.CLEAR_CODES -> { openObdVoiceAction("clear"); false }
            VoiceCommandRouter.Action.START_DATA_LOG -> { openObdVoiceAction("log"); false }
            VoiceCommandRouter.Action.STOP_DATA_LOG -> { openObdVoiceAction("stoplog"); false }
            VoiceCommandRouter.Action.START_LIVE_MONITOR -> { openObdVoiceAction("monitor"); false }
            VoiceCommandRouter.Action.STOP_LIVE_MONITOR -> { openObdVoiceAction("stopmonitor"); false }
            VoiceCommandRouter.Action.OPEN_CALIBRATION -> {
                VoiceFeedback.speak(this, "Opening calibration file inspection.")
                startActivity(Intent(this, CalibrationWorkbenchActivity::class.java))
                false
            }
            VoiceCommandRouter.Action.STOP_LISTENING -> {
                VoiceFeedback.speak(this, "Hey Clyde is stopping.")
                startService(Intent(this, HeyClydeWakeService::class.java).setAction(HeyClydeWakeService.ACTION_STOP))
                Toast.makeText(this, "Hey Clyde listener stopped.", Toast.LENGTH_SHORT).show()
                true
            }
            null -> {
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val dictation = VoiceCommandRouter.dictationText(spoken)
                if (dictation.isBlank()) return false
                clipboard.setPrimaryClip(ClipData.newPlainText("ClydeVibe voice input", dictation))
                termView.pasteFromClipboard()
                VoiceFeedback.speak(this, "Dictation inserted. Review it before sending.")
                Toast.makeText(this, "Dictation inserted. Review it before sending.", Toast.LENGTH_LONG).show()
                false
            }
            else -> {
                Toast.makeText(this, "Voice command is not available here.", Toast.LENGTH_SHORT).show()
                false
            }
        }
    }

    override fun onResume() {
        super.onResume()
        quotaWatchForeground = true
        HeyClydeWakeService.register(this, heyClydeReceiver)
    }

    override fun onPause() {
        quotaWatchForeground = false
        clearQuotaWatch()
        localDictation.cancel()
        try { unregisterReceiver(heyClydeReceiver) } catch (_: IllegalArgumentException) {}
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("main.terminal_transcript_snapshot", pendingTranscriptExport)
        outState.putString("main.portable_workspace", pendingWorkspaceExport)
    }

    private fun openProjectIde(
        searchQuery: String? = null,
        voiceAction: String? = null,
        voiceText: String? = null,
    ) {
        val project = agentProfiles.active()?.projectPath?.takeIf { it.isNotBlank() } ?: "/root"
        val intent = Intent(this, ProjectIdeActivity::class.java)
            .putExtra(ProjectIdeActivity.EXTRA_PROJECT, project)
        if (!searchQuery.isNullOrBlank()) intent.putExtra(ProjectIdeActivity.EXTRA_SEARCH_QUERY, searchQuery)
        if (!voiceAction.isNullOrBlank()) intent.putExtra(ProjectIdeActivity.EXTRA_VOICE_ACTION, voiceAction)
        if (!voiceText.isNullOrBlank()) intent.putExtra(ProjectIdeActivity.EXTRA_VOICE_TEXT, voiceText)
        startActivity(intent)
    }

    private fun openLinuxDesktop() {
        startActivity(Intent(this, dev.clydevibe.ui.LinuxDesktopActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun showSshConnectionDialog() {
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (16 * dp).toInt()
            setPadding(pad, pad, pad, 0)
        }
        val destination = EditText(this).apply {
            hint = "user@host or host"
            isSingleLine = true
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
        }
        val port = EditText(this).apply {
            hint = "Port (22)"
            setText("22")
            isSingleLine = true
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
        }
        form.addView(destination)
        form.addView(port)
        AlertDialog.Builder(this)
            .setTitle("SSH connection")
            .setView(form)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Connect", null)
            .create().also { dialog ->
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val host = destination.text.toString().trim()
                        val portNumber = port.text.toString().trim().toIntOrNull()
                        if (host.isBlank() || portNumber == null || portNumber !in 1..65535) {
                            Toast.makeText(this, "Enter a host and a valid port.", Toast.LENGTH_SHORT).show()
                            return@setOnClickListener
                        }
                        if (!linuxClientInstalled("/usr/bin/ssh")) {
                            dialog.dismiss()
                            showDesktopInstallNeeded("SSH")
                            return@setOnClickListener
                        }
                        dialog.dismiss()
                        openSession(SessionKind.SHELL, initCommand = "ssh -p $portNumber -- ${shellQuote(host)}\r")
                    }
                }
                dialog.show()
            }
    }

    private fun showRdpConnectionDialog() {
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (16 * dp).toInt()
            setPadding(pad, pad, pad, 0)
        }
        val host = EditText(this).apply {
            hint = "RDP server (host or host:port)"
            isSingleLine = true
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
        }
        val user = EditText(this).apply {
            hint = "Username"
            isSingleLine = true
        }
        form.addView(host)
        form.addView(user)
        AlertDialog.Builder(this)
            .setTitle("RDP connection")
            .setView(form)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Connect", null)
            .create().also { dialog ->
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val server = host.text.toString().trim()
                        val username = user.text.toString().trim()
                        if (server.isBlank() || username.isBlank()) {
                            Toast.makeText(this, "Enter the server and username.", Toast.LENGTH_SHORT).show()
                            return@setOnClickListener
                        }
                        if (!linuxRdpClientInstalled()) {
                            dialog.dismiss()
                            showDesktopInstallNeeded("RDP")
                            return@setOnClickListener
                        }
                        dialog.dismiss()
                        val rdpBinary = if (linuxClientInstalled("/usr/bin/xfreerdp3")) "xfreerdp3" else "xfreerdp"
                        val command = "$rdpBinary /v:${shellQuote(server)} /u:${shellQuote(username)} /dynamic-resolution /cert:tofu"
                        startActivity(Intent(this, dev.clydevibe.ui.LinuxDesktopActivity::class.java)
                            .putExtra(dev.clydevibe.ui.LinuxDesktopActivity.EXTRA_RDP_COMMAND, command)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
                dialog.show()
            }
    }

    private fun linuxClientInstalled(path: String): Boolean =
        java.io.File(env.rootfs, path.removePrefix("/")).isFile

    private fun linuxRdpClientInstalled(): Boolean =
        linuxClientInstalled("/usr/bin/xfreerdp") || linuxClientInstalled("/usr/bin/xfreerdp3")

    private fun showDesktopInstallNeeded(client: String) {
        AlertDialog.Builder(this)
            .setTitle("Install $client access")
            .setMessage("Install the optional LXQt desktop tools once. The $client client will remain installed and available from ClydeVibe after the desktop window closes.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Open desktop setup") { _, _ -> openLinuxDesktop() }
            .show()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val useDesktop = LayoutPolicy.isDesktopLayout(
            newConfig.screenWidthDp,
            newConfig.orientation,
        )
        if (::termView.isInitialized && useDesktop != isDesktopLayout) {
            buildUi()
            attachCurrent()
            gitSidebar.refreshStatus()
        } else {
            refreshExtraKeys()
        }
    }

    private fun keyboardBindings(): Map<KeyboardShortcutBindings.Action, KeyboardShortcutBindings.Binding> {
        val preferences = getSharedPreferences("keyboard_shortcuts", MODE_PRIVATE)
        return KeyboardShortcutBindings.load { action -> preferences.getString(action.name, null) }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 &&
            event.isCtrlPressed && !event.isAltPressed && !event.isMetaPressed
        ) {
            val bindings = keyboardBindings()
            when {
                bindings.getValue(KeyboardShortcutBindings.Action.NEXT_SESSION).matches(event) -> {
                    switchAdjacentTab(1)
                    return true
                }
                bindings.getValue(KeyboardShortcutBindings.Action.PREVIOUS_SESSION).matches(event) -> {
                    switchAdjacentTab(-1)
                    return true
                }
                bindings.getValue(KeyboardShortcutBindings.Action.OPEN_IDE).matches(event) -> {
                    openProjectIde()
                    return true
                }
                bindings.getValue(KeyboardShortcutBindings.Action.NEW_SESSION).matches(event) -> {
                    val kind = SessionKind.fromPreference(env.defaultSessionKind)
                    openSession(kind)
                    return true
                }
                bindings.getValue(KeyboardShortcutBindings.Action.OPEN_AGENT_CENTER).matches(event) -> {
                    showVibeCodingCommandCenter()
                    return true
                }
                bindings.getValue(KeyboardShortcutBindings.Action.VOICE_DICTATION).matches(event) -> {
                    startVoiceCodingInput()
                    return true
                }
                bindings.getValue(KeyboardShortcutBindings.Action.SETTINGS).matches(event) -> {
                    showSettingsDialog()
                    return true
                }
                bindings.getValue(KeyboardShortcutBindings.Action.CLOSE_SESSION).matches(event) -> {
                    closeCurrentSessionWithConfirmation()
                    return true
                }
                bindings.getValue(KeyboardShortcutBindings.Action.FONT_INCREASE).matches(event) -> {
                    changeFont(+1f)
                    return true
                }
                bindings.getValue(KeyboardShortcutBindings.Action.FONT_DECREASE).matches(event) -> {
                    changeFont(-1f)
                    return true
                }
                !event.isShiftPressed && event.keyCode in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_9 -> {
                    val index = event.keyCode - KeyEvent.KEYCODE_1
                    val target = service?.sessions?.filterNot { it.userClosed }?.getOrNull(index)
                    if (target != null) {
                        current = target
                        attachCurrent()
                        return true
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun closeCurrentSessionWithConfirmation() {
        val target = current ?: return
        AlertDialog.Builder(this)
            .setTitle("Close " + target.title + "?")
            .setMessage("The terminal process in this tab will be stopped.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Close") { _, _ -> service?.closeSession(target) }
            .show()
    }

    private fun showKeyboardShortcuts() {
        val bindings = keyboardBindings()
        val message = buildString {
            appendLine("Ctrl + 1–9     Switch to session")
            KeyboardShortcutBindings.Action.values().forEach { action ->
                appendLine(action.label.padEnd(28) + " " + bindings.getValue(action).display())
            }
        }
        AlertDialog.Builder(this)
            .setTitle("Hardware keyboard shortcuts")
            .setMessage(message)
            .setNeutralButton("Customize") { _, _ -> showKeyboardShortcutEditor() }
            .setPositiveButton("Got it", null)
            .show()
    }

    private fun showKeyboardShortcutEditor() {
        val bindings = keyboardBindings()
        val actions = KeyboardShortcutBindings.Action.values()
        AlertDialog.Builder(this)
            .setTitle("Customize keyboard shortcuts")
            .setItems(actions.map { it.label + " · " + bindings.getValue(it).display() }.toTypedArray()) { _, index ->
                val action = actions.getOrNull(index) ?: return@setItems
                val input = EditText(this).apply {
                    setSingleLine(true)
                    setText(bindings.getValue(action).display())
                    hint = "Ctrl+Shift+E"
                    setSelection(text.length)
                }
                AlertDialog.Builder(this)
                    .setTitle(action.label)
                    .setMessage("Enter a Ctrl-based shortcut. Example: Ctrl+Shift+E or Ctrl+Tab.")
                    .setView(input)
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Save") { _, _ ->
                        val candidate = KeyboardShortcutBindings.parse(input.text.toString())
                        if (candidate == null) {
                            Toast.makeText(this, "Unsupported shortcut. Use Ctrl plus a letter, number, Tab, Equals, or Minus.", Toast.LENGTH_LONG).show()
                            return@setPositiveButton
                        }
                        val problem = KeyboardShortcutBindings.validate(action, candidate, bindings)
                        if (problem != null) {
                            Toast.makeText(this, problem, Toast.LENGTH_LONG).show()
                            return@setPositiveButton
                        }
                        getSharedPreferences("keyboard_shortcuts", MODE_PRIVATE).edit()
                            .putString(action.name, candidate.display()).apply()
                        Toast.makeText(this, "Shortcut saved.", Toast.LENGTH_SHORT).show()
                        showKeyboardShortcutEditor()
                    }
                    .show()
            }
            .setNeutralButton("Reset defaults") { _, _ ->
                getSharedPreferences("keyboard_shortcuts", MODE_PRIVATE).edit().clear().apply()
                Toast.makeText(this, "Default keyboard shortcuts restored.", Toast.LENGTH_SHORT).show()
                showKeyboardShortcuts()
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun handlePendingSendIntent(i: Intent) {
        if (i.action != Intent.ACTION_SEND || i.type != "text/plain") return
        val raw = i.getStringExtra(Intent.EXTRA_TEXT) ?: return
        i.removeExtra(Intent.EXTRA_TEXT)
        val text = ExternalLaunchReview.sharedText(raw)
        if (text == null) {
            Toast.makeText(this, "Shared text is empty, contains unsupported controls, or exceeds 32,000 characters. Use a file for larger input.", Toast.LENGTH_LONG).show()
            return
        }
        val preview = TextView(this).apply {
            this.text = text
            setTextIsSelectable(true)
            typeface = Typeface.MONOSPACE
            setPadding((16 * dp).toInt(), (12 * dp).toInt(), (16 * dp).toInt(), (12 * dp).toInt())
        }
        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(preview) }
        val review = AlertDialog.Builder(this)
            .setTitle("Review shared terminal text")
            .setMessage("Review the complete incoming text. Multiline or raw input can execute commands in the active terminal.")
            .setView(ScrollView(this).apply { addView(panel) })
            .setPositiveButton("Paste") { _, _ ->
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("shared", text))
                termView.pasteFromClipboard()
            }
            .setNeutralButton("Send as text") { _, _ -> termView.sendRaw(text.replace("\r\n", "\r").replace("\n", "\r")) }
            .setNegativeButton("Cancel", null)
            .create()
        panel.addView(Button(this).apply {
            this.text = "Capture as queued task"
            setOnClickListener { review.dismiss(); onCaptureTask(text) }
        }, 0)
        review.show()
    }

    override fun onDestroy() {
        clearQuotaWatch()
        externalReviewDialog?.setOnDismissListener(null)
        externalReviewDialog?.dismiss()
        externalReviewDialog = null
        pendingExternalCommand = null
        pendingExternalVoice = null
        pendingPrerequisiteVerification = null
        modelReadiness.cancel()
        localDictation.cancel()
        service?.let {
            // A replacement Activity may already be bound after configuration recreation.
            // Only clear callbacks if this instance still owns the service UI connection.
            if (it.uiListener === this) {
                it.uiListener = null
                it.onSessionsChanged = null
                it.onAttentionChanged = null
                it.onExitRequested = null
            }
        }
        dashboardRunner?.close()
        dashboardRunner = null
        handoffSnapshotRunner?.close()
        handoffSnapshotRunner = null
        providerStatusRunner?.close()
        providerStatusRunner = null
        taskReadinessRunner?.close()
        taskReadinessRunner = null
        templateRunner?.close()
        templateRunner = null
        try { unbindService(connection) } catch (_: IllegalArgumentException) {}
        if (isFinishing) {
            TerminalTranscriptSnapshot.resolve(cacheDir, pendingTranscriptExport)?.delete()
            pendingTranscriptExport = null
        }
        super.onDestroy()
    }

    override fun onBackPressed() {
        // Selection/scrollback consume back first; otherwise keep sessions running in background.
        if (termView.consumeBackPress()) return
        moveTaskToBack(true)
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < 33) return
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) return
        try {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATION_PERMISSION)
        } catch (_: Exception) {}
    }

    @Deprecated("Deprecated in Android API 33; permission result is still delivered to this callback.")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_NOTIFICATION_PERMISSION) {
            if (grantResults.firstOrNull() != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, "Notifications are needed to see session shortcuts and status in the shade.", Toast.LENGTH_LONG).show()
            }
        } else if (requestCode == REQUEST_BLUETOOTH_CONNECT) {
            if (grantResults.isNotEmpty() &&
                grantResults.all { it == android.content.pm.PackageManager.PERMISSION_GRANTED }
            ) {
                showExternalDevices()
            } else {
                Toast.makeText(this, "Bluetooth permissions are needed to list paired and scan for BLE serial devices.", Toast.LENGTH_LONG).show()
            }
        } else if (requestCode == REQUEST_BLE_SCAN) {
            if (grantResults.firstOrNull() == android.content.pm.PackageManager.PERMISSION_GRANTED) scanBleAdapters()
            else Toast.makeText(this, "Location permission is needed to scan for BLE devices on this Android version.", Toast.LENGTH_LONG).show()
        } else if (requestCode == REQUEST_DICTATION_MICROPHONE) {
            if (grantResults.firstOrNull() == android.content.pm.PackageManager.PERMISSION_GRANTED) startVoiceCodingInput()
            else {
                Toast.makeText(this, "Microphone permission is required for on-device voice input.", Toast.LENGTH_LONG).show()
                resumeHeyClydeListener()
            }
        } else if (requestCode == REQUEST_WAKE_MICROPHONE) {
            if (grantResults.firstOrNull() == android.content.pm.PackageManager.PERMISSION_GRANTED) confirmEnableHeyClyde()
            else Toast.makeText(this, "Microphone permission is required for Hey Clyde voice activation.", Toast.LENGTH_LONG).show()
        }
    }

    // =========================================================================================
    // UI construction
    // =========================================================================================

    /** The extra-key deck is a phone layout affordance; tablets and DeX use hardware keyboards. */
    private fun shouldShowPhoneExtraKeys(): Boolean =
        LayoutPolicy.showPhoneExtraKeys(isDesktopLayout, resources.configuration.smallestScreenWidthDp)

    private fun refreshExtraKeys() {
        if (::extraKeys.isInitialized) {
            val visible = if (shouldShowPhoneExtraKeys()) {
                env.showExtraKeys
            } else {
                env.showExtraKeysInDesktop
            }
            extraKeys.visibility = if (visible) View.VISIBLE else View.GONE
        }
    }

    private fun buildUi() {
        val config = resources.configuration
        isDesktopLayout = LayoutPolicy.isDesktopLayout(config.screenWidthDp, config.orientation)
        val barHeight = if (isDesktopLayout) 52 else 48
        window.statusBarColor = 0xFF10151D.toInt()
        window.navigationBarColor = 0xFF10151D.toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF0B0F14.toInt())
            fitsSystemWindows = true
        }

        // Compact command deck: session chips stay visually distinct from controls.
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(0xFF10151D.toInt())
            gravity = Gravity.CENTER_VERTICAL
            setPadding((5 * dp).toInt(), (3 * dp).toInt(), (5 * dp).toInt(), (3 * dp).toInt())
        }
        val tabsScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
        }
        tabsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        tabsScroll.addView(tabsRow)
        tabsScroll.visibility = if (isDesktopLayout) View.GONE else View.VISIBLE
        val prev = barButton("‹") { switchAdjacentTab(-1) }.apply {
            visibility = if (isDesktopLayout) View.GONE else View.VISIBLE
        }
        val next = barButton("›") { switchAdjacentTab(1) }.apply {
            visibility = if (isDesktopLayout) View.GONE else View.VISIBLE
        }
        val voice = barButton("🎙") { startVoiceCodingInput() }.apply {
            textSize = 16f
            contentDescription = "Dictate a coding prompt or terminal command"
            tooltipText = "Voice input · Ctrl+Shift+V"
        }
        val vibe = barButton("✦") { showVibeCodingCommandCenter() }.apply {
            textSize = 19f
            setTextColor(0xFF9BE7C4.toInt())
            background = roundedSurface(0xFF173329.toInt(), 12f)
            contentDescription = "Vibe coding command center"
        }
        val plus = barButton("+") { showNewMenu(it) }.apply {
            setTextColor(0xFF8BD5FF.toInt())
            background = roundedSurface(0xFF183044.toInt(), 12f)
        }
        val more = barButton("⋮") { showMainMenu(it) }
        more.contentDescription = "Menu"
        plus.contentDescription = "New tab"
        prev.contentDescription = "Previous tab"
        next.contentDescription = "Next tab"
        bar.addView(prev)
        bar.addView(tabsScroll, LinearLayout.LayoutParams(0, (barHeight * dp).toInt(), 1f))
        bar.addView(next)
        bar.addView(voice)
        bar.addView(vibe)
        bar.addView(plus)
        bar.addView(more)
        root.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        attentionBar = TextView(this).apply {
            visibility = View.GONE
            setTextColor(0xff8bd5ff.toInt())
            setBackgroundColor(0xff183044.toInt())
            setPadding((12 * dp).toInt(), (6 * dp).toInt(), (12 * dp).toInt(), (6 * dp).toInt())
            isFocusable = true
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setOnClickListener { showAttentionActions() }
        }
        root.addView(attentionBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        refreshAttentionBar()

        root.addView(View(this).apply { setBackgroundColor(0xFF26313D.toInt()) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (1 * dp).toInt()))

        // Keep the terminal as the dominant surface; controls remain lightweight.
        val frame = FrameLayout(this)
        termView = TerminalView(this).apply {
            callbacks = this@MainActivity
            fontSizeSp = env.fontSizeSp
            onFocusChangeListener = View.OnFocusChangeListener { _, hasFocus -> if (hasFocus) { focusedTerminalView = this; if (::extraKeys.isInitialized) extraKeys.setTerminalView(this) } }
        }
        terminalPanes = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        terminalPanes.addView(termView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        frame.addView(terminalPanes, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        overlay = buildOverlay()
        overlay.visibility = View.GONE
        frame.addView(overlay, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val workspace = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(0xFF0B0F14.toInt())
        }
        gitSidebar = GitSidebar(this)
        sessionRail = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val workspaceSidebar = WorkspaceSidebar(this)

        fun sectionContent(title: String, detail: String, actionLabel: String? = null, action: (() -> Unit)? = null): LinearLayout {
            return LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding((16 * dp).toInt(), (16 * dp).toInt(), (16 * dp).toInt(), 0)
                addView(TextView(this@MainActivity).apply {
                    text = title
                    textSize = 15f
                    typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                    setTextColor(0xFFE3EAF2.toInt())
                })
                addView(TextView(this@MainActivity).apply {
                    text = detail
                    textSize = 12f
                    setTextColor(0xFF91A2B5.toInt())
                    setPadding(0, (8 * dp).toInt(), 0, (16 * dp).toInt())
                })
                if (actionLabel != null && action != null) {
                    addView(TextView(this@MainActivity).apply {
                        text = actionLabel
                        textSize = 13f
                        setTextColor(0xFF8BD5FF.toInt())
                        minHeight = (40 * dp).toInt()
                        gravity = Gravity.CENTER_VERTICAL
                        isClickable = true
                        isFocusable = true
                        tooltipText = actionLabel
                        setOnClickListener { action() }
                    })
                }
            }
        }

        val dashboardContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * dp).toInt(), (16 * dp).toInt(), (16 * dp).toInt(), (12 * dp).toInt())
            addView(TextView(this@MainActivity).apply {
                text = "WORKSPACE"
                textSize = 10f
                letterSpacing = 0.08f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(0xff83cfff.toInt())
            })
            dashboardGuidance = LinearLayout(this@MainActivity)
            addView(dashboardGuidance)
            fun heading(value: String) {
                addView(TextView(this@MainActivity).apply {
                    text = value
                    textSize = 13f
                    setTextColor(0xff91a2b5.toInt())
                    setPadding(0, (12 * dp).toInt(), 0, (3 * dp).toInt())
                })
            }
            dashboardProject = TextView(this@MainActivity).apply {
                textSize = 13f
                setTextColor(0xffe3eaf2.toInt())
                maxLines = 2
            }
            heading("Active project")
            addView(dashboardProject)
            dashboardAgent = TextView(this@MainActivity).apply {
                textSize = 13f
                setTextColor(0xffe3eaf2.toInt())
            }
            heading("Agent profile")
            addView(dashboardAgent)
            dashboardSessions = TextView(this@MainActivity).apply {
                textSize = 13f
                setTextColor(0xffe3eaf2.toInt())
            }
            heading("Live sessions")
            addView(dashboardSessions)
            dashboardGitStatus = TextView(this@MainActivity).apply {
                text = "Refresh to load repository status"
                textSize = 12f
                setTextColor(0xffb9c9d9.toInt())
                maxLines = 2
            }
            heading("Git status")
            addView(dashboardGitStatus)
            dashboardEnvironment = TextView(this@MainActivity).apply {
                text = if (env.isInstalled()) "Ubuntu rootfs installed · health not checked" else "Ubuntu rootfs not installed"
                textSize = 12f
                setTextColor(0xffb9c9d9.toInt())
                maxLines = 4
            }
            heading("Linux environment")
            addView(dashboardEnvironment)
            dashboardSavedProfiles = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
            }
            heading("Saved workspaces")
            addView(dashboardSavedProfiles)
            fun action(label: String, description: String, callback: () -> Unit) {
                addView(TextView(this@MainActivity).apply {
                    text = label
                    textSize = 13f
                    setTextColor(0xff8bd5ff.toInt())
                    minHeight = (40 * dp).toInt()
                    gravity = Gravity.CENTER_VERTICAL
                    isClickable = true
                    isFocusable = true
                    tooltipText = description
                    setOnClickListener { callback() }
                })
            }
            action("Open project IDE", "Open the active project in the native editor.") { openProjectIde() }
            action("Create project from template", "Create a fresh project from an offline starter template.") { showProjectTemplateDialog() }
            action("Open agent command center", "Open agent and session controls.") { showVibeCodingCommandCenter() }
            action("New default agent session", "Start another persistent coding session.") {
                val kind = runCatching { SessionKind.valueOf(env.defaultSessionKind) }.getOrDefault(SessionKind.OPENCODE)
                openSession(kind)
            }
            action("Refresh Git status", "Refresh branch and staged/modified file counts.") { runGitOperation("status") }
            action("Run Linux health check", "Check Ubuntu, CLI tools, and available storage.") { runEnvironmentHealthCheck() }
            action("Linux environment settings", "Open Linux setup and toolchain settings.") { showSettingsDialog() }
        }
        val explorerContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * dp).toInt(), (16 * dp).toInt(), (16 * dp).toInt(), 0)
            addView(TextView(this@MainActivity).apply {
                text = "Project explorer"
                textSize = 15f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(0xFFE3EAF2.toInt())
            })
            addView(TextView(this@MainActivity).apply {
                text = "Browse the active workspace and open the project IDE for files, editing, and on-device testing."
                textSize = 12f
                setTextColor(0xFF91A2B5.toInt())
                setPadding(0, (8 * dp).toInt(), 0, (16 * dp).toInt())
            })
            addView(TextView(this@MainActivity).apply {
                text = "Open project IDE"
                textSize = 13f
                setTextColor(0xFF8BD5FF.toInt())
                minHeight = (40 * dp).toInt()
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                isFocusable = true
                setOnClickListener { openProjectIde() }
            })
        }
        val searchContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * dp).toInt(), (16 * dp).toInt(), (16 * dp).toInt(), 0)
            addView(TextView(this@MainActivity).apply {
                text = "Search workspace"
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(0xFFE3EAF2.toInt())
            })
            val searchInput = EditText(this@MainActivity).apply {
                hint = "Search files and source contents"
                setSingleLine(true)
                textSize = 13f
                setTextColor(0xFFE3EAF2.toInt())
                setHintTextColor(0xFF718096.toInt())
                imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
                setOnEditorActionListener { _, actionId, _ ->
                    if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) {
                        openProjectIde(text.toString())
                        true
                    } else false
                }
            }
            addView(searchInput, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = (12 * dp).toInt()
            })
            addView(TextView(this@MainActivity).apply {
                text = "Search project"
                textSize = 13f
                setTextColor(0xFF8BD5FF.toInt())
                minHeight = (42 * dp).toInt()
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                isFocusable = true
                tooltipText = "Search project files and source contents"
                setOnClickListener { openProjectIde(searchInput.text.toString()) }
            })
        }
        val extensionsContent = sectionContent(
            "Extensions",
            "Manage installed plugins and extensions from workspace settings.",
            "Open extension settings",
        ) { showSettingsDialog() }
        val agentsContent = sectionContent(
            "AI agents",
            "Choose a shell or coding agent and manage persistent profiles.",
            "Manage agent profiles",
        ) { showSettingsDialog() }

        gitSidebar.configure(desktopLayout = true, embeddedInRail = true)
        gitSidebar.onRefresh = { runGitOperation("status") }
        gitSidebar.onCommit = { message -> runGitOperation("commit", message) }
        gitSidebar.onPush = { runGitOperation("push") }
        gitSidebar.onPull = { runGitOperation("pull") }
        gitSidebar.onListRepositories = { runGitOperation("repos") }
        gitSidebar.onCloneRepository = { repository -> runGitOperation("clone", repository) }
        gitSidebar.onConnectGitHub = {
            openSession(SessionKind.SHELL, initCommand = "gh auth login\r")
        }

        workspaceSidebar.addSection("Workspace", "⌂", "Workspace dashboard", dashboardContent)
        workspaceSidebar.addSection("Explorer", "▤", "Explorer", explorerContent)
        workspaceSidebar.addSection("Search", "⌕", "Search", searchContent)
        workspaceSidebar.addSection("Git", "⑂", "Source Control", gitSidebar)
        workspaceSidebar.addSection("Sessions", "◷", "Sessions", sessionRail)
        workspaceSidebar.addSection("Extensions", "◇", "Extensions", extensionsContent)
        workspaceSidebar.addSection("Agents", "✧", "Agents", agentsContent)
        if (isDesktopLayout) workspaceSidebar.showSection("Workspace") else workspaceSidebar.collapsePanel()
        workspace.addView(
            workspaceSidebar,
            LinearLayout.LayoutParams(
                ((if (isDesktopLayout) 260 else 40) * dp).toInt(),
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )

        workspace.addView(frame, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))

        root.addView(workspace, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // A quiet, information-dense footer gives the terminal a finished command-console feel.
        val statusBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(0xFF101720.toInt())
            setPadding((12 * dp).toInt(), 0, (12 * dp).toInt(), 0)
            minimumHeight = (30 * dp).toInt()
            isClickable = true
            setOnClickListener { showSessionInfo() }
            contentDescription = "Current session status. Tap for session details."
            tooltipText = "Show details for the active terminal session."
        }
        statusDot = TextView(this).apply {
            text = "●"
            textSize = 10f
            setTextColor(0xFF64748B.toInt())
            setPadding(0, 0, (8 * dp).toInt(), 0)
        }
        statusLabel = TextView(this).apply {
            text = "NO SESSION"
            textSize = 10.5f
            letterSpacing = 0.06f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(0xFFB8C6D6.toInt())
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        statusGrid = TextView(this).apply {
            text = "— × —"
            textSize = 10f
            typeface = Typeface.MONOSPACE
            setTextColor(0xFF8293A6.toInt())
            setPadding((8 * dp).toInt(), 0, 0, 0)
        }
        statusBar.addView(statusDot)
        statusBar.addView(statusLabel, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        quotaWatchAction = TextView(this).apply {
            textSize = 11f
            setTextColor(0xFFE3B45B.toInt())
            setPadding((8 * dp).toInt(), 0, (8 * dp).toInt(), 0)
            gravity = Gravity.CENTER
            isFocusable = true
            isClickable = true
            visibility = View.GONE
            setOnClickListener { handleQuotaWatchAction() }
        }
        statusBar.addView(quotaWatchAction)
        statusBar.addView(statusGrid)
        extraKeys = ExtraKeysView(this, termView)
        refreshExtraKeys()
        root.addView(extraKeys, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        // Keep session telemetry at the very bottom, beneath the optional extra-key deck.
        root.addView(View(this).apply { setBackgroundColor(0xFF26313D.toInt()) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (1 * dp).toInt()))
        root.addView(statusBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (30 * dp).toInt()))

        setContentView(root)
        refreshDashboardStats()
        rebuildDashboardProfiles()
        applyKeepScreenOn()
    }

    private fun refreshWorkspaceGuidance() {
        val guidance = dashboardGuidance ?: return
        guidance.visibility = if (env.prefs.getBoolean("workspace_guidance_dismissed", false)) View.GONE else View.VISIBLE
        if (guidance.visibility == View.GONE) return
        val next = currentWorkspaceGuidance()
        if (guidance.tag == next && guidance.childCount > 0) return
        guidance.removeAllViews()
        guidance.tag = next
        guidance.orientation = LinearLayout.VERTICAL
        guidance.setPadding((8 * dp).toInt(), (8 * dp).toInt(), (8 * dp).toInt(), (8 * dp).toInt())
        guidance.background = roundedSurface(0xFF151F2A.toInt(), 10f)
        guidance.addView(TextView(this).apply {
            text = "Getting started · " + dev.clydevibe.ui.WorkspaceGuidance.explanation(next)
            textSize = 14f
            setTextColor(0xffe3eaf2.toInt())
        })
        fun action(label: String, callback: () -> Unit) {
            guidance.addView(TextView(this).apply {
                text = label
                textSize = 14f
                minHeight = (48 * dp).toInt()
                gravity = Gravity.CENTER_VERTICAL
                setTextColor(0xff8bd5ff.toInt())
                isFocusable = true
                isClickable = true
                setOnClickListener { callback() }
            })
        }
        action(dev.clydevibe.ui.WorkspaceGuidance.title(next)) { openWorkspaceGuidance(next) }
        action("Dismiss guidance") {
            env.prefs.edit().putBoolean("workspace_guidance_dismissed", true).apply()
            guidance.visibility = View.GONE
        }
    }

    private fun refreshDashboardStats() {
        refreshWorkspaceGuidance()
        val profile = agentProfiles.active()
        dashboardProject?.text = profile?.projectPath?.ifBlank { "/root" } ?: "/root"
        dashboardAgent?.text = profile?.let { it.name + " · " + it.agent } ?: env.defaultSessionKind
        val live = service?.sessions?.count { it.isRunning && !it.userClosed } ?: 0
        val total = service?.sessions?.size ?: 0
        dashboardSessions?.text = live.toString() + " active · " + total + " total"
    }

    private fun rebuildDashboardProfiles() {
        val container = dashboardSavedProfiles ?: return
        container.removeAllViews()
        val profiles = agentProfiles.all().take(6)
        if (profiles.isEmpty()) {
            container.addView(TextView(this).apply {
                text = "No saved profiles yet"
                textSize = 12f
                setTextColor(0xff718096.toInt())
            })
            return
        }
        profiles.forEach { profile ->
            container.addView(TextView(this).apply {
                text = profile.name + "   ·   " + profile.projectPath
                textSize = 12f
                setTextColor(if (profile.id == agentProfiles.activeId) 0xff8bd5ff.toInt() else 0xffb9c9d9.toInt())
                maxLines = 2
                minHeight = (38 * dp).toInt()
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                isFocusable = true
                tooltipText = "Activate " + profile.name + " and open its workspace."
                setOnClickListener {
                    agentProfiles.activeId = profile.id
                    refreshDashboardStats()
                    rebuildDashboardProfiles()
                    openProjectIde()
                }
            })
        }
    }

    private fun runEnvironmentHealthCheck() {
        if (!env.isInstalled()) {
            dashboardEnvironment?.text = "Ubuntu rootfs is not installed or needs repair."
            return
        }
        dashboardRunner?.close()
        val runner = ProjectCommandRunner(env, File(env.rootfs, "root"))
        dashboardRunner = runner
        dashboardEnvironment?.text = "Checking Ubuntu, CLI tools, and storage…"
        val output = StringBuilder()
        val command = """
            . /etc/os-release 2>/dev/null || true
            printf 'OS: '
            grep '^PRETTY_NAME=' /etc/os-release | cut -d= -f2- | tr -d '"'
            command -v git >/dev/null 2>&1 && echo 'OK git' || echo 'MISSING git'
            command -v gh >/dev/null 2>&1 && echo 'OK gh' || echo 'MISSING gh'
            command -v node >/dev/null 2>&1 && echo 'OK node' || echo 'MISSING node'
            command -v npm >/dev/null 2>&1 && echo 'OK npm' || echo 'MISSING npm'
            command -v python3 >/dev/null 2>&1 && echo 'OK python3' || echo 'MISSING python3'
            command -v opencode >/dev/null 2>&1 && echo 'OK opencode' || echo 'MISSING opencode'
            command -v codex >/dev/null 2>&1 && echo 'OK codex' || echo 'MISSING codex'
            command -v claude >/dev/null 2>&1 && echo 'OK claude' || echo 'MISSING claude'
            command -v clydevibe-test >/dev/null 2>&1 && echo 'OK clydevibe-test' || echo 'MISSING clydevibe-test'
            printf 'DISK: '
            df -h /root | tail -n 1
        """.trimIndent()
        runner.run(command, object : ProjectCommandRunner.Listener {
            override fun onOutput(text: String) { output.append(text) }
            override fun onFinished(exitCode: Int?, error: String?) {
                val lines = output.toString().lineSequence().map { it.trim() }.filter { it.isNotBlank() }.toList()
                val os = lines.firstOrNull { it.startsWith("OS:") }?.removePrefix("OS:")?.trim()?.takeIf { it.isNotBlank() } ?: "Ubuntu status unavailable"
                val ready = lines.filter { it.startsWith("OK ") }
                val missing = lines.filter { it.startsWith("MISSING ") }.map { it.removePrefix("MISSING ") }
                val disk = lines.firstOrNull { it.startsWith("DISK:") || it.startsWith("/dev/") }.orEmpty()
                val status = if (error != null) error else os + "\n" + ready.size + " tools available" +
                    (if (missing.isEmpty()) " · no missing tools" else "\nMissing: " + missing.joinToString())
                dashboardEnvironment?.text = status + if (disk.isNotBlank()) "\n" + disk else ""
                if (dashboardRunner === runner) dashboardRunner = null
                runner.close()
            }
        })
    }
    private fun showProjectTemplateDialog() {
        if (!env.isInstalled()) {
            Toast.makeText(this, "Install or repair the Ubuntu environment before creating a project.", Toast.LENGTH_LONG).show()
            return
        }
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * dp).toInt(), (8 * dp).toInt(), (16 * dp).toInt(), (6 * dp).toInt())
        }
        val name = EditText(this).apply {
            hint = "Project folder name"
            setSingleLine(true)
            textSize = 14f
        }
        val parent = EditText(this).apply {
            hint = "Parent folder inside Ubuntu"
            setText("/root/projects")
            setSingleLine(true)
            textSize = 13f
        }
        val template = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("Empty project", "Node.js CLI", "Python CLI", "Vite web app", "Android app (Kotlin)"))
        }
        form.addView(TextView(this).apply {
            text = "Create a new folder inside Ubuntu. Existing folders are never overwritten."
            textSize = 12f
            setTextColor(0xff91a1b3.toInt())
            setPadding(0, 0, 0, (8 * dp).toInt())
        })
        form.addView(name)
        form.addView(parent)
        form.addView(TextView(this).apply {
            text = "Starter template"
            textSize = 11f
            setTextColor(0xff91a1b3.toInt())
            setPadding(0, (8 * dp).toInt(), 0, 0)
        })
        form.addView(template)
        val scroll = android.widget.ScrollView(this).apply { addView(form) }
        val dialog = AlertDialog.Builder(this)
            .setTitle("New vibe-coding project")
            .setView(scroll)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Create", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val projectName = name.text.toString().trim()
                val parentPath = parent.text.toString().trim()
                if (!projectName.matches(Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,63}"))) {
                    Toast.makeText(this, "Use a folder name with letters, numbers, dots, dashes or underscores.", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                if (!parentPath.startsWith("/") || parentPath.contains("\n") || parentPath.contains("\r")) {
                    Toast.makeText(this, "Enter an absolute Ubuntu folder path.", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val root = env.rootfs.canonicalFile
                val parentDirectory = runCatching { File(env.rootfs, parentPath.trimStart('/')).canonicalFile }.getOrNull()
                if (parentDirectory == null || (parentDirectory != root &&
                    !parentDirectory.path.startsWith(root.path + File.separator))) {
                    Toast.makeText(this, "The project parent must stay inside the Ubuntu root filesystem.", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                val relativeParent = parentDirectory.relativeTo(root).path
                val linuxParent = if (relativeParent.isBlank() || relativeParent == ".") "/" else "/$relativeParent"
                val projectPath = if (linuxParent == "/") "/$projectName" else "$linuxParent/$projectName"
                val androidApplicationId = "dev.clydevibe.generated.p" +
                    projectName.lowercase().replace(Regex("[^a-z0-9]"), "").take(40)
                val starterFiles: List<Pair<String, String>> = when (template.selectedItemPosition) {
                    1 -> listOf(
                        "package.json" to """{
  "name": "$projectName",
  "version": "1.0.0",
  "private": true,
  "type": "module",
  "scripts": { "start": "node src/index.js" }
}
""",
                        "src/index.js" to """console.log("Hello from ClydeVibe!");
""",
                    )
                    2 -> listOf(
                        "pyproject.toml" to """[project]
name = "$projectName"
version = "0.1.0"
requires-python = ">=3.10"
""",
                        "src/main.py" to """def main():
    print("Hello from ClydeVibe!")

if __name__ == "__main__":
    main()
""",
                    )
                    3 -> listOf(
                        "package.json" to """{
  "name": "$projectName",
  "version": "1.0.0",
  "private": true,
  "type": "module",
  "scripts": { "dev": "vite --host 0.0.0.0", "build": "vite", "preview": "vite preview --host 0.0.0.0" },
  "devDependencies": { "vite": "^6.0.0" }
}
""",
                        "index.html" to """<!doctype html>
<html lang="en">
  <head><meta charset="UTF-8"><meta name="viewport" content="width=device-width, initial-scale=1.0"><title>$projectName</title></head>
  <body><main id="app">Hello from ClydeVibe</main><script type="module" src="/src/main.js"></script></body>
</html>
""",
                        "src/main.js" to """document.querySelector("#app").textContent = "Your vibe-coding project is ready.";
""",
                    )
                    4 -> listOf(
                        "settings.gradle.kts" to """pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "$projectName"
include(":app")
""",
                        "build.gradle.kts" to """plugins {
    id("com.android.application") version "8.7.3" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21" apply false
}
""",
                        "gradle.properties" to """org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8
android.useAndroidX=true
kotlin.code.style=official
""",
                        "app/build.gradle.kts" to """plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "dev.example.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "$androidApplicationId"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }
    buildFeatures { compose = true }
}
dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation-layout")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
""",
                        "app/src/main/AndroidManifest.xml" to """<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <application android:theme="@android:style/Theme.Material.Light.NoActionBar"
        android:label="$projectName" android:allowBackup="false">
        <activity android:name=".MainActivity" android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
""",
                        "app/src/main/java/dev/example/app/MainActivity.kt" to """package dev.example.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Hello from $projectName")
                    }
                }
            }
        }
    }
}
""",
                        "README.md" to """# $projectName

Native Android application starter created by ClydeVibe.

- Language: Kotlin
- UI: Jetpack Compose + Material 3
- Build system: Gradle Kotlin DSL
- Minimum Android: API 26
- Compile/target SDK: 35

Open this folder in ClydeVibe and use the Build action. Run `clydevibe-android doctor` to inspect local tools. On ARM64 devices, connect GitHub, commit the project/workflow on a feature branch, then run `clydevibe-android remote-build` to build and download the APK into `dist/`.
""",
                        ".github/workflows/android-build.yml" to """name: Android Build
on:
  push:
    branches: ["**"]
  workflow_dispatch:
permissions:
  contents: read
jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: "17"
      - uses: android-actions/setup-android@v3
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.9"
      - name: Install Android SDK components
        run: sdkmanager "platforms;android-35" "build-tools;35.0.0"
      - name: Build debug APK
        run: gradle --no-daemon assembleDebug
      - uses: actions/upload-artifact@v4
        with:
          name: android-apk
          path: app/build/outputs/apk/**/*.apk
          if-no-files-found: error
""",
                    )
                    else -> emptyList()
                }
                val command = buildString {
                    append("if [ -e ${shellQuote(projectPath)} ]; then echo 'Project folder already exists; choose another name'; exit 3; fi; ")
                    append("mkdir -p ${shellQuote(projectPath)}")
                    starterFiles.forEach { (relative, contents) ->
                        val folder = relative.substringBeforeLast('/', "")
                        if (folder.isNotBlank()) append(" && mkdir -p ${shellQuote("$projectPath/$folder")}")
                        append(" && printf %s ${shellQuote(contents)} > ${shellQuote("$projectPath/$relative")}")
                    }
                    append(" && echo ${shellQuote("Created $projectPath")}")
                }
                dialog.dismiss()
                templateRunner?.close()
                val runner = ProjectCommandRunner(env, File(env.rootfs, "root"))
                templateRunner = runner
                Toast.makeText(this, "Creating $projectName…", Toast.LENGTH_SHORT).show()
                val output = StringBuilder()
                runner.run(command, object : ProjectCommandRunner.Listener {
                    override fun onOutput(text: String) { output.append(text) }
                    override fun onFinished(exitCode: Int?, error: String?) {
                        if (templateRunner === runner) templateRunner = null
                        runner.close()
                        if (error != null || exitCode != 0) {
                            AlertDialog.Builder(this@MainActivity)
                                .setTitle("Project creation failed")
                                .setMessage((output.toString() + "\n" + (error ?: "Command exited with code $exitCode")).trim())
                                .setPositiveButton("OK", null).show()
                            return
                        }
                        val agent = runCatching { SessionKind.valueOf(env.defaultSessionKind).name }.getOrDefault("OPENCODE")
                        val profile = AgentProfile(name = projectName, agent = agent, projectPath = projectPath)
                        agentProfiles.save(profile)
                        agentProfiles.activeId = profile.id
                        refreshDashboardStats()
                        rebuildDashboardProfiles()
                        Toast.makeText(this@MainActivity, "Created $projectPath", Toast.LENGTH_LONG).show()
                        openProjectIde()
                    }
                })
            }
        }
        dialog.show()
    }

    private fun updateStatusBar() {
        if (!::statusDot.isInitialized) return
        val session = current
        val running = session?.isRunning == true
        statusDot.setTextColor(when {
            session == null -> 0xFF64748B.toInt()
            running -> 0xFF55D6A7.toInt()
            else -> 0xFFE3B45B.toInt()
        })
        statusLabel.text = when {
            session == null -> "NO SESSION"
            else -> "${session.kind.label.uppercase()}  ·  ${session.title.uppercase()}"
        }
        statusLabel.setTextColor(if (running) 0xFFB8C6D6.toInt() else 0xFFE3B45B.toInt())
        statusGrid.text = session?.let { "${it.emulator.cols} × ${it.emulator.rows}" } ?: "— × —"
    }

    private fun roundedSurface(color: Int, radiusDp: Float, stroke: Int? = null): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = radiusDp * dp
            if (stroke != null) setStroke((1 * dp).toInt(), stroke)
        }

    private fun barButton(label: String, onClick: (View) -> Unit) = TextView(this).apply {
        text = label
        textSize = 21f
        typeface = Typeface.DEFAULT
        setTextColor(0xFFB8C4D2.toInt())
        gravity = Gravity.CENTER
        minWidth = (38 * dp).toInt()
        minHeight = (40 * dp).toInt()
        background = roundedSurface(0xFF1A222D.toInt(), 11f)
        tooltipText = when (label) {
            "‹" -> "Switch to the previous session tab."
            "›" -> "Switch to the next session tab."
            "✦" -> "Open the AI coding command center."
            "+" -> "Create a shell or coding agent session."
            "⋮" -> "Open ClydeVibe menu and settings."
            else -> label
        }
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (40 * dp).toInt())
        lp.setMargins((2 * dp).toInt(), 0, (2 * dp).toInt(), 0)
        layoutParams = lp
        setOnClickListener(onClick)
    }

    private fun buildOverlay(): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(0xFF0E1116.toInt())
            setPadding((24 * dp).toInt(), 0, (24 * dp).toInt(), 0)
            isClickable = true
        }
        box.addView(TextView(this).apply {
            text = "Setting up Linux environment"
            textSize = 20f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        })
        overlayStage = TextView(this).apply {
            textSize = 14f
            setTextColor(0xFF9DA7B3.toInt())
            gravity = Gravity.CENTER
            setPadding(0, (12 * dp).toInt(), 0, (12 * dp).toInt())
        }
        box.addView(overlayStage)
        overlayBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 1000 }
        box.addView(overlayBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        overlayRetry = Button(this).apply {
            text = "Retry"
            visibility = View.GONE
            setOnClickListener { startInstall() }
        }
        box.addView(overlayRetry)
        return box
    }

    // =========================================================================================
    // Install flow
    // =========================================================================================

    private fun startInstall() {
        if (installing) return
        installing = true
        overlay.visibility = View.VISIBLE
        overlayRetry.visibility = View.GONE
        overlayBar.isIndeterminate = true
        overlayStage.text = "Starting…"
        Thread({
            try {
                Installer(env).install { stage, fraction ->
                    runOnUiThread {
                        overlayStage.text = if (fraction < 0f) stage else "$stage — ${(fraction * 100).toInt().coerceIn(0, 100)}%"
                        if (fraction < 0f) overlayBar.isIndeterminate = true
                        else {
                            overlayBar.isIndeterminate = false
                            overlayBar.progress = (fraction * 1000f).toInt().coerceIn(0, 1000)
                        }
                    }
                }
                runOnUiThread {
                    installing = false
                    overlay.visibility = View.GONE
                    maybeStartFirstSession()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    installing = false
                    overlayBar.isIndeterminate = false
                    overlayBar.progress = 0
                    overlayStage.text = "Setup failed: ${e.message ?: e.javaClass.simpleName}\n\nCheck your connection and try again."
                    overlayRetry.visibility = View.VISIBLE
                }
            }
        }, "installer").start()
    }

    private fun runGitOperation(action: String, commitMessage: String? = null) {
        if (!env.isInstalled()) {
            gitSidebar.showStatusMessage("Linux environment is not installed")
            return
        }
        val svc = service ?: run {
            gitSidebar.showStatusMessage("Terminal service is unavailable")
            return
        }
        if (pendingGitOperation?.session?.isRunning == true) {
            Toast.makeText(this, "A Git operation is already running", Toast.LENGTH_SHORT).show()
            return
        }

        val projectPath = agentProfiles.active()?.projectPath?.takeIf { it.isNotBlank() } ?: "/root"
        val outputFile = java.io.File(env.rootfs, "root/.clydevibe/git-operation.out")
        val exitFile = java.io.File(env.rootfs, "root/.clydevibe/git-operation.exit")
        outputFile.parentFile?.mkdirs()
        outputFile.delete()
        exitFile.delete()

        val target = when (action) {
            "commit" -> {
                val message = commitMessage?.trim().orEmpty()
                if (message.isBlank()) {
                    gitSidebar.showStatusMessage("Enter a commit message first")
                    return
                }
                "git -C ${shellQuote(projectPath)} add -A && git -C ${shellQuote(projectPath)} commit -m ${shellQuote(message)}"
            }
            "push" -> "git -C ${shellQuote(projectPath)} push"
            "pull" -> "git -C ${shellQuote(projectPath)} pull --ff-only"
            "repos" -> "gh auth status >/dev/null 2>&1 && gh repo list --limit 100 --json nameWithOwner --jq '.[].nameWithOwner'"
            "clone" -> {
                val repository = commitMessage?.trim().orEmpty()
                if (!repository.matches(Regex("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+"))) {
                    gitSidebar.showStatusMessage("Select a valid owner/repository")
                    return
                }
                val projectsRoot = if (projectPath.endsWith("/projects")) projectPath else "/root/projects"
                val destination = "$projectsRoot/${repository.substringAfter('/')}"
                "mkdir -p ${shellQuote(projectsRoot)} && test ! -e ${shellQuote(destination)} && gh repo clone ${shellQuote(repository)} ${shellQuote(destination)} && echo CLYDEVIBE_CLONED_PATH=${shellQuote(destination)}"
            }
            else -> "mkdir -p ${shellQuote(projectPath)} && git -C ${shellQuote(projectPath)} status --short --branch"
        }
        val guestOutput = "/root/.clydevibe/git-operation.out"
        val guestExit = "/root/.clydevibe/git-operation.exit"
        val script = "mkdir -p /root/.clydevibe; ( $target ) > ${shellQuote(guestOutput)} 2>&1; result=\$?; printf '%s' \"\$result\" > ${shellQuote(guestExit)}; exit"

        val session = svc.createSession(SessionKind.SHELL, termView.gridCols, termView.gridRows)
        if (session == null) {
            gitSidebar.showStatusMessage("Could not start Git operation")
            return
        }
        session.userClosed = true
        pendingGitOperation = GitOperation(session, action, outputFile, exitFile)
        gitSidebar.showStatusMessage(when (action) {
            "commit" -> "Creating commit…"
            "push" -> "Pushing to remote…"
            "pull" -> "Pulling latest changes…"
            "repos" -> "Loading GitHub repositories…"
            "clone" -> "Cloning repository…"
            else -> "Refreshing Git status…"
        })
        refreshTabs()
        termView.postDelayed({
            if (session.isRunning) session.write(script + "\r")
        }, 750)
    }

    private fun finishGitOperation(session: TerminalSession, exitCode: Int) {
        val operation = pendingGitOperation?.takeIf { it.session === session } ?: return
        pendingGitOperation = null
        val output = runCatching { operation.outputFile.takeIf { it.isFile }?.readText()?.trim().orEmpty() }
            .getOrDefault("")
        val commandExit = runCatching { operation.exitFile.readText().trim().toInt() }.getOrDefault(exitCode)

        if (operation.action == "repos") {
            if (commandExit == 0) {
                gitSidebar.showRepositories(output.lines().map { it.trim() }.filter { it.matches(Regex("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")) })
            } else {
                gitSidebar.showStatusMessage("GitHub is not connected. Choose Connect GitHub, finish gh auth login, then refresh.")
            }
            return
        }

        if (operation.action == "status") {
            if (commandExit == 0) {
                val lines = output.lines()
                val branch = lines.firstOrNull()?.removePrefix("## ")?.substringBefore("...")?.ifBlank { "detached HEAD" }
                    ?: "no branch"
                val changes = lines.drop(1).filter { it.length >= 2 }
                val staged = changes.count { it[0] != ' ' && it[0] != '?' }
                val modified = changes.count { it[1] != ' ' || it.startsWith("??") }
                gitSidebar.updateStatus(branch, modified, staged)
                dashboardGitStatus?.text = "$branch · $modified modified · $staged staged"
            } else {
                val message = output.ifBlank { "Not a Git repository" }.take(180)
                gitSidebar.showStatusMessage(message)
                dashboardGitStatus?.text = message
            }
            return
        }

        if (commandExit == 0) {
            Toast.makeText(this, when (operation.action) {
                "commit" -> "Git commit created"
                "clone" -> "Repository cloned; opening project"
                "pull" -> "Git pull completed"
                else -> "Git push completed"
            }, Toast.LENGTH_SHORT).show()
            if (operation.action == "commit") gitSidebar.setCommitText("")
            if (operation.action == "clone") {
                val clonedPath = Regex("CLYDEVIBE_CLONED_PATH=([^\\r\\n]+)").find(output)?.groupValues?.get(1)?.trim()
                if (!clonedPath.isNullOrBlank()) {
                    val currentProfile = agentProfiles.active()
                    val updatedProfile = if (currentProfile != null) currentProfile.copy(projectPath = clonedPath)
                        else AgentProfile(name = clonedPath.substringAfterLast('/'), projectPath = clonedPath)
                    agentProfiles.save(updatedProfile)
                    agentProfiles.activeId = updatedProfile.id
                    refreshDashboardStats()
                    rebuildDashboardProfiles()
                    openProjectIde()
                }
            }
        } else {
            Toast.makeText(this, "Git ${operation.action} failed: ${output.take(160)}", Toast.LENGTH_LONG).show()
        }
        runGitOperation("status")
    }

    private var firstRunWizardShowing = false

    private fun maybeStartFirstSession() {
        val svc = service ?: return
        if (!env.isInstalled() || installing) return
        // Show onboarding after Ubuntu provisioning on the first app launch.
        // setupDone() is already true by this point for a fresh install, so it must
        // not be used to suppress the first-run workspace wizard.
        if (!env.firstRunComplete) {
            showFirstRunSetup()
            return
        }
        if (pendingExternalSession != null || pendingMalformedSessionRequest) {
            showPendingExternalLaunchReview()
            return
        }
        val defaultKind = runCatching { SessionKind.valueOf(env.defaultSessionKind) }.getOrDefault(SessionKind.OPENCODE)
        if (svc.sessions.isEmpty()) {
            val savedProfile = if (pendingKind == null) agentProfiles.active() else null
            if (savedProfile != null) {
                val profileKind = runCatching { SessionKind.valueOf(savedProfile.agent) }.getOrDefault(defaultKind)
                openSession(profileKind, workingDirectory = savedProfile.projectPath, profile = savedProfile)
            } else {
                openSession(pendingKind ?: defaultKind, workingDirectory = pendingWorkingDirectory)
            }
            pendingKind = null
            pendingWorkingDirectory = null
        } else {
            pendingKind?.let {
                openSession(it, workingDirectory = pendingWorkingDirectory)
                pendingKind = null
                pendingWorkingDirectory = null
            }
        }
        maybeStartAutomaticEnvironmentUpdate()
        gitSidebar.refreshStatus()
        showPendingExternalLaunchReview()
    }

    /** First-launch configuration is completed before the first agent session is launched. */
    private fun showFirstRunSetup() {
        if (firstRunWizardShowing || isFinishing) return
        firstRunWizardShowing = true
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((20 * dp).toInt(), (8 * dp).toInt(), (20 * dp).toInt(), (4 * dp).toInt())
            setBackgroundColor(0xFF0D141D.toInt())
        }
        fun field(label: String, value: String, hint: String, multiline: Boolean = false): EditText {
            panel.addView(TextView(this).apply {
                text = label
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(0xFF9BCFF0.toInt())
                setPadding(0, (10 * dp).toInt(), 0, (4 * dp).toInt())
            })
            return EditText(this).apply {
                setText(value)
                this.hint = hint
                textSize = 14f
                setSingleLine(!multiline)
                if (multiline) {
                    minLines = 3
                    maxLines = 5
                    gravity = Gravity.TOP
                    inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                }
                setPadding((10 * dp).toInt(), (9 * dp).toInt(), (10 * dp).toInt(), (9 * dp).toInt())
                background = roundedSurface(0xFF151F2A.toInt(), 9f)
                setTextColor(0xFFE7EEF6.toInt())
            }.also { panel.addView(it, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)) }
        }

        panel.addView(TextView(this).apply {
            text = "Configure your development workspace before opening the terminal. You can change these choices later in Settings."
            textSize = 13f
            setTextColor(0xFFB8C6D6.toInt())
        })
        val profileName = field("PROFILE NAME", "My workspace", "e.g. Android projects")
        val projectPath = field("PROJECT DIRECTORY", "/root/projects", "Absolute Linux path")
        panel.addView(TextView(this).apply {
            text = "DEFAULT CODING AGENT"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFF9BCFF0.toInt())
            setPadding(0, (12 * dp).toInt(), 0, (4 * dp).toInt())
        })
        val agent = android.widget.Spinner(this).apply {
            adapter = android.widget.ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                arrayOf("OpenCode 2 (recommended)", "Codex CLI", "Claude Code CLI", "Grok CLI", "Freebuff CLI", "Shell only"))
            setSelection(0)
        }
        panel.addView(agent, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val model = field("MODEL (OPTIONAL)", "", "Leave blank to use the agent default")
        val instructions = field("PROJECT INSTRUCTIONS (OPTIONAL)", "", "Shared instructions for this profile", multiline = true)
        val autoUpdates = android.widget.CheckBox(this).apply {
            text = "Automatically check for app and Linux tool updates"
            isChecked = env.autoUpdate
            setTextColor(0xFFD8E3EF.toInt())
            buttonTintList = android.content.res.ColorStateList.valueOf(0xFF69BFF0.toInt())
            setPadding(0, (10 * dp).toInt(), 0, 0)
        }
        panel.addView(autoUpdates)

        panel.addView(TextView(this).apply {
            text = "GITHUB ACCOUNT"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFF9BCFF0.toInt())
            setPadding(0, (14 * dp).toInt(), 0, (4 * dp).toInt())
        })
        val connectGitHub = CheckBox(this).apply {
            text = "Sign in to GitHub during setup"
            isChecked = true
            setTextColor(0xFFD8E3EF.toInt())
            buttonTintList = android.content.res.ColorStateList.valueOf(0xFF69BFF0.toInt())
        }
        panel.addView(connectGitHub)
        panel.addView(TextView(this).apply {
            text = "GitHub sign-in lets you browse your repositories, clone projects and pull changes. The secure GitHub CLI browser/device login opens after you save this setup. You can skip this and connect later from the Git section."
            textSize = 11f
            setTextColor(0xFF8293A6.toInt())
            setPadding(0, (2 * dp).toInt(), 0, (6 * dp).toInt())
        })

        panel.addView(TextView(this).apply {
            text = "Cloud storage and provider sign-in are optional and can be connected later from Settings → Cloud connections & storage. Your projects and agent profiles remain on this device."
            textSize = 11f
            setTextColor(0xFF8293A6.toInt())
            setPadding(0, (8 * dp).toInt(), 0, (6 * dp).toInt())
        })
        val scroll = android.widget.ScrollView(this).apply {
            isFillViewport = true
            addView(panel)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Welcome to ClydeVibe")
            .setView(scroll)
            .setCancelable(false)
            .setNegativeButton("Configure later") { _, _ ->
                Toast.makeText(this, "Workspace setup will appear again next time you open ClydeVibe.", Toast.LENGTH_LONG).show()
            }
            .setPositiveButton("Save and launch", null)
            .create()
        dialog.setOnDismissListener { firstRunWizardShowing = false }
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = profileName.text.toString().trim().ifBlank { "My workspace" }
                val pathValue = projectPath.text.toString().trim()
                if (!pathValue.startsWith("/") || pathValue.contains("\n") || pathValue.contains("\r")) {
                    projectPath.error = "Enter an absolute Linux path, such as /root/projects"
                    return@setOnClickListener
                }
                val kind = when (agent.selectedItemPosition) {
                    1 -> SessionKind.CODEX
                    2 -> SessionKind.CLAUDE
                    3 -> SessionKind.GROK
                    4 -> SessionKind.FREEBUFF
                    5 -> SessionKind.SHELL
                    else -> SessionKind.OPENCODE
                }
                val modelValue = model.text.toString().trim()
                AgentProfileRules.modelError(kind, modelValue)?.let { message ->
                    model.error = message
                    Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                env.defaultSessionKind = kind.name
                env.autoUpdate = autoUpdates.isChecked
                val profile = AgentProfile(
                    name = name,
                    agent = kind.name,
                    projectPath = pathValue,
                    model = modelValue,
                    instructions = instructions.text.toString().trim(),
                )
                agentProfiles.save(profile)
                agentProfiles.activeId = profile.id
                refreshDashboardStats()
                rebuildDashboardProfiles()
                env.firstRunComplete = true
                val shouldConnectGitHub = connectGitHub.isChecked
                dialog.dismiss()
                Toast.makeText(this, "Workspace configuration saved", Toast.LENGTH_SHORT).show()
                if (shouldConnectGitHub) {
                    // GitHub CLI stores credentials in the Ubuntu user environment;
                    // interactive browser/device login avoids collecting a token in the app.
                    openSession(SessionKind.SHELL, initCommand = "gh auth login --hostname github.com --git-protocol https\r")
                } else {
                    maybeStartFirstSession()
                }
            }
        }
        dialog.show()
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.92f).toInt(),
            (resources.displayMetrics.heightPixels * 0.88f).toInt(),
        )
    }

    private fun maybeStartAutomaticEnvironmentUpdate() {
        if (!env.autoUpdate || !env.isInstalled() || !env.setupDone()) return
        val day = 24L * 60L * 60L * 1000L
        if (System.currentTimeMillis() - env.lastEnvironmentUpdateMs < day) return
        // Only run when an agent session is active (not during setup-only shell use).
        val svc = service ?: return
        if (svc.sessions.none { it.kind != SessionKind.SHELL && !it.userClosed }) return
        env.lastEnvironmentUpdateMs = System.currentTimeMillis()
        // Run quietly in a background shell tab without stealing focus.
        openSession(SessionKind.SHELL, makeCurrent = false, initCommand = "clydevibe-update; exit\r")
        Toast.makeText(this, "Updating packages in background…", Toast.LENGTH_SHORT).show()
    }

    // =========================================================================================
    // Sessions & tabs
    // =========================================================================================

    private fun openSession(kind: SessionKind, makeCurrent: Boolean = true, initCommand: String? = null, workingDirectory: String? = null, profile: AgentProfile? = null) {
        if (profile != null && (service == null || !env.isInstalled())) {
            Toast.makeText(this, "Wait for Ubuntu to be ready, then launch the profile again.", Toast.LENGTH_LONG).show()
            return
        }
        val svc = service ?: run { pendingKind = kind; pendingInitCommand = initCommand; pendingWorkingDirectory = workingDirectory; return }
        if (!env.isInstalled()) { pendingKind = kind; pendingInitCommand = initCommand; pendingWorkingDirectory = workingDirectory; return }
        if (makeCurrent) suppressAutoOpen = false
        val s = svc.createSession(kind, termView.gridCols, termView.gridRows, workingDirectory ?: "/root",
            remoteLaunchRequiresReview = initCommand?.startsWith("ssh ") == true, profileInstructions = profile?.instructions,
            profileCommand = profile?.let { selected -> { path -> profileLaunchCommand(selected, path) } })
        if (s == null) {
            Toast.makeText(this, "Could not start a session", Toast.LENGTH_LONG).show()
            return
        }
        if (initCommand != null) {
            // Background/one-shot commands should not leave an empty tab behind on exit.
            s.userClosed = true
            termView.postDelayed({
                if (s.isRunning) s.write(initCommand)
            }, 750)
        }
        if (makeCurrent || current == null || current?.isRunning != true) {
            current = s
            attachCurrent()
        } else {
            refreshTabs()
        }
    }

    private fun attachCurrent() {
        if (splitSession === current) {
            splitSession = null
            service?.setSplitSession(null)
        }
        service?.setActiveSession(current)
        termView.session = current
        focusedTerminalView = termView
        if (::extraKeys.isInitialized) extraKeys.setTerminalView(termView)
        renderSplitTerminal()
        updateStatusBar()
        refreshTabs()
        termView.requestFocus()
        val physicalKeyboard = resources.configuration.keyboard != Configuration.KEYBOARD_NOKEYS
        if (physicalKeyboard) termView.hideKeyboard()
    }

    private fun setSplitTerminalSession(session: TerminalSession?) {
        val selected = session?.takeIf { it !== current && it in (service?.sessions ?: emptyList()) && !it.userClosed }
        splitSession = selected
        service?.setSplitSession(selected)
        renderSplitTerminal()
    }

    private fun refreshSplitTerminal() {
        val selected = splitSession
        if (selected != null && (selected !in (service?.sessions ?: emptyList()) || selected.userClosed || selected === current)) {
            splitSession = null
            service?.setSplitSession(null)
        }
        renderSplitTerminal()
    }

    private fun renderSplitTerminal() {
        if (!::terminalPanes.isInitialized) return
        val secondary = splitSession?.takeIf { it !== current && !it.userClosed }
        terminalPanes.removeAllViews()
        if (secondary == null) {
            splitTerminalView?.session = null
            focusedTerminalView = termView
            terminalPanes.addView(termView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            return
        }

        termView.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
        terminalPanes.addView(termView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        terminalPanes.addView(View(this).apply { setBackgroundColor(0xFF26313D.toInt()) },
            LinearLayout.LayoutParams((1 * dp).toInt().coerceAtLeast(1), ViewGroup.LayoutParams.MATCH_PARENT))

        val pane = splitPaneContainer ?: LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF0B0F14.toInt())
        }.also { splitPaneContainer = it }
        pane.removeAllViews()
        val header = splitPaneTitle ?: TextView(this).apply {
            textSize = 11f
            setTextColor(0xFF9FB2C5.toInt())
            setPadding((8 * dp).toInt(), 0, (8 * dp).toInt(), 0)
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(0xFF121B25.toInt())
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }.also { splitPaneTitle = it }
        header.text = "SPLIT  ·  ${secondary.kind.label}  ·  ${secondary.displayTitle}"
        pane.addView(header, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (28 * dp).toInt()))
        val secondaryView = splitTerminalView ?: TerminalView(this).apply {
            callbacks = this@MainActivity
            fontSizeSp = env.fontSizeSp
            onFocusChangeListener = View.OnFocusChangeListener { _, hasFocus -> if (hasFocus) focusedTerminalView = this }
        }.also { splitTerminalView = it }
        if (secondaryView.session !== secondary) secondaryView.session = secondary
        pane.addView(secondaryView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        terminalPanes.addView(pane, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
    }

    private fun showSplitTerminalDialog() {
        val svc = service
        if (svc == null) {
            Toast.makeText(this, "Terminal service is not ready.", Toast.LENGTH_SHORT).show()
            return
        }
        val candidates = svc.sessions.filter { it !== current && !it.userClosed }
        val labels = candidates.map { "${it.kind.label} · ${it.displayTitle} · ${it.workspaceName}" }.toMutableList()
        val createIndex = labels.size
        labels.add("New independent shell session…")
        val closeIndex = if (splitSession != null) labels.size.also { labels.add("Close split pane (keep session running)") } else -1
        AlertDialog.Builder(this)
            .setTitle(if (splitSession == null) "Choose second terminal" else "Change split terminal")
            .setItems(labels.toTypedArray()) { _, which ->
                when {
                    which < candidates.size -> setSplitTerminalSession(candidates[which])
                    which == createIndex -> {
                        val kind = SessionKind.SHELL
                        val directory = current?.workingDirectory ?: "/root"
                        val created = svc.createSession(kind, termView.gridCols.coerceIn(20, 300), termView.gridRows.coerceIn(5, 200), directory)
                        if (created == null) Toast.makeText(this, "Could not start the second terminal.", Toast.LENGTH_SHORT).show()
                        else setSplitTerminalSession(created)
                    }
                    which == closeIndex -> setSplitTerminalSession(null)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun switchAdjacentTab(delta: Int) {
        val list = service?.sessions?.filterNot { it.userClosed } ?: return
        if (list.isEmpty()) return
        val idx = list.indexOf(current).let { if (it < 0) 0 else it }
        val size = list.size
        val next = ((idx + delta) % size + size) % size
        current = list[next]
        attachCurrent()
    }

    private fun refreshTabs() {
        updateStatusBar()
        refreshDashboardStats()
        val svc = service
        tabsRow.removeAllViews()
        val list = svc?.sessions?.filterNot { it.userClosed } ?: return
        for ((i, s) in list.withIndex()) {
            val tab = TextView(this).apply {
                val prefix = when (s.kind) {
                    SessionKind.OPENCODE -> "OC"
                    SessionKind.CODEX -> "CX"
                    SessionKind.CLAUDE -> "CL"
                    SessionKind.GROK -> "GK"
                    SessionKind.FREEBUFF -> "FB"
                    SessionKind.SHELL -> "SH"
                }
                val active = s === current
                val dot = if (s.isRunning) "●" else "○"
                val suffix = if (!s.isRunning) " · exited" else if (s.restoredFromProfile) " · fresh" else ""
                text = "$dot  ${i + 1} $prefix  ${s.title}$suffix"
                maxEms = 18
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                textSize = 12.5f
                typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                gravity = Gravity.CENTER
                setTextColor(
                    when {
                        !s.isRunning -> 0xFFD5A64A.toInt()
                        active -> 0xFFEAF6FF.toInt()
                        else -> 0xFF9EADBD.toInt()
                    },
                )
                background = roundedSurface(
                    if (active) 0xFF1A2A38.toInt() else 0xFF151C25.toInt(),
                    10f,
                    if (active) 0xFF31536B.toInt() else null,
                )
                setPadding((12 * dp).toInt(), 0, (12 * dp).toInt(), 0)
                contentDescription = "Tab ${i + 1} ${s.title}, ${if (s.isRunning) "running" else "exited"}"
                tooltipText = "${s.kind.label}: ${s.title}${if (s.isRunning) " (running)" else " (exited)"}. Click to switch; long-press for tab actions."
                setOnClickListener {
                    if (current === s) showTabMenu(s, this) else { current = s; attachCurrent() }
                }
                setOnLongClickListener { showTabMenu(s, it); true }
            }
            val params = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (38 * dp).toInt())
            params.setMargins((3 * dp).toInt(), 0, (3 * dp).toInt(), 0)
            tabsRow.addView(tab, params)
        }
        refreshSessionRail()
    }

    private fun refreshSessionRail() {
        if (!isDesktopLayout || !::sessionRail.isInitialized) return
        sessionRail.removeAllViews()
        val sessions = service?.sessions?.filterNot { it.userClosed } ?: return
        sessions.forEachIndexed { index, session ->
            val active = session === current
            val kind = when (session.kind) {
                SessionKind.OPENCODE -> "OPENCODE"
                SessionKind.CODEX -> "CODEX"
                SessionKind.CLAUDE -> "CLAUDE"
                SessionKind.GROK -> "GROK"
                SessionKind.FREEBUFF -> "FREEBUFF"
                SessionKind.SHELL -> "SHELL"
            }
            val item = TextView(this).apply {
                text = (if (session.isRunning) "●  " else "○  ") +
                    (index + 1).toString() + "  " + kind + "\n" + session.title +
                    (if (!session.isRunning) "  · exited" else if (session.restoredFromProfile) "  · fresh process" else "")
                textSize = 11.5f
                maxLines = 3
                gravity = Gravity.CENTER_VERTICAL
                setTextColor(when {
                    !session.isRunning -> 0xFFD5A64A.toInt()
                    active -> 0xFFEAF6FF.toInt()
                    else -> 0xFF9EADBD.toInt()
                })
                background = roundedSurface(
                    if (active) 0xFF1A2A38.toInt() else 0xFF151C25.toInt(),
                    10f,
                    if (active) 0xFF31536B.toInt() else null,
                )
                setPadding((10 * dp).toInt(), (9 * dp).toInt(), (7 * dp).toInt(), (9 * dp).toInt())
                isClickable = true
                isFocusable = true
                tooltipText = "$kind session: ${session.title}${if (session.isRunning) " (running)" else " (exited)"}. Click to switch; long-press for tab actions."
                setOnClickListener {
                    current = session
                    attachCurrent()
                }
                setOnLongClickListener { showTabMenu(session, it); true }
            }
            val params = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            params.setMargins(0, (2 * dp).toInt(), 0, (2 * dp).toInt())
            sessionRail.addView(item, params)
        }
    }

    private fun showTabMenu(s: TerminalSession, anchor: View) {
        val m = PopupMenu(this, anchor)
        m.menu.add(0, 1, 0, "Rename tab")
        m.menu.add(0, 2, 1, "Duplicate tab")
        m.menu.add(0, 4, 2, "Restart tab")
        m.menu.add(0, 5, 3, "Close other tabs")
        m.menu.add(0, 3, 4, "Close tab")
        m.setOnMenuItemClickListener {
            when (it.itemId) {
                1 -> renameTab(s)
                2 -> openSession(s.kind)
                4 -> {
                    val kind = s.kind
                    service?.closeSession(s)
                    termView.postDelayed({ openSession(kind) }, 150)
                }
                5 -> {
                    val svc = service ?: return@setOnMenuItemClickListener true
                    svc.sessions.filter { it !== s }.forEach { svc.closeSession(it) }
                    current = s
                    attachCurrent()
                }
                3 -> service?.closeSession(s)
            }
            true
        }
        m.show()
    }

    private fun renameTab(s: TerminalSession) {
        val input = EditText(this).apply {
            setText(s.title)
            setSelection(text.length)
            setHint("Tab name")
        }
        val padding = (16 * dp).toInt()
        input.setPadding(padding, padding / 2, padding, padding / 2)
        AlertDialog.Builder(this)
            .setTitle("Rename tab")
            .setView(input)
            .setPositiveButton("Rename") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty()) {
                    s.title = name
                    refreshTabs()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showNewMenu(anchor: View) {
        val m = PopupMenu(this, anchor)
        SessionKind.menuOrder.forEach { kind ->
            val title = if (kind == SessionKind.SHELL) "New shell" else "New ${kind.displayName} tab"
            m.menu.add(title).setOnMenuItemClickListener { openSession(kind); true }
        }
        val defaults = m.menu.addSubMenu("Set default session")
        SessionKind.menuOrder.forEach { kind ->
            defaults.add(kind.displayName).setOnMenuItemClickListener {
                env.defaultSessionKind = kind.name
                Toast.makeText(this, "Default: ${kind.displayName}", Toast.LENGTH_SHORT).show()
                true
            }
        }
        m.show()
    }

    private fun currentWorkspaceGuidance(): dev.clydevibe.ui.WorkspaceGuidance.Next =
        dev.clydevibe.ui.WorkspaceGuidance.next(
            env.isInstalled(),
            agentProfiles.active()?.projectPath?.isNotBlank() == true,
            service?.sessions?.any { it.kind != SessionKind.SHELL && it.isRunning && !it.userClosed } == true
        )

    private fun openWorkspaceGuidance(next: dev.clydevibe.ui.WorkspaceGuidance.Next) {
        when (next) {
            dev.clydevibe.ui.WorkspaceGuidance.Next.SETUP -> showSettingsDialog()
            dev.clydevibe.ui.WorkspaceGuidance.Next.PROJECT -> showFirstRunSetup()
            dev.clydevibe.ui.WorkspaceGuidance.Next.SESSION -> {
                val profile = agentProfiles.active()
                val kind = runCatching { SessionKind.valueOf(profile?.agent ?: env.defaultSessionKind) }
                    .getOrDefault(SessionKind.OPENCODE)
                openSession(kind, workingDirectory = profile?.projectPath, profile = profile)
            }
            dev.clydevibe.ui.WorkspaceGuidance.Next.REVIEW -> showAgentOperationsCenter()
        }
    }

    private fun showWorkspaceHelp() {
        val next = currentWorkspaceGuidance()
        val dismissed = env.prefs.getBoolean("workspace_guidance_dismissed", false)
        val dialog = AlertDialog.Builder(this)
            .setTitle("Workspace help")
            .setMessage(dev.clydevibe.ui.WorkspaceGuidance.explanation(next) +
                "\n\nGuidance uses local workspace state. Actions open the usual controls.")
            .setPositiveButton(dev.clydevibe.ui.WorkspaceGuidance.title(next)) { _, _ -> openWorkspaceGuidance(next) }
            .setNegativeButton("Close", null)
        if (dismissed) dialog.setNeutralButton("Show guidance") { _, _ ->
            env.prefs.edit().putBoolean("workspace_guidance_dismissed", false).apply()
            refreshWorkspaceGuidance()
            Toast.makeText(this, "Workspace guidance restored", Toast.LENGTH_SHORT).show()
        }
        dialog.show()
    }

    private fun showMainMenu(anchor: View) {
        val scroll = android.widget.ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(0xFF0D141D.toInt())
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * dp).toInt(), (4 * dp).toInt(), (16 * dp).toInt(), (16 * dp).toInt())
        }
        val dialog = AlertDialog.Builder(this).setTitle("ClydeVibe menu").setView(scroll)
            .setNegativeButton("Done", null).create()

        fun section(title: String, subtitle: String? = null) {
            content.addView(TextView(this).apply {
                text = title.uppercase()
                textSize = 11f
                letterSpacing = 0.1f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(0xFF83CFFF.toInt())
                setPadding((3 * dp).toInt(), (15 * dp).toInt(), 0, (5 * dp).toInt())
            })
            if (subtitle != null) content.addView(TextView(this).apply {
                text = subtitle
                textSize = 11f
                setTextColor(0xFF8293A6.toInt())
                setPadding((3 * dp).toInt(), 0, 0, (5 * dp).toInt())
            })
        }
        fun action(label: String, description: String, id: Int) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding((12 * dp).toInt(), (9 * dp).toInt(), (12 * dp).toInt(), (9 * dp).toInt())
                background = roundedSurface(0xFF151F2A.toInt(), 10f)
                isClickable = true
                isFocusable = true
                tooltipText = description
                setOnClickListener {
                    dialog.dismiss()
                    when (id) {
                38 -> openProjectIde()
                39 -> openLinuxDesktop()
                40 -> showSshConnectionDialog()
                41 -> showRdpConnectionDialog()
                42 -> startActivity(Intent(this@MainActivity, ObdWorkbenchActivity::class.java))
                43 -> toggleHeyClydeListener()
                44 -> startActivity(Intent(this@MainActivity, CalibrationWorkbenchActivity::class.java))
                48 -> showSplitTerminalDialog()
                49 -> exportTerminalTranscript()
                50 -> addTerminalBookmark()
                51 -> showTerminalBookmarks()
                47 -> {
                    val project = agentProfiles.active()?.projectPath?.takeIf { it.isNotBlank() } ?: "/root"
                    startActivity(Intent(this@MainActivity, EnvironmentWorkbenchActivity::class.java)
                        .putExtra(EnvironmentWorkbenchActivity.EXTRA_PROJECT, project))
                }
                46 -> {
                    val project = agentProfiles.active()?.projectPath?.takeIf { it.isNotBlank() } ?: "/root"
                    startActivity(Intent(this@MainActivity, DatabaseWorkbenchActivity::class.java)
                        .putExtra(DatabaseWorkbenchActivity.EXTRA_PROJECT, project))
                }
                45 -> {
                    val project = agentProfiles.active()?.projectPath?.takeIf { it.isNotBlank() } ?: "/root"
                    startActivity(Intent(this@MainActivity, ApiWorkbenchActivity::class.java)
                        .putExtra(ApiWorkbenchActivity.EXTRA_PROJECT, project))
                }
                52 -> showWorkspaceHelp()
                53 -> showTaskInbox()
                54 -> showAgentOperationsCenter()
                55 -> showAgentActivityTimeline()
                37 -> showKeyboardShortcuts()
                36 -> showSettingsDialog()
                1 -> activeTerminalView().pasteFromClipboard()
                2 -> changeFont(+1f)
                3 -> changeFont(-1f)
                22 -> { termView.fontSizeSp = 14f; splitTerminalView?.fontSizeSp = 14f; env.fontSizeSp = 14f }
                19 -> activeTerminalView().sendRaw("\u0003")
                20 -> activeTerminalView().sendRaw("\u000c")
                23 -> activeTerminalView().selectAll()
                24 -> shareTerminalText()
                31 -> activeTerminalView().showKeyboard()
                18 -> updateEverything()
                6 -> requestStorage()
                29 -> { activeTerminalView().session?.emulator?.clearScrollback(); Toast.makeText(this@MainActivity, "Scrollback cleared", Toast.LENGTH_SHORT).show() }
                33 -> { activeTerminalView().session?.emulator?.let { it.clearScreen(); it.clearScrollback() }; Toast.makeText(this@MainActivity, "Screen and scrollback cleared", Toast.LENGTH_SHORT).show() }
                25 -> confirmCloseAllTabs()
                9 -> showAbout()
                12 -> showExternalDevices()
                21 -> showSessionInfo()
                35 -> copyDiagnostics()
                13 -> showFindDialog()
                32 -> showSendTextDialog()
                14 -> { activeTerminalView().copyAll(); Toast.makeText(this@MainActivity, "Terminal text copied", Toast.LENGTH_SHORT).show() }
                34 -> { copyVisibleScreen(activeTerminalView()); Toast.makeText(this@MainActivity, "Visible screen copied", Toast.LENGTH_SHORT).show() }
                15 -> activeTerminalView().scrollToTop()
                16 -> activeTerminalView().scrollToBottom()
                    }
                }
            }
            row.addView(TextView(this).apply {
                text = label
                textSize = 13f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setTextColor(0xFFE7EEF6.toInt())
            })
            row.addView(TextView(this).apply {
                text = description
                textSize = 10.5f
                setTextColor(0xFF91A1B3.toInt())
                setPadding(0, (2 * dp).toInt(), 0, 0)
            })
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.bottomMargin = (5 * dp).toInt()
            content.addView(row, lp)
        }

        section("Workspace destinations")
        action(WorkspaceUxPolicy.Destination.WORK.label, "Open queued tasks, prerequisites and artifacts.", 53)
        action(WorkspaceUxPolicy.Destination.AGENTS.label, "Manage providers, sessions and handoffs.", 54)
        action(WorkspaceUxPolicy.Destination.ACTIVITY.label, "Review the agent activity timeline.", 55)
        section("Workspace", "Projects, desktop and remote connections")
        action("Project IDE", "Browse projects and preview files.", 38)
        action("LXQt desktop", "Open the optional desktop in its own window.", 39)
        action("Connect via SSH", "Open a remote shell connection.", 40)
        action("Connect via RDP", "Open a remote desktop connection.", 41)
        section("Vehicle development", "Connect a supported OBD-II adapter before opening diagnostics")
        action("OBD-II workbench", "Read live vehicle data and diagnostic trouble codes.", 42)
        action(if (HeyClydeWakeService.isEnabled(this)) "Disable Hey Clyde" else "Enable Hey Clyde", "Opt-in wake phrase listener with a persistent microphone notification.", 43)
        action("Calibration workbench", "Inspect and compare ECU/TCU image files without writing to a vehicle.", 44)
        section("API development", "Build and save HTTP requests for the active project")
        action("API workbench", "Send HTTP requests, inspect responses, and save project collections.", 45)
        action("Database browser", "Browse project SQLite files with read-only SQL queries.", 46)
        action("Environment & toolchains", "Diagnose Ubuntu and install optional developer toolchains.", 47)
        section("Terminal", "Independent PTY panes, input, selection and screen controls")
        action("Split terminal…", "Show a second independent terminal or agent session beside the current one.", 48)
        action("Paste", "Paste clipboard text into the terminal.", 1)
        action("Find in terminal", "Search the current terminal buffer.", 13)
        action("Send text…", "Send a block of text to the active session.", 32)
        action("Show keyboard", "Open the Android on-screen keyboard.", 31)
        action("Select all", "Select terminal text for copying.", 23)
        action("Copy visible screen", "Copy the current visible terminal screen.", 34)
        action("Copy all terminal text", "Copy the terminal buffer.", 14)
        action("Save terminal transcript…", "Export bounded terminal scrollback to a text file.", 49)
        action("Bookmark this position…", "Save a named reference to the current scrollback position.", 50)
        action("Terminal bookmarks…", "Jump to or remove saved scrollback references.", 51)
        action("Share terminal text", "Share terminal output with another app.", 24)
        action("Send Ctrl+C", "Send an interrupt to the active process.", 19)
        action("Clear screen", "Clear the visible terminal screen.", 20)
        action("Scroll to top", "Move to the start of terminal history.", 15)
        action("Scroll to bottom", "Return to the newest terminal output.", 16)
        section("Sessions & app", "Session controls, settings and support")
        action("Hardware keyboard shortcuts", "View available keyboard shortcuts.", 37)
        action("Close all tabs", "Close every terminal session.", 25)
        action("Session info", "Inspect the active session and terminal dimensions.", 21)
        action("Update everything now", "Update installed tools and check for app updates.", 18)
        action("Grant storage access", "Allow access to shared Android storage.", 6)
        action("External devices", "Manage USB and Bluetooth serial devices.", 12)
        action("Copy diagnostics", "Copy device and runtime details.", 35)
        action("Settings", "Open appearance, Linux, agent and device settings.", 36)
        action("Workspace help", "Find the next workspace action or restore dismissed guidance.", 52)
        action("About ClydeVibe", "View version and open-source runtime information.", 9)
        scroll.addView(content)
        dialog.show()
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.9f).toInt(),
            (resources.displayMetrics.heightPixels * 0.84f).toInt(),
        )
    }

    /**
     * Dedicated settings hub. Quick terminal actions remain in the overflow menu;
     * persistent preferences and environment/device management live here.
     */
    private fun showSettingsDialog() {
        val settingsHost = FrameLayout(this).apply {
            setBackgroundColor(0xFF0D141D.toInt())
        }
        val categories = listOf(
            "Getting started", "Appearance", "Terminal & input", "Linux environment",
            "Developer workspace", "AI context", "AI agents", "Devices", "App & support"
        )
        val categoryPages = linkedMapOf<String, Pair<android.widget.ScrollView, LinearLayout>>()
        categories.forEach { category ->
            val pageContent = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding((18 * dp).toInt(), (8 * dp).toInt(), (18 * dp).toInt(), (22 * dp).toInt())
            }
            val pageScroll = android.widget.ScrollView(this).apply {
                isFillViewport = true
                visibility = if (category == "Getting started") View.VISIBLE else View.GONE
                setBackgroundColor(0xFF0D141D.toInt())
                addView(pageContent)
            }
            categoryPages[category] = pageScroll to pageContent
            settingsHost.addView(pageScroll, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            ))
        }
        var content = categoryPages.getValue("Getting started").second
        fun categoryFor(title: String) = when (title) {
            "Getting started" -> "Getting started"
            "Appearance" -> "Appearance"
            "Terminal & input" -> "Terminal & input"
            "Linux environment" -> "Linux environment"
            "Developer workspace" -> "Developer workspace"
            "AI context" -> "AI context"
            "AI agents" -> "AI agents"
            "Devices" -> "Devices"
            "App & support" -> "App & support"
            else -> "App & support"
        }
        fun section(title: String, subtitle: String? = null) {
            content = categoryPages.getValue(categoryFor(title)).second
            val heading = TextView(this).apply {
                text = title.uppercase()
                textSize = 11f
                letterSpacing = 0.12f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(0xFF83CFFF.toInt())
                setPadding((2 * dp).toInt(), (15 * dp).toInt(), 0, (5 * dp).toInt())
            }
            content.addView(heading)
            if (subtitle != null) content.addView(TextView(this).apply {
                text = subtitle
                textSize = 12f
                setTextColor(0xFF8293A6.toInt())
                setPadding((2 * dp).toInt(), 0, 0, (7 * dp).toInt())
            })
        }

        fun row(title: String, description: String? = null, action: () -> Unit) {
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding((12 * dp).toInt(), (8 * dp).toInt(), (10 * dp).toInt(), (8 * dp).toInt())
                background = android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT)
                isClickable = true
                isFocusable = true
                tooltipText = description ?: title
                setOnClickListener { action() }
            }
            item.addView(TextView(this).apply {
                text = title
                textSize = 13.5f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setTextColor(0xFFE7EEF6.toInt())
            })
            if (description != null) item.addView(TextView(this).apply {
                text = description
                textSize = 11f
                setTextColor(0xFF91A1B3.toInt())
                setPadding(0, (3 * dp).toInt(), 0, 0)
            })
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.bottomMargin = (1 * dp).toInt()
            content.addView(item, lp)
            content.addView(View(this).apply { setBackgroundColor(0xFF263442.toInt()) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (1 * dp).toInt()))
        }

        fun toggle(title: String, description: String, checked: Boolean, enabled: Boolean = true, changed: (Boolean) -> Unit) {
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding((12 * dp).toInt(), (7 * dp).toInt(), (8 * dp).toInt(), (7 * dp).toInt())
                background = android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT)
                isEnabled = enabled
            }
            val labels = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            labels.addView(TextView(this).apply {
                text = title
                textSize = 13.5f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setTextColor(if (enabled) 0xFFE7EEF6.toInt() else 0xFF7A8A9B.toInt())
            })
            labels.addView(TextView(this).apply {
                text = description
                textSize = 11f
                setTextColor(if (enabled) 0xFF91A1B3.toInt() else 0xFF667789.toInt())
                setPadding(0, (2 * dp).toInt(), 0, 0)
            })
            item.addView(labels, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            item.addView(Switch(this).apply {
                isChecked = checked
                isEnabled = enabled
                contentDescription = title
                tooltipText = description
                setOnCheckedChangeListener { _, value -> changed(value) }
            })
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.bottomMargin = (1 * dp).toInt()
            content.addView(item, lp)
            content.addView(View(this).apply { setBackgroundColor(0xFF263442.toInt()) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (1 * dp).toInt()))
        }

        section("Getting started", "Reopen the guided workspace configuration at any time.")
        row("Recover saved sessions", "Retry unattached launch profiles or forget their saved metadata.") { showRecoveryProfiles() }
        row("Terminal workspaces", "Manage attached terminals and pending profiles across named groups.") { showWorkspaceManager() }
        row("Workspace setup", "Configure your default agent, project directory, model, reusable instructions and update preferences.") {
            showFirstRunSetup()
        }

        section("Appearance", "Tune the terminal display.")
        val fontRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((14 * dp).toInt(), (8 * dp).toInt(), (8 * dp).toInt(), (8 * dp).toInt())
            background = android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT)
        }
        val fontInfo = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fontInfo.addView(TextView(this).apply {
            text = "Terminal font size"
            textSize = 14f
            setTextColor(0xFFE7EEF6.toInt())
        })
        val fontValue = TextView(this).apply {
            text = "${termView.fontSizeSp.toInt()} sp"
            textSize = 12f
            setTextColor(0xFF91A1B3.toInt())
        }
        fontInfo.addView(fontValue)
        fontRow.addView(fontInfo, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        fun fontButton(label: String, delta: Float) = TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            minWidth = (36 * dp).toInt()
            minHeight = (34 * dp).toInt()
            setPadding((6 * dp).toInt(), 0, (6 * dp).toInt(), 0)
            textSize = 13f
            setTextColor(0xFFB8C6D6.toInt())
            background = android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT)
            isClickable = true
            isFocusable = true
            tooltipText = when (label) {
                "−" -> "Decrease terminal font size."
                "+" -> "Increase terminal font size."
                else -> "Reset terminal font size."
            }
            setOnClickListener {
                if (delta == 0f) { termView.fontSizeSp = 14f; env.fontSizeSp = 14f }
                else changeFont(delta)
                fontValue.text = "${termView.fontSizeSp.toInt()} sp"
            }
        }
        fontRow.addView(fontButton("−", -1f))
        fontRow.addView(fontButton("+", 1f))
        fontRow.addView(fontButton("Reset", 0f))
        val fontLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        fontLp.bottomMargin = (7 * dp).toInt()
        content.addView(fontRow, fontLp)

        section("Terminal & input")
        toggle(
            "Show extra keys row",
            if (shouldShowPhoneExtraKeys()) "Keep the on-screen Esc, Ctrl, Alt and navigation keys visible."
            else "Opt-in on tablets and DeX; hidden by default so hardware keyboards get the full canvas.",
            if (shouldShowPhoneExtraKeys()) env.showExtraKeys else env.showExtraKeysInDesktop,
        ) {
            if (shouldShowPhoneExtraKeys()) env.showExtraKeys = it else env.showExtraKeysInDesktop = it
            refreshExtraKeys()
        }
        toggle("Vibrate on terminal bell", "Haptic feedback when a terminal bell is received.", env.vibrateOnBell) {
            env.vibrateOnBell = it
        }
        toggle("Keep screen awake", "Prevent the display from sleeping while ClydeVibe is open.", env.keepScreenOn) {
            env.keepScreenOn = it
            applyKeepScreenOn()
        }
        toggle("Keep CPU awake", "Hold a wake lock while terminal sessions are running.", env.keepAwake) {
            env.keepAwake = it
            service?.refreshWakeLock()
        }
        row("Show on-screen keyboard", "Open the Android keyboard for text entry.") { termView.showKeyboard() }
        row("Configure hardware keyboard shortcuts", "Customize Ctrl-based IDE shortcuts for your keyboard and DeX workflow.") { showKeyboardShortcutEditor() }
        row("Clear terminal scrollback", "Remove scrollback history for the current session.") {
            current?.emulator?.clearScrollback()
            Toast.makeText(this, "Scrollback cleared", Toast.LENGTH_SHORT).show()
        }
        row("Reset terminal state", "Reset the current terminal screen and modes.") {
            current?.emulator?.reset()
            Toast.makeText(this, "Terminal reset", Toast.LENGTH_SHORT).show()
        }

        section("Linux environment", "Runtime options apply to newly opened sessions.")
        toggle("PRoot seccomp acceleration", "Experimental performance option; applies to new tabs.", env.useSeccomp) {
            env.useSeccomp = it
        }
        row("Grant shared storage access", "Allow the Linux environment to access /sdcard.") { requestStorage() }
        row("Run environment setup again", "Repair or refresh installed Linux tools without deleting your home folder.") {
            termView.sendRaw("clydevibe-setup\r")
            Toast.makeText(this, "Environment setup started in the current terminal", Toast.LENGTH_SHORT).show()
        }
        row("Reset Linux environment…", "Delete the Linux environment, projects and agent sign-ins, then reinstall.") { confirmReset() }

        section("Developer workspace", "Build software, manage source code, and connect AI tooling.")
        row("On-device project testing", "Detect the current project's toolchain, check available build tools, and run its tests or build inside Ubuntu/PRoot.") {
            val project = agentProfiles.active()?.projectPath?.let { "cd ${shellQuote(it)} && " } ?: ""
            openSession(SessionKind.SHELL, initCommand = project + "clydevibe-test detect; clydevibe-test doctor\r")
        }
        row("Project extensions & plugins", "Create, install, enable, disable and explicitly run local extensions. Review code before enabling.") {
            val project = agentProfiles.active()?.projectPath?.let { "cd ${shellQuote(it)} && " } ?: ""
            openSession(SessionKind.SHELL, initCommand = project + "clydevibe-plugin list\r")
        }
        row("Open developer tool manager", "Browse and install optional language, editor, database and DevOps tool packs.") {
            openSession(SessionKind.SHELL, initCommand = "clydevibe-tools list\r")
        }
        row("Project profiles", "Save and apply reusable tool-pack profiles per project without storing credentials.") {
            val project = agentProfiles.active()?.projectPath?.let { "cd ${shellQuote(it)} && " } ?: ""
            openSession(SessionKind.SHELL, initCommand = project + "clydevibe-profile help\r")
        }
        row("Local and remote LLM setup", "Connect LM Studio or run a local llama.cpp model.") {
            openSession(SessionKind.SHELL, initCommand = "clydevibe-llm help\r")
        }
        row("MCP servers and agent skills", "Configure MCP tools and create reusable project skills.") {
            openSession(SessionKind.SHELL, initCommand = "clydevibe-mcp list; clydevibe-skill list\r")
        }
        row("Git and GitHub", "Open a shell with Git and GitHub CLI status.") {
            openSession(SessionKind.SHELL, initCommand = "git --version; gh auth status\r")
        }
        val activeProjectPath = agentProfiles.active()?.projectPath
        row("Git checkpoints & recovery", "Save a reversible snapshot before agent edits, inspect diffs and restore a checkpoint.") {
            val cd = activeProjectPath?.let { "cd ${shellQuote(it)} && " } ?: ""
            openSession(SessionKind.SHELL, initCommand = cd + "clydevibe-git status\r")
        }
        row("Cloud connections & storage", "Guided provider setup, connection checks, project backup and restore.") {
            openSession(SessionKind.SHELL, initCommand = "clydevibe-cloud wizard\r")
        }

        section("AI context", "Reduce prompt usage by summarizing older conversation history.")
        row("Compact active agent chat", "Send /compact to the current OpenCode, Codex, Claude Code, Grok or Freebuff session. This asks the agent to summarize older context and continue with a smaller history.") {
            when (current?.kind) {
                SessionKind.OPENCODE, SessionKind.CODEX, SessionKind.CLAUDE, SessionKind.GROK, SessionKind.FREEBUFF -> {
                    termView.sendRaw("/compact\r")
                    Toast.makeText(this, "Context compaction requested", Toast.LENGTH_SHORT).show()
                }
                else -> Toast.makeText(this, "Open an OpenCode, Codex, Claude Code, Grok or Freebuff chat first.", Toast.LENGTH_LONG).show()
            }
        }

        section("AI agents", "Profiles and instructions are saved on this device and survive app and Linux environment updates.")
        row("Agent profiles & instructions", "Create named OpenCode, Codex, Claude Code, Grok, FreeBuff or shell profiles with a project folder, model and reusable AGENTS.md instructions.") {
            showAgentProfilesDialog()
        }

        section("AI agents", "Agent session behavior and voice feedback.")
        row("Voice recognition settings", "Choose speech language, wake-recognition provider and offline dictation preference.") { showVoiceRecognitionSettings() }
        toggle("Speak when an agent finishes", "Use Android text-to-speech to announce agent session completion. Off by default.", env.speakAgentCompletions) {
            env.speakAgentCompletions = it
        }

        section("AI agents", "Choose which terminal session opens by default.")
        row("Default agent: ${runCatching { SessionKind.valueOf(env.defaultSessionKind).label }.getOrDefault("OpenCode")}", "Grok and FreeBuff require their CLIs in Ubuntu.") {
            val kinds = SessionKind.menuOrder
            val choices = kinds.map { it.displayName }.toTypedArray()
            val selected = kinds.indexOfFirst { it.name == env.defaultSessionKind }.coerceAtLeast(0)
            AlertDialog.Builder(this)
                .setTitle("Default session")
                .setSingleChoiceItems(choices, selected) { dialog, which ->
                    env.defaultSessionKind = kinds[which].name
                    dialog.dismiss()
                    showSettingsDialog()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
        toggle("Automatic updates", "Check for ClydeVibe and Linux agent updates automatically.", env.autoUpdate) {
            env.autoUpdate = it
        }
        row("Update channel", "Current: ${env.updateChannel}. AUTO follows the installed build; ALPHA or STABLE pins the update track. Same-signer checks always apply.") { showUpdateChannelDialog() }
        row("Update everything now", "Update Ubuntu packages, OpenCode, Codex and Claude Code when newer versions are available, and check for a ClydeVibe update.") { updateEverything() }

        section("Devices", "Connect external serial hardware and manage Android device settings.")
        row("USB / Bluetooth external devices", "Connect USB serial, Bluetooth SPP or BLE UART adapters.") { showExternalDevices() }
        row("Bluetooth & keyboard settings", "Open Android's Bluetooth and wireless settings.") { openDeviceSettings() }
        row("Android developer settings", "Open the system developer options page.") { openAdbSettings() }

        section("App & support")
        row("Session information", "Inspect the active session and terminal dimensions.") { showSessionInfo() }
        row("Copy diagnostics", "Copy device and runtime details without terminal output or project files.") { copyDiagnostics() }
        row("About ClydeVibe", "Version and open-source runtime information.") { showAbout() }
        val settingsShell = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(0xFF0D141D.toInt())
        }
        val categoryRail = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((7 * dp).toInt(), (10 * dp).toInt(), (7 * dp).toInt(), (8 * dp).toInt())
            setBackgroundColor(0xFF101923.toInt())
        }
        val categoryTabs = linkedMapOf<String, TextView>()
        var selectedCategory = "Getting started"
        fun selectCategory(category: String) {
            selectedCategory = category
            categories.forEach { name ->
                categoryPages.getValue(name).first.visibility = if (name == category) View.VISIBLE else View.GONE
                categoryTabs[name]?.apply {
                    setTextColor(if (name == category) 0xFF83CFFF.toInt() else 0xFF91A1B3.toInt())
                    setBackgroundColor(if (name == category) 0xFF1B2A38.toInt() else android.graphics.Color.TRANSPARENT)
                }
            }
        }
        categories.forEach { category ->
            val tab = TextView(this).apply {
                text = category
                textSize = 11.5f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setTextColor(0xFF91A1B3.toInt())
                gravity = Gravity.CENTER_VERTICAL
                setPadding((10 * dp).toInt(), 0, (5 * dp).toInt(), 0)
                minHeight = (39 * dp).toInt()
                isClickable = true
                isFocusable = true
                tooltipText = category
                setOnClickListener { selectCategory(category) }
            }
            categoryTabs[category] = tab
            categoryRail.addView(tab, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (2 * dp).toInt() })
        }
        settingsShell.addView(categoryRail, LinearLayout.LayoutParams(
            (154 * dp).toInt(), ViewGroup.LayoutParams.MATCH_PARENT
        ))
        settingsShell.addView(View(this).apply {
            setBackgroundColor(0xFF263442.toInt())
        }, LinearLayout.LayoutParams((1 * dp).toInt(), ViewGroup.LayoutParams.MATCH_PARENT))
        settingsShell.addView(settingsHost, LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.MATCH_PARENT, 1f
        ))
        selectCategory(selectedCategory)

        val dialog = AlertDialog.Builder(this)
            .setTitle("Settings")
            .setView(settingsShell)
            .setNegativeButton("Done", null)
            .create()
        dialog.show()
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.96f).toInt(),
            (resources.displayMetrics.heightPixels * 0.92f).toInt(),
        )
    }

    private fun showFindDialog(view: TerminalView = activeTerminalView()) {
        val input = EditText(this).apply { setHint("Text to find") }
        val padding = (16 * dp).toInt()
        input.setPadding(padding, padding / 2, padding, padding / 2)
        AlertDialog.Builder(this)
            .setTitle("Find in terminal")
            .setView(input)
            .setPositiveButton("Next") { _, _ -> findInTerminal(input.text.toString(), true, view) }
            .setNeutralButton("Previous") { _, _ -> findInTerminal(input.text.toString(), false, view) }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showVibeCodingCommandCenter() {
        val session = current?.takeIf(::isAgentSession)
            ?: service?.sessions?.lastOrNull(::isAgentSession)
        if (session == null) {
            AlertDialog.Builder(this)
                .setTitle("Vibe coding")
                .setItems(arrayOf("Agent operations center", "Open OpenCode", "Open Codex", "Open Claude", "Open Grok", "Open Freebuff", "Multi-agent dispatch")) { _, which ->
                    when (which) {
                        0 -> showAgentOperationsCenter()
                        1 -> openSession(SessionKind.OPENCODE)
                        2 -> openSession(SessionKind.CODEX)
                        3 -> openSession(SessionKind.CLAUDE)
                        4 -> openSession(SessionKind.GROK)
                        5 -> openSession(SessionKind.FREEBUFF)
                        6 -> showMultiAgentDispatchDialog()
                    }
                }
                .setNegativeButton("Cancel", null)
                .show()
            return
        }
        if (session !== current) {
            current = session
            attachCurrent()
        }
        val templates = listOf(
            "Agent operations center" to "",
            "Dispatch to multiple agents" to "",
            "Plan a feature" to "Act as my senior software engineer. Inspect the current project and understand its architecture before proposing anything. Do not edit files yet. Give me a concise implementation plan, files likely to change, risks, and tests to run. Ask only essential clarifying questions.\n\nFeature request: ",
            "Implement a feature" to "Implement the following request in the current project. First inspect the existing code and conventions, then make the smallest coherent change. Add or update regression tests, run relevant checks, fix failures, and summarize changed files and results. Preserve existing behavior unless the request requires changing it. Do not delete user data or perform destructive Git operations.\n\nRequest: ",
            "Debug a problem" to "Debug the following problem in the current project. Inspect the relevant code and reproduce the failure where possible. Identify the root cause before changing code, implement a focused fix, add a regression test, run relevant checks, and explain the result. Do not hide errors or replace a real fix with a workaround.\n\nProblem and reproduction: ",
            "Review code changes" to "Review the current project's uncommitted changes and recent diff as a senior engineer. Do not modify files. Prioritize concrete correctness bugs, regressions, security issues, data loss risks, and missing tests. Report findings first with file and line references; if there are no findings, say so and list remaining test gaps.",
            "Add regression tests" to "Inspect the project's test framework and existing coverage. Identify the most important untested behavior related to the current work, add focused regression tests, run them, and fix any failures. Avoid unrelated refactoring.",
            "Explain this project" to "Explore this repository and explain how the application is structured, its important execution paths, key modules, build and test commands, and where a developer should make common changes. Keep it concise and cite actual file paths."
        )
        AlertDialog.Builder(this)
            .setTitle("Vibe coding")
            .setItems(templates.map { it.first }.toTypedArray()) { _, which ->
                when (which) {
                    0 -> showAgentOperationsCenter()
                    1 -> showMultiAgentDispatchDialog()
                    else -> showVibePromptEditor(templates[which].first, templates[which].second)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    /**
     * Live control surface for persistent CLI agents. The terminal sessions remain owned by
     * TerminalService; this screen only observes, switches, starts, and explicitly closes them.
     */
    private fun showWorkspaceManager() {
        val svc = service ?: return
        val groups = svc.workspaceSummaries()
        AlertDialog.Builder(this).setTitle("Terminal workspaces")
            .setItems(groups.map { "${it.name} · ${it.live} attached · ${it.pending} pending" }.toTypedArray()) { _, index ->
                groups.getOrNull(index)?.let { showWorkspaceActions(it.name) }
            }
            .setNeutralButton("New workspace") { _, _ -> editWorkspaceName(null) }
            .setPositiveButton("Import profiles") { _, _ -> openPortableWorkspace() }
            .setNegativeButton("Close", null).show()
    }

    private fun exportPortableWorkspace(workspace: String) {
        val payload = service?.portableWorkspace(workspace, includeSize = true)
        val entries = payload?.let(PortableWorkspaceProfiles::decode)
        if (payload == null || entries == null) {
            Toast.makeText(this, "Export requires 1–64 unambiguous saved profiles.", Toast.LENGTH_LONG).show()
            return
        }
        if (pendingWorkspaceExport != null) return
        val sizes = android.widget.CheckBox(this).apply {
            text = "Include saved local terminal sizes (requires v2 reader)"
            isChecked = false
            isEnabled = entries.any { it.size != null }
        }
        AlertDialog.Builder(this).setTitle("Export launch profiles")
            .setView(sizes)
            .setMessage("Export ${entries.size} launch types from $workspace, including remote reconnect markers? " +
                "This portable file contains no names, project paths, commands, credentials, task notes, bookmarks or transcript. " +
                "On another device you choose a local project and workspace.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Choose file") { _, _ ->
                pendingWorkspaceExport = if (sizes.isChecked) payload
                    else PortableWorkspaceProfiles.encode(entries.map { it.copy(size = null) })
                runCatching { startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TITLE, "clydevibe-workspace-profiles.txt")
                }, REQUEST_EXPORT_WORKSPACE) }.onFailure {
                    pendingWorkspaceExport = null
                    Toast.makeText(this, "Document picker unavailable.", Toast.LENGTH_LONG).show()
                }
            }.show()
    }

    private fun openPortableWorkspace() {
        runCatching { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "text/plain"
        }, REQUEST_IMPORT_WORKSPACE) }.onFailure {
            Toast.makeText(this, "Document picker unavailable.", Toast.LENGTH_LONG).show()
        }
    }

    private fun reviewPortableWorkspace(entries: List<PortableWorkspaceProfiles.Entry>) {
        val svc = service
        if (svc == null) {
            Toast.makeText(this, "Terminal service is not ready. Retry the import.", Toast.LENGTH_LONG).show()
            return
        }
        val groups = svc.workspaceSummaries().map { it.name }
        val summary = entries.groupingBy {
            "${it.kind.label} · ${if (it.remote) "remote reconnect" else "local"}" +
                (it.size?.let { size -> " · ${size.cols}×${size.rows}" } ?: "")
        }
            .eachCount().entries.joinToString("\n") { "${it.key}: ${it.value}" }
        AlertDialog.Builder(this).setTitle("Import ${entries.size} launch profiles")
            .setMessage("$summary\n\nNo terminal will start. Choose a destination workspace and local project; each profile must be launched explicitly.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Choose workspace") { _, _ ->
                AlertDialog.Builder(this).setTitle("Destination workspace")
                    .setItems(groups.toTypedArray()) chooseWorkspace@{ _, index ->
                        val workspace = groups.getOrNull(index) ?: return@chooseWorkspace
                        val projects = listOfNotNull(agentProfiles.active()?.projectPath, "/root")
                            .mapNotNull { dev.clydevibe.term.SessionRecoveryPolicy.remoteProject(env.rootfs, it) }.distinct()
                        if (projects.isEmpty()) {
                            Toast.makeText(this, "No available local project. Initialize the environment first.", Toast.LENGTH_LONG).show()
                            return@chooseWorkspace
                        }
                        AlertDialog.Builder(this).setTitle("Choose local project")
                            .setItems(projects.toTypedArray()) chooseProject@{ _, projectIndex ->
                                val project = projects.getOrNull(projectIndex) ?: return@chooseProject
                                val compatibility = svc.previewPortableWorkspace(entries, workspace, project)
                                if (compatibility == null) {
                                    Toast.makeText(this, "Destination unavailable. Choose a workspace and project again.", Toast.LENGTH_LONG).show()
                                    return@chooseProject
                                }
                                AlertDialog.Builder(this).setTitle("Review import compatibility")
                                    .setMessage("Add ${entries.size} inactive launch profiles to ${compatibility.workspace} at ${compatibility.project}?\n\n" +
                                        "${compatibility.describe()}\n\n" +
                                        "Local checks cover files only. CLI execution, sign-in and remote availability are unverified. " +
                                        "Imported profiles wait for manual launch.")
                                    .setNegativeButton("Cancel", null)
                                    .setPositiveButton("Import") { _, _ ->
                                        val added = service === svc && svc.importPortableWorkspace(entries, compatibility)
                                        Toast.makeText(this, if (added) "Imported ${entries.size} pending profiles." else
                                            "Destination or compatibility changed. Review the import again.", Toast.LENGTH_LONG).show()
                                        if (added) showRecoveryProfiles(workspace)
                                    }.show()
                            }.setNegativeButton("Cancel", null).show()
                    }.setNegativeButton("Cancel", null).show()
            }.show()
    }

    private fun editWorkspaceName(old: String?) {
        val input = EditText(this).apply {
            setSingleLine(true)
            hint = "Workspace name"
            filters = arrayOf(android.text.InputFilter.LengthFilter(48))
            setText(old.orEmpty())
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(if (old == null) "Create workspace" else "Rename workspace")
            .setMessage(if (old == null) "Create an empty terminal group." else
                "Renames the group and its saved launch profiles; running terminals remain untouched.")
            .setView(input).setNegativeButton("Cancel", null).setPositiveButton("Save", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val svc = service ?: return@setOnClickListener
                val new = input.text.toString()
                val saved = if (old == null) svc.createWorkspace(new) else svc.renameWorkspace(old, new)
                if (saved) { dialog.dismiss(); showWorkspaceManager() }
                else input.error = "Use a unique, valid non-reserved workspace name."
            }
        }
        dialog.show()
    }

    private fun showWorkspaceActions(name: String) {
        val svc = service ?: return
        val group = svc.workspaceSummaries().firstOrNull { it.name == name } ?: return
        val attached = svc.sessions.filter { !it.userClosed && it.workspaceName == name }
        val actions = mutableListOf<Pair<String, () -> Unit>>()
        fun option(label: String, action: () -> Unit) { actions.add(label to action) }
        if (attached.any { it.isRunning }) option("Switch to session") {
            val running = attached.filter { it.isRunning }
            AlertDialog.Builder(this).setTitle("Switch within $name")
                .setItems(running.map { "${it.kind.label} · ${it.displayTitle}" }.toTypedArray()) { _, index ->
                    val selected = running.getOrNull(index)
                    if (selected != null && selected in svc.sessions && selected.isRunning && !selected.userClosed) {
                        current = selected
                        attachCurrent()
                    } else Toast.makeText(this, "That terminal is no longer running.", Toast.LENGTH_SHORT).show()
                }.setNegativeButton("Cancel", null).show()
        }
        if (attached.any { it.isRunning }) option("Stop selected sessions") { showWorkspaceStop(name) }
        if (attached.isNotEmpty()) option("Move selected sessions") { showWorkspaceBulkMove(name) }
        if (group.pending > 0) {
            option("Review pending recovery profiles") { showRecoveryProfiles(name) }
            option("Move pending profiles") { showPendingProfileTransfer(name) }
        }
        if (group.live + group.pending > 0) option("Export launch profiles") { exportPortableWorkspace(name) }
        option("Preferred agent order") { editWorkspacePreferredAgents(name) }
        if (!dev.clydevibe.term.WorkspaceNamePolicy.isReserved(name)) {
            option("Rename workspace") { editWorkspaceName(name) }
            if (group.live == 0 && group.pending == 0) option("Remove empty workspace") {
                AlertDialog.Builder(this).setTitle("Remove empty workspace?")
                    .setMessage("Only the empty group name will be removed. No files or session profiles will be deleted.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Remove") { _, _ ->
                        if (!svc.removeEmptyWorkspace(name)) Toast.makeText(this, "Workspace is no longer empty.", Toast.LENGTH_LONG).show()
                        showWorkspaceManager()
                    }.show()
            }
        }
        if (actions.isEmpty()) {
            AlertDialog.Builder(this).setTitle(name).setMessage("No attached sessions or pending profiles.")
                .setPositiveButton("Back") { _, _ -> showWorkspaceManager() }.show()
        } else AlertDialog.Builder(this).setTitle(name)
            .setItems(actions.map { it.first }.toTypedArray()) { _, index -> actions.getOrNull(index)?.second?.invoke() }
            .setNegativeButton("Back") { _, _ -> showWorkspaceManager() }.show()
    }

    private fun editWorkspacePreferredAgents(name: String) {
        val svc = service ?: return
        val expected = svc.preferredWorkspaceAgents(name)
        val order = (expected + ProviderOrder.defaults).distinct().toMutableList()
        val selected = expected.toMutableSet()
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * dp).toInt(), (8 * dp).toInt(), (16 * dp).toInt(), 0)
        }
        panel.addView(TextView(this).apply {
            text = "Rank checked agents first when reviewing handoffs in this workspace. Global enabled order, pause, cooldown and attempt filters still apply."
        })
        val rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        panel.addView(rows)
        fun render() {
            rows.removeAllViews()
            order.forEachIndexed { index, kind ->
                val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
                row.addView(CheckBox(this).apply {
                    text = kind.displayName
                    isChecked = kind in selected
                    setOnCheckedChangeListener { _, checked -> if (checked) selected.add(kind) else selected.remove(kind) }
                }, LinearLayout.LayoutParams(0, (48 * dp).toInt(), 1f))
                row.addView(Button(this).apply {
                    text = "↑"
                    contentDescription = "Move ${kind.displayName} earlier"
                    isEnabled = index > 0
                    setOnClickListener {
                        java.util.Collections.swap(order, index, index - 1)
                        render()
                    }
                }, LinearLayout.LayoutParams((52 * dp).toInt(), (48 * dp).toInt()))
                rows.addView(row)
            }
        }
        panel.addView(Button(this).apply {
            text = "Copy preferred agents"
            setOnClickListener {
                val payload = WorkspaceAgentOrder.export(order.filter { it in selected }) ?: return@setOnClickListener
                (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                    .setPrimaryClip(android.content.ClipData.newPlainText("ClydeVibe workspace agents v3", payload))
                Toast.makeText(this@MainActivity, "Copied only agent names and order.", Toast.LENGTH_SHORT).show()
            }
        })
        panel.addView(Button(this).apply {
            text = "Review pasted preferred agents"
            setOnClickListener {
                val input = EditText(this@MainActivity).apply {
                    hint = "Paste v3 preferred agents"
                    filters = arrayOf(android.text.InputFilter.LengthFilter(2049))
                    isSaveEnabled = false
                }
                AlertDialog.Builder(this@MainActivity).setTitle("Import preferred agents")
                    .setView(input).setNegativeButton("Cancel", null).setPositiveButton("Review") { _, _ ->
                        val imported = WorkspaceAgentOrder.decodePreferences(input.text.toString())
                        if (imported == null) {
                            Toast.makeText(this@MainActivity, "Unsupported or malformed agent preferences.", Toast.LENGTH_LONG).show()
                        } else AlertDialog.Builder(this@MainActivity).setTitle("Stage preferred order?")
                            .setMessage(imported.joinToString(" → ") { it.displayName }.ifEmpty { "No workspace preferences. Use global order." })
                            .setNegativeButton("Cancel", null).setPositiveButton("Stage") { _, _ ->
                                order.clear()
                                order.addAll((imported + ProviderOrder.defaults).distinct())
                                selected.clear()
                                selected.addAll(imported)
                                render()
                            }.show()
                    }.show()
            }
        })
        render()
        AlertDialog.Builder(this).setTitle("Preferred agents · $name")
            .setView(ScrollView(this).apply { addView(panel) })
            .setNegativeButton("Cancel", null).setPositiveButton("Save") { _, _ ->
                val saved = service === svc && svc.savePreferredWorkspaceAgents(name, expected, order.filter { it in selected })
                Toast.makeText(this, if (saved) "Workspace agent order saved." else "Workspace or preferences changed; review again.", Toast.LENGTH_LONG).show()
                showWorkspaceManager()
            }.show()
    }

    private fun showWorkspaceStop(name: String) {
        val svc = service ?: return
        fun identity(session: TerminalSession): dev.clydevibe.term.WorkspaceStopPolicy.Identity? {
            if (service !== svc || session !in svc.sessions || session.userClosed) return null
            val id = svc.stableSessionProfileId(session) ?: return null
            return dev.clydevibe.term.WorkspaceStopPolicy.Identity(id, session.startedAtMs, session.workspaceName)
        }
        val candidates = svc.sessions.filter { it.workspaceName == name && it.isRunning && !it.userClosed }
            .mapNotNull { session -> identity(session)?.let { session to it } }
        if (candidates.isEmpty()) {
            Toast.makeText(this, "No identifiable running sessions in this workspace.", Toast.LENGTH_SHORT).show()
            return
        }
        val selected = BooleanArray(candidates.size)
        AlertDialog.Builder(this).setTitle("Select sessions to stop · $name")
            .setMultiChoiceItems(candidates.map { (session, _) -> "${session.kind.label} · ${session.displayTitle}" }.toTypedArray(), selected) { _, index, checked ->
                selected[index] = checked
            }
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Review") { _, _ ->
                val targets = candidates.filterIndexed { index, _ -> selected[index] }
                if (targets.isEmpty()) {
                    Toast.makeText(this, "No sessions selected.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                AlertDialog.Builder(this).setTitle("Stop ${targets.size} terminal sessions?")
                    .setMessage(targets.joinToString("\n") { (session, _) -> "${session.kind.label} · ${session.displayTitle}" } +
                        "\n\nThis interrupts the selected terminal processes. Unsaved work may be lost. Sessions in other workspaces are left running.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Stop selected") { _, _ ->
                        val stopped = targets.count { (session, reviewed) ->
                            val currentIdentity = identity(session)
                            if (dev.clydevibe.term.WorkspaceStopPolicy.canStop(reviewed, currentIdentity, session.isRunning)) {
                                svc.closeSession(session)
                                true
                            } else false
                        }
                        Toast.makeText(this, "Stop requested for $stopped of ${targets.size} sessions. Changed sessions were skipped.", Toast.LENGTH_LONG).show()
                        showWorkspaceManager()
                    }.show()
            }.show()
    }

    private fun showWorkspaceBulkMove(name: String) {
        val svc = service ?: return
        val candidates = svc.sessions.filter { !it.userClosed && it.workspaceName == name }
        if (candidates.isEmpty()) return
        val marked = BooleanArray(candidates.size)
        AlertDialog.Builder(this).setTitle("Select terminals to move")
            .setMultiChoiceItems(candidates.map { "${it.kind.label} · ${it.displayTitle}" }.toTypedArray(), marked) { _, index, checked ->
                marked[index] = checked
            }
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Choose destination") { _, _ ->
                val selected = candidates.filterIndexed { index, _ -> marked[index] }
                if (selected.isEmpty()) { Toast.makeText(this, "No sessions selected.", Toast.LENGTH_SHORT).show(); return@setPositiveButton }
                val destinations = svc.workspaceSummaries().map { it.name }.filter { it != name }
                AlertDialog.Builder(this).setTitle("Move ${selected.size} sessions to")
                    .setItems(destinations.toTypedArray()) { _, index ->
                        val destination = destinations.getOrNull(index) ?: return@setItems
                        val moved = selected.count { it.workspaceName == name && svc.moveSessionToWorkspace(it, destination) }
                        Toast.makeText(this, "Moved $moved of ${selected.size} sessions; their processes continue.", Toast.LENGTH_LONG).show()
                        showWorkspaceManager()
                    }.setNegativeButton("Cancel", null).show()
            }.show()
    }

    private fun showPendingProfileTransfer(source: String) {
        val svc = service ?: return
        val candidates = svc.recoveryProfiles().filter { it.workspace == source }
        if (candidates.isEmpty()) {
            Toast.makeText(this, "No pending profiles remain in this workspace.", Toast.LENGTH_SHORT).show()
            showWorkspaceManager()
            return
        }
        val marked = BooleanArray(candidates.size)
        AlertDialog.Builder(this).setTitle("Move pending profiles")
            .setMultiChoiceItems(candidates.map {
                "${it.kind.label} · ${it.name}" + if (it.needsRemoteReconnect) " · reconnect required" else ""
            }.toTypedArray(), marked) { _, index, checked -> marked[index] = checked }
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Choose destination") { _, _ ->
                val selected = candidates.filterIndexed { index, _ -> marked[index] }
                if (selected.isEmpty()) {
                    Toast.makeText(this, "Select at least one pending profile.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val destinations = svc.workspaceSummaries().map { it.name }.filter { it != source }
                AlertDialog.Builder(this).setTitle("Move to workspace")
                    .setItems(destinations.toTypedArray()) { _, index ->
                        val destination = destinations.getOrNull(index) ?: return@setItems
                        val remote = selected.count { it.needsRemoteReconnect }
                        AlertDialog.Builder(this).setTitle("Confirm profile transfer")
                            .setMessage("Move ${selected.size} saved profiles from $source to $destination? Task metadata and bookmarks stay attached. " +
                                "No terminals are launched or stopped. $remote remote profile(s) still require explicit reconnection.")
                            .setNegativeButton("Cancel", null)
                            .setPositiveButton("Move") { _, _ ->
                                val moved = svc.movePendingProfiles(selected.map { it.id }.toSet(), source, destination)
                                Toast.makeText(this, if (moved) "Moved ${selected.size} pending profiles." else
                                    "The workspace or selected profiles changed. No profiles were moved.", Toast.LENGTH_LONG).show()
                                showWorkspaceManager()
                            }.show()
                    }.setNegativeButton("Cancel", null).show()
            }.show()
    }

    private fun showRecoveryProfiles(workspace: String? = null) {
        val svc = service ?: return
        val profiles = svc.recoveryProfiles().filter { workspace == null || it.workspace == workspace }
        if (profiles.isEmpty()) {
            AlertDialog.Builder(this).setTitle("Saved terminal recovery")
                .setMessage("No saved launch profiles are waiting for recovery. A reopened terminal is always a fresh process, not a resumed PTY.")
                .setPositiveButton("Close", null).show()
            return
        }
        val labels = profiles.map { "${it.kind.label} · ${it.name} · ${it.workspace}" + if (it.manualLaunchRequired) " · imported" else "" }
        AlertDialog.Builder(this).setTitle("Recover saved terminal sessions")
            .setItems(labels.toTypedArray()) { _, index ->
                val profile = profiles.getOrNull(index) ?: return@setItems
                AlertDialog.Builder(this)
                    .setTitle(profile.name)
                    .setView(if (profile.taskTitle != null && AgentActivityJournal.isAgent(profile.kind) &&
                        AgentTaskIdentity.validLineage(profile.taskLineageId) != null) Button(this).apply {
                        text = "Review task recovery choices"
                        setOnClickListener { showRecoveryChoiceReview(profile.id) }
                    } else null)
                    .setMessage(if (profile.needsRemoteReconnect) "This was a remote command session. Reconnect from the remote workbench; no previous SSH command, task or sync will be replayed." else "The saved launch profile is not attached to a running PTY. Retry starts a fresh process in the saved workspace at ${profile.workingDirectory}. Previous process state and scrollback cannot be restored.")
                    .setNegativeButton("Cancel", null)
                    .setNeutralButton("Forget profile") { _, _ ->
                        AlertDialog.Builder(this)
                            .setTitle("Forget saved session?")
                            .setMessage("This removes only the saved launch metadata, task notes and bookmarks. It does not delete project files or stop any running terminal.")
                            .setNegativeButton("Cancel", null)
                            .setPositiveButton("Forget") { _, _ ->
                                if (svc.forgetRecoveryProfile(profile.id)) showRecoveryProfiles(workspace)
                                else Toast.makeText(this, "The profile is no longer pending recovery.", Toast.LENGTH_SHORT).show()
                            }.show()
                    }
                    .setPositiveButton(if (profile.needsRemoteReconnect) "Remote workbench" else "Retry launch") { _, _ ->
                        if (profile.needsRemoteReconnect) {
                            val fresh = svc.recoveryProfiles().singleOrNull { it.id == profile.id && it.needsRemoteReconnect }
                            if (fresh == null) {
                                Toast.makeText(this, "The remote profile is no longer pending recovery.", Toast.LENGTH_SHORT).show()
                                return@setPositiveButton
                            }
                            val known = dev.clydevibe.term.SessionRecoveryPolicy.remoteProject(env.rootfs, fresh.remoteProjectPath)
                            fun openRemote(project: String) {
                                startActivity(Intent(this, EnvironmentWorkbenchActivity::class.java)
                                    .putExtra(EnvironmentWorkbenchActivity.EXTRA_PROJECT, project)
                                    .putExtra(EnvironmentWorkbenchActivity.EXTRA_OPEN_REMOTE, true)
                                    .putExtra(EnvironmentWorkbenchActivity.EXTRA_RECOVERY, true)
                                    .putExtra(EnvironmentWorkbenchActivity.EXTRA_PROFILE_BINDING, fresh.remoteProfileBinding))
                            }
                            if (known != null) openRemote(known)
                            else {
                                val fallback = dev.clydevibe.term.SessionRecoveryPolicy.remoteProject(env.rootfs,
                                    agentProfiles.active()?.projectPath) ?: "/root"
                                AlertDialog.Builder(this).setTitle("Choose local project for reconnect")
                                    .setMessage("This saved session has no available original local project binding. Open the SSH workbench for $fallback instead? No SSH task or transfer will be replayed.")
                                    .setNegativeButton("Cancel", null)
                                    .setPositiveButton("Open workbench") { _, _ -> openRemote(fallback) }.show()
                            }
                            return@setPositiveButton
                        }
                        val reopened = svc.retryRecoveryProfile(profile.id)
                        if (reopened == null) {
                            Toast.makeText(this, "Could not launch the saved session; its profile remains available.", Toast.LENGTH_LONG).show()
                            showRecoveryProfiles(workspace)
                        } else {
                            current = reopened
                            attachCurrent()
                            Toast.makeText(this, "Fresh terminal launched from saved metadata.", Toast.LENGTH_LONG).show()
                        }
                    }.show()
            }
            .setNegativeButton("Close", null).show()
    }

    private fun showRecoveryChoiceReview(profileId: String) {
        val svc = service ?: return
        val profile = svc.recoveryProfiles().singleOrNull { it.id == profileId } ?: return
        val lineage = AgentTaskIdentity.validLineage(profile.taskLineageId) ?: return
        if (profile.taskTitle == null || !AgentActivityJournal.isAgent(profile.kind)) return
        val history = RecoveryChoicePolicy.decode(handoffPreferences.getString("recovery_choice_history", null).orEmpty())
            .filter { it.taskLineage == lineage }
        val choices = RecoveryChoicePolicy.Choice.values()
        val labels = listOf("Resume intent", "Retry last step intent", "Start fresh intent")
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * dp).toInt(), 0, (16 * dp).toInt(), 0)
        }
        lateinit var review: AlertDialog
        choices.forEachIndexed { index, choice ->
            panel.addView(Button(this).apply {
                text = labels[index]
                setOnClickListener {
                    AlertDialog.Builder(this@MainActivity).setTitle("Record ${labels[index].lowercase()}?")
                        .setMessage("This records owner intent locally. It performs no recovery action. History is limited to the latest 32 choices.")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Record choice") { _, _ ->
                            val currentProfile = svc.recoveryProfiles().singleOrNull { it.id == profileId }
                            if (currentProfile == null || currentProfile.taskLineageId != lineage ||
                                currentProfile.taskUpdatedAtMs != profile.taskUpdatedAtMs ||
                                currentProfile.kind != profile.kind || currentProfile.taskTitle != profile.taskTitle) {
                                Toast.makeText(this@MainActivity, "Saved task changed. Review again.", Toast.LENGTH_LONG).show()
                                return@setPositiveButton
                            }
                            val encoded = RecoveryChoiceHistory.record(
                                handoffPreferences.getString("recovery_choice_history", null), lineage,
                                profileId, profile.kind, choice, System.currentTimeMillis())
                            if (encoded == null) {
                                Toast.makeText(this@MainActivity, "Choice could not be recorded.", Toast.LENGTH_LONG).show()
                            } else {
                                handoffPreferences.edit().putString("recovery_choice_history", encoded).apply()
                                Toast.makeText(this@MainActivity, "Owner choice recorded. No recovery action was performed.", Toast.LENGTH_LONG).show()
                            }
                        }.show()
                }
            })
        }
        review = AlertDialog.Builder(this).setTitle("Review recovery intent")
            .setMessage("Records your choice for this task only. This does not resume a process, retry a step, " +
                "launch a terminal or prove completion. Review project state and irreversible work independently. " +
                "Retained choices for this task: ${history.size}.")
            .setView(ScrollView(this).apply { addView(panel) })
            .setNegativeButton("Close", null)
            .setNeutralButton("Choice history") { _, _ ->
                val text = history.asReversed().joinToString("\n") {
                    "${java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it.atMs))} · " +
                        "${it.choice.name.replace('_', ' ')} · owner reviewed"
                }.ifEmpty { "No retained choices for this task." }
                AlertDialog.Builder(this).setTitle("Recovery choice history")
                    .setMessage(text).setPositiveButton("Back") { _, _ -> showRecoveryChoiceReview(profileId) }.show()
            }.show()
    }

    private fun showAgentActivityTimeline(handoffOutcomesOnly: Boolean = false) {
        val svc = service ?: return
        val kinds = SessionKind.values().filter { dev.clydevibe.term.AgentActivityJournal.isAgent(it) }
        val types = dev.clydevibe.term.AgentActivityJournal.Type.values()
            .let { all -> if (handoffOutcomesOnly) all.filter { it in AgentActivityJournal.HANDOFF_OUTCOMES }.toTypedArray() else all }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * dp).toInt(), (8 * dp).toInt(), (16 * dp).toInt(), (8 * dp).toInt())
        }
        fun spinner(labels: List<String>) = android.widget.Spinner(this).apply {
            adapter = android.widget.ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, labels)
        }
        val kindFilter = spinner(listOf("All agents") + kinds.map { it.label })
        val typeFilter = spinner(listOf(if (handoffOutcomesOnly) "All handoff outcomes" else "All activity") + types.map { it.label })
        if (handoffOutcomesOnly) panel.addView(TextView(this).apply {
            text = "Local review-tab creation and cooldown outcomes only. A created tab does not establish CLI authentication, task execution or successful recovery."
            textSize = 12f
            setTextColor(0xFFB8C6D6.toInt())
            setPadding(0, 0, 0, (8 * dp).toInt())
        })
        val identity = EditText(this).apply {
            hint = "Session, profile prefix or exact task lineage"
            setSingleLine(true)
            textSize = 13f
        }
        val count = TextView(this).apply { textSize = 12f }
        val view = TextView(this).apply {
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(0, (8 * dp).toInt(), 0, (8 * dp).toInt())
        }
        val filterRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(kindFilter, LinearLayout.LayoutParams(0, -2, 1f))
            addView(typeFilter, LinearLayout.LayoutParams(0, -2, 1f))
        }
        panel.addView(filterRow)
        panel.addView(identity)
        panel.addView(count)
        val listHeight = minOf((420 * dp).toInt(), (resources.displayMetrics.heightPixels * 0.45f).toInt())
            .coerceAtLeast((120 * dp).toInt())
        panel.addView(android.widget.ScrollView(this).apply { addView(view) }, LinearLayout.LayoutParams(-1, listHeight))
        val dialog = AlertDialog.Builder(this)
            .setTitle(if (handoffOutcomesOnly) "Recent handoffs" else "Agent activity timeline")
            .setView(panel)
            .setPositiveButton("Close", null)
            .setNeutralButton("Clear history", null)
            .create()
        fun refresh() {
            val events = if (handoffOutcomesOnly) {
                AgentActivityJournal.handoffOutcomes(svc.agentActivityEvents())
            } else svc.agentActivityEvents()
            val filtered = dev.clydevibe.term.AgentActivityJournal.filter(
                events, kinds.getOrNull(kindFilter.selectedItemPosition - 1),
                types.getOrNull(typeFilter.selectedItemPosition - 1), identity.text.toString(),
            )
            count.text = "${filtered.size} of ${events.size} events · newest recorded first · PTY observations and owner-reviewed categories are not provider progress"
            view.text = buildString {
                if (events.isEmpty()) appendLine(
                    if (handoffOutcomesOnly) "No reviewed handoffs recorded on this device."
                    else "No agent activity recorded yet."
                )
                else if (filtered.isEmpty()) appendLine("No events match these filters.")
                filtered.forEach { event ->
                    appendLine("${android.text.format.DateFormat.format("yyyy-MM-dd HH:mm:ss", event.atMs)} · ${event.kind.label.uppercase()}")
                    append(event.type.label)
                    event.sessionId?.let { append(" · session #$it") }
                    event.profileId?.let { append(" · profile ${it.take(8)}") }
                    event.taskState?.let { append(" · ${it.displayLabel}") }
                    event.exitCode?.let { append(" · exit $it") }
                    event.runtimeMs?.let { append(" · ${it / 1000}s elapsed") }
                    event.processId?.let { append(" · pid $it") }
                    event.processRunning?.let { append(if (it) " · process running" else " · process ended") }
                    event.processStartTicks?.let { append(" · start ticks $it") }
                    event.taskLink?.let { link ->
                        link.peer?.let { append(" · peer ${it.displayName}") }
                        link.reviewedFailure?.let { append(" · owner-reviewed category ${it.name.lowercase()}") }
                        append("\n  Task revision: ${link.revisionId}\n  Lineage: ${link.lineageId}")
                    }
                    appendLine()
                    appendLine()
                }
            }
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL)?.isEnabled = events.isNotEmpty()
        }
        val selectionListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, item: View?, position: Int, id: Long) = refresh()
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = refresh()
        }
        kindFilter.onItemSelectedListener = selectionListener
        typeFilter.onItemSelectedListener = selectionListener
        identity.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = refresh()
            override fun afterTextChanged(s: android.text.Editable?) = Unit
        })
        var subscription: AutoCloseable? = null
        dialog.setOnShowListener {
            subscription = svc.observeAgentActivity {
                runOnUiThread { if (dialog.isShowing && !isFinishing && !isDestroyed) refresh() }
            }
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                AlertDialog.Builder(this).setTitle("Clear agent activity history?")
                    .setMessage("This clears all recorded event metadata, not only the currently filtered events. Running terminals, tasks and saved profiles are unaffected.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Clear") { _, _ -> svc.clearAgentActivity(); refresh() }.show()
            }
            refresh()
        }
        dialog.setOnDismissListener {
            subscription?.close()
            subscription = null
        }
        dialog.show()
        dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
    }

    private val handoffPreferences by lazy { getSharedPreferences(ProviderFailoverState.PREFS, MODE_PRIVATE) }

    private fun handoffTargets(kind: SessionKind, taskId: String? = null, nowMs: Long = System.currentTimeMillis(),
                               workspace: String? = null): List<SessionKind> {
        if (handoffPreferences.getBoolean(ProviderFailoverState.KEY_PAUSED, false)) return emptyList()
        val order = ProviderOrder.decode(handoffPreferences.getString(ProviderFailoverState.KEY_ORDER, null))
        val cooldowns = ProviderFailoverState.activeCooldowns(
            ProviderFailoverState.decodeCooldowns(handoffPreferences.getString(ProviderFailoverState.KEY_COOLDOWNS, null)), nowMs)
        val attempted = taskId?.let {
            ProviderFailoverState.decodeAttempted(handoffPreferences.getString(ProviderFailoverState.KEY_ATTEMPTED, null), it)
        } ?: emptySet()
        val providers = order.map { ProviderFailoverPolicy.Provider(it, cooldownUntilMs = cooldowns.firstOrNull { c -> c.kind == it }?.untilMs ?: 0L) }
        val result = linkedSetOf<SessionKind>()
        while (true) {
            val next = ProviderFailoverPolicy.next(providers, kind, nowMs, attempted + result) ?: break
            result += next
        }
        val preferred = workspace?.let { service?.preferredWorkspaceAgents(it) }.orEmpty()
        return WorkspaceAgentOrder.rank(result.toList(), preferred)
    }

    private fun saveHandoffCheckpoint(lineageId: String, sourceKind: SessionKind, checkpoint: ProviderFailoverCheckpoint, attempted: Set<SessionKind> = emptySet(),
                                      snapshot: HandoffGitSnapshot? = null) {
        handoffPreferences.edit()
            .putString(ProviderFailoverState.KEY_CHECKPOINT, ProviderFailoverState.recordCheckpoint(
                handoffPreferences.getString(ProviderFailoverState.KEY_CHECKPOINT, null), checkpoint, sourceKind, snapshot))
            .putString(ProviderFailoverState.KEY_ATTEMPTED, ProviderFailoverState.recordAttempts(
                handoffPreferences.getString(ProviderFailoverState.KEY_ATTEMPTED, null), lineageId, attempted))
            .apply()
    }

    private fun providerHealthRecord(kind: SessionKind, outcome: ProviderHealthRecords.Outcome): ProviderHealthRecords.Record {
        val path = env.rootfs.takeIf { it.isDirectory } ?: filesDir
        val sample = runCatching { WorkspaceResourceContext.collect(this, path) }.getOrNull()
        return ProviderHealthRecords.Record(kind, outcome, sample?.at ?: System.currentTimeMillis(), sample)
    }

    private fun recordReviewedProviderFailure(kind: SessionKind, failure: ProviderFailoverPolicy.FailureClass) {
        val outcome = when (failure) {
            ProviderFailoverPolicy.FailureClass.QUOTA -> ProviderHealthRecords.Outcome.QUOTA_LIMIT
            ProviderFailoverPolicy.FailureClass.AUTHENTICATION -> ProviderHealthRecords.Outcome.AUTH_FAILURE
            ProviderFailoverPolicy.FailureClass.NETWORK -> ProviderHealthRecords.Outcome.CONNECTION_FAILURE
            else -> return
        }
        val prefs = getSharedPreferences("provider_health_records", MODE_PRIVATE)
        val history = ProviderHealthRecords.decode(prefs.getString("records", null))
        val record = providerHealthRecord(kind, outcome)
        prefs.edit().putString("records", ProviderHealthRecords.encode(ProviderHealthRecords.append(history, record))).apply()
    }

    private fun recordHandoffCooldown(kind: SessionKind) {
        val now = System.currentTimeMillis()
        val current = ProviderFailoverState.decodeCooldowns(handoffPreferences.getString(ProviderFailoverState.KEY_COOLDOWNS, null))
        handoffPreferences.edit().putString(
            ProviderFailoverState.KEY_COOLDOWNS,
            ProviderFailoverState.encodeCooldowns(ProviderFailoverState.recordCooldown(current, kind, now)),
        ).apply()
    }

    /** Presents bounded pending-work and stale-checkpoint reasons when the owner resumes paused handoffs. */
    private fun showResumeReviewIfNeeded(wasPaused: Boolean, stillPaused: Boolean, onContinue: () -> Unit): Boolean {
        if (!wasPaused || stillPaused) return false
        val svc = service ?: return false
        val now = System.currentTimeMillis()
        val checkpoints = ProviderFailoverState.retainedCheckpoints(
            handoffPreferences.getString(ProviderFailoverState.KEY_CHECKPOINT, null))
        val pending = (svc.sessions.mapNotNull { session ->
            if (session.taskTitle == null || session.taskState == AgentTaskState.IDLE) return@mapNotNull null
            val revision = AgentTaskIdentity.create(svc.stableSessionProfileId(session), session.taskUpdatedAtMs)
                ?: return@mapNotNull null
            HandoffResumeReview.PendingTask(revision, session.taskUpdatedAtMs)
        } + svc.recoveryProfiles().mapNotNull { profile ->
            if (profile.taskTitle == null || profile.taskState == AgentTaskState.IDLE) return@mapNotNull null
            val revision = AgentTaskIdentity.create(profile.id, profile.taskUpdatedAtMs) ?: return@mapNotNull null
            HandoffResumeReview.PendingTask(revision, profile.taskUpdatedAtMs)
        })
        val checkpoint = pending.firstNotNullOfOrNull { checkpoints[it.revisionId]?.restore(it.revisionId, now, Long.MAX_VALUE) }
        val report = HandoffResumeReview.evaluate(true, pending, checkpoint, now)
        if (!report.reviewRequired) return false
        val reasons = report.reasons.map { it.name.lowercase().replace('_', ' ') }.sorted().joinToString(", ")
        AlertDialog.Builder(this)
            .setTitle("Review pending work before resuming")
            .setMessage("${report.validPendingCount} valid pending task revision(s) · ${report.stalePendingCount} stale · " +
                "${report.unknownAgePendingCount} unknown age · ${report.invalidPendingCount} invalid.\n" +
                "Reasons: $reasons.\n\nReview the task board and retained checkpoint before continuing. " +
                "A created tab or local checkpoint does not establish CLI authentication, task progress or recovery.")
            .setNegativeButton("Keep paused", null)
            .setNeutralButton("Task board") { _, _ -> showTaskBoard() }
            .setPositiveButton("Resume with review") { _, _ -> onContinue() }
            .show()
        return true
    }

    private fun editHandoffOrder() {
        val enabled = ProviderOrder.decode(handoffPreferences.getString(ProviderFailoverState.KEY_ORDER, null)).toMutableSet()
        val order = (enabled + ProviderOrder.defaults).toMutableList()
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * dp).toInt(), 0, (16 * dp).toInt(), 0)
        }
        val wasPaused = handoffPreferences.getBoolean(ProviderFailoverState.KEY_PAUSED, false)
        val pause = android.widget.CheckBox(this).apply {
            text = "Pause handoffs"
            isChecked = handoffPreferences.getBoolean(ProviderFailoverState.KEY_PAUSED, false)
        }
        panel.addView(pause)
        panel.addView(TextView(this).apply {
            text = "Choose eligible agents. Suggestions start after the current agent and wrap to the top. Each handoff still requires your review."
        })
        panel.addView(Button(this).apply {
            text = "Review provider and model guidance"
            setOnClickListener { showProviderSelectionGuidance(order.filter { it in enabled }) }
        })
        val rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        panel.addView(rows)
        fun render(focus: SessionKind? = null) {
            rows.removeAllViews()
            order.forEachIndexed { index, kind ->
                val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
                val check = android.widget.CheckBox(this).apply {
                    text = kind.displayName
                    isChecked = kind in enabled
                    setOnCheckedChangeListener { _, checked ->
                        if (checked) enabled.add(kind) else enabled.remove(kind)
                    }
                }
                row.addView(check, LinearLayout.LayoutParams(0, (48 * dp).toInt(), 1f))
                fun move(offset: Int, symbol: String, direction: String) {
                    val destination = index + offset
                    row.addView(Button(this@MainActivity).apply {
                        text = symbol
                        contentDescription = "Move ${kind.displayName} $direction"
                        isEnabled = destination in order.indices
                        setOnClickListener {
                            java.util.Collections.swap(order, index, destination)
                            render(kind)
                        }
                    }, LinearLayout.LayoutParams((52 * dp).toInt(), (48 * dp).toInt()))
                }
                move(-1, "↑", "up")
                move(1, "↓", "down")
                rows.addView(row)
                if (focus == kind) check.requestFocus()
            }
        }
        val portable = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        portable.addView(Button(this).apply {
            text = "Copy portable handoff preferences"
            setOnClickListener {
                val payload = WorkspaceProfileV3.handoffPreferences(order.filter { it in enabled })
                    ?.let(WorkspaceProfileV3::encode)
                if (payload == null) {
                    Toast.makeText(this@MainActivity, "An empty enabled order cannot be represented in the v3 profile.", Toast.LENGTH_LONG).show()
                } else {
                    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("ClydeVibe handoff preferences v3", payload))
                    Toast.makeText(this@MainActivity, "Copied only enabled agent names and order.", Toast.LENGTH_SHORT).show()
                }
            }
        })
        portable.addView(Button(this).apply {
            text = "Review portable handoff preferences"
            setOnClickListener {
                reviewPortableHandoffPreferences(order.filter { it in enabled }) { proposed ->
                    enabled.clear()
                    enabled.addAll(proposed)
                    order.clear()
                    order.addAll(proposed + ProviderOrder.defaults.filter { it !in proposed })
                    render()
                }
            }
        })
        panel.addView(portable)
        var resetRecovery = false
        render()
        AlertDialog.Builder(this)
            .setTitle("Handoff order")
            .setView(ScrollView(this).apply { addView(panel) })
            .setNegativeButton("Cancel", null)
            .setNeutralButton("Reset", null)
            .setPositiveButton("Save") { _, _ ->
                fun save() {
                    handoffPreferences.edit()
                        .putString(ProviderFailoverState.KEY_ORDER, ProviderOrder.encode(order.filter { it in enabled }))
                        .putBoolean(ProviderFailoverState.KEY_PAUSED, pause.isChecked)
                        .also { editor ->
                            if (resetRecovery) {
                                editor.remove(ProviderFailoverState.KEY_COOLDOWNS)
                                editor.remove(ProviderFailoverState.KEY_ATTEMPTED)
                                editor.remove(ProviderFailoverState.KEY_CHECKPOINT)
                            }
                        }.apply()
                }
                if (showResumeReviewIfNeeded(wasPaused, pause.isChecked, ::save)) return@setPositiveButton
                save()
            }
            .setOnDismissListener { if (!isFinishing && !isDestroyed) showAgentOperationsCenter() }
            .show().getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                order.clear()
                order.addAll(ProviderOrder.defaults)
                enabled.addAll(order)
                pause.isChecked = false
                resetRecovery = true
                render()
            }
    }

    private fun reviewPortableHandoffPreferences(
        current: List<SessionKind>,
        stage: (List<SessionKind>) -> Unit
    ) {
        val input = EditText(this).apply {
            hint = "Paste v3 preference text"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
            filters = arrayOf(android.text.InputFilter.LengthFilter(2049))
            minLines = 3
        }
        AlertDialog.Builder(this).setTitle("Import preference metadata")
            .setView(input)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Review") { _, _ ->
                val profile = WorkspaceProfileV3.decode(input.text.toString())
                val proposed = profile?.let(WorkspaceProfileV3::reviewedHandoffOrder)
                if (profile == null || proposed == null) {
                    Toast.makeText(this, "Invalid profile or no explicit enabled handoff order.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                val compatibility = WorkspaceProfileV3.compatibility(
                    WorkspaceProfileV3.LayoutPreference.DEFAULT, current, profile)
                val notes = compatibility.reasons.joinToString("\n").ifEmpty { "No detected preference differences." }
                val names = proposed.joinToString(" → ") { it.displayName }
                AlertDialog.Builder(this).setTitle("Review enabled order")
                    .setMessage("$names\n\n$notes\n\nOnly the explicit enabled order will be staged. Layout, preferred-agent hints and tool settings are not applied or displayed as raw data. Pause, recovery state and launch profiles are unchanged. Save the handoff order to apply.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Stage order") { _, _ -> stage(proposed) }.show()
            }.show()
    }

    private fun showProviderSelectionGuidance(enabledOrder: List<SessionKind>) {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * dp).toInt(), (8 * dp).toInt(), (16 * dp).toInt(), 0)
        }
        fun label(value: String) = TextView(this).apply { text = value }
        fun picker(title: String, choices: List<String>): Spinner {
            panel.addView(label(title))
            return Spinner(this).apply {
                contentDescription = title
                adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, choices)
                panel.addView(this)
            }
        }
        panel.addView(label("Uses the current handoff order, including unsaved changes. Capability and cost evidence is unverified. No provider is contacted or selected."))
        val domains = ProviderCapabilityPolicy.TaskDomain.values().toList()
        val usages = UsageAwareModelPolicy.UsageClass.values().toList()
        val domain = picker("Task domain", domains.map { it.label })
        val usage = picker("Usage class", usages.map { it.label })
        val kinds = enabledOrder.distinct().filter { it in ProviderOrder.defaults }
        if (kinds.isEmpty()) {
            AlertDialog.Builder(this).setTitle("Provider guidance")
                .setMessage("Enable at least one agent in the handoff order to review guidance.")
                .setPositiveButton("Close", null).show()
            return
        }
        val provider = picker("Provider for model guidance", kinds.map { it.displayName })
        panel.addView(label("Optional model override (temporary, model name only)"))
        val modelOverride = EditText(this).apply {
            hint = "Leave blank for default guidance"
            setSingleLine()
            filters = arrayOf(android.text.InputFilter.LengthFilter(80))
        }
        panel.addView(modelOverride)
        val result = label("")
        panel.addView(Button(this).apply {
            text = "Review guidance"
            setOnClickListener {
                val recommendation = ProviderCapabilityPolicy.recommend(domains[domain.selectedItemPosition], kinds)
                val manual = modelOverride.text.toString().trim().takeIf { it.isNotEmpty() }
                val model = runCatching {
                    UsageAwareModelPolicy.guidance(kinds[provider.selectedItemPosition], usages[usage.selectedItemPosition], manual)
                }.getOrNull()
                result.text = domains[domain.selectedItemPosition].label + " · " + usages[usage.selectedItemPosition].label +
                    "\n" + recommendation.reason + "\n\n" + kinds[provider.selectedItemPosition].displayName + "\n" +
                    (model?.text ?: "Invalid model name. Use a short model identifier without spaces.")
            }
        })
        panel.addView(result)
        AlertDialog.Builder(this).setTitle("Provider guidance")
            .setView(ScrollView(this).apply { addView(panel) })
            .setPositiveButton("Close", null).show()
    }

    private fun handoffSourceIsCurrent(
        source: TerminalSession,
        taskId: String,
        lineageId: String,
        title: String,
        state: AgentTaskState,
        notes: String,
        workspace: String,
        directory: String,
    ): Boolean {
        val svc = service ?: return false
        val stableId = AgentTaskIdentity.create(svc.stableSessionProfileId(source), source.taskUpdatedAtMs)
        return source in svc.sessions && !source.userClosed && stableId == taskId &&
            svc.taskLineageId(source) == lineageId && source.taskState == state &&
            source.taskTitle == title && source.taskNotes.orEmpty() == notes &&
            source.workspaceName == workspace && source.workingDirectory == directory
    }

    private fun captureHandoffGit(directory: String, result: (HandoffGitSnapshot?) -> Unit) {
        val resolved = runCatching { LinuxWorkingDirectory.resolve(env.rootfs, directory) }.getOrNull()
        if (resolved == null) { result(null); return }
        handoffSnapshotRunner?.close()
        val runner = ProjectCommandRunner(env, File(env.rootfs, resolved.trimStart('/')))
        handoffSnapshotRunner = runner
        val progress = AlertDialog.Builder(this).setTitle("Inspecting configured project directory")
            .setMessage("Read-only Git status and bounded diff fingerprints.")
            .setNegativeButton("Cancel", null).create()
        progress.setOnDismissListener {
            if (handoffSnapshotRunner === runner) {
                handoffSnapshotRunner = null
                runner.close()
            }
        }
        progress.show()
        val output = StringBuilder()
        var overflow = false
        runner.run("/usr/bin/python3 -I /usr/local/bin/clydevibe-handoff-snapshot", object : ProjectCommandRunner.Listener {
            override fun onOutput(text: String) {
                if (output.length + text.length > 512) overflow = true
                else if (!overflow) output.append(text)
            }
            override fun onFinished(exitCode: Int?, error: String?) {
                if (handoffSnapshotRunner !== runner) return
                handoffSnapshotRunner = null
                runner.close()
                progress.dismiss()
                if (!isFinishing && !isDestroyed) {
                    result(if (!overflow && exitCode == 0 && error == null) HandoffGitSnapshot.parse(output.toString()) else null)
                }
            }
        })
    }

    private fun clearQuotaWatch() {
        quotaWatch = null
        quotaWatchSource = null
        quotaWatchOffered = false
        quotaWatchLastCheckElapsed = 0L
        if (::quotaWatchAction.isInitialized) {
            quotaWatchAction.removeCallbacks(quotaWatchTick)
            quotaWatchAction.visibility = View.GONE
        }
    }

    private fun quotaWatchIdentity(source: TerminalSession): String =
        "pty:${source.id}:${source.startedAtMs}"

    private fun armQuotaReviewWatch(source: TerminalSession) {
        val svc = service ?: return
        val paused = handoffPreferences.getBoolean(ProviderFailoverState.KEY_PAUSED, false)
        val state = svc.ownershipFailoverState(source, paused)
        val revisionId = AgentTaskIdentity.create(svc.stableSessionProfileId(source), source.taskUpdatedAtMs)
        if (!quotaWatchForeground || state == null || !OwnershipFailoverGuard.check(state).failoverAllowed ||
            source.kind == SessionKind.SHELL || !::quotaWatchAction.isInitialized) {
            Toast.makeText(this, "Claim the running agent task before watching for quota.", Toast.LENGTH_LONG).show()
            return
        }
        AlertDialog.Builder(this).setTitle("Watch for quota limits?")
            .setMessage("For five minutes while this screen remains active, watch this exact task and terminal for fresh quota evidence. If an eligible alternate is available, the footer offers a review action. No prompt, command or new agent starts automatically.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Watch once") { _, _ ->
                if (AgentTaskIdentity.create(service?.stableSessionProfileId(source), source.taskUpdatedAtMs) != revisionId ||
                    !quotaWatchForeground) return@setPositiveButton
                clearQuotaWatch()
                quotaWatch = QuotaReviewWatch.arm(revisionId, quotaWatchIdentity(source),
                    System.currentTimeMillis(), android.os.SystemClock.elapsedRealtime())
                quotaWatchSource = source
                refreshQuotaWatch()
            }.show()
    }

    private fun evaluateQuotaWatch(): QuotaReviewWatch.Evaluation? {
        val watch = quotaWatch ?: return null
        val source = quotaWatchSource ?: return null
        val now = System.currentTimeMillis()
        val paused = handoffPreferences.getBoolean(ProviderFailoverState.KEY_PAUSED, false)
        val svc = service
        val state = svc?.ownershipFailoverState(source, paused, now)
        val activeClaim = state?.let(OwnershipFailoverGuard::check)?.failoverAllowed == true
        val lineage = svc?.taskLineageId(source)
        return QuotaReviewWatch.evaluate(watch,
            AgentTaskIdentity.create(svc?.stableSessionProfileId(source), source.taskUpdatedAtMs),
            quotaWatchIdentity(source), now, android.os.SystemClock.elapsedRealtime(),
            source.taskUpdatedAtMs, source.startedAtMs, quotaWatchForeground, paused, activeClaim,
            source.failureSignalForReview(now),
            lineage != null && handoffTargets(source.kind, lineage, now, source.workspaceName).isNotEmpty())
    }

    private fun refreshQuotaWatch() {
        quotaWatchLastCheckElapsed = android.os.SystemClock.elapsedRealtime()
        val result = evaluateQuotaWatch()
        if (result == null || result.status == QuotaReviewWatch.Status.DISARMED) {
            clearQuotaWatch()
            return
        }
        // Keep the arm until the owner selects the offer; every tap revalidates fresh evidence.
        quotaWatch = result.watch
        if (::quotaWatchAction.isInitialized) {
            val ready = result.status == QuotaReviewWatch.Status.READY
            quotaWatchOffered = ready
            quotaWatchAction.text = if (ready) "Review quota" else "Cancel watch"
            quotaWatchAction.contentDescription = if (ready) "Review alternate after quota evidence" else "Cancel foreground quota watch"
            quotaWatchAction.tooltipText = result.reason
            quotaWatchAction.visibility = View.VISIBLE
            quotaWatchAction.removeCallbacks(quotaWatchTick)
            quotaWatchAction.postDelayed(quotaWatchTick, 15_000L)
        }
    }

    private fun handleQuotaWatchAction() {
        val offered = quotaWatchOffered
        val result = if (offered) evaluateQuotaWatch() else null
        val source = quotaWatchSource
        clearQuotaWatch()
        if (offered && result?.status == QuotaReviewWatch.Status.READY && source != null) reviewAgentHandoff(source)
        else if (offered) Toast.makeText(this, "Quota review is no longer available. Watch again if needed.", Toast.LENGTH_SHORT).show()
    }

    private fun reviewAgentHandoff(source: TerminalSession) {
        val title = source.taskTitle ?: return
        val revision = source.taskUpdatedAtMs
        val state = source.taskState
        val lineageId = service?.taskLineageId(source) ?: return
        val notes = source.taskNotes.orEmpty()
        val workspace = source.workspaceName
        val directory = source.workingDirectory
        val taskId = AgentTaskIdentity.create(service?.stableSessionProfileId(source), revision) ?: return
        val now = System.currentTimeMillis()
        val targets = handoffTargets(source.kind, lineageId, now, workspace)
        if (targets.isEmpty()) {
            editHandoffOrder()
            return
        }
        val suggestion = AutoFailoverPolicy.suggestFromObservedFailure(
            handoffPreferences.getBoolean(ProviderFailoverState.KEY_PAUSED, false), source.kind, targets,
            LiveQuotaSignalDetector.evaluate(now, source.failureSignalForReview(now)
                ?.takeIf { it.observedAtMs > maxOf(revision, source.startedAtMs) }).signal?.failureClass)
        AlertDialog.Builder(this)
            .setTitle(if (suggestion.eligible) "Quota limit suggested · review alternate" else "Review task with another agent")
            .setItems(targets.map {
                if (it == suggestion.nextProvider) "${it.displayName} · suggested (review quota)" else it.displayName
            }.toTypedArray()) { _, index ->
                val kind = targets[index]
                val selectedAtMs = System.currentTimeMillis()
                if (!handoffSourceIsCurrent(source, taskId, lineageId, title, state, notes, workspace, directory) ||
                    kind !in handoffTargets(source.kind, lineageId, selectedAtMs, workspace)) {
                    Toast.makeText(this, "Task changed or handoff is no longer available. Review again.", Toast.LENGTH_LONG).show()
                    return@setItems
                }
                // Restore at selection time, not when the provider picker opened.
                val stored = ProviderFailoverState.checkpointForTask(
                    handoffPreferences.getString(ProviderFailoverState.KEY_CHECKPOINT, null), taskId,
                )?.restore(taskId, selectedAtMs, 300_000L)
                val storedFields = stored?.preview().orEmpty()
                val form = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding((18 * dp).toInt(), 0, (18 * dp).toInt(), 0)
                }
                form.addView(TextView(this).apply {
                    text = "New ${kind.displayName} tab in $workspace · $directory\n" +
                        "Review the project changes and stop any active work first. Remove sensitive details before Preview, which saves these fields locally. Nothing is typed into either CLI.\n" +
                        "Failure hints are advisory, based on a recent individual output line. Confirm the category yourself; no hint is submitted automatically."
                })
                fun field(label: String, value: String) = EditText(this).apply {
                    hint = label
                    setText(value)
                    isSaveEnabled = false
                    form.addView(this)
                }
                val evidence = SourceSessionEvidence.evaluate(taskId, SourceSessionEvidence.fromTransport(
                    taskId, "pty-${source.id}-${source.startedAtMs}", revision,
                    source.startedAtMs, source.lastOutputAtMs, source.exitObservedAtMs, selectedAtMs), selectedAtMs)
                form.addView(TextView(this).apply {
                    text = when (evidence.latestSlice?.signalType) {
                        SourceSessionEvidence.SignalType.PROVIDER_EXIT -> "Source PTY exit observed ${evidence.evidenceAgeMs!! / 1000}s ago. Not proof of task completion."
                        SourceSessionEvidence.SignalType.PTY_ACTIVITY -> "Source PTY output observed ${evidence.evidenceAgeMs!! / 1000}s ago. Not proof of agent processing or progress."
                        else -> "No recent PTY evidence for this task revision."
                    }
                })
                val signal = source.recentFailureSignalForReview()?.takeIf {
                    it.observedAtMs > maxOf(revision, source.startedAtMs) && it.observedAtMs <= selectedAtMs
                }
                val signalAge = signal?.let { (selectedAtMs - it.observedAtMs) / 1000 }
                if (signal != null) form.addView(TextView(this).apply {
                    text = "Advisory recent output: ${signal.failure.name.lowercase()} · ${signalAge}s ago. " +
                        "Review independently and enter a category or details only if confirmed."
                })
                val goal = field("Task", storedFields[ProviderFailoverCheckpoint.Field.GOAL] ?: title)
                val directions = field("Owner decisions / constraints (optional)", storedFields[ProviderFailoverCheckpoint.Field.DIRECTIONS].orEmpty())
                val completed = field("Completed steps (optional)", storedFields[ProviderFailoverCheckpoint.Field.COMPLETED].orEmpty())
                val changedFiles = field("Changed files (owner notes, optional)", storedFields[ProviderFailoverCheckpoint.Field.FILES].orEmpty())
                val summary = field("Next step and blockers", storedFields[ProviderFailoverCheckpoint.Field.NEXT] ?: notes)
                val failure = field("Reviewed failure category / details (optional)", storedFields[ProviderFailoverCheckpoint.Field.FAILURE].orEmpty())
                val editor = AlertDialog.Builder(this)
                    .setTitle("Edit handoff")
                    .setView(ScrollView(this).apply { addView(form) })
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Preview", null)
                    .show()
                editor.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                    val previewNowMs = System.currentTimeMillis()
                    if (!handoffSourceIsCurrent(source, taskId, lineageId, title, state, notes, workspace, directory) ||
                        kind !in handoffTargets(source.kind, lineageId, previewNowMs, workspace)) {
                        editor.dismiss()
                        Toast.makeText(this, "Task changed or handoff is no longer available. Review again.", Toast.LENGTH_LONG).show()
                        return@setOnClickListener
                    }
                    if (stored != null && !stored.isCurrent(taskId, previewNowMs, 300_000L)) {
                        editor.dismiss()
                        Toast.makeText(this, "Saved checkpoint expired. Reopen the handoff and review fresh notes.", Toast.LENGTH_LONG).show()
                        return@setOnClickListener
                    }
                    val failureText = failure.text.toString().trim()
                    val failureClass = ProviderFailoverPolicy.classify(failureText)
                    val checkpoint = runCatching {
                        ProviderFailoverCheckpoint.create(taskId, stored?.savedAtMs ?: previewNowMs, buildMap {
                            put(ProviderFailoverCheckpoint.Field.GOAL, goal.text.toString())
                            put(ProviderFailoverCheckpoint.Field.DIRECTIONS, directions.text.toString())
                            put(ProviderFailoverCheckpoint.Field.COMPLETED, completed.text.toString())
                            put(ProviderFailoverCheckpoint.Field.FILES, changedFiles.text.toString())
                            put(ProviderFailoverCheckpoint.Field.NEXT, summary.text.toString())
                            if (failureText.isNotEmpty()) put(ProviderFailoverCheckpoint.Field.FAILURE, failureText)
                        })
                    }.getOrNull()
                    val fields = checkpoint?.preview().orEmpty()
                    val task = fields[ProviderFailoverCheckpoint.Field.GOAL].orEmpty()
                    val note = fields[ProviderFailoverCheckpoint.Field.NEXT].orEmpty()
                    if (checkpoint == null || task.length !in 1..160 || note.length > 500) {
                        Toast.makeText(this, "Enter a task up to 160 characters and notes up to 500.", Toast.LENGTH_LONG).show()
                        return@setOnClickListener
                    }
                    captureHandoffGit(directory) initial@{ snapshot ->
                        if (!editor.isShowing || !handoffSourceIsCurrent(source, taskId, lineageId, title, state, notes, workspace, directory) ||
                            !checkpoint.isCurrent(taskId, System.currentTimeMillis(), 300_000L)) {
                            Toast.makeText(this, "Task or preview changed during Git inspection. Review again.", Toast.LENGTH_LONG).show()
                            return@initial
                        }
                        val activeOwners = service?.activeTaskOwners(lineageId).orEmpty()
                        val ownershipEvidence = service?.ownershipFailoverState(source,
                            handoffPreferences.getBoolean(ProviderFailoverState.KEY_PAUSED, false))
                        val ownershipCheck = ownershipEvidence?.let(OwnershipFailoverGuard::check)
                        val ownershipText = when {
                            ownershipCheck?.failoverAllowed == true -> "Single current tracked source claim observed. Does not prove CLI work has stopped."
                            ownershipEvidence?.hasCompetingClaims == true -> "Competing tracked claims require review."
                            ownershipEvidence?.ownerPausedFailover == true -> "Owner paused failover."
                            ownershipEvidence?.legacyConflictUnresolved == true -> "An unavailable in-progress claim requires review."
                            else -> "No verified active source claim; automatic continuation is not ready."
                        }
                        fun activeWorkspaceSessions() = service?.sessions.orEmpty()
                            .filter { it.workspaceName == workspace && it.isRunning && !it.userClosed }
                            .map { it.id }.toSet()
                        val activeWorkspace = activeWorkspaceSessions()
                        val previousRecord = ProviderFailoverState.checkpointForTask(
                            handoffPreferences.getString(ProviderFailoverState.KEY_CHECKPOINT, null), taskId)
                        val previousSnapshot = previousRecord?.snapshot
                        val workspaceEvidence = WorkspaceStatePreflight.evaluateObserved(
                            snapshot?.let { WorkspaceStatePreflight.ObservedSnapshot(it, previewNowMs) },
                            previousRecord?.let { record -> record.snapshot?.let { WorkspaceStatePreflight.ObservedSnapshot(it, record.savedAtMs) } },
                            activeWorkspace.size, checkpoint.savedAtMs, System.currentTimeMillis())
                        // Persist redacted checkpoint for this task so review survives interruption.
                        saveHandoffCheckpoint(lineageId, source.kind, checkpoint,
                            ProviderFailoverState.decodeAttempted(handoffPreferences.getString(ProviderFailoverState.KEY_ATTEMPTED, null), lineageId), snapshot)
                        service?.recordHandoffEvent(source, AgentActivityJournal.Type.CHECKPOINT_SAVED, kind,
                            failureClass.takeIf { failureText.isNotEmpty() })
                        val previewText = renderCheckpoint(checkpoint) +
                            if (failureText.isNotEmpty()) "\n\nReviewed failure category: ${failureClass.name.lowercase()}" else ""
                        AlertDialog.Builder(this)
                            .setTitle("Open ${kind.displayName} for review?")
                            .setMessage("$previewText\n\nGit preflight (configured directory):\n" +
                                (snapshot?.describe() ?: "Unavailable; no Git state verified. Proceed only after your own review.") +
                                (if (previousSnapshot != null && previousSnapshot != snapshot) "\nChanged or unavailable since the retained checkpoint." else "") +
                                "\nResume readiness (advisory): ${workspaceEvidence.reason}\nOwnership: $ownershipText" +
                                "\nActive tracked owners: ${activeOwners.size}; running sessions in workspace: ${activeWorkspace.size}. Verify stopped work before continuing." +
                                "\nUntracked contents, submodule internals and native CLI commands are not attested.\n\nThe original session stays unchanged. The new task will be marked Needs review, with this redacted checkpoint available privately. No prompt or command is sent automatically.")
                            .setNegativeButton("Edit", null)
                            .setPositiveButton(if (snapshot == null) "Open unverified" else "Recheck & open") { _, _ ->
                                captureHandoffGit(directory) finalCheck@{ latest ->
                                    if (!editor.isShowing || latest != snapshot || service?.activeTaskOwners(lineageId).orEmpty() != activeOwners ||
                                        activeWorkspaceSessions() != activeWorkspace) {
                                        Toast.makeText(this, "Git or tracked ownership changed. Preview again before opening.", Toast.LENGTH_LONG).show()
                                        return@finalCheck
                                    }
                                    val svc = service
                                    val currentTaskId = svc?.stableSessionProfileId(source)?.let {
                                        AgentTaskIdentity.create(it, source.taskUpdatedAtMs)
                                    }
                                    if (svc == null || currentTaskId == null ||
                                        !handoffSourceIsCurrent(source, taskId, lineageId, title, state, notes, workspace, directory) ||
                                        kind !in handoffTargets(source.kind, lineageId, workspace = workspace) ||
                                        !checkpoint.isCurrent(currentTaskId, System.currentTimeMillis(), 300_000L)) {
                                        editor.dismiss()
                                        Toast.makeText(this, "Task changed, cooldown/attempt blocked, or preview expired. Review again.", Toast.LENGTH_LONG).show()
                                    } else {
                                        val attempted = ProviderFailoverState.decodeAttempted(
                                            handoffPreferences.getString(ProviderFailoverState.KEY_ATTEMPTED, null), lineageId) + source.kind
                                        saveHandoffCheckpoint(lineageId, source.kind, checkpoint, attempted, snapshot)
                                        svc.recordHandoffEvent(source, AgentActivityJournal.Type.HANDOFF_APPROVED, kind,
                                            failureClass.takeIf { failureText.isNotEmpty() })
                                        if (failureText.isNotEmpty()) recordReviewedProviderFailure(source.kind, failureClass)
                                        if (failureClass == ProviderFailoverPolicy.FailureClass.QUOTA) {
                                            recordHandoffCooldown(source.kind)
                                            svc.recordHandoffEvent(source, AgentActivityJournal.Type.COOLDOWN_RECORDED, kind, failureClass)
                                        }
                                        val target = svc.createSession(kind, termView.gridCols, termView.gridRows,
                                            directory, restoredWorkspaceName = workspace)
                                        if (target == null) {
                                            svc.recordHandoffEvent(source, AgentActivityJournal.Type.HANDOFF_FAILED, kind)
                                            Toast.makeText(this, "Could not start the new session.", Toast.LENGTH_LONG).show()
                                        } else {
                                            svc.recordHandoffEvent(source, AgentActivityJournal.Type.HANDOFF_OPENED, kind)
                                            // Only a successfully created target tab is counted as an attempted provider.
                                            saveHandoffCheckpoint(lineageId, source.kind, checkpoint, attempted + kind, snapshot)
                                            if (svc.updateAgentTask(target, task, AgentTaskState.NEEDS_REVIEW, note, inheritedLineageId = lineageId)) {
                                                AgentTaskIdentity.create(svc.stableSessionProfileId(target), target.taskUpdatedAtMs)?.let { targetId ->
                                                    val copy = ProviderFailoverCheckpoint.create(targetId, checkpoint.savedAtMs, checkpoint.preview())
                                                    handoffPreferences.edit().putString(ProviderFailoverState.KEY_CHECKPOINT,
                                                        ProviderFailoverState.recordCheckpoint(
                                                            handoffPreferences.getString(ProviderFailoverState.KEY_CHECKPOINT, null), copy, source.kind, snapshot))
                                                        .apply()
                                                    svc.recordHandoffEvent(target, AgentActivityJournal.Type.HANDOFF_RECEIVED, source.kind)
                                                }
                                            }
                                            editor.dismiss()
                                            current = target
                                            attachCurrent()
                                        }
                                    }
                                }
                            }.show()
                    }
                }
            }.setNegativeButton("Cancel", null).show()
    }

    private fun renderCheckpoint(checkpoint: ProviderFailoverCheckpoint): String =
        checkpoint.preview().entries.joinToString("\n\n") { (field, value) ->
            val label = when (field) {
                ProviderFailoverCheckpoint.Field.GOAL -> "Goal"
                ProviderFailoverCheckpoint.Field.DIRECTIONS -> "Owner decisions / constraints"
                ProviderFailoverCheckpoint.Field.COMPLETED -> "Completed steps"
                ProviderFailoverCheckpoint.Field.FILES -> "Changed files (owner notes)"
                ProviderFailoverCheckpoint.Field.FAILURE -> "Failure"
                ProviderFailoverCheckpoint.Field.NEXT -> "Next step / blockers"
            }
            "$label:\n$value"
        }

    private fun viewTaskCheckpoint(target: TerminalSession) {
        val svc = service ?: return
        val id = AgentTaskIdentity.create(svc.stableSessionProfileId(target), target.taskUpdatedAtMs) ?: return
        val stored = ProviderFailoverState.checkpointForTask(
            handoffPreferences.getString(ProviderFailoverState.KEY_CHECKPOINT, null), id)
        if (stored == null) {
            Toast.makeText(this, "No checkpoint for this exact task revision.", Toast.LENGTH_LONG).show()
            return
        }
        val checkpoint = ProviderFailoverCheckpoint.create(id, stored.savedAtMs, stored.fields)
        val age = AgentTaskHealth.labelAge(stored.savedAtMs, System.currentTimeMillis())
        AlertDialog.Builder(this).setTitle("Retained checkpoint · $age")
            .setMessage(renderCheckpoint(checkpoint) +
                "\n\nCaptured Git metadata:\n" + (stored.snapshot?.describe() ?: "Unavailable") +
                "\n\nOwner-reviewed notes, not verified project state. Stale notes are for inspection only.")
            .setNegativeButton("Back") { _, _ -> showAgentOperationsCenter() }
            .setPositiveButton("Compare Git state") { _, _ ->
                val destination = readinessDestination(target)
                val point = runCatching {
                    RestorePointIndex.fromStoredCheckpoints(listOf(stored)).points.single()
                }.getOrNull()
                if (point == null || destination.remoteBinding != null || destination.remoteProject != null || destination.remoteReview) {
                    Toast.makeText(this, "Local checkpoint comparison unavailable for this session.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                captureHandoffGit(destination.directory) { current ->
                    if (readinessDestination(target) != destination || AgentTaskIdentity.create(
                            svc.stableSessionProfileId(target), target.taskUpdatedAtMs) != id ||
                        ProviderFailoverState.checkpointForTask(handoffPreferences.getString(
                            ProviderFailoverState.KEY_CHECKPOINT, null), id) != stored) {
                        Toast.makeText(this, "Task or checkpoint changed. Review again.", Toast.LENGTH_LONG).show()
                    } else {
                        val comparison = RestorePointIndex.compare(point, current, System.currentTimeMillis())
                        val summary = when (comparison) {
                            RestorePointIndex.Comparison.SAME_HEAD -> "Recorded Git fingerprints match."
                            RestorePointIndex.Comparison.CHANGED -> "Recorded Git fingerprints differ."
                            RestorePointIndex.Comparison.UNAVAILABLE -> "Git comparison unavailable."
                            RestorePointIndex.Comparison.STALE -> "Checkpoint is stale or its timestamp is invalid."
                        }
                        AlertDialog.Builder(this).setTitle("Restore point comparison")
                            .setMessage(summary + "\n\nRecorded:\n" + (point.git?.describe() ?: "Unavailable") +
                                "\n\nCurrent:\n" + (current?.describe() ?: "Unavailable") +
                                "\n\nUntracked file contents and submodule internals are unverified. No files changed.")
                            .setPositiveButton("Back") { _, _ -> viewTaskCheckpoint(target) }.show()
                    }
                }
            }
            .setNeutralButton("Clear checkpoint") { _, _ ->
                AlertDialog.Builder(this).setTitle("Clear this checkpoint?")
                    .setMessage("Only this exact task revision's saved notes will be removed.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Clear") { _, _ ->
                        if (AgentTaskIdentity.create(svc.stableSessionProfileId(target), target.taskUpdatedAtMs) == id &&
                            ProviderFailoverState.checkpointForTask(handoffPreferences.getString(ProviderFailoverState.KEY_CHECKPOINT, null), id) == stored) {
                            handoffPreferences.edit().putString(ProviderFailoverState.KEY_CHECKPOINT,
                                ProviderFailoverState.removeCheckpoint(
                                    handoffPreferences.getString(ProviderFailoverState.KEY_CHECKPOINT, null), id)).apply()
                            svc.recordHandoffEvent(target, AgentActivityJournal.Type.CHECKPOINT_CLEARED)
                        } else Toast.makeText(this, "Checkpoint changed; review again.", Toast.LENGTH_LONG).show()
                        showAgentOperationsCenter()
                    }.show()
            }.show()
    }

    private fun showTaskTimeSummary() {
        val svc = service ?: return
        val events = svc.agentActivityEvents()
        val ids = events.mapNotNull { it.taskLink?.lineageId }.distinct()
        if (ids.isEmpty()) {
            AlertDialog.Builder(this).setTitle("Task time summary")
                .setMessage("No linked task activity retained yet.")
                .setPositiveButton("Back") { _, _ -> showAgentOperationsCenter() }.show()
            return
        }
        AlertDialog.Builder(this).setTitle("Select task lineage")
            .setItems(ids.toTypedArray()) { _, index ->
                val summary = TaskTimeSummary.summarize(svc.agentActivityEvents(), ids[index])
                AlertDialog.Builder(this).setTitle("Task time summary")
                    .setMessage(summary?.let(TaskTimeSummary::describe) ?: "No retained data")
                    .setNegativeButton("Back") { _, _ -> showTaskTimeSummary() }
                    .setPositiveButton("Close") { _, _ -> showAgentOperationsCenter() }.show()
            }.setNegativeButton("Back") { _, _ -> showAgentOperationsCenter() }.show()
    }

    private fun showHandoffRehearsal() {
        val prefs = getSharedPreferences("handoff_rehearsal_review", MODE_PRIVATE)
        fun checkpoint(id: String) = ProviderFailoverState.checkpointForTask(
            handoffPreferences.getString(ProviderFailoverState.KEY_CHECKPOINT, null), id)
        fun enabled() = ProviderOrder.decode(handoffPreferences.getString(ProviderFailoverState.KEY_ORDER, null))
        val raw = prefs.getString("draft", null)
        val bound = HandoffRehearsalReview.decode(raw)
        if (raw != null) {
            val retained = bound?.let { checkpoint(it.draft.revisionId) }
            val current = bound != null && HandoffRehearsalReview.current(bound, retained, enabled(), System.currentTimeMillis())
            val message = if (!current || bound == null || retained == null) {
                "The retained draft is expired, changed, unavailable or invalid. Discard it before creating another."
            } else buildString {
                appendLine("Recorded source: ${bound.draft.sourceKind.displayName}")
                appendLine("Destination: ${bound.draft.destKind.displayName}")
                appendLine("State: " + if (bound.draft.state == HandoffRehearsalPolicy.DraftState.REVIEWED) "Reviewed" else "Draft")
                appendLine("Expires: ${java.util.Date(bound.draft.expiresAtMs)}")
                appendLine()
                appendLine(bound.draft.contextSummary)
                appendLine("Checkpoint saved: ${java.util.Date(retained.savedAtMs)}")
                appendLine("Retained Git: ${retained.snapshot?.describe() ?: "unknown"}")
                appendLine("Current workspace and task progress have not been verified.")
                appendLine()
                retained.fields.forEach { (field, value) ->
                    appendLine(field.name.lowercase().replace('_', ' '))
                    appendLine(value)
                    appendLine()
                }
                append(HandoffRehearsalPolicy.separationStatement)
            }
            val dialog = AlertDialog.Builder(this).setTitle("Handoff rehearsal · isolated draft")
                .setView(taskMetadataReviewView(message))
                .setNegativeButton("Close", null)
                .setNeutralButton("Discard") { _, _ ->
                    if (prefs.getString("draft", null) == raw) prefs.edit().remove("draft").apply()
                    showHandoffRehearsal()
                }
            if (current && bound != null && bound.draft.state == HandoffRehearsalPolicy.DraftState.DRAFT) {
                dialog.setPositiveButton("Mark reviewed") { _, _ ->
                    if (prefs.getString("draft", null) == raw &&
                        HandoffRehearsalReview.current(bound, checkpoint(bound.draft.revisionId), enabled(), System.currentTimeMillis())) {
                        prefs.edit().putString("draft", HandoffRehearsalReview.encode(HandoffRehearsalReview.reviewed(bound))).apply()
                        showHandoffRehearsal()
                    } else {
                        Toast.makeText(this, "Checkpoint or draft changed. Review again.", Toast.LENGTH_LONG).show()
                        showHandoffRehearsal()
                    }
                }
            }
            dialog.show()
            return
        }
        val choices = ProviderFailoverState.retainedCheckpoints(
            handoffPreferences.getString(ProviderFailoverState.KEY_CHECKPOINT, null)).values
            .filter { it.sourceKind in ProviderOrder.defaults && HandoffRehearsalPolicy.validRevisionId(it.taskId) }
            .sortedByDescending { it.savedAtMs }
        if (choices.isEmpty()) {
            AlertDialog.Builder(this).setTitle("Handoff rehearsal")
                .setMessage("No eligible retained checkpoint. Save a handoff preview first.")
                .setPositiveButton("Back") { _, _ -> showAgentOperationsCenter() }.show()
            return
        }
        AlertDialog.Builder(this).setTitle("Select retained checkpoint")
            .setItems(choices.map { "${it.sourceKind?.displayName} · ${java.util.Date(it.savedAtMs)}" }.toTypedArray()) { _, index ->
                val selected = choices[index]
                val destinations = enabled().filter { it != selected.sourceKind }
                if (destinations.isEmpty()) {
                    Toast.makeText(this, "No other enabled agent is configured.", Toast.LENGTH_LONG).show()
                    return@setItems
                }
                AlertDialog.Builder(this).setTitle("Rehearsal destination")
                    .setItems(destinations.map { it.displayName }.toTypedArray()) { _, destIndex ->
                        val dest = destinations[destIndex]
                        val fields = ProviderFailoverCheckpoint.Field.values()
                        val corrections = BooleanArray(fields.size) { fields[it] !in selected.fields }
                        AlertDialog.Builder(this).setTitle("Flag context needing correction")
                            .setMessage("Select missing or inaccurate fields to correct in the normal handoff editor. Optional fields may be left unselected. The original checkpoint stays unchanged.")
                            .setMultiChoiceItems(fields.map { it.name.lowercase() }.toTypedArray(), corrections) { _, i, checked ->
                                corrections[i] = checked
                            }.setNegativeButton("Cancel", null)
                            .setPositiveButton("Save draft") { _, _ ->
                                val flagged = fields.filterIndexed { i, _ -> corrections[i] }.toSet()
                                val latest = checkpoint(selected.taskId)
                                val draft = HandoffRehearsalReview.create(selected, dest, flagged, System.currentTimeMillis())
                                if (latest != selected || draft == null || prefs.getString("draft", null) != null ||
                                    !HandoffRehearsalReview.current(draft, latest, enabled(), System.currentTimeMillis())) {
                                    Toast.makeText(this, "Checkpoint or destination changed. Select again.", Toast.LENGTH_LONG).show()
                                } else prefs.edit().putString("draft", HandoffRehearsalReview.encode(draft)).apply()
                                showHandoffRehearsal()
                            }.show()
                    }.setNegativeButton("Cancel", null).show()
            }.setNegativeButton("Back") { _, _ -> showAgentOperationsCenter() }.show()
    }

    private fun showCheckpointRecoveryDrill() {
        val svc = service ?: return
        val retained = ProviderFailoverState.retainedCheckpoints(
            handoffPreferences.getString(ProviderFailoverState.KEY_CHECKPOINT, null)).values.sortedByDescending { it.savedAtMs }
        if (retained.isEmpty()) {
            AlertDialog.Builder(this).setTitle("Checkpoint recovery drill")
                .setMessage("No retained checkpoints are available. Save an owner-reviewed handoff preview first.")
                .setPositiveButton("Back") { _, _ -> showAgentOperationsCenter() }.show()
            return
        }
        AlertDialog.Builder(this).setTitle("Select checkpoint for isolated review")
            .setItems(retained.map { checkpoint ->
                "${checkpoint.sourceKind?.displayName ?: "Unknown provider"} · " +
                    AgentTaskHealth.labelAge(checkpoint.savedAtMs, System.currentTimeMillis()) + " · " +
                    checkpoint.fields[ProviderFailoverCheckpoint.Field.GOAL].orEmpty().take(100)
            }.toTypedArray()) { _, index ->
                val selected = retained[index]
                val current = ProviderFailoverState.checkpointForTask(
                    handoffPreferences.getString(ProviderFailoverState.KEY_CHECKPOINT, null), selected.taskId)
                val live = svc.sessions.filter { it.taskTitle != null && !it.userClosed }.mapNotNull {
                    AgentTaskIdentity.create(svc.stableSessionProfileId(it), it.taskUpdatedAtMs)
                }.toSet()
                val saved = svc.recoveryProfiles().filter { it.taskTitle != null }.mapNotNull {
                    AgentTaskIdentity.create(it.id, it.taskUpdatedAtMs)
                }.toSet()
                val preview = CheckpointRecoveryDrill.open(selected, current, live, saved, System.currentTimeMillis())
                if (preview == null) {
                    Toast.makeText(this, "Checkpoint changed or invalid. Select again.", Toast.LENGTH_LONG).show()
                    showCheckpointRecoveryDrill()
                } else {
                    val project = checkpointLocalProject(selected.taskId)
                    val dialog = AlertDialog.Builder(this).setTitle("Recovery drill · isolated review")
                        .setView(taskMetadataReviewView(CheckpointRecoveryDrill.describe(preview) +
                            "\n\nCommitted-tree preview requires an exact local task project and retained Git identity. " +
                            "Dirty, staged and untracked content cannot be recovered from the commit."))
                        .setNegativeButton("Back") { _, _ -> showCheckpointRecoveryDrill() }
                        .setNeutralButton("Export metadata") { _, _ -> reviewRecoveryMetadataExport(selected) }
                    if (project != null && selected.snapshot != null) {
                        dialog.setPositiveButton("Committed tree") { _, _ -> reviewCheckpointTree(selected, project) }
                    } else dialog.setPositiveButton("Close preview") { _, _ -> showAgentOperationsCenter() }
                    dialog.show()
                }
            }.setNegativeButton("Back") { _, _ -> showAgentOperationsCenter() }.show()
    }

    /** Resolve only an exact local task revision. Remote and ambiguous bindings are never inferred. */
    private fun checkpointLocalProject(taskId: String): File? {
        val svc = service ?: return null
        if (AgentTaskIdentity.validLineage(taskId) == null || !env.isInstalled()) return null
        val directories = mutableListOf<String?>()
        svc.sessions.filter { it.taskTitle != null && !it.userClosed }.forEach { session ->
            if (AgentTaskIdentity.create(svc.stableSessionProfileId(session), session.taskUpdatedAtMs) == taskId) {
                val remote = session.remoteLaunchRequiresReview || session.remoteProfileBinding != null || session.remoteProjectPath != null
                directories += session.workingDirectory.takeUnless { remote }
            }
        }
        svc.recoveryProfiles().filter { it.taskTitle != null }.forEach { profile ->
            if (AgentTaskIdentity.create(profile.id, profile.taskUpdatedAtMs) == taskId) {
                val remote = profile.needsRemoteReconnect || profile.remoteProfileBinding != null || profile.remoteProjectPath != null
                directories += profile.workingDirectory.takeUnless { remote }
            }
        }
        if (directories.isEmpty() || directories.any { it == null }) return null
        val resolved = directories.map { directory -> runCatching {
            val linux = LinuxWorkingDirectory.resolve(env.rootfs, requireNotNull(directory))
            File(env.rootfs, linux.trimStart('/'))
        }.getOrNull() }.distinct()
        return resolved.singleOrNull()
    }

    private fun reviewCheckpointTree(checkpoint: ProviderFailoverState.StoredCheckpoint, project: File) {
        val snapshot = checkpoint.snapshot ?: return
        AlertDialog.Builder(this).setTitle("Review committed tree")
            .setMessage("Inspect the retained commit in the matching local project? This reads Git objects only. " +
                "No checkout, fetch, restore or command replay occurs. Dirty, staged and untracked contents are unavailable.")
            .setNegativeButton("Cancel", null).setPositiveButton("Inspect") { _, _ ->
                readCheckpointTree(checkpoint, project, null) { output ->
                    val tree = CheckpointCommittedTree.tree(output, snapshot)
                    if (tree == null || tree.entries.isEmpty()) {
                        Toast.makeText(this, "Committed tree unavailable or empty. No files were changed.", Toast.LENGTH_LONG).show()
                    } else {
                        AlertDialog.Builder(this).setTitle("Committed files · ${tree.entries.size}/${tree.total}")
                            .setItems(tree.entries.map { "${it.mode} · ${it.path}" }.toTypedArray()) { _, index ->
                                val entry = tree.entries[index]
                                if (!entry.regular) {
                                    Toast.makeText(this, "Symlinks and submodules are not opened.", Toast.LENGTH_LONG).show()
                                } else readCheckpointTree(checkpoint, project, entry.oid) { blobOutput ->
                                    val blob = CheckpointCommittedTree.blob(blobOutput, snapshot, entry)
                                    if (blob == null) Toast.makeText(this, "Text preview unavailable or exceeds 8 KiB.", Toast.LENGTH_LONG).show()
                                    else AlertDialog.Builder(this).setTitle("Committed text · ${entry.path}")
                                        .setView(taskMetadataReviewView(blob.text))
                                        .setNegativeButton("Back to files") { _, _ -> reviewCheckpointTree(checkpoint, project) }
                                        .setPositiveButton("Close", null).show()
                                }
                            }.setNegativeButton("Close", null).show()
                    }
                }
            }.show()
    }

    private fun readCheckpointTree(checkpoint: ProviderFailoverState.StoredCheckpoint, project: File,
                                   blob: String?, result: (String) -> Unit) {
        fun current() = ProviderFailoverState.checkpointForTask(
            handoffPreferences.getString(ProviderFailoverState.KEY_CHECKPOINT, null), checkpoint.taskId) == checkpoint &&
            checkpointLocalProject(checkpoint.taskId) == project
        val command = checkpoint.snapshot?.let { CheckpointCommittedTree.command(it, blob) }
        if (command == null || !current()) {
            Toast.makeText(this, "Checkpoint or local project binding changed.", Toast.LENGTH_LONG).show()
            return
        }
        handoffSnapshotRunner?.close()
        val runner = ProjectCommandRunner(env, project)
        handoffSnapshotRunner = runner
        val progress = AlertDialog.Builder(this).setTitle("Inspecting committed objects")
            .setMessage("Reading the retained local commit without changing the checkout.")
            .setNegativeButton("Cancel", null).create()
        progress.setOnDismissListener {
            if (handoffSnapshotRunner === runner) {
                handoffSnapshotRunner = null
                runner.close()
            }
        }
        progress.show()
        val output = StringBuilder()
        var overflow = false
        runner.run(command, object : ProjectCommandRunner.Listener {
            override fun onOutput(text: String) {
                if (output.length + text.length > CheckpointCommittedTree.MAX_OUTPUT) overflow = true
                else if (!overflow) output.append(text)
            }
            override fun onFinished(exitCode: Int?, error: String?) {
                if (handoffSnapshotRunner !== runner) return
                handoffSnapshotRunner = null
                runner.close()
                progress.dismiss()
                if (isFinishing || isDestroyed) return
                if (exitCode != 0 || error != null || overflow || !current()) {
                    Toast.makeText(this@MainActivity,
                        "Local commit unavailable, repository mismatch, or checkpoint binding changed.", Toast.LENGTH_LONG).show()
                } else result(output.toString())
            }
        })
    }

    private fun recoveryMetadataCurrent(reviewed: RecoveryMetadataExport): Boolean =
        ProviderFailoverState.checkpointForTask(
            handoffPreferences.getString(ProviderFailoverState.KEY_CHECKPOINT, null), reviewed.checkpoint.taskId,
        ) == reviewed.checkpoint

    private fun reviewRecoveryMetadataExport(checkpoint: ProviderFailoverState.StoredCheckpoint) {
        if (pendingRecoveryMetadataExport != null) return
        if (RecoveryExportMarker.state(this) != RecoveryExportMarker.State.CLEAR) {
            showRecoveryExportStatus()
            return
        }
        val snapshot = checkpoint.snapshot
        if (snapshot == null || AgentTaskIdentity.validLineage(checkpoint.taskId) == null) {
            Toast.makeText(this, "A valid task revision and retained Git fingerprint are required.", Toast.LENGTH_LONG).show()
            return
        }
        val kinds = ProviderOrder.defaults
        AlertDialog.Builder(this).setTitle("Choose exporting agent label")
            .setItems(kinds.map { it.displayName }.toTypedArray()) { _, index ->
                val bundle = RecoveryBundleExport.forCheckpoint(checkpoint, kinds[index], System.currentTimeMillis())
                val payload = bundle?.let(RecoveryBundleExport::encode)
                if (payload == null || RecoveryBundleExport.decode(payload) != bundle) {
                    Toast.makeText(this, "Metadata could not be encoded safely.", Toast.LENGTH_LONG).show()
                    return@setItems
                }
                val reviewed = RecoveryMetadataExport(checkpoint, payload)
                if (!recoveryMetadataCurrent(reviewed)) {
                    Toast.makeText(this, "Checkpoint changed. Review again.", Toast.LENGTH_LONG).show()
                    return@setItems
                }
                AlertDialog.Builder(this).setTitle("Review exact metadata export")
                    .setMessage("The agent label is owner declared and does not verify authorship. Only the task revision, Git fingerprint, label and timestamp are exported. No checkpoint notes, commands or project paths are included. No import or restore is performed.")
                    .setView(taskMetadataReviewView(payload))
                    .setNegativeButton("Cancel", null).setPositiveButton("Choose destination") { _, _ ->
                        if (!recoveryMetadataCurrent(reviewed) || pendingRecoveryMetadataExport != null) {
                            Toast.makeText(this, "Checkpoint changed or export already pending.", Toast.LENGTH_LONG).show()
                        } else {
                            pendingRecoveryMetadataExport = reviewed
                            runCatching { startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                                addCategory(Intent.CATEGORY_OPENABLE)
                                type = "application/json"
                                putExtra(Intent.EXTRA_TITLE, "clydevibe-recovery-metadata.json")
                            }, REQUEST_RECOVERY_METADATA_EXPORT) }.onFailure {
                                pendingRecoveryMetadataExport = null
                                Toast.makeText(this, "Document picker unavailable.", Toast.LENGTH_LONG).show()
                            }
                        }
                    }.show()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun showRecoveryExportStatus() {
        val state = RecoveryExportMarker.state(this)
        val message = when (state) {
            RecoveryExportMarker.State.CLEAR -> "No unresolved recovery metadata export is recorded."
            RecoveryExportMarker.State.WRITING -> "A recovery metadata write is in progress. Wait for it to finish."
            RecoveryExportMarker.State.UNCERTAIN ->
                "A prior recovery metadata write may have failed or been interrupted. " +
                    "The document may also have completed before the app stopped. " +
                    "Inspect the document you selected in its document provider. " +
                    "SAF cannot guarantee atomic rename or establish completion after a crash. " +
                    "No document location or contents are retained. No automatic retry will occur."
        }
        val time = RecoveryExportMarker.attemptTime(this)?.let {
            java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it))
        }
        val dialog = AlertDialog.Builder(this).setTitle("Recovery export status")
            .setMessage(message + (time?.let { "\n\nAttempt recorded: $it" } ?: ""))
            .setNegativeButton("Close", null)
        if (state == RecoveryExportMarker.State.UNCERTAIN) {
            dialog.setPositiveButton("Acknowledge uncertainty") { _, _ ->
                val cleared = RecoveryExportMarker.acknowledge(this)
                Toast.makeText(this, if (cleared) "Local marker cleared. No document was changed." else
                    "Marker could not be cleared.", Toast.LENGTH_LONG).show()
            }
        }
        dialog.show()
    }

    private fun refreshAttentionBar() {
        val bar = attentionBar ?: return
        val svc = service
        val counts = if (svc == null) emptyMap() else
            TaskAttentionPolicy.visibleCounts(svc.attentionKeys, svc.attentionSettings, isDesktopLayout)
        bar.visibility = if (counts.isEmpty()) View.GONE else View.VISIBLE
        if (counts.isNotEmpty()) {
            val summary = TaskAttentionPolicy.Event.entries.mapNotNull { event ->
                counts[event]?.let { count -> "${event.label}: $count" }
            }.joinToString(" · ")
            bar.text = "Task board · $summary"
            bar.contentDescription = "Open task board. $summary"
        }
    }

    private fun showAttentionActions() {
        val svc = service ?: return
        val counts = TaskAttentionPolicy.visibleCounts(svc.attentionKeys, svc.attentionSettings, isDesktopLayout)
        if (counts.isEmpty()) return
        val message = TaskAttentionPolicy.Event.entries.mapNotNull { event ->
            counts[event]?.let { "${event.label}: $it" }
        }.joinToString("\n")
        AlertDialog.Builder(this).setTitle("Task attention")
            .setMessage(message + "\n\nCounts describe retained metadata only.")
            .setNegativeButton("Close", null)
            .setNeutralButton("Task inbox") { _, _ -> showTaskInbox() }
            .setPositiveButton("Task board") { _, _ -> showTaskBoard() }.show()
    }

    private fun editTaskAttention() {
        val prefs = dev.clydevibe.service.TaskAttentionPreferences(this)
        val saved = prefs.load()
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * dp).toInt(), (8 * dp).toInt(), (16 * dp).toInt(), (8 * dp).toInt())
        }
        panel.addView(TextView(this).apply {
            text = "Choose destinations for each event. Quiet hours suppress all attention routes. " +
                "Desktop applies to the desktop layout, including DeX. The Task board remains available. " +
                "Checks run while the terminal service runs. Android may delay or suppress alerts."
        })
        val choices = TaskAttentionPolicy.Event.entries.associateWith { event ->
            panel.addView(TextView(this).apply { text = event.label })
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            panel.addView(row)
            TaskAttentionPolicy.Surface.entries.associateWith { surface ->
                CheckBox(this).apply {
                    text = when (surface) {
                        TaskAttentionPolicy.Surface.ANDROID -> "Android"
                        TaskAttentionPolicy.Surface.IN_APP -> "In app"
                        TaskAttentionPolicy.Surface.DESKTOP -> "DeX / desktop"
                    }
                    isChecked = surface in saved.routesFor(event)
                    row.addView(this)
                }
            }
        }
        val start = EditText(this).apply {
            hint = "Quiet start (HH:mm, local time)"
            contentDescription = "Quiet hours start"
            setSingleLine(true)
            setText(dev.clydevibe.term.TaskAttentionPolicy.formatMinute(saved.quietStart))
        }
        val end = EditText(this).apply {
            hint = "Quiet end (HH:mm, local time)"
            contentDescription = "Quiet hours end"
            setSingleLine(true)
            setText(dev.clydevibe.term.TaskAttentionPolicy.formatMinute(saved.quietEnd))
        }
        panel.addView(start)
        panel.addView(end)
        panel.addView(TextView(this).apply { text = "Leave both blank for no quiet hours. Overnight windows are supported." })
        val dialog = AlertDialog.Builder(this).setTitle("Task attention notifications")
            .setView(ScrollView(this).apply { addView(panel) })
            .setNegativeButton("Back") { _, _ -> showAgentOperationsCenter() }
            .setPositiveButton("Save", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val a = start.text.toString().trim()
                val b = end.text.toString().trim()
                val from = dev.clydevibe.term.TaskAttentionPolicy.parseMinute(a)
                val to = dev.clydevibe.term.TaskAttentionPolicy.parseMinute(b)
                if (!(a.isEmpty() && b.isEmpty()) && (from == null || to == null || from == to)) {
                    end.error = "Enter two distinct times in 24-hour HH:mm format, or leave both blank"
                    return@setOnClickListener
                }
                val routes = choices.mapValues { (_, boxes) -> boxes.filterValues { it.isChecked }.keys.toSet() }
                    .filterValues { it.isNotEmpty() }
                prefs.save(TaskAttentionPolicy.Settings(routes.keys, from, to, routes))
                service?.refreshTaskAttention()
                refreshAttentionBar()
                dialog.dismiss()
                if (routes.values.any { TaskAttentionPolicy.Surface.ANDROID in it }) requestNotificationPermissionIfNeeded()
            }
        }
        dialog.show()
    }

    private fun showTaskBoard() {
        val svc = service ?: return
        data class TaskRow(
            val title: String, val provider: SessionKind, val workspace: String, val assigned: String,
            val state: AgentTaskState, val updated: Long, val revision: String?, val lineage: String?,
            val session: TerminalSession?,
        )
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * dp).toInt(), (8 * dp).toInt(), (16 * dp).toInt(), (8 * dp).toInt())
        }
        val filters = listOf("All tasks", "Needs attention") + AgentTaskState.entries.filter { it != AgentTaskState.IDLE }.map { it.displayLabel }
        val filter = Spinner(this).apply {
            contentDescription = "Filter task board"
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, filters)
        }
        panel.addView(filter)
        val rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        panel.addView(rows)
        var dialog: AlertDialog? = null
        fun render() {
            rows.removeAllViews()
            val now = System.currentTimeMillis()
            val pending = svc.recoveryProfiles().mapNotNull { item ->
                val title = item.taskTitle ?: return@mapNotNull null
                TaskRow(title, item.kind, item.workspace, "Saved session · ${item.name}", item.taskState,
                    item.taskUpdatedAtMs, AgentTaskIdentity.create(item.id, item.taskUpdatedAtMs), item.taskLineageId, null)
            }
            val live = svc.sessions.mapNotNull { item ->
                val title = item.taskTitle ?: return@mapNotNull null
                TaskRow(title, item.kind, item.workspaceName, "Session #${item.id} · ${item.displayTitle}", item.taskState,
                    item.taskUpdatedAtMs, AgentTaskIdentity.create(svc.stableSessionProfileId(item), item.taskUpdatedAtMs),
                    svc.taskLineageId(item), item)
            }
            val checkpoints = ProviderFailoverState.retainedCheckpoints(
                handoffPreferences.getString(ProviderFailoverState.KEY_CHECKPOINT, null))
            val attempts = handoffPreferences.getString(ProviderFailoverState.KEY_ATTEMPTED, null)
            var displayed = 0
            (live + pending).filter { it.state != AgentTaskState.IDLE }.sortedByDescending { it.updated }.forEach { row ->
                val available = row.session?.let { it.isRunning && !it.userClosed } == true
                val signal = AgentTaskHealth.evaluate(row.state, available, row.updated, now)
                val health = TaskHealthSignals.classifySession(row.updated, 0L, row.state, available, null, now)
                val owners = svc.activeTaskOwners(row.lineage)
                val selection = filters[filter.selectedItemPosition.coerceIn(filters.indices)]
                if (selection != "All tasks" && !(selection == "Needs attention" && (signal.attention || owners.size > 1)) &&
                    selection != row.state.displayLabel) return@forEach
                val sameTask = row.revision?.let { checkpoints[it] }
                val history = row.lineage?.let { ProviderFailoverState.decodeAttempted(attempts, it) }.orEmpty()
                val checkpoint = sameTask?.let {
                    "${AgentTaskHealth.labelAge(it.savedAtMs, now)}" +
                        if (row.revision?.let { id -> it.restore(id, now, 300_000L) } == null) " · not current" else ""
                } ?: "No matching retained checkpoint"
                rows.addView(TextView(this).apply {
                    text = buildString {
                        appendLine(row.title)
                        appendLine("${row.provider.displayName} · ${row.workspace} · ${row.assigned}")
                        appendLine(signal.label)
                        if (health.stalledSession) {
                            val lastInput = row.session?.lastPtyWriteAtMs ?: 0L
                            val lastOutput = row.session?.lastOutputAtMs ?: 0L
                            appendLine("Last terminal input: ${AgentTaskHealth.labelAge(lastInput, now)} · output: ${AgentTaskHealth.labelAge(lastOutput, now)}")
                            appendLine("Check progress with the agent. Terminal activity alone cannot confirm progress or quota.")
                        }
                        appendLine(when {
                            owners.size > 1 -> "Ownership conflict · review active sessions"
                            owners.isEmpty() -> "No active claimed owner"
                            row.session?.let(svc::stableSessionProfileId)?.let { it in owners } == true -> "Active claimed owner"
                            else -> "Claimed by another session"
                        })
                        appendLine("Task update: ${AgentTaskHealth.labelAge(row.updated, now)}")
                        appendLine("Checkpoint: $checkpoint")
                        append("Retained attempted providers: " + history.joinToString(", ") { it.displayName }.ifEmpty { "None" })
                        if (row.session == null) append("\nOpen recovery list")
                    }
                    minHeight = (64 * dp).toInt()
                    setPadding(0, (10 * dp).toInt(), 0, (10 * dp).toInt())
                    isFocusable = true
                    isClickable = true
                    setOnClickListener {
                        val target = row.session
                        if (target == null) {
                            dialog?.dismiss()
                            showRecoveryProfiles()
                        } else if (target in svc.sessions && target.isRunning && !target.userClosed) {
                            current = target
                            attachCurrent()
                            dialog?.dismiss()
                        } else {
                            Toast.makeText(this@MainActivity, "Session no longer running. Refresh the task board.", Toast.LENGTH_LONG).show()
                        }
                    }
                })
                val linked = row.lineage?.let { lineage ->
                    AgentActivityJournal.filter(svc.agentActivityEvents(), null, null, lineage)
                }.orEmpty()
                rows.addView(Button(this).apply {
                    text = "Handoff history (${linked.size})"
                    contentDescription = "Handoff history for ${row.title}"
                    isEnabled = linked.isNotEmpty()
                    setOnClickListener {
                        AlertDialog.Builder(this@MainActivity).setTitle("Task handoff history")
                            .setMessage(linked.joinToString("\n\n") { event ->
                                val time = android.text.format.DateFormat.format("yyyy-MM-dd HH:mm:ss", event.atMs)
                                "$time · ${event.kind.displayName} · ${event.type.label}" +
                                    (event.taskLink?.peer?.let { " · ${it.displayName}" } ?: "")
                            }).setNegativeButton("Close", null).show()
                    }
                })
                displayed++
            }
            if (displayed == 0) rows.addView(TextView(this).apply { text = "No matching tasks." })
        }
        filter.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) = render()
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
        }
        panel.addView(Button(this).apply { text = "Refresh"; setOnClickListener { render() } })
        panel.addView(TextView(this).apply {
            text = "Task claims control tracked ownership only, not native CLI processes. Task updates are not proof of progress; provider attempts are retained names; newer handoffs also have linked activity events."
        })
        render()
        dialog = AlertDialog.Builder(this).setTitle("Task board")
            .setView(ScrollView(this).apply { addView(panel) })
            .setPositiveButton("Back") { _, _ -> showAgentOperationsCenter() }.show()
    }

    private val inboxPrefs by lazy { getSharedPreferences("task_inbox", MODE_PRIVATE) }
    private val inboxAttempts = mutableSetOf<String>()

    private fun updateInbox(expected: TaskInbox.Entry?, replacement: TaskInbox.Entry?): Boolean =
        TaskInboxStore.replace(this, expected, replacement)

    private fun editInboxEntry(entry: TaskInbox.Entry?, intakeDraft: String? = null, fromIntake: Boolean = false) {
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * dp).toInt(), (8 * dp).toInt(), (16 * dp).toInt(), (8 * dp).toInt())
        }
        val task = EditText(this).apply {
            hint = "One-line task request (no credentials)"
            setSingleLine(true)
            isSaveEnabled = false
            setText(entry?.text ?: intakeDraft.orEmpty())
        }
        val priorities = TaskInbox.Priority.entries
        val priority = Spinner(this).apply {
            contentDescription = "Task priority"
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                priorities.map { it.name.lowercase() })
            setSelection(priorities.indexOf(entry?.priority ?: TaskInbox.Priority.NORMAL))
        }
        if (fromIntake) form.addView(TextView(this).apply {
            text = if (intakeDraft == null)
                "Selected source is multiline, oversized or contains recognized sensitive/control text. Write a new nonsecret one-line task; source text is not retained."
            else "Review or edit this selected text before saving. It will only enter the private queue; nothing is sent to a terminal."
        })
        form.addView(task)
        form.addView(priority)
        if (entry?.criteria?.isNotEmpty() == true) form.addView(TextView(this).apply {
            text = "Changing the task text clears prior criterion evidence and verdicts for review again."
        })
        form.addView(TextView(this).apply {
            text = "Scheduling (advisory; does not auto-run):"
        })
        val repeatOptions = listOf("None", "Daily", "Weekly", "Monthly")
        val scheduleRepeat = Spinner(this).apply {
            contentDescription = "Schedule repeat rule"
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, repeatOptions)
            setSelection(entry?.schedulePolicy?.repeat?.let { when (it) {
                SchedulePolicy.RepeatRule.DAILY -> 1
                SchedulePolicy.RepeatRule.WEEKLY -> 2
                SchedulePolicy.RepeatRule.MONTHLY -> 3
                SchedulePolicy.RepeatRule.NONE -> 0
            } } ?: 0)
        }
        val scheduleStart = EditText(this).apply {
            setSingleLine(true)
            isSaveEnabled = false
            hint = "Start YYYY-MM-DDThh:mm:ss±hh:mm (blank = none)"
            entry?.schedulePolicy?.startInstantMs?.let { setText(TaskWorkWindow.format(it)) }
        }
        val scheduleEnd = EditText(this).apply {
            setSingleLine(true)
            isSaveEnabled = false
            hint = "End YYYY-MM-DDThh:mm:ss±hh:mm (blank = none)"
            entry?.schedulePolicy?.endInstantMs?.let { setText(TaskWorkWindow.format(it)) }
        }
        val scheduleDay = Spinner(this).apply {
            contentDescription = "Schedule day of week"
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("Daily (0)", "Mon (1)", "Tue (2)", "Wed (3)", "Thu (4)", "Fri (5)", "Sat (6)", "Sun (7)"))
            setSelection(entry?.schedulePolicy?.dayOfWeek ?: 0)
        }
        val scheduleDesc = EditText(this).apply {
            setSingleLine(true)
            isSaveEnabled = false
            hint = "Schedule description (optional)"
            setText(entry?.schedulePolicy?.description.orEmpty())
        }
        form.addView(scheduleRepeat)
        form.addView(scheduleStart)
        form.addView(scheduleEnd)
        form.addView(scheduleDay)
        form.addView(scheduleDesc)
        form.addView(TextView(this).apply {
            text = "Deadline (advisory; owner review only):"
        })
        val deadlineInstant = EditText(this).apply {
            setSingleLine(true)
            isSaveEnabled = false
            hint = "Deadline YYYY-MM-DDThh:mm:ss±hh:mm (blank = none)"
            entry?.deadlinePolicy?.deadlineInstantMs?.let { setText(TaskWorkWindow.format(it)) }
        }
        val deadlineDesc = EditText(this).apply {
            setSingleLine(true)
            isSaveEnabled = false
            hint = "Deadline description (optional)"
            setText(entry?.deadlinePolicy?.description.orEmpty())
        }
        val deadlinePriority = Spinner(this).apply {
            contentDescription = "Deadline priority agent kind"
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                SessionKind.entries.map { it.displayName })
            setSelection(entry?.deadlinePolicy?.priority?.let { SessionKind.entries.indexOf(it) } ?: 0)
        }
        val deadlineBlocked = EditText(this).apply {
            setSingleLine(true)
            isSaveEnabled = false
            hint = "Blocked at ms (blank = not blocked)"
            entry?.deadlinePolicy?.blockedAtMs?.let { setText(it.toString()) }
        }
        form.addView(deadlineInstant)
        form.addView(deadlineDesc)
        form.addView(deadlinePriority)
        form.addView(deadlineBlocked)
        form.addView(TextView(this).apply {
            text = "Change budget (advisory; owner review only):"
        })
        val budgetCategory = EditText(this).apply {
            setSingleLine(true)
            isSaveEnabled = false
            hint = "Category e.g. files/lines/protected-paths"
            setText(entry?.changeBudget?.category.orEmpty())
        }
        val budgetLimit = EditText(this).apply {
            setSingleLine(true)
            isSaveEnabled = false
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            hint = "Limit count"
            setText(entry?.changeBudget?.limit.toString().orEmpty())
        }
        val budgetCurrent = EditText(this).apply {
            setSingleLine(true)
            isSaveEnabled = false
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            hint = "Current count"
            setText(entry?.changeBudget?.currentCount.toString().orEmpty())
        }
        val budgetPeriod = EditText(this).apply {
            setSingleLine(true)
            isSaveEnabled = false
            hint = "Period reset epoch ms"
            setText(entry?.changeBudget?.periodInstantMs.toString().orEmpty())
        }
        val budgetDesc = EditText(this).apply {
            setSingleLine(true)
            isSaveEnabled = false
            hint = "Budget description (optional)"
            setText(entry?.changeBudget?.description.orEmpty())
        }
        val budgetEnabled = CheckBox(this).apply {
            text = "Enabled"
            isChecked = entry?.changeBudget?.isEnabled ?: true
        }
        form.addView(budgetCategory)
        form.addView(budgetLimit)
        form.addView(budgetCurrent)
        form.addView(budgetPeriod)
        form.addView(budgetDesc)
        form.addView(budgetEnabled)
        val editor = AlertDialog.Builder(this).setTitle(if (entry == null) "New queued task" else "Edit queued task")
            .setView(form).setNegativeButton("Back") { _, _ -> showTaskInbox() }
            .setPositiveButton("Save", null).show()
        editor.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val now = System.currentTimeMillis()
            val text = task.text.toString().trim()
            val selected = priorities[priority.selectedItemPosition]
            val base = if (entry == null) TaskInbox.create(text, selected, now) else TaskInbox.edit(entry, text, selected, now)
            if (base == null) {
                Toast.makeText(this, "Request not saved. Use up to 4,000 single-line characters without credentials; check queue capacity.", Toast.LENGTH_LONG).show()
            } else {
                var updated = base
                // Schedule policy
                val repeatRule = when (scheduleRepeat.selectedItemPosition) {
                    1 -> SchedulePolicy.RepeatRule.DAILY
                    2 -> SchedulePolicy.RepeatRule.WEEKLY
                    3 -> SchedulePolicy.RepeatRule.MONTHLY
                    else -> SchedulePolicy.RepeatRule.NONE
                }
                val startMs = TaskWorkWindow.parse(scheduleStart.text.toString())
                val endMs = TaskWorkWindow.parse(scheduleEnd.text.toString())
                val scheduleDescText = scheduleDesc.text.toString().trim()
                val scheduleDay = when (scheduleDay.selectedItemPosition) {
                    1 -> 1; 2 -> 2; 3 -> 3; 4 -> 4; 5 -> 5; 6 -> 6; 7 -> 7; else -> 0
                }
                val scheduleWindow = if (startMs != null && endMs != null) {
                    SchedulePolicy.WorkWindow(startMs, endMs, scheduleDay,
                        scheduleDescText.takeIf { it.isNotEmpty() }, repeatRule)
                } else null
                updated = updated.copy(schedulePolicy = scheduleWindow, updatedAt = now)
                // Deadline policy
                val deadlineMs = TaskWorkWindow.parse(deadlineInstant.text.toString())
                val deadlineDescText = deadlineDesc.text.toString().trim()
                val deadlineKind = SessionKind.entries[deadlinePriority.selectedItemPosition]
                val deadlineBlockedText = deadlineBlocked.text.toString().trim()
                val deadlineBlockedMs = if (deadlineBlockedText.isNotBlank()) deadlineBlockedText.toLongOrNull() else null
                val deadlinePolicy = if (deadlineMs != null && entry != null) {
                    DeadlinePolicy.Deadline(entry.id, deadlineMs,
                        deadlineKind.takeIf { it != SessionKind.SHELL }, deadlineDescText.takeIf { it.isNotEmpty() },
                        deadlineBlockedMs)
                } else null
                updated = updated.copy(deadlinePolicy = deadlinePolicy, updatedAt = now)
                // Change budget policy
                val budgetCat = budgetCategory.text.toString().trim()
                val budgetLimitText = budgetLimit.text.toString().trim()
                val budgetCurrentText = budgetCurrent.text.toString().trim()
                val budgetPeriodText = budgetPeriod.text.toString().trim()
                val budgetDescText = budgetDesc.text.toString().trim()
                val budgetPol = if (budgetCat.isNotBlank() && budgetLimitText.isNotBlank() &&
                    budgetCurrentText.isNotBlank() && budgetPeriodText.isNotBlank()) {
                    val limitVal = budgetLimitText.toIntOrNull() ?: -1
                    val currentVal = budgetCurrentText.toIntOrNull() ?: -1
                    val periodVal = budgetPeriodText.toLongOrNull() ?: -1L
                    if (limitVal < 0 || currentVal < 0 || periodVal <= 0) null else
                        ChangeBudgetPolicy.Limit(budgetCat, limitVal, budgetDescText.takeIf { it.isNotEmpty() },
                            currentVal, periodVal, budgetEnabled.isChecked)
                } else null
                if (budgetPol == null && budgetCat.isNotEmpty()) {
                    Toast.makeText(this, "Invalid change budget: category, limit, current count and period are required.", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                updated = updated.copy(changeBudget = budgetPol, updatedAt = now)
                if (!updateInbox(entry, updated)) {
                    Toast.makeText(this, "Request not saved. Use up to 4,000 single-line characters without credentials; check queue capacity.", Toast.LENGTH_LONG).show()
                } else {
                    editor.dismiss()
                    showTaskInbox()
                }
            }
        }
    }

    private fun showInboxOverrideHistory(entry: TaskInbox.Entry) {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * dp).toInt(), (8 * dp).toInt(), (16 * dp).toInt(), (8 * dp).toInt())
        }
        val known = TaskInboxStore.load(this).orEmpty().associateBy { it.id }
        panel.addView(TextView(this).apply {
            text = "Retained owner overrides: ${entry.overrideHistory.size}/${TaskOverrideHistory.MAX_EVENTS}. Each applies only to its recorded attempt, never to retries. Older legacy entries may contain only the last saved decision of each type."
        })
        entry.overrideHistory.forEach { event ->
            panel.addView(TextView(this).apply {
                text = buildString {
                    appendLine(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(event.at)) +
                        " · ${event.kind.name.lowercase().replace('_', ' ')} · attempt ${event.attempt.take(8)}")
                    appendLine(event.reason)
                    event.window?.let { appendLine("Reviewed condition: ${it.name.lowercase()}") }
                    event.blocked.sorted().forEach { id ->
                        appendLine("Blocked task: ${known[id]?.text?.take(100) ?: id}")
                    }
                }
                setPadding(0, (10 * dp).toInt(), 0, 0)
            })
        }
        val builder = AlertDialog.Builder(this).setTitle("Override history")
            .setView(ScrollView(this).apply { addView(panel) }).setPositiveButton("Back") { _, _ -> showTaskInbox() }
        if (entry.overrideHistory.isNotEmpty() && entry.state != TaskInbox.State.PREPARING)
            builder.setNeutralButton("Clear history") { _, _ ->
                AlertDialog.Builder(this).setTitle("Clear recorded override history?")
                    .setMessage("This permanently removes this task's retained decisions about prerequisite and work-window exceptions. It does not authorize any new override or alter the task dependencies.")
                    .setNegativeButton("Back") { _, _ -> showInboxOverrideHistory(entry) }
                    .setPositiveButton("Clear") { _, _ ->
                        val next = TaskInbox.clearOverrideHistory(entry, System.currentTimeMillis())
                        if (next == null || !updateInbox(entry, next)) Toast.makeText(this, "Task changed; history not cleared.", Toast.LENGTH_LONG).show()
                        showTaskInbox()
                    }.show()
            }
        builder.show()
    }

    private fun showInboxDecisionLog(entry: TaskInbox.Entry) {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * dp).toInt(), (8 * dp).toInt(), (16 * dp).toInt(), (8 * dp).toInt())
        }
        val dialog = AlertDialog.Builder(this).setTitle("Owner decisions and constraints")
            .setView(ScrollView(this).apply { addView(panel) })
            .setPositiveButton("Back") { _, _ -> showTaskInbox() }.create()
        panel.addView(TextView(this).apply {
            text = "Private owner notes. Kept separately from agent summaries; not automatically sent to the agent."
        })
        fun reload(next: TaskInbox.Entry?) {
            dialog.dismiss()
            if (next == null || !updateInbox(entry, next)) {
                Toast.makeText(this, "Invalid note or task changed. Review the task again.", Toast.LENGTH_LONG).show()
                showTaskInbox()
            } else showInboxDecisionLog(next)
        }
        fun edit(note: TaskDecisionLog.Note?) {
            val form = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding((16 * dp).toInt(), 0, (16 * dp).toInt(), 0) }
            val kinds = TaskDecisionLog.Kind.entries
            val kind = Spinner(this).apply {
                contentDescription = "Owner note type"
                adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, kinds.map { it.name.lowercase() })
                setSelection(kinds.indexOf(note?.kind ?: TaskDecisionLog.Kind.DECISION))
            }
            val input = EditText(this).apply {
                hint = "Owner note (no credentials)"
                setSingleLine(true)
                filters = arrayOf(android.text.InputFilter.LengthFilter(TaskDecisionLog.MAX_NOTE_LENGTH))
                isSaveEnabled = false
                setText(note?.text.orEmpty())
            }
            form.addView(kind); form.addView(input)
            val editor = AlertDialog.Builder(this).setTitle(if (note == null) "Add owner note" else "Edit owner note")
                .setView(form).setNegativeButton("Cancel", null).setPositiveButton("Save", null).show()
            editor.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val value = input.text.toString().trim()
                if (!TaskInbox.validText(value)) {
                    Toast.makeText(this, "Enter a nonsecret, single-line owner note.", Toast.LENGTH_LONG).show()
                } else {
                    editor.dismiss()
                    reload(TaskInbox.updateDecision(entry, note, kinds[kind.selectedItemPosition], value, System.currentTimeMillis()))
                }
            }
        }
        if (entry.decisions.isEmpty()) panel.addView(TextView(this).apply { text = "No owner notes." })
        entry.decisions.sortedBy { it.createdAt }.forEach { note ->
            panel.addView(TextView(this).apply {
                text = "${note.kind.name.lowercase()} · " +
                    java.text.DateFormat.getDateTimeInstance().format(java.util.Date(note.createdAt)) +
                    (if (note.updatedAt != note.createdAt) " · edited " + java.text.DateFormat.getDateTimeInstance().format(java.util.Date(note.updatedAt)) else "") +
                    "\n${note.text}"
                setPadding(0, (10 * dp).toInt(), 0, (4 * dp).toInt())
            })
            if (entry.state != TaskInbox.State.PREPARING) {
                panel.addView(Button(this).apply { text = "Edit note"; setOnClickListener { edit(note) } })
                panel.addView(Button(this).apply {
                    text = "Remove note"
                    setOnClickListener {
                        AlertDialog.Builder(this@MainActivity).setTitle("Remove owner note?")
                            .setMessage("This removes only the selected private note, not agent or project history.")
                            .setNegativeButton("Cancel", null).setPositiveButton("Remove") { _, _ ->
                                reload(TaskInbox.removeDecision(entry, note, System.currentTimeMillis()))
                            }.show()
                    }
                })
            }
        }
        if (entry.state != TaskInbox.State.PREPARING && entry.decisions.size < TaskDecisionLog.MAX_NOTES)
            panel.addView(Button(this).apply { text = "Add decision or constraint"; setOnClickListener { edit(null) } })
        dialog.show()
    }

    private fun showInboxCriteria(entry: TaskInbox.Entry) {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * dp).toInt(), (8 * dp).toInt(), (16 * dp).toInt(), (8 * dp).toInt())
        }
        val dialog = AlertDialog.Builder(this).setTitle("Acceptance criteria")
            .setView(ScrollView(this).apply { addView(panel) })
            .setPositiveButton("Back") { _, _ -> showTaskInbox() }.create()
        panel.addView(TextView(this).apply { text = "Criteria are owner-defined. Link retained build/test results from IDE task history, then review them. A passing run does not independently prove a criterion." })
        fun reload(next: TaskInbox.Entry?) {
            dialog.dismiss()
            if (next != null && updateInbox(entry, next)) showInboxCriteria(next)
            else {
                Toast.makeText(this, "Criterion not changed. Review queue state and constraints.", Toast.LENGTH_LONG).show()
                showTaskInbox()
            }
        }
        entry.criteria.forEach { criterion ->
            panel.addView(TextView(this).apply {
                text = buildString {
                    appendLine(criterion.description)
                    appendLine(criterion.verdict.name.lowercase().replace('_', ' '))
                    criterion.evidence?.let { appendLine("Retained IDE ${it.task} · ${it.status} · exit ${it.exitCode ?: "unknown"} · run ${it.runId.take(8)}") }
                        ?: appendLine("No linked run evidence")
                    criterion.note?.let { append(it) }
                }
                setPadding(0, (12 * dp).toInt(), 0, 0)
            })
            if (entry.state !in setOf(TaskInbox.State.COMPLETE, TaskInbox.State.PREPARING)) {
                panel.addView(Button(this).apply {
                    text = "Review criterion"
                    setOnClickListener {
                        val form = LinearLayout(this@MainActivity).apply {
                            orientation = LinearLayout.VERTICAL
                            setPadding((16 * dp).toInt(), 0, (16 * dp).toInt(), 0)
                        }
                        val review = EditText(this@MainActivity).apply {
                            hint = "Owner evidence assessment or reason (no credentials)"
                            setSingleLine(true)
                            isSaveEnabled = false
                            setText(criterion.note.orEmpty())
                        }
                        val verdicts = TaskAcceptance.Verdict.entries
                        val verdict = Spinner(this@MainActivity).apply {
                            contentDescription = "Criterion assessment"
                            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                                verdicts.map { it.name.lowercase().replace('_', ' ') })
                            setSelection(verdicts.indexOf(criterion.verdict))
                        }
                        form.addView(verdict)
                        form.addView(review)
                        AlertDialog.Builder(this@MainActivity).setTitle("Owner review · ${criterion.description}")
                            .setView(form).setNegativeButton("Cancel", null)
                            .setPositiveButton("Record review") { _, _ ->
                                reload(TaskInbox.reviewCriterion(entry, criterion.id, verdicts[verdict.selectedItemPosition],
                                    review.text.toString().trim(), System.currentTimeMillis()))
                            }.show()
                    }
                })
            }
            if (entry.state == TaskInbox.State.QUEUED) panel.addView(Button(this).apply {
                text = "Remove criterion"
                setOnClickListener {
                    AlertDialog.Builder(this@MainActivity).setTitle("Remove this criterion?")
                        .setMessage("Its linked evidence and review will be removed from this local task.")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Remove") { _, _ -> reload(TaskInbox.removeCriterion(entry, criterion.id, System.currentTimeMillis())) }.show()
                }
            })
        }
        if (entry.state == TaskInbox.State.QUEUED && entry.criteria.size < TaskAcceptance.MAX_CRITERIA) {
            panel.addView(Button(this).apply {
                text = "Add criterion"
                setOnClickListener {
                    val description = EditText(this@MainActivity).apply { hint = "Observable acceptance condition"; setSingleLine(true); isSaveEnabled = false }
                    AlertDialog.Builder(this@MainActivity).setTitle("New acceptance criterion")
                        .setView(description).setNegativeButton("Cancel", null)
                        .setPositiveButton("Add") { _, _ -> reload(TaskInbox.addCriterion(entry, description.text.toString().trim(), System.currentTimeMillis())) }.show()
                }
            })
        }
        dialog.show()
    }

    private fun editInboxDependencies(entry: TaskInbox.Entry, entries: List<TaskInbox.Entry>) {
        val options = entries.filter { it.id != entry.id }
        val selected = options.map { it.id in entry.prerequisites }.toBooleanArray()
        AlertDialog.Builder(this).setTitle("Prerequisite tasks")
            .setMultiChoiceItems(options.map { it.text.take(100) + " · " + it.state.name.lowercase() }.toTypedArray(), selected) { _, index, checked ->
                selected[index] = checked
            }.setNegativeButton("Back") { _, _ -> showTaskInbox() }
            .setPositiveButton("Save prerequisites") { _, _ ->
                val next = TaskInbox.changeDependencies(entries, entry,
                    options.filterIndexed { index, _ -> selected[index] }.map { it.id }.toSet(), System.currentTimeMillis())
                if (next == null || !updateInbox(entry, next)) {
                    Toast.makeText(this, "Prerequisites not saved: cycle, missing task or changed queue.", Toast.LENGTH_LONG).show()
                }
                showTaskInbox()
            }.show()
    }

    private fun editInboxSchedule(entry: TaskInbox.Entry) {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * dp).toInt(), 0, (16 * dp).toInt(), 0)
        }
        panel.addView(TextView(this).apply {
            text = "Optional date and time with explicit UTC offset. Blank removes the limit. Example: " +
                TaskWorkWindow.format(System.currentTimeMillis()) +
                "\nWindow gates preparation and retry, not an already running CLI. No automatic execution."
        })
        fun field(label: String, initial: Long?): EditText {
            panel.addView(TextView(this).apply { text = label })
            return EditText(this).apply {
                setSingleLine(true)
                isSaveEnabled = false
                inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                hint = "YYYY-MM-DDThh:mm:ss±hh:mm"
                setText(initial?.let { TaskWorkWindow.format(it) }.orEmpty())
                panel.addView(this)
            }
        }
        val earliest = field("Earliest preparation (inclusive)", entry.schedule.earliest)
        val latest = field("Window ends (exclusive)", entry.schedule.latest)
        val deadline = field("Deadline", entry.schedule.deadline)
        panel.addView(TextView(this).apply { text = "Schedule policy (gates preparation when set):" })
        val schedRepeat = Spinner(this).apply {
            contentDescription = "Schedule repeat rule"
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("None", "Daily", "Weekly", "Monthly"))
            setSelection(entry.schedulePolicy?.repeat?.let { when (it) {
                SchedulePolicy.RepeatRule.DAILY -> 1
                SchedulePolicy.RepeatRule.WEEKLY -> 2
                SchedulePolicy.RepeatRule.MONTHLY -> 3
                SchedulePolicy.RepeatRule.NONE -> 0
            } } ?: 0)
        }
        panel.addView(schedRepeat)
        val schedStart = field("Schedule start (inclusive)", entry.schedulePolicy?.startInstantMs)
        val schedEnd = field("Schedule end (exclusive)", entry.schedulePolicy?.endInstantMs)
        val schedDay = Spinner(this).apply {
            contentDescription = "Schedule day of week"
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("Daily (0)", "Mon (1)", "Tue (2)", "Wed (3)", "Thu (4)", "Fri (5)", "Sat (6)", "Sun (7)"))
            setSelection(entry.schedulePolicy?.dayOfWeek ?: 0)
        }
        panel.addView(schedDay)
        val schedDesc = EditText(this).apply {
            setSingleLine(true)
            isSaveEnabled = false
            hint = "Schedule description (optional)"
            setText(entry.schedulePolicy?.description.orEmpty())
            panel.addView(this)
        }
        val dialog = AlertDialog.Builder(this).setTitle("Work window and deadline")
            .setView(ScrollView(this).apply { addView(panel) })
            .setNegativeButton("Back") { _, _ -> showTaskInbox() }.setPositiveButton("Save", null).show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val fields = listOf(earliest, latest, deadline, schedStart, schedEnd)
            val parsed = fields.map { TaskWorkWindow.parse(it.text.toString()) }
            if (fields.indices.any { fields[it].text.isNotBlank() && parsed[it] == null }) {
                Toast.makeText(this, "Use a valid date and time with a UTC offset.", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            val repeatRule = when (schedRepeat.selectedItemPosition) {
                1 -> SchedulePolicy.RepeatRule.DAILY
                2 -> SchedulePolicy.RepeatRule.WEEKLY
                3 -> SchedulePolicy.RepeatRule.MONTHLY
                else -> SchedulePolicy.RepeatRule.NONE
            }
            val dayOfWeek = when (schedDay.selectedItemPosition) {
                1 -> 1; 2 -> 2; 3 -> 3; 4 -> 4; 5 -> 5; 6 -> 6; 7 -> 7; else -> 0
            }
            val scheduleWindow = if (parsed[3] != null && parsed[4] != null) {
                val s = parsed[3]!!; val e = parsed[4]!!
                if (e <= s) null else
                    SchedulePolicy.WorkWindow(s, e, dayOfWeek,
                        schedDesc.text.toString().trim().takeIf { it.isNotEmpty() }, repeatRule)
            } else null
            if (parsed[3] != null && parsed[4] != null && scheduleWindow == null) {
                Toast.makeText(this, "Schedule end must follow start.", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            val next = TaskInbox.changeSchedule(entry, TaskWorkWindow.Schedule(parsed[0], parsed[1], parsed[2]),
                System.currentTimeMillis())?.copy(schedulePolicy = scheduleWindow, updatedAt = System.currentTimeMillis())
            if (next == null || !updateInbox(entry, next)) {
                Toast.makeText(this, "Invalid window or task changed. End must follow start.", Toast.LENGTH_LONG).show()
            } else {
                dialog.dismiss()
                showTaskInbox()
            }
        }
    }

    private fun timingSummary(entry: TaskInbox.Entry, timing: TaskWorkWindow.Review): String = buildString {
        when (timing.window) {
            TaskWorkWindow.Window.EARLY -> appendLine("Window not open. Next eligible: " + TaskWorkWindow.format(entry.schedule.earliest!!))
            TaskWorkWindow.Window.CLOSED -> appendLine("Work window closed. Edit it or explicitly override before preparing.")
            TaskWorkWindow.Window.CLOCK_INVALID -> appendLine("Clock changed. Correct device time before preparing.")
            TaskWorkWindow.Window.OPEN -> if (entry.schedule.latest != null) appendLine("Window open until " + TaskWorkWindow.format(entry.schedule.latest))
        }
        entry.schedule.deadline?.let { appendLine("Deadline: " + TaskWorkWindow.format(it) + " · " + timing.deadline.name.lowercase().replace('_', ' ')) }
        if (timing.stale) appendLine("Task metadata is at least 24 hours old. Review before preparing.")
    }.trim()

    private fun readinessDestination(target: TerminalSession) = TaskReadiness.Destination(
        target.id, target.kind, target.workspaceName, target.workingDirectory, target.observedProcessId,
        target.startedAtMs, target.observedProcessStartTicks, target.remoteProfileBinding, target.remoteProjectPath, target.remoteLaunchRequiresReview)

    private fun readinessRequiredTools(destination: TaskReadiness.Destination): Set<String> {
        if (destination.remoteBinding != null || destination.remoteProject != null || destination.remoteReview) return emptySet()
        val root = runCatching {
            File(env.rootfs, LinuxWorkingDirectory.resolve(env.rootfs, destination.directory).trimStart('/')).canonicalFile
        }.getOrNull() ?: return emptySet()
        return getSharedPreferences("run_required_tools", MODE_PRIVATE).getStringSet(root.absolutePath, emptySet())
            .orEmpty().intersect(RunEnvironmentObservation.tools.toSet())
    }

    private fun captureTaskReadiness(target: TerminalSession, done: (TaskReadiness.Report) -> Unit) {
        val destination = readinessDestination(target)
        val remote = destination.remoteBinding != null || destination.remoteProject != null || destination.remoteReview
        val path = if (remote) null else runCatching { LinuxWorkingDirectory.resolve(env.rootfs, destination.directory) }.getOrNull()
        val available = path?.let { runCatching { android.os.StatFs(File(env.rootfs, it.trimStart('/')).absolutePath).availableBytes }.getOrNull() }
        val network = runCatching {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
            cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        }.getOrNull()
        val started = System.currentTimeMillis()
        val required = readinessRequiredTools(destination)
        fun finish(git: HandoffGitSnapshot?, provider: ProviderLocalStatus.Entry?, toolPath: Map<String, Boolean?>? = null) {
            if (!isFinishing && !isDestroyed) done(TaskReadiness.Report(started, destination, git, available, network, provider, required, toolPath))
        }
        fun captureTools(git: HandoffGitSnapshot?, provider: ProviderLocalStatus.Entry?) {
            if (path == null || required.isEmpty() || !env.isInstalled()) { finish(git, provider); return }
            taskReadinessRunner?.close()
            val runner = ProjectCommandRunner(env, File(env.rootfs, path.trimStart('/')))
            taskReadinessRunner = runner
            val progress = AlertDialog.Builder(this).setTitle("Inspecting configured required tools")
                .setMessage("Local command PATH only; active CLI and remote environment may differ.")
                .setNegativeButton("Cancel", null).create()
            progress.setOnDismissListener {
                if (taskReadinessRunner === runner) {
                    taskReadinessRunner = null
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
                        if (taskReadinessRunner !== runner) return
                        taskReadinessRunner = null
                        runner.close()
                        progress.dismiss()
                        val sample = if (exitCode == 0 && error == null && !overflow)
                            RunEnvironmentObservation.parse(output.toString(), System.currentTimeMillis()) else null
                        finish(git, provider, sample?.path)
                    }
                })
        }
        fun inventory(git: HandoffGitSnapshot?) {
            if (path == null || !env.isInstalled()) { finish(git, null); return }
            taskReadinessRunner?.close()
            val runner = ProjectCommandRunner(env, File(env.rootfs, "root"))
            taskReadinessRunner = runner
            val progress = AlertDialog.Builder(this).setTitle("Inspecting local provider inventory")
                .setMessage("Read-only package and executable metadata; no provider command, credentials or network request.")
                .setNegativeButton("Cancel", null).create()
            progress.setOnDismissListener {
                if (taskReadinessRunner === runner) {
                    taskReadinessRunner = null
                    runner.close()
                }
            }
            progress.show()
            val output = StringBuilder()
            var overflow = false
            runner.run("/usr/bin/python3 -I /usr/local/bin/clydevibe-provider-status", object : ProjectCommandRunner.Listener {
                override fun onOutput(text: String) {
                    if (output.length + text.length > 2048) overflow = true else if (!overflow) output.append(text)
                }
                override fun onFinished(exitCode: Int?, error: String?) {
                    if (taskReadinessRunner !== runner) return
                    taskReadinessRunner = null
                    runner.close()
                    progress.dismiss()
                    val result = if (exitCode == 0 && error == null && !overflow)
                        ProviderLocalStatus.parse(output.toString())?.entries?.singleOrNull { it.kind == target.kind } else null
                    captureTools(git, result)
                }
            })
        }
        if (path == null || !env.isInstalled()) inventory(null)
        else captureHandoffGit(path) { inventory(it) }
    }

    private fun previewInboxDispatch(entry: TaskInbox.Entry) {
        val entries = TaskInbox.decode(inboxPrefs.getString("entries", null))
        val live = service?.sessions.orEmpty().filter { it.isRunning && !it.userClosed && it.kind != SessionKind.SHELL }
        val plan = entries?.let {
            TaskDispatchPreview.inspect(it, entry, live.map { target -> target.kind }, System.currentTimeMillis())
        }
        if (plan == null) {
            Toast.makeText(this, "Queue changed. Review again.", Toast.LENGTH_LONG).show()
            showTaskInbox()
            return
        }
        val review = buildString {
            appendLine("Exact text that would be pasted (not a command executed by ClydeVibe):")
            appendLine(plan.exactText)
            appendLine()
            appendLine("Available destination tabs (configured directories; actual CLI state unknown)")
            appendLine(live.filter { it.kind in plan.destinations }.joinToString("\n") {
                "${it.kind.displayName} · ${it.workspaceName} · ${it.workingDirectory}"
            }.ifEmpty { "None; open an agent first." })
            appendLine()
            appendLine("Approval points")
            appendLine(if (plan.templateReady) "Template: first checkpoint satisfied or not configured." else "Template: first checkpoint must be reviewed.")
            appendLine("Prerequisites: ${plan.blockers.size} incomplete; override requires a reason.")
            appendLine("Work window: ${plan.timing.window.name.lowercase()} · deadline ${plan.timing.deadline.name.lowercase()}" +
                if (plan.timing.stale) " · stale metadata; review required." else "")
            appendLine("Artifact verification: " + (plan.requiredArtifacts?.let { "$it required receipt(s); digest not checked." }
                ?: "Required receipt missing; preparation blocked."))
            if (plan.overrideHistoryFull) appendLine("Override history lacks space for required decisions.")
            appendLine("Destination readiness and exact queue checks happen during preparation.")
            appendLine("Final approval: owner confirms paste, then separately submits in the CLI.")
            appendLine()
            append("Generated commands, files, tool effects and network actions are unknown until the provider acts. This preview runs no command, makes no network request, changes no queue state, and performs no paste.")
        }
        AlertDialog.Builder(this).setTitle("Dispatch dry run")
            .setView(taskMetadataReviewView(review))
            .setPositiveButton("Back") { _, _ -> showTaskInbox() }.show()
    }

    private fun prepareInboxEntry(entry: TaskInbox.Entry, reviewedBlockers: Set<String> = emptySet(),
                                  overrideReason: String? = null, reviewedTiming: TaskWorkWindow.Review? = null,
                                  windowReason: String? = null, verifiedArtifacts: List<TaskInbox.ArtifactCheck>? = null) {
        if (!TaskTemplates.canPrepare(entry.template)) {
            Toast.makeText(this, "Review the first template checkpoint before preparing.", Toast.LENGTH_LONG).show()
            reviewTemplateSteps(entry)
            return
        }
        val entries = TaskInbox.decode(inboxPrefs.getString("entries", null))
        if (entries == null) {
            Toast.makeText(this, "Stored queue is unavailable.", Toast.LENGTH_LONG).show()
            showTaskInbox()
            return
        }
        val blocked = TaskInbox.blockers(entries, entry)
        if (blocked == null) {
            Toast.makeText(this, "Task or queue changed. Review again.", Toast.LENGTH_LONG).show()
            showTaskInbox()
            return
        }
        if (blocked.isNotEmpty() && overrideReason == null) {
            val form = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding((16 * dp).toInt(), 0, (16 * dp).toInt(), 0)
            }
            form.addView(TextView(this).apply {
                text = "Missing completed prerequisites:\n" + entries.filter { it.id in blocked }
                    .joinToString("\n") { "• " + it.text.take(120) } + "\nOverride only after reviewing the unavailable outputs."
            })
            val reason = EditText(this).apply { hint = "Owner override reason (no credentials)"; setSingleLine(true); isSaveEnabled = false }
            form.addView(reason)
            val review = AlertDialog.Builder(this).setTitle("Task blocked")
                .setView(form).setNegativeButton("Back") { _, _ -> showTaskInbox() }.setPositiveButton("Review override", null).show()
            review.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val justification = reason.text.toString().trim()
                if (justification.length > 500 || !TaskInbox.validText(justification)) {
                    Toast.makeText(this, "Enter a bounded nonsecret override reason.", Toast.LENGTH_LONG).show()
                } else {
                    review.dismiss()
                    prepareInboxEntry(entry, blocked, justification)
                }
            }
            return
        }
        if (blocked != reviewedBlockers) {
            Toast.makeText(this, "Prerequisites changed. Review the task again.", Toast.LENGTH_LONG).show()
            showTaskInbox()
            return
        }
        val timing = TaskWorkWindow.review(entry.schedule, entry.updatedAt, System.currentTimeMillis(), blocked.isNotEmpty())
        if (timing.window == TaskWorkWindow.Window.CLOCK_INVALID || (reviewedTiming != null && reviewedTiming != timing)) {
            Toast.makeText(this, "Clock or work-window status changed. Review again.", Toast.LENGTH_LONG).show()
            showTaskInbox()
            return
        }
        if (timing.window != TaskWorkWindow.Window.OPEN && windowReason == null) {
            val form = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding((16 * dp).toInt(), 0, (16 * dp).toInt(), 0)
            }
            form.addView(TextView(this).apply { text = timingSummary(entry, timing) })
            val reason = EditText(this).apply {
                hint = "Owner window override reason (no credentials)"
                setSingleLine(true)
                isSaveEnabled = false
            }
            form.addView(reason)
            val review = AlertDialog.Builder(this).setTitle("Outside work window").setView(form)
                .setNegativeButton("Back") { _, _ -> showTaskInbox() }.setPositiveButton("Review override", null).show()
            review.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val justification = reason.text.toString().trim()
                if (justification.length > 500 || !TaskInbox.validText(justification)) {
                    Toast.makeText(this, "Enter a bounded nonsecret override reason.", Toast.LENGTH_LONG).show()
                } else {
                    review.dismiss()
                    prepareInboxEntry(entry, blocked, overrideReason, timing, justification, verifiedArtifacts)
                }
            }
            return
        }
        val additionalEvents = (if (blocked.isNotEmpty()) 1 else 0) + (if (timing.window != TaskWorkWindow.Window.OPEN) 1 else 0)
        if (entry.overrideHistory.size + additionalEvents > TaskOverrideHistory.MAX_EVENTS) {
            Toast.makeText(this, "Override history is full. Review and explicitly clear it before recording another override.", Toast.LENGTH_LONG).show()
            showInboxOverrideHistory(entry)
            return
        }
        val requirements = TaskInbox.artifactRequirements(entries, entry)
        if (requirements == null) {
            Toast.makeText(this, "A required prerequisite artifact receipt is missing. Attach it to the prerequisite first.", Toast.LENGTH_LONG).show()
            showTaskInbox()
            return
        }
        if (verifiedArtifacts != null && verifiedArtifacts.map { it.requirement } != requirements) {
            Toast.makeText(this, "Prerequisite artifacts changed. Review again.", Toast.LENGTH_LONG).show()
            showTaskInbox()
            return
        }
        if (requirements.isNotEmpty() && verifiedArtifacts == null) {
            fun verifyNext(done: List<TaskInbox.ArtifactCheck>) {
                if (done.size == requirements.size) {
                    prepareInboxEntry(entry, blocked, overrideReason, timing, windowReason, done)
                    return
                }
                val next = requirements[done.size]
                verifyPrerequisiteArtifact(next) { matches ->
                    if (matches) verifyNext(done + TaskInbox.ArtifactCheck(next, System.currentTimeMillis()))
                    else {
                        Toast.makeText(this, "Artifact verification cancelled or failed. Nothing was pasted.", Toast.LENGTH_LONG).show()
                        showTaskInbox()
                    }
                }
            }
            verifyNext(emptyList())
            return
        }
        val svc = service ?: return
        val agents = svc.sessions.filter { it.kind != SessionKind.SHELL && it.isRunning && !it.userClosed }
        if (agents.isEmpty()) {
            Toast.makeText(this, "Open and prepare a native agent CLI first.", Toast.LENGTH_LONG).show()
            showTaskInbox()
            return
        }
        AlertDialog.Builder(this).setTitle("Choose destination (no submission)")
            .setItems(agents.map { "${it.kind.displayName} · ${it.workspaceName} · ${it.displayTitle}" }.toTypedArray()) { _, index ->
                val target = agents[index]
                captureTaskReadiness(target) { report ->
                if (target !in svc.sessions || !target.isRunning || target.userClosed ||
                    !TaskReadiness.current(report, readinessDestination(target), System.currentTimeMillis()) ||
                    report.requiredTools != readinessRequiredTools(readinessDestination(target))) {
                    Toast.makeText(this, "Destination or readiness review changed. Review again.", Toast.LENGTH_LONG).show()
                    showTaskInbox()
                    return@captureTaskReadiness
                }
                AlertDialog.Builder(this).setTitle("Review queued request")
                    .setMessage("${entry.text}\n\nAcceptance criteria: " +
                        entry.criteria.joinToString("; ") { it.description }.ifEmpty { "None defined" } +
                        (if (entry.decisions.isEmpty()) "" else "\n\nOwner notes (not included in paste):\n" +
                            entry.decisions.joinToString("\n") { "${it.kind.name.lowercase()}: ${it.text}" }) +
                        "\n\n" + (overrideReason?.let { "Reviewed dependency override: $it\n\n" } ?: "") +
                        (windowReason?.let { "Reviewed window override: $it\n\n" } ?: "") +
                        timingSummary(entry, timing).let { if (it.isBlank()) "" else "$it\n\n" } + "Destination: ${target.kind.displayName} · ${target.workspaceName}\n\n" +
                        TaskReadiness.describe(report) + "\n\nMake sure the CLI is ready for text. ClydeVibe will paste this exact line into the PTY without pressing Enter. Only you can submit it.")
                    .setNegativeButton("Back") { _, _ -> showTaskInbox() }
                    .setPositiveButton("Paste for review") { _, _ ->
                        val latest = TaskInbox.decode(inboxPrefs.getString("entries", null))
                        val next = latest?.let {
                            TaskInbox.prepare(entry, target.kind, System.currentTimeMillis(), it, reviewedBlockers, overrideReason, timing, windowReason, verifiedArtifacts.orEmpty())
                        }
                        if (target !in svc.sessions || !target.isRunning || target.userClosed ||
                            !TaskReadiness.current(report, readinessDestination(target), System.currentTimeMillis()) ||
                            report.requiredTools != readinessRequiredTools(readinessDestination(target)) ||
                            next == null || !updateInbox(entry, next)) {
                            Toast.makeText(this, "Queue or destination changed. Nothing was pasted.", Toast.LENGTH_LONG).show()
                            showTaskInbox()
                        } else {
                            val attempt = next.attempt!!
                            inboxAttempts.add(attempt)
                            current = target
                            attachCurrent()
                            target.pasteWithTransportReceipt(next.text) { delivered ->
                                inboxAttempts.remove(attempt)
                                val receipt = TaskInbox.receipt(next, attempt, delivered, System.currentTimeMillis())
                                val saved = receipt != null && updateInbox(next, receipt)
                                if (!isFinishing && !isDestroyed) {
                                    Toast.makeText(this, when {
                                        !saved -> "Paste outcome could not be saved; inspect terminal and queue before retrying."
                                        delivered -> "Text reached PTY, not submitted. Review it and press Enter yourself."
                                        else -> "Paste not confirmed. Inspect terminal before retrying; delivery may have occurred."
                                    }, Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    }.show()
                }
            }.setNegativeButton("Back") { _, _ -> showTaskInbox() }.show()
    }

    private fun taskMetadataReviewView(payload: String): ScrollView = ScrollView(this).apply {
        addView(TextView(this@MainActivity).apply {
            text = payload
            setTextIsSelectable(true)
            typeface = Typeface.MONOSPACE
            setPadding((12 * dp).toInt(), (8 * dp).toInt(), (12 * dp).toInt(), (8 * dp).toInt())
        })
    }

    private fun selectTaskExport(entries: List<TaskInbox.Entry>, recovery: Boolean = false, encrypted: Boolean = false) {
        if (pendingTaskExport != null) return
        val eligible = entries.filter { it.state != TaskInbox.State.PREPARING }
        if (eligible.isEmpty()) {
            Toast.makeText(this, "No exportable requests.", Toast.LENGTH_SHORT).show()
            return
        }
        val selected = BooleanArray(eligible.size)
        AlertDialog.Builder(this).setTitle("Select up to 16 requests")
            .setMultiChoiceItems(eligible.map { "${it.priority.name.lowercase()} · ${it.text.take(100)}" }.toTypedArray(), selected) { _, index, checked ->
                selected[index] = checked
            }.setNegativeButton("Back") { _, _ -> showTaskInbox() }
            .setPositiveButton("Review selected tasks") { _, _ ->
                val ids = eligible.indices.filter { selected[it] }.map { eligible[it].id }.toSet()
                if (recovery) {
                    selectRecoveryScope(entries, ids)
                    return@setPositiveButton
                }
                val notes = android.widget.CheckBox(this).apply { text = "Include private owner decision and constraint notes"; isChecked = false }
                AlertDialog.Builder(this).setTitle("Portable metadata scope")
                    .setMessage("Only selected requests, priority, schedule, prerequisite links and acceptance descriptions. Select every prerequisite. All imported requests will be queued again. No provider, run evidence, completion state, original identifiers, override history or project files.")
                    .setView(notes).setNegativeButton("Back") { _, _ -> showTaskInbox() }
                    .setPositiveButton("Preview exact file") { _, _ ->
                        val rows = PortableTaskMetadata.select(entries, ids, notes.isChecked)
                        val payload = rows?.let { runCatching { PortableTaskMetadata.encode(it) }.getOrNull() }
                        if (payload == null || TaskInboxStore.load(this) != entries) {
                            Toast.makeText(this, "Select 1–16 tasks including all prerequisites, within the file limit. Queue must be unchanged.", Toast.LENGTH_LONG).show()
                            showTaskInbox()
                        } else AlertDialog.Builder(this).setTitle(if (encrypted) "Review task metadata before encryption" else "Review exact unencrypted export")
                            .setView(taskMetadataReviewView(payload))
                            .setNegativeButton("Back") { _, _ -> showTaskInbox() }
                            .setPositiveButton("Choose destination") { _, _ ->
                                if (!encrypted) chooseTaskExportDocument(TaskExport(entries, payload))
                                else requestTaskPassphrase("Protect task metadata") { password ->
                                    Thread {
                                        val envelope = try { EncryptedTaskMetadata.seal(payload, password) } finally { password.fill('\u0000') }
                                        runOnUiThread {
                                            if (isFinishing || isDestroyed) return@runOnUiThread
                                            if (envelope == null || TaskInboxStore.load(this) != entries)
                                                Toast.makeText(this, "Encryption failed or queue changed. Review again.", Toast.LENGTH_LONG).show()
                                            else chooseTaskExportDocument(TaskExport(entries, envelope, encrypted = true))
                                        }
                                    }.start()
                                }
                            }.show()
                    }.show()
            }.show()
    }

    private fun selectRecoveryScope(entries: List<TaskInbox.Entry>, ids: Set<String>) {
        if (PortableTaskMetadata.select(entries, ids, false) == null || TaskInboxStore.load(this) != entries) {
            Toast.makeText(this, "Select 1–16 tasks including their prerequisites from the current queue.", Toast.LENGTH_LONG).show()
            showTaskInbox()
            return
        }
        val checkpoints = ProviderFailoverState.retainedCheckpoints(
            handoffPreferences.getString(ProviderFailoverState.KEY_CHECKPOINT, null))
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * dp).toInt(), (8 * dp).toInt(), (16 * dp).toInt(), (8 * dp).toInt())
        }
        panel.addView(TextView(this).apply {
            text = "Export-only review bundle. Checkpoints are separate retained owner notes, not proven task matches. " +
                "Evidence is retained runner metadata, not logs or independent verification. No session identity or execution authority is restored."
        })
        val notes = CheckBox(this).apply { text = "Include selected requests’ owner decision notes"; panel.addView(this) }
        panel.addView(TextView(this).apply { text = "Select up to 16 checkpoints (optional)" })
        val checkpointChoices = checkpoints.entries.sortedByDescending { it.value.savedAtMs }.map { (id, checkpoint) ->
            id to CheckBox(this).apply {
                text = "${checkpoint.sourceKind?.displayName ?: "Unknown provider"} · " +
                    "${AgentTaskHealth.labelAge(checkpoint.savedAtMs, System.currentTimeMillis())} · " +
                    checkpoint.fields[ProviderFailoverCheckpoint.Field.GOAL].orEmpty().take(100)
                panel.addView(this)
            }
        }
        panel.addView(TextView(this).apply { text = "Select up to 32 linked evidence records (optional)" })
        val evidenceChoices = entries.filter { it.id in ids }.flatMap { entry ->
            entry.criteria.filter { it.evidence != null }.map { criterion ->
                TaskRecoveryBundle.EvidenceSelection(entry.id, criterion.id) to CheckBox(this).apply {
                    text = "${entry.text.take(70)} · ${criterion.description.take(100)} · ${criterion.evidence?.task} / ${criterion.evidence?.status}"
                    panel.addView(this)
                }
            }
        }
        panel.addView(TextView(this).apply { text = "Select artifact receipts (optional, fingerprints only)" })
        val artifactChoices = entries.filter { it.id in ids }.flatMap { entry ->
            entry.artifacts.map { receipt ->
                TaskRecoveryBundle.ArtifactSelection(entry.id, receipt.digest) to CheckBox(this).apply {
                    text = "${entry.text.take(60)} · ${receipt.kind} · ${receipt.digest.take(12)}"
                    panel.addView(this)
                }
            }
        }
        val reviews = CheckBox(this).apply {
            text = "Include owner-reported independent reviews for selected tasks"
            panel.addView(this)
        }
        AlertDialog.Builder(this).setTitle("Recovery bundle scope")
            .setView(ScrollView(this).apply { addView(panel) })
            .setNegativeButton("Back") { _, _ -> showTaskInbox() }
            .setPositiveButton("Preview exact file") { _, _ ->
                val selected = checkpoints.filterKeys { key -> checkpointChoices.any { it.first == key && it.second.isChecked } }
                val evidence = evidenceChoices.filter { it.second.isChecked }.map { it.first }.toSet()
                val artifacts = artifactChoices.filter { it.second.isChecked }.map { it.first }.toSet()
                val payload = TaskRecoveryBundle.encode(entries, ids, notes.isChecked, selected, evidence, artifacts, reviews.isChecked)
                val reviewed = payload?.let { TaskExport(entries, it, selected) }
                if (reviewed == null || !taskExportCurrent(reviewed)) {
                    Toast.makeText(this, "Selection exceeds limits, is invalid, or changed. Review again.", Toast.LENGTH_LONG).show()
                    showTaskInbox()
                } else AlertDialog.Builder(this).setTitle("Review exact unencrypted recovery file")
                    .setMessage("Review every field. Known sensitive patterns are filtered, but remove any other private details before sharing.")
                    .setView(taskMetadataReviewView(reviewed.payload))
                    .setNegativeButton("Back") { _, _ -> showTaskInbox() }
                    .setPositiveButton("Choose destination") { _, _ ->
                        pendingTaskExport = reviewed
                        runCatching { startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE)
                            type = "application/json"
                            putExtra(Intent.EXTRA_TITLE, "clydevibe-recovery-review.json")
                        }, REQUEST_EXPORT_TASKS) }.onFailure {
                            pendingTaskExport = null
                            Toast.makeText(this, "Document picker unavailable.", Toast.LENGTH_LONG).show()
                        }
                    }.show()
            }.show()
    }

    private fun requestTaskPassphrase(title: String, accept: (CharArray) -> Unit) {
        val input = EditText(this).apply {
            hint = "Passphrase (16–256 characters)"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            filters = arrayOf(android.text.InputFilter.LengthFilter(256))
            isSaveEnabled = false
        }
        val dialog = AlertDialog.Builder(this).setTitle(title)
            .setMessage("Keep this passphrase separately from the file. ClydeVibe cannot recover it.")
            .setView(input).setNegativeButton("Cancel", null).setPositiveButton("Continue", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (input.length() !in 16..256) input.error = "Enter at least 16 characters."
                else {
                    val password = CharArray(input.length()) { input.text[it] }
                    input.text.clear()
                    dialog.dismiss()
                    accept(password)
                }
            }
        }
        dialog.show()
    }

    private fun chooseTaskExportDocument(reviewed: TaskExport) {
        if (pendingTaskExport != null || !taskExportCurrent(reviewed)) return
        pendingTaskExport = reviewed
        runCatching { startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = if (reviewed.encrypted) "application/octet-stream" else "application/json"
            putExtra(Intent.EXTRA_TITLE, if (reviewed.encrypted) "clydevibe-tasks.cvenc" else "clydevibe-tasks.json")
        }, REQUEST_EXPORT_TASKS) }.onFailure {
            pendingTaskExport = null
            Toast.makeText(this, "Document picker unavailable.", Toast.LENGTH_LONG).show()
        }
    }

    private fun openEncryptedTaskImport() {
        runCatching { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }, REQUEST_IMPORT_ENCRYPTED_TASKS) }.onFailure {
            Toast.makeText(this, "Document picker unavailable.", Toast.LENGTH_LONG).show()
        }
    }

    private fun openTaskImport() {
        runCatching { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
        }, REQUEST_IMPORT_TASKS) }.onFailure {
            Toast.makeText(this, "Document picker unavailable.", Toast.LENGTH_LONG).show()
        }
    }

    private fun reviewImportedTasks(rows: List<PortableTaskMetadata.Row>, source: String) {
        val existing = TaskInboxStore.load(this)
        val payload = runCatching { PortableTaskMetadata.encode(rows) }.getOrNull()
        if (existing == null || payload == null || existing.size + rows.size > TaskInbox.MAX_ITEMS) {
            Toast.makeText(this, "Invalid queue, file or insufficient task capacity. Nothing imported.", Toast.LENGTH_LONG).show()
            return
        }
        AlertDialog.Builder(this).setTitle("Review ${rows.size} new queued requests")
            .setView(taskMetadataReviewView("Source: $source\n\nAll tasks get new local identities. No agent will start, no request will submit, and no prior review or completion is restored. Re-import creates another copy.\n\n$payload"))
            .setNegativeButton("Cancel", null).setPositiveButton("Import into queue") { _, _ ->
                val saved = TaskInboxStore.importQueued(this, existing, rows, System.currentTimeMillis())
                Toast.makeText(this, if (saved) "New tasks imported into private queue." else "Queue changed or capacity exceeded; nothing imported.", Toast.LENGTH_LONG).show()
                showTaskInbox()
            }.show()
    }

    private fun recordIndependentReview(entry: TaskInbox.Entry) {
        val evidence = (entry.criteria.mapNotNull { it.evidence?.let { e -> e.digest to e.task } } +
            entry.artifacts.map { it.digest to it.kind.name }).distinctBy { it.first }
        if (evidence.isEmpty()) {
            Toast.makeText(this, "Link retained evidence to a criterion first.", Toast.LENGTH_LONG).show()
            showTaskInbox()
            return
        }
        AlertDialog.Builder(this).setTitle("Select reviewed evidence")
            .setItems(evidence.map { "${it.second} · ${it.first.take(12)}" }.toTypedArray()) { _, index ->
                val selected = evidence[index]
                val providers = ProviderOrder.defaults
                AlertDialog.Builder(this).setTitle("Identify author provider")
                    .setItems(providers.map { it.displayName }.toTypedArray()) { _, authorIndex ->
                        val author = providers[authorIndex]
                        val reviewers = providers.filter { it != author }
                        AlertDialog.Builder(this).setTitle("Identify reviewer provider")
                            .setItems(reviewers.map { it.displayName }.toTypedArray()) { _, reviewerIndex ->
                                editIndependentReview(entry, selected.first, author, reviewers[reviewerIndex])
                            }.setNegativeButton("Back") { _, _ -> showTaskInbox() }.show()
                    }.setNegativeButton("Back") { _, _ -> showTaskInbox() }.show()
            }.setNegativeButton("Back") { _, _ -> showTaskInbox() }.show()
    }

    private fun editIndependentReview(entry: TaskInbox.Entry, fingerprint: String, author: SessionKind, reviewer: SessionKind) {
        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        panel.addView(TextView(this).apply {
            text = "Record an independently obtained review. Author and reviewer identities are owner-reported. Evidence: ${fingerprint.take(12)}. No provider is invoked."
        })
        val verdicts = IndependentReview.Verdict.entries
        val verdict = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, verdicts.map { it.name })
        }
        val findings = EditText(this).apply { hint = "Reviewer findings" }
        val comparison = EditText(this).apply { hint = "Comparison with author summary" }
        panel.addView(verdict); panel.addView(findings); panel.addView(comparison)
        val dialog = AlertDialog.Builder(this).setTitle("${author.displayName} · ${reviewer.displayName}")
            .setView(ScrollView(this).apply { addView(panel) })
            .setNegativeButton("Back") { _, _ -> showTaskInbox() }.setPositiveButton("Review record", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val record = IndependentReview.Record(author, reviewer, fingerprint, verdicts[verdict.selectedItemPosition],
                    findings.text.toString().trim(), comparison.text.toString().trim(), System.currentTimeMillis())
                val updated = TaskInbox.addIndependentReview(entry, record)
                if (updated == null) Toast.makeText(this, "Enter valid nonsecret findings and comparison.", Toast.LENGTH_LONG).show()
                else AlertDialog.Builder(this).setTitle("Confirm review record")
                    .setMessage("${author.displayName} → ${reviewer.displayName}\n${record.verdict}\n${record.findings}\n${record.comparison}")
                    .setNegativeButton("Back", null).setPositiveButton("Save") { _, _ ->
                        if (!updateInbox(entry, updated)) Toast.makeText(this, "Task changed; review again.", Toast.LENGTH_LONG).show()
                        dialog.dismiss()
                        showTaskInbox()
                    }.show()
            }
        }
        dialog.show()
    }

    private fun showDependencyImpact(entry: TaskInbox.Entry) {
        val entries = TaskInbox.decode(inboxPrefs.getString("entries", null))
        val report = entries?.let { TaskDependencyImpact.inspect(it, entry) }
        if (entries == null || report == null) {
            Toast.makeText(this, "Queue changed; review again.", Toast.LENGTH_LONG).show()
            showTaskInbox()
            return
        }
        val byId = entries.associateBy { it.id }
        fun describe(links: List<TaskDependencyImpact.Link>): String =
            links.joinToString("\n") { link ->
                val task = byId.getValue(link.id)
                val state = task.state.name.lowercase()
                "${link.depth} link(s) · $state · ${task.text.take(100)}"
            }.ifEmpty { "None" }
        AlertDialog.Builder(this).setTitle("Dependency impact")
            .setView(taskMetadataReviewView("Direct blockers\n${describe(report.directBlockers)}\n\nRoot blockers\n${describe(report.rootBlockers)}\n\nPrerequisites\n${describe(report.prerequisites)}\n\nDependent tasks\n${describe(report.dependents)}\n\nDepth is the shortest path. Only incomplete direct prerequisites block preparation."))
            .setNeutralButton("Explore graph") { _, _ -> showDependencyGraph(entry, entry.id) }
            .setPositiveButton("Back") { _, _ -> showTaskInbox() }.show()
    }

    /** Accessible adjacency navigation through the actual task graph, with current state rechecked. */
    private fun showDependencyGraph(root: TaskInbox.Entry, focusId: String) {
        val entries = TaskInbox.decode(inboxPrefs.getString("entries", null))
        val graph = entries?.let { TaskDependencyImpact.graph(it, root) }
        if (entries == null || graph == null || focusId !in graph.nodes) {
            Toast.makeText(this, "Dependency graph changed. Review again.", Toast.LENGTH_LONG).show()
            showTaskInbox()
            return
        }
        val byId = entries.associateBy { it.id }
        val focus = byId.getValue(focusId)
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * dp).toInt(), (8 * dp).toInt(), (16 * dp).toInt(), 0)
        }
        panel.addView(TextView(this).apply {
            text = "${focus.text.take(160)}\n${focus.state.name.lowercase()} · ${graph.nodes.size} related tasks"
        })
        var graphDialog: AlertDialog? = null
        fun links(title: String, edges: List<TaskDependencyImpact.Edge>, incoming: Boolean) {
            panel.addView(TextView(this).apply { text = title; typeface = Typeface.DEFAULT_BOLD })
            if (edges.isEmpty()) panel.addView(TextView(this).apply { text = "None" })
            edges.forEach { edge ->
                val linked = byId.getValue(if (incoming) edge.prerequisite else edge.dependent)
                panel.addView(Button(this).apply {
                    val relation = if (edge.blocksPreparation) "Incomplete prerequisite · blocks preparation" else
                        "Dependency · not currently blocking preparation"
                    text = "${linked.text.take(120)}\n${linked.state.name.lowercase()} · $relation"
                    isAllCaps = false
                    contentDescription = (if (incoming) "Prerequisite: " else "Dependent: ") + text
                    setOnClickListener {
                        graphDialog?.dismiss()
                        showDependencyGraph(root, linked.id)
                    }
                    gravity = Gravity.START or Gravity.CENTER_VERTICAL
                })
            }
        }
        links("Direct prerequisites", graph.edges.filter { it.dependent == focusId }, true)
        links("Direct dependents", graph.edges.filter { it.prerequisite == focusId }, false)
        graphDialog = AlertDialog.Builder(this).setTitle("Task dependency graph")
            .setView(ScrollView(this).apply { addView(panel) })
            .setNeutralButton("Selected task") { _, _ -> showDependencyGraph(root, root.id) }
            .setPositiveButton("Back") { _, _ -> showDependencyImpact(root) }.show()
    }

    private fun reviewTemplateSteps(entry: TaskInbox.Entry) {
        val progress = entry.template ?: return
        val steps = progress.template.steps
        val next = steps.getOrNull(progress.approved.size)
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * dp).toInt(), 0, (16 * dp).toInt(), 0)
        }
        panel.addView(TextView(this).apply {
            text = steps.mapIndexed { index, step ->
                (if (index < progress.approved.size) "Approved · " else "Pending · ") + step
            }.joinToString("\n") + "\n\nDecision history\n" + progress.decisions.joinToString("\n") { decision ->
                val status = if (decision.approved) "Approved" else "Rejected"
                "$status · ${steps[decision.step]} · ${java.util.Date(decision.at)}" +
                    (decision.note?.let { " · $it" } ?: "")
            }.ifEmpty { "No recorded decisions." } +
                "\n\nThe first approval permits preparation. Later checkpoints require a confirmed paste to the terminal. All checkpoints must be approved before completion. Requeue resets template approvals. No step runs automatically."
        })
        val note = EditText(this).apply {
            hint = "Review note (required for rejection)"
            isSaveEnabled = false
            setSingleLine(true)
        }
        val editable = next != null && entry.state !in setOf(TaskInbox.State.PREPARING, TaskInbox.State.COMPLETE) &&
            progress.decisions.size < TaskTemplates.MAX_DECISIONS &&
            (if (progress.approved.isEmpty()) entry.state == TaskInbox.State.QUEUED else entry.state == TaskInbox.State.PREPARED)
        if (editable) panel.addView(note)
        else if (next != null && progress.decisions.size >= TaskTemplates.MAX_DECISIONS) panel.addView(TextView(this).apply {
            text = "Decision history is full. Requeue if needed, then reapply the template to reset its checkpoints."
        })
        val dialog = AlertDialog.Builder(this).setTitle("Task template checkpoints")
            .setView(android.widget.ScrollView(this).apply { addView(panel) })
            .setNegativeButton("Back") { _, _ -> showTaskInbox() }
            .also { if (editable) {
                it.setPositiveButton("Approve") { _, _ -> }
                it.setNeutralButton("Reject") { _, _ -> }
            } }.show()
        if (editable) {
            fun decide(approved: Boolean) {
                val text = note.text.toString().trim().takeIf { it.isNotEmpty() }
                if ((text != null && (text.length > TaskTemplates.MAX_NOTE || !TaskInbox.validText(text))) ||
                    (!approved && text == null)) {
                    note.error = "Enter a bounded nonsecret review note."
                    return
                }
                val updated = TaskInbox.decideTemplateStep(entry, progress, approved, text, System.currentTimeMillis())
                if (updated == null || !updateInbox(entry, updated))
                    Toast.makeText(this, "Task changed; review again.", Toast.LENGTH_LONG).show()
                dialog.dismiss()
                showTaskInbox()
            }
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { decide(true) }
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener { decide(false) }
        }
    }

    private fun selectTaskTemplate(entry: TaskInbox.Entry) {
        val templates = TaskTemplates.Template.entries
        AlertDialog.Builder(this).setTitle("Select task template")
            .setItems(templates.map { it.name.lowercase().replace('_', ' ') }.toTypedArray()) { _, index ->
                val template = templates[index]
                AlertDialog.Builder(this).setTitle("Apply template?")
                    .setMessage(template.steps.joinToString("\n") + "\nExisting template approvals will reset.")
                    .setNegativeButton("Back") { _, _ -> showTaskInbox() }
                    .setPositiveButton("Apply") { _, _ ->
                        val updated = entry.copy(template = TaskTemplates.Progress(template),
                            updatedAt = maxOf(entry.updatedAt, System.currentTimeMillis()))
                        if (!updateInbox(entry, updated)) Toast.makeText(this, "Task changed.", Toast.LENGTH_LONG).show()
                        showTaskInbox()
                    }.show()
            }.setNegativeButton("Back") { _, _ -> showTaskInbox() }.show()
    }

    private fun showTaskProviderVersions(entry: TaskInbox.Entry) {
        val prefs = getSharedPreferences("task_provider_versions", MODE_PRIVATE)
        val inventory = getSharedPreferences("provider_inventory_history", MODE_PRIVATE)
        fun records() = TaskProviderVersions.decode(prefs.getString("records", null))
        fun currentTask() = TaskInbox.decode(inboxPrefs.getString("entries", null))?.singleOrNull { it.id == entry.id }
        val saved = records()
        if (saved == null) {
            AlertDialog.Builder(this).setTitle("Provider observations unavailable")
                .setMessage("Stored records could not be validated and were preserved.")
                .setPositiveButton("Back") { _, _ -> showTaskInbox() }.show()
            return
        }
        val current = TaskProviderVersions.current(saved, entry)
        val allForTask = saved.filter { it.taskId == entry.id }
        fun store(expected: List<TaskProviderVersions.Record>, next: List<TaskProviderVersions.Record>): Boolean {
            if (records() != expected || currentTask() != entry) return false
            return runCatching { prefs.edit().putString("records", TaskProviderVersions.encode(next)).commit() }.getOrDefault(false)
        }
        AlertDialog.Builder(this).setTitle("Task provider versions")
            .setMessage(TaskProviderVersions.describe(current) +
                (if (allForTask.size != current.size) "\nEarlier request text has separate retained records." else "") +
                "\n\nThese are owner-linked local package observations. They do not prove which CLI ran the task, its sign-in, or its model.")
            .setNegativeButton("Back") { _, _ -> showTaskInbox() }
            .setPositiveButton("Link observation") { _, _ ->
                val observations = ProviderInventoryHistory.decode(inventory.getString("observations", null))
                val choices = observations.filter { observation -> current.none { it.observation == observation } }
                if (choices.isEmpty()) {
                    Toast.makeText(this, "No unlinked local inventory observations. Refresh provider inventory first.", Toast.LENGTH_LONG).show()
                    showTaskProviderVersions(entry)
                } else AlertDialog.Builder(this).setTitle("Select retained inventory observation")
                    .setItems(choices.map { "${it.kind.displayName} · ${java.util.Date(it.at)} · ${it.version ?: "unknown version"}" }.toTypedArray()) { _, index ->
                        val selected = choices[index]
                        AlertDialog.Builder(this).setTitle("Link observation to task?")
                            .setMessage(TaskProviderVersions.describe(listOf(TaskProviderVersions.Record(
                                entry.id, TaskProviderVersions.digest(entry.text), selected, maxOf(selected.at, System.currentTimeMillis())
                            ))) + "\n\nThis is a manual association, not proof of execution.")
                            .setNegativeButton("Back") { _, _ -> showTaskProviderVersions(entry) }
                            .setPositiveButton("Link") { _, _ ->
                                val now = System.currentTimeMillis()
                                val retained = ProviderInventoryHistory.decode(inventory.getString("observations", null))
                                val next = if (selected in retained) TaskProviderVersions.link(saved, entry, selected, now) else null
                                if (next == null || !store(saved, next))
                                    Toast.makeText(this, "Observation unavailable, task changed, or storage limit reached.", Toast.LENGTH_LONG).show()
                                showTaskInbox()
                            }.show()
                    }.setNegativeButton("Back") { _, _ -> showTaskProviderVersions(entry) }.show()
            }
            .also { if (allForTask.isNotEmpty()) it.setNeutralButton("Clear task records") { _, _ ->
                AlertDialog.Builder(this).setTitle("Clear linked observations?")
                    .setMessage("Remove all provider observations linked to this task, including earlier request text.")
                    .setNegativeButton("Cancel") { _, _ -> showTaskProviderVersions(entry) }
                    .setPositiveButton("Clear") { _, _ ->
                        if (!store(saved, saved.filterNot { it.taskId == entry.id }))
                            Toast.makeText(this, "Task or records changed. Review again.", Toast.LENGTH_LONG).show()
                        showTaskInbox()
                    }.show()
            } }.show()
    }

    private fun showTaskInbox() {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * dp).toInt(), (8 * dp).toInt(), (16 * dp).toInt(), (8 * dp).toInt())
        }
        val connection = TextView(this)
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        fun refreshConnection() {
            val validated = runCatching {
                cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
            }.getOrDefault(false)
            val message = if (validated) "Android network validated. Provider connectivity is unverified."
                else "Android network not validated. Requests can be saved locally."
            val latest = TaskInbox.decode(inboxPrefs.getString("entries", null))
            val now = System.currentTimeMillis()
            val review = latest?.let { OfflineRequestQueue.reviewInbox(it, now) }
            connection.text = if (review == null) message + "\nQueue unavailable for review."
            else message + "\n${review.queued} queued · ${review.blocked} dependency blocked · " +
                "${review.windowRestricted} outside work window · ${review.templateRestricted} need template review" +
                "\n${review.interruptedOrUnconfirmed} preparing or unconfirmed · ${review.prepared} prepared" +
                (review.oldestQueuedAt?.let { "\nOldest queued: ${AgentTaskHealth.labelAge(it, now)}" } ?: "") +
                "\nReview each request before preparing. Nothing dispatches automatically."
        }
        panel.addView(connection)
        val entries = TaskInbox.decode(inboxPrefs.getString("entries", null))
        val dialog = AlertDialog.Builder(this).setTitle("Task inbox")
            .setView(ScrollView(this).apply { addView(panel) })
            .setPositiveButton("Back") { _, _ -> showAgentOperationsCenter() }.create()
        panel.addView(Button(this).apply {
            text = "Task portability"
            isEnabled = entries != null
            setOnClickListener {
                dialog.dismiss()
                AlertDialog.Builder(this@MainActivity).setTitle("Task metadata portability")
                    .setItems(arrayOf("Export selected requests", "Import reviewed file", "Export recovery review bundle", "Export encrypted tasks", "Import encrypted tasks")) { _, index ->
                        when (index) {
                            0 -> selectTaskExport(entries.orEmpty())
                            1 -> openTaskImport()
                            2 -> selectTaskExport(entries.orEmpty(), recovery = true)
                            3 -> selectTaskExport(entries.orEmpty(), encrypted = true)
                            4 -> openEncryptedTaskImport()
                            else -> Unit
                        }
                    }.setNegativeButton("Back") { _, _ -> showTaskInbox() }.show()
            }
        })
        val versionPrefs = getSharedPreferences("task_provider_versions", MODE_PRIVATE)
        val versionRecords = TaskProviderVersions.decode(versionPrefs.getString("records", null))
        val orphanCount = if (entries == null || versionRecords == null) 0
            else versionRecords.count { record -> entries.none { it.id == record.taskId } }
        if (orphanCount > 0) panel.addView(Button(this).apply {
            text = "Review orphaned provider observations ($orphanCount)"
            setOnClickListener {
                AlertDialog.Builder(this@MainActivity).setTitle("Remove orphaned observations?")
                    .setMessage("These records belong to discarded tasks. Other task records will be kept.")
                    .setNegativeButton("Cancel", null).setPositiveButton("Remove") { _, _ ->
                        val latestEntries = TaskInbox.decode(inboxPrefs.getString("entries", null))
                        val latest = TaskProviderVersions.decode(versionPrefs.getString("records", null))
                        val removed = if (latestEntries == entries && latest == versionRecords && latest != null) {
                            val remaining = latest.filter { record -> latestEntries.orEmpty().any { it.id == record.taskId } }
                            runCatching { versionPrefs.edit().putString("records", TaskProviderVersions.encode(remaining)).commit() }.getOrDefault(false)
                        } else false
                        if (!removed) Toast.makeText(this@MainActivity, "Queue or records changed, or storage failed. Review again.", Toast.LENGTH_LONG).show()
                        dialog.dismiss()
                        showTaskInbox()
                    }.show()
            }
        })
        panel.addView(Button(this).apply {
            text = "New request"
            isEnabled = entries != null && entries.size < TaskInbox.MAX_ITEMS
            setOnClickListener { dialog.dismiss(); editInboxEntry(null) }
        })
        if (entries == null) {
            panel.addView(TextView(this).apply { text = "Stored queue could not be decoded. Existing data is preserved." })
        } else {
            if (entries.isEmpty()) panel.addView(TextView(this).apply { text = "No queued requests." })
            entries.sortedWith(compareByDescending<TaskInbox.Entry> { it.priority.ordinal }.thenBy { it.createdAt }).forEach { entry ->
                panel.addView(TextView(this).apply {
                    val blockers = TaskInbox.blockers(entries, entry).orEmpty()
                    val upstream = entries.filter { it.id in entry.prerequisites }
                    val downstream = entries.filter { entry.id in it.prerequisites }
                    text = buildString {
                        appendLine("${entry.priority.name.lowercase()} · ${entry.state.name.lowercase()} · added ${AgentTaskHealth.labelAge(entry.createdAt, System.currentTimeMillis())}")
                        appendLine(entry.text)
                        entry.repeat?.let { appendLine("Repeat: ${it.name.lowercase()}") }
                        entry.schedulePolicy?.let { sp ->
                            appendLine("Schedule: ${TaskWorkWindow.format(sp.startInstantMs)}–${TaskWorkWindow.format(sp.endInstantMs)} · " +
                                "repeat ${sp.repeat?.name?.lowercase() ?: "none"} · day ${sp.dayOfWeek} · ${sp.description.orEmpty()}")
                        }
                        entry.deadlinePolicy?.let { dp ->
                            val eval = TaskInbox.deadlineEvaluation(entry, System.currentTimeMillis())
                            appendLine("Deadline: ${TaskWorkWindow.format(dp.deadlineInstantMs)} · " +
                                "${eval?.status?.name?.lowercase()?.replace('_', ' ') ?: "n/a"} · ${dp.description.orEmpty()}")
                        }
                        entry.changeBudget?.let { cb ->
                            val result = TaskInbox.changeBudgetEvaluation(listOf(cb), System.currentTimeMillis())
                            appendLine("Budget: ${cb.category} ${cb.currentCount}/${cb.limit} · ${if (result.withinBudget) "within" else "EXCEEDED"} · ${cb.description.orEmpty()}")
                        }
                        val timing = TaskWorkWindow.review(entry.schedule, entry.updatedAt, System.currentTimeMillis(),
                            blockers.isNotEmpty(), entry.state == TaskInbox.State.COMPLETE)
                        timingSummary(entry, timing).takeIf { it.isNotBlank() }?.let { appendLine(it) }
                        entry.lastWindowOverride?.let { appendLine("Last work-window override: ${it.window.name.lowercase()} · ${it.reason}") }
                        if (upstream.isNotEmpty()) {
                            appendLine(if (blockers.isEmpty()) "Prerequisites complete (owner-reported)" else "Blocked: ${blockers.size} incomplete prerequisite(s)")
                            upstream.forEach { appendLine("← ${it.text.take(80)} · ${it.state.name.lowercase()}") }
                        }
                        downstream.forEach { appendLine("→ ${it.text.take(80)}") }
                        if (entry.decisions.isNotEmpty()) appendLine("Owner decisions and constraints: ${entry.decisions.size}")
                        if (entry.criteria.isNotEmpty()) appendLine("Accepted criteria: ${entry.criteria.count { it.verdict == TaskAcceptance.Verdict.OWNER_ACCEPTED }}/${entry.criteria.size}")
                        entry.lastOverride?.let { append("Last recorded override (${AgentTaskHealth.labelAge(it.atMs, System.currentTimeMillis())}): ${it.reason}") }
                    }
                    setPadding(0, (10 * dp).toInt(), 0, (4 * dp).toInt())
                })
                val actions = mutableListOf<Pair<String, () -> Unit>>()
                fun action(label: String, handler: () -> Unit) { actions.add(label to handler) }
                fun primary(label: String, handler: () -> Unit) {
                    panel.addView(Button(this).apply { text = label; setOnClickListener { dialog.dismiss(); handler() } })
                }
                action("Acceptance criteria") { showInboxCriteria(entry) }
                action("Dependency impact") { showDependencyImpact(entry) }
                if (entry.state == TaskInbox.State.QUEUED) action("Apply task template") { selectTaskTemplate(entry) }
                if (entry.template != null) action("Review template checkpoints") { reviewTemplateSteps(entry) }
                if (entry.artifacts.size < 8 && entry.state != TaskInbox.State.PREPARING)
                    action("Attach artifact fingerprint") { selectTaskArtifact(entry) }
                if (entry.artifacts.isNotEmpty()) action("View artifact receipts") {
                    val receipts = entry.artifacts
                    AlertDialog.Builder(this).setTitle("Artifact receipts")
                        .setItems(receipts.map { "${it.kind} · ${it.digest.take(12)}" }.toTypedArray()) { _, index ->
                            val receipt = receipts[index]
                            AlertDialog.Builder(this).setTitle("Artifact receipt")
                                .setMessage("${receipt.kind} · ${receipt.bytes} bytes\nSource: ${receipt.sourceSession}\nSHA-256: ${receipt.digest}")
                                .setNegativeButton("Back") { _, _ -> showTaskInbox() }
                                .setPositiveButton("Verify file") { _, _ -> verifyArtifactReceipt(receipt) }
                                .setNeutralButton("Remove") { _, _ ->
                                    AlertDialog.Builder(this).setTitle("Remove receipt?")
                                        .setMessage("Only the local fingerprint record is removed.")
                                        .setNegativeButton("Cancel", null).setPositiveButton("Remove") { _, _ ->
                                            val updated = TaskInbox.removeArtifact(entry, receipt, System.currentTimeMillis())
                                            if (updated == null || !updateInbox(entry, updated))
                                                Toast.makeText(this, "Task changed; review again.", Toast.LENGTH_LONG).show()
                                            showTaskInbox()
                                        }.show()
                                }.setPositiveButton("Close") { _, _ -> showTaskInbox() }.show()
                        }.setNegativeButton("Back") { _, _ -> showTaskInbox() }.show()
                }
                if (entry.independentReviews.isNotEmpty()) action("View independent reviews") {
                    val reviews = entry.independentReviews
                    AlertDialog.Builder(this).setTitle("Independent review records")
                        .setItems(reviews.map { "${it.author.displayName} → ${it.reviewer.displayName} · ${it.verdict}" }.toTypedArray()) { _, index ->
                            val review = reviews[index]
                            AlertDialog.Builder(this).setTitle("Review · ${review.fingerprint.take(12)}")
                                .setMessage("Findings\n${review.findings}\n\nComparison\n${review.comparison}")
                                .setNegativeButton("Back") { _, _ -> showTaskInbox() }
                                .setNeutralButton("Remove") { _, _ ->
                                    AlertDialog.Builder(this).setTitle("Remove review record?")
                                        .setMessage("The linked evidence and task remain unchanged.")
                                        .setNegativeButton("Cancel", null).setPositiveButton("Remove") { _, _ ->
                                            val updated = TaskInbox.removeIndependentReview(entry, review, System.currentTimeMillis())
                                            if (updated == null || !updateInbox(entry, updated))
                                                Toast.makeText(this, "Task changed; review again.", Toast.LENGTH_LONG).show()
                                            showTaskInbox()
                                        }.show()
                                }.setPositiveButton("Close") { _, _ -> showTaskInbox() }.show()
                        }.setNegativeButton("Back") { _, _ -> showTaskInbox() }.show()
                }
                action("Provider version observations") { showTaskProviderVersions(entry) }
                action("Owner decision log") { showInboxDecisionLog(entry) }
                action("Override history") { showInboxOverrideHistory(entry) }
                if (entry.state == TaskInbox.State.QUEUED) {
                    action("Edit request") { editInboxEntry(entry) }
                    action("Set prerequisites") { editInboxDependencies(entry, entries) }
                    action("Require prerequisite artifacts · " + if (entry.requirePrerequisiteArtifacts) "on" else "off") {
                        AlertDialog.Builder(this).setTitle("Prerequisite artifact verification")
                            .setMessage("When enabled, preparing requires selecting and verifying the latest saved artifact for every direct prerequisite. Completion and override rules still apply.")
                            .setNegativeButton("Cancel") { _, _ -> showTaskInbox() }
                            .setPositiveButton(if (entry.requirePrerequisiteArtifacts) "Disable" else "Enable") { _, _ ->
                                val next = TaskInbox.requireArtifacts(entry, !entry.requirePrerequisiteArtifacts, System.currentTimeMillis())
                                if (next == null || !updateInbox(entry, next)) Toast.makeText(this, "Task changed. Review again.", Toast.LENGTH_LONG).show()
                                showTaskInbox()
                            }.show()
                    }
                    action("Work window & deadline") { editInboxSchedule(entry) }
                    action("Dispatch dry run") { previewInboxDispatch(entry) }
                    primary("Review & prepare") { prepareInboxEntry(entry) }
                } else if (entry.state == TaskInbox.State.PREPARING && entry.attempt?.let { it !in inboxAttempts } == true) {
                    primary("Resolve interrupted preparation") {
                        AlertDialog.Builder(this).setTitle("Delivery may have occurred")
                            .setMessage("Inspect the destination terminal before retrying. Record this attempt as unconfirmed?")
                            .setNegativeButton("Back") { _, _ -> showTaskInbox() }
                            .setPositiveButton("Mark unconfirmed") { _, _ ->
                                val next = TaskInbox.receipt(entry, entry.attempt!!, false, System.currentTimeMillis())
                                if (next != null) updateInbox(entry, next)
                                showTaskInbox()
                            }.show()
                    }
                } else if (entry.state in setOf(TaskInbox.State.PREPARED, TaskInbox.State.UNCONFIRMED)) {
                    action("Return to queue") {
                        AlertDialog.Builder(this).setTitle("Queue again?")
                            .setMessage("The previous text may already be in the CLI or submitted by you. Inspect it before retrying. Template approvals will reset.")
                            .setNegativeButton("Back") { _, _ -> showTaskInbox() }
                            .setPositiveButton("Queue again") { _, _ ->
                                TaskInbox.requeue(entry, System.currentTimeMillis())?.let { updateInbox(entry, it) }
                                showTaskInbox()
                            }.show()
                    }
                }
                if (entry.state !in setOf(TaskInbox.State.PREPARING, TaskInbox.State.COMPLETE)) action("Record completion") {
                    if (!TaskTemplates.canComplete(entry.template)) {
                        Toast.makeText(this, "Review all template checkpoints before completion.", Toast.LENGTH_LONG).show()
                        reviewTemplateSteps(entry)
                        return@action
                    }
                    AlertDialog.Builder(this).setTitle("Mark task complete?")
                        .setMessage("This records your declaration that prerequisite outputs are available. ClydeVibe has not verified build, test or agent evidence.")
                        .setNegativeButton("Back") { _, _ -> showTaskInbox() }
                        .setPositiveButton("Record complete") { _, _ ->
                            val complete = TaskInbox.complete(entry, System.currentTimeMillis())
                            if (complete == null || !updateInbox(entry, complete)) {
                                Toast.makeText(this, "Completion blocked. Review every defined acceptance criterion first.", Toast.LENGTH_LONG).show()
                            } else if (complete.repeat != null) {
                                dev.clydevibe.term.TaskInboxStore.advanceRepeats(this, System.currentTimeMillis(), java.time.ZoneId.systemDefault())
                            }
                            showTaskInbox()
                        }.show()
                }
                if (entry.state == TaskInbox.State.QUEUED && entry.schedule.earliest != null) action("Repeat rule") {
                    val options = listOf("Once", "Daily", "Weekly")
                    AlertDialog.Builder(this).setTitle("Repeat after completion")
                        .setMessage("Each completed occurrence creates a fresh queued request. Provider dispatch remains manual. The terminal service checks for completed occurrences while running.")
                        .setItems(options.toTypedArray()) { _, index ->
                            val interval = when (index) {
                                1 -> TaskRepeat.Interval.DAILY
                                2 -> TaskRepeat.Interval.WEEKLY
                                else -> null
                            }
                            val replacement = entry.copy(repeat = interval, updatedAt = maxOf(entry.updatedAt, System.currentTimeMillis()))
                            if (!updateInbox(entry, replacement)) Toast.makeText(this, "Queue changed.", Toast.LENGTH_LONG).show()
                            showTaskInbox()
                        }.setNegativeButton("Back") { _, _ -> showTaskInbox() }.show()
                }
                if (entry.state == TaskInbox.State.COMPLETE && entry.schedule.earliest != null) action("Preview next occurrence") {
                    val zone = java.time.ZoneId.systemDefault()
                    val start = entry.schedule.earliest!!
                    val intervals = TaskRepeat.Interval.entries
                    AlertDialog.Builder(this).setTitle("Repeat completed task")
                        .setItems(intervals.map { it.name.lowercase().replaceFirstChar(Char::uppercase) }.toTypedArray()) { _, index ->
                            val interval = intervals[index]
                            val next = TaskRepeat.create(entry, start, interval, zone, System.currentTimeMillis())
                            if (next == null) {
                                Toast.makeText(this, "Cannot calculate the next occurrence.", Toast.LENGTH_LONG).show()
                                showTaskInbox()
                            } else AlertDialog.Builder(this).setTitle("Review next occurrence")
                                .setMessage(next.text + "\n" + timingSummary(next, TaskWorkWindow.review(next.schedule, next.updatedAt, System.currentTimeMillis(), false)) +
                                    "\nTimezone: $zone. Creates one new queued request for review.")
                                .setNegativeButton("Back") { _, _ -> showTaskInbox() }
                                .setPositiveButton("Queue occurrence") { _, _ ->
                                    if (TaskInboxStore.load(this) != entries || !updateInbox(null, next))
                                        Toast.makeText(this, "Queue changed or is full.", Toast.LENGTH_LONG).show()
                                    showTaskInbox()
                                }.show()
                        }.setNegativeButton("Back") { _, _ -> showTaskInbox() }.show()
                }
                if (entry.state != TaskInbox.State.PREPARING) action("Discard request") {
                    AlertDialog.Builder(this).setTitle("Discard saved request?")
                        .setMessage("Remove only the local queue entry, not terminal text or project work.")
                        .setNegativeButton("Back") { _, _ -> showTaskInbox() }
                        .setPositiveButton("Discard") { _, _ ->
                            if (!updateInbox(entry, null)) Toast.makeText(this, "Cannot discard while another task depends on this task, or the queue changed.", Toast.LENGTH_LONG).show()
                            showTaskInbox()
                        }.show()
                }
                primary("Task actions") {
                    AlertDialog.Builder(this).setTitle("Actions · ${entry.text.take(60)}")
                        .setItems(actions.map { it.first }.toTypedArray()) { _, index -> actions[index].second() }
                        .setNegativeButton("Back") { _, _ -> showTaskInbox() }.show()
                }
                panel.addView(View(this).apply { setBackgroundColor(0xff263443.toInt()) },
                    LinearLayout.LayoutParams(-1, (1 * dp).toInt().coerceAtLeast(1)))
            }
        }
        val callback = object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: android.net.Network, capabilities: android.net.NetworkCapabilities) {
                runOnUiThread { if (dialog.isShowing) refreshConnection() }
            }
            override fun onLost(network: android.net.Network) {
                runOnUiThread { if (dialog.isShowing) refreshConnection() }
            }
        }
        dialog.setOnDismissListener { runCatching { cm.unregisterNetworkCallback(callback) } }
        dialog.show()
        refreshConnection()
        runCatching { cm.registerDefaultNetworkCallback(callback) }
    }

    private fun showProviderHealthRecords() {
        val prefs = getSharedPreferences("provider_health_records", MODE_PRIVATE)
        fun records() = ProviderHealthRecords.decode(prefs.getString("records", null))
        val rows = records()
        AlertDialog.Builder(this).setTitle("Provider health history")
            .setMessage(ProviderOrder.defaults.joinToString("\n") { provider ->
                val summary = ProviderHealthSummary.summarize(rows, provider, System.currentTimeMillis(), 24 * 60 * 60_000L)
                "${provider.displayName} · ${summary.state.name.lowercase().replace('_', ' ')}"
            } + "\nOwner-reported status only. Events older than 24 hours are stale. New records include available Android host resource readings at recording time, not the time of an earlier failure.\n\n" +
                if (rows.isEmpty()) "No owner-reported events." else rows.joinToString("\n") {
                "${android.text.format.DateFormat.format("yyyy-MM-dd HH:mm", it.at)} · ${it.provider.displayName} · ${it.outcome.name.lowercase()}" +
                    (it.hostResources?.let { sample ->
                        fun mib(bytes: Long?) = bytes?.let { n -> "${n / 1048576} MiB" } ?: "unknown"
                        "\n  Host storage ${mib(sample.availableStorage)} free; RAM ${mib(sample.availableMemory)} free; " +
                            "low memory ${sample.lowMemory?.toString() ?: "unknown"}; CPU pressure ${sample.cpuPressure10?.let { n -> "$n%" } ?: "unknown"}"
                    } ?: "\n  No host resource observation.")
            } + "\n\nContext only; these readings do not establish cause or remote host state.")
            .setNegativeButton("Back") { _, _ -> showProviderLocalStatus(false) }
            .setNeutralButton("Clear") { _, _ ->
                AlertDialog.Builder(this).setTitle("Clear all provider health records?")
                    .setNegativeButton("Cancel", null).setPositiveButton("Clear") { _, _ ->
                        prefs.edit().remove("records").apply()
                        showProviderHealthRecords()
                    }.show()
            }
            .setPositiveButton("Record event") { _, _ ->
                val providers = ProviderOrder.defaults
                AlertDialog.Builder(this).setTitle("Select provider")
                    .setItems(providers.map { it.displayName }.toTypedArray()) { _, index ->
                        val outcomes = ProviderHealthRecords.Outcome.entries
                        AlertDialog.Builder(this).setTitle("Record owner-observed outcome")
                            .setItems(outcomes.map { it.name.lowercase().replace('_', ' ') }.toTypedArray()) { _, choice ->
                                val record = providerHealthRecord(providers[index], outcomes[choice])
                                prefs.edit().putString("records", ProviderHealthRecords.encode(
                                    ProviderHealthRecords.append(records(), record))).apply()
                                showProviderHealthRecords()
                            }.setNegativeButton("Cancel", null).show()
                    }.setNegativeButton("Cancel", null).show()
            }.show()
    }

    private fun showProviderLocalStatus(refreshOnOpen: Boolean = true) {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * dp).toInt(), (8 * dp).toInt(), (16 * dp).toInt(), (8 * dp).toInt())
        }
        var dialog: AlertDialog? = null
        val status = TextView(this)
        val refresh = Button(this).apply { text = "Refresh local status" }
        val rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        panel.addView(status)
        panel.addView(refresh)
        panel.addView(Button(this).apply {
            text = "Provider health history"
            setOnClickListener { dialog?.dismiss(); showProviderHealthRecords() }
        })
        panel.addView(rows)
        val historyPrefs = getSharedPreferences("provider_inventory_history", MODE_PRIVATE)
        fun history() = ProviderInventoryHistory.decode(historyPrefs.getString("observations", null))
        panel.addView(Button(this).apply {
            text = "Local inventory history"
            setOnClickListener {
                val records = history()
                AlertDialog.Builder(this@MainActivity).setTitle("Local inventory history")
                    .setMessage(if (records.isEmpty()) "No observations retained." else records.joinToString("\n") {
                        "${java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it.at))} · ${it.kind.displayName} · " +
                            (if (it.found) it.version ?: "Version unknown" else "Command missing") + " · ${it.architecture.label}"
                    })
                    .setNegativeButton("Close", null)
                    .setPositiveButton("Clear history") { _, _ ->
                        AlertDialog.Builder(this@MainActivity).setTitle("Clear local inventory history?")
                            .setNegativeButton("Cancel", null)
                            .setPositiveButton("Clear") { _, _ -> historyPrefs.edit().remove("observations").apply() }.show()
                    }.show()
            }
        })
        fun refreshInventory() {
            providerStatusRunner?.close()
            rows.removeAllViews()
            if (!env.isInstalled()) {
                status.text = "Ubuntu runtime is not ready. Install or repair it before reviewing providers."
                return
            }
            status.text = "Checking installed commands and local package metadata…"
            refresh.isEnabled = false
            val runner = ProjectCommandRunner(env, File(env.rootfs, "root"))
            providerStatusRunner = runner
            val output = StringBuilder()
            var overflow = false
            runner.run("/usr/bin/python3 -I /usr/local/bin/clydevibe-provider-status", object : ProjectCommandRunner.Listener {
                override fun onOutput(text: String) {
                    if (output.length + text.length > 2048) overflow = true else if (!overflow) output.append(text)
                }
                override fun onFinished(exitCode: Int?, error: String?) {
                    if (providerStatusRunner !== runner) return
                    providerStatusRunner = null
                    runner.close()
                    refresh.isEnabled = true
                    val check = ProviderLocalStatus.inspect(output.toString(), exitCode, error, overflow)
                    val timestamp = java.text.DateFormat.getDateTimeInstance().format(java.util.Date())
                    val inventory = when (check) {
                        is ProviderLocalStatus.CheckResult.Available -> {
                            status.text = "Ubuntu architecture: ${check.inventory.machine} · $timestamp"
                            check.inventory
                        }
                        is ProviderLocalStatus.CheckResult.Unavailable -> {
                            status.text = "${check.reason.message} · $timestamp"
                            return
                        }
                    }
                    historyPrefs.edit().putString("observations", ProviderInventoryHistory.encode(
                        ProviderInventoryHistory.append(history(), inventory, System.currentTimeMillis()))).apply()
                    rows.addView(TextView(this@MainActivity).apply {
                        text = "Sign-in, connectivity, quota and model availability are not established by local inventory. No provider process, credentials or network were accessed."
                    })
                    inventory.entries.forEach { entry ->
                        val guidance = ProviderSetupAssistant.guidance(entry.kind, entry, history())
                        rows.addView(TextView(this@MainActivity).apply {
                            text = buildString {
                                appendLine(entry.kind.displayName + if (entry.found) " · command found" else " · command missing")
                                appendLine("Package version: ${entry.packageVersion ?: "Unverified"}")
                                appendLine(entry.architecture.label)
                                if (guidance == null) {
                                    append("Local guidance unavailable for this entry.")
                                } else {
                                    appendLine("Setup state: ${guidance.state.name.lowercase().replace('_', ' ')}")
                                    guidance.diagnostics.take(2).forEach { appendLine("· $it") }
                                }
                            }
                            setPadding(0, (12 * dp).toInt(), 0, (4 * dp).toInt())
                        })
                        if (guidance != null) {
                            rows.addView(Button(this@MainActivity).apply {
                                text = "${entry.kind.displayName} setup assistant"
                                setOnClickListener {
                                    AlertDialog.Builder(this@MainActivity)
                                        .setTitle("${entry.kind.displayName} setup guidance")
                                        .setMessage(buildString {
                                            appendLine("Local observation only · ${guidance.state.name.lowercase().replace('_', ' ')}")
                                            appendLine()
                                            appendLine("Diagnostics")
                                            guidance.diagnostics.forEach { appendLine("· $it") }
                                            appendLine()
                                            appendLine("Owner steps (no commands executed by ClydeVibe)")
                                            guidance.steps.forEachIndexed { index, step ->
                                                appendLine("${index + 1}. ${step.title}")
                                                appendLine("   ${step.instruction}")
                                            }
                                        })
                                        .setPositiveButton("Close", null)
                                        .show()
                                }
                            })
                        }
                        if (entry.found && entry.architecture != ProviderLocalStatus.Architecture.MISMATCH) {
                            rows.addView(Button(this@MainActivity).apply {
                                text = "Open ${entry.kind.displayName} CLI"
                                setOnClickListener {
                                    dialog?.dismiss()
                                    openSession(entry.kind)
                                }
                            })
                        }
                    }
                }
            })
        }
        refresh.setOnClickListener { refreshInventory() }
        dialog = AlertDialog.Builder(this).setTitle("Provider status")
            .setView(ScrollView(this).apply { addView(panel) })
            .setPositiveButton("Back") { _, _ -> showAgentOperationsCenter() }
            .setOnDismissListener {
                providerStatusRunner?.close()
                providerStatusRunner = null
            }.show()
        if (refreshOnOpen) refreshInventory()
        else status.text = "Local provider inventory not checked. Select Refresh local status to inspect installed metadata."
    }

    private fun showFailoverSimulation() {
        val order = ProviderOrder.decode(handoffPreferences.getString(ProviderFailoverState.KEY_ORDER, null))
        val kinds = ProviderOrder.defaults
        val scenarios = ProviderFailoverSimulation.Scenario.entries
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * dp).toInt(), (8 * dp).toInt(), (16 * dp).toInt(), (8 * dp).toInt())
        }
        fun label(value: String) = TextView(this).apply { text = value }
        panel.addView(label("Synthetic policy test only. No provider, terminal, project or saved settings will be changed."))
        panel.addView(label("Configured order: " + order.joinToString(" → ") { it.displayName }.ifEmpty { "None" }))
        fun picker(title: String, choices: List<String>): Spinner {
            panel.addView(label(title))
            return Spinner(this).apply {
                contentDescription = title
                adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, choices)
                panel.addView(this)
            }
        }
        val source = picker("Simulated source provider", kinds.map { it.displayName })
        current?.kind?.let { kind -> kinds.indexOf(kind).takeIf { it >= 0 }?.let { source.setSelection(it) } }
        val scenario = picker("Synthetic failure", scenarios.map { it.label })
        fun check(title: String, checked: Boolean = false) = CheckBox(this).apply {
            text = title
            isChecked = checked
            panel.addView(this)
        }
        val paused = check("Simulate workspace pause", handoffPreferences.getBoolean(ProviderFailoverState.KEY_PAUSED, false))
        val attempted = check("Simulate first destination already attempted")
        val cooling = check("Simulate next eligible destination cooling down")
        val retryEnabled = check("Simulate owner-enabled retry")
        val claimed = check("Simulate valid tracked owner claim")
        val competing = check("Simulate competing claims")
        val workspaceVerified = check("Simulate fresh, known Git identity")
        val attempts = picker("Simulated previous attempts", listOf("1", "2", "3"))
        val output = TextView(this).apply { setPadding(0, (12 * dp).toInt(), 0, (8 * dp).toInt()) }
        panel.addView(Button(this).apply {
            text = "Simulate"
            setOnClickListener {
                val result = ProviderFailoverSimulation.rehearse(
                    order, kinds[source.selectedItemPosition], scenarios[scenario.selectedItemPosition],
                    paused.isChecked, attempted.isChecked, cooling.isChecked,
                )
                output.text = buildString {
                    appendLine("Classified: ${result.failure.name.lowercase()}")
                    result.tried?.let { appendLine("Simulated attempted: ${it.displayName}") }
                    result.cooling?.let { appendLine("Simulated cooldown: ${it.displayName}") }
                    appendLine("Suggested destination: ${result.candidate?.displayName ?: "None"}")
                    appendLine(result.explanation)
                    val now = System.currentTimeMillis()
                    val guard = OwnershipFailoverGuard.check(OwnershipFailoverGuard.OwnershipState(
                        "simulation", claimed.isChecked, now.takeIf { claimed.isChecked },
                        competing.isChecked, paused.isChecked, false, "synthetic-source"))
                    val retry = OptInRetryPolicy.evaluate(OptInRetryPolicy.RetryConfig(enabled = retryEnabled.isChecked),
                        result.failure, attempts.selectedItemPosition + 1,
                        if (cooling.isChecked) now else 0L, now)
                    val preflight = WorkspaceStatePreflight.evaluate(
                        WorkspaceStatePreflight.captureIdentity(if (workspaceVerified.isChecked) "synthetic" else null,
                            0, 0, 0, now), null, 1, 0L, now)
                    appendLine("\nSimulated retry checks:")
                    appendLine(guard.reason)
                    appendLine(preflight.reason)
                    appendLine(retry.reason)
                    val eligible = retry.retryAllowed && guard.failoverAllowed && preflight.readyForResume && result.candidate != null
                    append(if (eligible) "Synthetic checks passed; no action will execute." else "Synthetic checks block a retry.")
                }
            }
        })
        panel.addView(output)
        AlertDialog.Builder(this).setTitle("Failover simulation")
            .setView(ScrollView(this).apply { addView(panel) })
            .setPositiveButton("Back") { _, _ -> showAgentOperationsCenter() }
            .show()
    }

    private fun showAgentBudgets() {
        val monitor = service?.agentBudgets ?: return
        val dirs = monitor.directories()
        val pending = monitor.observations().count { monitor.pending(it) }
        val message = "Local agent sessions are sampled while the terminal service is running. " +
            "Limits are advisory and never interrupt or control a session. Git totals include existing changes and changes from other processes. " +
            "Untracked contents are not measured. Sampling is approximately every minute and can be delayed.\n\n" +
            "$pending observation(s) need review."
        if (dirs.isEmpty()) {
            AlertDialog.Builder(this).setTitle("Agent change budgets")
                .setMessage(message + "\nStart a local agent session to configure its directory.")
                .setPositiveButton("Close", null).show()
            return
        }
        AlertDialog.Builder(this).setTitle("Agent change budgets").setMessage(message)
            .setPositiveButton("Select directory") { _, _ ->
                AlertDialog.Builder(this).setTitle("Agent directories")
                    .setItems(dirs.toTypedArray()) { _, index -> showAgentBudgetDirectory(dirs[index]) }
                    .setNegativeButton("Close", null).show()
            }.setNegativeButton("Close", null).show()
    }

    private fun showAgentBudgetDirectory(dir: String) {
        val monitor = service?.agentBudgets ?: return
        AlertDialog.Builder(this).setTitle(dir)
            .setItems(arrayOf("Review latest samples", "Configure limits")) { _, index ->
                if (index == 0) {
                    val samples = monitor.observations().filter { it.identity.directory == dir }
                    if (samples.isEmpty()) {
                        AlertDialog.Builder(this).setTitle("Agent samples")
                            .setMessage("No samples are available. Enable a budget and keep a local agent session running.")
                            .setPositiveButton("Back") { _, _ -> showAgentBudgetDirectory(dir) }.show()
                    } else {
                        AlertDialog.Builder(this).setTitle("Agent samples")
                            .setItems(samples.map { it.identity.profile + if (monitor.pending(it)) " · Review" else " · Sample" }.toTypedArray()) { _, i ->
                                showAgentBudgetSample(samples[i])
                            }.setNegativeButton("Back") { _, _ -> showAgentBudgetDirectory(dir) }.show()
                    }
                } else showAgentBudgetConfig(dir)
            }.setNegativeButton("Back") { _, _ -> showAgentBudgets() }.show()
    }

    private fun showAgentBudgetSample(sample: dev.clydevibe.term.AgentBudgetPolicy.Observation) {
        val monitor = service?.agentBudgets ?: return
        val value = sample.sample?.measurement
        val description = buildString {
            appendLine("Session: ${sample.identity.profile}")
            appendLine("Sampled: ${java.util.Date(sample.at)}")
            appendLine("File limit: ${sample.config.files ?: "None"}")
            appendLine("Line limit: ${sample.config.lines ?: "None"}")
            appendLine("Protected areas: ${sample.config.protectedAreas.joinToString().ifBlank { "None" }}")
            if (value != null) {
                appendLine("HEAD: ${value.head}")
                appendLine("Changed paths: ${value.files} · added + removed lines: ${value.lines}")
                appendLine("Unmeasured paths: ${value.unknown} · protected paths: ${value.protectedHits}")
                appendLine("Fingerprint: ${value.fingerprint}")
            }
            appendLine()
            sample.reasons.forEach { appendLine(it) }
            if (sample.reasons.isEmpty()) appendLine("No limits reached.")
            append("Review records this exact sample only. Sessions continue running.")
        }
        val dialog = AlertDialog.Builder(this).setTitle("Review agent changes").setMessage(description)
            .setNegativeButton("Back") { _, _ -> showAgentBudgetDirectory(sample.identity.directory) }
        if (sample.reasons == listOf("Repository binding changed")) {
            dialog.setPositiveButton("Accept new repository") { _, _ ->
                val ok = monitor.rebind(sample, System.currentTimeMillis())
                android.widget.Toast.makeText(this, if (ok) "Repository binding reset" else "Sample expired; review again", android.widget.Toast.LENGTH_LONG).show()
            }
        } else if (dev.clydevibe.term.AgentBudgetPolicy.token(sample) != null && monitor.pending(sample)) {
            dialog.setPositiveButton("Acknowledge sample") { _, _ ->
                val ok = monitor.acknowledge(sample, System.currentTimeMillis())
                android.widget.Toast.makeText(this, if (ok) "Sample acknowledged" else "Sample expired; review again", android.widget.Toast.LENGTH_LONG).show()
            }
        }
        dialog.show()
    }

    private fun showAgentBudgetConfig(dir: String) {
        val monitor = service?.agentBudgets ?: return
        val config = monitor.config(dir) ?: dev.clydevibe.ui.WorkflowChangeBudget.disabled
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * dp).toInt(), 0, (16 * dp).toInt(), 0)
        }
        fun field(hintText: String, initial: String, numeric: Boolean): EditText = EditText(this).apply {
            hint = hintText
            setText(initial)
            if (numeric) inputType = android.text.InputType.TYPE_CLASS_NUMBER
            layout.addView(this)
        }
        val files = field("Changed paths limit (optional)", config.files?.toString().orEmpty(), true)
        val lines = field("Added + removed lines limit (optional)", config.lines?.toString().orEmpty(), true)
        val areas = field("Protected relative paths, comma separated", config.protectedAreas.joinToString(", "), false)
        val dialog = AlertDialog.Builder(this).setTitle("Configure agent budget")
            .setMessage("Blank fields disable their limits. Protected paths use repository-relative names, up to five.")
            .setView(layout).setNegativeButton("Cancel", null).setPositiveButton("Save", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val f = files.text.toString().trim()
                val l = lines.text.toString().trim()
                val parsedFiles = f.toIntOrNull()
                val parsedLines = l.toLongOrNull()
                val paths = areas.text.toString().split(',').map { it.trim() }.filter { it.isNotEmpty() }
                val updated = dev.clydevibe.ui.WorkflowChangeBudget.Config(parsedFiles, parsedLines, paths)
                if ((f.isNotEmpty() && parsedFiles == null) || (l.isNotEmpty() && parsedLines == null) ||
                    !dev.clydevibe.ui.WorkflowChangeBudget.valid(updated) || !monitor.save(dir, updated)) {
                    android.widget.Toast.makeText(this, "Invalid limits or directory unavailable", android.widget.Toast.LENGTH_LONG).show()
                } else dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun showAgentOperationsCenter() {
        val sessionKinds = SessionKind.menuOrder.filter { it != SessionKind.SHELL }.map { it.displayName to it }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * dp).toInt(), (8 * dp).toInt(), (16 * dp).toInt(), (8 * dp).toInt())
        }
        val intro = TextView(this).apply {
            text = "Manage persistent coding agents without replacing their native CLI sessions. Select a session to return to its terminal; use the menu for session actions."
            textSize = 12f
            setTextColor(0xff91a1b3.toInt())
            setPadding(0, 0, 0, (10 * dp).toInt())
        }
        var dialog: AlertDialog? = null
        panel.addView(intro)
        panel.addView(Button(this).apply {
            text = "Agent change budgets"
            setOnClickListener { dialog?.dismiss(); showAgentBudgets() }
        })
        if (RecoveryExportMarker.state(this) != RecoveryExportMarker.State.CLEAR) {
            panel.addView(Button(this).apply {
                text = "Review recovery export status"
                setOnClickListener { showRecoveryExportStatus() }
            })
        }
        val recoveryCount = service?.recoveryProfiles()?.size ?: 0
        if (recoveryCount > 0) panel.addView(TextView(this).apply {
            text = "Recover saved terminal sessions · $recoveryCount pending"
            textSize = 12f
            minHeight = (40 * dp).toInt()
            gravity = Gravity.CENTER_VERTICAL
            setTextColor(0xff9be7c4.toInt())
            isClickable = true
            isFocusable = true
            setOnClickListener { dialog?.dismiss(); showRecoveryProfiles() }
        })
        val starts = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        sessionKinds.forEach { (label, kind) ->
            starts.addView(TextView(this).apply {
                text = "+ $label"
                textSize = 12f
                setTextColor(0xff8bd5ff.toInt())
                gravity = Gravity.CENTER
                minHeight = (38 * dp).toInt()
                setPadding((8 * dp).toInt(), 0, (8 * dp).toInt(), 0)
                isClickable = true
                isFocusable = true
                tooltipText = "Start a persistent $label CLI session."
                setOnClickListener {
                    dialog?.dismiss()
                    openSession(kind, makeCurrent = false)
                    termView.postDelayed({ showAgentOperationsCenter() }, 700)
                }
            })
        }
        panel.addView(HorizontalScrollView(this).apply { addView(starts) })
        panel.addView(TextView(this).apply {
            text = "Manage terminal workspaces"
            textSize = 12f
            setTextColor(0xff8bd5ff.toInt())
            minHeight = (40 * dp).toInt()
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            setOnClickListener { dialog?.dismiss(); showWorkspaceManager() }
        })
        panel.addView(TextView(this).apply {
            text = "Agent activity timeline"
            textSize = 12f
            setTextColor(0xff8bd5ff.toInt())
            minHeight = (40 * dp).toInt()
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            setOnClickListener { dialog?.dismiss(); showAgentActivityTimeline() }
        })
        panel.addView(TextView(this).apply {
            text = "Recent handoffs"
            textSize = 12f
            setTextColor(0xff8bd5ff.toInt())
            minHeight = (40 * dp).toInt()
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            setOnClickListener { dialog?.dismiss(); showAgentActivityTimeline(handoffOutcomesOnly = true) }
        })
        val dispatch = TextView(this).apply {
            text = "Dispatch one task to selected agents  →"
            textSize = 12f
            setTextColor(0xff9be7c4.toInt())
            minHeight = (40 * dp).toInt()
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            tooltipText = "Send the same task to multiple running agent sessions."
            setOnClickListener {
                dialog?.dismiss()
                showMultiAgentDispatchDialog()
            }
        }
        panel.addView(dispatch)
        panel.addView(TextView(this).apply {
            val now = System.currentTimeMillis()
            val enabled = ProviderOrder.decode(handoffPreferences.getString(ProviderFailoverState.KEY_ORDER, null))
            val cooldowns = ProviderFailoverState.activeCooldowns(
                ProviderFailoverState.decodeCooldowns(handoffPreferences.getString(ProviderFailoverState.KEY_COOLDOWNS, null)), now)
            val cdText = if (cooldowns.isEmpty()) "" else " · cooldown " + cooldowns.joinToString { "${it.kind.displayName} ${((it.untilMs - now) / 60000).coerceAtLeast(1)}m" }
            text = when {
                handoffPreferences.getBoolean(ProviderFailoverState.KEY_PAUSED, false) -> "Handoffs paused · Edit order$cdText"
                enabled.isEmpty() -> "No handoff agents · Edit order$cdText"
                else -> "Handoff order · " + enabled.joinToString(" → ") { it.displayName } + cdText
            }
            textSize = 13f
            minHeight = (48 * dp).toInt()
            gravity = Gravity.CENTER_VERTICAL
            setTextColor(0xff9be7c4.toInt())
            isFocusable = true
            setOnClickListener { dialog?.dismiss(); editHandoffOrder() }
        })
        panel.addView(TextView(this).apply {
            text = "Provider status"
            textSize = 13f
            minHeight = (48 * dp).toInt()
            gravity = Gravity.CENTER_VERTICAL
            setTextColor(0xff8bd5ff.toInt())
            isFocusable = true
            setOnClickListener { dialog?.dismiss(); showProviderLocalStatus() }
        })
        panel.addView(TextView(this).apply {
            text = "Task inbox"
            textSize = 13f
            minHeight = (48 * dp).toInt()
            gravity = Gravity.CENTER_VERTICAL
            setTextColor(0xff8bd5ff.toInt())
            isFocusable = true
            setOnClickListener { dialog?.dismiss(); showTaskInbox() }
        })
        panel.addView(TextView(this).apply {
            text = "Task board"
            textSize = 13f
            minHeight = (48 * dp).toInt()
            gravity = Gravity.CENTER_VERTICAL
            setTextColor(0xff8bd5ff.toInt())
            isFocusable = true
            setOnClickListener { dialog?.dismiss(); showTaskBoard() }
        })
        panel.addView(TextView(this).apply {
            text = "Task time summary"
            textSize = 13f
            minHeight = (48 * dp).toInt()
            gravity = Gravity.CENTER_VERTICAL
            setTextColor(0xff8bd5ff.toInt())
            isFocusable = true
            setOnClickListener { dialog?.dismiss(); showTaskTimeSummary() }
        })
        panel.addView(TextView(this).apply {
            text = "Handoff rehearsal"
            textSize = 13f
            minHeight = (48 * dp).toInt()
            gravity = Gravity.CENTER_VERTICAL
            setTextColor(0xff8bd5ff.toInt())
            isFocusable = true
            isClickable = true
            setOnClickListener { dialog?.dismiss(); showHandoffRehearsal() }
        })
        panel.addView(TextView(this).apply {
            text = "Checkpoint recovery drill"
            textSize = 13f
            minHeight = (48 * dp).toInt()
            gravity = Gravity.CENTER_VERTICAL
            setTextColor(0xff8bd5ff.toInt())
            isFocusable = true
            setOnClickListener { dialog?.dismiss(); showCheckpointRecoveryDrill() }
        })
        panel.addView(TextView(this).apply {
            text = "Task attention notifications"
            textSize = 13f
            minHeight = (48 * dp).toInt()
            gravity = Gravity.CENTER_VERTICAL
            setTextColor(0xff8bd5ff.toInt())
            isFocusable = true
            setOnClickListener { dialog?.dismiss(); editTaskAttention() }
        })
        panel.addView(TextView(this).apply {
            text = "Workspace resources"
            textSize = 13f
            minHeight = (48 * dp).toInt()
            gravity = Gravity.CENTER_VERTICAL
            setTextColor(0xff8bd5ff.toInt())
            isFocusable = true
            setOnClickListener {
                dialog?.dismiss()
                val path = env.rootfs.takeIf { it.isDirectory } ?: filesDir
                val sample = WorkspaceResourceContext.collect(this@MainActivity, path)
                AlertDialog.Builder(this@MainActivity).setTitle("Android workspace resources")
                    .setMessage(WorkspaceResourceContext.describe(sample) +
                        "\n\nHost-wide point-in-time readings, not individual agent usage. If Ubuntu is not installed, storage refers to app data.")
                    .setNegativeButton("Back") { _, _ -> showAgentOperationsCenter() }
                    .setPositiveButton("Close", null).show()
            }
        })
        panel.addView(TextView(this).apply {
            text = "Failover simulation"
            textSize = 13f
            minHeight = (48 * dp).toInt()
            gravity = Gravity.CENTER_VERTICAL
            setTextColor(0xff8bd5ff.toInt())
            isFocusable = true
            setOnClickListener { dialog?.dismiss(); showFailoverSimulation() }
        })
        val divider = View(this).apply { setBackgroundColor(0xff263443.toInt()) }
        panel.addView(divider, LinearLayout.LayoutParams(-1, (1 * dp).toInt()))
        val kindSet = sessionKinds.map { it.second }.toSet()
        fun currentSessions() = service?.sessions?.filter { it.kind in kindSet }.orEmpty()
            .sortedWith(compareBy<TerminalSession> { it.workspaceName.lowercase() }.thenBy { it.id })
        val sessions = currentSessions()
        val updates = mutableListOf<() -> Unit>()
        val header = TextView(this).apply {
            text = "AGENTS  ·  ${sessions.count { it.isRunning && !it.userClosed }} ACTIVE"
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = .08f
            setTextColor(0xff83cfff.toInt())
            setPadding(0, (12 * dp).toInt(), 0, (6 * dp).toInt())
            isClickable = true
            isFocusable = true
            tooltipText = "Refresh the list of agents and workspaces."
            setOnClickListener { dialog?.dismiss(); showAgentOperationsCenter() }
        }
        panel.addView(header)
        if (sessions.isEmpty()) {
            panel.addView(TextView(this).apply {
                text = "No agent sessions yet. Start OpenCode, Codex, Claude, Grok, or Freebuff above. Sessions continue running in the background when you leave this screen."
                textSize = 12f
                setTextColor(0xffa9b8c9.toInt())
                setPadding(0, (8 * dp).toInt(), 0, (12 * dp).toInt())
            })
        } else {
            var lastWorkspace: String? = null
            sessions.forEach { target ->
                if (lastWorkspace != target.workspaceName) {
                    lastWorkspace = target.workspaceName
                    panel.addView(TextView(this).apply {
                        text = target.workspaceName.uppercase()
                        textSize = 10f
                        typeface = Typeface.DEFAULT_BOLD
                        letterSpacing = .08f
                        setTextColor(0xff8bd5ff.toInt())
                        setPadding(0, (12 * dp).toInt(), 0, (3 * dp).toInt())
                    })
                }
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding((4 * dp).toInt(), (4 * dp).toInt(), (4 * dp).toInt(), (4 * dp).toInt())
                }
                fun detailsText(): String {
                    val state = when {
                        !target.isRunning -> "STOPPED"
                        target.userClosed -> "STOPPING"
                        target.restoredFromProfile -> "FRESH PROCESS · profile restored"
                        else -> "RUNNING"
                    }
                    val now = System.currentTimeMillis()
                    val taskLine = target.taskTitle?.let { title ->
                        val updated = if (target.taskUpdatedAtMs > 0L) {
                            " · updated " + android.text.format.DateUtils.getRelativeTimeSpanString(
                                target.taskUpdatedAtMs, now, android.text.format.DateUtils.MINUTE_IN_MILLIS
                            )
                        } else ""
                        "TASK  ·  $title  ·  ${target.taskState.displayLabel}$updated"
                    } ?: "NO TASK ASSIGNED"
                    val taskNoteLine = target.taskNotes?.takeIf { it.isNotBlank() }?.let { "NOTE  ·  $it" }.orEmpty()
                    val activity = SessionActivityFormatter.liveSummary(target.startedAtMs, target.lastOutputAtMs,
                        target.lastPtyWriteAtMs, target.outputBytes, target.isRunning, now)
                    return "${target.kind.label.uppercase()}  ·  ${target.displayTitle}\n${target.workspaceName}  ·  $state  ·  session #${target.id}\n$activity\n$taskLine" +
                        if (taskNoteLine.isNotEmpty()) "\n$taskNoteLine" else ""
                }
                val detail = TextView(this).apply {
                    text = detailsText()
                    textSize = 12f
                    setTextColor(if (target.isRunning) 0xffdce6f2.toInt() else 0xff8293a6.toInt())
                    setPadding((6 * dp).toInt(), (5 * dp).toInt(), (6 * dp).toInt(), (5 * dp).toInt())
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        if (target.isRunning) {
                            current = target
                            attachCurrent()
                            dialog?.dismiss()
                        } else {
                            Toast.makeText(this@MainActivity, "That agent session has ended.", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                updates += {
                    val refreshed = detailsText()
                    if (detail.text.toString() != refreshed) detail.text = refreshed
                    detail.setTextColor(if (target.isRunning) 0xffdce6f2.toInt() else 0xff8293a6.toInt())
                }
                row.addView(detail, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                val more = TextView(this).apply {
                    text = "⋮"
                    textSize = 20f
                    gravity = Gravity.CENTER
                    minWidth = (40 * dp).toInt()
                    minHeight = (40 * dp).toInt()
                    contentDescription = "Actions for ${target.kind.label} session"
                    isClickable = true
                    isFocusable = true
                    setOnClickListener { anchor ->
                        val menu = PopupMenu(this@MainActivity, anchor)
                        menu.menu.add("Switch to session").isEnabled = target.isRunning
                        menu.menu.add("Rename session")
                        menu.menu.add("Speak recent output").isEnabled = target.lastOutputAtMs > 0L
                        menu.menu.add("Set / edit task")
                        menu.menu.add("Review with another agent").isEnabled = target.taskTitle != null &&
                            !target.userClosed && target.taskState != AgentTaskState.COMPLETE &&
                            service?.taskLineageId(target)?.let { handoffTargets(target.kind, it, workspace = target.workspaceName).isNotEmpty() } == true
                        menu.menu.add("Watch task quota once").isEnabled = target.taskTitle != null &&
                            target.kind != SessionKind.SHELL && target.isRunning && target.taskState == AgentTaskState.IN_PROGRESS
                        menu.menu.add("View saved checkpoint").isEnabled = target.taskTitle != null
                        menu.menu.add("Update task state").isEnabled = target.taskTitle != null
                        menu.menu.add("Claim task").isEnabled = target.taskTitle != null &&
                            target.taskState !in setOf(AgentTaskState.IDLE, AgentTaskState.COMPLETE, AgentTaskState.IN_PROGRESS) && target.isRunning
                        menu.menu.add("Release task claim").isEnabled = target.taskState == AgentTaskState.IN_PROGRESS
                        menu.menu.add("Clear task").isEnabled = target.taskTitle != null
                        menu.menu.add("Move to workspace")
                        menu.menu.add("Close session")
                        menu.setOnMenuItemClickListener { item ->
                            when (item.title.toString()) {
                                "Switch to session" -> {
                                    if (target.isRunning) {
                                        current = target
                                        attachCurrent()
                                        dialog?.dismiss()
                                    }
                                    true
                                }
                                "Rename session" -> {
                                    val name = EditText(this@MainActivity).apply {
                                        setSingleLine(true)
                                        setText(target.displayTitle)
                                        hint = "Session name"
                                    }
                                    AlertDialog.Builder(this@MainActivity)
                                        .setTitle("Rename session")
                                        .setView(name)
                                        .setNegativeButton("Cancel", null)
                                        .setPositiveButton("Save") { _, _ ->
                                            val value = name.text.toString().trim()
                                            target.customName = value.takeIf { it.isNotEmpty() }
                                            service?.saveSessionProfile(target)
                                            dialog?.dismiss()
                                            showAgentOperationsCenter()
                                        }
                                        .show()
                                    true
                                }
                                "Speak recent output" -> {
                                    speakRecentAgentOutput(target)
                                    true
                                }
                                "Review with another agent" -> {
                                    dialog?.dismiss()
                                    reviewAgentHandoff(target)
                                    true
                                }
                                "Watch task quota once" -> {
                                    dialog?.dismiss()
                                    armQuotaReviewWatch(target)
                                    true
                                }
                                "Set / edit task" -> {
                                    val taskTitle = EditText(this@MainActivity).apply {
                                        setSingleLine(true)
                                        setText(target.taskTitle.orEmpty())
                                        hint = "What is this agent working on?"
                                    }
                                    val taskNotes = EditText(this@MainActivity).apply {
                                        setText(target.taskNotes.orEmpty())
                                        hint = "Optional progress note or blocker detail"
                                        minLines = 2
                                        maxLines = 4
                                    }
                                    val form = LinearLayout(this@MainActivity).apply {
                                        orientation = LinearLayout.VERTICAL
                                        setPadding((16 * dp).toInt(), (8 * dp).toInt(), (16 * dp).toInt(), 0)
                                        addView(taskTitle)
                                        addView(taskNotes)
                                    }
                                    AlertDialog.Builder(this@MainActivity)
                                        .setTitle("Track agent task")
                                        .setView(form)
                                        .setNegativeButton("Cancel", null)
                                        .setPositiveButton("Save & claim") { _, _ ->
                                            val title = taskTitle.text.toString().trim()
                                            if (title.isBlank()) {
                                                Toast.makeText(this@MainActivity, "Enter a task title.", Toast.LENGTH_SHORT).show()
                                            } else {
                                                if (service?.updateAgentTask(target, title, AgentTaskState.IN_PROGRESS, taskNotes.text.toString()) != true)
                                                    Toast.makeText(this@MainActivity, "Task not claimed. Review the active owner or session availability.", Toast.LENGTH_LONG).show()
                                            }
                                            dialog?.dismiss()
                                            showAgentOperationsCenter()
                                        }
                                        .show()
                                    true
                                }
                                "View saved checkpoint" -> {
                                    dialog?.dismiss()
                                    viewTaskCheckpoint(target)
                                    true
                                }
                                "Update task state" -> {
                                    val states = AgentTaskState.values().filter { it != AgentTaskState.IDLE }
                                    AlertDialog.Builder(this@MainActivity)
                                        .setTitle("Task state · ${target.taskTitle.orEmpty()}")
                                        .setItems(states.map { it.displayLabel }.toTypedArray()) { _, index ->
                                            if (service?.updateAgentTask(target, target.taskTitle, states[index], target.taskNotes) != true)
                                                Toast.makeText(this@MainActivity, "Task state unchanged. Review the active owner or session availability.", Toast.LENGTH_LONG).show()
                                            dialog?.dismiss()
                                            showAgentOperationsCenter()
                                        }
                                        .setNegativeButton("Cancel", null)
                                        .show()
                                    true
                                }
                                "Claim task", "Release task claim" -> {
                                    val claim = item.title.toString() == "Claim task"
                                    AlertDialog.Builder(this@MainActivity)
                                        .setTitle(if (claim) "Claim task?" else "Release task claim?")
                                        .setMessage(if (claim)
                                            "Only one running session may claim this tracked task. This does not submit commands."
                                        else "The task returns to Needs review. The native CLI keeps running; stop its work yourself before another agent continues.")
                                        .setNegativeButton("Cancel", null)
                                        .setPositiveButton(if (claim) "Claim" else "Release") { _, _ ->
                                            if (service?.updateAgentTask(target, target.taskTitle,
                                                    if (claim) AgentTaskState.IN_PROGRESS else AgentTaskState.NEEDS_REVIEW,
                                                    target.taskNotes) != true)
                                                Toast.makeText(this@MainActivity, "Claim unchanged. Review owner and session state.", Toast.LENGTH_LONG).show()
                                            dialog?.dismiss()
                                            showAgentOperationsCenter()
                                        }.show()
                                    true
                                }
                                "Clear task" -> {
                                    AlertDialog.Builder(this@MainActivity)
                                        .setTitle("Clear agent task?")
                                        .setMessage("This removes the task title, state, and notes from this session. The CLI process keeps running.")
                                        .setNegativeButton("Cancel", null)
                                        .setPositiveButton("Clear") { _, _ ->
                                            service?.updateAgentTask(target, null, AgentTaskState.IDLE)
                                            dialog?.dismiss()
                                            showAgentOperationsCenter()
                                        }
                                        .show()
                                    true
                                }
                                "Move to workspace" -> {
                                    val workspaces = ((service?.savedWorkspaceNames().orEmpty() +
                                        service?.sessions.orEmpty().map { it.workspaceName } +
                                        listOf("Default", "Feature work", "Debugging", "Review")).distinct()
                                        .sortedBy { it.lowercase() } + "Create workspace…")
                                    AlertDialog.Builder(this@MainActivity)
                                        .setTitle("Move session to workspace")
                                        .setItems(workspaces.toTypedArray()) { _, which ->
                                            if (which == workspaces.lastIndex) {
                                                val name = EditText(this@MainActivity).apply {
                                                    setSingleLine(true)
                                                    hint = "Workspace name"
                                                }
                                                AlertDialog.Builder(this@MainActivity)
                                                    .setTitle("Create workspace")
                                                    .setView(name)
                                                    .setNegativeButton("Cancel", null)
                                                    .setPositiveButton("Create") { _, _ ->
                                                        val value = name.text.toString().trim()
                                                        if (value.isNotEmpty()) {
                                                            service?.moveSessionToWorkspace(target, value)
                                                        }
                                                        dialog?.dismiss()
                                                        showAgentOperationsCenter()
                                                    }
                                                    .show()
                                            } else {
                                                service?.moveSessionToWorkspace(target, workspaces[which])
                                                dialog?.dismiss()
                                                showAgentOperationsCenter()
                                            }
                                        }
                                        .setNegativeButton("Cancel", null)
                                        .show()
                                    true
                                }
                                "Close session" -> {
                                    AlertDialog.Builder(this@MainActivity)
                                        .setTitle("Close ${target.kind.label} session?")
                                        .setMessage("This stops the CLI process in this session. Other agent sessions remain untouched.")
                                        .setNegativeButton("Cancel", null)
                                        .setPositiveButton("Close") { _, _ ->
                                            service?.closeSession(target)
                                            dialog?.dismiss()
                                            termView.postDelayed({ showAgentOperationsCenter() }, 350)
                                        }
                                        .show()
                                    true
                                }
                                else -> false
                            }
                        }
                        menu.show()
                    }
                }
                row.addView(more)
                panel.addView(row)
                panel.addView(View(this).apply { setBackgroundColor(0xff1d2a38.toInt()) },
                    LinearLayout.LayoutParams(-1, (1 * dp).toInt()))
            }
        }
        val scroll = android.widget.ScrollView(this).apply { addView(panel) }
        dialog = AlertDialog.Builder(this)
            .setTitle("Agent operations")
            .setView(scroll)
            .setNegativeButton("Done", null)
            .create()
        val initialLayout = sessions.map { it.id to it.workspaceName }
        val refresh = object : Runnable {
            override fun run() {
                if (dialog?.isShowing != true || isFinishing || isDestroyed) return
                if (scroll.windowVisibility != View.VISIBLE || !scroll.isShown) {
                    scroll.postDelayed(this, 10_000)
                    return
                }
                val currentList = currentSessions()
                header.text = "AGENTS  ·  ${currentList.count { it.isRunning && !it.userClosed }} ACTIVE" +
                    if (currentList.map { it.id to it.workspaceName } != initialLayout) " · LIST CHANGED, TAP TO REFRESH" else " · TAP TO REFRESH"
                updates.forEach { it() }
                scroll.postDelayed(this, 2_000)
            }
        }
        dialog?.setOnDismissListener { scroll.removeCallbacks(refresh) }
        dialog?.show()
        scroll.post(refresh)
    }

    private fun speakRecentAgentOutput(target: TerminalSession) {
        val emulator = target.emulator
        val recent = synchronized(emulator.lock) {
            val total = emulator.totalLines()
            if (total <= 0) "" else {
                val start = (total - 12).coerceAtLeast(0)
                emulator.getText(start, 0, total - 1, (emulator.cols - 1).coerceAtLeast(0))
            }
        }
        val spoken = dev.clydevibe.voice.TerminalSpeechSupport.summarize(recent)
        if (spoken.isBlank()) {
            Toast.makeText(this, "No recent agent output to speak.", Toast.LENGTH_SHORT).show()
            return
        }
        VoiceFeedback.speak(this, spoken)
    }

    private fun showMultiAgentDispatchDialog() {
        val sessions = service?.sessions?.filter(::isAgentSession).orEmpty()
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * dp).toInt(), (8 * dp).toInt(), (16 * dp).toInt(), (8 * dp).toInt())
        }
        form.addView(TextView(this).apply {
            text = "Choose the running agent sessions that should receive the same task. Each session remains independent and can be switched from the session tabs."
            textSize = 12f
            setTextColor(0xff91a1b3.toInt())
            setPadding(0, 0, 0, (8 * dp).toInt())
        })
        val choices = mutableListOf<Pair<TerminalSession, CheckBox>>()
        if (sessions.isEmpty()) {
            form.addView(TextView(this).apply {
                text = "No running agent sessions. Start one below, then dispatch a task to multiple agents."
                textSize = 12f
                setTextColor(0xffffc078.toInt())
                setPadding(0, 0, 0, (8 * dp).toInt())
            })
        } else {
            sessions.forEach { session ->
                val check = CheckBox(this).apply {
                    text = "${session.kind.label}  ·  ${session.displayTitle}  ·  ${session.workspaceName}"
                    textSize = 13f
                    setTextColor(0xffe3eaf2.toInt())
                    isChecked = session === current
                    contentDescription = "Send task to ${session.kind.label} session ${session.title}"
                }
                choices += session to check
                form.addView(check)
            }
        }
        form.addView(TextView(this).apply {
            text = "Start another agent"
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xff83cfff.toInt())
            setPadding(0, (10 * dp).toInt(), 0, (4 * dp).toInt())
        })
        val starters = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        var dialogRef: AlertDialog? = null
        fun starter(label: String, kind: SessionKind) {
            starters.addView(TextView(this@MainActivity).apply {
                text = label
                textSize = 12f
                setTextColor(0xff8bd5ff.toInt())
                gravity = Gravity.CENTER
                minHeight = (38 * dp).toInt()
                setPadding((9 * dp).toInt(), 0, (9 * dp).toInt(), 0)
                isClickable = true
                isFocusable = true
                tooltipText = "Start a persistent ${kind.label} session."
                setOnClickListener {
                    dialogRef?.dismiss()
                    openSession(kind, makeCurrent = false)
                    termView.postDelayed({ showMultiAgentDispatchDialog() }, 700)
                }
            })
        }
        SessionKind.menuOrder.filter { it != SessionKind.SHELL }.forEach { starter("＋ ${it.displayName}", it) }
        form.addView(HorizontalScrollView(this).apply { addView(starters) })
        val prompt = EditText(this).apply {
            hint = "Describe the task to delegate to selected agents"
            minLines = 4
            maxLines = 9
            gravity = Gravity.TOP
            textSize = 13f
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        form.addView(prompt, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val scroll = android.widget.ScrollView(this).apply { addView(form) }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Multi-agent task dispatch")
            .setView(scroll)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Dispatch", null)
            .create()
        dialogRef = dialog
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val task = prompt.text.toString().trim()
                val selected = choices.filter { it.second.isChecked && it.first.isRunning }.map { it.first }
                if (task.isBlank()) {
                    Toast.makeText(this, "Describe the task before dispatching.", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                if (selected.isEmpty()) {
                    Toast.makeText(this, "Select at least one running agent session.", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("ClydeVibe delegated task", task))
                val previous = current
                var dispatched = 0
                selected.forEach { target ->
                    if (target.isRunning && service?.updateAgentTask(target, task, AgentTaskState.IN_PROGRESS) == true) {
                        current = target
                        attachCurrent()
                        termView.pasteFromClipboard()
                        termView.sendRaw("\r")
                        dispatched++
                    }
                }
                if (previous?.isRunning == true) {
                    current = previous
                    attachCurrent()
                }
                Toast.makeText(this, "Task dispatched to $dispatched of ${selected.size} session(s). Unavailable or conflicting claims were skipped.", Toast.LENGTH_LONG).show()
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun showVibePromptEditor(title: String, template: String) {
        val target = current?.takeIf(::isAgentSession)
        val prompt = EditText(this).apply {
            setText(template)
            setSelection(text.length)
            hint = "Describe what you want the agent to do"
            minLines = 6
            maxLines = 14
            gravity = Gravity.TOP
            textSize = 14f
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * dp).toInt(), (8 * dp).toInt(), (16 * dp).toInt(), (4 * dp).toInt())
            addView(TextView(this@MainActivity).apply {
                text = "Review the prompt, add your details, then send it to the active AI agent session."
                textSize = 12f
                setTextColor(0xFF91A1B3.toInt())
                setPadding(0, 0, 0, (8 * dp).toInt())
            })
            addView(prompt, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(panel)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Send to agent") { _, _ ->
                val text = prompt.text.toString().trim()
                if (text.isBlank() || target == null || !target.isRunning) {
                    Toast.makeText(this, "The agent session is no longer available. Open the command center again.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                if (current !== target) {
                    current = target
                    attachCurrent()
                }
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("ClydeVibe AI task", text))
                termView.pasteFromClipboard()
                termView.sendRaw("\r")
                Toast.makeText(this, "Prompt sent to ${target.kind.label}", Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun isAgentSession(session: TerminalSession): Boolean =
        session.isRunning && !session.userClosed && dev.clydevibe.term.AgentActivityJournal.isAgent(session.kind)

    private fun showSendTextDialog() {
        val input = EditText(this).apply {
            hint = "Text to send"
            isSingleLine = false
            minLines = 2
        }
        val padding = (16 * dp).toInt()
        input.setPadding(padding, padding / 2, padding, padding / 2)
        AlertDialog.Builder(this)
            .setTitle("Send text to terminal")
            .setView(input)
            .setPositiveButton("Send") { _, _ ->
                val raw = input.text.toString()
                if (raw.isEmpty()) return@setPositiveButton
                val text = raw.replace("\r\n", "\r").replace("\n", "\r")
                termView.sendRaw(text)
            }
            .setNeutralButton("Send + Enter") { _, _ ->
                val raw = input.text.toString()
                if (raw.isEmpty()) return@setNeutralButton
                val text = raw.replace("\r\n", "\r").replace("\n", "\r")
                termView.sendRaw(text + "\r")
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun findInTerminal(query: String, forward: Boolean, view: TerminalView = activeTerminalView()) {
        val q = query.trim()
        if (q.isEmpty()) return
        if (!view.findInTerminal(q, forward)) {
            Toast.makeText(this, "No match found", Toast.LENGTH_SHORT).show()
        }
    }

    private fun activeTerminalView(): TerminalView = focusedTerminalView ?: termView

    private fun changeFont(delta: Float) {
        val next = (activeTerminalView().fontSizeSp + delta).coerceIn(7f, 40f)
        termView.fontSizeSp = next
        splitTerminalView?.fontSizeSp = next
        env.fontSizeSp = next
    }

    private fun applyKeepScreenOn() {
        termView.keepScreenOn = env.keepScreenOn
        splitTerminalView?.keepScreenOn = env.keepScreenOn
        if (env.keepScreenOn) {
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun updateEverything() {
        if (env.isInstalled()) {
            openSession(SessionKind.SHELL, makeCurrent = true, initCommand = "clydevibe-update\r")
            env.lastEnvironmentUpdateMs = System.currentTimeMillis()
            Toast.makeText(this, "Updating Ubuntu packages and newer coding-agent versions…", Toast.LENGTH_LONG).show()
        } else {
            Toast.makeText(this, "Linux update skipped; checking ClydeVibe for an app update.", Toast.LENGTH_LONG).show()
        }
        checkAppUpdate(manual = true)
    }

    private fun maybeCheckAppUpdate() {
        // Run a lightweight background check on every fresh app launch.
        // AppUpdateManager performs network work off the UI thread and only
        // prompts when a newer public GitHub release with an APK is available.
        checkAppUpdate(manual = false)
    }

    private fun showUpdateChannelDialog() {
        val channels = dev.clydevibe.env.ReleaseChannel.Channel.entries.toTypedArray()
        val descriptions = arrayOf(
            "AUTO — follow the currently installed Alpha/Stable build",
            "ALPHA — only prerelease test APKs with a higher Android version code",
            "STABLE — newer Stable releases (including same-base Alpha upgrades); higher Android version code required",
        )
        AlertDialog.Builder(this)
            .setTitle("Update channel")
            .setSingleChoiceItems(descriptions, channels.indexOf(dev.clydevibe.env.ReleaseChannel.Channel.parse(env.updateChannel))) { dialog, which ->
                env.updateChannel = channels[which].name
                dialog.dismiss()
                showSettingsDialog()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun checkAppUpdate(manual: Boolean) {
        env.lastUpdateCheckMs = System.currentTimeMillis()
        val version = packageManager.getPackageInfo(packageName, 0).versionName ?: "0"
        AppUpdateManager.check(this, version, dev.clydevibe.env.ReleaseChannel.Channel.parse(env.updateChannel)) { result, error ->
            runOnUiThread {
                if (error != null) {
                    if (manual) Toast.makeText(this, "Update check failed: ${error.message}", Toast.LENGTH_LONG).show()
                    return@runOnUiThread
                }
                if (result == null) {
                    if (manual) Toast.makeText(this, "ClydeVibe is already up to date", Toast.LENGTH_SHORT).show()
                    return@runOnUiThread
                }
                val parts = result.split("|", limit = 2)
                val apkUrl = parts.getOrNull(1)
                AlertDialog.Builder(this)
                    .setTitle("ClydeVibe ${parts[0]} is available")
                    .setMessage(if (apkUrl == null || apkUrl == "no-apk") "An update is available, but no APK asset was published." else "Download and install the latest ClydeVibe APK?")
                    .setPositiveButton(if (apkUrl == null || apkUrl == "no-apk") "OK" else "Download") { _, _ ->
                        if (apkUrl != null && apkUrl != "no-apk") {
                            val permissionIntent = AppUpdateManager.installPermissionIntent(this)
                            if (permissionIntent != null) {
                                pendingAppUpdateUrl = apkUrl
                                try {
                                    startActivityForResult(permissionIntent, REQUEST_APP_INSTALL_PERMISSION)
                                } catch (e: Exception) {
                                    pendingAppUpdateUrl = null
                                    Toast.makeText(this, "Could not open install permission: ${e.message}", Toast.LENGTH_LONG).show()
                                }
                            } else downloadAppUpdate(apkUrl)
                        }
                    }
                    .setNegativeButton("Later", null)
                    .show()
            }
        }
    }

    private fun downloadAppUpdate(apkUrl: String) {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((20 * dp).toInt(), (12 * dp).toInt(), (20 * dp).toInt(), (4 * dp).toInt())
        }
        val message = TextView(this).apply { text = "Downloading the ClydeVibe APK…" }
        val progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true
            max = 1000
        }
        content.addView(message)
        content.addView(progress)
        val dialog = AlertDialog.Builder(this)
            .setTitle("Updating ClydeVibe")
            .setView(content)
            .setCancelable(false)
            .create()
        dialog.show()
        AppUpdateManager.downloadAndInstall(this, apkUrl, { stage, fraction ->
            runOnUiThread {
                if (fraction < 0f) {
                    progress.isIndeterminate = true
                    message.text = stage
                } else {
                    progress.isIndeterminate = false
                    progress.progress = (fraction * 1000f).toInt().coerceIn(0, 1000)
                    message.text = if (fraction >= 1f) stage else "$stage — ${(fraction * 100).toInt().coerceIn(0, 100)}%"
                }
            }
        }) { error ->
            runOnUiThread {
                dialog.dismiss()
                if (error != null) Toast.makeText(this, "ClydeVibe download failed: ${error.message}", Toast.LENGTH_LONG).show()
            }
        }
    }


    private fun showAgentProfilesDialog() {
        val profiles = agentProfiles.all()
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((18 * dp).toInt(), (12 * dp).toInt(), (18 * dp).toInt(), (12 * dp).toInt())
            setBackgroundColor(0xFF0D141D.toInt())
        }
        if (profiles.isEmpty()) {
            panel.addView(TextView(this).apply {
                text = "No saved agent profiles yet. Create one to remember your agent, project folder, model and project instructions."
                textSize = 13f
                setTextColor(0xFFB8C6D6.toInt())
                setPadding(0, 0, 0, (12 * dp).toInt())
            })
        }
        profiles.forEach { profile ->
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding((12 * dp).toInt(), (10 * dp).toInt(), (12 * dp).toInt(), (10 * dp).toInt())
                background = roundedSurface(0xFF151F2A.toInt(), 12f)
            }
            item.addView(TextView(this).apply {
                text = profile.name
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(0xFFE7EEF6.toInt())
            })
            item.addView(TextView(this).apply {
                text = "${profile.agent}  ·  ${profile.projectPath}" + if (profile.model.isBlank()) "" else "  ·  ${profile.model}"
                textSize = 11f
                setTextColor(0xFF91A1B3.toInt())
                setPadding(0, (3 * dp).toInt(), 0, (5 * dp).toInt())
            })
            val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            fun action(label: String, callback: () -> Unit) {
                actions.addView(Button(this@MainActivity).apply {
                    text = label
                    setOnClickListener { callback() }
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            }
            action("Launch") {
                agentProfiles.activeId = profile.id
                val kind = runCatching { SessionKind.valueOf(profile.agent) }.getOrDefault(SessionKind.OPENCODE)
                openSession(kind, workingDirectory = profile.projectPath, profile = profile)
                gitSidebar.refreshStatus()
            }
            action("Edit") { showAgentProfileEditor(profile) }
            action("Delete") {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("Delete ${profile.name}?")
                    .setMessage("This removes the saved profile from ClydeVibe. It does not delete the project or its AGENTS.md file.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Delete") { _, _ ->
                        agentProfiles.delete(profile.id)
                        showAgentProfilesDialog()
                    }.show()
            }
            item.addView(actions)
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.bottomMargin = (8 * dp).toInt()
            panel.addView(item, lp)
        }
        val scroll = android.widget.ScrollView(this).apply { addView(panel) }
        AlertDialog.Builder(this)
            .setTitle("Agent profiles")
            .setView(scroll)
            .setNeutralButton("New profile") { _, _ -> showAgentProfileEditor(null) }
            .setNegativeButton("Done", null)
            .show()
    }

    private fun showAgentProfileEditor(existing: AgentProfile?) {
        val pad = (12 * dp).toInt()
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        fun field(hintText: String, value: String, multiline: Boolean = false): EditText {
            val edit = EditText(this).apply {
                hint = hintText
                setText(value)
                textSize = 14f
                if (multiline) {
                    minLines = 4
                    maxLines = 10
                    gravity = Gravity.TOP
                    inputType = android.text.InputType.TYPE_CLASS_TEXT or
                        android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                        android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                } else {
                    setSingleLine(true)
            }
            }
            form.addView(edit, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            return edit
        }
        val name = field("Profile name", existing?.name.orEmpty())
        val agent = field("Agent: ${SessionKind.menuOrder.joinToString { it.name }}", existing?.agent ?: "OPENCODE")
        val project = field("Absolute project folder (e.g. /root/projects/app)", existing?.projectPath ?: "/root")
        val model = field("Model (optional; Grok, FreeBuff and Shell use CLI defaults)", existing?.model.orEmpty())
        val instructions = field("Persistent project instructions", existing?.instructions.orEmpty(), true)
        AlertDialog.Builder(this)
            .setTitle(if (existing == null) "Create agent profile" else "Edit agent profile")
            .setView(form)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save") { _, _ ->
                val profileName = name.text.toString().trim()
                val agentName = agent.text.toString().trim().uppercase()
                val projectPath = project.text.toString().trim()
                if (profileName.isBlank() || SessionKind.entries.none { it.name == agentName } ||
                    !projectPath.startsWith("/") || projectPath.contains("\n") || projectPath.contains("\r")) {
                    Toast.makeText(this, "Enter a name, a supported agent and an absolute project path.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                val modelValue = model.text.toString().trim()
                AgentProfileRules.modelError(SessionKind.fromPreference(agentName), modelValue)?.let { message ->
                    model.error = message
                    Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                val profile = AgentProfile(
                    id = existing?.id ?: java.util.UUID.randomUUID().toString(),
                    name = profileName,
                    agent = agentName,
                    projectPath = projectPath,
                    model = modelValue,
                    instructions = instructions.text.toString(),
                )
                agentProfiles.save(profile)
                agentProfiles.activeId = profile.id
                Toast.makeText(this, "Profile saved on this device", Toast.LENGTH_SHORT).show()
                showAgentProfilesDialog()
            }
            .show()
    }

    private fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

    /** Applies a profile's instruction block without deleting user-authored AGENTS.md content. */
    private fun profileLaunchCommand(profile: AgentProfile, instructionsPath: String): String {
        val commands = ArrayList<String>()
        val claude = if (profile.agent == "CLAUDE") "1" else "0"
        // LaunchBuilder already validated and selected the project directory.
        commands += "/usr/bin/python3 -I /usr/local/bin/clydevibe-profile-instructions ${shellQuote(instructionsPath)} $claude || exit 1"
        commands += "rm -f ${shellQuote(instructionsPath)} || exit 1"
        val kind = SessionKind.fromPreference(profile.agent)
        val agentCommand = kind.initCmd ?: "bash -l"
        val args = if (profile.model.isBlank() || !kind.supportsModelFlag) "" else " --model ${shellQuote(profile.model)}"
        commands += "exec $agentCommand$args"
        return commands.joinToString("; ")
    }

    private fun openDeviceSettings() {
        val intents = listOf(
            Intent(Settings.ACTION_BLUETOOTH_SETTINGS),
            Intent(Settings.ACTION_WIRELESS_SETTINGS),
            Intent(Settings.ACTION_SETTINGS),
        )
        for (intent in intents) {
            try {
                startActivity(intent)
                return
            } catch (_: Exception) {}
        }
    }

    private fun openAdbSettings() {
        try {
            startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
        } catch (_: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            } catch (_: Exception) {}
        }
    }

    private fun showExternalDevices() {
        val manager = service?.externalDevices
        if (manager == null) {
            Toast.makeText(this, "Device bridge is starting…", Toast.LENGTH_SHORT).show()
            return
        }
        if (Build.VERSION.SDK_INT >= 31) {
            val required = arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
            if (required.any { checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED }) {
                requestPermissions(required, REQUEST_BLUETOOTH_CONNECT)
                return
            }
        }

        val usb = manager.usbDevices()
        val bluetooth = manager.bluetoothDevices()
        val labels = ArrayList<String>()
        val actions = ArrayList<() -> Unit>()
        labels.add("Disconnect current device")
        actions.add { manager.disconnect(); refreshExternalDeviceStatus() }
        usb.forEach { device ->
            labels.add("USB ${manager.usbDriverName(device)}: ${device.productName ?: "serial device"}")
            actions.add { manager.requestUsbPermission(device); refreshExternalDeviceStatus() }
        }
        bluetooth.forEach { device ->
            labels.add("Bluetooth SPP: ${device.name ?: device.address}")
            actions.add {
                if (manager.connectBluetooth(device.address)) {
                    Toast.makeText(this, "Connecting to ${device.name ?: device.address}…", Toast.LENGTH_SHORT).show()
                } else refreshExternalDeviceStatus()
            }
        }
        labels.add("USB permission bridge status (Linux shell)")
        actions.add { showUsbPermissionBridgeStatus() }
        labels.add("Scan for BLE UART / OBD-II adapters")
        actions.add { scanBleAdapters() }
        if (usb.isEmpty()) labels.add("USB: no devices found")
        if (bluetooth.isEmpty()) labels.add("Bluetooth: no paired devices found")

        AlertDialog.Builder(this)
            .setTitle("External devices")
            .setMessage("${manager.status()}\n\nBluetooth supports paired SPP plus BLE UART adapters. USB serial support uses chipset drivers for FTDI, CP210x, CH34x, PL2303, CDC-ACM, and others. Linux/PRoot sessions can inspect/request Android USB permission with `clydevibe-usb list|status|request VID:PID` (Android system dialog still required); serial data remains on localhost 35001 after approval. Use `clydevibe-device` in OpenCode or a shell for the data bridge.")
            .setItems(labels.toTypedArray()) { _, index ->
                if (index in actions.indices) actions[index]()
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun scanBleAdapters() {
        val manager = service?.externalDevices ?: return
        if (Build.VERSION.SDK_INT >= 31) {
            val required = arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
            if (required.any { checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED }) {
                requestPermissions(required, REQUEST_BLUETOOTH_CONNECT)
                return
            }
        } else if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), REQUEST_BLE_SCAN)
            return
        }

        Toast.makeText(this, "Scanning for BLE serial adapters…", Toast.LENGTH_SHORT).show()
        manager.scanBleDevices { devices ->
            if (devices.isEmpty()) {
                Toast.makeText(this, "No BLE devices found. Ensure the adapter is powered and nearby.", Toast.LENGTH_LONG).show()
                return@scanBleDevices
            }
            val labels = devices.map { "${it.name} (${it.rssi} dBm) · ${it.address}" }.toTypedArray()
            AlertDialog.Builder(this)
                .setTitle("BLE serial devices")
                .setItems(labels) { _, index ->
                    val device = devices[index]
                    if (manager.connectBle(device.address)) {
                        Toast.makeText(this, "Connecting to ${device.name}…", Toast.LENGTH_SHORT).show()
                    }
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun refreshExternalDeviceStatus() {
        val status = service?.externalDevices?.status() ?: "Device bridge unavailable"
        Toast.makeText(this, status, Toast.LENGTH_LONG).show()
    }

    private fun showUsbPermissionBridgeStatus() {
        val manager = service?.externalDevices
        if (manager == null) {
            Toast.makeText(this, "Device bridge is starting…", Toast.LENGTH_SHORT).show()
            return
        }
        val detail = StringBuilder()
        detail.append(manager.status())
        detail.append("\n\nLinux/PRoot permission control (localhost ")
        detail.append(dev.clydevibe.external.UsbPermissionBridgePolicy.PORT)
        detail.append("):\n")
        val usb = manager.usbDevices()
        if (usb.isEmpty()) {
            detail.append("No USB serial devices detected.\n")
        } else {
            usb.forEach { device ->
                detail.append("• ")
                detail.append(dev.clydevibe.external.UsbPermissionBridgePolicy.deviceId(device))
                detail.append(" ")
                detail.append(device.productName ?: "USB device")
                detail.append(" [")
                detail.append(manager.usbDriverName(device))
                detail.append("]\n")
            }
        }
        detail.append("\nUse in Linux shell: clydevibe-usb list | status VID:PID | request VID:PID")
        detail.append("\nRequest triggers Android's normal USB permission dialog; no permission is bypassed.")
        AlertDialog.Builder(this)
            .setTitle("USB permission bridge")
            .setMessage(detail.toString())
            .setPositiveButton("OK", null)
            .show()
    }

    private fun requestStorage() {
        if (Build.VERSION.SDK_INT >= 30) {
            val settingsIntents = listOf(
                Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName")),
                Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
            )
            var opened = false
            for (settingsIntent in settingsIntents) {
                try {
                    startActivity(settingsIntent)
                    opened = true
                    break
                } catch (_: Exception) {
                    // OEM builds may omit either settings screen; try the next supported action.
                }
            }
            if (!opened) {
                Toast.makeText(this, "This device does not provide the storage-permission settings screen.", Toast.LENGTH_LONG).show()
                return
            }
        } else {
            requestPermissions(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE), 1)
        }
        Toast.makeText(this, "Open a new tab afterwards to see /sdcard", Toast.LENGTH_LONG).show()
    }

    private fun confirmReset() {
        AlertDialog.Builder(this)
            .setTitle("Reset Linux environment?")
            .setMessage("This closes all tabs and deletes everything inside the Linux environment, including your projects in /root and any agent sign-ins. It re-downloads Linux afterwards.")
            .setPositiveButton("Delete and reinstall") { _, _ ->
                service?.sessions?.toList()?.forEach { it.kill() }
                current = null
                termView.session = null
                Thread({
                    try {
                        env.clearInstalled()
                        FileUtil.deleteTree(env.rootfs)
                    } catch (_: Exception) {
                    }
                    runOnUiThread { startInstall() }
                }, "reset").start()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showAbout() {
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.app_name))
            .setMessage(
                "A terminal for coding agents.\n\n" +
                    "Runs Ubuntu Linux in an unprivileged proot container inside this app, with Node.js, " +
                    "Codex CLI, Claude Code and OpenCode installed on first launch.\n\n" +
                    "proot is GPL-2.0-or-later; see NOTICE in the source.",
            )
            .setPositiveButton("OK", null)
            .show()
    }

    private fun shareTerminalText() {
        val emu = current?.emulator ?: return
        val text = synchronized(emu.lock) {
            emu.getText(0, 0, (emu.totalLines() - 1).coerceAtLeast(0), (emu.cols - 1).coerceAtLeast(0))
        }
        if (text.isBlank()) {
            Toast.makeText(this, "Nothing to share", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        try { startActivity(Intent.createChooser(intent, "Share terminal text")) }
        catch (_: Exception) { Toast.makeText(this, "No app can share text", Toast.LENGTH_SHORT).show() }
    }

    private fun exportTerminalTranscript(view: TerminalView = activeTerminalView()) {
        val session = view.session ?: return
        val emulator = session.emulator
        val transcript = synchronized(emulator.lock) {
            val start = (emulator.totalLines() - TerminalService.SCROLLBACK_LINES).coerceAtLeast(0)
            val end = (emulator.totalLines() - 1).coerceAtLeast(start)
            TerminalTranscriptSnapshot.boundedExport(
                emulator.getText(start, 0, end, (emulator.cols - 1).coerceAtLeast(0)),
            )
        }
        if (transcript.isBlank()) {
            Toast.makeText(this, "There is no terminal output to export.", Toast.LENGTH_SHORT).show()
            return
        }
        if (pendingTranscriptExport != null) {
            Toast.makeText(this, "Finish the pending transcript export first.", Toast.LENGTH_SHORT).show()
            return
        }
        val snapshot = runCatching { TerminalTranscriptSnapshot.create(cacheDir, transcript) }.getOrElse {
            Toast.makeText(this, "Could not prepare transcript export.", Toast.LENGTH_LONG).show()
            return
        }
        pendingTranscriptExport = snapshot.name
        val safeName = session.displayTitle.replace(Regex("[^A-Za-z0-9._-]"), "_").take(48).ifBlank { "terminal" }
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "text/plain"
            putExtra(Intent.EXTRA_TITLE, "clydevibe-$safeName-transcript.txt")
        }
        runCatching { startActivityForResult(intent, REQUEST_EXPORT_TRANSCRIPT) }.onFailure {
            pendingTranscriptExport = null
            snapshot.delete()
            Toast.makeText(this, "Could not open document picker.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun addTerminalBookmark(view: TerminalView = activeTerminalView()) {
        val session = view.session ?: return
        if (session.emulator.altScreen) {
            Toast.makeText(this, "Bookmarks are unavailable while a full-screen terminal app owns the display.", Toast.LENGTH_LONG).show()
            return
        }
        val label = EditText(this).apply {
            hint = "e.g. Build failure, migration step, agent output"
            setSingleLine(true)
            setPadding((16 * dp).toInt(), (10 * dp).toInt(), (16 * dp).toInt(), (10 * dp).toInt())
        }
        AlertDialog.Builder(this)
            .setTitle("Bookmark terminal position")
            .setView(label)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save") { _, _ ->
                val position = view.visibleTopBookmarkPosition()
                val accepted = service?.addTerminalBookmark(session, label.text.toString(), position.first, position.second) == true
                Toast.makeText(this, if (accepted) "Terminal bookmark saved." else "Enter a bookmark label.", Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun showTerminalBookmarks(view: TerminalView = activeTerminalView()) {
        val session = view.session ?: return
        val bookmarks = synchronized(session.bookmarks) { session.bookmarks.toList().asReversed() }
        if (bookmarks.isEmpty()) {
            Toast.makeText(this, "No bookmarks for this terminal session.", Toast.LENGTH_SHORT).show()
            return
        }
        val emulator = session.emulator
        fun bookmarkRetained(bookmark: dev.clydevibe.term.TerminalBookmark): Boolean =
            synchronized(emulator.lock) {
                TerminalBookmarkRules.currentLineIndex(
                    bookmark.lineSerial, emulator.totalPushed, emulator.historySize(), emulator.totalLines()
                ) != null
            }
        val labels = bookmarks.map { bookmark ->
            val staleSession = !TerminalBookmarkRules.belongsToSession(bookmark, session.startedAtMs)
            val expired = !staleSession && !bookmarkRetained(bookmark)
            "${bookmark.label}  ·  line ${bookmark.absoluteLine + 1}" +
                when { staleSession -> "  ·  previous session"; expired -> "  ·  expired"; else -> "" }
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Terminal bookmarks")
            .setItems(labels) { _, index ->
                val bookmark = bookmarks[index]
                if (!TerminalBookmarkRules.belongsToSession(bookmark, session.startedAtMs) || !bookmarkRetained(bookmark)) {
                    AlertDialog.Builder(this)
                        .setTitle("Bookmark unavailable")
                        .setMessage("This reference belongs to an earlier PTY session or its scrollback line has expired from the ring buffer. It cannot be reopened.")
                        .setPositiveButton("Remove") { _, _ -> service?.removeTerminalBookmark(session, bookmark.id); showTerminalBookmarks(view) }
                        .setNegativeButton("Keep", null)
                        .show()
                } else if (!view.scrollToLineSerial(bookmark.lineSerial)) {
                    Toast.makeText(this, "That scrollback line has expired.", Toast.LENGTH_SHORT).show()
                }
            }
            .setNeutralButton("Clear all") { _, _ ->
                service?.clearTerminalBookmarks(session)
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun copyVisibleScreen(view: TerminalView = termView) {
        val emu = view.session?.emulator ?: return
        val text = synchronized(emu.lock) {
            val start = (emu.totalLines() - emu.rows).coerceAtLeast(0)
            val end = (emu.totalLines() - 1).coerceAtLeast(start)
            emu.getText(start, 0, end, (emu.cols - 1).coerceAtLeast(0))
        }
        if (text.isNotEmpty()) {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("terminal-screen", text))
        }
    }

    private fun confirmCloseAllTabs() {
        val svc = service ?: return
        if (svc.sessions.isEmpty()) return
        AlertDialog.Builder(this)
            .setTitle("Close all tabs?")
            .setMessage("This will stop all running sessions.")
            .setPositiveButton("Close all") { _, _ ->
                suppressAutoOpen = true
                svc.sessions.toList().forEach { svc.closeSession(it) }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    /**
     * Copies a privacy-safe support report. It deliberately excludes terminal output,
     * commands, environment variables, and Linux-home contents.
     */
    private fun copyDiagnostics() {
        val sessions = service?.sessions.orEmpty()
        val active = sessions.count { it.isRunning }
        val version = try {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, 0).versionName ?: "unknown"
        } catch (_: Exception) { "unknown" }
        val abi = try { env.arch } catch (_: Exception) { Build.SUPPORTED_ABIS.joinToString() }
        val terminalSize = current?.let { session ->
            synchronized(session.emulator.lock) { "${session.emulator.cols}x${session.emulator.rows}" }
        } ?: "none"
        val report = buildString {
            appendLine("ClydeVibe diagnostics")
            appendLine("App version: $version")
            appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("ABI: $abi")
            appendLine("Sessions: ${sessions.size} total, $active running")
            appendLine("Current terminal size: $terminalSize")
            appendLine("Current session kind: ${current?.kind?.name ?: "none"}")
            appendLine("External devices: ${service?.externalDevices?.status() ?: "unavailable"}")
            appendLine("Keep CPU awake: ${env.keepAwake}")
            appendLine("Keep screen on: ${env.keepScreenOn}")
            appendLine()
            appendLine("Privacy: this report contains device/app state only; no terminal text, commands, tokens, or credentials.")
        }
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("ClydeVibe diagnostics", report))
        Toast.makeText(this, "Privacy-safe diagnostics copied", Toast.LENGTH_SHORT).show()
    }

    private fun showSessionInfo() {
        val s = current
        val svc = service
        val msg = if (s == null || svc == null) {
            "No active session."
        } else {
            val details = synchronized(s.emulator.lock) {
                val emu = s.emulator
                "Size: ${emu.cols}x${emu.rows}\nHistory lines: ${emu.historySize()}\nMouse mode: ${emu.mouseMode}\nAlt screen: ${emu.altScreen}"
            }
            "Tab: ${s.title}\nKind: ${s.kind.label}\nRunning: ${s.isRunning}\nExit code: ${s.exitCode ?: "-"}\n$details\nFont size: ${"%.1f".format(env.fontSizeSp)}sp\n${svc.externalDevices?.status() ?: "Device bridge unavailable"}"
        }
        AlertDialog.Builder(this)
            .setTitle("Session info")
            .setMessage(msg)
            .setPositiveButton("Copy") { _, _ ->
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("session-info", msg))
            }
            .setNegativeButton("Close", null)
            .show()
    }

    // =========================================================================================
    // TerminalSession.Listener
    // =========================================================================================

    override fun onSessionChanged(s: TerminalSession) {
        if (s === current) {
            termView.onSessionChanged()
            updateStatusBar()
        }
        if (s === splitSession) splitTerminalView?.onSessionChanged()
        if (s === quotaWatchSource && android.os.SystemClock.elapsedRealtime() - quotaWatchLastCheckElapsed >= 500L) refreshQuotaWatch()
    }

    override fun onSessionTitle(s: TerminalSession) {
        refreshTabs()
        if (s === splitSession) splitPaneTitle?.text = "SPLIT  ·  ${s.kind.label}  ·  ${s.displayTitle}"
    }

    override fun onSessionBell(s: TerminalSession) {
        if ((s === current || s === splitSession) && env.vibrateOnBell) {
            (if (s === splitSession) splitTerminalView else termView)?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }

    override fun onSessionClipboard(s: TerminalSession, text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("terminal", text))
        Toast.makeText(this, "Copied to clipboard", Toast.LENGTH_SHORT).show()
    }

    override fun onSessionOpenUrl(s: TerminalSession, url: String) = confirmOpenUrl(url)

    override fun onSessionFinished(s: TerminalSession, exitCode: Int) {
        if (s === quotaWatchSource) clearQuotaWatch()
        if (s === splitSession) setSplitTerminalSession(null)
        finishGitOperation(s, exitCode)
        if (env.speakAgentCompletions && isAgentSession(s)) {
            val outcome = if (exitCode == 0) "finished successfully" else "finished with exit code $exitCode"
            VoiceFeedback.speak(this, "${s.kind.label} session $outcome.")
        }
        val svc = service
        if (s === current) Toast.makeText(this, "${s.title} exited ($exitCode)", Toast.LENGTH_SHORT).show()
        if (s === current) {
            current = svc?.sessions?.lastOrNull { !it.userClosed }
            if (current != null) attachCurrent()
            // Do not automatically respawn a session that exited. In particular, a PRoot
            // startup error can exit immediately; retrying here creates a rapid restart loop
            // that can make the app appear to crash. Keep the terminal visible for inspection
            // and let the user explicitly open a new session.
        }
        refreshTabs()
    }

    // =========================================================================================
    // TerminalView.Callbacks
    // =========================================================================================

    override fun onUrlTapped(url: String) = confirmOpenUrl(url)

    override fun onModifiersChanged() = extraKeys.refresh()

    override fun onFontSizeChanged(sp: Float) {
        env.fontSizeSp = sp
        splitTerminalView?.fontSizeSp = sp
    }

    override fun onCaptureTask(text: String) {
        editInboxEntry(null, TaskIntake.initialDraft(text), fromIntake = true)
    }

    override fun contextActions(view: TerminalView): Set<TerminalContextMenu.Action> = buildSet {
        add(TerminalContextMenu.Action.CAPTURE_TASK)
        add(TerminalContextMenu.Action.FIND_OUTPUT)
        add(TerminalContextMenu.Action.EXPORT_TRANSCRIPT)
        if (service != null) {
            if (view.session?.emulator?.altScreen == false) add(TerminalContextMenu.Action.BOOKMARK)
            add(TerminalContextMenu.Action.SPLIT_PANE)
            add(TerminalContextMenu.Action.CLOSE_SESSION)
        }
    }

    override fun onContextAction(action: TerminalContextMenu.Action, link: String?, view: TerminalView) {
        when (action) {
            TerminalContextMenu.Action.OPEN_LINK -> if (link != null) confirmOpenUrl(link)
            TerminalContextMenu.Action.FIND_OUTPUT -> showFindDialog(view)
            TerminalContextMenu.Action.BOOKMARK -> addTerminalBookmark(view)
            TerminalContextMenu.Action.EXPORT_TRANSCRIPT -> exportTerminalTranscript(view)
            TerminalContextMenu.Action.SPLIT_PANE -> showSplitTerminalDialog()
            TerminalContextMenu.Action.CLOSE_SESSION -> {
                val target = view.session ?: return
                AlertDialog.Builder(this)
                    .setTitle("Close " + target.displayTitle + "?")
                    .setMessage("The terminal process in this pane will be stopped.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Close") { _, _ -> service?.closeSession(target) }
                    .show()
            }
            else -> Unit
        }
    }

    private fun confirmOpenUrl(url: String) {
        if (!(url.startsWith("https://") || url.startsWith("http://"))) return
        AlertDialog.Builder(this)
            .setTitle("Open link?")
            .setMessage(url)
            .setPositiveButton("Open") { _, _ ->
                try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                catch (_: Exception) { Toast.makeText(this, "No app can open this link", Toast.LENGTH_SHORT).show() }
            }
            .setNeutralButton("Copy") { _, _ ->
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("url", url))
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}

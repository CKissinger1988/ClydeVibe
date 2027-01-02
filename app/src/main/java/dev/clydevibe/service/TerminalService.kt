package dev.clydevibe.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Binder
import android.os.IBinder
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import dev.clydevibe.MainActivity
import dev.clydevibe.R
import dev.clydevibe.env.AppEnv
import dev.clydevibe.env.LaunchBuilder
import dev.clydevibe.env.LinuxWorkingDirectory
import dev.clydevibe.env.SessionKind
import dev.clydevibe.env.SessionLaunchAuthority
import dev.clydevibe.external.ExternalDeviceManager
import dev.clydevibe.term.AgentTaskState
import dev.clydevibe.term.AgentTaskHealth
import dev.clydevibe.term.TaskAttentionPolicy
import dev.clydevibe.term.ProviderFailoverPolicy
import dev.clydevibe.term.WorkspaceNamePolicy
import dev.clydevibe.term.WorkspaceAgentOrder
import dev.clydevibe.term.ProviderOrder
import dev.clydevibe.term.PendingProfileTransfer
import dev.clydevibe.term.PortableWorkspaceProfiles
import dev.clydevibe.term.WorkspaceProfileCompatibility
import dev.clydevibe.term.AgentActivityJournal
import dev.clydevibe.term.AgentTaskIdentity
import dev.clydevibe.term.AgentTaskOwnership
import dev.clydevibe.term.OwnershipFailoverGuard
import dev.clydevibe.term.SessionRecoveryPolicy
import dev.clydevibe.term.TerminalBookmark
import dev.clydevibe.term.TerminalBookmarkRules
import dev.clydevibe.term.TerminalSession
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Owns all terminal sessions so they survive the Activity being closed or killed for memory,
 * and keeps the process alive (foreground service + optional partial wake lock) while an agent
 * is working in the background.
 */
class TerminalService : Service(), TerminalSession.Listener {

    inner class LocalBinder : Binder() {
        val service: TerminalService get() = this@TerminalService
    }

    companion object {
        const val ACTION_EXIT = "dev.clydevibe.EXIT"
        private const val CHANNEL = "sessions"
        private const val NOTIF_ID = 1
        private const val ATTENTION_ID = 17
        private const val ATTENTION_CHANNEL = "task_attention"
        const val SCROLLBACK_LINES = 5000
        private const val TAG = "ClydeVibe.Service"
    }

    internal var agentBudgets: AgentBudgetMonitor? = null
        private set

    private val attentionPrefs by lazy { TaskAttentionPreferences(this) }
    internal var attentionKeys: Map<String, TaskAttentionPolicy.Event> = emptyMap()
        private set
    internal var attentionSettings = TaskAttentionPolicy.Settings()
        private set
    internal var onAttentionChanged: (() -> Unit)? = null
    private val attentionHandler = Handler(Looper.getMainLooper())
    private val attentionTick = object : Runnable {
        override fun run() {
            refreshTaskAttention()
            agentBudgets?.tick()
            attentionHandler.postDelayed(this, 60_000L)
        }
    }

    /** Runs only while the existing service is alive; no additional wake lock or service start. */
    internal fun refreshTaskAttention() {
        try {
            val manager = getSystemService(NotificationManager::class.java)
            dev.clydevibe.term.TaskInboxStore.advanceRepeats(this, System.currentTimeMillis(), java.time.ZoneId.systemDefault(), dueOnly = true)
            val settings = attentionPrefs.load()
            val now = System.currentTimeMillis()
            val keys = mutableMapOf<String, TaskAttentionPolicy.Event>()
            fun collect(profile: String?, revision: Long, state: AgentTaskState, available: Boolean) {
                val identity = AgentTaskIdentity.create(profile, revision) ?: return
                val event = TaskAttentionPolicy.event(AgentTaskHealth.evaluate(state, available, revision, now)) ?: return
                if (event in settings.events) keys["$identity:${event.name}"] = event
            }
            if (settings.events.isNotEmpty()) {
                sessions.filter { it.taskTitle != null && !it.userClosed }.forEach {
                    collect(stableSessionProfileId(it), it.taskUpdatedAtMs, it.taskState, it.isRunning)
                }
                recoveryProfiles().filter { it.taskTitle != null }.forEach {
                    collect(it.id, it.taskUpdatedAtMs, it.taskState, false)
                }
            }
            if (TaskAttentionPolicy.Event.DECISION in settings.events) {
                dev.clydevibe.term.TaskInboxStore.load(this)?.filter {
                    TaskAttentionPolicy.awaitsDecision(it.state)
                }?.forEach {
                    keys["inbox:${it.id}:${it.updatedAt}:${TaskAttentionPolicy.Event.DECISION.name}"] = TaskAttentionPolicy.Event.DECISION
                }
            }
            val clock = java.util.Calendar.getInstance()
            val minute = clock.get(java.util.Calendar.HOUR_OF_DAY) * 60 + clock.get(java.util.Calendar.MINUTE)
            val visibleKeys = if (settings.quiet(minute)) emptyMap() else keys.toMap()
            if (attentionKeys != visibleKeys || attentionSettings != settings) {
                attentionKeys = visibleKeys
                attentionSettings = settings
                onAttentionChanged?.invoke()
            }
            val androidKeys = TaskAttentionPolicy.androidKeys(keys, settings)
            val androidEnabled = settings.events.any {
                TaskAttentionPolicy.Surface.ANDROID in settings.routesFor(it)
            }
            // Create the second channel only after explicit Android opt-in.
            if (androidEnabled && manager.getNotificationChannel(ATTENTION_CHANNEL) == null) {
                manager.createNotificationChannel(NotificationChannel(ATTENTION_CHANNEL, "Task attention",
                    NotificationManager.IMPORTANCE_DEFAULT))
            }
            val allowed = androidEnabled && !settings.quiet(minute) &&
                manager.areNotificationsEnabled() &&
                manager.getNotificationChannel(ATTENTION_CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
            val change = TaskAttentionPolicy.transition(androidKeys, attentionPrefs.delivered(), allowed)
            if (change.cancel) manager.cancel(ATTENTION_ID)
            if (change.post) {
                val open = PendingIntent.getActivity(this, 17, Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
                manager.notify(ATTENTION_ID, Notification.Builder(this, ATTENTION_CHANNEL)
                    .setSmallIcon(R.drawable.ic_stat_term).setContentTitle("ClydeVibe task review")
                    .setContentText("Open Agent operations to review task board or inbox.")
                    .setContentIntent(open).setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE)
                    .build())
            }
            attentionPrefs.recordDelivered(change.retained)
        } catch (e: Exception) {
            Log.w(TAG, "Task attention notification unavailable", e)
        }
    }

    private val binder = LocalBinder()
    private lateinit var env: AppEnv
    private lateinit var externalDevicesInternal: ExternalDeviceManager
    /** Read-only bridge access for the Activity; null until service initialization succeeds. */
    val externalDevices: ExternalDeviceManager?
        get() = if (::externalDevicesInternal.isInitialized) externalDevicesInternal else null
    private var wakeLock: PowerManager.WakeLock? = null
    /** Non-null when core service initialization failed; surfaced to the bound Activity. */
    var startupFailure: Throwable? = null
        private set
    private var nextId = 1
    private data class CompletedSession(val startedAtMs: Long, val exitCode: Int)
    private val completedSessions = LinkedHashMap<Int, CompletedSession>()
    private val completedSessionsLock = Any()

    private val workspacePrefs by lazy { getSharedPreferences("terminal_workspaces", MODE_PRIVATE) }
    private val stagedInstructions = mutableMapOf<TerminalSession, java.io.File>()
    private val sessionProfileIds = mutableMapOf<TerminalSession, String>()
    private val activityPrefs by lazy { getSharedPreferences("agent_activity_journal", MODE_PRIVATE) }

    internal fun agentActivityEvents(): List<AgentActivityJournal.Event> =
        AgentActivityJournal.decode(activityPrefs.getString("events", "").orEmpty())

    /** Listen only while the metadata timeline is visible. No terminal text is observed. */
    internal fun observeAgentActivity(onChanged: () -> Unit): AutoCloseable {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "events" || key == null) onChanged()
        }
        activityPrefs.registerOnSharedPreferenceChangeListener(listener)
        return AutoCloseable { activityPrefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    internal fun clearAgentActivity() {
        activityPrefs.edit().remove("events").apply()
    }

    private fun recordAgentEvent(event: AgentActivityJournal.Event) {
        if (!AgentActivityJournal.isAgent(event.kind)) return
        val updated = AgentActivityJournal.append(agentActivityEvents(), event)
        activityPrefs.edit().putString("events", AgentActivityJournal.encode(updated)).apply()
    }

    private fun recordAgentEvent(
        session: TerminalSession,
        type: AgentActivityJournal.Type,
        exitCode: Int? = null,
        link: AgentActivityJournal.TaskLink? = null,
    ) {
        val now = System.currentTimeMillis()
        val processId = session.observedProcessId.takeIf { it > 0 }
        val processStartTicks = session.observedProcessStartTicks.takeIf { processId != null }
        recordAgentEvent(AgentActivityJournal.Event(
            now, session.kind, type, session.id, sessionProfileIds[session], session.taskState,
            exitCode, if (exitCode != null) (now - session.startedAtMs).coerceAtLeast(0L) else null,
            processId, processId?.let { session.isRunning }, processStartTicks, link,
        ))
    }

    /** Record only reviewed handoff metadata, not checkpoint text, commands, or provider responses. */
    internal fun recordHandoffEvent(
        session: TerminalSession, type: AgentActivityJournal.Type,
        peer: SessionKind? = null, failure: ProviderFailoverPolicy.FailureClass? = null,
    ) {
        if (session !in sessions || session.userClosed || !AgentActivityJournal.isAgent(session.kind)) return
        val revision = AgentTaskIdentity.create(stableSessionProfileId(session), session.taskUpdatedAtMs)
        val lineage = taskLineageId(session)
        val link = if (revision != null && lineage != null) AgentActivityJournal.TaskLink(revision, lineage, peer, failure) else null
        if (link != null || type == AgentActivityJournal.Type.TASK_UPDATED) recordAgentEvent(session, type, link = link)
    }

    /** Moves logical workspace metadata; never restarts or writes to the agent PTY. */
    fun moveSessionToWorkspace(session: TerminalSession, name: String): Boolean {
        if (session !in sessions || session.userClosed) return false
        val normalized = WorkspaceNamePolicy.normalize(name) ?: return false
        if (session.workspaceName == normalized) return true
        // Preserve legacy remote recovery classification when changing its logical group.
        session.remoteLaunchRequiresReview = SessionRecoveryPolicy.needsRemoteReconnect(
            session.remoteLaunchRequiresReview, session.workspaceName, session.displayTitle)
        session.workspaceName = normalized
        rememberWorkspace(normalized)
        saveSessionProfile(session)
        recordAgentEvent(session, AgentActivityJournal.Type.WORKSPACE_MOVED)
        notifySessionsChanged()
        return true
    }

    /**
     * Persist launch metadata, not process state. Android can kill the app's PTYs; when the
     * service is next opened we create fresh sessions in the same workspace and agent mode.
     * No terminal output, environment variables, or credentials are stored here.
     */
    private fun persistSessionProfile(session: TerminalSession, profileId: String = UUID.randomUUID().toString()) {
        val bookmarkArray = JSONArray()
        synchronized(session.bookmarks) {
            session.bookmarks.takeLast(TerminalBookmarkRules.MAX_BOOKMARKS).forEach { bookmark ->
                bookmarkArray.put(JSONObject()
                    .put("id", bookmark.id)
                    .put("label", bookmark.label)
                    .put("absoluteLine", bookmark.absoluteLine)
                    .put("lineSerial", bookmark.lineSerial)
                    .put("createdAtMs", bookmark.createdAtMs)
                    .put("sessionStartedAtMs", bookmark.sessionStartedAtMs))
            }
        }
        val profiles = (workspacePrefs.getStringSet("session_profiles", emptySet()) ?: emptySet()).toMutableSet()
        profiles.removeAll { raw ->
            runCatching { JSONObject(raw).optString("id") == profileId }.getOrDefault(false)
        }
        profiles.add(
            JSONObject()
                .put("id", profileId)
                .put("kind", session.kind.name)
                .put("workingDirectory", session.workingDirectory)
                .put("cols", session.emulator.cols)
                .put("rows", session.emulator.rows)
                .put("customName", session.customName ?: "")
                .put("workspaceName", session.workspaceName)
                .put("remoteLaunchRequiresReview", session.remoteLaunchRequiresReview)
                .put("remoteProjectPath", session.remoteProjectPath ?: "")
                .put("remoteProfileBinding", session.remoteProfileBinding ?: "")
                .put("taskTitle", session.taskTitle ?: "")
                .put("taskState", session.taskState.name)
                .put("taskNotes", session.taskNotes ?: "")
                .put("taskUpdatedAtMs", session.taskUpdatedAtMs)
                .put("taskLineageId", session.taskLineageId ?: "")
                .put("bookmarks", bookmarkArray)
                .toString(),
        )
        workspacePrefs.edit().putStringSet("session_profiles", profiles).apply()
        sessionProfileIds[session] = profileId
    }

    /** Persist user-edited session metadata without storing terminal output or secrets. */
    fun saveSessionProfile(session: TerminalSession) {
        if (session !in sessions) return
        persistSessionProfile(session, sessionProfileIds[session] ?: UUID.randomUUID().toString())
    }

    /** Stable persisted profile identity for task/checkpoint binding across fresh PTYs. */
    fun stableSessionProfileId(session: TerminalSession): String? =
        if (session in sessions && !session.userClosed) sessionProfileIds[session] else null

    /** Only running, tracked in-progress sessions are active owners. All updates occur on the UI thread. */
    private fun taskAssignments(): List<AgentTaskOwnership.Assignment> =
        sessions.mapNotNull { session ->
            val profile = stableSessionProfileId(session) ?: return@mapNotNull null
            AgentTaskOwnership.Assignment(profile, taskLineageId(session), session.taskState,
                session.isRunning && !session.userClosed)
        }

    internal fun activeTaskOwners(lineage: String?): Set<String> =
        AgentTaskOwnership.owners(taskAssignments(), lineage)

    /** Read-only failover evidence bound to this exact active session, profile and task revision. */
    internal fun ownershipFailoverState(
        source: TerminalSession,
        ownerPausedFailover: Boolean,
        nowMs: Long = System.currentTimeMillis(),
    ): OwnershipFailoverGuard.OwnershipState? {
        if (source !in sessions || source.userClosed || !source.isRunning) return null
        return AgentTaskOwnership.failoverState(
            stableSessionProfileId(source), taskLineageId(source), source.taskUpdatedAtMs,
            nowMs, taskAssignments(), ownerPausedFailover,
        )
    }

    /** Local task lineage stays stable across explicit handoffs and state edits. */
    fun taskLineageId(session: TerminalSession): String? =
        if (session.taskTitle != null && session.taskState != AgentTaskState.IDLE)
            stableSessionProfileId(session)?.let { AgentTaskIdentity.lineage(session.taskLineageId, it, session.taskUpdatedAtMs) }
        else null

    /** Add a metadata-only bookmark at the currently visible terminal position. */
    fun addTerminalBookmark(session: TerminalSession, label: String, absoluteLine: Int, lineSerial: Long): Boolean {
        if (session !in sessions || session.emulator.altScreen) return false
        val normalized = TerminalBookmarkRules.normalizeLabel(label) ?: return false
        synchronized(session.bookmarks) {
            if (session.bookmarks.size >= TerminalBookmarkRules.MAX_BOOKMARKS) session.bookmarks.removeAt(0)
            session.bookmarks.add(
                TerminalBookmark(UUID.randomUUID().toString(), normalized, absoluteLine.coerceAtLeast(0),
                    lineSerial.coerceAtLeast(0L), System.currentTimeMillis(), session.startedAtMs)
            )
        }
        saveSessionProfile(session)
        return true
    }

    fun clearTerminalBookmarks(session: TerminalSession) {
        synchronized(session.bookmarks) { session.bookmarks.clear() }
        saveSessionProfile(session)
    }

    fun removeTerminalBookmark(session: TerminalSession, bookmarkId: String) {
        synchronized(session.bookmarks) { session.bookmarks.removeAll { it.id == bookmarkId } }
        saveSessionProfile(session)
    }

    /** Update task tracking without touching the agent's PTY process or output. */
    fun updateAgentTask(
        session: TerminalSession,
        title: String?,
        state: AgentTaskState,
        notes: String? = null,
        inheritedLineageId: String? = null,
    ): Boolean {
        if (session !in sessions || session.userClosed || !AgentActivityJournal.isAgent(session.kind)) return false
        val normalizedTitle = title?.trim()?.take(160)?.takeIf { it.isNotEmpty() }
            ?.takeUnless { state == AgentTaskState.IDLE }
        val oldRevision = session.taskUpdatedAtMs
        val now = System.currentTimeMillis().coerceAtLeast(0L)
        val revision = if (oldRevision in now until Long.MAX_VALUE) oldRevision + 1 else now
        val lineage = AgentTaskIdentity.forUpdate(
            taskLineageId(session), session.taskTitle, normalizedTitle,
            stableSessionProfileId(session), revision, inheritedLineageId,
        )
        // Claim before altering task metadata; never dispatch to a conflicting owner.
        if (normalizedTitle != null && state == AgentTaskState.IN_PROGRESS &&
            !AgentTaskOwnership.canClaim(taskAssignments(), stableSessionProfileId(session), lineage, session.isRunning)) {
            return false
        }
        if (normalizedTitle == null) {
            session.taskTitle = null
            session.taskState = AgentTaskState.IDLE
            session.taskNotes = null
        } else {
            session.taskTitle = normalizedTitle
            session.taskState = state
            session.taskNotes = notes?.trim()?.take(500)?.takeIf { it.isNotEmpty() }
        }
        session.taskUpdatedAtMs = revision
        session.taskLineageId = lineage
        saveSessionProfile(session)
        if (session.taskTitle != null) recordHandoffEvent(session, AgentActivityJournal.Type.TASK_UPDATED)
        else recordAgentEvent(session, AgentActivityJournal.Type.TASK_UPDATED)
        notifySessionsChanged()
        return true
    }

    /** Restore the primary terminal from its stable launch-profile ID. */
    fun savedActiveSession(): TerminalSession? {
        val profileId = workspacePrefs.getString("active_session_profile_id", null) ?: return null
        return sessions.firstOrNull { sessionProfileIds[it] == profileId && !it.userClosed }
    }

    /** Persist only the selected session profile, never terminal output or credentials. */
    fun setActiveSession(session: TerminalSession?) {
        val profileId = session?.takeIf { it in sessions && !it.userClosed }?.let { sessionProfileIds[it] }
        val editor = workspacePrefs.edit()
        if (profileId.isNullOrBlank()) editor.remove("active_session_profile_id")
        else editor.putString("active_session_profile_id", profileId)
        editor.apply()
    }

    /** Stable profile ID lets a split pane restore the same independent PTY after process death. */
    fun savedSplitSession(): TerminalSession? {
        val profileId = workspacePrefs.getString("split_session_profile_id", null) ?: return null
        return sessions.firstOrNull { sessionProfileIds[it] == profileId && !it.userClosed }
    }

    /** Store only the launch-profile ID; terminal output and credentials are never persisted. */
    fun setSplitSession(session: TerminalSession?) {
        val profileId = session?.takeIf { it in sessions && !it.userClosed }?.let { sessionProfileIds[it] }
        val editor = workspacePrefs.edit()
        if (profileId.isNullOrBlank()) editor.remove("split_session_profile_id")
        else editor.putString("split_session_profile_id", profileId)
        editor.apply()
    }

    private fun removeSessionProfile(session: TerminalSession) {
        val profileId = sessionProfileIds.remove(session) ?: return
        removeProfileId(profileId)
    }

    private fun removeProfileId(profileId: String) {
        val profiles = (workspacePrefs.getStringSet("session_profiles", emptySet()) ?: emptySet())
            .filterNot { raw ->
                runCatching { JSONObject(raw).optString("id") == profileId }.getOrDefault(false)
            }.toSet()
        workspacePrefs.edit().putStringSet("session_profiles", profiles).apply()
        val editor = workspacePrefs.edit()
        if (workspacePrefs.getString("split_session_profile_id", null) == profileId) editor.remove("split_session_profile_id")
        if (workspacePrefs.getString("active_session_profile_id", null) == profileId) editor.remove("active_session_profile_id")
        editor.apply()
    }

    data class RecoveryProfile(val id: String, val kind: SessionKind, val name: String, val workspace: String, val needsRemoteReconnect: Boolean, val remoteProjectPath: String? = null, val manualLaunchRequired: Boolean = false, val workingDirectory: String = "/root",
        val remoteProfileBinding: String? = null, val cols: Int = 80, val rows: Int = 24,
        val taskTitle: String? = null, val taskState: AgentTaskState = AgentTaskState.IDLE,
        val taskUpdatedAtMs: Long = 0L, val taskLineageId: String? = null)

    private fun savedProfiles(): List<JSONObject> =
        (workspacePrefs.getStringSet("session_profiles", emptySet()) ?: emptySet())
            .mapNotNull { runCatching { JSONObject(it) }.getOrNull() }

    private fun profileSummary(profile: JSONObject): RecoveryProfile? {
        val id = profile.optString("id").takeIf { it.isNotBlank() } ?: return null
        val kind = runCatching { SessionKind.valueOf(profile.optString("kind")) }.getOrNull() ?: return null
        val name = profile.optString("customName").take(64).ifBlank { kind.label }
        val workspace = profile.optString("workspaceName").take(48).ifBlank { "Default" }
        return RecoveryProfile(id, kind, name, workspace, SessionRecoveryPolicy.needsRemoteReconnect(
            profile.optBoolean("remoteLaunchRequiresReview", false), workspace, name),
            profile.optString("remoteProjectPath").takeIf { it.isNotBlank() },
            profile.optBoolean("manualLaunchRequired", false), profile.optString("workingDirectory", "/root"),
            profile.optString("remoteProfileBinding").takeIf { it.matches(Regex("[a-f0-9]{64}")) },
            profile.optInt("cols", 80).coerceIn(20, 300), profile.optInt("rows", 24).coerceIn(5, 200),
            profile.optString("taskTitle").take(160).takeIf { it.isNotBlank() },
            AgentTaskState.fromStored(profile.optString("taskState")),
            profile.optLong("taskUpdatedAtMs", 0L).coerceAtLeast(0L),
            AgentTaskIdentity.lineage(profile.optString("taskLineageId"), id, profile.optLong("taskUpdatedAtMs", 0L)))
    }

    /** Saved launch metadata that is not attached to any current PTY. */
    fun recoveryProfiles(): List<RecoveryProfile> = savedProfiles()
        .mapNotNull(::profileSummary)
        .filter { it.id !in sessionProfileIds.values }
        .distinctBy { it.id }
        .sortedWith(compareBy<RecoveryProfile> { it.workspace.lowercase() }.thenBy { it.name.lowercase() })

    /** Main-thread-only atomic metadata move; revalidates the reviewed source and destination. */
    fun movePendingProfiles(ids: Set<String>, source: String, destination: String): Boolean {
        val profiles = workspacePrefs.getStringSet("session_profiles", emptySet()).orEmpty().toSet()
        val result = PendingProfileTransfer.plan(profiles, sessionProfileIds.values.toSet(), ids, source,
            destination, workspaceSummaries().map { it.name }) ?: return false
        val names = savedWorkspaceNames().toMutableSet().apply { add(source); add(destination) }
        workspacePrefs.edit().putStringSet("session_profiles", result.profiles).putStringSet("names", names).apply()
        result.moved.forEach { moved ->
            recordAgentEvent(AgentActivityJournal.Event(System.currentTimeMillis(), moved.kind,
                AgentActivityJournal.Type.WORKSPACE_MOVED, null, moved.id))
        }
        notifySessionsChanged()
        return true
    }

    /** Export a workspace's saved launch types only, including attached terminals. */
    internal fun portableWorkspace(workspace: String, includeSize: Boolean = false): String? {
        if (workspaceSummaries().none { it.name == workspace }) return null
        val profiles = savedProfiles().mapNotNull(::profileSummary).filter { it.workspace == workspace }
        if (profiles.map { it.id }.distinct().size != profiles.size) return null
        return PortableWorkspaceProfiles.encode(profiles.sortedBy { it.id }.map {
            PortableWorkspaceProfiles.Entry(it.kind, it.needsRemoteReconnect,
                if (includeSize && !it.needsRemoteReconnect) PortableWorkspaceProfiles.Size(it.cols, it.rows) else null)
        })
    }

    internal fun previewPortableWorkspace(
        entries: List<PortableWorkspaceProfiles.Entry>,
        workspace: String,
        project: String,
    ): WorkspaceProfileCompatibility.Preview? {
        if (!::env.isInitialized || workspaceSummaries().none { it.name == workspace }) return null
        val installed = runCatching { env.isInstalled() }.getOrDefault(false)
        return WorkspaceProfileCompatibility.inspect(entries, workspace, project, env.rootfs, installed)
    }

    /** Append fresh, inactive launch profiles after rechecking the displayed compatibility. */
    internal fun importPortableWorkspace(
        entries: List<PortableWorkspaceProfiles.Entry>,
        reviewed: WorkspaceProfileCompatibility.Preview,
    ): Boolean {
        if (previewPortableWorkspace(entries, reviewed.workspace, reviewed.project) != reviewed) return false
        val workspace = reviewed.workspace
        val directory = reviewed.project
        val existing = workspacePrefs.getStringSet("session_profiles", emptySet()).orEmpty().toSet()
        val profiles = PortableWorkspaceProfiles.append(existing, entries, workspace, directory) ?: return false
        val names = savedWorkspaceNames().toMutableSet().apply { add(workspace) }
        workspacePrefs.edit().putStringSet("session_profiles", profiles).putStringSet("names", names).apply()
        notifySessionsChanged()
        return true
    }

    fun retryRecoveryProfile(id: String): TerminalSession? {
        if (!::env.isInitialized || recoveryProfiles().none { it.id == id }) return null
        val profile = savedProfiles().firstOrNull { it.optString("id") == id } ?: return null
        return restoreSavedProfile(profile)
    }

    fun forgetRecoveryProfile(id: String): Boolean {
        if (recoveryProfiles().none { it.id == id }) return false
        removeProfileId(id)
        notifySessionsChanged()
        return true
    }

    /** Reopen fresh PTYs from saved launch profiles after an unexpected process death. */
    private fun restoreSavedSessions() {
        savedProfiles().filter(PortableWorkspaceProfiles::allowsAutomaticLaunch).forEach { restoreSavedProfile(it) }
    }

    private fun restoreSavedProfile(profile: JSONObject): TerminalSession? {
        val summary = profileSummary(profile) ?: return null
        if (summary.id in sessionProfileIds.values || summary.needsRemoteReconnect) return null
        val directory = profile.optString("workingDirectory", "/root")
            .takeIf { it.startsWith("/") } ?: "/root"
        val cols = profile.optInt("cols", 80).coerceIn(20, 300)
        val rows = profile.optInt("rows", 24).coerceIn(5, 200)
        return runCatching {
            val session = createSession(
                summary.kind, cols, rows, directory,
                restoredProfileId = summary.id,
                restoredCustomName = profile.optString("customName").take(64).takeIf { it.isNotBlank() },
                restoredWorkspaceName = summary.workspace,
            ) ?: run {
                recordAgentEvent(AgentActivityJournal.Event(System.currentTimeMillis(), summary.kind,
                    AgentActivityJournal.Type.RECOVERY_FAILED, null, summary.id))
                return null
            }
            session.taskTitle = profile.optString("taskTitle").take(160).takeIf { it.isNotBlank() }
            session.taskState = AgentTaskState.fromStored(profile.optString("taskState")).afterProcessRecovery()
            session.taskNotes = profile.optString("taskNotes").take(500).takeIf { it.isNotBlank() }
            session.taskUpdatedAtMs = profile.optLong("taskUpdatedAtMs", 0L).coerceAtLeast(0L)
            session.taskLineageId = if (session.taskTitle != null && session.taskState != AgentTaskState.IDLE)
                AgentTaskIdentity.lineage(profile.optString("taskLineageId"), summary.id, session.taskUpdatedAtMs)
            else null
            session.bookmarks.clear()
            profile.optJSONArray("bookmarks")?.let { savedBookmarks ->
                for (index in 0 until minOf(savedBookmarks.length(), TerminalBookmarkRules.MAX_BOOKMARKS)) {
                    val saved = savedBookmarks.optJSONObject(index) ?: continue
                    val id = saved.optString("id").take(64)
                    val label = TerminalBookmarkRules.normalizeLabel(saved.optString("label")).orEmpty()
                    val line = saved.optInt("absoluteLine", -1)
                    val serial = saved.optLong("lineSerial", -1L)
                    val created = saved.optLong("createdAtMs", 0L)
                    val originalSession = saved.optLong("sessionStartedAtMs", 0L)
                    if (id.isNotBlank() && label.isNotBlank() && line >= 0 && serial >= 0L && created > 0L) {
                        session.bookmarks.add(TerminalBookmark(id, label, line, serial, created, originalSession))
                    }
                }
            }
            saveSessionProfile(session)
            recordAgentEvent(session, AgentActivityJournal.Type.RESTORED)
            notifySessionsChanged()
            session
        }.onFailure { error ->
            Log.w(TAG, "Could not restore saved terminal profile", error)
        }.getOrNull()
    }

    data class WorkspaceSummary(val name: String, val live: Int, val pending: Int)

    /** Include shell sessions and unattached recovery profiles, not just agent tabs. Main-thread only. */
    fun workspaceSummaries(): List<WorkspaceSummary> {
        val running = sessions.filterNot { it.userClosed }
        val pending = recoveryProfiles()
        val names = (savedWorkspaceNames() + running.map { it.workspaceName } + pending.map { it.workspace } +
            WorkspaceNamePolicy.reserved).distinct().sortedBy { it.lowercase() }
        return names.map { name ->
            WorkspaceSummary(name, running.count { it.workspaceName == name }, pending.count { it.workspace == name })
        }
    }

    private fun preferredAgentKey(name: String) = "preferred_agents:$name"

    fun preferredWorkspaceAgents(name: String): List<SessionKind> =
        workspacePrefs.getString(preferredAgentKey(name), null)?.let(ProviderOrder::decode).orEmpty()

    fun savePreferredWorkspaceAgents(name: String, expected: List<SessionKind>, order: List<SessionKind>): Boolean {
        if (workspaceSummaries().none { it.name == name } || !WorkspaceAgentOrder.valid(order) ||
            preferredWorkspaceAgents(name) != expected) return false
        return workspacePrefs.edit().putString(preferredAgentKey(name), ProviderOrder.encode(order)).commit()
    }

    fun createWorkspace(name: String): Boolean {
        val normalized = WorkspaceNamePolicy.normalize(name) ?: return false
        if (workspaceSummaries().any { it.name.equals(normalized, ignoreCase = true) }) return false
        rememberWorkspace(normalized)
        notifySessionsChanged()
        return true
    }

    /** Rename live and unattached launch metadata without touching PTYs, tasks, or bookmarks. */
    fun renameWorkspace(old: String, new: String): Boolean {
        val normalized = WorkspaceNamePolicy.normalize(new) ?: return false
        if (!WorkspaceNamePolicy.canRename(old, normalized, workspaceSummaries().map { it.name })) return false
        val names = savedWorkspaceNames().toMutableSet().apply { remove(old); add(normalized) }
        val profiles = (workspacePrefs.getStringSet("session_profiles", emptySet()) ?: emptySet()).map { raw ->
            runCatching {
                val profile = JSONObject(raw)
                if (profile.optString("workspaceName").ifBlank { "Default" } == old) {
                    val summary = profileSummary(profile)
                    if (summary?.needsRemoteReconnect == true) profile.put("remoteLaunchRequiresReview", true)
                    profile.put("workspaceName", normalized).toString()
                } else raw
            }.getOrDefault(raw)
        }.toSet()
        workspacePrefs.edit().putStringSet("names", names).putStringSet("session_profiles", profiles)
            .putString(preferredAgentKey(normalized), ProviderOrder.encode(preferredWorkspaceAgents(old)))
            .remove(preferredAgentKey(old)).apply()
        sessions.filter { !it.userClosed && it.workspaceName == old }.forEach { session ->
            session.remoteLaunchRequiresReview = SessionRecoveryPolicy.needsRemoteReconnect(
                session.remoteLaunchRequiresReview, old, session.displayTitle)
            session.workspaceName = normalized
            saveSessionProfile(session)
            recordAgentEvent(session, AgentActivityJournal.Type.WORKSPACE_MOVED)
        }
        notifySessionsChanged()
        return true
    }

    /** Forget only an empty custom group; pending launches and terminal metadata are never deleted. */
    fun removeEmptyWorkspace(name: String): Boolean {
        val summaries = workspaceSummaries()
        val selected = summaries.firstOrNull { it.name == name } ?: return false
        if (!WorkspaceNamePolicy.canRemove(name, summaries.map { it.name }, selected.live, selected.pending)) return false
        val names = savedWorkspaceNames().toMutableSet().apply { remove(name) }
        workspacePrefs.edit().putStringSet("names", names).remove(preferredAgentKey(name)).apply()
        notifySessionsChanged()
        return true
    }

    /** Workspace names are durable even when all PTY processes have exited or the app restarts. */
    fun savedWorkspaceNames(): List<String> =
        (workspacePrefs.getStringSet("names", emptySet()) ?: emptySet())
            .filter { it.isNotBlank() }
            .sortedBy { it.lowercase() }

    fun rememberWorkspace(name: String) {
        val normalized = name.trim().take(48)
        if (normalized.isEmpty()) return
        val names = (workspacePrefs.getStringSet("names", emptySet()) ?: emptySet()).toMutableSet()
        if (names.add(normalized)) workspacePrefs.edit().putStringSet("names", names).apply()
    }

    /** Main-thread only. */
    val sessions = ArrayList<TerminalSession>()

    /** Exit status for recently completed PTYs, retained briefly for workflows that outlive a tab. */
    fun completedSessionExitCode(sessionId: Int, startedAtMs: Long): Int? =
        synchronized(completedSessionsLock) {
            completedSessions[sessionId]?.takeIf { it.startedAtMs == startedAtMs }?.exitCode
        }

    /** The visible Activity, if any. Receives every session callback after the service has handled it. */
    var uiListener: TerminalSession.Listener? = null
    var onSessionsChanged: (() -> Unit)? = null
    var onExitRequested: (() -> Unit)? = null
    private val additionalUiListeners = linkedSetOf<TerminalSession.Listener>()
    private val additionalSessionObservers = linkedSetOf<() -> Unit>()

    fun addUiListener(listener: TerminalSession.Listener) {
        additionalUiListeners.add(listener)
    }

    fun removeUiListener(listener: TerminalSession.Listener) {
        additionalUiListeners.remove(listener)
    }

    fun addSessionsObserver(observer: () -> Unit) {
        additionalSessionObservers.add(observer)
        observer()
    }

    fun removeSessionsObserver(observer: () -> Unit) {
        additionalSessionObservers.remove(observer)
    }

    private fun notifySessionsChanged() {
        onSessionsChanged?.invoke()
        additionalSessionObservers.toList().forEach { it.invoke() }
    }

    private fun dispatchUi(block: (TerminalSession.Listener) -> Unit) {
        uiListener?.let(block)
        additionalUiListeners.toList().forEach(block)
    }

    override fun onCreate() {
        super.onCreate()
        try {
            // Treat notification setup and foreground promotion as startup too: either can
            // fail on an OEM build, and must not escape onCreate and kill the process.
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, getString(R.string.notif_channel), NotificationManager.IMPORTANCE_LOW),
            )
            startForeground(NOTIF_ID, buildNotification())

            env = AppEnv(this)
            agentBudgets = AgentBudgetMonitor(this, env)
            restoreSavedSessions()
            dev.clydevibe.ui.TaskRepeatScheduler.sync(this)
            attentionHandler.post(attentionTick)
        } catch (e: Exception) {
            startupFailure = e
            Log.e(TAG, "Core terminal service initialization failed", e)
            return
        } catch (e: LinkageError) {
            startupFailure = e
            Log.e(TAG, "Core service dependency failed during initialization", e)
            return
        }

        // USB/Bluetooth is optional. A broken or unsupported adapter stack must not prevent
        // the core terminal from opening; leave the bridge unavailable and report a warning.
        try {
            externalDevicesInternal = ExternalDeviceManager(this)
            externalDevicesInternal.start()
        } catch (e: Exception) {
            Log.w(TAG, "External-device bridge unavailable; terminal remains usable", e)
        } catch (e: LinkageError) {
            Log.w(TAG, "External-device native dependency unavailable; terminal remains usable", e)
        }
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_EXIT) exitAll()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        attentionHandler.removeCallbacks(attentionTick)
        agentBudgets?.close()
        agentBudgets = null
        runCatching { getSystemService(NotificationManager::class.java).cancel(ATTENTION_ID) }
        releaseWakeLock()
        try {
            if (::externalDevicesInternal.isInitialized) externalDevicesInternal.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Error while stopping external-device bridge", e)
        } finally {
            super.onDestroy()
        }
    }

    fun createSession(kind: SessionKind, cols: Int, rows: Int, workingDirectory: String = "/root", restoredProfileId: String? = null, restoredCustomName: String? = null, restoredWorkspaceName: String? = null, remoteLaunchRequiresReview: Boolean = false, profileInstructions: String? = null,
        profileCommand: ((String) -> String)? = null,
    ): TerminalSession? {
        var staged: java.io.File? = null
        val spec = try {
            // Keep private instructions out of process arguments, terminal history and logs.
            val command = profileCommand?.let { build ->
                val shared = java.io.File(env.rootfs, "tmp")
                require(shared.canonicalFile == java.io.File(env.rootfs.canonicalFile, "tmp"))
                require(shared.isDirectory || shared.mkdirs())
                val file = java.io.File.createTempFile("profile-", ".txt", shared)
                staged = file
                file.writeText(requireNotNull(profileInstructions))
                build("/dev/shm/${file.name}")
            }
            LaunchBuilder.build(env, kind, workingDirectory, command)
        } catch (e: Exception) {
            staged?.delete()
            Log.e(TAG, "Could not build launch command for $kind", e)
            return null
        }
        val s = TerminalSession(nextId++, kind, spec, cols, rows, SCROLLBACK_LINES, this)
        s.workingDirectory = LinuxWorkingDirectory.resolve(env.rootfs, workingDirectory)
        s.customName = restoredCustomName
        s.workspaceName = restoredWorkspaceName ?: "Default"
        s.restoredFromProfile = restoredProfileId != null
        s.remoteLaunchRequiresReview = remoteLaunchRequiresReview
        if (!s.start()) {
            staged?.delete()
            return null
        }
        staged?.let { stagedInstructions[s] = it }
        sessions.add(s)
        // Restore all saved task/bookmark metadata before replacing the persisted profile.
        if (restoredProfileId != null) sessionProfileIds[s] = restoredProfileId
        else {
            persistSessionProfile(s)
            recordAgentEvent(s, AgentActivityJournal.Type.STARTED)
        }
        acquireWakeLockIfWanted()
        updateNotification()
        notifySessionsChanged()
        return s
    }

    fun closeSession(s: TerminalSession) = s.kill(userInitiated = true)

    fun exitAll() {
        sessions.toList().forEach { it.kill() }
        workspacePrefs.edit().remove("session_profiles").remove("split_session_profile_id").remove("active_session_profile_id").apply()
        sessionProfileIds.clear()
        onExitRequested?.invoke()
        releaseWakeLock()
        stopForeground(true)
        stopSelf()
    }

    fun refreshWakeLock() {
        if (env.keepAwake) acquireWakeLockIfWanted() else releaseWakeLock()
    }

    // ---- wake lock / notification ------------------------------------------------------------

    private fun acquireWakeLockIfWanted() {
        if (!env.keepAwake || sessions.isEmpty()) return
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(PowerManager::class.java)
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ClydeVibe:sessions").apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val newShellIntent = SessionLaunchAuthority.authorize(Intent(this, MainActivity::class.java), SessionKind.SHELL,
            purpose = dev.clydevibe.env.SessionLaunchPolicy.Purpose.NOTIFICATION)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
        val newShell = PendingIntent.getActivity(
            this, 2, newShellIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val newOpenCodeIntent = SessionLaunchAuthority.authorize(Intent(this, MainActivity::class.java), SessionKind.OPENCODE,
            purpose = dev.clydevibe.env.SessionLaunchPolicy.Purpose.NOTIFICATION)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
        val newOpenCode = PendingIntent.getActivity(
            this, 3, newOpenCodeIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val exit = PendingIntent.getService(
            this, 1, Intent(this, TerminalService::class.java).setAction(ACTION_EXIT), PendingIntent.FLAG_IMMUTABLE,
        )
        val n = sessions.size
        val active = sessions.lastOrNull()?.title
        val suffix = active?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""
        val text = when (n) {
            0 -> "No sessions running"
            1 -> "1 session running$suffix"
            else -> "$n sessions running$suffix"
        }
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_term)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_stat_term), "OpenCode", newOpenCode).build())
            .addAction(Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_stat_term), "Shell", newShell).build())
            .addAction(Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_stat_term), "Exit", exit).build())
            .build()
    }

    private fun updateNotification() {
        getSystemService(NotificationManager::class.java).notify(NOTIF_ID, buildNotification())
    }

    // ---- TerminalSession.Listener ---------------------------------------------------------------

    override fun onSessionChanged(s: TerminalSession) { dispatchUi { it.onSessionChanged(s) } }
    override fun onSessionTitle(s: TerminalSession) {
        updateNotification()
        dispatchUi { it.onSessionTitle(s) }
    }
    override fun onSessionBell(s: TerminalSession) { dispatchUi { it.onSessionBell(s) } }
    override fun onSessionClipboard(s: TerminalSession, text: String) { dispatchUi { it.onSessionClipboard(s, text) } }
    override fun onSessionOpenUrl(s: TerminalSession, url: String) { dispatchUi { it.onSessionOpenUrl(s, url) } }

    override fun onSessionFinished(s: TerminalSession, exitCode: Int) {
        stagedInstructions.remove(s)?.delete()
        val revision = AgentTaskIdentity.create(stableSessionProfileId(s), s.taskUpdatedAtMs)
        val lineage = taskLineageId(s)
        val link = if (revision != null && lineage != null && s.taskTitle != null)
            AgentActivityJournal.TaskLink(revision, lineage) else null
        recordAgentEvent(s, if (s.userClosed) AgentActivityJournal.Type.CLOSED else AgentActivityJournal.Type.EXITED,
            exitCode, link)
        synchronized(completedSessionsLock) {
            completedSessions[s.id] = CompletedSession(s.startedAtMs, exitCode)
            while (completedSessions.size > 100) completedSessions.remove(completedSessions.keys.first())
        }
        if (SessionRecoveryPolicy.retainFailedLaunch(s.restoredFromProfile, s.userClosed, exitCode,
                System.currentTimeMillis() - s.startedAtMs)) {
            // A failed fresh launch remains visible for explicit retry or discard.
            sessionProfileIds.remove(s)
        } else removeSessionProfile(s)
        sessions.remove(s)
        if (sessions.isEmpty()) releaseWakeLock() else updateNotification()
        dispatchUi { it.onSessionFinished(s, exitCode) }
        notifySessionsChanged()
        if (sessions.isEmpty()) {
            updateNotification()
            if (uiListener == null && additionalUiListeners.isEmpty()) { // nobody is looking: shut down
                stopForeground(true)
                stopSelf()
            }
        }
    }
}

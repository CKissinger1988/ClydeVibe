package dev.clydevibe.term

import dev.clydevibe.env.SessionKind
import dev.clydevibe.ui.DebugAssist
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Private, bounded owner-authored queue; preparation is not submission or proof of agent execution. */
internal object TaskInbox {
    const val MAX_ITEMS = 64
    const val MAX_TEXT = 4000
    private const val MAX_STORAGE = 2_000_000
    enum class Priority { LOW, NORMAL, HIGH }
    enum class State { QUEUED, PREPARING, PREPARED, UNCONFIRMED, COMPLETE }
    data class Override(val atMs: Long, val attempt: String, val blocked: Set<String>, val reason: String)
    data class Entry(
        val id: String, val createdAt: Long, val updatedAt: Long, val text: String, val priority: Priority,
        val state: State = State.QUEUED, val attempt: String? = null, val provider: SessionKind? = null,
        val prerequisites: Set<String> = emptySet(), val lastOverride: Override? = null,
        val criteria: List<TaskAcceptance.Criterion> = emptyList(), val evidenceProject: String? = null,
        val schedule: TaskWorkWindow.Schedule = TaskWorkWindow.Schedule(), val lastWindowOverride: TaskWorkWindow.Override? = null,
        val decisions: List<TaskDecisionLog.Note> = emptyList(),
        val overrideHistory: List<TaskOverrideHistory.Event> = emptyList(),
        val repeat: TaskRepeat.Interval? = null,
        val independentReviews: List<IndependentReview.Record> = emptyList(),
        val artifacts: List<TaskArtifactReceipt.Receipt> = emptyList(),
        val template: TaskTemplates.Progress? = null,
        val requirePrerequisiteArtifacts: Boolean = false,
        val schedulePolicy: SchedulePolicy.WorkWindow? = null,
        val deadlinePolicy: DeadlinePolicy.Deadline? = null,
        val changeBudget: ChangeBudgetPolicy.Limit? = null,
    )

    private fun validId(value: String?) = value != null && runCatching { UUID.fromString(value).toString() == value }.getOrDefault(false)

    fun validText(value: String): Boolean = value.isNotBlank() && value.length <= MAX_TEXT &&
        value.none { it.isISOControl() || it.code in 0x2028..0x202E || it.code in 0x2066..0x2069 || it.code in setOf(0x061C, 0x200E, 0x200F) } &&
        DebugAssist.redact(value) == value && !Regex("[a-zA-Z][a-zA-Z0-9+.-]*://[^/\\s?#]+@").containsMatchIn(value)

    private fun valid(entry: Entry): Boolean = validId(entry.id) && entry.createdAt > 0 &&
        entry.updatedAt >= entry.createdAt &&
        (entry.template == null || TaskTemplates.valid(entry.template, entry.createdAt, entry.updatedAt)) &&
        entry.artifacts.size <= 8 && entry.artifacts.all {
            TaskArtifactReceipt.valid(it) && it.at in entry.createdAt..entry.updatedAt
        } && entry.independentReviews.size <= 8 && entry.independentReviews.all { review ->
            IndependentReview.valid(review) && review.at in entry.createdAt..entry.updatedAt &&
                (entry.criteria.any { it.evidence?.digest == review.fingerprint } ||
                    entry.artifacts.any { it.digest == review.fingerprint })
        } && (entry.repeat == null || entry.schedule.earliest != null) &&
        (entry.schedulePolicy == null || entry.schedulePolicy.startInstantMs > 0L &&
            entry.schedulePolicy.endInstantMs > entry.schedulePolicy.startInstantMs) &&
        (entry.deadlinePolicy == null || entry.deadlinePolicy.deadlineInstantMs > 0L) &&
        (entry.changeBudget == null || entry.changeBudget.periodInstantMs > 0L &&
            entry.changeBudget.limit >= 0 && entry.changeBudget.currentCount >= 0) &&
        validText(entry.text) &&
        TaskAcceptance.validAll(entry.criteria, entry.evidenceProject) && TaskWorkWindow.valid(entry.schedule) &&
        TaskDecisionLog.validAll(entry.decisions, entry.createdAt, entry.updatedAt) &&
        TaskOverrideHistory.validAll(entry.overrideHistory, entry.createdAt, entry.updatedAt, entry.lastOverride, entry.lastWindowOverride) &&
        (entry.lastWindowOverride?.let { it.atMs in entry.createdAt..entry.updatedAt && validId(it.attempt) &&
            it.window in setOf(TaskWorkWindow.Window.EARLY, TaskWorkWindow.Window.CLOSED) &&
            it.reason.length <= 500 && validText(it.reason) } != false) &&
        (entry.state != State.COMPLETE || entry.criteria.all { it.verdict == TaskAcceptance.Verdict.OWNER_ACCEPTED }) &&
        entry.prerequisites.size < MAX_ITEMS && entry.id !in entry.prerequisites && entry.prerequisites.all(::validId) &&
        (entry.lastOverride?.let { it.atMs in entry.createdAt..entry.updatedAt && validId(it.attempt) &&
            it.blocked.isNotEmpty() && it.blocked.size < MAX_ITEMS && it.blocked.all(::validId) &&
            it.reason.length <= 500 && validText(it.reason) } != false) &&
        when (entry.state) {
            State.QUEUED -> entry.attempt == null && entry.provider == null
            State.COMPLETE -> (entry.attempt == null && entry.provider == null) ||
                (validId(entry.attempt) && entry.provider?.let { it in ProviderOrder.defaults } == true)
            else -> validId(entry.attempt) && entry.provider?.let { it in ProviderOrder.defaults } == true
        }

    fun validGraph(entries: List<Entry>): Boolean {
        if (entries.size > MAX_ITEMS || entries.any { !valid(it) }) return false
        val byId = entries.associateBy { it.id }
        if (byId.size != entries.size || entries.any { !byId.keys.containsAll(it.prerequisites) }) return false
        val active = mutableSetOf<String>()
        val visited = mutableSetOf<String>()
        fun visit(id: String): Boolean {
            if (id in visited) return true
            if (!active.add(id)) return false
            if (!byId.getValue(id).prerequisites.all(::visit)) return false
            active.remove(id)
            visited.add(id)
            return true
        }
        return byId.keys.all(::visit)
    }

    fun blockers(entries: List<Entry>, entry: Entry): Set<String>? {
        if (!validGraph(entries) || entries.none { it == entry }) return null
        val byId = entries.associateBy { it.id }
        return entry.prerequisites.filter { byId.getValue(it).state != State.COMPLETE }.toSet()
    }

    /** Exact latest receipt per direct prerequisite. Null means a required receipt is absent. */
    data class ArtifactRequirement(val taskId: String, val receipt: TaskArtifactReceipt.Receipt)
    data class ArtifactCheck(val requirement: ArtifactRequirement, val checkedAt: Long)
    const val ARTIFACT_CHECK_MAX_AGE_MS = 5 * 60_000L

    fun artifactRequirements(entries: List<Entry>, entry: Entry): List<ArtifactRequirement>? {
        if (!validGraph(entries) || entries.none { it == entry }) return null
        if (!entry.requirePrerequisiteArtifacts) return emptyList()
        val byId = entries.associateBy { it.id }
        return entry.prerequisites.sorted().map { id ->
            val receipt = byId.getValue(id).artifacts.lastOrNull() ?: return null
            ArtifactRequirement(id, receipt)
        }
    }

    fun requireArtifacts(entry: Entry, enabled: Boolean, now: Long): Entry? =
        if (entry.state == State.QUEUED && now >= entry.updatedAt)
            entry.copy(requirePrerequisiteArtifacts = enabled, updatedAt = now).takeIf(::valid)
        else null

    fun changeDependencies(entries: List<Entry>, entry: Entry, prerequisites: Set<String>, now: Long): Entry? {
        if (entry.state != State.QUEUED || entries.none { it == entry }) return null
        val edited = entry.copy(prerequisites = prerequisites.toSet(), updatedAt = maxOf(entry.updatedAt, now))
        return edited.takeIf { validGraph(entries.map { row -> if (row.id == entry.id) edited else row }) }
    }

    fun clearOverrideHistory(entry: Entry, now: Long): Entry? =
        if (entry.state != State.PREPARING && now >= entry.updatedAt)
            entry.copy(lastOverride = null, lastWindowOverride = null, overrideHistory = emptyList(), updatedAt = now).takeIf(::valid)
        else null

    fun updateDecision(entry: Entry, expected: TaskDecisionLog.Note?, kind: TaskDecisionLog.Kind,
                       text: String, now: Long): Entry? {
        if (entry.state == State.PREPARING || now < entry.updatedAt) return null
        val notes = if (expected == null) TaskDecisionLog.add(entry.decisions, kind, text, now)
            else TaskDecisionLog.edit(entry.decisions, expected, kind, text, now)
        return notes?.let { entry.copy(decisions = it, updatedAt = now).takeIf(::valid) }
    }

    fun removeDecision(entry: Entry, expected: TaskDecisionLog.Note, now: Long): Entry? {
        if (entry.state == State.PREPARING || now < entry.updatedAt) return null
        return TaskDecisionLog.remove(entry.decisions, expected)?.let { entry.copy(decisions = it, updatedAt = now).takeIf(::valid) }
    }

    fun changeSchedule(entry: Entry, schedule: TaskWorkWindow.Schedule, now: Long): Entry? =
        if (entry.state == State.QUEUED && now >= entry.updatedAt)
            entry.copy(schedule = schedule, updatedAt = now).takeIf(::valid) else null

    fun complete(entry: Entry, now: Long): Entry? =
        if (entry.state != State.PREPARING && entry.state != State.COMPLETE &&
            TaskTemplates.canComplete(entry.template) && (entry.template == null || entry.state == State.PREPARED) &&
            entry.criteria.all { it.verdict == TaskAcceptance.Verdict.OWNER_ACCEPTED })
            entry.copy(state = State.COMPLETE, updatedAt = maxOf(entry.updatedAt, now)).takeIf(::valid) else null

    fun addCriterion(entry: Entry, description: String, now: Long): Entry? {
        if (entry.state != State.QUEUED || entry.criteria.size >= TaskAcceptance.MAX_CRITERIA) return null
        val criterion = TaskAcceptance.new(description) ?: return null
        return entry.copy(criteria = entry.criteria + criterion, updatedAt = maxOf(entry.updatedAt, now)).takeIf(::valid)
    }

    fun removeCriterion(entry: Entry, id: String, now: Long): Entry? {
        if (entry.state != State.QUEUED || entry.criteria.none { it.id == id }) return null
        return entry.copy(criteria = entry.criteria.filterNot { it.id == id },
            independentReviews = entry.independentReviews.filter { review ->
                entry.artifacts.any { it.digest == review.fingerprint } ||
                    entry.criteria.any { it.id != id && it.evidence?.digest == review.fingerprint }
            }, updatedAt = maxOf(entry.updatedAt, now)).takeIf(::valid)
    }

    fun reviewCriterion(entry: Entry, id: String, verdict: TaskAcceptance.Verdict, note: String, now: Long): Entry? {
        if (entry.state in setOf(State.PREPARING, State.COMPLETE)) return null
        val criterion = entry.criteria.singleOrNull { it.id == id } ?: return null
        val reviewed = TaskAcceptance.review(criterion, verdict, note, now) ?: return null
        return entry.copy(criteria = entry.criteria.map { if (it.id == id) reviewed else it },
            updatedAt = maxOf(entry.updatedAt, now)).takeIf(::valid)
    }

    fun linkEvidence(entry: Entry, id: String, evidence: TaskAcceptance.Evidence, now: Long): Entry? {
        if (entry.state in setOf(State.PREPARING, State.COMPLETE) ||
            (entry.evidenceProject != null && entry.evidenceProject != evidence.project)) return null
        val criterion = entry.criteria.singleOrNull { it.id == id } ?: return null
        val linked = TaskAcceptance.link(criterion, evidence) ?: return null
        return entry.copy(criteria = entry.criteria.map { if (it.id == id) linked else it },
            independentReviews = entry.independentReviews.filter { review ->
                entry.artifacts.any { it.digest == review.fingerprint } ||
                    entry.criteria.any { it.id != id && it.evidence?.digest == review.fingerprint } || linked.evidence?.digest == review.fingerprint
            },
            evidenceProject = evidence.project, updatedAt = maxOf(entry.updatedAt, now)).takeIf(::valid)
    }

    fun addIndependentReview(entry: Entry, review: IndependentReview.Record): Entry? {
        if (entry.state == State.PREPARING || entry.independentReviews.size >= 8 ||
            !IndependentReview.valid(review) || review.at < entry.updatedAt ||
            entry.criteria.none { it.evidence?.digest == review.fingerprint } &&
                entry.artifacts.none { it.digest == review.fingerprint }) return null
        return entry.copy(independentReviews = entry.independentReviews + review, updatedAt = review.at).takeIf(::valid)
    }

    fun removeIndependentReview(entry: Entry, expected: IndependentReview.Record, now: Long): Entry? {
        if (entry.state == State.PREPARING || entry.independentReviews.count { it == expected } != 1) return null
        return entry.copy(independentReviews = entry.independentReviews.filterNot { it == expected },
            updatedAt = maxOf(entry.updatedAt, now)).takeIf(::valid)
    }

    fun addArtifact(entry: Entry, receipt: TaskArtifactReceipt.Receipt): Entry? {
        if (entry.state == State.PREPARING || entry.artifacts.size >= 8 || !TaskArtifactReceipt.valid(receipt) ||
            receipt.at < entry.updatedAt || entry.artifacts.any { it.digest == receipt.digest }) return null
        return entry.copy(artifacts = entry.artifacts + receipt, updatedAt = receipt.at).takeIf(::valid)
    }

    fun removeArtifact(entry: Entry, expected: TaskArtifactReceipt.Receipt, now: Long): Entry? {
        if (entry.state == State.PREPARING || entry.artifacts.count { it == expected } != 1) return null
        return entry.copy(artifacts = entry.artifacts.filterNot { it == expected },
            independentReviews = entry.independentReviews.filter { review ->
                review.fingerprint != expected.digest || entry.criteria.any { it.evidence?.digest == expected.digest }
            }, updatedAt = maxOf(entry.updatedAt, now)).takeIf(::valid)
    }

    fun decideTemplateStep(entry: Entry, expected: TaskTemplates.Progress, approved: Boolean,
                           note: String?, now: Long): Entry? {
        if (entry.state == State.PREPARING || entry.state == State.COMPLETE ||
            entry.template != expected || now < entry.updatedAt ||
            (expected.approved.isEmpty() && entry.state != State.QUEUED) ||
            (expected.approved.isNotEmpty() && entry.state != State.PREPARED)) return null
        val next = TaskTemplates.decide(expected, approved, note, now) ?: return null
        return entry.copy(template = next, updatedAt = now).takeIf(::valid)
    }

    fun approveTemplateStep(entry: Entry, expected: TaskTemplates.Progress, now: Long): Entry? =
        decideTemplateStep(entry, expected, true, null, now)

    fun create(text: String, priority: Priority, now: Long): Entry? =
        Entry(UUID.randomUUID().toString(), now, now, text, priority).takeIf(::valid)

    fun edit(entry: Entry, text: String, priority: Priority, now: Long): Entry? =
        if (entry.state == State.QUEUED) entry.copy(text = text, priority = priority,
            independentReviews = if (text == entry.text) entry.independentReviews else emptyList(),
            artifacts = if (text == entry.text) entry.artifacts else emptyList(),
            template = if (text == entry.text) entry.template else entry.template?.copy(approved = emptyList(), decisions = emptyList()),
            criteria = if (text == entry.text) entry.criteria else entry.criteria.map {
                it.copy(verdict = TaskAcceptance.Verdict.PENDING, note = null, reviewedAt = null, evidence = null)
            }, evidenceProject = entry.evidenceProject.takeIf { text == entry.text },
            updatedAt = maxOf(entry.updatedAt, now)).takeIf(::valid) else null

    fun prepare(entry: Entry, provider: SessionKind, now: Long, entries: List<Entry> = listOf(entry),
                reviewedBlockers: Set<String> = emptySet(), overrideReason: String? = null,
                timingReview: TaskWorkWindow.Review? = null, windowReason: String? = null,
                verifiedArtifacts: List<ArtifactCheck> = emptyList()): Entry? {
        if (entry.state != State.QUEUED || provider !in ProviderOrder.defaults ||
            !TaskTemplates.canPrepare(entry.template)) return null
        val blocked = blockers(entries, entry) ?: return null
        val required = artifactRequirements(entries, entry) ?: return null
        if (verifiedArtifacts.map { it.requirement } != required ||
            verifiedArtifacts.any { it.checkedAt <= 0 || now < it.checkedAt || now - it.checkedAt > ARTIFACT_CHECK_MAX_AGE_MS }) return null
        if (blocked != reviewedBlockers || (blocked.isNotEmpty() &&
                (overrideReason == null || overrideReason.length > 500 || !validText(overrideReason)))) return null
        val timing = TaskWorkWindow.review(entry.schedule, entry.updatedAt, now, blocked.isNotEmpty())
        if (timing.window == TaskWorkWindow.Window.CLOCK_INVALID) return null
        if (timingReview != null && timingReview != timing) return null
        if (timingReview == null && (entry.schedule != TaskWorkWindow.Schedule() || timing.stale)) return null
        if (entry.schedulePolicy != null) {
            val scheduleEval = SchedulePolicy.evaluateStart(entry.schedulePolicy, now)
            if (!scheduleEval.allowed) return null
        }
        val outside = timing.window != TaskWorkWindow.Window.OPEN
        if (outside && (windowReason == null || windowReason.length > 500 || !validText(windowReason))) return null
        if (!outside && windowReason != null) return null
        val at = now
        val attempt = UUID.randomUUID().toString()
        val decision = if (blocked.isNotEmpty()) Override(at, attempt, blocked, overrideReason!!) else null
        val windowDecision = if (outside) TaskWorkWindow.Override(at, attempt, timing.window, windowReason!!) else null
        val history = entry.overrideHistory + listOfNotNull(decision?.let(TaskOverrideHistory::from),
            windowDecision?.let(TaskOverrideHistory::from))
        if (history.size > TaskOverrideHistory.MAX_EVENTS) return null
        val currentTemplate = entry.template?.let { progress ->
            if (progress.approved.size <= 1) progress else progress.copy(
                approved = progress.approved.take(1), decisions = progress.decisions.filter { it.step == 0 })
        }
        return entry.copy(state = State.PREPARING, attempt = attempt, provider = provider, template = currentTemplate,
            updatedAt = at, lastOverride = decision ?: entry.lastOverride,
            lastWindowOverride = windowDecision ?: entry.lastWindowOverride, overrideHistory = history).takeIf(::valid)
    }

    /** Advisory deadline evaluation for an entry with a DeadlinePolicy.Deadline. Does not block preparation. */
    fun deadlineEvaluation(entry: Entry, now: Long): DeadlinePolicy.Evaluation? =
        entry.deadlinePolicy?.let { DeadlinePolicy.evaluate(it, now) }

    /** Evaluates change budget limits. Returns withinBudget=false when any enabled limit is exceeded. */
    fun changeBudgetEvaluation(limits: List<ChangeBudgetPolicy.Limit>, now: Long): ChangeBudgetPolicy.Result =
        ChangeBudgetPolicy.evaluate(limits, now)

    fun receipt(entry: Entry, attempt: String, delivered: Boolean, now: Long): Entry? =
        if (entry.state == State.PREPARING && entry.attempt == attempt)
            entry.copy(state = if (delivered) State.PREPARED else State.UNCONFIRMED,
                updatedAt = maxOf(entry.updatedAt, now)).takeIf(::valid) else null

    fun requeue(entry: Entry, now: Long): Entry? =
        if (entry.state in setOf(State.PREPARED, State.UNCONFIRMED))
            entry.copy(state = State.QUEUED, attempt = null, provider = null,
                template = entry.template?.let { TaskTemplates.Progress(it.template) },
                updatedAt = maxOf(entry.updatedAt, now)).takeIf(::valid) else null

    fun encode(entries: List<Entry>): String {
        require(validGraph(entries))
        val rows = JSONArray()
        entries.forEach {
            rows.put(JSONObject().put("id", it.id).put("created", it.createdAt).put("updated", it.updatedAt)
                .put("text", it.text).put("priority", it.priority.name).put("state", it.state.name)
                .put("attempt", it.attempt ?: "").put("provider", it.provider?.name ?: "")
                .put("prerequisites", JSONArray(it.prerequisites.toList().sorted()))
                .put("criteria", JSONArray(it.criteria.map(TaskAcceptance::encode)))
                .put("schedule", TaskWorkWindow.encode(it.schedule))
                .put("decisions", TaskDecisionLog.encode(it.decisions))
                .put("overrideHistory", TaskOverrideHistory.encode(it.overrideHistory))
                .put("independentReviews", JSONArray(it.independentReviews.map(IndependentReview::encode)))
                .put("artifacts", JSONArray(it.artifacts.map(TaskArtifactReceipt::encode)))
                .put("requirePrerequisiteArtifacts", it.requirePrerequisiteArtifacts)
                .also { row -> it.template?.let { progress -> row.put("template", TaskTemplates.encode(progress)) } }
                .also { row -> it.repeat?.let { interval -> row.put("repeat", interval.name) } }
                .also { row -> it.lastWindowOverride?.let { decision ->
                    row.put("lastWindowOverride", JSONObject().put("at", decision.atMs).put("attempt", decision.attempt)
                        .put("window", decision.window.name).put("reason", decision.reason))
                } }
                .also { row -> it.evidenceProject?.let { project -> row.put("evidenceProject", project) } }
                .also { row -> it.lastOverride?.let { decision ->
                    row.put("lastOverride", JSONObject().put("at", decision.atMs).put("attempt", decision.attempt)
                        .put("blocked", JSONArray(decision.blocked.toList().sorted())).put("reason", decision.reason))
                } }
                .also { row -> it.schedulePolicy?.let { policy ->
                    val sp = JSONObject().put("start", policy.startInstantMs)
                        .put("end", policy.endInstantMs).put("dayOfWeek", policy.dayOfWeek)
                        .put("repeat", policy.repeat?.name ?: "NONE")
                    policy.description?.let { sp.put("description", it) }
                    row.put("schedulePolicy", sp)
                } }
                .also { row -> it.deadlinePolicy?.let { deadline ->
                    val dp = JSONObject().put("revision", deadline.taskRevisionId)
                        .put("deadline", deadline.deadlineInstantMs)
                    deadline.priority?.let { dp.put("priority", it.name) }
                    deadline.description?.let { dp.put("description", it) }
                    deadline.blockedAtMs?.let { dp.put("blockedAtMs", it) }
                    row.put("deadlinePolicy", dp)
                } }
                .also { row -> it.changeBudget?.let { budget ->
                    val cb = JSONObject().put("category", budget.category)
                        .put("limit", budget.limit).put("current", budget.currentCount)
                        .put("period", budget.periodInstantMs).put("enabled", budget.isEnabled)
                    budget.description?.let { cb.put("description", it) }
                    row.put("changeBudget", cb)
                } })
        }
        return rows.toString().also { require(it.length <= MAX_STORAGE) }
    }

    private fun ids(array: JSONArray): Set<String> {
        require(array.length() < MAX_ITEMS)
        val values = (0 until array.length()).map { array.getString(it) }
        require(values.distinct().size == values.size && values.all(::validId))
        return values.toSet()
    }

    /** Malformed stored state must not be silently overwritten. */
    fun decode(value: String?): List<Entry>? {
        if (value == null) return emptyList()
        if (value.length > MAX_STORAGE) return null
        return runCatching {
            val rows = JSONArray(value)
            require(rows.length() <= MAX_ITEMS)
            val entries = (0 until rows.length()).map { index ->
                val row = rows.getJSONObject(index)
                val dependencyOverride = if (row.has("lastOverride")) row.getJSONObject("lastOverride").let {
                    Override(it.getLong("at"), it.getString("attempt"), ids(it.getJSONArray("blocked")), it.getString("reason"))
                } else null
                val windowOverride = if (row.has("lastWindowOverride")) row.getJSONObject("lastWindowOverride").let {
                    TaskWorkWindow.Override(it.getLong("at"), it.getString("attempt"),
                        TaskWorkWindow.Window.valueOf(it.getString("window")), it.getString("reason"))
                } else null
                Entry(row.getString("id"), row.getLong("created"), row.getLong("updated"), row.getString("text"),
                    Priority.valueOf(row.getString("priority")), State.valueOf(row.getString("state")),
                    row.getString("attempt").ifEmpty { null },
                    row.getString("provider").takeIf { it.isNotEmpty() }?.let { SessionKind.valueOf(it) },
                    if (row.has("prerequisites")) ids(row.getJSONArray("prerequisites")) else emptySet(),
                    dependencyOverride,
                    if (row.has("criteria")) row.getJSONArray("criteria").let { array ->
                        require(array.length() <= TaskAcceptance.MAX_CRITERIA)
                        (0 until array.length()).map { TaskAcceptance.decode(array.getJSONObject(it)) }
                    } else emptyList(),
                    if (row.has("evidenceProject")) row.getString("evidenceProject") else null,
                    if (row.has("schedule")) TaskWorkWindow.decode(row.getJSONObject("schedule")) else TaskWorkWindow.Schedule(),
                    windowOverride,
                    if (row.has("decisions")) TaskDecisionLog.decode(row.getJSONArray("decisions")) else emptyList(),
                    if (row.has("overrideHistory")) TaskOverrideHistory.decode(row.getJSONArray("overrideHistory"))
                        else TaskOverrideHistory.legacy(dependencyOverride, windowOverride),
                    if (row.has("repeat")) TaskRepeat.Interval.valueOf(row.getString("repeat")) else null,
                    if (row.has("independentReviews")) row.getJSONArray("independentReviews").let { reviews ->
                        require(reviews.length() <= 8)
                        (0 until reviews.length()).map { IndependentReview.decode(reviews.getJSONObject(it)) }
                    } else emptyList(),
                    if (row.has("artifacts")) row.getJSONArray("artifacts").let { artifacts ->
                        require(artifacts.length() <= 8)
                        (0 until artifacts.length()).map { TaskArtifactReceipt.decode(artifacts.getJSONObject(it)) }
                    } else emptyList(),
                    if (row.has("template")) TaskTemplates.decode(row.getJSONObject("template")) else null,
                    if (row.has("requirePrerequisiteArtifacts")) {
                        require(row.get("requirePrerequisiteArtifacts") is Boolean)
                        row.getBoolean("requirePrerequisiteArtifacts")
                    } else false,
                    if (row.has("schedulePolicy")) row.getJSONObject("schedulePolicy").let { sp ->
                        SchedulePolicy.WorkWindow(
                            startInstantMs = sp.getLong("start"),
                            endInstantMs = sp.getLong("end"),
                            dayOfWeek = sp.getInt("dayOfWeek"),
                            description = sp.optString("description", "").takeIf { it.isNotEmpty() },
                            repeat = SchedulePolicy.RepeatRule.valueOf(sp.getString("repeat")))
                    } else null,
                    if (row.has("deadlinePolicy")) row.getJSONObject("deadlinePolicy").let { dp ->
                        DeadlinePolicy.Deadline(
                            taskRevisionId = dp.getString("revision"),
                            deadlineInstantMs = dp.getLong("deadline"),
                            priority = dp.optString("priority", "").takeIf { it.isNotEmpty() }?.let { SessionKind.valueOf(it) },
                            description = dp.optString("description", "").takeIf { it.isNotEmpty() },
                            blockedAtMs = dp.optLong("blockedAtMs", -1).takeIf { it > 0 })
                    } else null,
                    if (row.has("changeBudget")) row.getJSONObject("changeBudget").let { cb ->
                        ChangeBudgetPolicy.Limit(
                            category = cb.getString("category"),
                            limit = cb.getInt("limit"),
                            description = cb.optString("description", "").takeIf { it.isNotEmpty() },
                            currentCount = cb.getInt("current"),
                            periodInstantMs = cb.getLong("period"),
                            isEnabled = cb.getBoolean("enabled"))
                    } else null).let { entry ->
                    // Older records did not bind later approvals to a confirmed paste.
                    val progress = entry.template
                    if (entry.state != State.COMPLETE && progress != null &&
                        progress.decisions.isEmpty() && progress.approved.size > 1)
                        entry.copy(template = progress.copy(approved = progress.approved.take(1)))
                    else entry
                }
            }
            require(validGraph(entries))
            entries
        }.getOrNull()
    }
}

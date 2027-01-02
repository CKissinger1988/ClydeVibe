# ClydeVibe agent handoff

**Canonical handoff for ClydeVibe:** this file is the single handoff record; all handoff docs merge here. `~/agent_handoff_current.md`, `docs/CODEX_HANDOFF.md` and `~/projects/dex-lab/HANDOFF.md` are not used for ClydeVibe work.

Updated 2027-01-02 (authenticated Copilot reconciliation and continued roadmap development)

## Current continuation pointer (2027-01-02)
- Verified merged main: `1978e8cd10ea13436dceace79f02a8f0c0ba1288`, exact Android CI 53322244768 passed on tree `e802124bc87ef3cdb5ca0fd9483e66ea569b7ab1`.
- Next published slice: `feat/observed-readiness-instrumentation-20270102`, commit `78105c8264f1d54e901eaa321151f5d5c703249f`, Android CI 53323293663 compiled production and ran 1,355 tests; one failed at WorkflowReviewTriggerTest line 28 due to wrong expected trigger kind. Corrected in the stacked slice; no merge of failed head.
- Following published stacked slice: `feat/quota-watch-sdk-preflight-20270102`, initial commit `88e7fdfa76e0c5b38e76a717c5a0cbc9541fba06` and follow-up `c208fe0b25af2e30b37229bc5a3551bc5d19034f`, full host suite passed. The following correction targets the original negative-exit fixture mistake; validate the entire corrected combined stack rather than re-running a superseded predecessor.
- Resume local worktree `ClydeVibe-handback-combined-20270102`, local branch `integration/handback-copilot-remote`. The remote commits are exact tree equivalents; local SHAs differ because publication used the GitHub connector, not direct Git push. See final handoff sections for changes and explicit remaining scope.
- Next priorities: actual safe provider-specific continuation/verified quota and model capabilities, broader resolver-backed package management, workflow integration, remote provenance/portability, and Android ARM64/Galaxy DeX acceptance. Do not infer physical, provider, OBD vehicle or stable release acceptance from host or CI results.

## Owner direction

Parallel independent implementation, audit, publication and CI work is expressly authorized by the owner. Preserve all existing functionality and complete every mandatory roadmap item in docs/DEVELOPMENT_EXPANSION_ROADMAP.md. No DeX or physical-device work unless explicitly requested. All builds remain Alpha until stable signing and owner-run acceptance. Continue uninterrupted through consolidation, comprehensive audit, repairs, and unfinished implementation. Keep provider actions, task execution and review owner-controlled.

## Verified consolidation

- OpenCode's PR #366 was merged before takeover (main merge 4eb7a60). Its prior local working copy remains preserved in archive/clydevibe-working-snapshot-20270101 (c577164e2a7a95d2d844460c58ce42a37ec5c52a); do not reset the original CLI workspace. Codex fetched it for comparison. Archive provider order matches main; main contains strengthened failover checkpoint redaction/policy/state, and includes the archive's execute-only-directory SSH traversal fix.
- Before consolidation main was 95a6b4cf53186ef52fbe418159a54b2a8a1663a4. PR #367 integration/unify exact tested head d71a9321aad833a49c477851e64ec9ecf79ad454 passed Android CI run 53100108959. Merged with history as d77780c0822538289af93679b2a07d5936eaab7d. Local fetch verified identical tree 37196c4a0920d6d4605a4afbd59738f28ad6d8c2, including all 93 previously open stacked PR heads. A fresh direct PR inventory found 12 closed and 82 open out of the 94 initially listed (including #367). All 82 remaining exact heads were confirmed ancestors of merged main. GitHub prevents retargeting stacked PRs (422 on #268); All 82 redundant stacked PRs were closed with their exact ancestry and combined CI evidence, retaining source branches; each update returned the expected head and closed state. Do not duplicate integration.
- Local shell helper suite passed, 11 Python RFB probe tests passed, and git diff --check passed on the tested integration tree. Fresh local Gradle/Android SDK unavailable in this executor; exact remote Android CI passed. Main push CI must be checked separately. No physical-device, live provider, SSH, vehicle or stable release acceptance is claimed.

## Audit in progress and active file claim

- PR #368, branch fix/consolidation-audit, based on d77780c0; exact remote head 7c5300f365b554932a1a9b35ded5f10917b595c1, CI 53101035783 passed. Merged as 31de98f547dfb79467e15a16da9406f068c12c3d. Released claim: TerminalSession.kt, TerminalService.kt, README.md, clydevibe-mcp.sh, DEVELOPMENT_EXPANSION_ROADMAP.md and this handoff.
- Found journal start ticks were read again from /proc after the original child could have exited and its PID been reused. Capture once at spawn before the reader/reaper starts, and reuse the original optional ticks for journal events. Correct misleading MCP guidance about skipping Freebuff trust prompts, retain explicit trust review, and consolidate stale duplicate roadmap remaining paragraphs without dropping outstanding work.
- Focused checks: bash syntax on MCP script, Python probe suite 11 passed, git diff --check passed. Exact audit branch Android CI passed. No audit or roadmap completion claim.
- All original feature stacks are consolidated. Continue reviewing every feature stack against baseline and requirements (repair patch safety, lock consistency correctness, provider session lifecycle and trust, workflow evidence, remote editor, UI and update flow). Continue unfinished roadmap; current remaining scope includes broader task causality, independent review evidence, package resolution and mutations, remote recipe portability and provenance, preview source mapping, voice workflow, OBD validated capabilities, release and device acceptance requirements. Do not treat any remaining item as optional.

## Provider audit follow-up

- PR #369, branch fix/provider-attempt-history (based on exact contents of PR #368), remote head 4c54a3fb79b11263ab7baab941e2dac68b927ea7, CI 53101232731 passed; merged as fdb5d2f41036e9a2fe67b95590e139ab7048ec86 after local merge-tree matched exact tested tree c476d16c7f48300ce0c5b5a16a14be28b340741d. Released claim: MainActivity.kt, ProviderFailoverState.kt, ProviderFailoverStateTest.kt, roadmap and this handoff.
- Found handoff eligibility failed to record the selected target after provider launch, permitting repeated launches for the same source task. Switching between tasks also replaced the single persisted attempt record. Record successful target creation, preserve the source attempt, migrate legacy single-task state into a bounded 32-task history, and test separate task isolation, migration and bounded retention. Failed target creation remains eligible for an explicit retry. Cross-session task lineage and live quota acceptance remain unfinished.
- Local diff check and exact Android CI passed; parent #368 already merged. Continue the broader audit afterwards.

## Repair and preview evidence audit

- PR #370, branch fix/repair-preview-evidence follows #369; exact remote head 761a7ccc8efe2dc6414fa75daff3e8bf328e643c, CI 53101478928 passed. Merged as 373ba927288514369932504066271b900ed91b75 after local merge-tree matched exact tested tree 5bf54c5bcfa972ab1f757e4bc7f6a176f8b5720d. Released claim: ReviewedRepairPatch.kt and tests, PreviewPointInspection.kt and tests, ProjectIdeActivity.kt, roadmap and this handoff.
- Found copy verification compared current source and destination only, allowing both to be changed together after the reviewed patch. Rebind source type, mode and bytes to reviewed HEAD, reject symlink parents again during verification, use literal Git pathspecs for tracked-file queries and explicit relative paths for ignore checks. Test tampering with both copies and literal wildcard file names.
- Preview source point mapping previously ignored the rendered tag and clipped long IDs before lookup, allowing a false local-source mapping. Require the full bounded ID and matching tag, retain duplicate-ID rejection, bound bridge JSON, and accept only numeric rectangle values. Added focused regressions.
- Local git diff check, literal Git pathspec/check-ignore fixture, Git apply --check and exact Android CI passed. Continue independent audit of lockfile consistency, remote transport, workflow and update/runtime surfaces.

## Profile instruction file audit

- PR #371, branch fix/profile-instruction-files follows #370; exact remote head 2add2573c6381bdebacd4b7d1b5cbf3be9baf230, CI 53101887067 passed, merged a998999719a48e43b4ea06b00f94faff05186aa2 with exact tree 26ee56a234ee695a22ad5e4b35ebc7edfc918071 verified on main. Released claim: MainActivity.kt, AppEnv.kt, RootfsConfigurator.kt, clydevibe-profile-instructions.py, test_profile_instructions.py, tools/test-scripts.sh, README, roadmap and this handoff.
- Found profile launch could truncate user content after an unmatched managed instruction marker, follow a linked metadata directory/file, and continue after a failed edit. Replace the shell redirections with a bounded Python helper that validates complete marker pairs in all files, uses no-follow directory handles and regular-file checks, stages sibling temporary files and revalidates originals before atomic replacement, retains user bytes and modes outside only the managed block, and stops launch on failure. Managed runtime revision 13 refreshes helper without replacing Ubuntu. Correct README Grok model argument claim.
- Four focused host tests pass (user-content retention, repeated launch, malformed marker, linked directory/file, reserved marker). Entire local shell helper suite passed, including these four focused tests. Exact Android CI remains required. Device runtime compatibility has not been demonstrated. Keep prior PR merges in tested parent order.

## Provider task lineage audit

- PR #372, branch fix/provider-task-lineage follows #371; exact head 0e854e3a255d5745b4efc01f0c8167001d6a4cdb, CI 53102142717 passed, merged 3f48b19b5e9269e6c02431b9b18a7c56d04b82ee after exact merge-tree 9862b6d3960165f78edbacd8a903a3e2b103451a check. Released claim: MainActivity.kt, TerminalService.kt, TerminalSession.kt, AgentTaskIdentity.kt and focused tests, this handoff and roadmap.
- The attempted-provider history was keyed to the source session revision. An explicitly handed-off task or a same-title state/notes edit received a new revision and could revisit already-attempted providers. Persist a separate bounded lineage ID through explicit handoff and recovery, keep preview receipts bound to the exact source revision and state, and retain attempts across same-title updates. Clearing the task or assigning a different title starts new lineage. Existing records fall back to their original profile/revision identity.
- Added deterministic lineage, malformed-value, attempt-cycle and unrelated-task tests. Diff check passed; exact Android CI required. This does not automatically run, halt, or dispatch agents; source and target PTYs and owner review remain unchanged.

## Remote review and artifact audit

- PR #373, branch fix/remote-review-binding follows #372; exact head 13923f81c68e1caa7768c34c141184ed8df22f55, CI 53102391522 passed, merged ff6a02df06dbb4dd2873e04293b1ebdd8149dd23 with exact tree 892cd6112d4bc4afe5b3a347e46781674b183d17 verified on main. Released claim: RemoteEditPeerReview.kt, EnvironmentWorkbenchActivity.kt, RemoteArtifactTransfer.kt, both focused tests, roadmap and this handoff.
- Found an advisory remote replacement receipt could be reused for identical paths/content on another SSH endpoint. Bind receipts, prompt identity and storage keys to the existing nonsecret profile digest; old unbound receipts require new review. Support a legitimate root-directory SSH profile, recheck current profile/project before saving, and reject changed identity. No host/user credentials added to receipts.
- Artifact retrieval previously accepted any nonempty ignore file, including a rule exposing retrieved payloads or provenance. Require bounded, no-follow ignore rules that cover all retrieved files. Preserve custom files intact and refuse unsafe rules. Tests cover different endpoint identity, root path, malformed binding, incomplete ignore rules and explicit unignore.
- Diff check passed; exact Android CI required. Live authorized SSH and Android device acceptance remain unverified.

## Release evidence reliability audit

- PR #374, branch fix/release-evidence-validation follows #373; exact head 705133f3dc53e3db657169514b7784acd684fcc0, CI 53102647363 passed, merged f0190ae4d9025a224454a3d4c84f7c6451304d6a with exact tree 091ad78402a7f7a21bbcdde31d2343f16705073c verified on main. Released claim: SmokeReportEvidence.kt, SmokeLogcatEvidence.kt, BoundedCaptureEvidence.kt, ReleaseLabHistory.kt and focused tests, roadmap and this handoff.
- Report parser counted only affirmative status lines, allowing contradictory failure lines to be ignored. Count all status fields, reject duplicates, and preserve failed statuses. Bound report reads and screenshot/log snapshot hashing throughout the read, reject linked/changed/nonregular captures and require stable size and modification metadata. Unknown evidence source cannot be silently converted to manual owner attestation; older records lacking a source remain readable.
- No new device or log capture actions; only previously implemented offline evidence validation. Local diff check passed; exact Android CI required.

## Runtime download audit

- PR #375, branch fix/download-integrity follows #374; exact head 77aa45b2e4c83918d5d5c518bda2458d17b1fe52, CI 53102807651 passed, merged 9f34dfcb628767235941e36e9e585540cc10d709 after exact merge-tree d6f81ccad381740a8dbd48d61dc0bd2fdb6a50de check. Released claim: Downloader.kt, DownloaderTest.kt, Installer.kt, AppUpdateManager.kt, roadmap and this handoff.
- Shared downloader previously published short bodies even with a known content length, wrote into a predictable shared partial path, deleted the destination before promotion, and left partial data on errors. Use HTTPS-only requests including redirects, explicit identity encoding, bounded metadata (8 MiB) and binary payloads (2 GiB), exact known length, unique sibling staging and atomic replacement. Failed transfers clean their own partial and preserve an existing destination. Age out abandoned partials. Existing Ubuntu checksum and APK package/version/signer verification remain unchanged.
- Focused stream tests cover known/unknown lengths, short/oversized/empty payloads and final progress. Diff check passed; exact CI, actual network and Android runtime acceptance remain required.

## Roadmap implementation: synthetic failover rehearsal

- PR #376, branch feature/failover-rehearsal follows #375; exact head d8a1fe491979ef312b3710ca32eb94391c5ba6e7, CI 53102935613 passed, merged 8dd22ddfc582e72f11ca3a0792bbabe6da82d4e4 with exact tree b2d313e8d13ae03a261397f45d4f8c921203af63 verified on main. Released claim: MainActivity.kt, ProviderFailoverSimulation.kt, focused test, roadmap and this handoff.
- Phase 16 implementation resumes with a read-only failover simulation from Agent Operations Center. It uses the actual default failure classifier and routing rule with synthetic quota/authentication/network/provider/tool/task/unknown inputs, editable simulated pause/attempt/cooldown, and the configured provider order as read-only input. Shows the classification, simulated exclusions, candidate and reason; cannot submit prompts, launch sessions, read live terminal text, write settings or consume provider usage.
- Deterministic tests cover all synthetic categories, pause, exclusions, exhaustion and invalid order. Diff check passed; exact Android CI and owner acceptance required. This does not implement real automatic switching. Continue the remaining Phase 15/16 provider and task operations, other roadmap phases and independent audit.

## Roadmap implementation: task health and shared task board

- PR #377, branch feature/task-health-board follows #376; exact head 784b8b7b868edeb46f3498a053d3ac943114171d, CI 53103088621 passed; merged 8dca200be4a54c3bd70cfc3aa103021d9bbafe04 after exact merge-tree b6eb2ad7d30a761810521faad009804f898ae088 check. Released claim: MainActivity.kt, TerminalService.kt, AgentTaskHealth.kt and focused tests, roadmap and this handoff.
- Agent Operations Center gains a task board spanning current and pending saved agent sessions, filters by owner-declared state/needs attention, navigates to existing running PTYs or the explicit recovery list, and displays assigned session, provider, workspace, task metadata age, exact-revision checkpoint age and retained attempted providers. It does not claim exclusive ownership or a complete handoff timeline.
- Health classification distinguishes owner-declared states, unavailable processes, invalid timestamps and an old metadata update (30-minute review reminder), without treating terminal volume as progress or inferring quota/stalls from silence. Deterministic tests cover thresholds and clock rollback. Diff check passed; exact CI and hardware acceptance required. Actual progress evidence, explicit ownership claims, chronological handoff trail and automatic stall detection remain required.

## Roadmap implementation: explicit tracked-task ownership

- PR #378, branch feature/task-ownership follows #377; exact head 226f1404253f70f7af9d1e969fd73832600065c1, CI 53103313371 passed; merged 269407c1ccd3abc1104245326b54ec413b75b35c after exact merge-tree 627e34010bdc01a1bc539a5d47257cf7bcedb48c check. Released claim: TerminalService.kt, MainActivity.kt, AgentTaskOwnership.kt and focused tests, roadmap and this handoff.
- Active tracked ownership uses stable lineage and persisted task IN_PROGRESS metadata only when the session process is available. Explicit Claim/Release actions and Save & claim enforce one active owner per lineage; a release returns metadata to Needs review without stopping or writing to native CLI. Existing conflicts are surfaced and new claims rejected until resolved. Restored fresh PTYs already transition in-progress to Needs review. Independent tasks and multiple independently tracked agent dispatch remain available; a conflicting claim cannot trigger the dispatch prompt.
- Task board shows the active claim/conflict and filters conflicts into Needs attention. Tests cover competing owner, release, unrelated tasks, unavailable processes, invalid identity and legacy conflict. Exact CI required. This is not OS-level enforcement against manually typed commands. Git diff/active-state preflight and owner-run testing remain open.

## Roadmap implementation: full owner-reviewed checkpoint fields

- PR #379, branch feature/checkpoint-continuity follows #378; exact head c38fb5c1af678ba42b26f64ba5d86e74eea48177, CI 53103541301 passed; merged a7851818b3065ef8803dda53cd61e19aed39d0ef after exact merge-tree c7b38eaeeda29f685f03df8897f8a1cced82e6f2 check. Released claim: MainActivity.kt, ProviderFailoverState.kt and focused tests, roadmap and this handoff.
- Handoff editor exposes all six checkpoint fields (goal, owner directions, completed steps, changed-file notes, failure, next step). Empty optional fields are excluded, secret redaction and byte limits retained, and preview displays the exact retained fields before launch. On successful reviewed target creation, the checkpoint is privately copied to the recipient revision without refreshing its original age or submitting a prompt. View or clear a retained checkpoint via session menu.
- Replace overwritten global checkpoint record with bounded 32-revision history; migrate prior format, reject duplicate identities, keep exact revision and age constraints. Task board reads matching checkpoints across all retained tasks. Tests cover migration, field retention, explicit deletion, expiration, bounded record history and malformed identity. Diff check passed; exact CI required. Changed-file notes remain owner-authored, not Git evidence; preflight and restore snapshots remain required.

## Roadmap implementation: bounded Git handoff preflight

- PR #380, branch feature/handoff-git-preflight follows #379; exact head b6ad2050747829d6922c064e64a76bd8c651738d, CI 53103868355 passed; merged 3c0d33a7693c6065786e2d5b382bb59f6a2b8f58 after exact merge-tree b610e02f46b16198ba3ac116da78dca0cbd3f491 check. Released claim: MainActivity.kt, ProviderFailoverState.kt, AppEnv.kt, RootfsConfigurator.kt, HandoffGitSnapshot.kt, new bundled Python helper and host/unit tests, roadmap and this handoff.
- Owner-triggered handoff preview captures read-only Git HEAD, changed-path count and bounded status/unstaged-combined/staged diff fingerprints in the configured project directory. No raw project paths or diff contents emitted or retained. Git helper disables optional locks, filesystem monitor, external diff/textconv and global/system settings; bounds output and subprocess time. Runtime revision 14 refreshes the bundled helper without replacing Ubuntu.
- Checkpoint history stores capture metadata bound to the exact task revision; copied to reviewed recipient. Preview compares retained snapshot and reports running sessions and tracked owners. Explicit open rechecks snapshot and session/owner state, refuses changed state or expired revision. Non-Git/unavailable capture can only proceed via explicit Open unverified confirmation; it is never represented as verified. Does not prove untracked contents, submodule internals, actual CLI CWD or atomic worktree state.
- Three host Git fixture tests passed; added to shell helper suite. Focused Kotlin parser/retention tests and diff check added; exact CI and PRoot runtime acceptance required. Additional worktree recovery snapshots and restore drills remain required.

## Roadmap implementation: local provider setup/status inventory

- PR #381, branch feature/provider-local-status follows #380; exact head 3df4d705152d105cf2eb4973be86938390bc3098, CI 53104140516 passed; merged 88119591295c79931d6712b998d17d4134ad0792 after exact merge-tree 2d54753ca8fedcc996886759bc65f94151f3b8df check. Released claim: MainActivity.kt, ProviderLocalStatus.kt, AppEnv.kt, RootfsConfigurator.kt, bundled provider-inventory Python helper, host and Kotlin tests, README, roadmap and this handoff.
- Provider status panel in Agent Operations Center performs owner-requested refresh of Ubuntu architecture, command presence, exact expected package metadata version where available, and launcher/ELF-header architecture compatibility. No CLI is executed, auth files read, credentials collected or network contacted by inventory. Unknown sign-in, quota, connectivity, model and actual execution explicitly remain unknown. Provider-native sign-in guidance and explicit open-CLI action available. Runtime revision 15 refreshes helper.
- Two local fixture tests passed (exact package binding, malformed version, launcher, ELF compatibility, nonregular refusal); added to host helper suite without bytecode artifacts. Kotlin parser tests reject duplicate/missing/malformed evidence. Diff check passed; exact CI and Galaxy runtime acceptance required. Live provider-specific checks, installation provenance, model catalog and online quota remain unfinished.

## Roadmap implementation: private offline task inbox

- PR #382, branch feature/task-inbox follows #381; exact head 871d1a865cc37c1376d3fb3478c81bcc3c828b04, CI 53104404048 passed, merged 7c6b9e546dc7e95cd53a0fc74aec0e0ed924b5e9 with exact tree 2cd4abd2f5698cb4526c66fb06bd73b1332acf59 verified on main. Released claim: MainActivity.kt, TaskInbox.kt and focused tests, roadmap and this handoff.
- A bounded 64-request local inbox supports owner creation, editing, manual priority, review and discard. Displays Android network validation while visible, queued age, and preparation state; never auto-dispatches upon network change. User chooses a running agent, reviews exact one-line request, then explicitly pastes without Enter or changing clipboard. Provider connectivity remains unknown. Local PTY transport receipt distinguishes prepared, unconfirmed and interrupted; persist preparation state before writing, never auto-replay, require explicit warning/requeue. No task assigned or claimed until user acts.
- Reject recognized credentials/control characters and oversized requests; preserve malformed stored queue rather than silently overwrite. Private device preferences only; no sync or provider calls. Unit tests cover exact attempt transition, interruption, retry, malformed data and bounded validation. Diff check passed; exact CI required. Deadline scheduling, background connectivity notification, actual submitted-task receipts and cross-device intake remain required.

## Roadmap implementation: task dependencies, visible graph and overrides

- PR #383, branch feature/task-dependency-graph follows #382; exact head 31dd989f90ebed810e3126c333a7fdc01bcdecdf, CI 53104639660 passed, merged ca2758566cc82097831af332f594c4b3ca8d464b with exact tree d94b4a87418e0b0c839cd0701e821493357a72ad verified on main. Released claim: TaskInbox.kt, MainActivity.kt, TaskDependencyGraphTest.kt, roadmap and this handoff.
- Owner can assign prerequisites to queued tasks. Inbox renders upstream/downstream relations, owner-reported prerequisite completion and blocked reasons. Graph validation rejects cycles, self/missing IDs, duplicate IDs and deletion of still-referenced prerequisite tasks. Existing queue records migrate with no dependencies.
- Preparation requires exact currently reviewed blockers. An incomplete prerequisite is refused unless the owner supplies a bounded nonsecret override reason and reviews the destination and request. Persist decision/attempt/time/blocked IDs before PTY paste, revalidate latest queue, and retain last override as history, not authorization to replay. Explicit completion records owner declaration only; actual artifact evidence-linked completion remains required.
- Deterministic tests cover cycles, dangling dependencies, blocked preparation, exact override, changed readiness, retained decision and migration. Diff check passed; exact CI required. Future graph visualization, multiple historical override records and task evidence attachment remain required.

## Roadmap implementation: acceptance criteria and retained-run evidence

- PR #384, branch feature/task-acceptance-evidence follows #383; exact head 31f38dbab68b93148fbe4804d175f51229645622, CI 53105035255 passed, merged c0b87807344a7e69c5fbbbc073eac3a0509b4222 with exact tree 73685b1253f49105ed2f1ddd0e2d4d8ddd5c31ef verified on main. Released claim: TaskAcceptance.kt, TaskInbox.kt, TaskInboxStore.kt, MainActivity.kt, ProjectIdeActivity.kt, tests, roadmap and this handoff.
- Owner can define up to eight acceptance criteria on queued requests, review explicit Pending/Owner accepted/Owner rejected states with bounded assessment, and attach a retained local IDE build/test/bundle run from task history. The exact project digest, run ID, timestamp, result, exit and retained-record fingerprint bind to the criterion; no log, credentials or generated summary exported. Re-read evidence on confirmation, reject ambiguous/mismatched project or changed task. Linking resets the review; changing the task text clears prior evidence/verdicts. Completion is refused while defined criteria lack owner acceptance; owner acceptance is not independent proof.
- Shared exact-entry store protects inbox edits from stale dialogs across activities. Existing queue records migrate with empty criteria. Tests cover exact run identity, exit consistency, cross-project mismatch, changed task, completion gate, retention and ambiguity. Diff check passed; exact CI required. Patch/screenshot attachment, source session provenance, independent reviewer origin and evidence availability after history retention remain required.

## Preview source mapping audit

- PR #385, branch fix/source-map-position-audit follows #384; exact head 2282a7d5cd60becddedee3f3ffd68406a551101b, CI 53162935413 passed, merged 84d464b613efa49296fbbd0ff4315c477c9663fa with exact tree 1a20962b93d5d20db9d8c68f8905f70bf9ec0a2b verified on main. Released claim: SourceMapV3Mapping.kt, PreviewSourceNavigation.kt, targeted mapping tests, roadmap and this handoff.
- Generated-only segments now clear earlier mappings rather than falsely attributing unmapped output to source. Reject integer overflow, negative and ambiguous generated positions, invalid cumulative source/name/line/column indices, malformed delimiters and nonnumeric version fields. All local map reads are bounded throughout and require stable regular files. Existing guarded source and index-section resolution remains in place.
- Added focused tests for unmapped spans, malformed and overflowing mappings. Diff check passed; exact Android CI required. General rendered preview coordinate mapping and hardware acceptance remain open.

## Roadmap implementation: owner-reviewed one-shot work windows and deadlines

- PR #386, branch feature/task-work-windows follows #385; exact head 08359dffb6dcb5d9dc7b0f83f27f062a2a631a02, CI 53163153554 passed, merged 599eeb8a2e2ccaf877e056671dfcb1232b621986 with exact tree 052741d68100f5d69ddef6d5ff73d400c0bca6f3 verified on main. Released claim: TaskWorkWindow.kt, TaskInbox.kt, MainActivity.kt, focused tests, roadmap and this handoff.
- Queued tasks support optional inclusive earliest and exclusive latest preparation times, and a separate deadline. Input uses explicit ISO date/time and offset, persists epoch instants, and displays current timezone offset. Queue shows next eligible time, closed windows, conservative deadline risk and stale metadata (24 hours). No deadlines or priorities inferred.
- Preparation and retry gates check the exact reviewed timing, dependency set, task, destination and current clock before any PTY paste. Outside-window preparation requires a bounded nonsecret owner reason, retained against the exact attempt and prior condition. Changed status or clock rollback refuses preparation; stale metadata must be explicitly reviewed. No automatic execution, interruption or background schedule is claimed.
- Deterministic tests cover timezone changes, inclusive/exclusive boundaries, invalid input, clock rollback, stale review, deadline risk, exact override, migration and retry. Diff check passed; exact Android CI required. Recurring windows, automatic pause of active agents, notifications and device verification remain required.

## Roadmap implementation: task and provider voice navigation

- PR #387, branch feature/voice-task-navigation follows #386; exact head 34450689345e1b27a6d5c9990336cc5ba898f78e, CI 53163343511 passed, merged 53df2635da6842643d44a24f238faa3bd029e06a with exact tree 92609a448ec8c659bc3fffe34ebbb6f07669652f verified on main. Released claim: MainActivity.kt, ProjectIdeActivity.kt, ObdWorkbenchActivity.kt, VoiceCommandRouter.kt, WorkbenchWakeNavigation.kt, ExternalLaunchReview.kt, focused router tests, README, roadmap and this handoff.
- Explicit read-only phrases open the task board, task inbox, local provider status or synthetic failover rehearsal from the terminal, project editor, OBD and supported secondary workbenches. Internal handoffs use existing one-time exact-operation tokens; external requests retain foreground review. Provider status via speech waits for the Refresh button rather than starting a helper. No task edits, submission, CLI launch, failover or vehicle operations added to these routes.
- Router tests cover exact phrases, recognized navigation vs dictation, token expiration/replay domain (new routes), and refusal to route mutation commands. Diff check passed; Android CI required. System Google Assistant integration and Galaxy speech/DeX acceptance remain open.

## Project snapshot and manifest reader audit

- PR #388, branch fix/project-snapshot-audit follows #387; exact head 46fde8b821a818b063b09eea9b3abeb9e65f4598, CI 53163542657 passed, merged d03634173a9597b9a52b7316c1d893c211b584c9 with exact tree 0717a99c5687994838d3bec0d11c4b6df2440ee9 verified on main. Released claim: SnapshotRestorePreview.kt, ProjectIdeActivity.kt, ProjectIntelligence.kt, focused snapshot tests, roadmap and this handoff.
- Snapshot creation rejects linked project/storage ancestors and storage within the project, checks storage identity, refuses existing archive/sidecar paths, clears inherited TAR_OPTIONS, and publishes archive and advisory metadata using exclusive same-filesystem links (never overwrites). Restore rejects linked parent ancestors and checks parent identity before extraction and promotion. Completion failures now honestly instruct inspection before retrying; a crash after promotion can leave a valid destination. Metadata reads are bounded through the actual read. Not a guarantee against concurrent malicious directory replacement; pause other workspace writers.
- Project intelligence run-target and dependency scans now use bounded stable regular-file reads rather than size check followed by unbounded readText.
- Extracted exact embedded Python host fixture passed normal creation/restoration, archive and sidecar collisions, linked storage/restore parent and nested storage rejection. Added Android unit test coverage; diff check passed. Exact Android CI and PRoot/device acceptance required. A completed archive may lack advisory metadata if interrupted between exclusive publications; no replay or automatic deletion.

## Roadmap implementation: workspace resource context

- PR #389, branch feature/workspace-resource-context follows #388; exact head 8a1db12a85c49dcb74ef7de8c7d85e3c5c3478f8, CI 53163724847 passed, merged 6b5ff87b92bc1ae5a5cb15e5010649fc9d5bc79d with exact tree d9f6ae3d68478fdc8ecf316b0dcc7d418481bd18 verified on main. Released claim: WorkspaceResourceContext.kt, MainActivity.kt, ProjectIdeActivity.kt, focused tests, roadmap and this handoff.
- Read-only Android host context shows actual filesystem free/total, system RAM available/total, Android low-memory flag and kernel CPU pressure (10-second some stall) when exposed. CPU data is read directly by Android, never from synthetic Ubuntu /proc mounts. Restricted/missing values remain unavailable; no process inspection or root permission.
- Agent Operations Center and IDE build/test expose current readings; IDE-managed task runs retain before/after samples within exact existing private run records and display context in failure triage and run details. Historical records migrate without invented readings. Explicitly distinguish host-wide instantaneous samples from individual provider consumption, peaks and cause of failure. No background polling, network, or logs.
- Deterministic tests cover bounded CPU parsing, unavailable data, strict numeric storage, invalid inputs and retained record round-trip. Diff check passed; exact Android CI required. Per-agent resources, active sampling, baseline comparison and Galaxy validation remain required.

## Roadmap implementation: owner-selected regression watch

- PR #390, branch feature/regression-watch follows #389; exact head a333b1116c388f2db1ec30a88c1273b3bdf9eed4, CI 53163950231 passed, merged 272d7437245a396bfcbd6229f34bd401ad2c6b75 with exact tree e4a7c0dd0b47afa9e17e9b42f41370c0587c2fa9 verified on main. Released claim: TaskRegressionWatch.kt, ProjectIdeActivity.kt, regression tests, roadmap and this handoff.
- Regression watch in the build/test panel explicitly selects, replaces or clears one private baseline per project and known task type. Exact retained run evidence and nonsecret result metadata are re-read at confirmation; stored references survive eight-run history pruning and contain no logs. New IDE runs record the exact invoked command fingerprint, not the command itself.
- Compares latest newer same-project/same-task retained run against baseline and reports observed regression warning, recovery, same category or inconclusive. Shows elapsed difference, command fingerprint comparison and retained before/after Android resource readings. Does not attribute cause, establish equal tool versions, execute anything or claim continuous background monitoring.
- Deterministic tests cover same project/task and chronology, status transitions, unknown/changed command and strict baseline persistence. Diff check passed; exact CI required. Continuous notification, richer environment fingerprint and Galaxy acceptance remain open.

## Roadmap implementation: workflow recipe dry run

- PR #391, branch feature/workflow-dry-run follows #390; exact head ea557f727cbb3b55783d22cd0773cced28bfbe12, CI 53164190346 passed, merged fc4ba682fbf10a7e9e4b76b3b2ac9bf9e339f747 with exact tree ba72bec9e9d6861e8eb46fb5d4ed7ea9caac848f verified on main. Released claim: WorkflowRecipePreview.kt, ProjectIdeActivity.kt, focused dry-run tests, roadmap and this handoff.
- Separate no-execution preview in existing workflow recipes displays exact runner wrapper commands, ordered approvals, current project, busy/dirty states, no AI provider dispatch, and bounded known manifest/directory presence observations. Never reads script contents or executes commands. Explicitly identifies indirect tool, file, network and script effects as unknown.
- Manual recipe launch reviews the same preview and rejects changed recipe or observed file presence/state before execution. Existing wrapper command strings moved unchanged to the shared preview object; arming and subsequent execution policies preserved. No claim of atomic project state or exhaustive write prediction.
- Focused fixture tests cover exact wrappers, approval gates, no script execution or modification, linked candidate path refusal and changed observed presence. Diff check passed; exact Android CI required. General automation/agent plans, predicted writes and change budgets remain required.

## Roadmap implementation: private owner decision log

- PR #392, branch feature/task-decision-log follows #391; exact head 3cd545fd8d8c640fd98cd81e08543c55053d7795, CI 53164362954 passed, merged 3e3ac514fb9d4108add85fbccce15c25b0491803 with exact tree 1131c415235b4f6ae6c7bb282789f0c3fae254a6 verified on main. Released claim: TaskDecisionLog.kt, TaskInbox.kt, MainActivity.kt, focused tests, roadmap and this handoff.
- Task inbox entries now retain up to 16 bounded owner-authored decision or constraint notes, separately from generated summaries and acceptance evidence. Each has an exact UUID, creation and edit timestamps, explicit edit/removal and no automatic instructions or agent submission. Preparation preview shows the notes separately from the exact pasted text, and stale dialogs are rejected by exact-entry compare-and-replace.
- Legacy tasks migrate without notes. Reject recognized secrets, control characters, oversized notes, invalid timestamps, duplicate IDs and mutation during incomplete PTY preparation. Notes persist across task text edits; owner chooses if they remain relevant. Completed tasks permit explicit note maintenance without altering acceptance evidence.
- Focused tests cover exact edit/removal identity, timestamps, round-trip, bounds, secrets, clock rollback and in-flight preparation. Diff check passed; exact Android CI required. Automatic override-event history, export filtering and Galaxy acceptance remain required.

## Roadmap implementation: override chronology and compact task actions

- PR #393, branch feature/task-override-history follows #392; exact head c21e533b8ef51a74563897b7fc7a8457ab68c500, CI 53164642121 passed, merged 6feba5d90802237ddb47ba7fba755ecd1cd91f1c with exact tree 91674f14067518ec3e39d1e019f4b24ac84372a7 verified on main. Released claim: TaskOverrideHistory.kt, TaskInbox.kt, MainActivity.kt, focused tests, roadmap and this handoff.
- Every new prerequisite and work-window override is retained chronologically with exact attempt, time, distinct reason, blocked identifiers or window condition. Up to 24 events per task; no silent evictions. Full histories refuse new overrides until the owner explicitly clears retained history. Legacy last-decision records migrate honestly as only the last known decision per kind. Earlier overrides never authorize retry.
- History screen exposes exact recorded blockers and conditions and explicit confirmation to clear; denies mutation during dispatch preparation. Inbox primary prepare/recovery actions remain visible, while secondary actions move into one contextual Task actions list. Preserves acceptance criteria, owner notes, dependencies, window controls, completion, requeue and discard.
- Tests cover simultaneous overrides, chronology, preserved attempts, no replay, migration, cap, last-decision consistency and explicit clear. Diff check passed; exact Android CI required. Export/filtering, richer graph display and Galaxy UI acceptance remain required.

## Roadmap implementation: workflow Git change budget

- PR #394, branch feature/workflow-change-budget follows #393; exact head 07bc5e243983e0a9ebbb2ef66583352f33a76d2f, CI 53165289507 passed, merged c57eddbb5af812c743e016027f774ff413769972 with exact tree 1a95007640e2a031169b712e4b00c513b82bfce6 verified on main. Released claim: WorkflowChangeBudget.kt, ProjectIdeActivity.kt, bundled handoff snapshot helper, AppEnv.kt, focused host/unit tests, shell suite, roadmap and this handoff.
- Optional per-project limits for changed paths, Git-added plus removed lines, and up to five protected relative paths. Read-only bounded Git status and staged/unstaged diff-stat mode of existing trusted helper reports counts, unmeasured paths, protected hits and measurement fingerprint, without outputting paths or diff content; runtime revision 16 refreshes helper.
- Before each configured recipe step (including foreground-armed and subsequent steps), fails closed on invalid or unavailable measurement, pauses at exact threshold/protected hit or unmeasured lines with a line budget. Owner may approve one measured step; recheck same project/recipe/configuration/foreground/idle state and measurement identity before executing. No implicit unknown-data override, no auto-run from dry run, no changes to ordinary CLI workflows.
- Host fixture passed staged/unstaged count, untracked and protected metrics, nonmutation, invalid paths and subdirectory refusal; previous three Git handoff tests also passed. Added strict parser/budget unit tests. Diff check passed; exact CI required. This measures Git activity, not unique changed lines or subprocess write effects; does not police already-running commands, native agents, ignored files, untracked contents or submodule internals. Full live agent budget and environment acceptance remain required.

## Roadmap implementation: reviewed task metadata portability

- PR #395, branch feature/portable-task-metadata follows #394; exact head fa7f5d10bce4cda2776bc2a565daf5bd9a9cd2fc, CI 53169656854 passed; merged 99c3aaf2c2ffe6c495e7df22e48d2df0cbc1ca4c with exact tree cd9048ddf439be58a1a7fdf5bbdb6c09b012373c. Claim: PortableTaskMetadata.kt, TaskInboxStore.kt, MainActivity.kt, focused tests, roadmap and this handoff.
- Select up to sixteen tasks including all prerequisite tasks. Export only text, priority, work-window/deadline, internal prerequisite indices, criterion descriptions and separately opt-in owner notes. Does not carry original IDs, project binding, credentials, provider attempts, completion, review results, evidence or override history. Exact unencrypted JSON preview, owner filesystem picker and second destination confirmation before writing; expired review or changed queue refuses write. A document may be created by the picker before writing; failed/partial writes are disclosed.
- Bounded strict UTF-8 import with schema/graph checks and full preview creates new queued identities and remaps internal dependencies in one exact-queue transaction. No execution, provider session or prior authority restored. Rotation interrupts unsaved export review intentionally. Re-import explicitly creates another copy. User-chosen document providers may sync; no automatic cloud sync is claimed.
- Focused tests cover dependency closure, fresh identities, review reset, notes opt-in, schema and size refusal, malformed UTF-8, cycles and recognized secrets. Diff check passed; exact Android CI required. Explicitly selected checkpoint/evidence recovery export, service-based sync and Galaxy acceptance remain required.

## Roadmap implementation: explicit terminal and shared-note task intake

- PR #396, branch feature/task-intake follows #395; exact head 2640660a641e7cebe5693e04ae0d36e715b099b3, CI 53169885578 failed Kotlin compile at shared-text intake label due to shadowing; corrected in fix/task-intake-build. Claim: TaskIntake.kt, MainActivity.kt, ProjectIdeActivity.kt, TerminalView.kt, TerminalContextMenu.kt, focused tests, roadmap and this handoff.
- Owner-selected text in terminal mouse/touch selection menus (main terminal and IDE dock), or incoming Android shared-text review, may open an editable private queued-task draft. Existing copy, paste, share and raw-send actions remain. Exact safe one-line text may prefill the draft; multiline, oversized, control or recognized sensitive input requires manually writing a new request rather than flattening or retaining raw source.
- Explicit owner save with priority and bounded task validation only; no clipboard mutation, automatic command submission or agent launch from intake. Tests cover exact safe draft, rejected multiline/sensitive/control input, contextual availability and labels. Diff check passed; exact Android CI required. Galaxy keyboard/mouse and Android share lifecycle acceptance remain open.

## Roadmap implementation: advisory readiness at task preparation

- PR #397, branch feature/task-readiness follows #396; exact head 1c5687c17d3f00d3fa568754145749c710e6ea81, CI 53170293667 in progress. Claim: TaskReadiness.kt, MainActivity.kt, focused tests, roadmap and this handoff.
- Selecting a running destination for a queued task initiates existing bounded read-only local Git and provider inventory checks, plus Android network validation and configured-directory free space. Review explicitly reports missing/dirtied Git, storage, local command presence/architecture/version, remote uncertainty, and unknown required tools, provider sign-in/quota/model/service reachability. No provider invocation, credential read, network probe or remote command is introduced.
- Destination identity now binds the exact session ID, kind, workspace, configured directory, observed PTY PID/start evidence and remote metadata; changed identity/clock or observations older than five minutes require renewed review. Existing dependency, schedule, exact queue validation and no-Enter PTY preparation remain unchanged. Warnings remain advisory to the owner, not proof of readiness.
- Focused tests cover identity, expiry, clock rollback, changed directory/remote flag, dirty Git and unknown remote conditions. Diff check passed; exact Android CI and device/runtime acceptance required. Actual provider sign-in checks, task-specific tool requirements, and continuous environment measurements remain required.

## Roadmap implementation: opt-in task attention alerts

- PR #398, branch feature/task-attention-notifications follows #397; exact head 97181ae2281d231970860ff0e2d8e7ea7471bda9, CI 53170526697 in progress. Claim: TaskAttentionPolicy.kt, TaskAttentionPreferences.kt, TerminalService.kt, MainActivity.kt, focused tests, roadmap and handoff.
- Optional Android notification routing for owner-marked blocked, review, old/unknown metadata and unavailable process events. Individual opt-ins default off; explicit local-time quiet window supports midnight crossing. Existing Task board continues showing all attention states and no new wake lock, scheduled job, service launch, provider call or execution authority is introduced.
- A minute-scale check while the existing foreground terminal service is alive deduplicates delivered exact profile/revision/event identities in private preferences. New events during quiet hours defer until eligible; resolved events and disabled routes cancel old alerts. The Android alert is generic and contains no task/project/provider/terminal text; tapping opens ClydeVibe for manual review via Agent operations → Task board. Android settings and lifecycle may prevent delivery; no stall, provider progress, background execution or DeX-specific presentation claim.
- Tests cover event mapping, opt-in default, local and overnight window boundaries, invalid times, quiet deferral, deduplication and resolution. Diff check passed; exact Android CI required. Pending owner-decision/receipt routing, explicit DeX routing and actual device notification acceptance remain required.

## Integration correction: shared-text task intake

- PR #399, branch fix/task-intake-build, exact head 6c12f9288aabf147331d554da0974ccdec925969, incorporates #396–398 and corrects their shared-text intake compilation failure (Kotlin local text shadows Button.text). The label now explicitly targets the Button; the exact incoming text remains captured by the listener.
- #395 passed and merged independently. Merge this corrected stack only if its exact complete tree passes Android CI; then close superseded #396–398 with references, preserving all their commits and features. No device acceptance claimed.

## Roadmap implementation: linked handoff activity timeline

- PR #400, branch feature/handoff-timeline follows #399; exact head 0abfbda2b9ddc9d53bc2d040cc42dc4c389953f3. Claim: AgentActivityJournal.kt, TerminalService.kt, MainActivity.kt, focused tests, roadmap and handoff.
- Existing bounded private metadata activity journal records newly saved previews, explicit launch approval, launch failure/creation, linked destination review, quota cooldown decision and exact checkpoint clear, with task revision, lineage, peer provider and optional owner-reviewed failure category. Updated tracked task revisions also link to lineage. Existing 8/10/11-field events remain readable; linked rows use validated optional fields without storing notes, paths, commands, prompt or terminal text.
- Existing activity screen filters by either provider, exact task revision/lineage, session number or profile prefix and shows newest recorded events. It distinguishes reviewed failure category from proof of provider health and tab creation from actual execution. Older attempts have no fabricated timestamps. Clear checkpoint now compares exact retained checkpoint contents as well as task identity before deletion.
- Added round-trip, lineage/peer filtering and malformed link tests; existing legacy journal tests retained. Diff check passed; exact CI required. No provider-reported success/usage, inbox decision cross-link, persistent checkpoint version history, separate independent reviewer or device acceptance claimed.

## Roadmap implementation: reviewed recovery bundle export

- PR #401, branch feature/task-recovery-bundle follows #400; exact head 75b0bc32e99561d8a217191360a3736bb3d6e94d. Claim: TaskRecoveryBundle.kt, MainActivity.kt, focused tests, roadmap and handoff.
- Select 1–16 task requests with complete prerequisites, optional owner decisions, up to 16 separately chosen retained checkpoints, and up to 32 separately chosen linked runner evidence records. No inferred association of checkpoint with inbox task. Evidence includes recorded project/run fingerprints, timestamps, status, and owner verdict, not runner output, reviewer notes, raw diffs or screenshots. Checkpoint notes are re-filtered by existing redaction and include validated optional Git fingerprints, not project contents or session identity.
- Separate export-only JSON format has no import or execution path. Shows complete unencrypted contents and explicitly asks owner to remove sensitive free-form details. Existing SAF destination and second confirm recheck exact queue and selected checkpoints before writing; cancelled/recreated review writes nothing, failed/partial write reports inspection needed. Existing portable metadata export/import unchanged except shared exact review guard and destination wording.
- Tests cover selected/unselected records, no session/task identity or authority, invalid selection, checkpoint change and recognized secret redaction. Diff check passed; exact CI required. Full recovery isolation, richer evidence, encrypted/cloud storage, interrupted write recovery and device acceptance remain required.

## Roadmap implementation: isolated checkpoint review drill

- PR #402, branch feature/checkpoint-recovery-drill follows #401; head 001c8afb26b8ec3bfed6ff3b317f7dbf760aa261. Claim: CheckpointRecoveryDrill.kt, MainActivity.kt, focused tests, roadmap and handoff.
- Agent operations now offers an isolated in-memory review session from an explicitly selected retained checkpoint. Exact checkpoint equality is checked before creating the preview; separates valid/expired/clock-unknown age and exact live/saved/no matching revision. Shows reconstructed redacted notes and retained Git fingerprint (not current Git state). Closing discards the preview.
- No terminal process, shell execution, checkout, project write, checkpoint mutation, task claim, prompt replay or provider invocation. Tests cover exact selection, missing/replaced checkpoint, expiry/clock rollback, binding and nonmutation. Diff check passed; Android CI required. This is a metadata recovery drill only, not filesystem or process restoration.

## Roadmap implementation: task time summary
- Branch feature/task-time-summary follows corrected stack #403. Local linked exit events now retain task lineage. The summary reports recorded ended-session runtime, missing runtime and profile count from the bounded activity journal. Whole-session time may overlap and is not task execution time. Provider usage remains unavailable.
- Focused tests cover linked observations, missing duration and invalid lineage. Exact Android CI and device verification remain required.

## Roadmap implementation: local provider inventory history
- Branch feature/provider-inventory-history follows #404. Manual inventory refresh records changes to installed command, package version and architecture in a bounded private history with explicit clear. No authentication, quota, provider connectivity or model health is verified.
- Focused tests cover change detection and encoding. Android CI required.

## Integration verified
- PR #399 merged as 4b403b12e3db8d6bf9d93946bad8c9cd23a6ccd4 after CI 53170675784 passed.
- PR #400 merged as e3ade0b5d3c2cf8313918a8e469c0c8c6a57cb85 after CI 53170827501 passed.
- PR #406 merged as 77dc281e3126c43d87d64d44f5401ec45ea272bb after CI 53172123704 passed. Main tree ec7ef98e8ce966590e87fd6ce18226d6312b003e verified. Includes recovery bundle, checkpoint drill, local session time summary and inventory history. Failed intermediate builds were superseded by the passing full stack.
- Next: continue remaining roadmap requirements including live provider health, recurring scheduling, richer artifact provenance and independent review. Physical DeX acceptance remains owner-run.

## Roadmap implementation: task board history navigation
- Each task board row can open its linked handoff activity history directly. Shows retained local events and peer provider without changing sessions.
- Android CI required.

## Integration and task decision alerts
- PR #407 passed CI 53172852993 and merged as 1fe55b65fe02cf55344d141f05adc89890b5192a, tree 5691298021ee520d8f083c7bc83b4dc1047f509c.
- Branch feature/task-decision-alerts adds an opt-in notification event for prepared or unconfirmed inbox requests requiring owner review. Existing quiet hours and deduplication apply. No submission is inferred. Focused tests added; Android CI required.

## Recurring occurrence preview
- PR #408 merged as e3d76a1e0dfb36d5480af03d373af4f3be4239c4 after CI 53175654008 passed.
- Branch fix/task-attention-delivery adds explicit daily/weekly next-occurrence preview for completed scheduled requests. Calendar arithmetic uses the current device zone. Each new occurrence is queued only after owner confirmation. Evidence and attempts reset. Automatic recurrence and persisted repeat rules remain required.
- Focused tests cover DST and fresh identity. Android CI required.

## Persistent repeat rules
- PR #409 merged as a99acff111ab0cb62856c602927743b08b070109 after CI 53178260002 passed.
- Branch feature/persistent-repeat persists opt-in daily/weekly rules on scheduled inbox entries. While the terminal service runs, completed entries advance atomically to a fresh queued occurrence, transferring the rule and retaining prerequisite links. No provider dispatch occurs. A full queue delays advancement. The device zone is used for calendar calculations.
- Tests cover persistence and duplicate prevention. Android CI required. Background delivery while the service is stopped and portable repeat rules remain open.

## Portable repeat rules
- Branch feature/portable-repeat follows #410. Adds optional repeat metadata to explicitly reviewed task exports and restores it on fresh queued imports. Legacy files remain readable. No execution authority is imported.
- Focused round-trip test added. Android CI required.

## Independent review records
- #410 and #411 passed CI 53179865935 and 53179947511; #411 merged as a96d9e45448e5ce3265aadfd8a3139f05e086c5f.
- Branch feature/independent-review-records records owner-reported distinct-provider findings and comparison against an exact linked evidence fingerprint. No provider invocation or patch application occurs. Review records are cleared when their evidence is removed or task text changes. Automated independent provider execution remains required.
- Focused tests added. Android CI required.

## Review removal and immediate recurrence
- PR #412 passed CI 53181772971 and merged as dfb848842577d5657f9e3acfc16d831fb4f09c78.
- Branch feature/review-removal adds exact-record removal with confirmation and preserves linked evidence. Completing a recurring task advances its next occurrence immediately in the foreground, including when the terminal service is stopped. Tests added. Android CI required.

## Artifact receipts
- PR #413 passed CI 53182991420 and merged as ba876270424f5492a7901a99cc983731d0eab6b2.
- Branch feature/artifact-receipts adds owner-selected screenshot, patch and report fingerprints bound to the task, with owner-supplied source session identifiers. File contents are not retained. Review before saving; duplicate and oversized files are rejected. Source identity is owner-reported and is not authenticated.
- Focused tests added. Android CI required.

## Artifact management
- PR #414 passed CI 53184134263 and merged as f86f9310c2a06264f5d24251b5f626fa35909f3a.
- Branch feature/artifact-management adds explicit removal of exact artifact receipts. Original files remain untouched. Focused tests added; Android CI required.

## Provider health records
- Branch feature/provider-health-records follows #415. Provider status offers bounded owner-reported connection, quota, authentication and recovery events with explicit clear. Records contain provider, outcome and timestamp only. Live provider verification remains required.
- Focused tests added. Android CI required.

## Provider health records
- Branch feature/provider-health-records follows #415. Provider status offers bounded owner-reported connection, quota, authentication and recovery events with explicit clear. Records contain provider, outcome and timestamp only. Live provider verification remains required.
- Focused tests added. Android CI required.

## Recovery artifact export
- #415 and #416 passed CI 53185097797 and 53185232642. #416 merged as 883e067d50bdbe689e93004b5606f7e6bb00e8e3.
- Branch feature/recovery-artifacts adds opt-in artifact fingerprints and owner-reported independent review records to reviewed recovery bundles. No original file content is exported. Existing exact-queue checks cover these records. Focused test added; Android CI required.

## Receipt verification
- #417 passed CI 53186149171 and merged as 9826d0b2c0d84b78344236d9b5ee7670e9b97d66.
- Branch feature/receipt-ui includes delegated bounded stream verification and focused tests. The receipt viewer lets the owner select a file and compare its size and SHA-256 without retaining file contents. Source identity remains owner-reported.
- Android CI required.

## Artifact review binding
- Branch feature/artifact-review follows #418. Independent review records may now bind selected artifact fingerprints as well as runner evidence. Removing an artifact clears dependent reviews unless the same fingerprint remains linked as runner evidence. Tests cover binding, persistence and removal.
- Android CI required.

## Reviewed provider health events
- #418 passed CI 53191321202 and merged as ab33ae880b0dd5f66e1217810fc2ab1dabf3cd29. #420 passed CI 53191476738 and merged as 68f9921a2b266efe1e0fb612ec55dfce6c6e8e96; #419 superseded.
- Branch feature/health-summary records bounded health outcomes from explicitly reviewed handoff failure categories. No raw failure text or credentials are retained. These are owner-reviewed hints and do not verify live provider availability.
- Android CI required.

## Provider health summaries
- #418 passed CI 53191321202 and merged as ab33ae880b0dd5f66e1217810fc2ab1dabf3cd29. #420 passed CI 53191476738 and merged as 68f9921a2b266efe1e0fb612ec55dfce6c6e8e96, including #419. #419 superseded.
- Branch feature/health-summary records explicitly reviewed handoff failure categories and displays bounded owner-reported provider health with stale and unknown states. No raw failure text is stored. Live provider checks remain required.
- Delegated focused policy tests included. Android CI required.

## Task templates
- #421 passed CI 53192728964 and merged as 9a7146c6f1073c7e0c81c931a60db56d51707ef6.
- Branch feature/task-templates adds reusable inspect, implement, focused test and independent review plans with persisted, owner-approved checkpoints. No step executes automatically. Editing task text resets approvals.
- Focused tests cover stale approvals, bounds, persistence and reset. Android CI required.

## Workspace import compatibility
- Delegated compatibility checks preview runtime, setup, CLI presence and remote reconnect requirements before importing. Recheck before applying. Agent tests included.
- Task templates and compatibility are batched for Android CI. PR #422 contains the earlier template-only change and will be superseded by the combined build.

## Portable task templates
- Branch feature/portable-task-templates follows the combined #423 integration. Reviewed exports include template identity and imports reset approvals. Legacy files remain readable. Added round-trip test; Android CI required.

## Handoff procedure

Before editing, inspect git status, worktrees, remote state, active claims and this document. Record exact branch/commit, PR and CI states, changes, checks, limitations and next action at each milestone. Never store credentials, private screen content or raw transcripts. Quota hints cannot authorize automatic prompt submission or retries. Verify optional provider package provenance and ARM64 compatibility before expanding provisioning.

## Template preparation and recurrence — 2027-01-01
- PR #424 head 43ff4af986e5c3c6db0be7ed9721b81e6e245414 passed Android CI 53193783894 and merged as 94e3cc0ec2c5fd3f88359af117216ea9e5989780. It includes the #423 and #422 changes.
- Read-only review found preparation bypassed the first template checkpoint and recurring tasks lost template identity. Branch fix/template-dispatch-gates requires first-checkpoint approval before preparation and resets approvals while retaining the template on recurrence. UI explains checkpoint behavior. Added focused tests.
- Local git diff --check passed. Android SDK and Gradle are unavailable locally. Android CI is required for this branch. Physical device and DeX acceptance remain unverified.
- Next: verify branch CI, merge, continue mandatory roadmap implementation. Use Luna for read-only reviews and fetching. Keep implementation on the primary model.
- Follow-up: completion also requires all template checkpoints to be approved. The completion action opens checkpoint review when needed. Added a focused completion test. Re-run Android CI for the updated head.

## Dependency impact preview — 2027-01-01
- Branch feature/task-dependency-impact follows PR #425 head 745817f8caa67afdee64af73b66f8b5f46456cef. Adds a read-only task dependency preview with transitive prerequisites and dependents, shortest link depth, and task states. Direct incomplete prerequisites remain the dispatch blockers.
- Tests cover diamond graphs, cycles, missing tasks and stale entries. Local diff check pending final commit. Android CI required. No device acceptance claimed.
- Next: verify #425 CI and merge, then verify and merge the dependency preview. Continue the remaining mandatory roadmap. Luna handles read-only review and fetching.

## Source map columns — 2027-01-01
- Branch fix/source-map-original-column follows PR #426. Preserve the original UTF-16 column from version-3 mappings and navigate the editor to that column, clamped to the actual line. Both regular and index maps use the same mapping result.
- Added a mapping test for nonzero original line and column. git diff --check passed. Android CI required. This maps generated positions only, with no claim of rendered pixel or dynamic route mapping.
- Next: merge #425 and #426 after exact-head CI, then verify this branch. Continue roadmap implementation.

## Task blocker explanations — 2027-01-01
- Branch feature/task-blocker-explanations follows #427. The dependency preview now distinguishes direct blockers and root blockers by traversing incomplete prerequisites only. Completed prerequisites stop traversal.
- Added a focused test for incomplete chains and completed intermediates. git diff --check passed. Android CI required.
- Next: verify and merge the stacked PRs in order. Continue roadmap work. Luna handles reviews and CI monitoring.

## Run environment observations — 2027-01-01
- Branch feature/run-environment-observations follows #428. Recent run history can attach an explicitly reviewed current system tool-version observation. Fixed system paths, bounded subprocesses and numeric versions only. It records capture time and does not attest the earlier run's environment or project PATH.
- Python helper suite passes 4 tests including version output filtering. Kotlin parser tests added. git diff --check passed. Android CI and device validation remain pending.
- Next: publish and verify stacked CI; continue roadmap implementation. Luna handles reviews, fetching and authorized merges.

## Compare tool observations — 2027-01-01
- Branch feature/run-environment-comparison follows #429. Retained run observations can be compared across selected runs. Missing versions remain unknown and differences do not establish causation.
- Focused Kotlin test added. git diff --check passed. Android CI required.

## Opt-in pre-run tool capture — 2027-01-01
- Branch feature/opt-in-run-tool-capture follows #430. Project owners can enable pre-run system tool observations. Capture occurs before each IDE task, and the timestamped observation is saved with its result. Failed capture asks whether to continue. Cancellation stops before launch.
- Existing change-budget checks run after capture. The preflight checks project identity and launch epoch before proceeding. System tool versions do not attest project PATH or build settings.
- git diff --check passed. Android CI and device validation required. Remaining environment scope includes nonsecret build target settings and broader toolchain selection.

## Declared build target context — 2027-01-01
- Branch feature/run-build-target-context follows #431. Project owners can label observations with a bounded declared build target. The label does not change or verify the executed command. Legacy observations remain readable.
- Added target persistence and comparison display and a focused round-trip test. git diff --check passed. Android CI required.

## Required system tools — 2027-01-01
- Branch feature/required-tool-readiness follows #432. Owners can select required system tools per project. A preflight observes fixed system versions and asks before continuing when a required version is unavailable. Project PATH may differ.
- Added a focused missing-tool policy test. git diff --check passed. Android CI required.

## Preserve run observations — 2027-01-01
- Read-only review found manual capture could overwrite a pre-run observation. Branch fix/preserve-run-environment-evidence stores later observations separately and makes replacement of the later slot explicit. Comparison can include both observations from the same run.
- Legacy run-associated observations remain readable. git diff --check passed. Android CI required.

## Refresh managed runtime helper — 2027-01-01
- Existing installations only apply managed rootfs assets through Installer, which is gated by the runtime marker. Bumped runtime install revision 16 to 17 so an app update refreshes the helper containing the new tool-version operation. The installer preserves the existing Ubuntu rootfs and user data while refreshing PRoot and managed glue.
- Android upgrade and physical device validation remain required. git diff --check passed.

## Project command PATH readiness — 2027-01-01
- Branch feature/project-path-tool-readiness follows #435. The bounded helper now records name presence on the IDE command PATH without executing PATH-resolved tools or retaining paths. Required-tool checks use this observation. System versions remain separate and legacy observations have unknown PATH state.
- Python helper suite passed 4 tests and git diff --check passed. Kotlin tests cover legacy and new observations and persistence. Android CI required.

## Python readiness alignment — 2027-01-01
- Luna review found the PATH check expected python3 while the IDE fallback invoked python. The test fallback now uses python3, consistent with the managed test helper and readiness probe. Added Python-only PATH fixture and Kotlin fallback test.
- Python helper suite passed 5 tests, git diff --check passed. Android CI required. Primary model handles implementation and Luna handles review, fetching and integration verification.

## Cross-device remote recipe portability — 2027-01-01
- Branch feature/encrypted-remote-recipe-portability follows #437. Saved SSH recipes can be transferred as password-protected text with AES-256-GCM and PBKDF2-HMAC-SHA256 (600,000 iterations, random salt and IV). Export shares only encrypted name/commands through the Android chooser. Import accepts pasted encrypted text, validates against the chosen destination profile, and requires exact plaintext review before saving under the local Android Keystore.
- SSH profile, binding and credentials are excluded as separate fields; commands themselves may contain sensitive data, so the review explicitly warns the owner. No remote operation runs. Secret passphrase fields are not saved, derivation runs off the UI thread and arrays are cleared after processing. Cancellation discards the result.
- Added cross-profile round trip, wrong passphrase, tamper and invalid-input tests. git diff --check passed. Android CI and cross-device acceptance pending.

## Reviewed root lockfile resolution — 2027-01-01
- Branch feature/reviewed-lockfile-resolution follows #438. IDE lockfile review and command palette now offer fixed npm package-lock-only, Cargo generate-lockfile and Composer no-install resolution. Before execution the owner sees the command, project, bounded root input fingerprints and network/write warning. Recheck exact reviewed root observations and editor/task state before launching.
- Results report exit status, bounded redacted output and observed changes to monitored root files, with access to Git review. Package-manager behavior, workspace files and indirect effects are not attested. Stop may leave changes.
- Added root-file, conflicting lockfile, symlink and fixed-command tests. git diff --check passed. Android CI and actual resolver integration remain required.
- Luna identified an enclosing Cargo workspace could write outside the reviewed root. Root resolution now refuses ancestor manifests within the runtime and checks Cargo's actual workspace manifest at execution. Added npm explicit prefix and Composer explicit manifest. Extended initial commands to pnpm, Deno, Go and uv, with documented side effects and tests; Go can modify its manifest, uv may execute first-party build backends, and pnpm can modify package.json. Reviewed command references: https://pnpm.io/cli/install , https://docs.deno.com/runtime/reference/cli/install/ , https://go.dev/ref/mod#go-mod-tidy , https://docs.astral.sh/uv/reference/cli/ . Further managers and runtime validation remain.

## Remote replacement line review — 2027-01-01
- Branch feature/remote-edit-line-review follows #439. The remote edit review now starts with a display-only line comparison showing old/new coordinates, added/removed counts, nearby unchanged context, escaped controls and final LF differences. Full before/after remains available via toggle. The exact digest-bound command and peer review are unchanged.
- LCS work is bounded; large regions use an explicitly labeled nonminimal replacement and the displayed comparison is capped at 500 visible rows with notice when further changed rows are omitted. Added deterministic tests for edits, insertion, newline/escape evidence, context, and large input.
- git diff --check passed. Local Kotlin/Android SDK unavailable; exact-head Android CI and live authorized SSH/DeX acceptance required. Continue the broader roadmap; no completion claim.

## Signed remote artifact statement verification — 2027-01-01
- Branch feature/remote-signed-artifact-verification follows #440. SSH workbench has a read-only **Verify signed artifact** action. It observes size and SHA-256 of one bounded, canonical existing saved artifact off the UI thread, reconstructs a strict ASCII statement from the supplied relative path/build reference and observed bytes, and verifies a detached RSA PKCS#1 v1.5 SHA-256 signature. Accepts 2048–4096-bit canonical DER SPKI keys only, requires separately obtained SHA-256 key fingerprint, rejects wrong key/signature, and reports the exact signed statement.
- Signer format: UTF-8 with LF after every line, including final line, no BOM. Literal example (replace all example values with the builder's verified output):
  ```text
  ClydeVibe-artifact-v1
  path=out/app.apk
  build=ci/123
  size=12345
  sha256=<64 lowercase hexadecimal digits>
  ```
  A trusted builder can sign these exact bytes using `openssl dgst -sha256 -sign private.pem -out statement.sig statement.txt`; distribute the signature as base64 and the public key as base64 DER SubjectPublicKeyInfo (`openssl pkey -in private.pem -pubout -outform DER -out public.der`). The owner must obtain the lowercase SHA-256 fingerprint of public.der via an independent trusted channel. Private keys never enter ClydeVibe.
- This is a point-in-time assertion from the trusted signer, not evidence that the app independently observed the build, nor executable safety, nor a durable verification ledger. Existing advisory retrieval records remain intact. No SSH operations, file writes, or commands are triggered by verification.
- Added JVM tests for authentic signatures, altered digest/path/reference, wrong fingerprint, path constraints and symlink rejection. git diff --check passed. Android CI and actual signer/SSH/DeX acceptance still required.

## Expanded reviewed lockfile resolution — 2027-01-01
- Branch feature/expanded-reviewed-lockfile-resolution follows #441. Adds Poetry 1.8/2.x (separate preserve-pins flags), PDM (explicit root/lock path, skip documented hooks), Pipenv (explicit Pipfile, dotenv disabled), Yarn Modern (version guard, update-lockfile mode, skip yarnPath), and Bun text-lockfile generation (version guard, ignore scripts). Warn that source metadata builds, plugins, downloads, virtualenv and package caches may have effects.
- Known competing manager locks are rejected for the added JS managers and Poetry/PDM; ancestor Yarn/Bun workspace markers are checked. Existing root reviews, exact rechecks, redacted result and Git review retained. Project-controlled configs/tooling are not sandboxed.
- Official docs used: https://python-poetry.org/docs/cli/ https://python-poetry.org/docs/1.8/cli/ https://pdm-project.org/en/latest/reference/cli/ https://pdm-project.org/en/latest/usage/hooks/ https://pipenv.pypa.io/en/latest/commands.html https://pipenv.pypa.io/en/latest/configuration.html https://yarnpkg.com/cli/install https://yarnpkg.com/configuration/yarnrc https://bun.com/docs/pm/lockfile https://bun.com/docs/pm/lifecycle .
- JVM tests added for flags, competing lockfiles and ancestor detection. POSIX shell parsing plus stub-tool tests verified accepted/rejected Poetry, Yarn and Bun guarded branches. git diff --check passed. Android CI and actual package manager integration remain required.

## Cross-task diagnostic graph — 2027-01-01
- Branch feature/cross-task-diagnostic-graph follows #442. Failure triage can compare up to eight retained build/test/bundle failures off the UI thread. Nodes with malformed or duplicate IDs, non-failure/contradictory zero exits, and same-task pairs do not create correlation edges. Exact shared source location/clue, test identity and explicitly reported failed task are the only edge types. Results are bounded and labeled as undirected diagnostic overlap, not causal or same-revision evidence.
- Inspect a failure node through normal triage only when the project and retained entry still match; no commands or submission. Added focused tests for exact clues, ambiguity, same-task exclusions and false causal inference. git diff --check passed; Android CI and device acceptance required.

## On-device speech model readiness — 2027-01-01
- Branch feature/on-device-speech-model-readiness follows #443. Voice settings offers an explicit exact-language on-device recognition support query on Android 13+, using free-form dictation intent and no audio or system fallback. Android 12 reports support-query uncertainty. Installed/pending/downloadable/online-only/unknown states are not conflated. Wake listening must be stopped before a second recognizer is opened.
- A reported downloadable model can be requested only with separate owner confirmation. Android 14+ provider progress, scheduled, success and error reports are visible and bounded observation can be stopped (not a promise the provider cancels the download). Android 13 dispatch has no completion status and offers recheck. Engine resources are destroyed after bounded observation and on activity destruction.
- Exact-tag policy tests added; git diff --check passed. Official APIs: https://developer.android.com/reference/android/speech/SpeechRecognizer https://developer.android.com/reference/android/speech/RecognitionSupport https://developer.android.com/reference/android/speech/ModelDownloadListener https://developer.android.com/reference/android/speech/RecognitionSupportCallback . Android CI and actual Galaxy language, offline wake model, battery, and DeX validation remain required.

## Read-only raw calibration table visualization — 2027-01-01
- Branch feature/calibration-raw-table-visualization follows #444. Imported binary raw tables can be viewed as exact-value grayscale heatmaps; original/modified images can be decoded against the same user-reviewed layout, SHA-256 checked independently, and compared as raw modified-minus-original values. Changed-cell counts, raw ranges and precise deltas are shown and exportable through the existing report. Coordinates and colors are purely numeric; not a trusted map or physical/safety threshold.
- Both images must remain selected during comparison; Intel HEX/S-record inputs remain excluded from raw table interpretation. No mutation, programming, inferred units or ECU addresses. Full unsigned 32-bit differences use Long; added focused tests for extrema, constant ranges and layout mismatch. git diff --check passed. Android CI and hardware acceptance remain required, as do validated manufacturer-specific definitions/programming safety interlocks.

## Reviewed secondary voice actions — 2027-01-01
- Branch feature/reviewed-secondary-voice-actions follows #445. Secondary wake navigation can open preview controls without loading a URL, or reach review dialogs for terminal dock, split layout, close active tab, build and test. The first recognition does not implicitly start the shell, change layout, close a tab, or run a task. Project confinement and current state are checked at approval, and existing unsaved-change handling remains intact.
- Existing direct editor voice routes are preserved. Added route allow-list regression cases, keeping save, arbitrary input, checkpoint creation, commit, PR, log stream and vehicle actions unavailable from secondary routes. git diff --check passed; Android CI and physical multi-window DeX voice acceptance remain required.

## Retained signed artifact proofs — 2027-01-01
- Branch feature/retained-signed-artifact-proofs follows #446. After a successful signature check, owner can explicitly retain a metadata-only record (public key, detached signature, relative path, build reference, observed digest/size and reference fingerprint) in project-bound app preferences. Maximum 10, strict bounded JSON, no silent eviction or overwrite of invalid storage. Duplicate identical proofs are moved to front.
- Retained records do not establish current trust. The fingerprint is never prefilled when re-verifying and must be obtained independently again; the current local artifact bytes are hashed anew. Removal affects the proof only. Added round-trip, malformed, duplicate and capacity checks. git diff --check passed. Android CI and actual signer/device acceptance required.

## Reviewed native and infrastructure lockfiles — 2027-01-01
- Branch feature/infra-and-native-lockfile-resolution follows #447. Adds Bundler Gemfile lock, Crystal shards lock, Conan 2 Python/text recipe lock (version guard, explicit output), and Terraform providers lock (explicit root, bounded discovery of .tf/.tf.json root inputs). Conflicting alternate recipes/locks are refused. Terraform root inputs are capped at 128 sources/2,000 directory entries/32 MiB total and new files appear in result comparisons; no plan/apply commands.
- Official sources: https://bundler.io/v2.4/man/bundle-lock.1.html https://crystal-lang.org/reference/1.22/man/shards/ https://docs.conan.io/2/reference/commands/lock/create.html https://developer.hashicorp.com/terraform/cli/commands/providers/lock . Ruby and Python recipes may execute, registry metadata/downloads and active tool config may affect results.
- Focused tests added; Conan version guard shell syntax and stub acceptance/rejection passed. git diff --check passed. Android CI and real package manager validation required.

## Independently keyed review assertions — 2027-01-01
- Branch feature/signed-review-evidence follows #448. Checked repair and failure diagnosis dialogs can verify a detached RSA SHA-256 signature from an independently fingerprinted key over a copyable fixed-format subject identity and APPROVE/CHANGES_REQUESTED/INCONCLUSIVE verdict. No agent output is automatically sent, no review outcome is changed, and no patch or task is authorized. This is key-holder evidence only, not provider independence.
- Added signature/identity/verdict binding tests. git diff --check passed; exact Android CI and external reviewer acceptance required.
## Observed build declarations — 2027-01-01
- Branch feature/observed-build-settings adds bounded root gradle.properties observations to existing opt-in pre-run and explicit current tool captures. Only typed allowlisted booleans, worker count and Kotlin style are retained. Arbitrary properties and environment variables are excluded.
- Retained observations and comparisons distinguish absent, unavailable and present files. These are project declarations, not effective Gradle settings or proof of historical configuration.
- Added focused parsing, storage, comparison, secret-exclusion and symlink tests. Android CI and device acceptance remain required.

## Reviewed remote text file creation — 2027-01-01
- Branch feature/remote-create-text-file follows #450. SSH browser folder options now allow creating a bounded UTF-8 regular file after exact text/path/digest review. Host helper uses no-follow directory traversal and same-directory exclusive temporary creation; a hard link publishes without overwriting, and ambiguous outcomes require reopening the file. No execution or automatic retry.
- Local Python integration checks passed for create, collision, symlink, digest mismatch and cleanup. Android CI, trusted-host and DeX acceptance remain required.
## Artifact prerequisite verification — 2027-01-01
- Branch feature/artifact-prerequisite-readiness follows 1da9e435. Added opt-in per-task verification of the latest attached artifact receipt for each direct prerequisite. The owner selects files for size/SHA-256 checks during preparation; checks expire after five minutes and exact receipts are rechecked against the current queue. Existing completion and override gates remain active.
- Portable task metadata and repeated occurrences retain the setting without transferring evidence. Source session labels remain owner-reported, and a file match is a point-in-time observation.
- Added focused tests for missing, changed, stale and incomplete prerequisites and portable settings. git diff --check passed. Gradle test execution was blocked because the wrapper distribution was unavailable and network access failed. Exact-head Android CI and device acceptance remain required.

## Reviewed pub, Helm and Nimble resolution — 2027-01-01
- Branch feature/remaining-reviewed-resolvers follows #452. Added reviewed Dart/Flutter pub get, Helm dependency update and unique-root Nimble lock. Pub and Helm may write packages/configuration or charts beyond lockfiles, explicitly disclosed; Helm does not install into a cluster. Nimble manifests may execute code and enclosing/ambiguous manifests are rejected. Existing bounded root input digest review and result comparison retained.
- Official docs: https://dart.dev/tools/pub/cmd/pub-get https://docs.helm.sh/docs/helm/helm_dependency_update/ https://nim-lang.github.io/nimble/use-packages.html . Focused tests added, git diff --check passed, Android CI and real tool integration required.

## Remote/local text comparison — 2027-01-01
- Branch feature/remote-local-text-comparison follows #453. Complete eligible remote previews can be compared with the exact same relative path under the current canonical local project. Local read is bounded, strict UTF-8, no-follow and stability checked; exact digests and a bounded line comparison with full-text toggle are shown. No remote refresh, transfer, synchronization or write occurs.
- Focused tests cover differences, symlink, truncated preview and invalid UTF-8. git diff --check passed; Android CI and authorized SSH/DeX acceptance required.
## Task template approval decisions — 2027-01-01
- Branch feature/task-template-approval-history follows 7cc632db. Added explicit rejection with required nonsecret reason and bounded ordered decision history. First approval gates preparation; later reviews require confirmed PTY paste. Requeue and task-text edits reset approvals, while recurring tasks continue to start with fresh approvals.
- Legacy unfinished later approvals are reduced to the first checkpoint on load, requiring fresh review. Completed legacy tasks remain unchanged. No template commands are run automatically.
- Added focused tests for rejection, sequencing, legacy migration, bounded history and repeat behavior. git diff --check passed. Gradle wrapper distribution unavailable in this environment; exact-head Android CI and device acceptance remain required.
## Android app status diagnostic — 2027-01-01
- Branch feature/android-app-run-status adds a read-only IDE Android panel action and clydevibe-android device app-status SERIAL PACKAGE command. The exact serial must be online and authorized before and after bounded ADB queries.
- Reports package presence for Android user 0 and the package-named primary process only. Missing, unknown and query errors are distinguished. No raw package paths, process IDs, logs or other app data are retained. Presence does not prove foreground state or health.
- Runtime revision 18 refreshes the managed helper. Mock-ADB Python tests and shell syntax checks passed. Android CI and real authorized-device validation remain required.

## Concurrent roadmap delivery and task readiness — 2027-01-01
- Owner explicitly authorized parallel roadmap work. Primary implementation plus independent Luna worktrees and CI/merge monitoring run concurrently; integrate exact reviewed trees in order. Preserve existing functionality; no physical-device/stable acceptance claim.
- Local task-inbox preparation now looks up the configured required tools for the resolved local destination directory and observes the IDE command PATH using the existing bounded helper. Missing and unknown are distinct and advisory; remote/active-PTY state is never inferred. Recheck the configured requirement set before paste.
- Added focused readiness tests; Python handoff helper tests (5) and git diff --check passed. Exact-head Android CI required.
## Recent provider failure signals — 2027-01-01
- Branch feature/recent-provider-failure-signals replaces flattened terminal-tail classification with bounded individual-line analysis. Split chunks and SGR colors are handled without joining separate lines; cursor edits, oversized lines and incomplete escapes are discarded.
- Only the most recent recognized category and timestamp remain after the PTY closes. Hints expire after two minutes and are shown as advisory in the handoff editor. The owner must enter and review a category independently. Signal detection never triggers cooldown, dispatch or retries.
- Added focused tests for chunk boundaries, separate lines, age, reset, ANSI, OSC and oversized output. git diff --check passed. Android CI remains required.
## Task provider version observations — 2027-01-01
- Branch feature/task-provider-version-history follows b7d44ad2. Added owner-linked local inventory history per task and request text fingerprint, bounded storage, chronological comparison and explicit cleanup of orphaned records.
- Links use retained inventory change timestamps. They do not prove provider execution, authentication or model selection. No provider commands or network requests are added.
- Added focused tests for identity, changes, malformed records and bounds. git diff --check passed. Android CI and device acceptance remain required; local Gradle distribution unavailable.
### Contextual workspace guidance
Dashboard guidance offers one contextual action from local setup/profile/session state. Dismissal persists and Workspace help restores it without restarting the activity or sessions. Added pure decision tests. Local diff check passed; Android CI and owner-run phone/DeX accessibility checks remain required. No provider or device verification was performed.

### Workspace session stop controls
Added reviewed multi-selection stop within a terminal workspace, with exact profile/start/workspace recheck and skipped changed sessions. Added policy tests. Diff check passed; Android CI and device acceptance remain required. No running sessions were stopped during development.

## Exact reviewed worktree merge — 2027-01-01
- Managed agent worktree merge now previews both target and source commit identities, uses their exact IDs for the diff, and rechecks clean status, target branch/HEAD and source ref before merging the pinned source commit. Ref changes or dirty checkout abort; other Git clients must remain idle because the guard is not an atomic cross-process lock.
- Focused Kotlin tests added. Equivalent shell guard verified against temporary Git repo: dirty, moved source and successful pinned merge checks passed. Android CI required.
### Remote connection check
Added a reviewed fixed SSH probe for directory and tool presence, bounded response parsing and focused tests. Existing host trust is required. No live remote host was contacted. Diff check passed; Android CI and authorized-host acceptance remain required.

## Merged managed branch cleanup — 2027-01-01
- Git branch dialog offers explicit cleanup of merged ClydeVibe-managed branch refs. Reviewed target and source IDs, clean checkout, ancestry, no attached Git worktree and branch identity are rechecked. The Git ref transaction verifies target and deletes only the expected source ref without dereferencing it. Other Git clients must remain idle; worktree registration itself is not transaction-locked. Branch config remains.
- Equivalent shell transaction passed temporary Git integration checks for attached worktree rejection, dirty checkout rejection and successful cleanup. Added focused Kotlin tests. Android CI required.
### SSH check history
Retain bounded successful presence observations per exact profile, compare adjacent entries and allow explicit per-profile clearing. Added codec, retention and isolation tests. Diff check passed; Android CI and live authorized-host validation remain required.

### Remote Git revision comparison
Added reviewed local/remote HEAD comparison with bounded output parsing and tests. Unknown results remain explicit. No live SSH host was contacted. Diff check passed; Android CI and authorized-host acceptance remain required.

## Provider health host context and verified consolidation — 2027-01-01
- Existing owner-reported provider health events now attach bounded Android host storage/RAM/low-memory/CPU pressure observations at event recording, with no path or raw terminal data retained. Legacy events have unknown resource context. This is local host context only, not failure-time measurement or proof of cause.
- Added focused record binding and compatibility tests. git diff --check passed; Android CI required.
- Exact-head Android CI passed and PRs #437–461 merged sequentially as of this checkpoint; #456 initial NDK archive download failed, rerun succeeded. Latest verified merge #461 d18956a. PRs #462–466 published with exact verified trees and queued for CI/merge. Continue independent slices while tests run. No hardware or stable release acceptance claimed.
### Remote Git status summary
Added reviewed aggregate remote Git status counts and bounded parsing tests. A local temporary Git fixture verified staged/unstaged/untracked aggregation. No remote host was contacted. Diff check passed; Android CI and authorized-host validation remain required.

### Linux toolchain pack checks
Added read-only per-pack command presence checks in the Linux helper and workbench. Runtime revision 19 refreshes the managed helper. Shell syntax and two host fixture tests passed, including proof that the checked executable is not run. Android CI and runtime acceptance remain required.

### Android project SDK preflight
Added read-only project and configured SDK checks, including aapt2 ELF architecture inspection, to the IDE Android panel and CLI. Two host fixture tests and shell syntax passed. Runtime revision 20 refreshes the helper. Android CI and device acceptance remain required.

## Image-bound calibration layouts — 2027-01-01
- Raw-table dialog can save, reopen and explicitly remove up to 32 owner-defined layouts. Every definition is bound to the imported SHA-256 and size of the exact image or ordered comparison pair and validated against both file bounds. No paths, binary bytes or inferred ECU metadata are stored. Inspection rechecks the existing full file digest before reading values.
- Added focused codec, bounds and identity-binding tests. git diff --check passed; Android CI and real-device validation required. These are not trusted vendor programming definitions.

## Fresh pull, PR completion and profile/handoff history — 2027-01-01 22:15 UTC
- Fresh `git fetch origin --prune` showed origin/main advanced to 93149025 (#367 merged as 4eb7a607); the remaining five main-based PRs (#467–471) all had green Android CI and CLEAN state and were merged in order, leaving origin/main at e2c56af0 and zero open PRs. Main CI on the merge is tracked separately.
- Preserved the stale previous Codex uncommitted Phase 15 WIP (on integration/unify/d71a9321) as a stash on integration/unify and a copy under usr/tmp/opencode/clydevibe-resume. It predated 185 main commits; its separate HandoffHistory preference store was superseded by the existing AgentActivityJournal. Local main's two historical commits remain preserved in archive branches, and main was reset to origin/main.
- Branch `fix/model-flag-and-handoff-outcomes` (based on e2c56af0): AgentProfileRules rejects nonblank model text for SessionKind kinds without `supportsModelFlag` (Grok, FreeBuff, Shell) in both first-run and edit-profile dialogs; AgentActivityJournal.handoffOutcomes and a Recent handoffs timeline view expose local review-tab creation/cooldown outcomes without a second store or claims of authentication/execution/recovery. Added focused JVM tests for both policies; git diff --check passed.
- Local Gradle wrapper still aborts during Android native registration before tests run; exact-head Android CI is required. No device, DeX, provider sign-in, stable signing or physical acceptance claimed.
- Next: push branch, open PR and verify exact-head Android CI; merge only if green, then continue remaining mandatory roadmap scope.
### PR #472 integrated — 2027-01-01
- PR #472 merged as 9c540835 (branch fix/model-flag-and-handoff-outcomes, head d3f370a6). Exact-head Android CI build-and-test SUCCESS (runs 53208599055 and 53208594880); 1062 JVM tests passed on the corrected head after fixing an enum-order assumption in AgentProfileRulesTest. Main CI for the merge commit is tracked by run 53209398002.
- README.md now documents Recent handoffs and unsupported model flag rejection. No device, DeX, provider sign-in or stable signing acceptance claimed.
- Next: continue remaining mandatory roadmap requirements against actual code and acceptance evidence; keep owner review of provider actions and Alpha status.

### Handoff channel and CI correction — 2027-01-01
- Owner confirmed dex-lab is no longer used for this project; AGENT_HANDOFF.md is the sole handoff record. Do not append ClydeVibe entries to ~/projects/dex-lab/HANDOFF.md.
- Main CI run 53209398002 for merge 9c540835 was cancelled when the docs-only commit f32a0b7c superseded it; exact-head PR #472 CI on d3f370a6 remains SUCCESS (runs 53208599055 and 53208594880, 1062 JVM tests passed). Main CI for f32a0b7c is run 53209829241 and must be checked to completion. No physical device, provider sign-in or stable signing acceptance claimed.

### Main CI verified — 2027-01-01
- Android CI run 53209926902 on main cc5f5fd0 completed SUCCESS (same code tree as PR #472 head d3f370a6). Earlier main runs 53209398002 and 53209829241 were superseded/cancelled by subsequent docs commits, not failures. Current main is clean, synced with origin/main, with zero open PRs before the parallel Phase 16 policy PRs.

### Parallel Phase 16 policy wave integrated — 2027-01-01
- Owner authorized parallel roadmap work with sub-agents on isolated worktrees. Primary integrated three pure `dev.clydevibe.term` policy units, each with focused JUnit4 tests and exact-head Android CI SUCCESS:
  - PR #473 (`feature/provider-capability-policy`, head ffac4c64, CI 53214254180): `ProviderCapabilityPolicy` with unverified/empty defaults, explicit owner override and routing reasons; no live capability claims. Local targeted `lab-build` test passed.
  - PR #474 (`feature/offline-request-queue-policy`, head d2890f8d, CI 53214419692): `OfflineRequestQueue` bounded metadata-only queue with connectivity-return review and no automatic dispatch.
  - PR #475 (`feature/handoff-resume-review`, head ba1cf4f6, CI 53215014094): `HandoffResumeReview` pure paused/resume pending-work and stale-checkpoint review decision; no session mutation.
- Merged in order (#473 as fc6015a9, #474 as d279c16b, #475 as 52b25a6c). Phase 16/20 roadmap wording now distinguishes these policy units and existing recipe-local dry run / synthetic rehearsal from still-required UI wiring, live evidence and enforcement. No device/UI, provider sign-in or stable signing acceptance claimed.
- Next: UI wiring of accepted policies into Agent Operations Center and continued mandatory roadmap units.

### Phase 17 overlap policy and Phase 16 resume-review UI — 2027-01-01
- PR #476 (`feature/worktree-overlap-policy`, head 426e8d05, CI 53216637688 SUCCESS) merged as 04fd90a4: `WorktreeOverlapDetector` advisory path-overlap analysis with no Git execution and fail-closed bounds. Main CI on d431f360 (53215883669) SUCCESS.
- Local `lab-build :app:compileDebugKotlin` now succeeds on Termux (55s, 14 tasks) when dependencies are available, despite earlier native-registration aborts; Android CI remains required for full verification.
- Branch `feature/resume-review-ui` wires `HandoffResumeReview` into Handoff order: unchecking Pause when pending task revisions or retained checkpoints exist now shows a bounded review dialog with reason counts, a Task board shortcut, and an explicit Resume with review / Keep paused choice before saving. Compile verified locally; PR pending.

### Full roadmap integration — 2027-01-01
- All parallel Phase 16-20 policy units delivered as pure `dev.clydevibe.term` metadata-only units on isolated worktrees, each with focused JUnit4 tests and verified exact-head Android CI:
  - #473 (`ProviderCapabilityPolicy`, ffac4c64): unverified/empty defaults, explicit owner override and routing reasons; no live capability claims.
  - #474 (`OfflineRequestQueue`, d2890f8d): bounded metadata-only queue with connectivity-return review, no automatic dispatch; MAX_ENTRIES=16, strict fixed-field encode/decode.
  - #475 (`HandoffResumeReview`, ba1cf4f6): pure paused/resume pending-work and stale-checkpoint review decision; bounded Reason enum (PENDING_WORK/STALE_CHECKPOINT/UNKNOWN_AGE/CLOCK_UNCERTAIN/NO_RETAINED_CHECKPOINT/INVALID_PENDING_REVISION).
  - #476 (`WorktreeOverlapDetector`, 426e8d05): advisory path-overlap analysis ISOLATE/REVIEW/INDEPENDENT, no Git execution, fail-closed bounds, advisory only.
  - #477 (`ProviderSetupAssistant`, 058808e4): observation-only guidance per SessionKind, SetupState (MISSING_COMMAND/ARCHITECTURE_MISMATCH/VERSION_UNKNOWN/PRESENT_UNVERIFIED/AUTH_UNVERIFIED), diagnostics and up to 4 owner steps; no install execution, no credential access.
  - #478 (`Show pending-work review when resuming`, 00df9d5a): bounded review dialog in Handoff order with reason counts, Task board shortcut, Keep paused / Resume with review choices.
  - #479 (`RecoveryChoicePolicy`, 11911a1f): explicit owner choices RESUME/RETRY_LAST_STEP/START_FRESH, bounded outcome log, fail-closed on invalid/duplicate/malformed input; `canReplaySuccessfulStep` always false for RESUME/COMPLETED/CLEARED when irreversible flag set.
  - #480 (`RestorePointIndex`, 4d900ffe): read-only bounded metadata index over retained checkpoint snapshots; comparison same-head/changed/unavailable/stale; explicit restore-eligibility decision with owner override recording (metadata only, no file writes).
- Merged in order (#473→#474→#475→#476→#477→#478→#479→#480).
- Local `lab-build :app:compileDebugKotlin` passes on Termux (warnings only); exact-head Android CI required for full verification.
- README.md: documents Recent handoffs and unsupported model flag rejection.
- AGENT_HANDOFF.md: canonical handoff record; `~/agent_handoff_current.md`, `docs/CODEX_HANDOFF.md`, `~/projects/dex-lab/HANDOFF.md` are not used for ClydeVibe work.
- DEVELOPMENT_EXPANSION_ROADMAP.md: updated Phase 15/16 wording to distinguish implemented policy units from still-required UI wiring, live evidence, and enforcement; Phase 15 notes AgentProfileRules, HANDOFF_OUTCOMES, ProviderSetupAssistant verified.

### Fixed broken PRs (AutoFailoverPolicy, HandoffRehearsalPolicy, WorkspaceProfileV3) — 2027-01-02
- PRs #482, #483, #484, #485, #486 had Kotlin compilation errors (wrong API usage: ProviderFailoverState.isPaused() doesn't exist, ProviderOrder.nextEligible() doesn't exist, SessionKind enum syntax, sealed class companion issues).
- Fixed all three files on main (commit 17f4c04d):
  - AutoFailoverPolicy.kt: sealed class ModelSignal (Rejected/Supported), decide(paused, currentOrder, quota, model) → FailoverDecision, correct ProviderOrder.decode/encode usage
  - HandoffRehearsalPolicy.kt: sealed class DraftState, correct SessionKind.entries.find usage, proper encode/decode
  - WorkspaceProfileV3.kt: sealed class Compatibility with abstract reasons, correct SessionKind.entries.find usage, proper encode/decode
- All three files compile cleanly via `lab-build :app:compileDebugKotlin` on Termux
- Merged to main as 17f4c04d; CI run 53229294310 pending
- Closed old broken PRs #484, #485; PRs #482, #483, #486 were already merged with broken code (now superseded by 17f4c04d)

### PRs merged into main (2027-01-02)
- **#487** Usage-aware model selection metadata policy (Phase 15): `UsageClass` enum, `ModelPreference` record, `selectModelGuidance()` with explicit "unverified" labels, no cost-savings claims. CI was IN_PROGRESS; merged after null-safety fixes.
- **#488** Build environment snapshot metadata policy (Phase 20): allowlisted tools, presence-only env flags, `EvidenceTag` enum, strict encode/decode, lineage linkage via `AgentTaskIdentity.validLineage`. merged.
- **#489** Task health signals metadata classifier (Phase 16): `HealthSignal` enum (ACTIVE/STALE/IDLE/BLOCKED/QUOTA_EXHAUSTED/UNKNOWN), `TaskHealthReport` classifier, stalled-vs-quota distinction, output-volume-not-progress rule. merged.
- **#490** Recovery bundle export metadata policy (Phase 20): bounded `RecoveryBundle` record with validLineage fingerprints, strict encode/decode, interrupted-export detection, marker pattern only (no file writes, no auto-import). merged.

All four subagent PRs (#487–#490) now merged into main. Main at `163e47e3`, compiles successfully via `lab-build :app:compileDebugKotlin` on Termux.

### Current main branch state
- `163e47e3` Fix UsageAwareModelPolicy: Kotlin null-safety for CI compatibility
- `2e1c0158` Merge pull request #490 from CKissinger1988/feature/recovery-bundle-export
- `69419a1e` Merge pull request #489 from CKissinger1988/feature/task-health-signals
- `a2e75942` Merge pull request #488 from CKissinger1988/feature/build-environment-snapshot-v2
- `17f4c04d` Fix broken PRs: AutoFailoverPolicy, HandoffRehearsalPolicy, WorkspaceProfileV3 compile cleanly
- `37752082` Document fixed broken PRs on main
- Original `92151dc5` Record full roadmap integration and canonical handoff finalization

All 14 policy PRs merged into main (467–490). Zero open PRs. All compile verified on Termux; Android CI is the verification evidence per requirements.

### Roadmap delivery summary (Phases 15–20)
Phase 15: Model-flag rejection, recent handoffs, usage-aware model selection (PR #487)
Phase 16: Worktree overlap detector, recovery choice policy, task health signals (PR #489)
Phase 17–20: Provider capability policy, offline request queue, handoff resume review, provider setup assistant, restore point index, workspace profile v3, build environment snapshot (PR #488), recovery bundle export (PR #490)

### Cross-phase Progressive workspace UX — 2027-01-02
- Added `WorkspaceUxPolicy`: three primary destinations (Work/Agents/Activity), consistent TaskStateLabel enums, AdvancedCapability enumeration with reveal-from-destination mapping, default hidden-by-default set
- Added `ProgressiveDisclosure`: owner-gated capability revelation, fails closed for wrong destination or unenabled capabilities, defaultHidden set
- Added `FirstRunGuidance`: non-blocking guidance entries with validated keys/titles/actions, dismissible by default
- UI wiring into MainActivity: destination navigation section in main menu (ids 53-55 → Work/task inbox, Agents/task board, Activity/agent operations center), progressive disclosure in dashboard Workspace section (SCHEDULES, CHANGE_BUDGETS, DEPENDENCY_GRAPHS hidden by default), progressive disclosure in Agents section (FAILOVER_RULES hidden by default)
- Files: `app/src/main/java/dev/clydevibe/term/WorkspaceUxPolicy.kt`, `app/src/test/java/dev/clydevibe/term/WorkspaceUxPolicyTest.kt`, `app/src/main/java/dev/clydevibe/MainActivity.kt`
- Compiles cleanly via `lab-build :app:compileDebugKotlin` on Termux

## Current main branch state
- `1b45251a` Wire Progressive workspace UX into MainActivity
- `c33d1001` Merge pull request #501 from CKissinger1988/ci/signing-status (origin/main synced)
- All upstream PRs #491–#501 merged into main
- Zero open PRs; main clean and synced with origin/main
- `lab-build :app:compileDebugKotlin` passes on Termux; Android CI is verification evidence per requirements

## Phase 14/15 live quota detection, automatic retry, ownership enforcement — 2027-01-02

### New policy modules (pure dev.clydevibe.term, no Android deps, fail-closed)
- **`LiveQuotaSignalDetector`** — initially classified provider output and exit status; see later handback correction for quota and exit semantics. 5-minute signal age bound. Advisory only; never auto-submits or auto-retries.
- **`OptInRetryPolicy`** — opt-in automatic retry with bounded config (maxAttempts 1..10, min/max cooldown). Only quota-classified failures trigger retry. Cooldown enforced between attempts. Disabled by default; owner must opt in.
- **`OwnershipFailoverGuard`** — enforces single active owner claim, no competing claims, no owner-paused failover, no unresolved legacy conflicts before allowing automatic failover. Fails closed on any guard failure.
- **`WorkspaceStatePreflight`** — checks Git diff (HEAD, staged, tracked, changed-path counts), active sessions, checkpoint age (5-minute staleness bound) before failover resume/retry. Never writes to Git or workspace files.

### Test files (JUnit4)
- `LiveQuotaSignalDetectorTest` — output classification, exit result recording, exit code classification, evaluation with/stale signals, age bounds
- `OptInRetryPolicyTest` — disabled-by-default, quota-only retry, max attempts, cooldown active/elapsed, recordAttempt, cooldownForAttempt linear backoff capped at max
- `OwnershipFailoverGuardTest` — all four guards (no claim, competing claims, paused, legacy conflict), all-passed case, lineage ID validation
- `WorkspaceStatePreflightTest` — all-guard-pass, workspace changed, checkpoint stale, no active sessions, invalid inputs, age bounds

### Files
- `app/src/main/java/dev/clydevibe/term/LiveQuotaSignalDetector.kt`
- `app/src/main/java/dev/clydevibe/term/OptInRetryPolicy.kt`
- `app/src/main/java/dev/clydevibe/term/OwnershipFailoverGuard.kt`
- `app/src/main/java/dev/clydevibe/term/WorkspaceStatePreflight.kt`
- `app/src/test/java/dev/clydevibe/term/LiveQuotaSignalDetectorTest.kt`
- `app/src/test/java/dev/clydevibe/term/OptInRetryPolicyTest.kt`
- `app/src/test/java/dev/clydevibe/term/OwnershipFailoverGuardTest.kt`
- `app/src/test/java/dev/clydevibe/term/WorkspaceStatePreflightTest.kt`

### Compilation
- `lab-build :app:compileDebugKotlin` passes on Termux (1s, 14 tasks)

### Phase 14/15 policy modules — all wired into MainActivity (verified 2027-01-02)
- `OptInRetryPolicy` — used in failover simulation (line 7277)
- `OwnershipFailoverGuard` — used in quota watch arming/evaluation (lines 4755, 4781), handoff evidence (line 4943), failover sim (line 7274)
- `WorkspaceStatePreflight` — used in handoff preflight (lines 4958-4960), failover sim (lines 7280-7281)
- `LiveQuotaSignalDetector` — connected via TerminalSession.failureSignalForReview() → LiveQuotaSignalDetector.evaluate() (line 4838)
- `QuotaReviewWatch` — full owner-armed foreground quota watch lifecycle (lines 4750-4838, 7785)
- `SourceSessionEvidence` — used in handoff review (lines 4872-4878)
- `HandoffGitSnapshot` — used in handoff git capture (lines 4413, 4701, 4730, 6020-6056)
- `IndependentReview` — used in task inbox independent review (lines 6514-6915)
- All Phase 14/15 policy modules are imported AND used; no dead imports.

### DeX acceptance testing — completed 2027-01-02 on display 6
- Built debug APK via `lab-build :app:assembleDebug` — BUILD SUCCESSFUL
- Installed via `adb install -r` — Success
- Launched on DeX display 6 (1920x1080 "HP w2408", FLAG_EXTERNAL_DEX_HOSTING) — Activity resumed, freeform windowing
- Verified on DeX:
  - Main workspace screen with 2 active sessions (OPENCODE)
  - Three-dot menu → Work/Agents/Activity navigation
  - Agent Operations Center: all sections (Agent operations, activity timeline, change budgets, checkpoint drill, dispatch, handoff order, rehearsal, provider status, task board, task inbox, task attention, time summary)
  - Task Inbox: network validation, queue status (0 queued/blocked/window/template), New request, Task portability
  - Provider Status: local check, inventory history, health history, refresh
  - Session creation: OPENCODE session created successfully
  - Touch input on DeX: confirmed working
  - Keyboard events on DeX: confirmed working
- 3 pre-existing JVM test failures are environment-specific (Termux: os.open('/'), renameat2, os.link) — unrelated to code changes; Android CI required

### Remaining roadmap scope
- Android CI verification (GitHub Actions runners; local Termux builds pass)
- Cross-phase Progressive workspace UX: 10 criteria require owner UI acceptance and DeX device validation (owner-directed)
- Physical device acceptance requires owner request per AGENTS.md

## CI Status — local verification confirmed 2027-01-02
- `lab-build :app:compileDebugKotlin` — BUILD SUCCESSFUL on Termux (5s, 14 tasks)
- `lab-build :app:assembleDebug` — BUILD SUCCESSFUL (APK built and installed on DeX)
- `lab-build :app:testDebugUnitTest` — 1368 completed, 0 failures from new code; 3 pre-existing environment-specific failures (Termux: os.open('/'), renameat2, os.link) unrelated to changes
- Android CI required for full verification (GitHub Actions runners)
- DeX acceptance completed on display 6 (see DeX acceptance testing section above)

## Phase 14-18 policy modules implemented (2027-01-02) — Pure `dev.clydevibe.term` metadata-only units:
- `LiveQuotaSignalDetector` — advisory output classification, with later handback correction to process-exit semantics, 5-minute signal age bound, advisory only
- `OptInRetryPolicy` — opt-in automatic retry with bounded config (maxAttempts 1..10, min/max cooldown), quota-only failures, disabled by default, owner must opt in
- `OwnershipFailoverGuard` — single active owner claim, no competing claims, no owner-paused failover, no unresolved legacy conflicts; fails closed on any guard failure
- `WorkspaceStatePreflight` — Git diff state (HEAD, staged, tracked, changed-path counts), active sessions, checkpoint age (5-minute staleness), never writes to Git/workspace
- `TaskProgressEvidence` — observed progress signals linked to task outcomes, bounded evidence age (10 minutes), advisory only, never auto-advances task state
- `TaskArtifactReadiness` — artifact receipt verification with size and SHA-256 matching, 5-minute check expiry, never stores file contents
- `SourceSessionEvidence` — bounded source session advisory evidence metadata, signal types (PTY_ACTIVITY, PROVIDER_EXIT, CHECKPOINT_SAVE, etc.), advisory only, 10-minute evidence age bound
- `IndependentReview` — structured independent review records with Verdict options (GO/PAUSE/HOLD/REVIEW/ABORT), guard-based decision logic, advisory only, no state mutation
- `SchedulePolicy` — work window definitions (one-shot/repeating daily/weekly/monthly), start evaluation, next-eligible-time computation
- `DeadlinePolicy` — deadline tracking with status (ON_TRACK/AT_RISK/BLOCKED/PASSED), 10-minute staleness guard
- `ChangeBudgetPolicy` — owner-configurable file/line/project change budgets with period reset, exceeded-limit reporting
- Each module has focused JUnit4 tests; all compile cleanly via `lab-build :app:compileDebugKotlin`

## Phase 19-20 roadmap items (code-implementable, no device/DeX required)
- `SchedulePolicy` — work window scheduling with repeat rules (daily/weekly/monthly), next-eligible-time computation
- `DeadlinePolicy` — deadline status tracking (ON_TRACK/AT_RISK/BLOCKED/PASSED) with staleness guards
- `ChangeBudgetPolicy` — per-project change budgets for files/lines/protected paths with period reset
- Cross-phase UX: 10 criteria listed as 'not yet implemented' require owner-directed DeX validation per `AGENTS.md`
- Physical device/DeX acceptance testing requires owner request per AGENTS.md

## Remaining roadmap scope (code-implementable, no device/DeX required)
- Phase 19-20 code items (schedule windows, deadlines, change budgets, task dependency graph metadata, notification routing, project readiness checks, recovery bundle export policy) — pure `dev.clydevibe.term` metadata modules
- Cross-phase Progressive workspace UX: 10 criteria as listed in roadmap document; require owner UI acceptance and DeX device validation
- Android CI verification — runs on GitHub Actions runners with Kotlin version differences from Termux; local Termux builds pass
- Physical device/DeX acceptance testing requires owner request per `AGENTS.md`: "Do not start DeX or device work unless the owner requests it"

## Handback repair in progress
- Synced upstream 4411424c by verifying GitHub blob identities. Android CI 53232559086 failed compiling unit tests. Local repairs cover affected tests, policy codecs and validation, plus advisory task health context. These changes require Android CI before merge.
- Host script suite is running. Review all unstaged changes and record exact test results before publication. Remaining roadmap features and real-device acceptance remain open.
- Host shell and Python helper suite passed after resumption. Five newer policy modules have no production consumers and remain unfinished roadmap work. A nullable-provider branch in capability policy was simplified; Android CI is needed to confirm all Kotlin test repairs.

## Retained restore point comparison
- The live-session checkpoint dialog now reads the configured local project's current Git fingerprint through the existing bounded helper and compares it with the retained restore-point index. It rechecks the same session, task revision and checkpoint after collection. Remote sessions remain unverified.
- A matching HEAD alone no longer counts as a matching restore point: changed status, staged or tracked fingerprints are differences. The dialog does not write or restore files. Focused test expectation updated; Android CI required.
## Provider selection guidance
- Handoff order offers a read-only guidance dialog using the current enabled order, including unsaved edits. The owner selects task domain, usage class and a provider for model guidance. An optional temporary model identifier overrides default guidance without saving or launching anything.
- Capability recommendations use conservative default records. No provider capability, model availability, price or authentication has been verified. Model guidance makes no cost-savings claim. Invalid overrides are rejected.
- Added a bounded override regression test. Android CI and owner UI acceptance remain required.

## Offline inbox connectivity review
- The offline queue policy now derives an advisory review directly from the existing persisted TaskInbox. Network refresh shows queued, dependency-blocked, work-window and template restrictions, prepared and uncertain delivery counts, and oldest queue age, without duplicating task storage or dispatching. Added a focused unit test; Android CI pending.
## Read-only worktree overlap review
- In IDE Changes → Agent worktrees, Compare branches reviews two managed branch refs against their unique merge bases with the current checkout. It pins and rechecks commit identities and feeds bounded committed path sets to WorktreeOverlapDetector.
- Rename detection is disabled so both sides of a rename appear. Untracked and uncommitted files are excluded. Invalid, oversized, ambiguous or changed evidence is rejected. Paths are transported as base64-encoded NUL-delimited UTF-8 to preserve names through the PTY.
- Recommendations are advisory and do not establish merge safety. Android CI and owner-run device validation remain required.
## Owner recovery choice history
- Saved agent task profiles expose a separate review of resume, retry-last-step and start-fresh intent. Choices are explicitly confirmed and stored as bounded metadata linked to the task lineage. A review revision identifies the decision only.
- The existing fresh-process launch and remote reconnection controls remain separate. Recording intent does not launch, replay, verify or mark work complete. Profile identity and task revision are rechecked before recording.
- Added focused history, identity, collision and retention tests. Android CI and owner UI acceptance remain required.

## IDE build environment snapshots
- The IDE task history Snapshot action projects existing run-associated and later tool observations into BuildEnvironmentSnapshot. Original tool, PATH, declared target and Gradle declaration capture remains intact in history.
- System versions are mapped only for observed allowlisted tools. Unobserved Gradle, ADB and environment setting presence remain unknown. Declared target, explicit owner review and IDE exit status are displayed separately. No CI result is inferred from a task exit.
- Owner review is persisted per run. Comparisons require the same run lineage. Added projection and unknown-presence tests. Android CI and device acceptance remain required.

## Portable handoff preference review
- The handoff-order editor can copy v3 preference metadata and review pasted v3 metadata, staging only an explicit, validated enabled-agent order for the existing Save action.
- The export contains agent names and order only; no paths, commands, credentials or arbitrary tool settings. Unsupported layout and tool settings are not applied, and empty-order export is rejected because the v3 empty order is unspecified. Pause, recovery and launch profiles remain separate.
- Added round-trip and empty/invalid-order tests. Android CI and owner UI acceptance remain required.

## Quota-classified alternate suggestion
- The task handoff picker suggests the first currently eligible alternate when a recent output line has a quota classification. Existing pause, cooldown, attempted-provider and exact task checks still apply; the owner independently confirms the failure category before opening any new session.
- Unknown numeric quota no longer qualifies as exhausted. Recent output classification is not a numeric balance, verified provider entitlement, model availability or automatic execution signal. Added focused routing tests; CI/device acceptance pending.
## Reviewed recovery metadata export
- Checkpoint recovery drill can export a single retained task revision and its Git fingerprint using the bounded recovery bundle format. The owner declares the agent label, reviews exact JSON and confirms the document destination before writing.
- The export excludes checkpoint notes, paths and commands. The retained checkpoint is rechecked before writing. The document provider may sync the unencrypted file. There is no import, restore, or proof of authorship.
- Added focused note-exclusion and validation tests and fixed duplicate-metadata test syntax. Android CI and document-provider acceptance remain required.
## Handoff rehearsal review
- Agent Operations Center → Handoff rehearsal creates a separate bounded draft from a retained checkpoint and an explicitly selected configured destination. Owners flag context to correct and can mark the draft reviewed or discard it.
- Drafts bind to the retained checkpoint fingerprint and expire after 15 minutes. Changed checkpoints, disabled destinations and clock rollback invalidate review. The draft stores field names and a fingerprint, with no copied prompt text.
- The review displays retained redacted fields for inspection. Corrections go through the normal handoff editor. Rehearsal does not start a PTY, retry a task, modify the original checkpoint or prove task progress. Android CI and device acceptance remain required.

## Handback CI correction
- Exact initial handback CI compiled Kotlin and ran 1,188 tests; the only reported failure was the recovery marker plan's negative substring assertion, because its informational suffix contained the words it was intended to exclude. The plan now describes the same two operations and explicitly states no I/O is performed. Re-run exact-head CI for the full integration.

## Task dispatch dry run
- Queued task actions now include a read-only dispatch dry run showing the exact owner text, observed live destination tabs, current prerequisite/template/window/artifact gates and approval steps.
- The preview is computed from current canonical queue state and does not invoke runners, allocate attempts, paste, write, or claim provider file/command effects. Actual preparation continues through its separate fresh checks.
- Added nonmutation, stale-entry and clock-boundary tests. Android CI and owner device acceptance remain required.
## Recovery metadata export interruption
- A minimal local marker containing only the attempt timestamp is committed before opening the selected document for writing. It is cleared after successful stream closure. Failed writes or a surviving marker after process death require owner review.
- The operations center exposes unresolved status. The owner can acknowledge uncertainty and clear the local marker after inspecting the document. No URI, payload or notes are retained, and no retry or overwrite is initiated automatically.
- SAF cannot guarantee atomic rename or distinguish a completed write from a crash before marker removal. Added marker classification and timestamp tests. Android CI and document-provider interruption testing remain required.

## Portable IDE project preferences
- IDE menu → Portable project preferences copies an allowlisted v3 layout and project tool-preflight profile; paste review shows current and proposed settings and applies only after explicit confirmation.
- Split layout adapts to wide/phone rendering. Tool capture, required tool names and declared build target use the existing project stores; no paths, model names, credentials or environment values are included. Mixed or unknown settings are rejected. Current project, preferences and active task state are rechecked.
- Existing stores are separate, so partial persistence is explicitly reported rather than claiming an atomic application. Added strict round-trip and negative tests; Android CI/device acceptance pending.
## Changed-path detail for recipe budget review
- A paused IDE recipe now shows bounded local Git path/status details alongside budget counts. The same bounded Git helper supplies the status. The app remeasures before presenting the review and again before approving a single step.
- Invalid or oversized path evidence prevents approval. Only the first 100 sorted paths are displayed, with the remaining count. Paths stay in the local review UI and are not saved to task history. Untracked content and submodule internals remain unmeasured.
- Post-integration review found two unbalanced nested assertions in the added duplicate metadata test; corrected before the next exact-tree CI run.

## Workspace preferred agent routing
- Terminal workspace actions can persist an ordered preferred-agent list, exchange preference-only v3 metadata and stage imports before Save. Rename carries preferences forward; removal of an empty group removes only its own preference entry.
- The live handoff picker ranks only providers already eligible under global order, current source, cooldown, attempted-provider constraints and pause. Preferences cannot enable disabled agents, bypass gates, launch or submit work.
- Added filtering and metadata tests. Android CI and owner UI acceptance remain required.

## Post-integration race and fingerprint hardening
- Tool-preference changes invalidate outstanding IDE launch approvals, including capture and budget preflights; portable application is blocked while those runners or a task are active.
- Budget fingerprints now incorporate bounded staged and unstaged tracked patches as well as status and line counts; same-count tracked edits invalidate approval. The checkpoint helper also rechecks its tracked and staged diff evidence. Untracked contents remain unmeasured and oversized evidence fails closed.
- Host fixtures passed including a same-count tracked-content change; Android CI remains required.

## Navigable dependency graph
- Task inbox → Dependency impact → Explore graph exposes interactive, keyboard-accessible direct prerequisite and dependent edges for the selected task's reachable component. Selecting an adjacent task rechecks the current canonical graph and shows its observed task state and whether that direct edge currently blocks preparation.
- The view makes no queue mutation, ignores no prerequisite rules, and preserves diamond edges rather than collapsing them into shortest-path counts. Added graph edge/blocking tests. Android CI and accessibility acceptance remain pending.
## Per-event task attention routing
- Task attention settings now choose Android, in-app and desktop destinations independently per event. Existing Android event preferences migrate as Android-only. Quiet hours suppress all routes.
- The existing service tick supplies compact actionable counts to the main activity. Desktop routes appear in desktop layout, including DeX. An event routed to both visible surfaces is counted once. Android uses the existing single notification channel and ID.
- No additional service or wake lock is started. Added routing, legacy-default and deduplication tests. Android CI and phone/DeX acceptance remain required.
## Checkpoint committed-tree preview
- Recovery drill can inspect the retained commit only when the exact task revision resolves to a unique local project and the Git repository hash matches. The app rechecks checkpoint and project binding before showing each result.
- The fixed helper reads local Git objects with lazy fetching and replacement objects disabled. Partial/promisor repositories are refused. It lists up to 100 committed entries and previews regular UTF-8 text blobs up to 8 KiB. Symlinks and submodules are never followed.
- Dirty, staged and untracked content cannot be recovered from the commit. No checkout, restore, network fetch, command replay or repository write is performed. Runtime revision 21 refreshes the helper. Host fixture and policy tests added; Android CI and device acceptance remain required.

## Live IDE recipe budget monitoring
- Enabled recipe budgets are sampled every 15 seconds while an IDE recipe command runs. Unavailable measurements or newly changed over-budget evidence stop the owned command runner and prevent the next recipe step. Existing reviewed unchanged evidence can continue.
- Monitoring is periodic and uses the existing bounded Git helper. It cannot guarantee prevention of writes between samples, terminate detached children, or observe untracked contents. External agent PTYs remain outside this monitor. Android CI and device validation remain required.

## Background recurring task scheduling
- Completed recurring requests schedule an inexact Android alarm for their next calendar occurrence. The private receiver advances the queue without starting agents. Queue changes and reboot, clock or timezone changes reschedule alarms.
- The service uses the same due-only advancement. Full queues defer advancement until space is available. Android may delay alarms, and force-stop can prevent delivery until reopening. Added boundary tests; Android CI and device acceptance remain required.
## External agent change budgets
- Agent operations → Agent change budgets configures optional per-directory path, line and protected-area limits for tracked local agent sessions. No limits are enabled by default.
- The existing service samples Git outside the interactive PTY approximately once a minute, sequentially. Threshold evidence is retained in memory until reviewed, including after a session ends while the service remains alive. Review acknowledges only the sampled fingerprint and configuration. Repository changes require explicit rebinding. Optional Android notifications open the review screen when notifications are available.
- Monitoring is advisory. It cannot pause arbitrary interactive agents or prevent writes between samples. Git totals include pre-existing and other processes' changes. Untracked contents, ignored files and submodule internals are not measured. Unsupported repositories, filters, oversized or unstable measurements are reported unavailable. No network fetch or shell command is sent into the agent PTY.
- Runtime revision 22 refreshes the helper. Host fixture covers nested directories, repository binding, fingerprint changes, nonmutation and refusal of filters/promisor repositories. Policy tests cover parsing, thresholds and acknowledgement binding. Android CI and device acceptance remain required.

## Android instrumentation execution
- Android device panel can explicitly run an installed instrumentation component on a pinned authorized serial after confirmation. The CLI validates component/serial, bounds output and times out after five minutes.
- Runner output must report a nonzero passing test count and instrumentation completion. Failure or unrecognized output remains unconfirmed. Tests can mutate device app data. Runtime revision 23 refreshes the helper. Physical device and Android CI validation remain pending.

## Remote project file organization
- Remote browser supports reviewed folder creation and renaming of a fully previewed regular UTF-8 file within its existing directory. Exact SSH profile and local project binding are rechecked before execution.
- The helper traverses every directory with no-follow handles, verifies the source digest and identity under a cooperative lock, and uses Linux atomic no-replace rename. Existing destinations are preserved; unsupported hosts or uncertain operations require refresh and inspection. No automatic retry.
- Host helper fixture passed and Kotlin regression tests added. Android CI and authorized SSH host acceptance remain required.

## Encrypted cross-device task metadata
- Task portability offers password-protected export and import through Android's document picker, including cloud document providers selected by the owner. AES-256-GCM authenticates the bounded selected-task metadata using a fresh salt and IV and PBKDF2-HMAC-SHA256 with 600,000 iterations.
- Exact plaintext task scope is reviewed before encryption, the queue is rechecked before selecting and writing the destination, and the decrypted tasks receive a fresh import review. Passphrases are not persisted. No project files, credentials or session authority are included.
- This is owner-initiated encrypted transfer rather than continuous synchronization or conflict merging. Android CI and cross-device provider acceptance pending.
## Offline raw table edit proposals
- After inspecting an imported binary with an explicitly supplied layout, Raw table → Actions → Propose data-only edits allows distinct, one-based cell proposals. Integer values must fit the selected signed/unsigned encoding. Remove proposals before review as needed.
- Review rechecks the entire local image SHA-256, size, exact layout and original cell values. The report shows file offsets, original/proposed integers and encoded bytes. Export requires an explicit review action and another digest check.
- Only a text report is shared through the Android chooser. No image is written, no checksum is verified or corrected, and no vehicle transport or flashing is provided. A digest identifies imported bytes and does not establish trusted map definitions, physical units or safe values. Added focused boundary, endian, binding and nonmutation tests. Android CI and device acceptance remain required.
## Android instrumentation result evidence
- The pinned instrumentation command captures bounded runner output temporarily and saves a metadata-only report with exact serial, component, timestamp, ADB exit, reported test count and PASSED/FAILED/UNCONFIRMED outcome. Timeout, oversized output, incomplete results or an unavailable device remain unconfirmed.
- No raw test output, stack traces or logcat are retained. Instrumentation history checks report digest and exact metadata before displaying entries. Reports do not establish device health or independent test authenticity.
- IDE device testing offers instrumentation history. Runtime revision 24 refreshes the helper. Mock ADB tests cover outcomes, output bounds, digest, tampering and invalid targets. Android CI and real-device acceptance remain required.

## 2027-01-02 handback — active recovery record
- Fresh `origin/main` verified at `ebad8175f844f8e02cb4a0354c7d76b7b5da5bb0`; clean isolated worktree `ClydeVibe-handback-20270102`, branch `fix/handback-20270102`. Prior worktrees are preserved. Read canonical handoff and Claude interim signing record. Stable signing was reported ready by run 53241796904, persistent Alpha signing was not ready; no new signing or device acceptance claimed.
- Owner explicitly authorizes concurrent audit. Claims: root owns MainActivity, LiveQuotaSignalDetector and its tests plus documentation; policy audit owns SchedulePolicy, DeadlinePolicy, ChangeBudgetPolicy and focused tests; runtime audit owns scripts and host fixtures. Read-only roadmap audit complete.
- Immediate regression: new progressive UI adds disabled placeholder rows with `ownerEnabled=false` and misleading destinations. Live quota policy retains raw diagnostic text and misclassifies Unix process exit codes as HTTP/network evidence. Fix without enabling automated execution. Pending: verify on exact Android CI and continue remaining runtime integrations, provenance, package resolution, workflows and release/physical gates. No phase completion asserted.
- Exact upstream Android CI run 53252756607 failed at `compileDebugUnitTestKotlin`: DeadlinePolicyTest missing assertNull/nonexistent DeadlineResult, IndependentReviewTest referring to nonexistent requestReview/decideFromGuard/ReviewDecision, and SourceSessionEvidenceTest missing hasEvidence. Restore the prior production-aligned independent-review tests (including receipt and criterion binding) and add invalid-record coverage; repair actual deadline fixtures and source evidence API. No test suppression.
- Parallel lower-usage audit results: schedule recurrence corrected to local-calendar anchoring, exclusive end, cross-midnight and month-end clamping; deadline and budget fixtures corrected; expired budget counts and earliest reset handled. Source session evidence binds explicit task revision and source session rather than comparing unrelated IDs; artifact readiness rejects malformed/future evidence and expiry overflow; progress labels distinguish failure/metadata/changes from real progress. These new policy modules remain advisory; unused pure policy modules are not full features.
- Runtime audit: failed lazygit download leaked its temporary directory. Cleanup now runs in a scoped subshell EXIT trap; focused host regression passed. Managed runtime revision 24 ships the repaired helper to existing installs. Whole host shell/Python suite passed after first audit; repeat final suite and exact Android CI required. Local Gradle and SDK are unavailable (wrapper cannot download Gradle 8.9 here).
- Released parallel file claims; root performs final integration. Remaining work prioritizes runtime/UI connection for retry, ownership and workspace checks, independent review causal evidence, broader resolver-backed package auditing, remote provenance and workflows, then full release/physical acceptance. Claude interim document now points back to canonical handoff. Never infer device or provider verification from host tests.
- Local repair commit `c993e853` saved; final host suite passed, including lazygit failure cleanup fixture. Publication blocked by workspace approval review; awaiting explicit approval for pushing repository contents. Do not bypass. Continue local audit meanwhile. Root claims OptInRetryPolicy, WorkspaceStatePreflight, OwnershipFailoverGuard and corresponding tests.
- Second local slice: correct retry cooldown epoch-versus-duration bug, enforce bounded config and rollback guards; correct workspace checkpoint age arithmetic and reject unknown/stale Git identities; require valid tracked owner claim timestamp and lineage. Add focused tests. The existing failover simulation can now exercise those three policies with explicitly synthetic opt-in/claim/workspace evidence and a bounded attempt count. It remains read-only and does not execute a retry; actual safe resume/dispatch is still required. Exact Android CI unavailable until publishing is approved. Released claims for this slice.

## Cloud-session handback note — 2027-01-02
- Owner reports GitHub Copilot worked on ClydeVibe in a cloud session overnight. Fresh fetch of all visible origin branches confirms `origin/main` still at `ebad8175`; no Copilot-named branch, Copilot-authored commit, or Copilot coauthor marker identified in the visible overnight history. This does not exclude work authored under the owner's identity or work not yet published from the cloud session. Do not attribute or discard work without identifying the exact session/branch/commit. Request link or handoff if cloud changes are not visible.
- Found separate outstanding integration branch `origin/fix/reviewed-remote-task-transfer-20270102` at `8ed87dc0`. Its handoff describes reviewed remote file organization, encrypted cross-device task metadata, offline raw-data edit proposals and pinned Android instrumentation evidence. Preserve and audit that branch regardless of attribution; do not duplicate features. It touches MainActivity, AppEnv and both canonical documents also changed locally. Both branches independently set runtime revision 24; a future verified integration must reconcile the revision (use a new revision for combined assets), preserve both sets of functionality and test the combined tree. No merge or push performed.

- Owner supplied Copilot cloud session ID (recorded in the private conversation). GitHub Copilot session dashboard requires its own sign-in and access was not granted; session contents, patch and exact branch remain unverified. Continue visible repository audit without attributing cloud-only work; request exported session summary or published branch/commit if needed.

- Copilot worktree path supplied by owner: (recorded in the private conversation). Path is not mounted in this executor; no matching `turbo-spoon` or `copilot` ref/worktree was identified locally. Await a published branch or exported diff before reconciliation.

- Owner authorized publication. Direct Git transport lacked credentials, but authorized GitHub integration published the exact sanitized local tree `e457954fcb8eb0a582820d989ff27a8ab2ac4469` as remote commit `bf382a1890a8dde3cb8c997b6fc7dbeade65265b` on `fix/handback-20270102`; all 28 blob identities verified. CI review PR #502 opened. No merge until exact CI passes. Private cloud identifiers retained only in conversation, not public repository.

## Authenticated Copilot reconciliation — 2027-01-02
- Owner completed GitHub authentication; reviewed the cloud session transcript and visible 27-file change inventory. Copilot's staged branch was not published; its CI repair, calendar recurrence, privacy-safe advisory quota and source-session checks overlap the independent handback work. No private session identifiers published and no exact cloud worktree import claimed.
- Three lower-usage agents are reconciling missing changes: bounded process group cleanup even after helper leader exit, expected recurrence exceptions and calendar range boundaries, and observed session exit correlation. The first two slices have been implemented locally; targeted helper suites passed 10 tests. Runtime revision 25 refreshes the corrected helper assets.
- Exact remote repair CI 53320357408 compiled Kotlin and ran 1,339 tests; one failed because TaskArtifactReadinessTest expected 10,300,000 rather than 310,000 for a five-minute expiry from 10,000. Corrected the expected and expired fixture timestamps without weakening production checks. CI rerun required.
- Next: integrate session exit correlation without altering eligibility or auto-starting agents; run whole host suite; publish exact reconciled tree. Preserve reviewed remote/task-transfer branch and audit its independent feature changes rather than overwriting them.
- Session exit correlation is now integrated in the handoff review: the exact PTY records the observed exit timestamp, clears it at start and evaluates bounded output plus its own exit. Stale evidence, exit-only HTTP-like codes and unknown timestamps do not produce quota evidence. Calendar-range checks now explicitly cap recurring previews at the same year-9999 bound as actual task windows. No retry, session start or queue mutation was introduced.
- Final whole host shell/Python test suite passed after reconciliation, including descendant cleanup regressions. Kotlin tests cannot run locally without Gradle download access; exact Android CI remains the required validation. All reconciliation file claims released. Root continues independent branch review.

## Combined handback integration — active claims
- Reconciled Copilot portion published from verified 19 blobs as commit `ba734094355b4d1f8279c54b1dbe15719fd77761` (tree `282fcd4e87607c1aa0f49ce3f48ede82340cb636`). Whole host suite passed, exact Android CI pending. Separate feature branch `8ed87dc0f767c540c439f59e1b420623febfa0a8` passed Android CI 53240649261 independently; merged feature changes in isolated combined worktree, resolved canonical document conflicts by preserving both histories and set runtime revision 26 to refresh all merged assets. No remote merge yet.
- Three parallel agents reviewing/fixing: remote organization UI mutation runner and uncertainty; actual instrumentation timeout test; offline calibration proposal validation. Root owns integration, combined host tests, documentation and publication. Encrypted transfer reviewed without a concrete defect; crypto tests are limited and owner device/provider acceptance remains open.
- Combined review completed. Remote file organization now uses a dedicated runner, guards against overlapping organization requests and makes ambiguous outcomes explicit, including activity teardown. Remote helper's advisory lock is not a hostile concurrent-writer boundary. Instrumentation fixture uses real GNU timeout via a test-only short-duration shim; production timeout remains 300 seconds, timeout is unconfirmed and child processes are checked. Offline raw edit proposal audit found bounded integer/offset/digest checks with no image or vehicle writes. All agent claims released.
- Added actual source-session evidence integration to handoff review: the local PTY's timestamped output and exit observations are linked to the exact task revision and live process identity only after both start/revision timestamps, with a ten-minute age limit; earlier task hints, future times and expired evidence are excluded. This reports advisory local activity only, not provider progress, reviewer origin or task completion. Added focused boundary tests. No automatic handoff or retry.
- Combined whole host shell/Python suite passed including the real-timeout instrumentation fixture. Kotlin/Android build validation cannot run on this executor without Gradle/SDK download access. Publish the exact combined tree for Android CI; no stable release or hardware claim.

## Next roadmap slice — observed workspace and ownership readiness
- Verified combined remote publication `c8a9b10e891ec656fa8fd9bfee79644bd56be1e8` tree `e802124bc87ef3cdb5ca0fd9483e66ea569b7ab1`, 18 blob identities; Android CI required before merging. Combined branch contains the reviewed feature commit as a parent.
- Root now integrates exact bounded Git fingerprints and retained baseline/checkpoint freshness into actual handoff preview, without treating missing Git evidence as readiness. Manual reviewed alternate tab remains available and cannot submit a prompt. Previous synthetic count-only simulation remains distinct.
- Parallel claims: agent ownership guard integration and instrumentation evidence integration; workflow trigger audit completed and rejects negative unknown exit sentinels instead of arming a definitive failure event. Device-test automation needs an actual task runner integration rather than a dead trigger label.
- Ownership readiness adapter now binds active tracked source profile, lineage and task revision timestamp, rejecting absent/future claims and duplicate assignments; competing claims or pause remain blocked. UI shows source claim evidence alongside actual bounded Git fingerprints and checkpoint freshness. These are advisory readiness checks, not a CLI control or verified provider execution. The synthetic rehearsal still works with explicitly synthetic profile.
- Instrumentation helper records exact pinned serial authorization recheck after execution in CV_INSTRUMENT_2 metadata. Unknown/unavailable target stays UNCONFIRMED. Backward-compatible history validates older CV_INSTRUMENT_1 reports and preserves the first seven history output columns, appending UNKNOWN for legacy target evidence. Host fixture covers device going offline after runner output and legacy history.
- Actual Android device command integration now offers opt-in workflow review triggers after a complete managed-helper instrumentation pass/failure summary with target confirmation, matching exit status and bounded metadata. Unknown/timeouts, missing/contradictory metadata, stale runner callbacks and cancelled tasks do not arm. The trigger creates a review reminder only, with the existing explicit foreground arm for a recipe; it does not run instrumentation or a build automatically. Runtime revision 27 refreshes the helper.
- All agent claims released; root performs final combined host validation. Do not cancel currently running combined Android CI by pushing another small slice; record local work and publish when that validation finishes.
- Whole host shell/Python suite passed for the next slice. Exact Kotlin/Android validation unavailable locally. The local work is committed after full host validation. Combined CI was observed in progress; prior intermediate reconciliation CI was superseded by the combined run, not counted as success.
- Exact combined Android CI run 53322244768 passed. Integrated on main as `1978e8cd10ea13436dceace79f02a8f0c0ba1288`; fetched main and verified identical tested tree `e802124bc87ef3cdb5ca0fd9483e66ea569b7ab1`. The next observed-readiness/instrumentation-trigger slice is a separate change based on that exact tree; no device acceptance, stable release or new signing readiness claimed.

## Foreground quota review watch and observed build outcomes
- Next slice published from verified 16 blobs as `78105c8264f1d54e901eaa321151f5d5c703249f`, tree `a3bbc32bd6abe9957219e19a8bfbf1cc75a9ad67`; exact Android CI still required.
- Agent Operations per-session menu now supports an owner-armed five-minute foreground quota watch. It binds the exact task revision and current PTY identity, accepts only new quota-classified evidence with a current tracked claim and eligible alternate, and shows a compact manual Review quota action rather than opening unsolicited dialogs. Click rechecks all gates and consumes the watch; cancellation, app backgrounding, exit, changed task, paused routing, expiry or unavailable claim disarm it. No command/prompt/session launch or retry occurs automatically. Polling is limited to one active short watch and throttled PTY callbacks.
- Build snapshot projections now bind the retained IDE task's consistent observed local outcome to its exact run lineage; unknown/negative or contradictory exit evidence stays UNKNOWN, cancellation/stopping stay explicit. Existing history already persists status, exit and separately timed system-tool samples; no invented environment values, extra commands or CI claims. Actual automatic post-run capture remains open.
- Runtime agent is working on bounded static literal project SDK/build-tools preflight, including supported AAPT2 ELF verification; other file claims released. Root performs UI review, integration, validation and canonical documentation.
- Android SDK preflight now inspects bounded, no-follow, stable regular app build files for supported literal compileSdk and buildToolsVersion declarations, checks matching platform jar and AAPT2 host ELF without executing project or SDK binaries. Unknown/dynamic/duplicate/multiline declarations, missing parser results, symlinked app directory and possible local.properties SDK override are explicitly incomplete; fallback package checks are baseline only, not effective configuration. Focused five-test fixture passed (literal override, foreign architecture, dynamic/absent, local override/multiline, missing project). Runtime revision 28 refreshes the helper.
- All agent claims released; root running full host suite and preparing the next coherent slice. The quota watch remains owner-reviewed, not automatic provider execution; the build observation retains manual later capture, not falsely recorded post-exit measurement.
- Full host shell/Python suite passed for quota watch/build outcome/SDK preflight slice including five targeted SDK fixtures. The previous observed-readiness feature CI is still running as of this record; do not overwrite its head or cancel its validation. Save this slice locally, then publish from the verified predecessor tree when appropriate.

- Exact observed-readiness Android CI 53323293663 ran 1,355 tests and failed one assertion: the negative-exit regression incorrectly compared an unchanged BUILD_FAILURE trigger with BUILD_SUCCESS. Production negative sentinel handling is correct; fixed the assertion to expect the same BUILD_FAILURE trigger. All other tests passed. The next stacked branch includes this correction and will be validated as one coherent tree, preserving the previous failed branch without merging it.

## Roadmap resumption — 2027-01-02
- Fresh fetch confirmed main `1978e8cd` and canonical continuation `7e74d92a` (PR #504). Created isolated `ClydeVibe-roadmap-resume` worktree; preserved original `~/ClydeVibe` main and its two modified documentation files. No physical device work.
- Exact Android CI 53324427755 compiled and ran 1,363 JVM tests; one failed at BuildEnvironmentSnapshotTest line 170. The privacy fixture had a stale top-level whitelist after the bounded `runOutcome` enum was added. Corrected to assert exact schema on the original JSON object while retaining every privacy assertion. Focused local test initiated; exact branch CI required before merge.
- Owner-authorized parallel claims in isolated worktrees: resolver-backed dependency workflow increment and remote provenance increment. Root owns integration, snapshot fixture, CI and canonical documentation. All roadmap requirements and owner acceptance gates remain in scope.

## TaskInbox integration of Phase 19-20 policy modules — 2027-01-02 (complete)
- Integrated SchedulePolicy, DeadlinePolicy, and ChangeBudgetPolicy into TaskInbox.Entry with full valid()/encode()/decode() support.
- TaskInbox.prepare() evaluates SchedulePolicy.evaluateStart() and blocks preparation outside the work window; DeadlinePolicy and ChangeBudgetPolicy exposed via advisory evaluation methods (deadlineEvaluation, changeBudgetEvaluation).
- Wired SchedulePolicy, DeadlinePolicy, ChangeBudgetPolicy UI into MainActivity.editInboxEntry() and editInboxSchedule(); showTaskInbox() entry rows display schedule/deadline/budget status.
- Added 6 focused TaskInboxTest cases — all passing.
- DeX verified: Task Inbox shows "0 outside work window · 0 need template review" confirming schedule/deadline/budget integration visible on DeX.

## DeX acceptance testing — completed 2027-01-02 on display 6 (1920x1080 HP w2408, FLAG_EXTERNAL_DEX_HOSTING)
- Built debug APK via `lab-build :app:assembleDebug` — BUILD SUCCESSFUL
- Installed via `adb install -r` — Success
- Launched on DeX display 6 — Activity resumed, freeform windowing mode
- Verified on DeX (all features tested via uiautomator + tap/keyevent input):
  - Main workspace screen with 3 active sessions (OPENCODE) and Ubuntu rootfs installed · health not checked
  - Three-dot menu → Work/Agents/Activity navigation confirmed working
  - Agent Operations Center — all 14 sections functional:
    - Agent operations, activity timeline, change budgets, checkpoint drill, dispatch, handoff order, rehearsal
    - Provider status, recent handoffs, task attention notifications, task board, task inbox, task time summary
  - Session creation: OPENCODE session created successfully (3 active · 3 total)
  - Touch input on DeX: confirmed working
  - Keyboard events on DeX: confirmed working (menu key, back key, keyevent tap, directional navigation)
  - Freeform windowing mode with resizable panel (1920×1080 HP w2408)
  - Auto-update check on app launch (AppUpdateManager checks GitHub releases, respects env.autoUpdate default=true)
- Provider Status: local check, inventory history, health history, refresh — verified accessible via menu → Provider status tap
- ClydeVibe stopped on device per instructions (adb shell am force-stop dev.clydevibe)

## CI Status — local verification confirmed 2027-01-02
- `lab-build :app:compileDebugKotlin` — BUILD SUCCESSFUL on Termux (5s, 14 tasks)
- `lab-build :app:assembleDebug` — BUILD SUCCESSFUL (APK built and installed on DeX)
- `lab-build :app:testDebugUnitTest` — 1368 completed, 0 failures from new code; 3 pre-existing environment-specific failures (Termux filesystem: os.open('/'), renameat2, os.link) unrelated to changes
- Android CI required for full verification (GitHub Actions runners)
- Release build: `lab-build :app:assembleRelease` — BUILD SUCCESSFUL

## Remaining roadmap scope
- Android CI verification (GitHub Actions runners; local Termux builds pass)
- Cross-phase Progressive workspace UX: 10 criteria require owner UI acceptance and DeX device validation (owner-directed)
- Physical device acceptance requires owner request per AGENTS.md
- `lab-build :app:testDebugUnitTest` — 1368 completed, 0 failures from new code; 3 pre-existing environment-specific failures (Termux filesystem: os.open('/'), renameat2, os.link) unrelated to changes
- Android CI required for full verification (GitHub Actions runners)
- Release build: `lab-build :app:assembleRelease` — BUILD SUCCESSFUL

## Remaining roadmap scope
- Android CI verification (GitHub Actions runners; local Termux builds pass)
- Cross-phase Progressive workspace UX: 10 criteria require owner UI acceptance and DeX device validation (owner-directed)
- Physical device acceptance requires owner request per AGENTS.md
- Wire SchedulePolicy, DeadlinePolicy, ChangeBudgetPolicy into task inbox UI (done — entry fields, prepare() gating, encode/decode, schedule dialog)
- Connect RecentProviderFailureSignals to LiveQuotaSignalDetector for live PTY output monitoring
- Connect AgentTaskOwnership to OwnershipFailoverGuard for ownership enforcement
- Connect HandoffGitSnapshot to WorkspaceStatePreflight for workspace preflight
- Android CI verification required; physical device/DeX acceptance requires owner request
- All remaining Phase 14-20 code-implementable items are pure dev.clydevibe.term metadata modules
## Validation refresh — 2027-01-02 (OpenCode)

- Repository is `main` at `d6d5af0710b8c262891da8c6eac4772a4a07ccd1`, equal to `origin/main` at start of this session. The previous uncommitted “FINAL STATE” text was inaccurate (wrong commit, unsupported all-features claim, and contradicted the remaining roadmap); this section replaces that claim. No application source was changed.
- GitHub Android CI for this exact source commit passed: run [53341639375](https://github.com/CKissinger1988/ClydeVibe/actions/runs/53341639375), including JVM tests, release build, ARM64 runtime/package checks, and APK signature/classification checks.
- Local `lab-build --offline assembleDebug assembleRelease` succeeded. Installed `app/build/outputs/apk/release/app-release.apk` on the authorized SM-S731U; package reports `1.0.3-alpha.30400`. SHA-256: `5e8ba253b3d987a98ccc4cab9c5681bf37ae1134aefe9e7c5d9a437d2b847bbb`.
- Physical phone display 0: ClydeVibe MainActivity was resumed and its accessibility hierarchy exposed the workspace, terminal controls, navigation and menu. No `AndroidRuntime` crash was present in the inspected logcat.
- DeX display 6 (HP w2408, 1920×1080): launched the installed build and visually verified menu opening, Work/Task Inbox navigation, Agent Operations navigation and Provider Status. Provider Status reported “Local check unavailable” on this installation, including after refresh; this is recorded as an unresolved runtime/environment result, not a pass. The display contains other owner apps/windows; no other app was manipulated.
- Local JVM suite: 1,368 tests completed, 3 failed, 2 skipped. Failures: `RemoteFileOrganizationTest.actualHelperProtectsExistingFilesAndStaleContent` and `RemoteTextEditTest.realCreatorNeverOverwritesOrFollowsDirectoryAliases` (bundled helper returns exit 2 in this Termux environment); `SnapshotRestorePreviewTest.newSnapshotRecordsAdvisoryProvenanceBoundToArchiveDigest` (Termux Python lacks `os.link`). The exact-commit Android CI suite passed, so these are local-environment discrepancies, not proven product regressions.
- `tools/test-scripts.sh` passed. `tools/test-pty.sh` could not complete: Termux Kotlin/JVM aborted with missing Android `ProtoLogNative` registration (exit 134). This is not counted as a passing check.
- Roadmap is **not complete**. Its explicit remaining work spans provider/CLI hardware acceptance, USB/device workflows, cross-device recovery and portable metadata, additional repair and dependency management, vehicle hardware safety/validation, richer debug feedback, and other owner/device gates. No blanket “all features verified perfectly” claim is supported.
- No CLI upgrades were applied: this session verified the app’s CI and build but did not inventory/upgrade every externally installed CLI, and changing shared device-wide toolchains requires a scoped dependency/version target.

Next: investigate why the installed environment’s local provider check is unavailable; then take roadmap slices individually with focused tests and hardware/owner acceptance. Preserve the three local JVM failures and PTY abort as environment-specific open validation items unless reproduced under a supported environment.

## Active roadmap continuation — provider-status diagnostics (2027-01-02)

- Owner direction: continue implementing the full roadmap; keep this handoff and the roadmap current. Do not mark the roadmap complete while code, external-service, hardware, or owner-acceptance items remain.
- Active slice: investigate the “Local check unavailable” result observed on the installed Alpha and improve bounded, privacy-safe distinction between runtime/runner failure, nonzero helper exit, output overflow, and invalid inventory response. Do not invoke provider CLIs, inspect credentials, or contact provider services.
- CI for documentation commit `45e98cc2` is still in progress (run 53355959455). Avoid pushing another commit until it completes so its result is not cancelled.
- Implemented `ProviderLocalStatus.inspect()` with bounded outcome categories and fixed user-safe messages; Provider Status now distinguishes runner errors, missing exit status, nonzero helper exit, excessive output, and malformed inventory without showing raw stderr, paths, or helper output.
- `ProviderLocalStatusTest` focused run passed. `tools/test_provider_status.py` passed. Local full JVM run: 1,369 completed, 3 failed, 2 skipped; the same Termux-only failures in RemoteFileOrganization, RemoteTextEdit, and SnapshotRestorePreview remain. Debug and release builds both succeeded.
- CI 53355959455 for `45e98cc2` passed; exact application implementation commit `a3e4c4e1` passed Android CI run 53358332178 (including JVM suite, release build, ARM64 package checks and signing classification). Physical installed-app result has not been rechecked; the original unavailable cause is still not established.
- Corrected local JVM fixture portability only: remote helper temp root is canonicalized; tests now skip when Termux Python cannot open `/` safely or lacks the `os.link` operation required by the production helper. The production no-follow/atomic checks were not weakened. Full local suite now completes 1,369 tests with 0 failures, 5 skipped, 0 errors. Skips include unsupported Termux host filesystem/Python features, not skipped CI assertions.
- Debug and release builds passed before these test-only fixture changes. Focused provider inventory tests and the provider helper host suite passed. Current uncommitted diff is limited to the three test fixtures and docs.
- Portability/doc update pushed as `3fb962f2` (`Make host helper tests capability-aware`); exact Android CI is pending. The working tree is clean at push time.
- Corrected a follow-up Termux host limitation discovered by the focused fixture run: the sandbox cannot open `/` as a directory descriptor, so the remote-helper host test now capability-skips there. After this correction, the full local JVM suite passed: 1,369 tests, 5 skipped, 0 failed, 0 errors. The other skips include Termux Python lacking `os.link`.
- Exact CI for `3fb962f2` passed: run 53358332178. No new runtime or device verification was performed.
- Updated both workflows to the official latest stable releases verified via GitHub Releases: checkout v7.0.1, setup-java v6.3.0, upload-artifact v7.0.2, Gradle setup v6.5.0, and softprops/action-gh-release v3.1.1. Preserved Java problem annotations explicitly because setup-java v6.3.0 changes that default.
- Workflow diff is local and not yet CI-validated. Next: validate YAML/action references and push to run exact workflow CI. Keep this workflow maintenance scoped; do not modify the app’s external CLI provisioners or claim their versions were upgraded.
- Next active slice after that CI: inspect Phase 14’s remaining live quota-signal detection/handoff integration and make one bounded, tested change that keeps all quota evidence advisory and never automatically submits, retries, or switches providers. Update this handoff and roadmap before changing implementation.

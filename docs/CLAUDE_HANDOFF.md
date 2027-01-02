# Claude interim handoff

Append-only log kept by Claude while it works on ClydeVibe alongside Codex. Codex: read this when you resume, and
move anything still relevant into `AGENT_HANDOFF.md`. Nothing here is marked done unless it was verified, and the
evidence is stated.

## How to use the signing status check

Actions -> **Signing status** -> *Run workflow*. It reports, for the persistent test-signing set and the stable
release-signing set: which secrets are present, whether the keystore opens, whether the alias exists, whether the key
password loads the key (the same operation Gradle performs), and the certificate SHA-256 and expiry. It prints no
password, key or keystore. Read the result in the run's annotations. Verified locally against throwaway PKCS12 and JKS
keystores with correct, missing and wrong passwords, and a check that no password appears in the output.

## Session log

### Session 1 (starting commit 93149025, PR #466 merge)

Verified facts
- CI on `main` was green at the start. 0 of the 4 test-signing secrets other than `CLYDEVIBE_TEST_KEYSTORE_BASE64`
  existed by name. `CLYDEVIBE_TEST_KEYSTORE_PASSWORD`, `CLYDEVIBE_TEST_KEY_ALIAS` and `CLYDEVIBE_TEST_KEY_PASSWORD` were
  absent from the repository secret list.
- `android-ci.yml` treats that as a warning, not a failure: the run reports green, builds with an ephemeral debug key,
  and skips "Publish signed ClydeVibe Alpha update". A green CI run therefore does NOT prove persistent test signing works.
- The stable release secrets (`CLYDEVIBE_KEYSTORE_BASE64`, `_KEYSTORE_PASSWORD`, `_KEY_ALIAS`, `_KEY_PASSWORD`) exist by name.
  Their values are unverified until the Signing status workflow has run.
- Repository text has no legacy AgentTerm branding. The historical `v0.1.0-debug` release still carries
  `AgentTerm-debug*.apk` assets.

Added
- `.github/workflows/signing-status.yml` (this log's section above).

Signing status run (run 53241796904, branch `ci/signing-status`, commit 103186b3) - read from the run annotations
- Stable release signing: READY. Keystore type PKCS12, store password accepted, alias present, key password loads the
  key. Certificate SHA-256 `38:FA:47:01:ED:5C:95:C1:55:C7:C0:8F:97:B4:9B:94:ED:D0:86:1E:B8:0D:21:40:EE:5C:E4:ED:35:4F:49:9F`,
  valid until 2051-12-22. Any APK signed with this key must present this fingerprint.
- Persistent test signing (Alpha): NOT READY. All four secrets are absent (`CLYDEVIBE_TEST_KEYSTORE_BASE64`,
  `_KEYSTORE_PASSWORD`, `_KEY_ALIAS`, `_KEY_PASSWORD`). The earlier repository secret listing showed a test keystore secret;
  it is no longer visible to workflows, so it was removed or renamed.
- Not done: signing any APK with the stable key. Roadmap says releases stay alpha until stable signing is finalized, and
  an alpha signed with a different key would not update in place over a stable build (or the reverse).

Release metadata
- Renamed the two `AgentTerm-debug*.apk` assets on `v0.1.0-debug` to `ClydeVibe-0.1.0-legacy-debug*.apk` (renamed, not deleted),
  retitled that release and marked it pre-release. No repository text has legacy branding.
- DECISION NEEDED: `v0.1.0`, `v0.2.310`, `v1.0.0`, `v1.0.1`, `v1.0.2` are published as normal (non-pre-release) releases.
  `ReleaseChannel` treats non-pre-release `v*` tags as the STABLE update channel and pre-release `test-v*-alpha.N` tags as the
  ALPHA channel. The instruction "keep releases alpha until stable signing" therefore conflicts with those five. They were NOT
  reclassified: doing so would silently stop offering them to installs on the Stable channel. Decide whether to keep them as
  they are, or reclassify them and ship alpha builds as `test-v*` (needs the four test-signing secrets first).

Blockers (owner action)
- Add all four `CLYDEVIBE_TEST_*` secrets (a new test keystore is fine if the old one is gone; see android-ci.yml for how it is consumed), then re-run **Signing status** and expect READY.
- Decide whether alpha builds should use the stable key. That makes every alpha update-compatible with the eventual stable release, but a leaked alpha pipeline would expose the stable key's signing power.

Remaining roadmap work is tracked in `docs/DEVELOPMENT_EXPANSION_ROADMAP.md` and `AGENT_HANDOFF.md`.

2027-01-02: Subsequent handback and authenticated Copilot reconciliation are recorded in the canonical AGENT_HANDOFF.md, not duplicated here. The signing results above remain historical observations; do not infer current signing or device acceptance from them.

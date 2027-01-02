#!/bin/sh
# Host-runnable checks for ClydeVibe's Linux shell helpers.
set -eu
root="$(cd "$(dirname "$0")/.." && pwd)"
scripts="$root/app/src/main/assets/scripts"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT

check() {
  if "$@"; then return 0; fi
  echo "FAILED: $*" >&2
  exit 1
}

# ---- clydevibe-profile -------------------------------------------------------
mkdir -p "$tmp/home" "$tmp/bin" "$tmp/project"
export HOME="$tmp/home"
export CLYDEVIBE_PROFILE_HOME="$HOME/.local/share/clydevibe/profiles"
export FAKE_TOOLS_LOG="$tmp/tools.log"
cat > "$tmp/bin/clydevibe-tools" <<'EOF'
#!/bin/sh
printf '%s\n' "$*" >> "$FAKE_TOOLS_LOG"
EOF
chmod +x "$tmp/bin/clydevibe-tools"
cp "$scripts/clydevibe-profile.sh" "$tmp/bin/clydevibe-profile"
cp "$scripts/clydevibe-test.sh" "$tmp/bin/clydevibe-test"
cp "$scripts/clydevibe-android.sh" "$tmp/bin/clydevibe-android"
chmod +x "$tmp/bin/clydevibe-profile" "$tmp/bin/clydevibe-test" "$tmp/bin/clydevibe-android"
export PATH="$tmp/bin:$PATH"
cd "$tmp/project"

check clydevibe-profile help >/dev/null
check sh -n "$scripts/clydevibe-profile.sh"
check sh -n "$scripts/clydevibe-test.sh"
check sh -n "$scripts/clydevibe-android.sh"
check sh -n "$scripts/clydevibe-usb.sh"
grep -F 'USB permission bridge' "$scripts/clydevibe-usb.sh" >/dev/null
grep -F 'localhost:35001' "$scripts/clydevibe-usb.sh" >/dev/null
# Project keystore bootstrap is interactive-only and never reuses an output path.
if clydevibe-android signing-key testalias </dev/null >"$tmp/noninteractive-key.log" 2>&1; then
  echo "Key bootstrap accepted noninteractive input" >&2; exit 1
fi
if command -v script >/dev/null 2>&1; then
  export FAKE_KEYTOOL_LOG="$tmp/keytool.log"
  cat > "$tmp/bin/keytool" <<'EOF'
#!/bin/sh
printf '%s\n' "$@" >> "$FAKE_KEYTOOL_LOG"
while [ "$#" -gt 0 ]; do
  if [ "$1" = "-keystore" ]; then shift; key="$1"; fi
  shift
done
printf 'fake test keystore' > "$key"
EOF
  chmod +x "$tmp/bin/keytool"
  check script -qec 'clydevibe-android signing-key testalias' /dev/null >/dev/null
  check script -qec 'clydevibe-android signing-key testalias' /dev/null >/dev/null
  check test "$(find "$HOME/.clydevibe/signing" -name project-signing.p12 | wc -l)" -eq 2
  check test "$(find "$HOME/.clydevibe/signing" -name project-signing.p12 -perm 600 | wc -l)" -eq 2
  if grep -Eq 'storepass|keypass' "$FAKE_KEYTOOL_LOG"; then echo "Password argument present" >&2; exit 1; fi
  if script -qec 'clydevibe-android signing-key ../invalid' /dev/null >/dev/null; then echo "Accepted unsafe alias" >&2; exit 1; fi
  rm "$tmp/bin/keytool"
fi
grep -F 'stream-logcat)' "$scripts/clydevibe-android.sh" >/dev/null
grep -F 'exec "$adb_path" -s "$serial" logcat -v threadtime' "$scripts/clydevibe-android.sh" >/dev/null
grep -F 'startAndroidLogcatStream' "$root/app/src/main/java/dev/clydevibe/ui/ProjectIdeActivity.kt" >/dev/null
grep -F 'val command = "exec " + arguments.joinToString' "$root/app/src/main/java/dev/clydevibe/ui/ProjectIdeActivity.kt" >/dev/null
grep -F 'stopAndroidLogcatStream' "$root/app/src/main/java/dev/clydevibe/ui/ProjectIdeActivity.kt" >/dev/null
check sh -n "$scripts/clydevibe-tools.sh"
check sh -n "$scripts/clydevibe-desktop.sh"
grep -F 'clydevibe-desktop doctor' "$root/app/src/main/java/dev/clydevibe/ui/LinuxDesktopActivity.kt" >/dev/null
grep -F 'clydevibe-desktop start' "$root/app/src/main/java/dev/clydevibe/ui/LinuxDesktopActivity.kt" >/dev/null
grep -F 'clydevibe-desktop resize' "$root/app/src/main/java/dev/clydevibe/ui/LinuxDesktopActivity.kt" >/dev/null
grep -F 'clydevibe-vnc-resize' "$root/app/src/main/java/dev/clydevibe/env/RootfsConfigurator.kt" >/dev/null
grep -F 'Process inventory' "$root/app/src/main/java/dev/clydevibe/ui/EnvironmentWorkbenchActivity.kt" >/dev/null
grep -F 'ProcessInventoryRules.SNAPSHOT_COMMAND' "$root/app/src/main/java/dev/clydevibe/ui/EnvironmentWorkbenchActivity.kt" >/dev/null
grep -F 'ps -ww -eo pid,ppid,stat,etime,pcpu,pmem,lstart,comm,args' "$root/app/src/main/java/dev/clydevibe/ui/ProcessInventoryRules.kt" >/dev/null
grep -F 'linuxRdpClientInstalled' "$root/app/src/main/java/dev/clydevibe/MainActivity.kt" >/dev/null
grep -F 'Speak recent output' "$root/app/src/main/java/dev/clydevibe/MainActivity.kt" >/dev/null
grep -F 'TerminalSpeechSupport.summarize' "$root/app/src/main/java/dev/clydevibe/MainActivity.kt" >/dev/null
grep -F 'Save terminal transcript…' "$root/app/src/main/java/dev/clydevibe/MainActivity.kt" >/dev/null
grep -F 'Bookmark this position…' "$root/app/src/main/java/dev/clydevibe/MainActivity.kt" >/dev/null
grep -F 'TerminalBookmarkRules.currentLineIndex' "$root/app/src/main/java/dev/clydevibe/ui/TerminalView.kt" >/dev/null
grep -F 'Save env' "$root/app/src/main/java/dev/clydevibe/ui/ApiWorkbenchActivity.kt" >/dev/null
grep -F 'ApiEnvironmentStore' "$root/app/src/main/java/dev/clydevibe/ui/ApiWorkbenchActivity.kt" >/dev/null
grep -F 'AndroidKeyStore' "$root/app/src/main/java/dev/clydevibe/ui/ApiEnvironmentStore.kt" >/dev/null
grep -F 'addTerminalBookmark' "$root/app/src/main/java/dev/clydevibe/service/TerminalService.kt" >/dev/null
grep -F 'TerminalContextMenu.actions' "$root/app/src/main/java/dev/clydevibe/ui/TerminalView.kt" >/dev/null
grep -F 'onContextAction' "$root/app/src/main/java/dev/clydevibe/MainActivity.kt" >/dev/null
grep -F 'showExtraKeysInDesktop' "$root/app/src/main/java/dev/clydevibe/MainActivity.kt" >/dev/null
grep -F 'bookmarks' "$root/app/src/main/java/dev/clydevibe/service/TerminalService.kt" >/dev/null
grep -F 'ApkReleaseLab.signingLineage' "$root/app/src/main/java/dev/clydevibe/ui/ProjectIdeActivity.kt" >/dev/null
grep -F 'installedCertificates' "$root/app/src/main/java/dev/clydevibe/ui/ApkReleaseLab.kt" >/dev/null
grep -F 'previousSigners' "$root/app/src/main/java/dev/clydevibe/ui/ReleaseLabHistory.kt" >/dev/null
grep -F 'showUpdateChannelDialog' "$root/app/src/main/java/dev/clydevibe/MainActivity.kt" >/dev/null
grep -F 'update_channel' "$root/app/src/main/java/dev/clydevibe/env/AppEnv.kt" >/dev/null

grep -F 'Enable explicit write transactions' "$root/app/src/main/java/dev/clydevibe/ui/DatabaseWorkbenchActivity.kt" >/dev/null
grep -F 'validateWriteStatement' "$root/app/src/main/java/dev/clydevibe/ui/DatabaseQuerySupport.kt" >/dev/null
grep -F 'db.beginTransaction()' "$root/app/src/main/java/dev/clydevibe/ui/DatabaseWorkbenchActivity.kt" >/dev/null

# ---- LXQt desktop diagnostics and session lifecycle -------------------------
desktop_root="$tmp/desktop-root"
desktop_bin="$tmp/desktop-bin"
mkdir -p "$desktop_root/usr/bin" "$desktop_root/usr/share/novnc" "$desktop_root/usr/local/bin" "$desktop_bin"
for tool in Xtigervnc startlxqt xdpyinfo dbus-run-session setsid websockify curl python3 ssh xfreerdp3; do
  : > "$desktop_root/usr/bin/$tool"
  chmod +x "$desktop_root/usr/bin/$tool"
done
: > "$desktop_root/usr/share/novnc/vnc.html"
: > "$desktop_root/usr/local/bin/clydevibe-ssh-connect"
: > "$desktop_root/usr/local/bin/clydevibe-rdp-connect"
: > "$desktop_root/usr/local/bin/clydevibe-vnc-resize"
chmod +x "$desktop_root/usr/local/bin/clydevibe-vnc-resize"
chmod +x "$desktop_root/usr/local/bin/clydevibe-ssh-connect" "$desktop_root/usr/local/bin/clydevibe-rdp-connect"
export CLYDEVIBE_DESKTOP_ROOT="$desktop_root"
sh "$scripts/clydevibe-desktop.sh" doctor | grep -F 'LXQt desktop dependencies are ready' >/dev/null
rm "$desktop_root/usr/bin/startlxqt"
if sh "$scripts/clydevibe-desktop.sh" doctor >/dev/null 2>&1; then
  echo "LXQt doctor accepted a missing session launcher" >&2; exit 1
fi
: > "$desktop_root/usr/bin/startlxqt"
chmod +x "$desktop_root/usr/bin/startlxqt"
if sh "$scripts/clydevibe-desktop.sh" resize 500x400 >/dev/null 2>&1; then
  echo "LXQt resize accepted an unsafe display geometry" >&2; exit 1
fi
mkdir -p "$tmp/resize-fail-bin"
cat > "$tmp/resize-fail-bin/xdpyinfo" <<'EOF'
#!/bin/sh
exit 1
EOF
chmod +x "$tmp/resize-fail-bin/xdpyinfo"
if PATH="$tmp/resize-fail-bin:$desktop_bin:$PATH" sh "$scripts/clydevibe-desktop.sh" resize 1300x760 >/dev/null 2>&1; then
  echo "LXQt resize succeeded without a running display" >&2; exit 1
fi

# Fake the desktop daemons so the supervisor can be exercised on a CI host.
export CLYDEVIBE_DESKTOP_TEST_LOG="$tmp/desktop-processes.log"
for tool in Xtigervnc startlxqt websockify; do
  cat > "$desktop_bin/$tool" <<'EOF'
#!/bin/sh
echo "$0 start" >> "$CLYDEVIBE_DESKTOP_TEST_LOG"
trap 'echo "$0 stop" >> "$CLYDEVIBE_DESKTOP_TEST_LOG"; exit 0' TERM INT
while :; do /bin/sleep 1; done
EOF
  chmod +x "$desktop_bin/$tool"
done
cat > "$desktop_bin/dbus-run-session" <<'EOF'
#!/bin/sh
[ "${1:-}" = "--" ] && shift
exec "$@"
EOF
cat > "$desktop_bin/xdpyinfo" <<'EOF'
#!/bin/sh
exit 0
EOF
cat > "$desktop_bin/curl" <<'EOF'
#!/bin/sh
exit 0
EOF
# Force the child to retain its inherited process group briefly before setsid.
# Starting/cleaning a desktop must never signal the test runner's process group.
cat > "$desktop_bin/setsid" <<'EOF'
#!/bin/sh
/bin/sleep 0.4
if [ "${CLYDEVIBE_TEST_REFUSE_SETSID:-0}" = 1 ]; then exec "$@"; fi
exec /usr/bin/setsid "$@"
EOF
chmod +x "$desktop_bin/setsid"
chmod +x "$desktop_bin/dbus-run-session" "$desktop_bin/xdpyinfo" "$desktop_bin/curl"
if CLYDEVIBE_DESKTOP_GEOMETRY=500x400 PATH="$desktop_bin:$PATH" sh "$scripts/clydevibe-desktop.sh" start >/dev/null 2>&1; then
  echo "LXQt supervisor accepted an unsafe display geometry" >&2; exit 1
fi
mkdir -m 755 "$tmp/inherited-runtime"
XDG_RUNTIME_DIR="$tmp/inherited-runtime" CLYDEVIBE_DESKTOP_GEOMETRY=1280x720 PATH="$desktop_bin:$PATH" sh "$scripts/clydevibe-desktop.sh" start >"$tmp/desktop-start.log" 2>&1 &
desktop_pid=$!
ready=0
i=0
while [ "$i" -lt 30 ]; do
  if grep -F 'LXQt desktop ready' "$tmp/desktop-start.log" >/dev/null 2>&1; then ready=1; break; fi
  i=$((i + 1)); sleep 1
done
if [ "$ready" -ne 1 ]; then
  kill -TERM "$desktop_pid" 2>/dev/null || true
  wait "$desktop_pid" 2>/dev/null || true
  echo "LXQt supervisor failed to report readiness" >&2
  cat "$tmp/desktop-start.log" >&2
  exit 1
fi
# Assert the recorded group is the actual dedicated session leader, not our own.
awk '/LXQt session supervisor PID/ {
    pid=$5; group=$8; sub(/\)\.$/, "", group);
    if (pid == group) ok=1
} END { exit !ok }' "$tmp/desktop-start.log"
kill -TERM "$desktop_pid"
wait "$desktop_pid" 2>/dev/null || true
grep -F 'Xtigervnc stop' "$CLYDEVIBE_DESKTOP_TEST_LOG" >/dev/null
grep -F 'startlxqt stop' "$CLYDEVIBE_DESKTOP_TEST_LOG" >/dev/null
grep -F 'websockify stop' "$CLYDEVIBE_DESKTOP_TEST_LOG" >/dev/null
check test "$(stat -c %a "$tmp/inherited-runtime")" = 755
check test -z "$(ls -A "$tmp/inherited-runtime")"
# An intentionally nonisolated child must fail startup without group-wide signals.
if CLYDEVIBE_TEST_REFUSE_SETSID=1 CLYDEVIBE_DESKTOP_GEOMETRY=1280x720 PATH="$desktop_bin:$PATH" \
    sh "$scripts/clydevibe-desktop.sh" start >"$tmp/desktop-isolation.log" 2>&1; then
  echo "LXQt supervisor accepted an inherited process group" >&2; exit 1
fi
grep -F 'refusing unsafe group cleanup' "$tmp/desktop-isolation.log" >/dev/null
unset CLYDEVIBE_DESKTOP_ROOT CLYDEVIBE_DESKTOP_TEST_LOG

grep -F "doctor)" "$scripts/clydevibe-tools.sh" >/dev/null
grep -F 'remote) pkg openssh-client rsync' "$scripts/clydevibe-tools.sh" >/dev/null
grep -F 'Pack("remote", "Remote SSH"' "$root/app/src/main/java/dev/clydevibe/ui/ToolchainPacks.kt" >/dev/null
grep -F 'startToolchainInstall("remote")' "$root/app/src/main/java/dev/clydevibe/ui/EnvironmentWorkbenchActivity.kt" >/dev/null
grep -F 'StrictHostKeyChecking=ask' "$root/app/src/main/java/dev/clydevibe/ui/RemoteSshProfile.kt" >/dev/null
grep -F 'Preview push' "$root/app/src/main/java/dev/clydevibe/ui/EnvironmentWorkbenchActivity.kt" >/dev/null
grep -F 'Preview pull' "$root/app/src/main/java/dev/clydevibe/ui/EnvironmentWorkbenchActivity.kt" >/dev/null
grep -F 'RemoteSyncPreviewGate.canApply' "$root/app/src/main/java/dev/clydevibe/ui/EnvironmentWorkbenchActivity.kt" >/dev/null
grep -F 'Run remote task' "$root/app/src/main/java/dev/clydevibe/ui/EnvironmentWorkbenchActivity.kt" >/dev/null
grep -F 'taskCommand' "$root/app/src/main/java/dev/clydevibe/ui/RemoteSshProfile.kt" >/dev/null
grep -F 'rsyncCommand' "$root/app/src/main/java/dev/clydevibe/ui/RemoteSshProfile.kt" >/dev/null
grep -F 'Passwords and private keys are never saved' "$root/app/src/main/java/dev/clydevibe/ui/EnvironmentWorkbenchActivity.kt" >/dev/null
grep -F "EnvironmentWorkbenchActivity" "$root/app/src/main/java/dev/clydevibe/MainActivity.kt" >/dev/null
grep -F 'Android app (Kotlin)' "$root/app/src/main/java/dev/clydevibe/MainActivity.kt" >/dev/null
grep -F 'applicationId = "$androidApplicationId"' "$root/app/src/main/java/dev/clydevibe/MainActivity.kt" >/dev/null
grep -F 'org.jetbrains.kotlin.plugin.compose' "$root/app/src/main/java/dev/clydevibe/MainActivity.kt" >/dev/null
grep -F 'androidx.compose.material3:material3' "$root/app/src/main/java/dev/clydevibe/MainActivity.kt" >/dev/null
grep -F 'ComponentActivity' "$root/app/src/main/java/dev/clydevibe/MainActivity.kt" >/dev/null
grep -F 'clydevibe-android remote-build' "$scripts/clydevibe-android.sh" >/dev/null
grep -F 'HeyClydeWakeService' "$root/app/src/main/java/dev/clydevibe/MainActivity.kt" >/dev/null
grep -F 'savedSplitSession()' "$root/app/src/main/java/dev/clydevibe/service/TerminalService.kt" >/dev/null
grep -F 'savedActiveSession()' "$root/app/src/main/java/dev/clydevibe/service/TerminalService.kt" >/dev/null
grep -F 'setActiveSession(session: TerminalSession?)' "$root/app/src/main/java/dev/clydevibe/service/TerminalService.kt" >/dev/null
grep -F 'setSplitSession(session: TerminalSession?)' "$root/app/src/main/java/dev/clydevibe/service/TerminalService.kt" >/dev/null
grep -F 'New independent shell session' "$root/app/src/main/java/dev/clydevibe/MainActivity.kt" >/dev/null
grep -F 'Split terminal…' "$root/app/src/main/java/dev/clydevibe/MainActivity.kt" >/dev/null
grep -F 'setTerminalView(view: TerminalView)' "$root/app/src/main/java/dev/clydevibe/ui/ExtraKeysView.kt" >/dev/null
grep -F 'android:foregroundServiceType="microphone"' "$root/app/src/main/AndroidManifest.xml" >/dev/null
grep -F 'android.permission.RECORD_AUDIO' "$root/app/src/main/AndroidManifest.xml" >/dev/null
grep -F 'beginObdSession' "$root/app/src/main/java/dev/clydevibe/external/ExternalDeviceManager.kt" >/dev/null
grep -F 'OBD / OBD-II WORKBENCH' "$root/app/src/main/java/dev/clydevibe/obd/ObdWorkbenchActivity.kt" >/dev/null
grep -F 'Mode 04' "$root/app/src/main/java/dev/clydevibe/obd/ObdWorkbenchActivity.kt" >/dev/null
grep -F 'decodeVin' "$root/app/src/main/java/dev/clydevibe/obd/ObdProtocol.kt" >/dev/null
grep -F 'decodeReadiness' "$root/app/src/main/java/dev/clydevibe/obd/ObdProtocol.kt" >/dev/null
grep -F 'exportDataLog' "$root/app/src/main/java/dev/clydevibe/obd/ObdWorkbenchActivity.kt" >/dev/null
grep -F 'READ_PENDING_CODES' "$root/app/src/main/java/dev/clydevibe/voice/VoiceCommandRouter.kt" >/dev/null
grep -F 'CalibrationFileAnalyzer' "$root/app/src/main/java/dev/clydevibe/obd/CalibrationFileAnalyzer.kt" >/dev/null
grep -F 'CalibrationWorkbenchActivity' "$root/app/src/main/AndroidManifest.xml" >/dev/null
grep -F 'Files.move' "$root/app/src/main/java/dev/clydevibe/obd/CalibrationWorkbenchActivity.kt" >/dev/null

clydevibe-profile list | grep -F 'No saved profiles' >/dev/null
clydevibe-profile show | grep -F 'No profile selected' >/dev/null
if clydevibe-profile save '../escape' core 2>/dev/null; then echo "accepted bad name" >&2; exit 1; fi
if clydevibe-profile save 'valid' 'core,unknown-pack' 2>/dev/null; then echo "accepted bad tool" >&2; exit 1; fi
if clydevibe-profile apply 'missing' 2>/dev/null; then echo "accepted missing profile" >&2; exit 1; fi
if clydevibe-profile delete 'missing' 2>/dev/null; then echo "accepted missing delete" >&2; exit 1; fi

clydevibe-profile save mobile-web 'web,native' >/dev/null
check test -f "$CLYDEVIBE_PROFILE_HOME/mobile-web"
check test -f "$tmp/project/.clydevibe/profile"
check grep -Fx 'NAME=mobile-web' "$CLYDEVIBE_PROFILE_HOME/mobile-web" >/dev/null
check grep -Fx 'TOOLS=web,native' "$CLYDEVIBE_PROFILE_HOME/mobile-web" >/dev/null
check grep -Fx 'mobile-web' "$tmp/project/.clydevibe/profile" >/dev/null
clydevibe-profile show | grep -F 'Project profile: mobile-web' >/dev/null
clydevibe-profile list | grep -F '*mobile-web' >/dev/null

clydevibe-profile apply mobile-web >/dev/null
check grep -Fx 'install web' "$FAKE_TOOLS_LOG" >/dev/null
check grep -Fx 'install native' "$FAKE_TOOLS_LOG" >/dev/null

clydevibe-profile delete mobile-web >/dev/null
check test ! -f "$CLYDEVIBE_PROFILE_HOME/mobile-web"
check grep -Fx 'mobile-web' "$tmp/project/.clydevibe/profile" >/dev/null
clydevibe-profile show | grep -F 'Saved template not found: mobile-web' >/dev/null

clydevibe-profile save backup 'core,cloud' >/dev/null
check grep -Fx 'TOOLS=core,cloud' "$CLYDEVIBE_PROFILE_HOME/backup" >/dev/null
clydevibe-profile list | grep -F '*backup' >/dev/null

# Profile files must never contain credentials or environment secrets.
CLYDEVIBE_FAKE_SECRET='sk-should-never-be-saved' clydevibe-profile save safe core >/dev/null
if grep -R -F 'sk-should-never-be-saved' "$CLYDEVIBE_PROFILE_HOME" >/dev/null 2>&1; then
  echo "profile stored a secret" >&2; exit 1
fi

# ---- clydevibe-test ----------------------------------------------------------
check test "$(clydevibe-test detect)" = 'Detected project: unknown'
: > "$tmp/project/package.json"
check test "$(clydevibe-test detect)" = 'Detected project: npm'
clydevibe-android help | grep -F 'Android development' >/dev/null
clydevibe-android help | grep -F 'remote-build' >/dev/null
clydevibe-android help | grep -F 'device capture' >/dev/null
grep -F 'android-actions/setup-android@v3' "$scripts/android-build.yml" >/dev/null
grep -F 'actions/upload-artifact@v4' "$scripts/android-build.yml" >/dev/null
clydevibe-android doctor | grep -F 'Android SDK root:' >/dev/null
if clydevibe-android build "$tmp/project" >/dev/null 2>&1; then
  echo "Android build accepted a folder without a Gradle Android project" >&2; exit 1
fi
# Bundle builds use a separate task and do not report stale AAB outputs.
android_fixture="$tmp/android fixture"
mkdir -p "$android_fixture/app/build/outputs/bundle/release"
touch "$android_fixture/settings.gradle.kts" "$android_fixture/app/build.gradle.kts"
cat > "$android_fixture/gradlew" <<'EOF'
#!/bin/sh
[ "$*" = "--no-daemon --rerun-tasks bundleRelease" ] || exit 9
[ "${FAKE_SKIP_BUNDLE:-0}" = 0 ] || exit 0
printf 'fresh bundle' > app/build/outputs/bundle/release/app-release.aab
EOF
chmod +x "$android_fixture/gradlew"
clydevibe-android bundle "$android_fixture" | grep -F 'AAB:' >/dev/null
check test -s "$android_fixture/dist/app-release.aab"
touch -t 200001010000 "$android_fixture/app/build/outputs/bundle/release/app-release.aab"
if FAKE_SKIP_BUNDLE=1 clydevibe-android bundle "$android_fixture" >/dev/null 2>&1; then
  echo "Bundle build accepted a stale artifact" >&2; exit 1
fi
grep -F 'name: android-aab' "$scripts/android-build.yml" >/dev/null
grep -F 'run: gradle --no-daemon bundleRelease' "$scripts/android-build.yml" >/dev/null
clydevibe-test doctor | grep -F 'Detected: npm' >/dev/null
reply="$(printf 'NO\n' | clydevibe-test run 'printf SHOULD_NOT_RUN' || true)"
case "$reply" in *'Cancelled.'*) ;; *) echo "custom command confirmation was not cancelled" >&2; exit 1;; esac
printf 'RUN\n' | clydevibe-test run 'printf ALLOWED' | grep -F 'ALLOWED' >/dev/null

# ---- Read-only APK signature verification -----------------------------------
export FAKE_APKSIGNER_LOG="$tmp/apksigner.log"
cat > "$tmp/bin/apksigner" <<'EOF'
#!/bin/sh
set -eu
[ "$#" -eq 4 ] && [ "$1" = verify ] && [ "$2" = --verbose ] && [ "$3" = --print-certs ]
[ -f "$4" ] && [ ! -L "$4" ]
printf '%s\n' "$4" >> "$FAKE_APKSIGNER_LOG"
printf 'Verifier digest: %s\n' "$(sha256sum < "$4")"
exit "${FAKE_SIGNATURE_RC:-0}"
EOF
chmod +x "$tmp/bin/apksigner"
reviewed_apk="$tmp/project/reviewed app.apk"
printf 'reviewed APK bytes' > "$reviewed_apk"
reviewed_sha="$(sha256sum < "$reviewed_apk")"; reviewed_sha="${reviewed_sha%% *}"
clydevibe-android verify-apk "$reviewed_apk" "$reviewed_sha" | grep -F 'Signature verification passed for the reviewed APK digest.' >/dev/null
check test "$(wc -l < "$FAKE_APKSIGNER_LOG")" -eq 1
check test ! -e "$(tail -n 1 "$FAKE_APKSIGNER_LOG")"
check test "$(cat "$reviewed_apk")" = 'reviewed APK bytes'
printf 'rebuilt APK' > "$reviewed_apk"
if clydevibe-android verify-apk "$reviewed_apk" "$reviewed_sha" >/dev/null 2>&1; then echo "accepted changed APK" >&2; exit 1; fi
check test "$(wc -l < "$FAKE_APKSIGNER_LOG")" -eq 1
printf 'reviewed APK bytes' > "$reviewed_apk"
if FAKE_SIGNATURE_RC=1 clydevibe-android verify-apk "$reviewed_apk" "$reviewed_sha" >/dev/null 2>&1; then echo "accepted failing APK verifier" >&2; exit 1; fi
check test "$(wc -l < "$FAKE_APKSIGNER_LOG")" -eq 2
check test ! -e "$(tail -n 1 "$FAKE_APKSIGNER_LOG")"
if clydevibe-android verify-apk "$reviewed_apk" bad-digest >/dev/null 2>&1; then echo "accepted invalid digest" >&2; exit 1; fi
ln -s "$reviewed_apk" "$tmp/alias.apk"
if clydevibe-android verify-apk "$tmp/alias.apk" "$reviewed_sha" >/dev/null 2>&1; then echo "accepted APK symlink" >&2; exit 1; fi
check test "$(wc -l < "$FAKE_APKSIGNER_LOG")" -eq 2

# ---- Android ADB device bridge ----------------------------------------------
cat > "$tmp/bin/fake-adb" <<'EOF'
#!/bin/sh
printf '%s\n' "$*" >> "$FAKE_ADB_LOG"
if [ "$1" = "devices" ]; then
  printf 'List of devices attached\nTESTSERIAL device product:test model:ClydeTest\n'
  exit 0
fi
if [ "$1" = "pair" ] || [ "$1" = "connect" ] || [ "$1" = "disconnect" ]; then
  printf '%s successful\n' "$1"
  exit 0
fi
if [ "$1" = "-s" ]; then
  shift 2
  case "$1" in
    install) printf '%s\n' "${FAKE_ADB_INSTALL_RESULT:-Success}"; exit "${FAKE_ADB_INSTALL_EXIT:-0}" ;;
    shell)
      shift
      case "$1" in
        monkey) printf 'Launching: Intent { act=android.intent.action.MAIN }\n'; exit 0 ;;
        am) printf 'Status: %s\nActivity: %s\n' "${FAKE_ADB_LAUNCH_STATUS:-ok}" "${FAKE_ADB_LAUNCH_ACTIVITY:-com.example.clydetest/.MainActivity}"; exit 0 ;;
        getprop)
          case "$2" in
            ro.product.manufacturer) echo 'Samsung' ;;
            ro.product.model) echo 'Galaxy Test' ;;
            ro.product.device) echo 'clydetest' ;;
            ro.product.name) echo 'clydetest-userdebug' ;;
            ro.build.version.release) echo '17' ;;
            ro.build.version.sdk) echo '37' ;;
            ro.build.version.security_patch) echo '2026-12-01' ;;
            ro.product.cpu.abi) echo 'arm64-v8a' ;;
            ro.product.cpu.abilist) echo 'arm64-v8a,armeabi-v7a' ;;
            ro.hardware) echo 'qcom' ;;
            ro.board.platform) echo 'test-platform' ;;
          esac
          exit 0 ;;
        wm)
          case "$2" in size) echo 'Physical size: 2560x1600' ;; density) echo 'Physical density: 320' ;; esac
          exit 0 ;;
      esac
      ;;

    logcat) printf '%s\n' '--------- beginning of main' 'I Test: fake log line'; exit "${FAKE_ADB_LOGCAT_EXIT:-0}" ;;
    exec-out) printf '\211PNG\r\n\032\nFAKEPNG'; exit 0 ;;
  esac
fi
echo "unexpected fake adb invocation: $*" >&2
exit 9
EOF
chmod +x "$tmp/bin/fake-adb"
export CLYDEVIBE_ADB="$tmp/bin/fake-adb"
export FAKE_ADB_LOG="$tmp/adb.log"
clydevibe-android device devices | grep -F 'TESTSERIAL device' >/dev/null
clydevibe-android device pair 192.0.2.10:37123 123456 | grep -F 'pair successful' >/dev/null
clydevibe-android device connect 192.0.2.10:5555 | grep -F 'connect successful' >/dev/null
if clydevibe-android device connect :5555 2>/dev/null || clydevibe-android device connect 192.0.2.10:99999 2>/dev/null; then
  echo "accepted malformed ADB network endpoint" >&2; exit 1
fi
if clydevibe-android device pair 192.0.2.10:37123 12 2>/dev/null; then
  echo "accepted malformed pairing code" >&2; exit 1
fi
if clydevibe-android device select MISSING 2>/dev/null; then
  echo "selected a device that was not connected" >&2; exit 1
fi
: > "$tmp/app.apk"
if clydevibe-android device install "$tmp/app.apk" 2>/dev/null; then
  echo "installed without an explicitly selected device" >&2; exit 1
fi
clydevibe-android device select TESTSERIAL | grep -F 'Selected Android device' >/dev/null
check test "$(clydevibe-android device current)" = 'Selected Android device: TESTSERIAL'
clydevibe-android device info | grep -F 'ro.product.model: Galaxy Test' >/dev/null
clydevibe-android device info | grep -F 'ro.product.cpu.abi: arm64-v8a' >/dev/null
clydevibe-android device info | grep -F 'display size: Physical size: 2560x1600' >/dev/null
clydevibe-android device install "$tmp/app.apk" | grep -F 'Success' >/dev/null
clydevibe-android device launch com.example.clydetest | grep -F 'Launching' >/dev/null
# Reviewed smoke workflow pins the target and reviewed bytes, then captures bounded logcat after screenshot success.
smoke_apk="$tmp/project/smoke.apk"
printf 'test apk bytes' > "$smoke_apk"
smoke_sha="$(sha256sum < "$smoke_apk")"; smoke_sha="${smoke_sha%% *}"
before="$(wc -l < "$FAKE_ADB_LOG")"
smoke_output="$(clydevibe-android device smoke "$smoke_apk" com.example.clydetest TESTSERIAL "$smoke_sha")"
printf '%s\n' "$smoke_output" | grep -Fx "Smoke evidence reviewed APK SHA-256: $smoke_sha" >/dev/null
smoke_capture_sha="$(printf '%s\n' "$smoke_output" | sed -n 's/^Smoke evidence screenshot SHA-256: //p')"
smoke_capture_path="$(printf '%s\n' "$smoke_output" | sed -n 's/^Screenshot saved: //p')"
test "$(printf '%s\n' "$smoke_output" | grep -c '^Smoke evidence reviewed APK SHA-256: ')" -eq 1
test "$(printf '%s\n' "$smoke_output" | grep -c '^Smoke evidence screenshot SHA-256: ')" -eq 1
test "$(printf '%s\n' "$smoke_output" | grep -c '^Screenshot saved: ')" -eq 1
test "$(sha256sum < "$smoke_capture_path" | cut -d ' ' -f 1)" = "$smoke_capture_sha"
smoke_report="$(printf '%s\n' "$smoke_output" | sed -n 's/^Smoke report: //p')"
grep -Fx "Reviewed APK SHA-256: $smoke_sha" "$smoke_report" >/dev/null
grep -Fx "Screenshot SHA-256: $smoke_capture_sha" "$smoke_report" >/dev/null
grep -Fx 'Logcat snapshot: saved' "$smoke_report" >/dev/null
smoke_logcat_path="$(printf '%s\n' "$smoke_output" | sed -n 's/^Smoke logcat: //p')"
smoke_logcat_sha="$(printf '%s\n' "$smoke_output" | sed -n 's/^Smoke evidence logcat SHA-256: //p')"
test "$(printf '%s\n' "$smoke_output" | grep -c '^Smoke logcat: ')" -eq 1
test "$(printf '%s\n' "$smoke_output" | grep -c '^Smoke evidence logcat SHA-256: ')" -eq 1
test -s "$smoke_logcat_path"
test "$(sha256sum < "$smoke_logcat_path" | cut -d ' ' -f 1)" = "$smoke_logcat_sha"
new_commands="$(tail -n "+$((before + 1))" "$FAKE_ADB_LOG")"
printf '%s\n' "$new_commands" | grep -F -- '-s TESTSERIAL shell am start -W' >/dev/null
printf '%s\n' "$new_commands" | grep -F -- '-s TESTSERIAL logcat -d -t 5000 -v threadtime' >/dev/null
if clydevibe-android device smoke "$smoke_apk" com.example.clydetest WRONG "$smoke_sha" >/dev/null 2>&1; then echo "accepted wrong approved smoke target" >&2; exit 1; fi
failed_logcat_output="$(FAKE_ADB_LOGCAT_EXIT=1 clydevibe-android device smoke "$smoke_apk" com.example.clydetest TESTSERIAL "$smoke_sha")"
printf '%s\n' "$failed_logcat_output" | grep -Fx "Smoke evidence reviewed APK SHA-256: $smoke_sha" >/dev/null
if printf '%s\n' "$failed_logcat_output" | grep -F 'Smoke logcat: ' >/dev/null; then echo "reported a logcat path after logcat failure" >&2; exit 1; fi
failed_logcat_report="$(printf '%s\n' "$failed_logcat_output" | sed -n 's/^Smoke report: //p')"
grep -Fx 'Logcat snapshot: not saved' "$failed_logcat_report" >/dev/null
before="$(wc -l < "$FAKE_ADB_LOG")"
if FAKE_ADB_INSTALL_RESULT=Failure clydevibe-android device smoke "$smoke_apk" com.example.clydetest TESTSERIAL "$smoke_sha" >/dev/null 2>&1; then echo "accepted failed smoke install" >&2; exit 1; fi
if tail -n "+$((before + 1))" "$FAKE_ADB_LOG" | grep -F 'shell am start' >/dev/null; then echo "launched after failed install" >&2; exit 1; fi
if tail -n "+$((before + 1))" "$FAKE_ADB_LOG" | grep -F 'logcat' >/dev/null; then echo "captured logcat after failed install" >&2; exit 1; fi
before="$(wc -l < "$FAKE_ADB_LOG")"
if FAKE_ADB_LAUNCH_STATUS=failed clydevibe-android device smoke "$smoke_apk" com.example.clydetest TESTSERIAL "$smoke_sha" >/dev/null 2>&1; then echo "accepted failed smoke launch" >&2; exit 1; fi
if tail -n "+$((before + 1))" "$FAKE_ADB_LOG" | grep -F 'exec-out screencap' >/dev/null; then echo "captured after failed launch" >&2; exit 1; fi
if tail -n "+$((before + 1))" "$FAKE_ADB_LOG" | grep -F 'logcat' >/dev/null; then echo "captured logcat after failed launch" >&2; exit 1; fi
if FAKE_ADB_LAUNCH_ACTIVITY=android/.ResolverActivity clydevibe-android device smoke "$smoke_apk" com.example.clydetest TESTSERIAL "$smoke_sha" >/dev/null 2>&1; then echo "accepted different launched activity" >&2; exit 1; fi
before="$(wc -l < "$FAKE_ADB_LOG")"
printf 'changed' > "$smoke_apk"
if clydevibe-android device smoke "$smoke_apk" com.example.clydetest TESTSERIAL "$smoke_sha" >/dev/null 2>&1; then echo "accepted changed smoke APK" >&2; exit 1; fi
if tail -n "+$((before + 1))" "$FAKE_ADB_LOG" | grep -F 'install -r' >/dev/null; then echo "installed a changed APK" >&2; exit 1; fi
# Reviewed install-only workflow pins bytes and target, and never launches or captures.
install_apk="$tmp/project/install.apk"
printf 'install-only apk bytes' > "$install_apk"
install_sha="$(sha256sum < "$install_apk")"; install_sha="${install_sha%% *}"
before="$(wc -l < "$FAKE_ADB_LOG")"
clydevibe-android device install-reviewed "$install_apk" TESTSERIAL "$install_sha" | grep -F 'Install accepted on TESTSERIAL' >/dev/null
new_commands="$(tail -n "+$((before + 1))" "$FAKE_ADB_LOG")"
printf '%s\n' "$new_commands" | grep -F -- '-s TESTSERIAL install -r' >/dev/null
if printf '%s\n' "$new_commands" | grep -E 'shell am start|screencap|logcat' >/dev/null; then echo "install-only workflow launched or captured" >&2; exit 1; fi
if clydevibe-android device install-reviewed "$install_apk" WRONG "$install_sha" >/dev/null 2>&1; then echo "accepted wrong approved install target" >&2; exit 1; fi
before="$(wc -l < "$FAKE_ADB_LOG")"
printf 'changed install bytes' > "$install_apk"
if clydevibe-android device install-reviewed "$install_apk" TESTSERIAL "$install_sha" >/dev/null 2>&1; then echo "accepted changed install APK" >&2; exit 1; fi
if tail -n "+$((before + 1))" "$FAKE_ADB_LOG" | grep -F 'install -r' >/dev/null; then echo "installed a changed APK in install-only workflow" >&2; exit 1; fi
failed_apk="$tmp/project/install-fail.apk"
printf 'reviewed failure apk bytes' > "$failed_apk"
failed_sha="$(sha256sum < "$failed_apk")"; failed_sha="${failed_sha%% *}"
before="$(wc -l < "$FAKE_ADB_LOG")"
if FAKE_ADB_INSTALL_RESULT=Failure clydevibe-android device install-reviewed "$failed_apk" TESTSERIAL "$failed_sha" >/dev/null 2>&1; then echo "accepted failed reviewed install" >&2; exit 1; fi
if tail -n "+$((before + 1))" "$FAKE_ADB_LOG" | grep -E 'shell am start|screencap' >/dev/null; then echo "launched or captured after failed reviewed install" >&2; exit 1; fi
clydevibe-android device logcat
clydevibe-android device logcat 'ClydeVibe:D'
clydevibe-android device live-logcat 5 'ClydeVibe:D'
clydevibe-android device stream-logcat 'ClydeVibe:D' | grep -F 'fake log line' >/dev/null
if clydevibe-android device stream-logcat 'Bad tag:Z' 2>/dev/null; then echo "accepted malformed streaming logcat filter" >&2; exit 1; fi
if clydevibe-android device live-logcat 2 2>/dev/null; then echo "accepted too-short live logcat duration" >&2; exit 1; fi
if clydevibe-android device live-logcat 5 'Bad tag:Z' 2>/dev/null; then echo "accepted malformed live logcat filter" >&2; exit 1; fi
if clydevibe-android device logcat 'Bad tag:Z' 2>/dev/null; then
  echo "accepted malformed logcat filter" >&2; exit 1
fi
clydevibe-android device screenshot
clydevibe-android device capture smoke
check test -s "$tmp/project/.clydevibe/device-tests/history.tsv"
check test -f "$tmp/project/.clydevibe/device-tests/.gitignore"
grep -Fx '*' "$tmp/project/.clydevibe/device-tests/.gitignore" >/dev/null
clydevibe-android device history | grep -F 'TESTSERIAL' >/dev/null
check grep -F -- '-s TESTSERIAL install -r' "$FAKE_ADB_LOG" >/dev/null
check grep -F -- '-s TESTSERIAL logcat -d -t 5000 -v threadtime ClydeVibe:D' "$FAKE_ADB_LOG" >/dev/null
check grep -F -- '-s TESTSERIAL logcat -v threadtime ClydeVibe:D' "$FAKE_ADB_LOG" >/dev/null
check grep -F -- '-s TESTSERIAL shell monkey' "$FAKE_ADB_LOG" >/dev/null
check grep -F -- '-s TESTSERIAL exec-out screencap -p' "$FAKE_ADB_LOG" >/dev/null
clydevibe-android device disconnect | grep -F 'disconnect successful' >/dev/null
if clydevibe-android device current 2>/dev/null; then
  echo "device selection survived disconnect" >&2; exit 1
fi

# ---- clydevibe-opencode -----------------------------------------------------
check sh -n "$scripts/clydevibe-opencode.sh"
opencode_tmp="$tmp/opencode"
opencode_bin="$opencode_tmp/bin"
opencode_fake="$opencode_tmp/fake"
mkdir -p "$opencode_bin" "$opencode_fake"
cp "$scripts/clydevibe-opencode.sh" "$opencode_fake/clydevibe-opencode"
chmod +x "$opencode_fake/clydevibe-opencode"
cat > "$opencode_tmp/version.c" <<'EOF'
#include <stdio.h>
int main(void) { puts("opencode v2.9.9"); return 0; }
EOF
check cc "$opencode_tmp/version.c" -o "$opencode_tmp/version"
export CLYDEVIBE_TEST_BINARY="$opencode_tmp/version"
cat > "$opencode_fake/curl" <<'EOF'
#!/bin/sh
attempt_file="${CLYDEVIBE_TEST_ATTEMPTS:?}"
n=0
[ -f "$attempt_file" ] && n="$(cat "$attempt_file")"
n=$((n + 1))
printf '%s\n' "$n" > "$attempt_file"
if [ "$n" -le "${CLYDEVIBE_TEST_DOWNLOAD_FAILURES:-0}" ]; then exit 7; fi
out=''
while [ "$#" -gt 0 ]; do
  case "$1" in -o) out="$2"; shift 2 ;; *) shift ;; esac
done
cat > "$out" <<'INSTALLER'
#!/bin/sh
printf '%s\n' "$*" >> "$CLYDEVIBE_TEST_INSTALLER_LOG"
mkdir -p "$CLYDEVIBE_OPENCODE_BIN_DIR"
cp "$CLYDEVIBE_TEST_BINARY" "$CLYDEVIBE_OPENCODE_BIN_DIR/opencode"
chmod +x "$CLYDEVIBE_OPENCODE_BIN_DIR/opencode"
INSTALLER
EOF
chmod +x "$opencode_fake/curl"
export CLYDEVIBE_TEST_ATTEMPTS="$opencode_tmp/attempts"
export CLYDEVIBE_TEST_INSTALLER_LOG="$opencode_tmp/installer.log"
export CLYDEVIBE_OPENCODE_RETRY_DELAY=0
# Isolate from any system-installed opencode so PATH-shadow checks are deterministic.
# Build a sanitized bin dir without opencode, then prepend test dirs.
opencode_sysbin="$opencode_tmp/sysbin"
mkdir -p "$opencode_sysbin"
for cmd in sh bash curl timeout od awk grep sed cat chmod mkdir cp rm mktemp readlink uname printf dd cc sleep tr; do
  p="$(command -v "$cmd" 2>/dev/null || true)"
  [ -n "$p" ] && [ ! -e "$opencode_sysbin/$cmd" ] && ln -s "$p" "$opencode_sysbin/$cmd"
done
opencode_path="$opencode_fake:$opencode_bin:$opencode_sysbin"
: > "$CLYDEVIBE_TEST_INSTALLER_LOG"
CLYDEVIBE_TEST_DOWNLOAD_FAILURES=1 \
  CLYDEVIBE_OPENCODE_BIN_DIR="$opencode_bin" \
  PATH="$opencode_path" \
  sh "$scripts/clydevibe-opencode.sh" install | grep -F 'OpenCode opencode v2.9.9 verified' >/dev/null
check grep -Fx -- '--no-modify-path' "$CLYDEVIBE_TEST_INSTALLER_LOG" >/dev/null
CLYDEVIBE_OPENCODE_BIN_DIR="$opencode_bin" \
  PATH="$opencode_path" \
  sh "$scripts/clydevibe-opencode.sh" verify | grep -F 'OpenCode opencode v2.9.9 verified' >/dev/null
# Support both actual vendor output and bare v2 output while rejecting v1.
for version in 'v2.9.9' '2.9.9' 'opencode v2.9.9'; do
  printf '#include <stdio.h>\nint main(void) { puts("%s"); return 0; }\n' "$version" > "$opencode_tmp/version.c"
  check cc "$opencode_tmp/version.c" -o "$opencode_bin/opencode"
  CLYDEVIBE_OPENCODE_BIN_DIR="$opencode_bin" PATH="$opencode_path" sh "$scripts/clydevibe-opencode.sh" verify >/dev/null
done
printf '#include <stdio.h>\nint main(void) { puts("opencode v1.9.9"); return 0; }\n' > "$opencode_tmp/version.c"
check cc "$opencode_tmp/version.c" -o "$opencode_bin/opencode"
if CLYDEVIBE_OPENCODE_BIN_DIR="$opencode_bin" PATH="$opencode_path" sh "$scripts/clydevibe-opencode.sh" verify >/dev/null 2>&1; then
  echo "accepted vendor-prefixed OpenCode v1" >&2; exit 1
fi
cp "$CLYDEVIBE_TEST_BINARY" "$opencode_bin/opencode"
# A shadowing CLI must not be reported as the verified default.
printf '#!/bin/sh\necho v1.0.0\n' > "$opencode_fake/opencode"
chmod +x "$opencode_fake/opencode"
if CLYDEVIBE_OPENCODE_BIN_DIR="$opencode_bin" PATH="$opencode_path" sh "$scripts/clydevibe-opencode.sh" verify >/dev/null 2>&1; then
  echo "accepted a shadowing OpenCode CLI" >&2; exit 1
fi
rm "$opencode_fake/opencode"
# Wrong ELF architecture must be rejected rather than packaged or executed.
printf '\000\000' | dd of="$opencode_bin/opencode" bs=1 seek=18 conv=notrunc 2>/dev/null
if CLYDEVIBE_OPENCODE_BIN_DIR="$opencode_bin" \
    PATH="$opencode_path" \
    sh "$scripts/clydevibe-opencode.sh" verify >/dev/null 2>&1; then
  echo "accepted an OpenCode binary for the wrong architecture" >&2; exit 1
fi
# Non-ELF executable and malformed retry settings must also fail.
printf '#!/bin/sh\necho v2.9.9\n' > "$opencode_bin/opencode"
if CLYDEVIBE_OPENCODE_BIN_DIR="$opencode_bin" PATH="$opencode_path" sh "$scripts/clydevibe-opencode.sh" verify >/dev/null 2>&1; then
  echo "accepted non-ELF OpenCode" >&2; exit 1
fi
: > "$CLYDEVIBE_TEST_ATTEMPTS"
if CLYDEVIBE_OPENCODE_ATTEMPTS=999 CLYDEVIBE_OPENCODE_BIN_DIR="$opencode_bin" \
    PATH="$opencode_path" sh "$scripts/clydevibe-opencode.sh" install > "$opencode_tmp/limit.log" 2>&1; then
  echo "accepted unbounded retry count" >&2; exit 1
fi
check grep -F 'Retry settings are outside supported bounds' "$opencode_tmp/limit.log"
[ ! -s "$CLYDEVIBE_TEST_ATTEMPTS" ] || { echo "invalid retry settings attempted a download" >&2; exit 1; }
# A permanently failing download must fail explicitly after the bounded retries.
: > "$CLYDEVIBE_TEST_ATTEMPTS"
if CLYDEVIBE_TEST_DOWNLOAD_FAILURES=99 CLYDEVIBE_OPENCODE_ATTEMPTS=2 \
    CLYDEVIBE_OPENCODE_BIN_DIR="$opencode_bin" \
    PATH="$opencode_path" \
    sh "$scripts/clydevibe-opencode.sh" install >/dev/null 2>&1; then
  echo "accepted a failed OpenCode installer download" >&2; exit 1
fi
unset CLYDEVIBE_TEST_ATTEMPTS CLYDEVIBE_TEST_INSTALLER_LOG CLYDEVIBE_OPENCODE_RETRY_DELAY \
  CLYDEVIBE_TEST_DOWNLOAD_FAILURES CLYDEVIBE_OPENCODE_BIN_DIR CLYDEVIBE_TEST_BINARY

python3 "$root/tools/test_profile_instructions.py"
python3 "$root/tools/test_handoff_snapshot.py"
python3 "$root/tools/test_change_budget.py"
python3 "$root/tools/test_agent_change_budget.py"
python3 "$root/tools/test_committed_tree.py"
python3 "$root/tools/test_provider_status.py"
python3 "$root/tools/test_toolchain_check.py"
python3 "$root/tools/test_android_preflight.py"
python3 "$root/tools/test_android_instrumentation.py"

echo "Shell helper tests passed."

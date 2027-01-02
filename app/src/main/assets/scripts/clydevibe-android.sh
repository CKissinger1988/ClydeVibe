#!/bin/sh
# Android application toolchain and explicitly selected ADB device bridge.
set -eu

SDK_ROOT="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/usr/lib/android-sdk}}"
GRADLE_VERSION="8.9"
GRADLE_HOME="${HOME}/.local/share/clydevibe/gradle-${GRADLE_VERSION}"
ADB_CONFIG="${HOME}/.config/clydevibe/android-device"

usage() {
  cat <<'HELP'
ClydeVibe Android development
  clydevibe-android doctor                 Inspect Java, Gradle, Android SDK and build tools
  clydevibe-android preflight [DIR]        Check project and configured SDK components without building
  clydevibe-android install                Install Java/Gradle and available Ubuntu Android SDK packages
  clydevibe-android build [DIR]            Build locally and copy APKs into DIR/dist
  clydevibe-android bundle [DIR]           Build release AAB; uses project signing configuration
  clydevibe-android signing-key ALIAS     Generate a new project key interactively; never overwrite
  clydevibe-android verify-apk APK SHA256  Verify the signature of the exact reviewed APK
  clydevibe-android remote-build [BRANCH]  Push a clean branch, run GitHub Actions, download its APK

Android device bridge (ADB over USB or Android Wireless Debugging):
  clydevibe-android device devices
  clydevibe-android device pair HOST:PORT PAIRING_CODE
  clydevibe-android device connect HOST:PORT
  clydevibe-android device app-status SERIAL PACKAGE  Read package and primary-process presence
  clydevibe-android device select SERIAL
  clydevibe-android device current
  clydevibe-android device info       Show selected device model, Android version, ABI, display and build metadata
  clydevibe-android device disconnect [SERIAL]
  clydevibe-android device install APK
  clydevibe-android device install-reviewed APK SERIAL SHA256  Install exact reviewed APK; no launch or capture
  clydevibe-android device instrument SERIAL PACKAGE/RUNNER  Run explicitly selected installed instrumentation
  clydevibe-android device instrument-history  Show retained instrumentation result metadata
  clydevibe-android device launch APPLICATION_ID
  clydevibe-android device smoke APK APPLICATION_ID SERIAL SHA256  Install, launch, screenshot; bounded logcat after success
  clydevibe-android device logcat [TAG:PRIORITY]
  clydevibe-android device live-logcat [SECONDS 5-120] [TAG:PRIORITY]
  clydevibe-android device stream-logcat [TAG:PRIORITY]  Stream logcat until the caller stops the process
  clydevibe-android device screenshot
  clydevibe-android device capture [LABEL]
  clydevibe-android device history

Pair/connect devices in Android Developer options first. Device selection is explicit;
install and launch never choose an arbitrary connected device. Captures are stored in
the current project under .clydevibe/device-tests/. Logs may contain private app data.
The Android SDK is host-architecture-sensitive. On ARM64, some Google SDK build
tools (especially aapt2) may be x86_64-only; doctor reports this rather than
claiming that an SDK install guarantees a working local build.
HELP
}

find_sdkmanager() {
  command -v sdkmanager 2>/dev/null && return 0
  for candidate in "$SDK_ROOT/cmdline-tools/latest/bin/sdkmanager" "$SDK_ROOT/tools/bin/sdkmanager"; do
    [ ! -x "$candidate" ] || { printf '%s\n' "$candidate"; return 0; }
  done
  return 1
}

find_apksigner() {
  command -v apksigner 2>/dev/null && return 0
  # Prefer the installed known SDK build tools; other installed versions are accepted.
  for candidate in "$SDK_ROOT/build-tools/35.0.0/apksigner" "$SDK_ROOT"/build-tools/*/apksigner; do
    [ ! -x "$candidate" ] || { printf '%s\n' "$candidate"; return 0; }
  done
  return 1
}

# Dedicated interactive project key generation; no password argument or project mutation.
generate_signing_key() (
  [ "$#" -eq 1 ] || { echo "Usage: clydevibe-android signing-key ALIAS" >&2; exit 2; }
  alias="$1"
  case "$alias" in ""|[!A-Za-z0-9]*|*[!A-Za-z0-9._-]*) echo "Invalid key alias." >&2; exit 2 ;; esac
  [ "${#alias}" -le 64 ] || { echo "Invalid key alias." >&2; exit 2; }
  [ -t 0 ] && [ -t 1 ] || { echo "Open an interactive terminal for hidden password prompts." >&2; exit 2; }
  command -v keytool >/dev/null 2>&1 || { echo "Install the Java toolchain first." >&2; exit 127; }
  umask 077
  base="$HOME/.clydevibe"
  store="$base/signing"
  [ ! -L "$base" ] && [ ! -L "$store" ] || { echo "Signing directory must not be a symbolic link." >&2; exit 3; }
  mkdir -p -- "$store" || exit 3
  [ -d "$store" ] && [ "$(stat -c %a -- "$store")" = 700 ] || {
    echo "Signing directory must have private mode 700. Review permissions before retrying." >&2; exit 3;
  }
  # Only a newly created private directory is used, never a caller-supplied output path.
  directory="$(mktemp -d "$store/key.XXXXXXXX")" || exit 3
  key="$directory/project-signing.p12"
  printf '*\n' > "$directory/.gitignore" || { rmdir -- "$directory" 2>/dev/null || true; exit 3; }
  printf 'Generating a NEW Android project signing key with alias %s.\n' "$alias"
  printf 'Enter the password only at the keytool prompt. Save it separately; do not commit it.\n'
  if keytool -genkeypair -storetype PKCS12 -keystore "$key" -alias "$alias" \
      -keyalg RSA -keysize 3072 -validity 10000 && [ -f "$key" ] && [ ! -L "$key" ] && [ -s "$key" ] &&
      chmod 600 -- "$key"; then
    printf '\nProject key generated: %s\nAlias: %s\n' "$key" "$alias"
    echo "Back up the keystore securely and keep the password separately. Do not replace an existing app signing key."
    echo "Configure your project's release signing separately; no Gradle file, APK or release was changed."
  else
    if [ -e "$key" ]; then
      printf 'Key generation was not confirmed; inspect the private directory before deleting or retrying: %s\n' "$directory" >&2
    else
      rm -f -- "$directory/.gitignore"
      rmdir -- "$directory" 2>/dev/null || true
      echo "Key generation failed or was cancelled." >&2
    fi
    exit 4
  fi
)

verify_apk() (
  [ "$#" -eq 2 ] || { echo "Usage: clydevibe-android verify-apk APK SHA256" >&2; exit 2; }
  apk="$1"
  expected="$2"
  printf '%s\n' "$expected" | grep -Eq '^[a-f0-9]{64}$' || { echo "Expected a reviewed SHA-256 digest." >&2; exit 2; }
  [ -f "$apk" ] && [ ! -L "$apk" ] && [ -s "$apk" ] || { echo "APK must be an existing nonempty regular file." >&2; exit 2; }
  verifier="$(find_apksigner)" || { echo "apksigner is unavailable. Install a compatible Android SDK build-tools package first." >&2; exit 127; }
  # Verify a private, bounded copy rather than a mutable build output. The digest
  # must match the inspection even if the original is rebuilt during copying.
  tmp="$(mktemp -d)" || exit 3
  trap 'rm -rf -- "$tmp"' EXIT
  trap 'exit 130' INT
  trap 'exit 143' TERM
  head -c 536870913 -- "$apk" > "$tmp/reviewed.apk" || { echo "Could not copy APK for verification." >&2; exit 3; }
  size="$(wc -c < "$tmp/reviewed.apk")"
  [ "$size" -ge 1 ] && [ "$size" -le 536870912 ] || { echo "APK exceeds the 512 MiB verification limit." >&2; exit 3; }
  actual="$(sha256sum < "$tmp/reviewed.apk")"
  actual="${actual%% *}"
  [ "$actual" = "$expected" ] || { echo "APK changed since inspection; refresh Release Lab metadata." >&2; exit 3; }
  printf 'Reviewed APK SHA-256: %s\n' "$actual"
  printf 'Verifier: %s\n' "$verifier"
  if "$verifier" verify --verbose --print-certs "$tmp/reviewed.apk"; then
    echo "Signature verification passed for the reviewed APK digest."
  else
    echo "Signature verification did not pass. Review verifier output; no release approval is implied." >&2
    exit 4
  fi
)

find_adb() {
  if [ -n "${CLYDEVIBE_ADB:-}" ]; then
    [ -x "$CLYDEVIBE_ADB" ] || { echo "Configured CLYDEVIBE_ADB is not executable." >&2; return 1; }
    printf '%s\n' "$CLYDEVIBE_ADB"
    return 0
  fi
  command -v adb 2>/dev/null && return 0
  if [ -x "$SDK_ROOT/platform-tools/adb" ]; then
    printf '%s\n' "$SDK_ROOT/platform-tools/adb"
    return 0
  fi
  return 1
}

adb_call() {
  adb_path="$(find_adb)" || {
    echo "ADB is missing. Run clydevibe-android install and check clydevibe-android doctor." >&2
    return 127
  }
  "$adb_path" "$@"
}

doctor() {
  echo "Android project: ${PWD}"
  echo "Host architecture: $(dpkg --print-architecture 2>/dev/null || uname -m)"
  if command -v java >/dev/null 2>&1; then java -version 2>&1 | head -n 1; else echo "[missing] Java"; fi
  if command -v gradle >/dev/null 2>&1; then gradle --version | sed -n '1,8p'; else echo "[missing] Gradle"; fi
  echo "Android SDK root: $SDK_ROOT"
  [ -d "$SDK_ROOT" ] && echo "[ok] SDK directory" || echo "[missing] SDK directory"
  [ -f "$SDK_ROOT/platforms/android-35/android.jar" ] && echo "[ok] Android platform 35" || echo "[missing] Android platform 35"
  [ -x "$SDK_ROOT/build-tools/35.0.0/aapt2" ] && echo "[ok] Build tools 35.0.0" || echo "[missing] Build tools 35.0.0"
  adb_path="$(find_adb 2>/dev/null || true)"
  if [ -n "$adb_path" ]; then
    echo "[ok] ADB platform tools: $adb_path"
    if command -v file >/dev/null 2>&1; then
      file "$adb_path"
      case "$(dpkg --print-architecture 2>/dev/null || uname -m)" in
        arm64|aarch64)
          if file "$adb_path" | grep -qi 'x86-64'; then
            echo "[blocked] ADB is x86_64; install ARM64 platform-tools or use a compatible host."
          fi
          ;;
      esac
    fi
  else echo "[missing] adb"; fi
  if [ -x "$SDK_ROOT/build-tools/35.0.0/aapt2" ] && command -v file >/dev/null 2>&1; then
    file "$SDK_ROOT/build-tools/35.0.0/aapt2"
    case "$(dpkg --print-architecture 2>/dev/null || uname -m)" in
      arm64|aarch64)
        if file "$SDK_ROOT/build-tools/35.0.0/aapt2" | grep -qi 'x86-64'; then
          echo "[blocked] aapt2 is x86_64; it cannot execute natively in this ARM64 PRoot."
        fi
        ;;
    esac
  fi
  if find_sdkmanager >/dev/null 2>&1; then echo "[ok] sdkmanager available"; else echo "[missing] sdkmanager"; fi
  if find_apksigner >/dev/null 2>&1; then echo "[ok] apksigner available"; else echo "[missing] apksigner"; fi
  echo "Use clydevibe-android install to install the locally available components."
}

# Inspect the configured SDK, without executing project scripts or SDK binaries.
preflight_project() (
  [ "$#" -le 1 ] || { echo "Usage: clydevibe-android preflight [DIR]" >&2; exit 2; }
  project="${1:-.}"
  [ -d "$project" ] || { echo "Project directory unavailable." >&2; exit 2; }
  missing=0
  check_file() {
    if [ -f "$1" ]; then printf '[present] %s\n' "$2"
    else printf '[missing] %s\n' "$2"; missing=1; fi
  }
  if [ -f "$project/settings.gradle" ] || [ -f "$project/settings.gradle.kts" ]; then
    echo "[present] Gradle settings"
  else echo "[missing] Gradle settings"; missing=1; fi
  if [ -f "$project/app/build.gradle" ] || [ -f "$project/app/build.gradle.kts" ]; then
    echo "[present] app module build file"
  else echo "[missing] app module build file"; missing=1; fi
  if [ -x "$project/gradlew" ]; then echo "[present] executable Gradle wrapper"
  elif command -v gradle >/dev/null 2>&1; then echo "[present] system Gradle fallback"
  else echo "[missing] executable Gradle wrapper or system Gradle"; missing=1; fi
  if command -v java >/dev/null 2>&1; then echo "[present] Java command"
  else echo "[missing] Java command"; missing=1; fi
  build_file=""
  if [ -L "$project/app" ]; then
    echo "[unknown] app module directory is a symlink"; missing=1
  elif [ -f "$project/app/build.gradle" ] && [ ! -L "$project/app/build.gradle" ] &&
      [ -f "$project/app/build.gradle.kts" ] && [ ! -L "$project/app/build.gradle.kts" ]; then
    echo "[unknown] both Groovy and Kotlin app build files are present"; missing=1
  elif [ -f "$project/app/build.gradle" ] && [ ! -L "$project/app/build.gradle" ]; then
    build_file="$project/app/build.gradle"
  elif [ -f "$project/app/build.gradle.kts" ] && [ ! -L "$project/app/build.gradle.kts" ]; then
    build_file="$project/app/build.gradle.kts"
  else
    echo "[unknown] app build file must be a regular, non-symlink file"; missing=1
  fi
  compile_sdk=""; build_tools=""; selection_unknown=0
  [ -n "$build_file" ] || selection_unknown=1
  # AGP may select another SDK root via local.properties. Do not follow or print
  # private paths; conservatively mark the effective root unverified.
  if [ -e "$project/local.properties" ] || [ -L "$project/local.properties" ]; then
    echo "[unknown] local.properties may override the configured SDK root"; missing=1; selection_unknown=1
  fi
  if [ -n "$build_file" ]; then
    declarations="$(/usr/bin/python3 -I - "$build_file" <<'PY'
import os, re, stat, sys
path = sys.argv[1]
try:
    before = os.lstat(path)
    if not stat.S_ISREG(before.st_mode) or before.st_size > 131072:
        raise ValueError("unsafe build file")
    flags = os.O_RDONLY | getattr(os, "O_NOFOLLOW", 0)
    fd = os.open(path, flags)
    try:
        opened = os.fstat(fd)
        def identity(info):
            return (info.st_dev, info.st_ino, info.st_size, info.st_mtime_ns, info.st_ctime_ns)
        if identity(opened) != identity(before):
            raise ValueError("build file changed")
        data = os.read(fd, 131073)
        after = os.fstat(fd)
        if len(data) > 131072 or len(data) != opened.st_size or identity(opened) != identity(after):
            raise ValueError("build file changed or oversized")
    finally:
        os.close(fd)
    text = data.decode("utf-8", "strict")
except (OSError, UnicodeError, ValueError):
    print("UNKNOWN compileSdk")
    print("UNKNOWN buildToolsVersion")
    raise SystemExit(0)
if chr(34) * 3 in text or chr(39) * 3 in text:
    print("UNKNOWN compileSdk")
    print("UNKNOWN buildToolsVersion")
    raise SystemExit(0)
block = False
found = {"compileSdk": [], "buildToolsVersion": []}
for raw in text.splitlines():
    line = raw
    while True:
        if block:
            end = line.find("*/")
            if end < 0:
                line = ""
                break
            line = line[end + 2:]
            block = False
        start = line.find("/*")
        slash = line.find("//")
        if slash >= 0 and (start < 0 or slash < start):
            line = line[:slash]
            break
        if start < 0:
            break
        end = line.find("*/", start + 2)
        if end < 0:
            line = line[:start]
            block = True
            break
        line = line[:start] + " " + line[end + 2:]
    line = line.strip()
    if not line:
        continue
    if re.search(r"\bcompileSdk(?:Version)?\b", line):
        match = re.fullmatch(r"compileSdk(?:Version)?(?:\s*=\s*|\s+)([0-9]{1,3})\s*;?", line)
        found["compileSdk"].append(match.group(1) if match and int(match.group(1)) >= 1 else None)
    if re.search(r"\bbuildToolsVersion\b", line):
        match = re.fullmatch(r"buildToolsVersion(?:\s*=\s*|\s+)[\"']([0-9]{1,3}\.[0-9]{1,3}(?:\.[0-9]{1,3})?)[\"']\s*;?", line)
        found["buildToolsVersion"].append(match.group(1) if match else None)
for key in ("compileSdk", "buildToolsVersion"):
    values = found[key]
    if block:
        print("UNKNOWN " + key)
    elif not values:
        print("ABSENT " + key)
    elif len(values) != 1 or values[0] is None:
        print("UNKNOWN " + key)
    else:
        print("LITERAL " + key + " " + values[0])
PY
)" || declarations=""
    declaration_count=0
    while IFS=' ' read -r state key value; do
      case "$state:$key" in
        LITERAL:compileSdk) compile_sdk="$value"; declaration_count=$((declaration_count + 1)) ;;
        LITERAL:buildToolsVersion) build_tools="$value"; declaration_count=$((declaration_count + 1)) ;;
        ABSENT:compileSdk|ABSENT:buildToolsVersion)
          echo "[unknown] $key declaration absent; checking legacy baseline only"; missing=1; selection_unknown=1; declaration_count=$((declaration_count + 1)) ;;
        UNKNOWN:compileSdk|UNKNOWN:buildToolsVersion)
          echo "[unknown] unsupported or dynamic $key declaration"; missing=1; selection_unknown=1; declaration_count=$((declaration_count + 1)) ;;
      esac
    done <<EOF
$declarations
EOF
    if [ "$declaration_count" -ne 2 ]; then
      echo "[unknown] static SDK declaration inspection did not complete"; missing=1; selection_unknown=1
    fi
  fi
  [ -n "$compile_sdk" ] || compile_sdk=35
  [ -n "$build_tools" ] || build_tools=35.0.0
  if [ "$selection_unknown" -eq 0 ] && [ -n "$compile_sdk" ] && [ -n "$build_tools" ]; then
    echo "Checking literal SDK declarations: compileSdk $compile_sdk; build-tools $build_tools"
  else
    echo "Checking known SDK packages only (fallback is not the effective selection): compileSdk $compile_sdk; build-tools $build_tools"
  fi
  check_file "$SDK_ROOT/platforms/android-$compile_sdk/android.jar" "Android $compile_sdk platform"
  aapt="$SDK_ROOT/build-tools/$build_tools/aapt2"
  if [ ! -f "$aapt" ] || [ ! -x "$aapt" ]; then echo "[missing] executable aapt2"; missing=1
  else
    echo "[present] executable aapt2"
    # ELF64 little-endian e_machine identifies common native host binaries.
    machine="$(od -An -tu1 -N20 "$aapt" 2>/dev/null | awk '
      { for (i=1;i<=NF;i++) b[++n]=$i }
      END { if (n>=20 && b[1]==127 && b[2]==69 && b[3]==76 && b[4]==70 && b[5]==2 && b[6]==1)
        print b[19] ":" b[20] }')"
    host="$(uname -m)"
    case "$host:$machine" in
      aarch64:183:0|arm64:183:0|x86_64:62:0|amd64:62:0) echo "[present] matching aapt2 ELF architecture" ;;
      *:) echo "[unknown] aapt2 architecture"; missing=1 ;;
      *) echo "[blocked] aapt2 ELF architecture differs from host"; missing=1 ;;
    esac
  fi
  echo "Literal SDK declarations were checked without executing project code; dynamic Gradle conventions and build execution remain unverified."
  [ "$missing" -eq 0 ]
)

install_toolchain() {
  if [ "$(id -u)" -ne 0 ]; then
    echo "Run this command inside ClydeVibe's Ubuntu rootfs as its configured root user." >&2
    exit 2
  fi
  export DEBIAN_FRONTEND=noninteractive
  apt-get update
  apt-get install -y --no-install-recommends ca-certificates curl unzip file openjdk-17-jdk
  packages=""
  for package in adb android-sdk android-sdk-platform-tools android-sdk-build-tools apksigner; do
    if apt-cache show "$package" >/dev/null 2>&1; then packages="$packages $package"; fi
  done
  if [ -n "$packages" ]; then
    # shellcheck disable=SC2086
    apt-get install -y --no-install-recommends $packages || echo "Some distro Android SDK packages were unavailable; continuing with the available tools."
  fi

  mkdir -p "$(dirname "$GRADLE_HOME")"
  if [ ! -x "$GRADLE_HOME/bin/gradle" ]; then
    archive="/tmp/gradle-${GRADLE_VERSION}-bin.zip"
    curl -fL --retry 3 "https://services.gradle.org/distributions/gradle-${GRADLE_VERSION}-bin.zip" -o "$archive"
    unzip -q -o "$archive" -d "$(dirname "$GRADLE_HOME")"
    rm -f "$archive"
  fi
  mkdir -p /usr/local/bin
  ln -sf "$GRADLE_HOME/bin/gradle" /usr/local/bin/gradle

  mkdir -p /etc/profile.d
  cat > /etc/profile.d/clydevibe-android.sh <<EOF
export ANDROID_HOME="$SDK_ROOT"
export ANDROID_SDK_ROOT="$SDK_ROOT"
export PATH="\$ANDROID_HOME/platform-tools:\$ANDROID_HOME/cmdline-tools/latest/bin:\$PATH"
EOF

  manager="$(find_sdkmanager 2>/dev/null || true)"
  if [ -n "$manager" ]; then
    yes | "$manager" --sdk_root="$SDK_ROOT" --licenses >/dev/null 2>&1 || true
    "$manager" --sdk_root="$SDK_ROOT" "platforms;android-35" "build-tools;35.0.0" "platform-tools" || {
      echo "sdkmanager could not provision Google Android SDK components on this host." >&2
      echo "The project source/template remains usable; use a compatible remote build host for APK assembly." >&2
    }
  else
    echo "No sdkmanager is available from the installed Ubuntu packages."
    echo "The Android project template is ready, but a complete SDK platform/build-tools install is still required."
  fi
  echo "Android toolchain bootstrap finished. Review 'clydevibe-android doctor' before building."
}

build_project() {
  project="$(cd "${1:-.}" && pwd)"
  [ -f "$project/settings.gradle" ] || [ -f "$project/settings.gradle.kts" ] || {
    echo "No Gradle settings file found in $project" >&2; exit 2;
  }
  [ -f "$project/app/build.gradle" ] || [ -f "$project/app/build.gradle.kts" ] || {
    echo "No Android app module found at app/build.gradle(.kts)" >&2; exit 2;
  }
  cd "$project"
  if [ -x ./gradlew ]; then ./gradlew --no-daemon assembleDebug
  elif command -v gradle >/dev/null 2>&1; then gradle --no-daemon assembleDebug
  else echo "Gradle is missing. Run clydevibe-android install." >&2; exit 127
  fi
  mkdir -p "$project/dist"
  found=0
  for apk in "$project"/app/build/outputs/apk/*/*.apk; do
    [ -f "$apk" ] || continue
    cp -f "$apk" "$project/dist/"
    echo "APK: $project/dist/${apk##*/}"
    found=1
  done
  [ "$found" -eq 1 ] || { echo "Build finished but no APK artifact was found." >&2; exit 3; }
}

bundle_project() {
  project="$(cd "${1:-.}" && pwd)"
  [ -f "$project/settings.gradle" ] || [ -f "$project/settings.gradle.kts" ] || {
    echo "No Gradle settings file found in $project" >&2; exit 2;
  }
  [ -f "$project/app/build.gradle" ] || [ -f "$project/app/build.gradle.kts" ] || {
    echo "No Android app module found at app/build.gradle(.kts)" >&2; exit 2;
  }
  cd "$project"
  marker="$(mktemp)"
  trap 'rm -f "$marker"' EXIT
  # Separate the marker from even sub-second fixture builds on coarse filesystems.
  sleep 1
  if [ -x ./gradlew ]; then ./gradlew --no-daemon --rerun-tasks bundleRelease
  elif command -v gradle >/dev/null 2>&1; then gradle --no-daemon --rerun-tasks bundleRelease
  else echo "Gradle is missing. Run clydevibe-android install." >&2; exit 127
  fi
  mkdir -p "$project/dist"
  found=0
  for bundle in "$project"/app/build/outputs/bundle/release/*.aab; do
    [ -f "$bundle" ] && [ -s "$bundle" ] && [ "$bundle" -nt "$marker" ] || continue
    cp -f "$bundle" "$project/dist/"
    echo "AAB: $project/dist/${bundle##*/}"
    found=1
  done
  [ "$found" -eq 1 ] || { echo "Build finished but no fresh release AAB was found." >&2; exit 3; }
  echo "Bundle generated. Signing depends on the project's Gradle configuration; verify before distribution."
}

remote_build() {
  project="$(pwd -P)"
  branch="$(git branch --show-current 2>/dev/null || true)"
  [ -n "$branch" ] || { echo "Remote builds require a Git branch." >&2; exit 2; }
  if [ "${1:-$branch}" != "$branch" ]; then
    echo "Switch to the requested branch before running remote-build; refusing to push a different branch implicitly." >&2
    exit 2
  fi
  command -v gh >/dev/null 2>&1 || { echo "GitHub CLI is missing; install it with clydevibe-setup." >&2; exit 127; }
  gh auth status >/dev/null 2>&1 || { echo "Sign in with 'gh auth login' before remote builds." >&2; exit 2; }
  gh auth setup-git
  git remote get-url origin >/dev/null 2>&1 || { echo "No Git remote named origin is configured." >&2; exit 2; }
  default_branch="$(gh repo view --json defaultBranchRef --jq '.defaultBranchRef.name' 2>/dev/null || true)"
  [ -n "$default_branch" ] || { echo "Could not determine the GitHub repository's default branch." >&2; exit 2; }
  [ "$branch" != "$default_branch" ] || {
    echo "Create a feature branch first; remote-build will not push directly to the default branch ($default_branch)." >&2; exit 2;
  }
  if [ ! -f .github/workflows/android-build.yml ]; then
    workflow_template="/usr/local/share/clydevibe/android-build.yml"
    [ -f "$workflow_template" ] || { echo "Android remote-build workflow template is missing from this ClydeVibe installation." >&2; exit 2; }
    mkdir -p .github/workflows
    cp "$workflow_template" .github/workflows/android-build.yml
    echo "Created .github/workflows/android-build.yml. Review, commit, and push it, then rerun clydevibe-android remote-build."
    exit 2
  fi
  git ls-files --error-unmatch .github/workflows/android-build.yml >/dev/null 2>&1 || {
    echo "Commit .github/workflows/android-build.yml first, then rerun remote-build." >&2; exit 2;
  }
  if [ -n "$(git status --porcelain)" ]; then
    echo "Commit or stash project changes before remote-build; no files were pushed." >&2
    exit 2
  fi
  head_sha="$(git rev-parse HEAD)"
  echo "Pushing branch $branch ($head_sha) to origin for an Android build…"
  git push -u origin "$branch"
  run_id=""
  attempt=0
  while [ "$attempt" -lt 30 ]; do
    run_id="$(gh run list --workflow android-build.yml --branch "$branch" --event push --limit 10 --json databaseId,headSha --jq ".[] | select(.headSha == \"$head_sha\") | .databaseId" 2>/dev/null | head -n 1 || true)"
    [ -n "$run_id" ] && break
    attempt=$((attempt + 1))
    sleep 5
  done
  [ -n "$run_id" ] || { echo "No GitHub Actions run appeared for commit $head_sha." >&2; exit 3; }
  gh run watch "$run_id" --exit-status
  mkdir -p "$project/dist/remote"
  gh run download "$run_id" --dir "$project/dist/remote"
  find "$project/dist/remote" -type f -name '*.apk' -exec cp -f {} "$project/dist/" \;
  if ! find "$project/dist" -maxdepth 1 -type f -name '*.apk' | grep -q .; then
    echo "Workflow succeeded but no APK artifact was downloaded." >&2
    exit 4
  fi
  find "$project/dist" -maxdepth 1 -type f -name '*.apk' -print
}

valid_endpoint() {
  endpoint="$1"
  printf '%s\n' "$endpoint" | grep -Eq '^[A-Za-z0-9._:-]+:[0-9]{1,5}$' || return 1
  host="${endpoint%:*}"
  [ -n "$host" ] || return 1
  port="${endpoint##*:}"
  [ "$port" -ge 1 ] 2>/dev/null && [ "$port" -le 65535 ] 2>/dev/null
}
valid_serial() {
  case "$1" in ""|-*|*[!A-Za-z0-9._:-]*) return 1 ;; esac
  return 0
}

device_list_has() {
  serial="$1"
  adb_output="$(mktemp)"
  if ! adb_call devices > "$adb_output"; then rm -f "$adb_output"; return 1; fi
  awk -v wanted="$serial" '$1 == wanted && $2 == "device" { found=1 } END { exit !found }' "$adb_output"
  result=$?
  rm -f "$adb_output"
  return "$result"
}


valid_logcat_filter() {
  filter="$1"
  case "$filter" in *:V|*:D|*:I|*:W|*:E|*:F|*:S|*:A) ;; *) return 1 ;; esac
  tag="${filter%:*}"
  [ -n "$tag" ] || return 1
  case "$tag" in *[!A-Za-z0-9_.*-]*) return 1 ;; esac
}
selected_device() {
  requested="${1:-}"
  if [ -n "$requested" ]; then serial="$requested"
  elif [ -f "$ADB_CONFIG" ]; then IFS= read -r serial < "$ADB_CONFIG" || true
  else serial=""; fi
  valid_serial "$serial" || { echo "Select a device first: clydevibe-android device devices, then device select SERIAL." >&2; return 2; }
  device_list_has "$serial" || { echo "Selected device '$serial' is not currently authorized and online. Check adb devices." >&2; return 3; }
  printf '%s\n' "$serial"
}

# An explicitly reviewed single-target workflow. Transport success is not app/hardware acceptance.
device_smoke() (
  [ "$#" -eq 4 ] || { echo "Usage: device smoke APK APPLICATION_ID SERIAL SHA256" >&2; exit 2; }
  apk="$1"; package="$2"; approved="$3"; expected="$4"
  valid_serial "$approved" || { echo "Invalid reviewed device serial." >&2; exit 2; }
  printf '%s\n' "$package" | grep -Eq '^[A-Za-z0-9_]+(\.[A-Za-z0-9_]+)+$' || exit 2
  printf '%s\n' "$expected" | grep -Eq '^[a-f0-9]{64}$' || exit 2
  [ -f "$apk" ] && [ ! -L "$apk" ] && [ -s "$apk" ] || { echo "Reviewed APK is missing." >&2; exit 2; }
  root="$(pwd -P)"
  resolved="$(realpath -e -- "$apk")" || exit 2
  case "$resolved" in "$root"/*) ;; *) echo "APK must be inside this project." >&2; exit 2 ;; esac
  serial="$(selected_device)" || exit $?
  [ "$serial" = "$approved" ] || { echo "Selected device changed; review again." >&2; exit 3; }
  adb_path="$(find_adb)" || exit 127
  command -v timeout >/dev/null 2>&1 || exit 127
  tmp="$(mktemp -d)" || exit 3
  trap 'rm -rf -- "$tmp"' EXIT
  trap 'exit 130' INT
  trap 'exit 143' TERM
  head -c 536870913 -- "$resolved" > "$tmp/reviewed.apk" || exit 3
  size="$(wc -c < "$tmp/reviewed.apk")"
  [ "$size" -ge 1 ] && [ "$size" -le 536870912 ] || { echo "APK exceeds review limit." >&2; exit 3; }
  actual="$(sha256sum < "$tmp/reviewed.apk")"; actual="${actual%% *}"
  [ "$actual" = "$expected" ] || { echo "APK changed since review." >&2; exit 3; }
  # Reject linked output directories and recheck the target before every side effect.
  directory="$root/.clydevibe/device-tests"
  [ ! -L "$root/.clydevibe" ] && [ ! -L "$directory" ] || { echo "Unsafe capture directory." >&2; exit 3; }
  mkdir -p "$directory"
  [ ! -L "$directory/history.tsv" ] && [ ! -L "$directory/.gitignore" ] || exit 3
  [ -f "$directory/.gitignore" ] || printf '*\n!.gitignore\n' > "$directory/.gitignore"
  [ "$(selected_device)" = "$approved" ] || { echo "Device changed before install." >&2; exit 3; }
  echo "Installing reviewed APK on $approved…"
  if ! timeout 180 "$adb_path" -s "$approved" install -r "$tmp/reviewed.apk" > "$tmp/install.txt" 2>&1 ||
      ! tr -d '\r' < "$tmp/install.txt" | grep -Fxq Success; then
    cat "$tmp/install.txt"; echo "Install acceptance not observed; launch not attempted." >&2; exit 4
  fi
  [ "$(selected_device)" = "$approved" ] || { echo "APK installed, but device selection changed before launch." >&2; exit 3; }
  echo "Install succeeded. Requesting launcher activity…"
  if ! timeout 45 "$adb_path" -s "$approved" shell am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -p "$package" > "$tmp/launch.txt" 2>&1; then
    cat "$tmp/launch.txt"; echo "Launch acceptance not observed." >&2; exit 4
  fi
  tr -d '\r' < "$tmp/launch.txt" > "$tmp/launch.clean"
  if ! grep -Fxq 'Status: ok' "$tmp/launch.clean" ||
      ! awk -v pkg="$package" '$1 == "Activity:" && index($2, pkg "/") == 1 { found=1 } END { exit !found }' "$tmp/launch.clean"; then
    cat "$tmp/launch.clean"; echo "Expected application launch was not confirmed." >&2; exit 4
  fi
  sleep 1
  [ "$(selected_device)" = "$approved" ] || { echo "Install and launch accepted; selection changed before capture." >&2; exit 3; }
  if ! timeout 45 "$adb_path" -s "$approved" exec-out screencap -p > "$tmp/screen.png"; then
    echo "Install and launch accepted, but screenshot failed." >&2; exit 4
  fi
  size="$(wc -c < "$tmp/screen.png")"
  signature="$(od -An -tx1 -N8 "$tmp/screen.png" | tr -d ' \n')"
  [ "$size" -ge 8 ] && [ "$size" -le 33554432 ] && [ "$signature" = "89504e470d0a1a0a" ] ||
    { echo "Screenshot unavailable or invalid." >&2; exit 4; }
  stamp="$(date +%Y%m%d-%H%M%S)-$$"
  safe_serial="$(printf '%s' "$approved" | tr -c 'A-Za-z0-9._-' '_')"
  report="$directory/${stamp}_${safe_serial}_smoke.log"
  shot="$directory/${stamp}_${safe_serial}_smoke.png"
  logcat_out="$directory/${stamp}_${safe_serial}_smoke_logcat.log"
  logcat_limit=2097152
  # noclobber ensures an existing capture cannot be overwritten.
  (set -C; cat "$tmp/screen.png" > "$shot") || exit 4
  screenshot_sha="$(sha256sum < "$tmp/screen.png")"; screenshot_sha="${screenshot_sha%% *}"
  saved_sha="$(sha256sum < "$shot")"; saved_sha="${saved_sha%% *}"
  [ "$screenshot_sha" = "$saved_sha" ] || { echo "Saved screenshot changed during capture." >&2; exit 4; }
  logcat_saved=false
  logcat_sha=""
  if [ "$(selected_device)" = "$approved" ]; then
    rm -f "$tmp/logcat.status"
    if (
      set +e
      timeout 45 "$adb_path" -s "$approved" logcat -d -t 5000 -v threadtime 2>"$tmp/logcat.err"
      printf '%s\n' "$?" > "$tmp/logcat.status"
    ) | head -c "$((logcat_limit + 1))" > "$tmp/logcat.log"; then
      logcat_status="$(cat "$tmp/logcat.status" 2>/dev/null || printf '1')"
      logcat_size="$(wc -c < "$tmp/logcat.log")"
      if [ "$logcat_status" = 0 ] && [ "$logcat_size" -ge 1 ] && [ "$logcat_size" -le "$logcat_limit" ]; then
        if (set -C; cat "$tmp/logcat.log" > "$logcat_out"); then
          logcat_sha="$(sha256sum < "$logcat_out")"; logcat_sha="${logcat_sha%% *}"
          logcat_saved=true
        fi
      fi
    fi
    rm -f "$tmp/logcat.log"
  fi
  logcat_failure=""
  if [ "$logcat_saved" = false ]; then
    rm -f "$logcat_out"
    logcat_failure='Bounded logcat snapshot was not saved.'
  fi
  if [ "$logcat_saved" = true ]; then logcat_line='Logcat snapshot: saved'
  else logcat_line='Logcat snapshot: not saved'; fi
  (set -C; printf 'Reviewed APK SHA-256: %s\nScreenshot SHA-256: %s\nPackage: %s\nDevice: %s\nInstall: accepted\nLaunch: accepted\nScreenshot: captured\n%s\nThis is transport evidence, not UI or hardware acceptance.\n' "$actual" "$screenshot_sha" "$package" "$approved" "$logcat_line" > "$report") || exit 4
  printf '%s\t%s\t%s\t%s\n' "$stamp" "$approved" "$report" "$shot" >> "$directory/history.tsv"
  echo "Install, launch and screenshot observed. Review device screenshot; no release acceptance is implied."
  echo "Smoke report: $report"
  echo "Smoke evidence reviewed APK SHA-256: $actual"
  echo "Smoke evidence screenshot SHA-256: $screenshot_sha"
  echo "Screenshot saved: $shot"
  if [ "$logcat_saved" = true ]; then
    echo "Smoke logcat: $logcat_out"
    echo "Smoke evidence logcat SHA-256: $logcat_sha"
  elif [ -n "$logcat_failure" ]; then
    echo "$logcat_failure" >&2
  fi
)

# Install one explicitly reviewed APK on one pinned device. Transport success is not app/hardware acceptance.
device_install_reviewed() (
  [ "$#" -eq 3 ] || { echo "Usage: device install-reviewed APK SERIAL SHA256" >&2; exit 2; }
  apk="$1"; approved="$2"; expected="$3"
  valid_serial "$approved" || { echo "Invalid reviewed device serial." >&2; exit 2; }
  printf '%s\n' "$expected" | grep -Eq '^[a-f0-9]{64}$' || exit 2
  [ -f "$apk" ] && [ ! -L "$apk" ] && [ -s "$apk" ] || { echo "Reviewed APK is missing." >&2; exit 2; }
  root="$(pwd -P)"
  resolved="$(realpath -e -- "$apk")" || exit 2
  case "$resolved" in "$root"/*) ;; *) echo "APK must be inside this project." >&2; exit 2 ;; esac
  serial="$(selected_device)" || exit $?
  [ "$serial" = "$approved" ] || { echo "Selected device changed; review again." >&2; exit 3; }
  adb_path="$(find_adb)" || exit 127
  command -v timeout >/dev/null 2>&1 || exit 127
  tmp="$(mktemp -d)" || exit 3
  trap 'rm -rf -- "$tmp"' EXIT
  trap 'exit 130' INT
  trap 'exit 143' TERM
  head -c 536870913 -- "$resolved" > "$tmp/reviewed.apk" || exit 3
  size="$(wc -c < "$tmp/reviewed.apk")"
  [ "$size" -ge 1 ] && [ "$size" -le 536870912 ] || { echo "APK exceeds review limit." >&2; exit 3; }
  actual="$(sha256sum < "$tmp/reviewed.apk")"; actual="${actual%% *}"
  [ "$actual" = "$expected" ] || { echo "APK changed since review." >&2; exit 3; }
  [ "$(selected_device)" = "$approved" ] || { echo "Device changed before install." >&2; exit 3; }
  echo "Installing reviewed APK on $approved…"
  if ! timeout 180 "$adb_path" -s "$approved" install -r "$tmp/reviewed.apk" > "$tmp/install.txt" 2>&1 ||
      ! tr -d '\r' < "$tmp/install.txt" | grep -Fxq Success; then
    cat "$tmp/install.txt"; echo "Install acceptance not observed." >&2; exit 4
  fi
  echo "Install accepted on $approved. No launch, screenshot, UI or hardware acceptance is implied."
)

device_bridge() {
  action="${1:-help}"
  shift || true
  case "$action" in
    devices)
      adb_call devices -l
      ;;
    pair)
      endpoint="${1:-}"; code="${2:-}"
      valid_endpoint "$endpoint" || { echo "Usage: device pair HOST:PORT PAIRING_CODE" >&2; return 2; }
      printf '%s\n' "$code" | grep -Eq '^[0-9]{6}$' || { echo "Pairing code must be six digits." >&2; return 2; }
      adb_call pair "$endpoint" "$code"
      ;;
    connect)
      endpoint="${1:-}"
      valid_endpoint "$endpoint" || { echo "Usage: device connect HOST:PORT" >&2; return 2; }
      adb_call connect "$endpoint"
      ;;
    select)
      serial="${1:-}"
      valid_serial "$serial" || { echo "Usage: device select SERIAL" >&2; return 2; }
      device_list_has "$serial" || { echo "Device '$serial' is not authorized and online. Check adb devices." >&2; return 3; }
      mkdir -p "$(dirname "$ADB_CONFIG")"
      temporary="$ADB_CONFIG.tmp.$$"
      printf '%s\n' "$serial" > "$temporary"
      chmod 600 "$temporary"
      mv -f "$temporary" "$ADB_CONFIG"
      echo "Selected Android device: $serial"
      ;;
    current)
      serial="$(selected_device)" || return $?
      echo "Selected Android device: $serial"
      ;;
    info)
      serial="$(selected_device)" || return $?
      echo "ANDROID DEVICE"
      echo "Serial: $serial"
      for property in \
        ro.product.manufacturer ro.product.model ro.product.device ro.product.name \
        ro.build.version.release ro.build.version.sdk ro.build.version.security_patch \
        ro.product.cpu.abi ro.product.cpu.abilist ro.hardware ro.board.platform; do
        value="$(adb_call -s "$serial" shell getprop "$property" 2>/dev/null | tr -d '\r' | sed -n '1p')"
        [ -n "$value" ] || value="unknown"
        printf '%s: %s\n' "$property" "$value"
      done
      for display_command in size density; do
        value="$(adb_call -s "$serial" shell wm "$display_command" 2>/dev/null | tr -d '\r' | sed -n '1p')"
        [ -n "$value" ] || value="unavailable"
        printf 'display %s: %s\n' "$display_command" "$value"
      done
      ;;
    disconnect)
      serial="${1:-}"
      if [ -z "$serial" ]; then
        [ ! -f "$ADB_CONFIG" ] || IFS= read -r serial < "$ADB_CONFIG" || true
      fi
      valid_serial "$serial" || { echo "Usage: device disconnect [SERIAL]" >&2; return 2; }
      adb_call disconnect "$serial"
      if [ -f "$ADB_CONFIG" ] && [ "$(cat "$ADB_CONFIG")" = "$serial" ]; then rm -f "$ADB_CONFIG"; fi
      ;;
    install)
      apk="${1:-}"
      [ -n "$apk" ] && [ -f "$apk" ] || { echo "Usage: device install /path/to/app.apk" >&2; return 2; }
      serial="$(selected_device)" || return $?
      adb_call -s "$serial" install -r "$apk"
      ;;
    launch)
      package="${1:-}"
      printf '%s\n' "$package" | grep -Eq '^[A-Za-z0-9_]+(\.[A-Za-z0-9_]+)+$' || { echo "Usage: device launch com.example.application" >&2; return 2; }
      serial="$(selected_device)" || return $?
      adb_call -s "$serial" shell monkey -p "$package" -c android.intent.category.LAUNCHER 1
      ;;
    app-status)
      [ "$#" -eq 2 ] || { echo "Usage: device app-status SERIAL PACKAGE" >&2; return 2; }
      valid_serial "$1" || { echo "Invalid device serial." >&2; return 2; }
      adb_path="$(find_adb)" || { echo "ADB is unavailable." >&2; return 127; }
      /usr/bin/python3 -I /usr/local/bin/clydevibe-android-app-status "$adb_path" "$1" "$2"
      ;;
    instrument)
      [ "$#" -eq 2 ] || { echo "Usage: device instrument SERIAL PACKAGE/RUNNER" >&2; return 2; }
      approved="$1"; component="$2"
      valid_serial "$approved" || { echo "Invalid serial." >&2; return 2; }
      [ "${#component}" -le 255 ] && printf '%s\n' "$component" |
        grep -Eq '^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+/[A-Za-z._][A-Za-z0-9._]*$' ||
        { echo "Invalid instrumentation component." >&2; return 2; }
      [ "$(selected_device "$approved")" = "$approved" ] || return 3
      adb_path="$(find_adb)" || return 127
      command -v timeout >/dev/null 2>&1 || return 127
      root="$PWD"
      directory="$root/.clydevibe/device-tests"
      [ ! -L "$root/.clydevibe" ] && [ ! -L "$directory" ] || { echo "Unsafe capture directory." >&2; return 3; }
      mkdir -p "$directory" || return 3
      [ ! -L "$directory/instrument-history.tsv" ] && [ ! -L "$directory/.gitignore" ] || return 3
      [ -f "$directory/.gitignore" ] || printf '*\n!.gitignore\n' > "$directory/.gitignore"
      tmp="$(mktemp -d)" || return 3
      trap 'rm -rf -- "$tmp"' EXIT
      trap 'exit 130' INT
      trap 'exit 143' TERM
      [ "$(selected_device "$approved")" = "$approved" ] || return 3
      adb_exit=0
      # Raw runner output can contain test names, stack traces and secrets. Keep it temporary.
      (ulimit -f 4096; timeout 300 "$adb_path" -s "$approved" shell am instrument -w -r "$component" > "$tmp/raw" 2>&1) || adb_exit=$?
      bytes="$(wc -c < "$tmp/raw")"
      outcome=UNCONFIRMED
      count=0
      target_check=UNAVAILABLE
      [ "$(selected_device "$approved" 2>/dev/null || true)" = "$approved" ] && target_check=CONFIRMED
      if [ "$adb_exit" -eq 0 ] && [ "$bytes" -le 1048576 ] && [ "$target_check" = CONFIRMED ]; then
        parsed="$(tr -d '\r' < "$tmp/raw" | awk '
          /^INSTRUMENTATION_FAILED|^INSTRUMENTATION_ABORTED|^FAILURES!!!|^INSTRUMENTATION_RESULT: shortMsg=/ { failed=1 }
          /^INSTRUMENTATION_STATUS_CODE: -[12]$/ { failed=1 }
          /^OK \([1-9][0-9]* tests?\)$/ {
            n=$2; gsub(/[^0-9]/, "", n); if (length(n)>6) bad=1; count=n; oks++
          }
          /^INSTRUMENTATION_CODE: / {
            finals++; if ($0 != "INSTRUMENTATION_CODE: -1") bad=1
          }
          END {
            if (failed) print "FAILED 0";
            else if (!bad && oks==1 && finals==1 && count>0) print "PASSED " count;
            else print "UNCONFIRMED 0"
          }')"
        outcome="${parsed% *}"
        count="${parsed#* }"
      fi
      stamp="$(date +%Y%m%d-%H%M%S)-$$"
      safe_serial="$(printf '%s' "$approved" | tr -c 'A-Za-z0-9._-' '_')"
      report="$directory/${stamp}_${safe_serial}_instrument.txt"
      # Fixed fields only. No raw runner output, stack traces or logcat is retained.
      (set -C; {
        printf 'Format: CV_INSTRUMENT_2\nTimestamp: %s\nSerial: %s\nComponent: %s\n' "$stamp" "$approved" "$component"
        printf 'Outcome: %s\nReported tests: %s\nADB exit: %s\nTarget check: %s\n' "$outcome" "$count" "$adb_exit" "$target_check"
      } > "$report") || { echo "Could not save instrumentation report." >&2; return 4; }
      digest="$(sha256sum < "$report")"; digest="${digest%% *}"
      printf '%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\n' "$stamp" "$approved" "$component" "$outcome" "$count" "$target_check" "${report##*/}" "$digest" >> "$directory/instrument-history.tsv" ||
        { echo "Report saved but history could not be updated." >&2; return 4; }
      printf 'Instrumentation outcome: %s\nInstrumentation reported tests: %s\nInstrumentation target check: %s\nInstrumentation report: %s\nInstrumentation report SHA-256: %s\n' "$outcome" "$count" "$target_check" "$report" "$digest"
      [ "$outcome" = PASSED ]
      ;;
    install-reviewed) device_install_reviewed "$@" ;;
    smoke) device_smoke "$@" ;;
    logcat|live-logcat|screenshot|capture|stream-logcat)
      serial="$(selected_device)" || return $?
      directory="$PWD/.clydevibe/device-tests"
      mkdir -p "$directory"
      if [ ! -f "$directory/.gitignore" ]; then printf '*\n!.gitignore\n' > "$directory/.gitignore"; fi
      stamp="$(date +%Y%m%d-%H%M%S)-$$"
      safe_serial="$(printf '%s' "$serial" | tr -c 'A-Za-z0-9._-' '_')"
      label="${1:-}"
      safe_label="$(printf '%s' "$label" | tr -c 'A-Za-z0-9._-' '_' | cut -c1-32)"
      suffix=""
      [ -z "$safe_label" ] || suffix="_$safe_label"
      case "$action" in
        logcat)
          filter="${1:-}"
          if [ -n "$filter" ]; then
            printf '%s\n' "$filter" | grep -Eq '^([A-Za-z0-9_.*-]+):[VDIWEFAS]$' || {
              echo "Invalid logcat filter. Use TAG:PRIORITY, for example ClydeVibe:D or *:E." >&2
              return 2
            }
          fi
          output="$directory/${stamp}_${safe_serial}${suffix}.log"
          if [ -n "$filter" ]; then
            adb_call -s "$serial" logcat -d -t 5000 -v threadtime "$filter" > "$output"
          else
            adb_call -s "$serial" logcat -d -t 5000 -v threadtime > "$output"
          fi
          echo "Logcat saved: $output"
          ;;
        live-logcat)
          seconds="${1:-30}"
          filter="${2:-}"
          case "$seconds" in *[!0-9]*|"") echo "Duration must be 5-120 seconds." >&2; return 2 ;; esac
          [ "$seconds" -ge 5 ] 2>/dev/null && [ "$seconds" -le 120 ] 2>/dev/null || { echo "Duration must be 5-120 seconds." >&2; return 2; }
          if [ -n "$filter" ] && ! valid_logcat_filter "$filter"; then echo "Invalid logcat filter. Use TAG:PRIORITY." >&2; return 2; fi
          command -v timeout >/dev/null 2>&1 || { echo "The timeout utility is required for bounded live logcat." >&2; return 127; }
          adb_path="$(find_adb)" || return 127
          output="$directory/${stamp}_${safe_serial}_live.log"
          if [ -n "$filter" ]; then
            if timeout --signal=INT "${seconds}s" "$adb_path" -s "$serial" logcat -v threadtime "$filter" > "$output"; then status=0; else status=$?; fi
          else
            if timeout --signal=INT "${seconds}s" "$adb_path" -s "$serial" logcat -v threadtime > "$output"; then status=0; else status=$?; fi
          fi
          if [ "$status" -ne 0 ] && [ "$status" -ne 124 ] && [ "$status" -ne 130 ]; then rm -f "$output"; echo "Live logcat failed with exit code $status." >&2; return "$status"; fi
          echo "Live logcat saved after up to ${seconds}s: $output"
          ;;
        stream-logcat)
          filter="${1:-}"
          if [ -n "$filter" ] && ! valid_logcat_filter "$filter"; then
            echo "Invalid logcat filter. Use TAG:PRIORITY." >&2
            return 2
          fi
          adb_path="$(find_adb)" || return 127
          echo "Streaming logcat from $serial. Use Stop stream in ClydeVibe to end the session."
          if [ -n "$filter" ]; then
            exec "$adb_path" -s "$serial" logcat -v threadtime "$filter"
          fi
          exec "$adb_path" -s "$serial" logcat -v threadtime
          ;;
        screenshot)
          output="$directory/${stamp}_${safe_serial}${suffix}.png"
          if ! adb_call -s "$serial" exec-out screencap -p > "$output" || [ ! -s "$output" ]; then
            rm -f "$output"
            echo "Screenshot capture failed; check device authorization and screen state." >&2
            return 4
          fi
          echo "Screenshot saved: $output"
          ;;
        capture)
          log="$directory/${stamp}_${safe_serial}${suffix}.log"
          shot="$directory/${stamp}_${safe_serial}${suffix}.png"
          adb_call -s "$serial" logcat -d -t 5000 -v threadtime > "$log"
          if ! adb_call -s "$serial" exec-out screencap -p > "$shot" || [ ! -s "$shot" ]; then
            rm -f "$shot"
            echo "Logcat saved, but screenshot capture failed: $log" >&2
            return 4
          fi
          printf '%s\t%s\t%s\t%s\n' "$stamp" "$serial" "$log" "$shot" >> "$directory/history.tsv"
          echo "Device test capture saved:"
          echo "  Logcat: $log"
          echo "  Screenshot: $shot"
          ;;
      esac
      ;;
    instrument-history)
      history="$PWD/.clydevibe/device-tests/instrument-history.tsv"
      [ ! -L "$PWD/.clydevibe" ] && [ ! -L "$PWD/.clydevibe/device-tests" ] && [ ! -L "$history" ] || return 3
      if [ -f "$history" ]; then
        directory="${history%/*}"
        tab="$(printf '\t')"
        tail -n 20 "$history" | awk -F '\t' '
          NF==7 && $1 ~ /^[0-9-]+$/ && $2 ~ /^[A-Za-z0-9._:-]+$/ &&
          $3 ~ /^[A-Za-z][A-Za-z0-9_.]*\/[A-Za-z._][A-Za-z0-9._]*$/ &&
          $4 ~ /^(PASSED|FAILED|UNCONFIRMED)$/ && $5 ~ /^[0-9]+$/ &&
          $6 ~ /^[A-Za-z0-9._-]+_instrument[.]txt$/ && length($7)==64 && $7 ~ /^[a-f0-9]+$/ {
            print $1 "\t" $2 "\t" $3 "\t" $4 "\t" $5 "\tUNKNOWN\t" $6 "\t" $7
          }
          NF==8 && $1 ~ /^[0-9-]+$/ && $2 ~ /^[A-Za-z0-9._:-]+$/ &&
          $3 ~ /^[A-Za-z][A-Za-z0-9_.]*\/[A-Za-z._][A-Za-z0-9._]*$/ &&
          $4 ~ /^(PASSED|FAILED|UNCONFIRMED)$/ && $5 ~ /^[0-9]+$/ &&
          $6 ~ /^(CONFIRMED|UNAVAILABLE)$/ && $7 ~ /^[A-Za-z0-9._-]+_instrument[.]txt$/ && length($8)==64 && $8 ~ /^[a-f0-9]+$/ { print }
        ' | while IFS="$tab" read -r stamp serial component outcome count target_check name digest; do
          report="$directory/$name"
          [ ! -L "$report" ] && [ -f "$report" ] || continue
          size="$(wc -c < "$report")"
          [ "$size" -ge 1 ] && [ "$size" -le 2048 ] || continue
          actual="$(sha256sum < "$report")"; actual="${actual%% *}"
          [ "$actual" = "$digest" ] || continue
          adb_exit="$(sed -n 's/^ADB exit: \([0-9][0-9]*\)$/\1/p' "$report")"
          case "$adb_exit" in ''|*[!0-9]*) continue ;; esac
          format="$(sed -n '1s/^Format: \(CV_INSTRUMENT_[12]\)$/\1/p' "$report")"
          if [ "$format" = CV_INSTRUMENT_1 ] && [ "$target_check" = UNKNOWN ]; then
            expected="$(printf 'Format: CV_INSTRUMENT_1\nTimestamp: %s\nSerial: %s\nComponent: %s\nOutcome: %s\nReported tests: %s\nADB exit: %s\n' "$stamp" "$serial" "$component" "$outcome" "$count" "$adb_exit" | sha256sum)"
          elif [ "$format" = CV_INSTRUMENT_2 ]; then
            report_target="$(sed -n 's/^Target check: \(CONFIRMED\|UNAVAILABLE\)$/\1/p' "$report")"
            [ "$report_target" = "$target_check" ] || continue
            expected="$(printf 'Format: CV_INSTRUMENT_2\nTimestamp: %s\nSerial: %s\nComponent: %s\nOutcome: %s\nReported tests: %s\nADB exit: %s\nTarget check: %s\n' "$stamp" "$serial" "$component" "$outcome" "$count" "$adb_exit" "$target_check" | sha256sum)"
          else
            continue
          fi
          [ "${expected%% *}" = "$digest" ] || continue
          printf '%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\n' "$stamp" "$serial" "$component" "$outcome" "$count" "$name" "$digest" "$target_check"
        done
      else echo "No instrumentation reports for this project."; fi
      ;;
    history)
      history="$PWD/.clydevibe/device-tests/history.tsv"
      if [ -f "$history" ]; then tail -n 20 "$history"; else echo "No device test captures for this project."; fi
      ;;
    help|-h|--help) usage ;;
    *) echo "Unknown device action: $action" >&2; usage >&2; return 2 ;;
  esac
}

case "${1:-help}" in
  doctor) doctor ;;
  preflight) shift; preflight_project "$@" ;;
  install) install_toolchain ;;
  build) shift; build_project "${1:-.}" ;;
  bundle) shift; bundle_project "${1:-.}" ;;
  signing-key) shift; generate_signing_key "$@" ;;
  verify-apk) shift; verify_apk "$@" ;;
  remote-build) shift; remote_build "${1:-}" ;;
  device) shift; device_bridge "$@" ;;
  help|-h|--help) usage ;;
  *) usage >&2; exit 2 ;;
esac

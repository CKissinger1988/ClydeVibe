#!/bin/sh
# Ubuntu developer toolchain packs. Select the profiles required by each workspace.
set -e
usage() { echo "clydevibe-tools doctor | list | check PROFILE | install core|lazygit|web|python|native|go|rust|java|database|mcp|llama|cloud|remote|all | update"; }
pkg() { clydevibe-pkg install "$@"; }
install_lazygit() (
  command -v lazygit >/dev/null 2>&1 && return 0
  case "$(uname -m)" in
    aarch64|arm64) arch=arm64 ;;
    x86_64|amd64) arch=x86_64 ;;
    *) echo "No lazygit release for $(uname -m)." >&2; return 1 ;;
  esac
  tmp="$(mktemp -d)"
  trap 'rm -rf "$tmp"' EXIT
  curl -fsSL https://github.com/jesseduffield/lazygit/releases/latest/download/checksums.txt -o "$tmp/checksums.txt"
  line="$(grep "  lazygit_.*_linux_${arch}.tar.gz$" "$tmp/checksums.txt" | head -n 1)"
  [ -n "$line" ] || { echo "No lazygit archive for Linux ${arch}." >&2; return 1; }
  expected="${line%% *}"
  archive="${line##* }"
  version="${archive#lazygit_}"
  version="${version%%_*}"
  curl -fsSL "https://github.com/jesseduffield/lazygit/releases/download/v${version}/${archive}" -o "$tmp/$archive"
  printf '%s  %s\n' "$expected" "$tmp/$archive" | sha256sum -c -
  tar -xzf "$tmp/$archive" -C "$tmp" lazygit
  install -m 755 "$tmp/lazygit" /usr/local/bin/lazygit
)
check_profile() {
  if [ "$1" = all ]; then
    failed=0
    for p in core web python native go rust java database mcp cloud remote; do
      if (check_profile "$p"); then :; else failed=1; fi
    done
    [ "$failed" -eq 0 ]
    return
  fi
  case "$1" in
    core) tools="git git-lfs ssh gh micro nvim tmux fzf fdfind rg jq yq batcat tree htop lazygit" ;;
    lazygit) tools="lazygit" ;;
    web) tools="node npm pnpm tsc vite" ;;
    python) tools="python3 pip3";;
    native) tools="gcc g++ clang cmake ninja make pkg-config gdb" ;;
    go) tools="go" ;;
    rust) tools="rustc cargo" ;;
    java) tools="java javac gradle mvn" ;;
    database) tools="sqlite3 psql mariadb redis-cli" ;;
    mcp) tools="python3 node" ;;
    llama) tools="gcc g++ cmake ninja git llama-server llama-cli" ;;
    cloud) tools="rclone" ;;
    remote) tools="ssh ssh-keygen rsync" ;;
    *) usage >&2; return 2 ;;
  esac
  printf 'Command presence for %s (versions and package health unverified):\n' "$1"
  missing=0
  for tool in $tools; do
    if command -v "$tool" >/dev/null 2>&1; then printf '[present] %s\n' "$tool"
    else printf '[missing] %s\n' "$tool"; missing=1; fi
  done
  case "$1" in
    python|mcp)
      if [ "$1" = python ]; then managed=/opt/clydevibe/python/bin/uv
      else managed=/opt/clydevibe/mcp/bin/mcp; fi
      if [ -x "$managed" ]; then printf '[present] managed %s\n' "${managed##*/}"
      else printf '[missing] managed %s\n' "${managed##*/}"; missing=1; fi
      if [ "$1" = mcp ]; then
        if [ -x /opt/clydevibe/mcp/bin/uv ]; then printf '[present] managed uv\n'
        else printf '[missing] managed uv\n'; missing=1; fi
      fi ;;
  esac
  [ "$missing" -eq 0 ]
}
install_profile() {
  case "$1" in
    core) pkg git git-lfs openssh-client gh micro neovim tmux fzf fd-find ripgrep jq yq bat tree htop; install_lazygit ;;
    web) pkg nodejs; npm install -g --no-audit --no-fund pnpm typescript vite ;;
    python) pkg python3 python3-venv python3-pip; python3 -m venv /opt/clydevibe/python; /opt/clydevibe/python/bin/pip install --upgrade pip uv ;;
    native) pkg build-essential clang cmake ninja-build make pkg-config gdb ;;
    go) pkg golang-go ;;
    rust) pkg rustc cargo ;;
    java) pkg openjdk-21-jdk gradle maven ;;
    database) pkg sqlite3 postgresql-client mariadb-client redis-tools ;;
    mcp) pkg python3 python3-venv nodejs; python3 -m venv /opt/clydevibe/mcp; /opt/clydevibe/mcp/bin/pip install --upgrade pip uv mcp; mkdir -p /root/.config/opencode /root/.agents/skills ;;
    llama)
      pkg build-essential cmake ninja-build git libopenblas-dev
      mkdir -p /opt/clydevibe/src
      if [ ! -d /opt/clydevibe/src/llama.cpp ]; then git clone --depth 1 https://github.com/ggml-org/llama.cpp /opt/clydevibe/src/llama.cpp; else git -C /opt/clydevibe/src/llama.cpp pull --ff-only; fi
      cmake -S /opt/clydevibe/src/llama.cpp -B /opt/clydevibe/src/llama.cpp/build -DCMAKE_BUILD_TYPE=Release -DGGML_NATIVE=OFF -DGGML_OPENMP=ON -DLLAMA_BUILD_SERVER=ON -DLLAMA_BUILD_TESTS=OFF
      cmake --build /opt/clydevibe/src/llama.cpp/build --config Release -j2
      install -Dm755 /opt/clydevibe/src/llama.cpp/build/bin/llama-server /usr/local/bin/llama-server
      install -Dm755 /opt/clydevibe/src/llama.cpp/build/bin/llama-cli /usr/local/bin/llama-cli
      ;;
    cloud) pkg rclone ;;
    remote) pkg openssh-client rsync; command -v ssh >/dev/null; command -v ssh-keygen >/dev/null; command -v rsync >/dev/null ;;
    all) for p in core web python native go rust java database mcp cloud remote; do install_profile "$p"; done ;;
    *) echo "Unknown profile: $1" >&2; usage; exit 2 ;;
  esac
}
cmd="${1:-help}"
case "$cmd" in
  doctor)
    echo "ClydeVibe Ubuntu environment"
    printf "Architecture: %s\n" "$(uname -m)"
    if [ -r /etc/apt/apt.conf.d/99-clydevibe-proot ]; then
      echo "[ok] PRoot APT compatibility configuration"
    else
      echo "[warn] PRoot APT compatibility configuration is missing"
    fi
    if command -v df >/dev/null 2>&1; then
      df -h / | awk 'NR == 2 { printf "Root filesystem: %s available of %s\n", $4, $2 }'
    fi
    missing=0
    for tool in bash apt-get curl git; do
      if command -v "$tool" >/dev/null 2>&1; then printf "[ok] %s\n" "$tool"
      else printf "[missing] %s\n" "$tool"; missing=1; fi
    done
    for tool in gh node npm python3 clang cmake go rustc cargo java sqlite3 opencode codex claude grok freebuff adb ssh ssh-keygen rsync; do
      if command -v "$tool" >/dev/null 2>&1; then printf "[installed] %s\n" "$tool"
      else printf "[not installed] %s\n" "$tool"; fi
    done
    [ "$missing" -eq 0 ] || exit 1
    ;;
  list)
    echo "Installed developer commands:"
    for tool in git gh lazygit node npm python3 gcc clang cmake go rustc cargo java gradle sqlite3 uv rclone llama-server opencode codex claude grok freebuff adb ssh ssh-keygen ssh-agent ssh-add rsync; do
      if command -v "$tool" >/dev/null 2>&1; then printf "  [x] %s\n" "$tool"; else printf "  [ ] %s\n" "$tool"; fi
    done
    echo "Toolchain profiles: core web python native go rust java database mcp llama cloud remote"
    ;;
  check) [ "$#" -eq 2 ] || { usage; exit 2; }; check_profile "$2" ;;
  install) [ "$#" -eq 2 ] || { usage; exit 2; }; if [ "$2" = lazygit ]; then install_lazygit; else install_profile "$2"; fi ;;
  update) clydevibe-update ;;
  help|-h|--help) usage ;;
  *) usage; exit 2 ;;
esac

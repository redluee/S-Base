#!/usr/bin/env bash
set -euo pipefail

usage() {
  cat <<'USAGE'
Usage: ./install.sh [--skip-search] [--enable] [--start]
  --skip-search  do not download the search model
  --enable       enable the service at login/boot
  --start        (re)start the service after installing
USAGE
}

skip_search=() enable=0 start=0
for arg in "$@"; do
  case "$arg" in
    --skip-search) skip_search=(--skip-search) ;;
    --enable) enable=1 ;;
    --start) start=1 ;;
    -h | --help) usage; exit 0 ;;
    *) usage >&2; exit 2 ;;
  esac
done

dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
repo="$(dirname "$dir")"
unit_dir="${XDG_CONFIG_HOME:-$HOME/.config}/systemd/user"
unit="sbase-photos-worker.service"
python="${PYTHON:-python3}"

"$python" -c 'import sys; sys.exit(0 if sys.version_info >= (3, 11) else 1)' || {
  echo "Python 3.11 or newer is required (set PYTHON=/path/to/python3)." >&2
  exit 1
}

[ -x "$dir/.venv/bin/python" ] || "$python" -m venv "$dir/.venv"
"$dir/.venv/bin/python" -m pip install --quiet --disable-pip-version-check --only-binary=:all: -r "$dir/requirements.txt"

if [ -f "$repo/.env" ]; then
  while IFS='=' read -r key value; do
    value="${value%\"}"; value="${value#\"}"
    export "$key=$value"
  done < <(grep -E '^PHOTOS_(SEARCH_MODEL|MODELS_DIR)=' "$repo/.env" || true)
fi

setup_ok=1
(cd "$dir" && .venv/bin/python -m photos_worker setup "${skip_search[@]}") || setup_ok=0

mkdir -p "$unit_dir"
cat > "$unit_dir/$unit" <<UNIT
[Unit]
Description=S-Base photos worker
After=network.target

[Service]
WorkingDirectory=$dir
EnvironmentFile=$repo/.env
Environment=OMP_NUM_THREADS=2
ExecStart="$dir/.venv/bin/python" -m photos_worker run
Nice=19
IOSchedulingClass=idle
CPUWeight=20
MemoryMax=4G
Restart=always
RestartSec=10
TimeoutStopSec=90
KillMode=mixed

[Install]
WantedBy=default.target
UNIT

if command -v systemctl >/dev/null && systemctl --user daemon-reload 2>/dev/null; then
  if [ "$enable" = 1 ]; then systemctl --user enable "$unit"; fi
  if [ "$start" = 1 ]; then systemctl --user restart "$unit"; fi
else
  echo "systemd user session not available; unit written to $unit_dir/$unit" >&2
fi

echo
echo "Installed $unit_dir/$unit"
[ "$setup_ok" = 1 ] || echo "WARNING: model download failed. Run again: (cd $dir && .venv/bin/python -m photos_worker setup)"
if ! command -v ffmpeg >/dev/null || [[ "$(ffmpeg -hide_banner -encoders 2>/dev/null)" != *" libx264 "* ]]; then
  echo "WARNING: full ffmpeg missing. Enable RPM Fusion, then: sudo dnf swap ffmpeg-free ffmpeg --allowerasing && sudo dnf install intel-media-driver"
fi
echo "Next steps:"
echo "  1. Put PHOTOS_WORKER_TOKEN=<long random value> in $repo/.env (the backend reads the same file)."
echo "  2. systemctl --user enable --now $unit"
echo "  3. loginctl enable-linger ${USER:-$(id -un)}   (keeps it running while logged out)"
echo "  4. journalctl --user -u $unit -f"
exit $((setup_ok ? 0 : 1))

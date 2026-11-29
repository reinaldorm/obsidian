#!/usr/bin/env bash
# Launches the dev client on a virtual display, opens a screen via DevHooks and saves a screenshot.
# Usage: scripts/ui-screenshot.sh <output.png> [down-presses] [WIDTHxHEIGHT] [gui-scale, 0 = auto]
# Linux only (needs xvfb-run and ImageMagick's `import`). Intended for Claude Code / CI-style UI review.
set -euo pipefail
OUT="$(realpath -m "$1")"; DOWN="${2:-0}"; SIZE="${3:-1280x720}"; SCALE="${4:-0}"
cd "$(dirname "$0")/.."
mkdir -p run && touch run/options.txt
for kv in onboardAccessibility:false fullscreen:true "guiScale:$SCALE"; do
  k="${kv%%:*}"; grep -q "^$k:" run/options.txt && sed -i "s/^$k:.*/$kv/" run/options.txt || echo "$kv" >> run/options.txt
done
LOG="$(mktemp)"
export OBSIDIAN_DEV_SCREEN=replays OBSIDIAN_DEV_DOWN="$DOWN"
xvfb-run -a -s "-screen 0 ${SIZE}x24" bash -c '
  ./gradlew --no-daemon -q runClient > "$0" 2>&1 &
  PID=$!
  for i in $(seq 1 180); do
    grep -q "Dev hook: replay browser opened" "$0" 2>/dev/null && break; sleep 1
  done
  sleep 6
  xdotool mousemove 2 2 2>/dev/null || true; sleep 1
  import -window root "$1"
  kill $PID 2>/dev/null; pkill -f KnotClient 2>/dev/null || true
  wait $PID 2>/dev/null || true
' "$LOG" "$OUT"
grep -E "ERROR|Exception" "$LOG" | grep -vE "yggdrasil|sessionserver|minecraftservices|SoundSystem|realms|Realms" | head -20 || true
echo "Saved $OUT"

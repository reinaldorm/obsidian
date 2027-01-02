#!/usr/bin/env bash
# Launches the dev client on a virtual display, opens a screen via DevHooks and saves a screenshot.
# Usage: scripts/ui-screenshot.sh <output.png> [down-presses] [WIDTHxHEIGHT] [gui-scale, 0 = auto]
# Set SCREEN=editor to screenshot the Flashback editor (records a test replay on first run; slow).
# Editor extras: TRACKS=n adds test tracks, TAB=curve opens the Curve Editor, TAB=graph shows the Graph Editor (test camera track, all selected), TAB=timeline selects the Timeline tab, XDO="..." runs extra
# xdotool steps before the shot (KEEP_MOUSE=1 leaves the mouse there, for tooltips and popups); CURVE_TEST=1 / CHANNEL_TEST=1 / PARENT_TEST=1 run the custom-curve / separate-channel / null-parenting runtime self-tests (see the log), PARENT_VIEW=1 looks at the test null with the camera path on (e.g. XDO="mousemove 1595 740 mousedown 1 mousemove 1595 820 mouseup 1").
# Linux only (needs xvfb-run and ImageMagick's `import`). Intended for Claude Code / CI-style UI review.
set -euo pipefail
OUT="$(realpath -m "$1")"; DOWN="${2:-0}"; SIZE="${3:-1280x720}"; SCALE="${4:-0}"
cd "$(dirname "$0")/.."
mkdir -p run && touch run/options.txt
for kv in onboardAccessibility:false fullscreen:true "guiScale:$SCALE"; do
  k="${kv%%:*}"; grep -q "^$k:" run/options.txt && sed -i "s/^$k:.*/$kv/" run/options.txt || echo "$kv" >> run/options.txt
done
LOG="$(mktemp)"
if [ "${SCREEN:-replays}" = editor ] && [ ! -f run/flashback/replays/obsidian-dev.zip ]; then
  echo "Recording test replay (first run only)..."
  OBSIDIAN_DEV_SCREEN=editor timeout 600 xvfb-run -a -s "-screen 0 ${SIZE}x24" ./gradlew --no-daemon -q runClient > "$LOG" 2>&1 || true
fi
export OBSIDIAN_DEV_SCREEN="${SCREEN:-replays}" OBSIDIAN_DEV_DOWN="$DOWN" OBSIDIAN_DEV_TRACKS="${TRACKS:-0}" OBSIDIAN_DEV_TAB="${TAB:-}" XDO="${XDO:-}" OBSIDIAN_DEV_CURVE_TEST="${CURVE_TEST:-0}" OBSIDIAN_DEV_CHANNEL_TEST="${CHANNEL_TEST:-0}" OBSIDIAN_DEV_PARENT_TEST="${PARENT_TEST:-0}" OBSIDIAN_DEV_PARENT_VIEW="${PARENT_VIEW:-0}"
if [ "$OBSIDIAN_DEV_SCREEN" = editor ]; then READY="Dev hook: editor opened"; WAIT=900; SETTLE=10; else READY="Dev hook: replay browser opened"; WAIT=180; SETTLE=6; fi
export READY WAIT SETTLE KEEP_MOUSE="${KEEP_MOUSE:-}"
xvfb-run -a -s "-screen 0 ${SIZE}x24" bash -c '
  ./gradlew --no-daemon -q runClient > "$0" 2>&1 &
  PID=$!
  for i in $(seq 1 "$WAIT"); do
    grep -q "$READY" "$0" 2>/dev/null && break; sleep 1
  done
  sleep "$SETTLE"
  if [ -n "$XDO" ]; then xdotool $XDO 2>/dev/null || true; sleep 1; fi
  [ -n "${KEEP_MOUSE:-}" ] || { xdotool mousemove 2 2 2>/dev/null || true; }; sleep 1
  import -window root "$1"
  kill $PID 2>/dev/null; pkill -f "[K]notClient" 2>/dev/null || true
  wait $PID 2>/dev/null || true
' "$LOG" "$OUT"
grep -E "ERROR|Exception" "$LOG" | grep -vE "yggdrasil|sessionserver|minecraftservices|SoundSystem|realms|Realms" | head -20 || true
echo "Saved $OUT"

# Manual in-game test checklist

Claude Code can build and unit-test, but cannot play the game. Run these with `./gradlew runClient` before merging a PR. Each feature PR adds its own section.

## Baseline (every PR)

- [ ] Game launches to the title screen without errors.
- [ ] Log contains `Obsidian loaded` and `Hooked into Flashback client init`.
- [ ] Record a short clip, open it in Flashback's editor, scrub the timeline.
- [ ] Export a few seconds of video; file plays.
- [ ] No new warnings/errors from `obsidian` in `run/logs/latest.log`.

# Changelog

All notable changes are listed here. Versions follow [Semantic Versioning](https://semver.org/).

## [Unreleased]

### Added
- Project scaffold: Fabric 1.21.1 build against Flashback 0.39.9, smoke-test mixin into Flashback's client init, JUnit 5 tests, GitHub Actions build.
- Redesigned replay browser replacing Flashback's "Select Replay" screen: Obsidian purple/dark theme, thumbnails, details panel, live search, sort by date/name/world/length/size, keyboard navigation, folders, clear empty and incompatible-version states.
- Bundled Space Grotesk font (SIL Open Font License) for Obsidian UI, rasterized per GUI scale.
- `scripts/ui-screenshot.sh` to screenshot UI from a headless dev client (Linux).

### Fixed
- `runClient` crashed on startup (`ClassNotFoundException: BobbyConfig`): Loom dropped Flashback's bundled libraries (mixinconstraints, mixinsquared, lattice) from the dev client. They are now extracted from the Flashback jar and added to the dev runtime only.

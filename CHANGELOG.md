# Changelog

All notable changes are listed here. Versions follow [Semantic Versioning](https://semver.org/).

## [Unreleased]

### Added
- Project scaffold: Fabric 1.21.1 build against Flashback 0.39.9, smoke-test mixin into Flashback's client init, JUnit 5 tests, GitHub Actions build.

### Fixed
- `runClient` crashed on startup (`ClassNotFoundException: BobbyConfig`): Loom dropped Flashback's bundled libraries (mixinconstraints, mixinsquared, lattice) from the dev client. They are now extracted from the Flashback jar and added to the dev runtime only.

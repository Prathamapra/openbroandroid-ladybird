# Changelog

## [1.0.7] - 2027-01-01

- refactor!: drop desktop and focus exclusively on Android platform (55af938)
- feat(ci): add CI/CD workflows, version control action, and project setup (9b2e9bc)
- Initial commit (42041d2)

## [1.0.6] - 2027-01-01

- Maintenance and release update

## [1.0.5] - 2027-01-01

- refactor: Rename openbro directory to openbro-assets in release workflow (45e67ff)

## [1.0.4] - 2027-01-01

- feat(ui): add new home page layout and sidebar chrome (3a5c272)

## [1.0.3] - 2027-01-01

- feat(preview): add local preview server and configuration (44dfb99)
- feat(ci/android/linux): add uBlock Origin extension bundle, AppImage, and .deb packaging (a061c39)

## [1.0.2] - 2027-01-01

- fix(desktop): bump package version to 1.0.1 (79f5ba6)
- feat(desktop): add openbro-desktop workspace member and CI support (9bd303f)

## [1.0.1] - 2027-01-01

- ci: set GH_REPO environment variable in release workflow (7876d91)
- build(ci): use long form cargo-ndk platform flag (aa44460)
- build(ci): replace setup-android action with manual SDK setup (90fe293)
- fix(android): update GeckoRuntimeSettings privacy control method (781cfbd)
- chore(release): enhance release workflow and versioning automation (92adccc)
- Update build.gradle.kts (800036f)
- Create gradle.properties (485e81f)
- Update settings.gradle.kts (46edd66)
- Update release.yml (35b095d)
- Update release.yml (4a1db07)
- Update Cargo.toml (aec32ec)
- Update release.yml (ff3fd90)
- Update release.yml (02a2b85)
- Create release.yml (876c630)
- Create .gitignore (10c7c4d)
- Add files via upload (8680680)

## [1.0.0] - 2026-12-31

### Added
- Unified **openbro** cross-platform repository (Windows, Linux, Android).
- Replaced OS native WebKit/WebView2/WKWebView with **Mozilla Gecko** (`libxul` on desktop, **GeckoView** on Android).
- Shared `crates/openbro-core` Rust library compiled for desktop and Android JNI (`cargo-ndk`).
- Interactive **openbro** logo on desktop and Android (`OpenBroLogoView`).
- GitHub Actions CI (`.github/workflows/ci.yml`) and multi-platform versioned Releases (`.github/workflows/release.yml`).
- `scripts/release.sh` and `VERSIONING.md` for semantic version tags.

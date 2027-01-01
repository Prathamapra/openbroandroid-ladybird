<p align="center">
  <img src="assets/openbro-logo.png" alt="openbro logo" width="120" />
</p>

# openbro

A minimalist, privacy-first, cross-platform web browser built in **Rust** on **Mozilla Gecko** (`libxul` on desktop, **GeckoView** on Android), modeled on [Hansolox80/gunwale](https://github.com/Hansolox80/gunwale) while replacing OS native WebKit with Gecko.

> **No web preview files:** This repository contains only the native desktop, Android, shared Rust core, and GitHub Actions release pipeline.

## Downloads (Any Version)

Visit the **Releases** tab to download the latest or any previous version:

| Platform | Engine | Artifacts |
|---|---|---|
| **Windows (x64)** | Mozilla Gecko (`libxul` + WebRender) | `openbro-<ver>-windows-x64-portable.zip` |
| **Linux (x86_64)** | Mozilla Gecko (`libxul` + WebRender) | `openbro-<ver>-linux-x86_64.tar.gz` |
| **Android (arm64 / arm / x86_64)** | Mozilla GeckoView + Rust JNI core | `openbro-<ver>-android.apk`, `.aab` |
| **All** | Checksums | `SHA256SUMS.txt` |

## Repository Layout

```
.github/workflows/   CI checks & versioned Windows / Linux / Android releases
android/             Kotlin + Mozilla GeckoView Android app + interactive logo
assets/              openbro logo PNG + interactive JS widget
crates/openbro-core/ Shared Rust adblock, tracking-param stripper & JNI bridge
src/platform/gecko/  Rust Gecko (libxul) backend replacing WebKit/WebView2
scripts/release.sh   SemVer release tagger
VERSIONING.md        How to cut & download any version
```

## Quick Start

### Desktop (Linux / Windows)
```sh
export GECKO_SDK_DIR=/path/to/gecko-sdk
cargo build --release --features engine-gecko
```

### Android (GeckoView + Rust Core)
```sh
cargo ndk -t arm64-v8a -p 24 -o android/app/src/main/jniLibs build -p openbro-core --release
cd android && gradle assembleRelease
```

### Publishing a Versioned Release
```sh
./scripts/release.sh 1.0.0
git push origin main --tags
```

## License

MIT — see [LICENSE](LICENSE).

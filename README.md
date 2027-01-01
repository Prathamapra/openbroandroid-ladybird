# openbro (Android)

Minimalist, privacy-first Android browser repository.

## Repository Layout

```
.github/workflows/   Android CI, release (APK/AAB), and upstream Ladybird workflows
android/             GeckoView Android app + Rust JNI core + uBlock Origin
android-ladybird/    Standalone upstream LadybirdBrowser/ladybird Android port scaffold
crates/openbro-core/ Shared Rust tracker-host blocker & tracking-param stripper (JNI)
docs/                Android Ladybird port notes
scripts/release.sh   Android SemVer release tagger
VERSIONING.md        How to cut & download releases
```

## GitHub Actions

- **CI (Android)** (`.github/workflows/ci.yml`): verifies version sync, tests `openbro-core`, and builds the GeckoView debug APK.
- **Release (Android)** (`.github/workflows/release.yml`): builds and publishes `openbro-<ver>-android.apk`, `.aab`, and `SHA256SUMS.txt`.
- **Android Ladybird Port (Upstream)** (`.github/workflows/ladybird-android.yml`): builds the `android-ladybird/` multi-process shell APK and optionally cross-compiles official upstream `LadybirdBrowser/ladybird` for `arm64-v8a`.

See [docs/LADYBIRD_ANDROID_PORT.md](docs/LADYBIRD_ANDROID_PORT.md) for the upstream Ladybird Android build details.

## License

MIT — see [LICENSE](LICENSE).

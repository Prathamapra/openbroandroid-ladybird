# Versioning & Multi-Platform Releases

**openbro** uses **Semantic Versioning** (`MAJOR.MINOR.PATCH`, plus optional pre-release tags like `1.1.0-beta.1`, `1.1.0-alpha.1`, `1.1.0-rc.1`).

Versions stay synchronized across:
- `Cargo.toml` (root workspace)
- `crates/openbro-core/Cargo.toml` (shared Rust privacy core)
- `crates/openbro-desktop/Cargo.toml` (standalone Linux & Windows browser binary)
- `android/app/build.gradle.kts` (`versionName` and auto-incremented `versionCode`)

## Installing Release Artifacts

### Linux (x86_64)
- **AppImage (recommended, portable):**
  ```sh
  chmod +x openbro-*-x86_64.AppImage
  ./openbro-*-x86_64.AppImage
  ```
- **Debian / Ubuntu (`.deb`):**
  ```sh
  sudo apt install ./openbro_*_amd64.deb
  openbro
  ```
- **Portable archive:** `openbro-<version>-linux-x86_64.tar.gz`

### Windows (x64)
- **Installer (recommended):** run **`openbro-<version>-windows-x64-setup.exe`** (adds Start Menu & optional Desktop shortcut + uninstaller; uses Edge WebView2 built into Windows 10/11).
- **Portable zip:** unzip `openbro-<version>-windows-x64-portable.zip` and run `openbro.exe`.

### Android (arm64-v8a / armeabi-v7a / x86_64)
- Install **`openbro-<version>-android.apk`** (or upload `.aab`).
- Features BareBrowser-inspired AMOLED bottom toolbar, multi-tab switcher with swipe-to-switch tabs, and **built-in uBlock Origin** bundled inside the app with an ON/OFF switch.

## Publishing a Release

- **GitHub Actions:** **Actions → Release (Windows, Linux, Android) → Run workflow** (choose `patch`, `minor`, `major`, `prerelease`, or `custom`).
- **Local CLI:** `./scripts/release.sh patch && git push origin main --tags`.

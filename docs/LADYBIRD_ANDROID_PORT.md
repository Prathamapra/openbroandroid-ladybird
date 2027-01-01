# Upstream Ladybird Android Port (`android-ladybird/`)

This module is a standalone Android port scaffold targeting **only official upstream** [`LadybirdBrowser/ladybird`](https://github.com/LadybirdBrowser/ladybird.git) — with **no GeckoView, no Chromium WebView, and no third-party Android ports**.

Your existing working GeckoView app under `android/` is left untouched.

## Architecture

| Upstream Ladybird Component | Android Mapping in `android-ladybird/` |
|---|---|
| `WebContent` helper binary | `service/WebContentService.kt` (`:webcontent`, `isolatedProcess=true`) |
| `RequestServer` helper binary | `service/RequestServerService.kt` (`:requestserver`) |
| `ImageDecoder` helper binary | `service/ImageDecoderService.kt` (`:imagedecoder`, `isolatedProcess=true`) |
| `AF_UNIX` child IPC sockets | `LadybirdEngineHost.kt` creates `Os.socketpair()` and transfers `ParcelFileDescriptor` over Binder `Messenger` |
| Desktop Qt / AppKit / D3D surface | `LadybirdSurfaceView.kt` (`SurfaceView` + `ANativeWindow` RGBA8888 sink in `ladybird_android_bridge.cpp`) |
| `/etc/ssl/certs`, `/usr/share/fonts`, `fontconfig` | `AndroidEnvironmentBootstrap.kt` + `android_platform_shims.cpp` (exports `AndroidCAStore` PEM bundle + `/system/fonts`) |
| Tracking-param / host blocker | `OpenBroCoreBridge.kt` (optional `libopenbro_core.so` with Kotlin fallback) |

## Building

### Option 1: GitHub Actions (Recommended)
Run **Actions → Android Ladybird Port (Upstream)**:
- Default run (`build_upstream_engine: false`): builds the fast `arm64-v8a` Android shell APK verifying Kotlin UI, `AndroidManifest.xml`, multi-process `Service` IPC, and `libopenbro_ladybird.so`.
- Full upstream run (`build_upstream_engine: true`): clones official `https://github.com/LadybirdBrowser/ladybird.git` at `ladybird_ref`, sets up NDK r27 + vcpkg Android triplet (`cmake/vcpkg-triplets/arm64-android-ladybird.cmake`), runs the `arm64-v8a` build, and uploads `gradle-upstream.log` (even on failure) so upstream compile issues can be patched iteratively.

### Option 2: Local Android Studio / CLI
```bash
# Shell + IPC bridge only
./android-ladybird/scripts/build-android.sh

# Clone official upstream Ladybird and attempt full arm64-v8a build
ENABLE_LADYBIRD_ENGINE=true ./android-ladybird/scripts/build-android.sh
```

## Remaining Upstream Integration Work
Because upstream `LadybirdBrowser/ladybird` evolves daily and does not yet ship an official Android target:
1. Pin a specific upstream commit (`LADYBIRD_REF`) and verify the exact CMake target names in `android-ladybird/app/src/main/cpp/CMakeLists.txt`.
2. Patch any desktop-only C++ / vcpkg port errors reported in `build-logs/gradle-upstream.log`.
3. Wire `nativeRunHelperService()` to the pinned commit's `WebContent`, `RequestServer`, and `ImageDecoder` entry functions passing `ipc_fd`.
4. Wire `nativeLoadUrl()` / pointer / scroll / IME events to `LibWebView::ViewImplementation`, and blit `LibGfx`/Skia backing store pixels into `ANativeWindow` (then upgrade to `AHardwareBuffer`/GLES).
5. Add `AAudio` and `MediaCodec` backends for `LibMedia`.

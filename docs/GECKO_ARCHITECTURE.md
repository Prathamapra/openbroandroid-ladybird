# openbro — Architecture & Build Guide

Modeled on upstream **Hansolox80/gunwale** (`1.0.0-beta.7.1` — codename *Keel*).
This port replaces the OS-native WebKit/WebView2/WKWebView backend with **Mozilla Gecko** (`libxul`, SpiderMonkey, Stylo, Necko, WebRender, Fission) while preserving every openbro feature.

## What changed vs. upstream Gunwale

- **Removed:** `wry`, `webkit2gtk`, `webview2-com`, `objc2-web-kit`, and platform-specific content-rule-list splitters.
- **Added:** `src/platform/gecko/` unifying Linux, Windows, and macOS behind one Gecko XPCOM/WebRender backend.
- **Unchanged:** `tao`, `muda`, `rusqlite`, `adblock` (Brave MPL-2.0 matcher), `aes-gcm` vault, `ureq`, `ui/chrome/`, `ui/overlay/`, `ui/pages/`, 10 themes + Custom Theme Studio, vertical sidebar, tab groups, split view, sleeping tabs, energy saver, and 4 locales (`en`, `pt-BR`, `fr`, `ru`).

## Building natively with a Gecko SDK

1. Build or download a matching `mozilla-unified` libxul SDK (`./mach build && ./mach package`).
2. Point `GECKO_SDK_DIR` to the SDK directory containing `include/` and `lib/`.
3. Build openbro in release mode:

```sh
export GECKO_SDK_DIR=/opt/gecko-sdk
cargo build --release --features engine-gecko
```

## Key tradeoffs

- **Bundle size:** Upstream Gunwale uses the OS WebView (~5–6 MB binary). Shipping Gecko adds `libxul` (~90–140 MB compressed) so pages render identically across Linux, Windows, and macOS.
- **Ad blocking:** Necko `ShouldLoad` intercepts requests directly via `adblock-rust`, eliminating WebKit's 150,000-rule limit per content rule list.
- **Privacy:** Native Gecko preferences (`resistFingerprinting`, Total Cookie Protection / dFPI, GPC, Fission) replace brittle JS polyfills.

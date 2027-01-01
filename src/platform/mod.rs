//! Platform & rendering engine abstraction for openbro.
//!
//! Instead of dispatching to three OS-native web engines (WebKitGTK, WebView2,
//! WKWebView), every target OS routes its web view surface, content blocker,
//! protocol handler, and privacy controls through the unified Mozilla Gecko
//! backend in `src/platform/gecko`.

pub mod elevation;
mod instance;
pub mod update;
pub use instance::*;

#[cfg(feature = "engine-gecko")]
pub mod gecko;
#[cfg(feature = "engine-gecko")]
pub use gecko::{
    BLOCK_COUNT_PROBE, CAN_RAISE, CONTENT_BLOCKING, CUSTOM_WINDOW_CONTROLS,
    DRAWS_WHEN_MINIMIZED, ENGINE_DATABASES, Engine, MACOS_TRAFFIC_LIGHTS_PAD,
    NATIVE_DOWNLOADS, NATIVE_PERMISSIONS, NATIVE_POPUPS, NEW_VIEW_MIXES_KEYS,
    SHOWS_BEFORE_DRAWING, VIEW_SOURCE, WebViewHost, allow_tooltip, apply_window_theme,
    close_page_menu, configure_builder, edit, engine_ended, focus_view, is_profile_busy,
    load_again, open_devtools, paste_from_menu, place_under, prepare_environment,
    raise, relate_to_chrome, release_freed_memory, set_background, set_default_background,
    set_drawn, set_page_theme, share_engine, show_context_menu, stop_loading, tab_memory_mb,
};

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct EngineSwitches {
    pub hardware_acceleration: bool,
    /// Gecko WebRender GPU compositor vs software fallback (sw-wr).
    pub webrender_software_fallback: bool,
    /// Fission per-site process isolation (matches desktop Firefox).
    pub fission_site_isolation: bool,
    /// Number of content processes allocated to normal browsing contexts.
    pub content_process_count: u32,
}

#[derive(Debug, Clone, Copy)]
pub struct EngineOptions {
    pub switches: EngineSwitches,
    pub is_chrome: bool,
    pub is_private: bool,
    pub dark_theme: bool,
    pub block_third_party_cookies: bool,
    pub block_webgl: bool,
    pub block_webgpu: bool,
    pub resist_fingerprinting: bool,
    pub webrtc_ip_protection: bool,
    pub dns_over_https_mode: u32,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct WindowThemeColors {
    pub bg: (u8, u8, u8),
    pub text: (u8, u8, u8),
    pub dark: bool,
}

pub const DARK_BACKGROUND: (u8, u8, u8, u8) = (14, 17, 22, 255);

#[derive(Debug, Clone, Copy, Default, PartialEq, Eq)]
pub struct PrivacyRequestPolicy {
    pub gpc: bool,
    pub dnt: bool,
    pub strict_referrer: bool,
    pub clipboard_permissions_guard: bool,
    pub block_beacon_ping: bool,
    pub strip_tracking_params: bool,
    pub https_only: bool,
}

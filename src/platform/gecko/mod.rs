//! Unified Mozilla Gecko engine backend for openbro.
//!
//! Architecture:
//!   tao::Window (native handle via raw-window-handle)
//!     -> GeckoRuntime (initialized once per process via XRE_InitEmbedding2)
//!       -> WebViewHost (owns shared normal GeckoSessionContext + ephemeral private contexts)
//!         -> GeckoViewHandle (chrome, overlay, and per-tab DocShells)

pub mod compositor;
pub mod content_blocker;
pub mod ffi;
pub mod prefs;
pub mod privacy;
pub mod protocol;
pub mod session;

use std::path::Path;
use std::rc::Rc;
use std::sync::OnceLock;

use tao::window::Window;
use url::Url;

use super::{EngineOptions, EngineSwitches, PrivacyRequestPolicy, WindowThemeColors};
use crate::adblock::{AdBlocker, NativeFilter, ResourceType};
use crate::loads::{LoadId, LoadSeq};

pub const NATIVE_POPUPS: bool = true;
pub const NATIVE_DOWNLOADS: bool = true;
pub const NATIVE_PERMISSIONS: bool = true;
pub const DRAWS_WHEN_MINIMIZED: bool = false;
pub const CAN_RAISE: bool = true;
pub const SHOWS_BEFORE_DRAWING: bool = false;
pub const NEW_VIEW_MIXES_KEYS: bool = false;
/// openbro's adblock-rust matcher attaches directly to Necko ShouldLoad().
pub const CONTENT_BLOCKING: bool = true;
pub const BLOCK_COUNT_PROBE: bool = true;
/// Gecko natively supports view-source: URIs.
pub const VIEW_SOURCE: bool = true;
pub const CUSTOM_WINDOW_CONTROLS: bool = true;
pub const MACOS_TRAFFIC_LIGHTS_PAD: u32 = 0;

/// On-disk databases managed by Gecko inside the openbro profile folder.
pub const ENGINE_DATABASES: &[&str] = &[
    "cookies.sqlite",
    "permissions.sqlite",
    "SiteSecurityServiceState.bin",
    "webappsstore.sqlite",
];

static RUNTIME: OnceLock<session::GeckoRuntime> = OnceLock::new();

pub struct WebViewHost {
    runtime: &'static session::GeckoRuntime,
    normal_context: session::GeckoSessionContext,
}

impl WebViewHost {
    pub fn new(profile_dir: &Path, switches: EngineSwitches) -> Result<Self, String> {
        let runtime = RUNTIME.get_or_init(|| {
            session::GeckoRuntime::bootstrap(profile_dir, switches)
                .expect("failed to initialize Mozilla Gecko libxul runtime")
        });

        let normal_context = runtime.create_context(profile_dir, false)?;
        protocol::register_openbro_scheme(runtime)?;
        Ok(Self { runtime, normal_context })
    }

    pub fn create_private_context(&self) -> Result<session::GeckoSessionContext, String> {
        self.runtime.create_ephemeral_private_context()
    }

    pub fn create_view(
        &self,
        window: &Window,
        ctx: &session::GeckoSessionContext,
        options: EngineOptions,
        initial_url: &str,
    ) -> Result<GeckoView, String> {
        prefs::apply_view_options(&self.runtime, &options);
        compositor::attach_gecko_surface(window, ctx, options, initial_url)
    }
}

pub struct GeckoView {
    pub(crate) handle: ffi::GeckoBrowserHandle,
    pub(crate) is_chrome: bool,
    pub(crate) is_private: bool,
}

impl GeckoView {
    pub fn navigate(&self, url: &str) -> Result<LoadSeq, String> {
        unsafe { ffi::openbro_gecko_load_uri(self.handle, url) }
    }

    pub fn go_back(&self) {
        unsafe { ffi::openbro_gecko_history_back(self.handle) };
    }

    pub fn go_forward(&self) {
        unsafe { ffi::openbro_gecko_history_forward(self.handle) };
    }

    pub fn reload(&self, bypass_cache: bool) {
        unsafe { ffi::openbro_gecko_reload(self.handle, bypass_cache) };
    }

    pub fn set_bounds(&self, x: i32, y: i32, width: i32, height: i32) {
        unsafe { ffi::openbro_gecko_set_bounds(self.handle, x, y, width, height) };
    }

    pub fn set_zoom(&self, factor: f64) {
        unsafe { ffi::openbro_gecko_set_zoom(self.handle, factor) };
    }

    pub fn eval_js(&self, script: &str) -> Result<(), String> {
        unsafe { ffi::openbro_gecko_eval_script(self.handle, script) }
    }

    pub fn set_muted(&self, muted: bool) {
        unsafe { ffi::openbro_gecko_set_muted(self.handle, muted) };
    }

    pub fn find_in_page(&self, query: &str, forward: bool, match_case: bool) {
        unsafe { ffi::openbro_gecko_find(self.handle, query, forward, match_case) };
    }
}

impl Drop for GeckoView {
    fn drop(&mut self) {
        unsafe { ffi::openbro_gecko_destroy_view(self.handle) };
    }
}

pub struct Engine {
    blocker: Rc<content_blocker::NeckoContentBlocker>,
    privacy_policy: PrivacyRequestPolicy,
}

impl Engine {
    pub fn new(adblocker: Rc<AdBlocker>, policy: PrivacyRequestPolicy) -> Self {
        let blocker = Rc::new(content_blocker::NeckoContentBlocker::new(adblocker, policy));
        blocker.install_global_policy();
        Self { blocker, privacy_policy: policy }
    }

    pub fn update_privacy(&mut self, policy: PrivacyRequestPolicy) {
        self.privacy_policy = policy;
        self.blocker.set_policy(policy);
    }

    pub fn apply_native_filters(&self, _filters: &[NativeFilter]) {
        // With Gecko, adblock-rust evaluates directly inside Necko ShouldLoad()
        // with zero 150,000-rule split limits (unlike WKContentRuleList on macOS/Linux).
    }
}

pub fn prepare_environment(hardware_acceleration: bool, data_dir: &Path) {
    // Disable Mozilla crash/telemetry pipelines before XRE startup.
    unsafe {
        std::env::set_var("MOZ_DISABLE_CONTENT_SANDBOX_TELEMETRY", "1");
        std::env::set_var("MOZ_WEBRENDER", if hardware_acceleration { "1" } else { "0" });
        std::env::set_var("XRE_PROFILE_PATH", data_dir);
    }
}

pub fn set_background(view: &GeckoView, background: bool, can_suspend: bool) {
    // Maps openbro's Memory Saver & Energy Saver directly to Gecko DocShell::SetIsActive.
    unsafe { ffi::openbro_gecko_set_active(view.handle, !background, can_suspend) };
}

pub fn tab_memory_mb(view: &GeckoView) -> Option<f64> {
    unsafe { ffi::openbro_gecko_rss_mb(view.handle) }
}

pub fn stop_loading(view: &GeckoView) {
    unsafe { ffi::openbro_gecko_stop(view.handle) };
}

pub fn load_again(view: &GeckoView, url: &str) -> Result<(), String> {
    view.navigate(url).map(|_| ())
}

pub fn open_devtools(view: &GeckoView) {
    unsafe { ffi::openbro_gecko_open_devtools(view.handle) };
}

pub fn release_freed_memory() {
    // Triggers jemalloc + cycle-collector shrink sweep in Gecko parent process.
    unsafe { ffi::openbro_gecko_minimize_memory() };
}

pub fn set_page_theme(view: &GeckoView, dark: bool) {
    prefs::set_preferred_color_scheme(view, dark);
}

pub fn set_default_background(view: &GeckoView, rgba: (u8, u8, u8, u8)) {
    unsafe { ffi::openbro_gecko_set_bg_color(view.handle, rgba.0, rgba.1, rgba.2, rgba.3) };
}

pub fn set_drawn(view: &GeckoView, drawn: bool) {
    unsafe { ffi::openbro_gecko_set_visible(view.handle, drawn) };
}

pub fn raise(view: &GeckoView) {
    unsafe { ffi::openbro_gecko_raise(view.handle) };
}

pub fn place_under(view: &GeckoView, above: &GeckoView) {
    unsafe { ffi::openbro_gecko_place_under(view.handle, above.handle) };
}

pub fn focus_view(view: &GeckoView) {
    unsafe { ffi::openbro_gecko_focus(view.handle) };
}

pub fn allow_tooltip(_view: &GeckoView, _allow: bool) {}
pub fn apply_window_theme(_window: &Window, _colors: WindowThemeColors) {}
pub fn configure_builder() {}
pub fn relate_to_chrome() {}
pub fn share_engine() {}
pub fn paste_from_menu(_view: &GeckoView) -> bool { false }
pub fn close_page_menu() {}
pub fn show_context_menu(_menu: &muda::Menu, _window: &Window, _x: f64, _y: f64) {}
pub fn edit(view: &GeckoView, command: &str) -> bool {
    unsafe { ffi::openbro_gecko_exec_edit_cmd(view.handle, command) }
}
pub fn is_profile_busy(lock_path: &Path) -> bool {
    lock_path.join(".parentlock").exists()
}
pub fn engine_ended() -> bool {
    RUNTIME.get().is_none()
}
pub fn should_allow_resource(_url: &Url, _res: ResourceType) -> bool {
    true
}

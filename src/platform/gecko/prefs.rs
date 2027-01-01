//! Maps openbro's config.json preferences directly to native Gecko prefs.
//!
//! Zero JS injection is required for protections supported natively by Gecko:
//!   - privacy.resistFingerprinting
//!   - privacy.globalprivacycontrol.enabled
//!   - network.cookie.cookieBehavior = 5 (Total Cookie Protection / dFPI)
//!   - gfx.webrender.all / gfx.webrender.software
//!   - fission.autostart
//!   - media.peerconnection.ice.default_address_only

use super::ffi;
use super::{EngineOptions, GeckoView};
use crate::platform::EngineSwitches;

pub fn apply_startup_switches(switches: EngineSwitches) {
    set_bool("gfx.webrender.all", switches.hardware_acceleration);
    set_bool("gfx.webrender.software", !switches.hardware_acceleration && switches.webrender_software_fallback);
    set_bool("fission.autostart", switches.fission_site_isolation);
    set_int("dom.ipc.processCount", switches.content_process_count as i32);

    // Zero Mozilla telemetry, Normandy studies, or Pocket integrations.
    set_bool("toolkit.telemetry.enabled", false);
    set_bool("toolkit.telemetry.unified", false);
    set_bool("datareporting.healthreport.uploadEnabled", false);
    set_bool("app.normandy.enabled", false);
    set_bool("extensions.pocket.enabled", false);
    set_bool("browser.discovery.enabled", false);
    set_bool("browser.safebrowsing.phishing.enabled", false);
    set_bool("browser.safebrowsing.malware.enabled", false);
}

pub fn apply_view_options(_runtime: &super::session::GeckoRuntime, opts: &EngineOptions) {
    // 5 = Total Cookie Protection (dynamic First-Party Isolation)
    set_int("network.cookie.cookieBehavior", if opts.block_third_party_cookies { 5 } else { 0 });
    set_bool("privacy.resistFingerprinting", opts.resist_fingerprinting);
    set_bool("privacy.globalprivacycontrol.enabled", true);
    set_bool("webgl.disabled", opts.block_webgl);
    set_bool("dom.webgpu.enabled", !opts.block_webgpu);
    set_bool("media.peerconnection.ice.default_address_only", opts.webrtc_ip_protection);
    set_bool("media.peerconnection.ice.no_host", opts.webrtc_ip_protection);
    set_int("network.trr.mode", opts.dns_over_https_mode as i32);
    set_bool("browser.privatebrowsing.autostart", opts.is_private);
    set_int("ui.systemUsesDarkTheme", if opts.dark_theme { 1 } else { 0 });
}

pub fn set_preferred_color_scheme(_view: &GeckoView, dark: bool) {
    set_int("layout.css.prefers-color-scheme.content-override", if dark { 0 } else { 1 });
}

fn set_bool(key: &str, value: bool) {
    unsafe { ffi::openbro_gecko_pref_set_bool(key, value) };
}

fn set_int(key: &str, value: i32) {
    unsafe { ffi::openbro_gecko_pref_set_int(key, value) };
}

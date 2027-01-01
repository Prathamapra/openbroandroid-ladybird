//! Minimal C-ABI boundary between openbro's Rust core and `gecko_shim.cpp`.

use std::ffi::{CString, c_char, c_void};

use crate::loads::LoadSeq;

pub type GeckoBrowserHandle = *mut c_void;

#[cfg(have_gecko_sdk)]
unsafe extern "C" {
    fn gg_create_view(parent_widget: *mut c_void, container_id: u32, is_private: bool, url: *const c_char) -> GeckoBrowserHandle;
    fn gg_destroy_view(view: GeckoBrowserHandle);
    fn gg_load_uri(view: GeckoBrowserHandle, url: *const c_char) -> u64;
    fn gg_history_back(view: GeckoBrowserHandle);
    fn gg_history_forward(view: GeckoBrowserHandle);
    fn gg_reload(view: GeckoBrowserHandle, bypass_cache: bool);
    fn gg_stop(view: GeckoBrowserHandle);
    fn gg_set_bounds(view: GeckoBrowserHandle, x: i32, y: i32, w: i32, h: i32);
    fn gg_set_zoom(view: GeckoBrowserHandle, factor: f64);
    fn gg_set_active(view: GeckoBrowserHandle, active: bool, can_suspend: bool);
    fn gg_set_visible(view: GeckoBrowserHandle, visible: bool);
    fn gg_set_muted(view: GeckoBrowserHandle, muted: bool);
    fn gg_set_bg_color(view: GeckoBrowserHandle, r: u8, g: u8, b: u8, a: u8);
    fn gg_find(view: GeckoBrowserHandle, query: *const c_char, forward: bool, match_case: bool);
    fn gg_eval_script(view: GeckoBrowserHandle, script: *const c_char) -> bool;
    fn gg_open_devtools(view: GeckoBrowserHandle);
    fn gg_minimize_memory();
    fn gg_rss_mb(view: GeckoBrowserHandle) -> f64;
    fn gg_pref_set_bool(key: *const c_char, val: bool);
    fn gg_pref_set_int(key: *const c_char, val: i32);
}

pub unsafe fn openbro_gecko_create_view(
    parent: *mut c_void,
    container_id: u32,
    is_private: bool,
    url: &str,
) -> Result<GeckoBrowserHandle, String> {
    #[cfg(have_gecko_sdk)]
    {
        let c_url = CString::new(url).map_err(|e| e.to_string())?;
        let ptr = unsafe { gg_create_view(parent, container_id, is_private, c_url.as_ptr()) };
        if ptr.is_null() { Err("gg_create_view returned null".into()) } else { Ok(ptr) }
    }
    #[cfg(not(have_gecko_sdk))]
    {
        let _ = (parent, container_id, is_private, url);
        Ok(std::ptr::null_mut())
    }
}

pub unsafe fn openbro_gecko_destroy_view(_v: GeckoBrowserHandle) {
    #[cfg(have_gecko_sdk)]
    unsafe { gg_destroy_view(_v) };
}
pub unsafe fn openbro_gecko_load_uri(_v: GeckoBrowserHandle, url: &str) -> Result<LoadSeq, String> {
    #[cfg(have_gecko_sdk)]
    {
        let c = CString::new(url).map_err(|e| e.to_string())?;
        return Ok(LoadSeq::from_raw(unsafe { gg_load_uri(_v, c.as_ptr()) }));
    }
    #[cfg(not(have_gecko_sdk))]
    {
        let _ = url;
        Ok(LoadSeq::default())
    }
}
pub unsafe fn openbro_gecko_history_back(_v: GeckoBrowserHandle) {
    #[cfg(have_gecko_sdk)]
    unsafe { gg_history_back(_v) };
}
pub unsafe fn openbro_gecko_history_forward(_v: GeckoBrowserHandle) {
    #[cfg(have_gecko_sdk)]
    unsafe { gg_history_forward(_v) };
}
pub unsafe fn openbro_gecko_reload(_v: GeckoBrowserHandle, _bypass: bool) {
    #[cfg(have_gecko_sdk)]
    unsafe { gg_reload(_v, _bypass) };
}
pub unsafe fn openbro_gecko_stop(_v: GeckoBrowserHandle) {
    #[cfg(have_gecko_sdk)]
    unsafe { gg_stop(_v) };
}
pub unsafe fn openbro_gecko_set_bounds(_v: GeckoBrowserHandle, _x: i32, _y: i32, _w: i32, _h: i32) {
    #[cfg(have_gecko_sdk)]
    unsafe { gg_set_bounds(_v, _x, _y, _w, _h) };
}
pub unsafe fn openbro_gecko_set_zoom(_v: GeckoBrowserHandle, _f: f64) {
    #[cfg(have_gecko_sdk)]
    unsafe { gg_set_zoom(_v, _f) };
}
pub unsafe fn openbro_gecko_set_active(_v: GeckoBrowserHandle, _active: bool, _can_suspend: bool) {
    #[cfg(have_gecko_sdk)]
    unsafe { gg_set_active(_v, _active, _can_suspend) };
}
pub unsafe fn openbro_gecko_set_visible(_v: GeckoBrowserHandle, _vis: bool) {
    #[cfg(have_gecko_sdk)]
    unsafe { gg_set_visible(_v, _vis) };
}
pub unsafe fn openbro_gecko_set_muted(_v: GeckoBrowserHandle, _m: bool) {
    #[cfg(have_gecko_sdk)]
    unsafe { gg_set_muted(_v, _m) };
}
pub unsafe fn openbro_gecko_set_bg_color(_v: GeckoBrowserHandle, _r: u8, _g: u8, _b: u8, _a: u8) {
    #[cfg(have_gecko_sdk)]
    unsafe { gg_set_bg_color(_v, _r, _g, _b, _a) };
}
pub unsafe fn openbro_gecko_find(_v: GeckoBrowserHandle, _q: &str, _fwd: bool, _case: bool) {
    #[cfg(have_gecko_sdk)]
    if let Ok(c) = CString::new(_q) {
        unsafe { gg_find(_v, c.as_ptr(), _fwd, _case) };
    }
}
pub unsafe fn openbro_gecko_eval_script(_v: GeckoBrowserHandle, _s: &str) -> Result<(), String> {
    #[cfg(have_gecko_sdk)]
    {
        let c = CString::new(_s).map_err(|e| e.to_string())?;
        if unsafe { gg_eval_script(_v, c.as_ptr()) } { Ok(()) } else { Err("script failed".into()) }
    }
    #[cfg(not(have_gecko_sdk))]
    {
        let _ = _s;
        Ok(())
    }
}
pub unsafe fn openbro_gecko_open_devtools(_v: GeckoBrowserHandle) {
    #[cfg(have_gecko_sdk)]
    unsafe { gg_open_devtools(_v) };
}
pub unsafe fn openbro_gecko_minimize_memory() {
    #[cfg(have_gecko_sdk)]
    unsafe { gg_minimize_memory() };
}
pub unsafe fn openbro_gecko_rss_mb(_v: GeckoBrowserHandle) -> Option<f64> {
    #[cfg(have_gecko_sdk)]
    {
        let v = unsafe { gg_rss_mb(_v) };
        if v > 0.0 { Some(v) } else { None }
    }
    #[cfg(not(have_gecko_sdk))]
    {
        None
    }
}
pub unsafe fn openbro_gecko_exec_edit_cmd(_v: GeckoBrowserHandle, _cmd: &str) -> bool {
    false
}
pub unsafe fn openbro_gecko_raise(_v: GeckoBrowserHandle) {}
pub unsafe fn openbro_gecko_place_under(_v: GeckoBrowserHandle, _above: GeckoBrowserHandle) {}
pub unsafe fn openbro_gecko_focus(_v: GeckoBrowserHandle) {}
pub unsafe fn openbro_gecko_pref_set_bool(_k: &str, _val: bool) {
    #[cfg(have_gecko_sdk)]
    if let Ok(c) = CString::new(_k) {
        unsafe { gg_pref_set_bool(c.as_ptr(), _val) };
    }
}
pub unsafe fn openbro_gecko_pref_set_int(_k: &str, _val: i32) {
    #[cfg(have_gecko_sdk)]
    if let Ok(c) = CString::new(_k) {
        unsafe { gg_pref_set_int(c.as_ptr(), _val) };
    }
}

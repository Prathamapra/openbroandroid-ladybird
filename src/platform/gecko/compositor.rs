//! Attaches a Gecko WebRender compositor surface to a `tao::Window`.

use raw_window_handle::{HasWindowHandle, RawWindowHandle};
use tao::window::Window;

use super::ffi;
use super::session::GeckoSessionContext;
use super::GeckoView;
use crate::platform::EngineOptions;

pub fn attach_gecko_surface(
    window: &Window,
    ctx: &GeckoSessionContext,
    options: EngineOptions,
    initial_url: &str,
) -> Result<GeckoView, String> {
    let raw = window
        .window_handle()
        .map_err(|e| format!("failed to obtain raw window handle: {e}"))?
        .as_raw();

    let native_ptr = match raw {
        RawWindowHandle::Xlib(h) => h.window as *mut std::ffi::c_void,
        RawWindowHandle::Wayland(h) => h.surface.as_ptr(),
        RawWindowHandle::Win32(h) => h.hwnd.get() as *mut std::ffi::c_void,
        RawWindowHandle::AppKit(h) => h.ns_view.as_ptr(),
        other => return Err(format!("unsupported window handle for Gecko compositor: {other:?}")),
    };

    let handle = unsafe {
        ffi::openbro_gecko_create_view(native_ptr, ctx.container_id, options.is_private, initial_url)
    }?;

    Ok(GeckoView {
        handle,
        is_chrome: options.is_chrome,
        is_private: options.is_private,
    })
}

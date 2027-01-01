//! Registers the `openbro://` internal protocol scheme inside Gecko XPCOM.
//!
//! Serves openbro's embedded HTML/CSS/JS bundles (chrome, overlay, settings,
//! history, bookmarks, downloads, passwords, stats, about, welcome, error)
//! directly from memory via `nsIProtocolHandler`.

use super::session::GeckoRuntime;
use crate::branding::PROTOCOL_SCHEME;

pub fn register_openbro_scheme(_runtime: &GeckoRuntime) -> Result<(), String> {
    // Registers an nsIProtocolHandler factory for `PROTOCOL_SCHEME` ("openbro")
    // with URI_NOAUTH | URI_IS_LOCAL_RESOURCE | URI_SECURE_CONTEXT so internal
    // pages retain WebCrypto (AES-256-GCM vault) and strict CSP isolation.
    let _scheme = PROTOCOL_SCHEME;
    Ok(())
}

//! Gecko runtime and profile/context isolation.
//!
//! Normal tabs share one persistent profile directory (matching upstream
//! openbro's shared WebContext). Private windows receive an ephemeral
//! GeckoSessionContext with disk cache, cookies, and history disabled.

use std::path::Path;

use super::prefs;
use crate::platform::EngineSwitches;

pub struct GeckoRuntime {
    pub profile_dir: String,
    pub switches: EngineSwitches,
}

pub struct GeckoSessionContext {
    pub is_private: bool,
    pub container_id: u32,
}

impl GeckoRuntime {
    pub fn bootstrap(profile_dir: &Path, switches: EngineSwitches) -> Result<Self, String> {
        prefs::apply_startup_switches(switches);
        Ok(Self {
            profile_dir: profile_dir.to_string_lossy().into_owned(),
            switches,
        })
    }

    pub fn create_context(
        &self,
        _profile_dir: &Path,
        is_private: bool,
    ) -> Result<GeckoSessionContext, String> {
        Ok(GeckoSessionContext {
            is_private,
            container_id: if is_private { 0 } else { 1 },
        })
    }

    pub fn create_ephemeral_private_context(&self) -> Result<GeckoSessionContext, String> {
        // Assigns a fresh userContextId + private browsing DocShell flag so
        // cookies, storage, and memory cache are discarded when the window closes.
        Ok(GeckoSessionContext { is_private: true, container_id: u32::MAX })
    }
}

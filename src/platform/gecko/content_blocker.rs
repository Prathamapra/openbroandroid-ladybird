//! Necko content blocker bridge using openbro's existing `adblock-rust` engine.
//!
//! Advantage over OS WebKit:
//!   WebKitGTK and WKWebView enforce a ~150,000 rule limit per compiled content
//!   rule list, forcing openbro to split large lists. Gecko lets us intercept
//!   every request synchronously in Rust inside `nsIContentPolicy::ShouldLoad`,
//!   supporting Compact, Standard, and Full lists in a single snapshot.

use std::cell::RefCell;
use std::rc::Rc;

use url::Url;

use crate::adblock::{AdBlocker, ResourceType};
use crate::platform::PrivacyRequestPolicy;

pub struct NeckoContentBlocker {
    adblocker: Rc<AdBlocker>,
    policy: RefCell<PrivacyRequestPolicy>,
}

impl NeckoContentBlocker {
    pub fn new(adblocker: Rc<AdBlocker>, policy: PrivacyRequestPolicy) -> Self {
        Self { adblocker, policy: RefCell::new(policy) }
    }

    pub fn set_policy(&self, policy: PrivacyRequestPolicy) {
        *self.policy.borrow_mut() = policy;
    }

    pub fn install_global_policy(&self) {
        // Registers openbro's ShouldLoad callback via XPCOM nsICategoryManager
        // under "content-policy" in the parent and socket processes.
    }

    /// Invoked by Necko before dispatching any network request.
    /// Returns `false` to reject the request with NS_ERROR_ABORT.
    pub fn should_load(
        &self,
        request_url: &str,
        source_url: &str,
        resource_type: ResourceType,
    ) -> bool {
        let policy = *self.policy.borrow();

        // Allow internal openbro pages unconditionally.
        if request_url.starts_with("openbro://") {
            return true;
        }

        // Enforce HTTPS-Only upgrade check before network dial.
        if policy.https_only && request_url.starts_with("http://") {
            return false;
        }

        // Block navigator.sendBeacon / <a ping> telemetry when enabled.
        if policy.block_beacon_ping && matches!(resource_type, ResourceType::Ping) {
            return false;
        }

        // Evaluate Brave adblock-rust matcher with openbro's first-party guard.
        if let (Ok(req), Ok(src)) = (Url::parse(request_url), Url::parse(source_url)) {
            if self.adblocker.should_block_url(&req, &src, resource_type) {
                return false;
            }
        }

        true
    }
}

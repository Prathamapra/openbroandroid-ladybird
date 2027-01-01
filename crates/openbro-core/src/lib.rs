//! Shared cross-platform Rust core for openbro (Windows, Linux, Android).

use url::Url;

const TRACKING_PARAMS: &[&str] = &[
    "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content", "utm_id",
    "fbclid", "gclid", "dclid", "msclkid", "twclid", "ttclid", "mc_cid", "mc_eid",
    "igshid", "yclid", "_hsenc", "_hsmi", "mkt_tok",
];

const BLOCKED_TRACKER_HOSTS: &[&str] = &[
    "doubleclick.net",
    "googlesyndication.com",
    "google-analytics.com",
    "googletagmanager.com",
    "connect.facebook.net",
    "analytics.twitter.com",
    "ads.linkedin.com",
    "bat.bing.com",
    "scorecardresearch.com",
    "taboola.com",
    "outbrain.com",
    "criteo.com",
    "hotjar.com",
    "mixpanel.com",
];

/// Strip common tracking query parameters while keeping functional query args intact.
pub fn strip_tracking_params(raw_url: &str) -> String {
    let Ok(mut parsed) = Url::parse(raw_url) else {
        return raw_url.to_string();
    };
    let kept: Vec<(String, String)> = parsed
        .query_pairs()
        .filter(|(k, _)| {
            let lower = k.to_ascii_lowercase();
            !lower.starts_with("utm_") && !TRACKING_PARAMS.contains(&lower.as_str())
        })
        .map(|(k, v)| (k.into_owned(), v.into_owned()))
        .collect();

    if kept.is_empty() {
        parsed.set_query(None);
    } else {
        parsed.query_pairs_mut().clear().extend_pairs(kept);
    }
    parsed.to_string()
}

/// Returns true if the request host is a known third-party tracker/ad host.
pub fn should_block_host(request_url: &str, page_url: &str) -> bool {
    let (Ok(req), Ok(page)) = (Url::parse(request_url), Url::parse(page_url)) else {
        return false;
    };
    let (Some(req_host), Some(page_host)) = (req.host_str(), page.host_str()) else {
        return false;
    };
    let rh = req_host.to_ascii_lowercase();
    let ph = page_host.to_ascii_lowercase();
    if rh == ph || rh.ends_with(&format!(".{ph}")) {
        return false; // same-site first-party guard
    }
    BLOCKED_TRACKER_HOSTS
        .iter()
        .any(|rule| rh == *rule || rh.ends_with(&format!(".{rule}")))
}

#[cfg(target_os = "android")]
mod android_jni {
    use jni::JNIEnv;
    use jni::objects::{JClass, JString};
    use jni::sys::{jboolean, jstring};

    #[unsafe(no_mangle)]
    pub extern "system" fn Java_dev_openbro_browser_OpenBroCoreBridge_stripTrackingParams(
        mut env: JNIEnv,
        _class: JClass,
        input: JString,
    ) -> jstring {
        let raw: String = env.get_string(&input).map(|s| s.into()).unwrap_or_default();
        let cleaned = super::strip_tracking_params(&raw);
        env.new_string(cleaned).expect("failed to allocate JNI string").into_raw()
    }

    #[unsafe(no_mangle)]
    pub extern "system" fn Java_dev_openbro_browser_OpenBroCoreBridge_shouldBlockHost(
        mut env: JNIEnv,
        _class: JClass,
        req_url: JString,
        page_url: JString,
    ) -> jboolean {
        let req: String = env.get_string(&req_url).map(|s| s.into()).unwrap_or_default();
        let page: String = env.get_string(&page_url).map(|s| s.into()).unwrap_or_default();
        if super::should_block_host(&req, &page) { 1 } else { 0 }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn strips_utm_and_fbclid() {
        let out = strip_tracking_params("https://example.com/post?id=42&utm_source=x&fbclid=abc");
        assert_eq!(out, "https://example.com/post?id=42");
    }

    #[test]
    fn blocks_third_party_tracker_only() {
        assert!(should_block_host("https://www.google-analytics.com/g/collect", "https://example.com/"));
        assert!(!should_block_host("https://cdn.example.com/app.js", "https://example.com/"));
    }
}

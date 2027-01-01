#![cfg_attr(all(target_os = "windows", not(debug_assertions)), windows_subsystem = "windows")]

use std::cell::RefCell;
use std::rc::Rc;

use base64::Engine as _;
use percent_encoding::{NON_ALPHANUMERIC, utf8_percent_encode};
use serde::{Deserialize, Serialize};
use tao::{
    event::{Event, WindowEvent},
    event_loop::{ControlFlow, EventLoopBuilder, EventLoopProxy},
    window::{Window, WindowBuilder},
};
use wry::{PageLoadEvent, WebView, WebViewBuilder};

const HOME_SCHEME: &str = "openbro://home";
const SIDEBAR_WIDTH: i32 = 232;
const SIDEBAR_COLLAPSED_WIDTH: i32 = 44;
const BG_COLOR: (u8, u8, u8, u8) = (11, 13, 18, 255);
const LOGO_PNG: &[u8] = include_bytes!("../../../assets/openbro-logo.png");
const CHROME_TEMPLATE: &str = include_str!("chrome.html");
const HOME_TEMPLATE: &str = include_str!("home.html");

#[derive(Debug, Deserialize)]
#[serde(tag = "cmd", rename_all = "lowercase")]
enum ChromeCommand {
    Navigate { url: String },
    Back,
    Forward,
    Reload,
    Home,
    NewTab,
    SwitchTab { id: u64 },
    CloseTab { id: u64 },
    ToggleSidebar,
    ToggleShield,
}

#[derive(Debug, Deserialize)]
#[serde(tag = "cmd", rename_all = "lowercase")]
enum HomeCommand {
    Navigate { url: String },
}

#[derive(Debug)]
enum UserEvent {
    Chrome(ChromeCommand),
    HomeNavigate { tab_id: u64, url: String },
    PageUrlChanged { tab_id: u64, url: String },
    PageTitleChanged { tab_id: u64, title: String },
    BlockedTracker,
}

#[derive(Serialize)]
struct TabSummary {
    id: u64,
    title: String,
    url: String,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct SidebarState {
    tabs: Vec<TabSummary>,
    active_id: u64,
    active_url: String,
    collapsed: bool,
    shield_enabled: bool,
    blocked: u64,
    stripped: u64,
}

struct BrowserTab {
    id: u64,
    title: String,
    url: String,
    is_home: bool,
    webview: WebView,
}

fn logo_data_url() -> String {
    let b64 = base64::engine::general_purpose::STANDARD.encode(LOGO_PNG);
    format!("data:image/png;base64,{b64}")
}

fn resolve_input(raw: &str) -> String {
    let trimmed = raw.trim();
    if trimmed.is_empty() || trimmed.eq_ignore_ascii_case(HOME_SCHEME) {
        return HOME_SCHEME.to_string();
    }
    if trimmed.starts_with("http://") || trimmed.starts_with("https://") {
        return trimmed.to_string();
    }
    if trimmed.contains('.') && !trimmed.contains(' ') {
        return format!("https://{trimmed}");
    }
    let encoded = utf8_percent_encode(trimmed, NON_ALPHANUMERIC).to_string();
    format!("https://duckduckgo.com/?q={encoded}")
}

fn render_sidebar(
    sidebar: &WebView,
    tabs: &[BrowserTab],
    active_id: u64,
    collapsed: bool,
    shield_enabled: bool,
    blocked: u64,
    stripped: u64,
) {
    let active_url = tabs
        .iter()
        .find(|t| t.id == active_id)
        .map(|t| t.url.clone())
        .unwrap_or_else(|| HOME_SCHEME.to_string());

    let state = SidebarState {
        tabs: tabs
            .iter()
            .map(|t| TabSummary {
                id: t.id,
                title: t.title.clone(),
                url: t.url.clone(),
            })
            .collect(),
        active_id,
        active_url,
        collapsed,
        shield_enabled,
        blocked,
        stripped,
    };

    if let Ok(json) = serde_json::to_string(&state) {
        let _ = sidebar.evaluate_script(&format!(
            "window.__openbroRender && window.__openbroRender({json});"
        ));
    }
}

fn sync_window_title(window: &Window, tabs: &[BrowserTab], active_id: u64) {
    if let Some(tab) = tabs.iter().find(|t| t.id == active_id) {
        if tab.is_home || tab.title.trim().is_empty() {
            window.set_title("openbro");
        } else {
            window.set_title(&format!("{} — openbro", tab.title.trim()));
        }
    }
}

#[cfg(not(target_os = "linux"))]
fn layout_rects(window: &Window, collapsed: bool) -> (wry::Rect, wry::Rect) {
    use tao::dpi::{PhysicalPosition, PhysicalSize};
    use wry::Rect;

    let scale = window.scale_factor();
    let sw = ((if collapsed { SIDEBAR_COLLAPSED_WIDTH } else { SIDEBAR_WIDTH }) as f64 * scale)
        .round() as u32;
    let size = window.inner_size();
    let cw = size.width.saturating_sub(sw).max(1);
    let h = size.height.max(1);

    (
        Rect {
            position: PhysicalPosition::new(0, 0).into(),
            size: PhysicalSize::new(sw, h).into(),
        },
        Rect {
            position: PhysicalPosition::new(sw as i32, 0).into(),
            size: PhysicalSize::new(cw, h).into(),
        },
    )
}

fn build_tab_webview(
    tab_id: u64,
    home_html: &str,
    proxy: &EventLoopProxy<UserEvent>,
    shield_enabled: Rc<RefCell<bool>>,
    active_page_url: Rc<RefCell<String>>,
    window: &Window,
    #[cfg(target_os = "linux")] content_box: &gtk::Box,
    #[cfg(not(target_os = "linux"))] collapsed: bool,
) -> Result<WebView, Box<dyn std::error::Error>> {
    let nav_proxy = proxy.clone();
    let load_proxy = proxy.clone();
    let title_proxy = proxy.clone();
    let ipc_proxy = proxy.clone();
    let nav_shield = Rc::clone(&shield_enabled);
    let nav_url = Rc::clone(&active_page_url);

    let builder = WebViewBuilder::new()
        .with_background_color(BG_COLOR)
        .with_html(home_html)
        .with_ipc_handler(move |req| {
            if let Ok(HomeCommand::Navigate { url }) = serde_json::from_str::<HomeCommand>(req.body()) {
                let _ = ipc_proxy.send_event(UserEvent::HomeNavigate { tab_id, url });
            }
        })
        .with_navigation_handler(move |target_url| {
            if !*nav_shield.borrow() {
                return true;
            }
            if target_url.starts_with("data:") || target_url.starts_with("about:") {
                return true;
            }
            let page_url = nav_url.borrow().clone();
            if openbro_core::should_block_host(&target_url, &page_url) {
                let _ = nav_proxy.send_event(UserEvent::BlockedTracker);
                return false;
            }
            true
        })
        .with_on_page_load_handler(move |event, url| {
            if matches!(event, PageLoadEvent::Started | PageLoadEvent::Finished)
                && (url.starts_with("http://") || url.starts_with("https://"))
            {
                let _ = load_proxy.send_event(UserEvent::PageUrlChanged { tab_id, url });
            }
        })
        .with_document_title_changed_handler(move |title| {
            let _ = title_proxy.send_event(UserEvent::PageTitleChanged { tab_id, title });
        });

    #[cfg(target_os = "linux")]
    let wv = {
        use wry::WebViewBuilderExtUnix;
        let _ = window;
        let wv = builder.build_gtk(content_box)?;
        let _ = wv.set_visible(true);
        wv
    };

    #[cfg(not(target_os = "linux"))]
    let wv = {
        let (_, content_rect) = layout_rects(window, collapsed);
        builder.with_bounds(content_rect).build_as_child(window)?
    };

    Ok(wv)
}

fn main() -> Result<(), Box<dyn std::error::Error>> {
    let event_loop = EventLoopBuilder::<UserEvent>::with_user_event().build();
    let proxy = event_loop.create_proxy();

    let window = WindowBuilder::new()
        .with_title("openbro")
        .with_inner_size(tao::dpi::LogicalSize::new(1280.0, 820.0))
        .with_min_inner_size(tao::dpi::LogicalSize::new(640.0, 420.0))
        .build(&event_loop)?;

    let logo_url = logo_data_url();
    let chrome_html = CHROME_TEMPLATE.replace("{{LOGO_DATA_URL}}", &logo_url);
    let home_html = HOME_TEMPLATE.replace("{{LOGO_DATA_URL}}", &logo_url);

    let shield_enabled = Rc::new(RefCell::new(true));
    let active_page_url = Rc::new(RefCell::new(HOME_SCHEME.to_string()));
    let mut blocked_count: u64 = 0;
    let mut stripped_count: u64 = 0;
    let mut sidebar_collapsed = false;
    let mut next_tab_id: u64 = 1;

    let ipc_proxy = proxy.clone();
    let sidebar_builder = WebViewBuilder::new()
        .with_background_color((12, 14, 18, 255))
        .with_html(chrome_html)
        .with_ipc_handler(move |req| {
            if let Ok(cmd) = serde_json::from_str::<ChromeCommand>(req.body()) {
                let _ = ipc_proxy.send_event(UserEvent::Chrome(cmd));
            }
        });

    #[cfg(target_os = "linux")]
    let (sidebar_view, sidebar_box, content_box) = {
        use gtk::prelude::*;
        use tao::platform::unix::WindowExtUnix;
        use wry::WebViewBuilderExtUnix;

        let vbox = window.default_vbox().expect("GTK default vbox unavailable");
        let hbox = gtk::Box::new(gtk::Orientation::Horizontal, 0);
        let sbox = gtk::Box::new(gtk::Orientation::Vertical, 0);
        sbox.set_size_request(SIDEBAR_WIDTH, -1);
        let cbox = gtk::Box::new(gtk::Orientation::Vertical, 0);

        hbox.pack_start(&sbox, false, true, 0);
        hbox.pack_start(&cbox, true, true, 0);
        vbox.pack_start(&hbox, true, true, 0);

        let sb = sidebar_builder.build_gtk(&sbox)?;
        sbox.show_all();
        cbox.show_all();
        hbox.show_all();
        vbox.show_all();
        (sb, sbox, cbox)
    };

    #[cfg(not(target_os = "linux"))]
    let sidebar_view = {
        let (sidebar_rect, _) = layout_rects(&window, sidebar_collapsed);
        sidebar_builder.with_bounds(sidebar_rect).build_as_child(&window)?
    };

    let mut tabs: Vec<BrowserTab> = Vec::new();
    let first_id = next_tab_id;
    next_tab_id += 1;
    let first_wv = build_tab_webview(
        first_id,
        &home_html,
        &proxy,
        Rc::clone(&shield_enabled),
        Rc::clone(&active_page_url),
        &window,
        #[cfg(target_os = "linux")]
        &content_box,
        #[cfg(not(target_os = "linux"))]
        sidebar_collapsed,
    )?;
    tabs.push(BrowserTab {
        id: first_id,
        title: "New Tab".to_string(),
        url: HOME_SCHEME.to_string(),
        is_home: true,
        webview: first_wv,
    });
    let mut active_id = first_id;

    render_sidebar(
        &sidebar_view,
        &tabs,
        active_id,
        sidebar_collapsed,
        *shield_enabled.borrow(),
        blocked_count,
        stripped_count,
    );

    let navigate_tab = |tab: &mut BrowserTab,
                        raw: &str,
                        shield_on: bool,
                        stripped_counter: &mut u64,
                        home_markup: &str,
                        page_url_ref: &Rc<RefCell<String>>| {
        let resolved = resolve_input(raw);
        if resolved == HOME_SCHEME {
            tab.url = HOME_SCHEME.to_string();
            tab.title = "New Tab".to_string();
            tab.is_home = true;
            *page_url_ref.borrow_mut() = HOME_SCHEME.to_string();
            let _ = tab.webview.load_html(home_markup);
            return;
        }
        let cleaned = if shield_on {
            openbro_core::strip_tracking_params(&resolved)
        } else {
            resolved.clone()
        };
        if cleaned != resolved {
            *stripped_counter += 1;
        }
        tab.url = cleaned.clone();
        tab.is_home = false;
        *page_url_ref.borrow_mut() = cleaned.clone();
        let _ = tab.webview.load_url(&cleaned);
    };

    event_loop.run(move |event, _, control_flow| {
        *control_flow = ControlFlow::Wait;

        match event {
            Event::WindowEvent {
                event: WindowEvent::CloseRequested,
                ..
            } => *control_flow = ControlFlow::Exit,

            #[cfg(not(target_os = "linux"))]
            Event::WindowEvent {
                event: WindowEvent::Resized(_),
                ..
            } => {
                let (sb_rect, c_rect) = layout_rects(&window, sidebar_collapsed);
                let _ = sidebar_view.set_bounds(sb_rect);
                for tab in &tabs {
                    let _ = tab.webview.set_bounds(c_rect);
                }
            }

            Event::UserEvent(user_event) => {
                match user_event {
                    UserEvent::Chrome(cmd) => match cmd {
                        ChromeCommand::Navigate { url } => {
                            if let Some(tab) = tabs.iter_mut().find(|t| t.id == active_id) {
                                navigate_tab(
                                    tab,
                                    &url,
                                    *shield_enabled.borrow(),
                                    &mut stripped_count,
                                    &home_html,
                                    &active_page_url,
                                );
                            }
                        }
                        ChromeCommand::Home => {
                            if let Some(tab) = tabs.iter_mut().find(|t| t.id == active_id) {
                                navigate_tab(
                                    tab,
                                    HOME_SCHEME,
                                    *shield_enabled.borrow(),
                                    &mut stripped_count,
                                    &home_html,
                                    &active_page_url,
                                );
                            }
                        }
                        ChromeCommand::Back => {
                            if let Some(tab) = tabs.iter().find(|t| t.id == active_id) {
                                if !tab.is_home {
                                    let _ = tab.webview.evaluate_script("window.history.back();");
                                }
                            }
                        }
                        ChromeCommand::Forward => {
                            if let Some(tab) = tabs.iter().find(|t| t.id == active_id) {
                                if !tab.is_home {
                                    let _ = tab.webview.evaluate_script("window.history.forward();");
                                }
                            }
                        }
                        ChromeCommand::Reload => {
                            if let Some(tab) = tabs.iter().find(|t| t.id == active_id) {
                                if tab.is_home {
                                    let _ = tab.webview.load_html(&home_html);
                                } else {
                                    let _ = tab.webview.evaluate_script("window.location.reload();");
                                }
                            }
                        }
                        ChromeCommand::NewTab => {
                            let new_id = next_tab_id;
                            next_tab_id += 1;
                            if let Ok(wv) = build_tab_webview(
                                new_id,
                                &home_html,
                                &proxy,
                                Rc::clone(&shield_enabled),
                                Rc::clone(&active_page_url),
                                &window,
                                #[cfg(target_os = "linux")]
                                &content_box,
                                #[cfg(not(target_os = "linux"))]
                                sidebar_collapsed,
                            ) {
                                for t in &tabs {
                                    let _ = t.webview.set_visible(false);
                                }
                                let _ = wv.set_visible(true);
                                tabs.push(BrowserTab {
                                    id: new_id,
                                    title: "New Tab".to_string(),
                                    url: HOME_SCHEME.to_string(),
                                    is_home: true,
                                    webview: wv,
                                });
                                active_id = new_id;
                                *active_page_url.borrow_mut() = HOME_SCHEME.to_string();
                            }
                        }
                        ChromeCommand::SwitchTab { id } => {
                            if tabs.iter().any(|t| t.id == id) {
                                active_id = id;
                                for t in &tabs {
                                    let visible = t.id == active_id;
                                    let _ = t.webview.set_visible(visible);
                                    if visible {
                                        *active_page_url.borrow_mut() = t.url.clone();
                                    }
                                }
                            }
                        }
                        ChromeCommand::CloseTab { id } => {
                            if tabs.len() == 1 && tabs[0].id == id {
                                navigate_tab(
                                    &mut tabs[0],
                                    HOME_SCHEME,
                                    *shield_enabled.borrow(),
                                    &mut stripped_count,
                                    &home_html,
                                    &active_page_url,
                                );
                            } else if let Some(pos) = tabs.iter().position(|t| t.id == id) {
                                let _ = tabs[pos].webview.set_visible(false);
                                tabs.remove(pos);
                                if active_id == id {
                                    let next_idx = pos.min(tabs.len() - 1);
                                    active_id = tabs[next_idx].id;
                                    for (i, t) in tabs.iter().enumerate() {
                                        let visible = i == next_idx;
                                        let _ = t.webview.set_visible(visible);
                                        if visible {
                                            *active_page_url.borrow_mut() = t.url.clone();
                                        }
                                    }
                                }
                            }
                        }
                        ChromeCommand::ToggleSidebar => {
                            sidebar_collapsed = !sidebar_collapsed;
                            #[cfg(target_os = "linux")]
                            {
                                use gtk::prelude::*;
                                sidebar_box.set_size_request(
                                    if sidebar_collapsed {
                                        SIDEBAR_COLLAPSED_WIDTH
                                    } else {
                                        SIDEBAR_WIDTH
                                    },
                                    -1,
                                );
                            }
                            #[cfg(not(target_os = "linux"))]
                            {
                                let (sb_rect, c_rect) = layout_rects(&window, sidebar_collapsed);
                                let _ = sidebar_view.set_bounds(sb_rect);
                                for tab in &tabs {
                                    let _ = tab.webview.set_bounds(c_rect);
                                }
                            }
                        }
                        ChromeCommand::ToggleShield => {
                            let mut on = shield_enabled.borrow_mut();
                            *on = !*on;
                        }
                    },

                    UserEvent::HomeNavigate { tab_id, url } => {
                        if let Some(tab) = tabs.iter_mut().find(|t| t.id == tab_id && t.is_home) {
                            navigate_tab(
                                tab,
                                &url,
                                *shield_enabled.borrow(),
                                &mut stripped_count,
                                &home_html,
                                &active_page_url,
                            );
                        }
                    }

                    UserEvent::PageUrlChanged { tab_id, url } => {
                        if let Some(tab) = tabs.iter_mut().find(|t| t.id == tab_id) {
                            tab.url = url.clone();
                            tab.is_home = false;
                            if tab_id == active_id {
                                *active_page_url.borrow_mut() = url;
                            }
                        }
                    }

                    UserEvent::PageTitleChanged { tab_id, title } => {
                        if let Some(tab) = tabs.iter_mut().find(|t| t.id == tab_id) {
                            let clean = title.trim();
                            if !clean.is_empty() && !tab.is_home {
                                tab.title = clean.to_string();
                            }
                        }
                    }

                    UserEvent::BlockedTracker => {
                        blocked_count += 1;
                    }
                }

                sync_window_title(&window, &tabs, active_id);
                render_sidebar(
                    &sidebar_view,
                    &tabs,
                    active_id,
                    sidebar_collapsed,
                    *shield_enabled.borrow(),
                    blocked_count,
                    stripped_count,
                );
            }

            _ => {}
        }
    });
}

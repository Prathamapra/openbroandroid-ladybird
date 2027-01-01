package dev.openbro.browser

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController
import java.net.URI
import kotlin.math.abs

class MainActivity : AppCompatActivity() {

    private data class BrowserTab(
        val id: Int,
        val session: GeckoSession,
        var url: String = HOME_URL,
        var title: String = "New Tab",
        var progress: Int = 0,
        var canGoBack: Boolean = false,
        var canGoForward: Boolean = false
    )

    private lateinit var runtime: GeckoRuntime
    private lateinit var geckoView: GeckoView
    private lateinit var progressBar: ProgressBar
    private lateinit var addressBar: EditText
    private lateinit var backBtn: TextView
    private lateinit var forwardBtn: TextView
    private lateinit var shieldBtn: TextView
    private lateinit var tabCountBtn: TextView
    private lateinit var tabDrawerOverlay: FrameLayout
    private lateinit var tabListContainer: LinearLayout
    private lateinit var drawerTitle: TextView
    private lateinit var ublockSwitch: SwitchCompat
    private lateinit var ublockStatusText: TextView

    private val tabs = mutableListOf<BrowserTab>()
    private var activeTabIndex = 0
    private var nextTabId = 1

    private var ublockExtension: WebExtension? = null
    private var ublockEnabled: Boolean = true
    private var ublockLoadedFromAssets: Boolean = false

    private val currentTab: BrowserTab
        get() = tabs[activeTabIndex.coerceIn(0, tabs.lastIndex)]

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        ublockEnabled = prefs.getBoolean(KEY_UBLOCK_ENABLED, true)

        val settings = GeckoRuntimeSettings.Builder()
            .globalPrivacyControlEnabled(true)
            .javaScriptEnabled(true)
            .build()

        runtime = GeckoRuntime.create(this, settings)
        setupBuiltInUBlockOrigin()

        val root = FrameLayout(this).apply {
            setBackgroundColor(COLOR_AMOLED_BG)
        }

        val browserColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)
        }

        geckoView = GeckoView(this).apply {
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f)
            setBackgroundColor(COLOR_AMOLED_BG)
        }

        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, dp(2))
            max = 100
            progress = 0
            visibility = View.INVISIBLE
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(COLOR_SURFACE)
            progressTintList = android.content.res.ColorStateList.valueOf(COLOR_CRIMSON)
        }

        val bottomBar = buildBottomToolbar()

        browserColumn.addView(geckoView)
        browserColumn.addView(progressBar)
        browserColumn.addView(bottomBar)

        tabDrawerOverlay = buildTabDrawerOverlay()

        root.addView(browserColumn)
        root.addView(tabDrawerOverlay)
        setContentView(root)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (tabDrawerOverlay.visibility == View.VISIBLE) {
                    hideTabDrawer()
                    return
                }
                val tab = currentTab
                if (tab.canGoBack) {
                    tab.session.goBack()
                } else if (tabs.size > 1) {
                    closeTab(activeTabIndex)
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })

        createNewTab(HOME_URL, switchTo = true)
    }

    override fun onDestroy() {
        tabs.forEach { it.session.close() }
        super.onDestroy()
    }

    private fun setupBuiltInUBlockOrigin() {
        val controller = runtime.webExtensionController
        controller.ensureBuiltIn(UBLOCK_ASSET_URI, UBLOCK_EXTENSION_ID).accept(
            { ext ->
                if (ext != null) {
                    ublockExtension = ext
                    ublockLoadedFromAssets = true
                    applyUBlockState(ublockEnabled, showToast = false)
                    runOnUiThread { refreshUBlockUi() }
                }
            },
            {
                ublockLoadedFromAssets = false
                runOnUiThread { refreshUBlockUi() }
            }
        )
    }

    private fun applyUBlockState(enabled: Boolean, showToast: Boolean) {
        ublockEnabled = enabled
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_UBLOCK_ENABLED, enabled)
            .apply()

        val ext = ublockExtension
        if (ext != null) {
            val controller = runtime.webExtensionController
            val result = if (enabled) {
                controller.enable(ext, WebExtensionController.EnableSource.USER)
            } else {
                controller.disable(ext, WebExtensionController.EnableSource.USER)
            }
            result.accept(
                { updated ->
                    if (updated != null) ublockExtension = updated
                },
                { /* keep local shield state */ }
            )
        }

        refreshUBlockUi()
        if (showToast) {
            val msg = when {
                ublockLoadedFromAssets && enabled -> "uBlock Origin ON"
                ublockLoadedFromAssets && !enabled -> "uBlock Origin OFF"
                enabled -> "Built-in ad shield ON"
                else -> "Ad shield OFF"
            }
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }
    }

    private fun refreshUBlockUi() {
        val shieldBg = GradientDrawable().apply {
            cornerRadius = dp(10).toFloat()
            setColor(if (ublockEnabled) Color.parseColor("#2A0F12") else COLOR_SURFACE)
            setStroke(dp(1), if (ublockEnabled) COLOR_CRIMSON else COLOR_BORDER)
        }
        shieldBtn.background = shieldBg
        shieldBtn.setTextColor(if (ublockEnabled) COLOR_CRIMSON_LIGHT else COLOR_MUTED)
        shieldBtn.text = if (ublockEnabled) "uB" else "OFF"

        if (::ublockSwitch.isInitialized) {
            ublockSwitch.setOnCheckedChangeListener(null)
            ublockSwitch.isChecked = ublockEnabled
            ublockSwitch.setOnCheckedChangeListener { _, checked ->
                applyUBlockState(checked, showToast = true)
            }
        }

        if (::ublockStatusText.isInitialized) {
            ublockStatusText.text = when {
                ublockLoadedFromAssets && ublockEnabled -> "uBlock Origin active (bundled)"
                ublockLoadedFromAssets && !ublockEnabled -> "uBlock Origin paused"
                ublockEnabled -> "Tracker & param blocker active"
                else -> "Ad & tracker blocking paused"
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildBottomToolbar(): LinearLayout {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(COLOR_CHROME_BG)
            setPadding(dp(8), dp(8), dp(8), dp(10))
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
        }

        val logo = OpenBroLogoView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply {
                marginEnd = dp(6)
            }
            setOnClickListener { navigate(HOME_URL) }
        }

        backBtn = makeToolbarButton("←") {
            if (currentTab.canGoBack) currentTab.session.goBack()
        }

        forwardBtn = makeToolbarButton("→") {
            if (currentTab.canGoForward) currentTab.session.goForward()
        }

        val pillBg = GradientDrawable().apply {
            cornerRadius = dp(18).toFloat()
            setColor(COLOR_SURFACE)
            setStroke(dp(1), COLOR_BORDER)
        }

        addressBar = EditText(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(38), 1f).apply {
                marginStart = dp(4)
                marginEnd = dp(6)
            }
            background = pillBg
            setPadding(dp(14), 0, dp(14), 0)
            hint = "Search or URL"
            setTextColor(COLOR_TEXT)
            setHintTextColor(COLOR_MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setSingleLine(true)
            ellipsize = TextUtils.TruncateAt.END
            imeOptions = EditorInfo.IME_ACTION_GO

            setOnFocusChangeListener { _, hasFocus ->
                if (hasFocus) {
                    setText(if (currentTab.url == HOME_URL) "" else currentTab.url)
                    selectAll()
                } else {
                    setText(displayHost(currentTab.url))
                }
            }

            setOnEditorActionListener { _, actionId, event ->
                if (actionId == EditorInfo.IME_ACTION_GO || event?.keyCode == KeyEvent.KEYCODE_ENTER) {
                    navigate(text.toString())
                    clearFocus()
                    hideKeyboard(this)
                    true
                } else {
                    false
                }
            }

            var downX = 0f
            setOnTouchListener { v, ev ->
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> downX = ev.rawX
                    MotionEvent.ACTION_UP -> {
                        val dx = ev.rawX - downX
                        if (abs(dx) > dp(64) && tabs.size > 1 && !v.hasFocus()) {
                            val delta = if (dx < 0) 1 else -1
                            val target = (activeTabIndex + delta + tabs.size) % tabs.size
                            switchToTab(target)
                            return@setOnTouchListener true
                        }
                    }
                }
                false
            }
        }

        shieldBtn = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(34)).apply {
                marginEnd = dp(6)
            }
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            setOnClickListener {
                applyUBlockState(!ublockEnabled, showToast = true)
            }
            setOnLongClickListener {
                showTabDrawer()
                true
            }
        }

        val tabBadgeBg = GradientDrawable().apply {
            cornerRadius = dp(9).toFloat()
            setColor(COLOR_SURFACE)
            setStroke(dp(1), COLOR_TEXT_SOFT)
        }

        tabCountBtn = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(32), dp(30))
            gravity = Gravity.CENTER
            background = tabBadgeBg
            text = "1"
            setTextColor(COLOR_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            setOnClickListener { showTabDrawer() }
        }

        bar.addView(logo)
        bar.addView(backBtn)
        bar.addView(forwardBtn)
        bar.addView(addressBar)
        bar.addView(shieldBtn)
        bar.addView(tabCountBtn)

        refreshUBlockUi()
        return bar
    }

    private fun buildTabDrawerOverlay(): FrameLayout {
        val overlay = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)
            setBackgroundColor(Color.parseColor("#CC000000"))
            visibility = View.GONE
            isClickable = true
            setOnClickListener { hideTabDrawer() }
        }

        val sheetBg = GradientDrawable().apply {
            cornerRadii = floatArrayOf(
                dp(20).toFloat(), dp(20).toFloat(),
                dp(20).toFloat(), dp(20).toFloat(),
                0f, 0f, 0f, 0f
            )
            setColor(COLOR_CHROME_BG)
            setStroke(dp(1), COLOR_BORDER)
        }

        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = sheetBg
            setPadding(dp(16), dp(14), dp(16), dp(18))
            isClickable = true
            layoutParams = FrameLayout.LayoutParams(MATCH_PARENT, dp(460), Gravity.BOTTOM)
        }

        // Handle indicator
        val handle = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(12)
            }
            background = GradientDrawable().apply {
                cornerRadius = dp(2).toFloat()
                setColor(Color.parseColor("#394050"))
            }
        }

        // uBlock Origin switch card
        val ublockCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(12), dp(12))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(COLOR_SURFACE)
                setStroke(dp(1), COLOR_BORDER)
            }
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                bottomMargin = dp(14)
            }
        }

        val ublockLabels = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
        }

        val ublockTitle = TextView(this).apply {
            text = "uBlock Origin Ad Blocker"
            setTextColor(COLOR_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
        }

        ublockStatusText = TextView(this).apply {
            text = "uBlock Origin active (bundled)"
            setTextColor(COLOR_MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        }

        ublockLabels.addView(ublockTitle)
        ublockLabels.addView(ublockStatusText)

        ublockSwitch = SwitchCompat(this).apply {
            isChecked = ublockEnabled
            setOnCheckedChangeListener { _, checked ->
                applyUBlockState(checked, showToast = true)
            }
        }

        ublockCard.addView(ublockLabels)
        ublockCard.addView(ublockSwitch)

        // Header row
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        }

        drawerTitle = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
            text = "Open Tabs (1)"
            setTextColor(COLOR_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
        }

        val newTabBtn = makeActionChip("+ New Tab", primary = true) {
            createNewTab(HOME_URL, switchTo = true)
            hideTabDrawer()
        }

        val closeAllBtn = makeActionChip("Close All", primary = false) {
            tabs.forEach { it.session.close() }
            tabs.clear()
            activeTabIndex = 0
            createNewTab(HOME_URL, switchTo = true)
            hideTabDrawer()
        }.apply {
            (layoutParams as? ViewGroup.MarginLayoutParams)?.marginStart = dp(8)
        }

        header.addView(drawerTitle)
        header.addView(newTabBtn)
        header.addView(closeAllBtn)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f)
        }

        tabListContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
        }
        scroll.addView(tabListContainer)

        sheet.addView(handle)
        sheet.addView(ublockCard)
        sheet.addView(header)
        sheet.addView(scroll)

        overlay.addView(sheet)
        return overlay
    }

    private fun createNewTab(initialUrl: String, switchTo: Boolean) {
        val session = GeckoSession()
        val tab = BrowserTab(
            id = nextTabId++,
            session = session,
            url = initialUrl,
            title = displayHost(initialUrl)
        )

        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLoadRequest(
                session: GeckoSession,
                request: GeckoSession.NavigationDelegate.LoadRequest
            ): GeckoResult<AllowOrDeny> {
                val uri = request.uri

                if (uri.startsWith("resource://")) {
                    tab.url = uri
                    return GeckoResult.fromValue(AllowOrDeny.ALLOW)
                }

                if (ublockEnabled && OpenBroCoreBridge.shouldBlockHost(uri, tab.url)) {
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }

                if (request.target == GeckoSession.NavigationDelegate.TARGET_WINDOW_NEW) {
                    val cleanedNew = if (ublockEnabled) {
                        OpenBroCoreBridge.stripTrackingParams(uri)
                    } else uri
                    createNewTab(cleanedNew, switchTo = true)
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }

                if (ublockEnabled) {
                    val cleaned = OpenBroCoreBridge.stripTrackingParams(uri)
                    if (cleaned != uri) {
                        tab.url = cleaned
                        session.loadUri(cleaned)
                        return GeckoResult.fromValue(AllowOrDeny.DENY)
                    }
                }

                tab.url = uri
                return GeckoResult.fromValue(AllowOrDeny.ALLOW)
            }

            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                perms: List<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean
            ) {
                if (!url.isNullOrBlank()) {
                    tab.url = url
                    if (isActiveTab(tab)) {
                        syncToolbarToActiveTab()
                    }
                }
            }

            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
                tab.canGoBack = canGoBack
                if (isActiveTab(tab)) syncToolbarToActiveTab()
            }

            override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
                tab.canGoForward = canGoForward
                if (isActiveTab(tab)) syncToolbarToActiveTab()
            }
        }

        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                tab.progress = 10
                if (isActiveTab(tab)) {
                    progressBar.visibility = View.VISIBLE
                    progressBar.progress = 10
                }
            }

            override fun onProgressChange(session: GeckoSession, progress: Int) {
                tab.progress = progress
                if (isActiveTab(tab)) {
                    progressBar.progress = progress
                    progressBar.visibility = if (progress >= 100) View.INVISIBLE else View.VISIBLE
                }
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                tab.progress = 100
                if (isActiveTab(tab)) {
                    progressBar.visibility = View.INVISIBLE
                }
            }
        }

        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) {
                tab.title = if (!title.isNullOrBlank()) title else displayHost(tab.url)
                if (tabDrawerOverlay.visibility == View.VISIBLE) {
                    renderTabList()
                }
            }
        }

        session.open(runtime)
        tabs.add(tab)
        if (switchTo) {
            switchToTab(tabs.lastIndex)
        } else {
            updateTabCountBadge()
        }
        session.loadUri(initialUrl)
    }

    private fun switchToTab(index: Int) {
        if (tabs.isEmpty()) return
        activeTabIndex = index.coerceIn(0, tabs.lastIndex)
        val tab = currentTab
        geckoView.setSession(tab.session)
        syncToolbarToActiveTab()
        updateTabCountBadge()
    }

    private fun closeTab(index: Int) {
        if (index !in tabs.indices) return
        val removed = tabs.removeAt(index)
        removed.session.close()
        if (tabs.isEmpty()) {
            createNewTab(HOME_URL, switchTo = true)
        } else {
            if (activeTabIndex >= tabs.size) activeTabIndex = tabs.lastIndex
            switchToTab(activeTabIndex)
        }
        renderTabList()
    }

    private fun navigate(raw: String) {
        val trimmed = raw.trim()
        val url = when {
            trimmed.isEmpty() ||
                trimmed.equals("openbro://home", ignoreCase = true) ||
                trimmed.startsWith("resource://") -> HOME_URL
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
            else -> "https://duckduckgo.com/?q=${java.net.URLEncoder.encode(trimmed, "UTF-8")}"
        }
        val finalUrl = if (ublockEnabled && !url.startsWith("resource://")) {
            OpenBroCoreBridge.stripTrackingParams(url)
        } else url
        currentTab.url = finalUrl
        currentTab.session.loadUri(finalUrl)
        syncToolbarToActiveTab()
    }

    private fun syncToolbarToActiveTab() {
        val tab = currentTab
        if (!addressBar.hasFocus()) {
            addressBar.setText(displayHost(tab.url))
        }
        backBtn.alpha = if (tab.canGoBack) 1f else 0.3f
        forwardBtn.alpha = if (tab.canGoForward) 1f else 0.3f
        progressBar.visibility = if (tab.progress in 1..99) View.VISIBLE else View.INVISIBLE
        progressBar.progress = tab.progress
    }

    private fun updateTabCountBadge() {
        tabCountBtn.text = tabs.size.toString()
        if (::drawerTitle.isInitialized) {
            drawerTitle.text = "Open Tabs (${tabs.size})"
        }
    }

    private fun showTabDrawer() {
        refreshUBlockUi()
        renderTabList()
        tabDrawerOverlay.visibility = View.VISIBLE
    }

    private fun hideTabDrawer() {
        tabDrawerOverlay.visibility = View.GONE
    }

    private fun renderTabList() {
        updateTabCountBadge()
        tabListContainer.removeAllViews()

        tabs.forEachIndexed { idx, tab ->
            val isActive = idx == activeTabIndex
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(10), dp(8), dp(10))
                background = GradientDrawable().apply {
                    cornerRadius = dp(12).toFloat()
                    setColor(if (isActive) Color.parseColor("#1A1F2B") else COLOR_SURFACE)
                    setStroke(dp(1), if (isActive) COLOR_CRIMSON else COLOR_BORDER)
                }
                layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                    bottomMargin = dp(8)
                }
                setOnClickListener {
                    switchToTab(idx)
                    hideTabDrawer()
                }
            }

            val meta = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
            }

            val titleView = TextView(this).apply {
                text = tab.title
                setTextColor(COLOR_TEXT)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = if (isActive) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }

            val urlView = TextView(this).apply {
                text = displayHost(tab.url)
                setTextColor(COLOR_MUTED)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }

            val closeBtn = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
                gravity = Gravity.CENTER
                text = "×"
                setTextColor(COLOR_MUTED)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                setOnClickListener { closeTab(idx) }
            }

            meta.addView(titleView)
            meta.addView(urlView)
            row.addView(meta)
            row.addView(closeBtn)
            tabListContainer.addView(row)
        }
    }

    private fun makeToolbarButton(label: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(30), dp(34))
            gravity = Gravity.CENTER
            text = label
            setTextColor(COLOR_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            setOnClickListener { onClick() }
        }
    }

    private fun makeActionChip(label: String, primary: Boolean, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT)
            setPadding(dp(12), dp(7), dp(12), dp(7))
            text = label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(if (primary) Color.WHITE else COLOR_TEXT_SOFT)
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(if (primary) COLOR_CRIMSON else COLOR_SURFACE)
                setStroke(dp(1), if (primary) COLOR_CRIMSON else COLOR_BORDER)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun isActiveTab(tab: BrowserTab): Boolean {
        return tabs.isNotEmpty() && currentTab.id == tab.id
    }

    private fun displayHost(rawUrl: String): String {
        if (rawUrl.startsWith("resource://android/assets/home.html")) return "openbro://home"
        return try {
            URI(rawUrl).host?.removePrefix("www.") ?: rawUrl
        } catch (_: Exception) {
            rawUrl
        }
    }

    private fun hideKeyboard(view: View) {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(view.windowToken, 0)
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
    }

    companion object {
        private const val HOME_URL = "resource://android/assets/home.html"
        private const val PREFS_NAME = "openbro_prefs"
        private const val KEY_UBLOCK_ENABLED = "ublock_enabled"
        private const val UBLOCK_ASSET_URI = "resource://android/assets/ublock/"
        private const val UBLOCK_EXTENSION_ID = "uBlock0@raymondhill.net"

        private val COLOR_AMOLED_BG = Color.parseColor("#000000")
        private val COLOR_CHROME_BG = Color.parseColor("#0B0E13")
        private val COLOR_SURFACE = Color.parseColor("#141922")
        private val COLOR_BORDER = Color.parseColor("#262D3B")
        private val COLOR_TEXT = Color.parseColor("#EEF1F6")
        private val COLOR_TEXT_SOFT = Color.parseColor("#B8C0CF")
        private val COLOR_MUTED = Color.parseColor("#7D8696")
        private val COLOR_CRIMSON = Color.parseColor("#FF2424")
        private val COLOR_CRIMSON_LIGHT = Color.parseColor("#FF6B6B")
    }
}

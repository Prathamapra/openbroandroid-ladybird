package dev.openbro.ladybird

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
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import java.net.URI
import java.net.URLEncoder

/**
 * Minimalist AMOLED browser shell hosting the standalone upstream Ladybird
 * engine (no GeckoView, no Chromium WebView, no third-party Android ports).
 */
class MainActivity : AppCompatActivity(), LadybirdBridge.Listener {

    private lateinit var engineHost: LadybirdEngineHost
    private lateinit var surfaceView: LadybirdSurfaceView
    private lateinit var progressBar: ProgressBar
    private lateinit var addressBar: EditText
    private lateinit var backBtn: TextView
    private lateinit var forwardBtn: TextView
    private lateinit var shieldBtn: TextView
    private lateinit var statusBanner: TextView

    private var currentUrl: String = HOME_URL
    private var canGoBack = false
    private var canGoForward = false
    private var shieldEnabled = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        shieldEnabled = prefs.getBoolean(KEY_SHIELD_ENABLED, true)

        LadybirdBridge.setListener(this)
        engineHost = LadybirdEngineHost(this)
        engineHost.start()

        val root = FrameLayout(this).apply {
            setBackgroundColor(COLOR_AMOLED_BG)
        }

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            )
        }

        surfaceView = LadybirdSurfaceView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f,
            )
        }

        statusBanner = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
            setBackgroundColor(COLOR_CHROME_BG)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            setTextColor(COLOR_MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            text = LadybirdBridge.nativeGetEngineStatus()
            visibility = if (LadybirdBridge.nativeIsUpstreamEngineLinked()) View.GONE else View.VISIBLE
        }

        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(2),
            )
            max = 100
            progress = 0
            visibility = View.INVISIBLE
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(COLOR_SURFACE)
            progressTintList = android.content.res.ColorStateList.valueOf(COLOR_CRIMSON)
        }

        column.addView(surfaceView)
        column.addView(statusBanner)
        column.addView(progressBar)
        column.addView(buildBottomToolbar())
        root.addView(column)
        setContentView(root)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (canGoBack) {
                    LadybirdBridge.nativeGoBack()
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })

        val initialUrl = intent?.dataString?.takeIf { it.isNotBlank() } ?: HOME_URL
        navigate(initialUrl)
    }

    override fun onDestroy() {
        LadybirdBridge.setListener(null)
        engineHost.stop()
        super.onDestroy()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (!addressBar.hasFocus() && event != null) {
            LadybirdBridge.nativeDispatchKeyEvent(keyCode, true, event.metaState)
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (!addressBar.hasFocus() && event != null) {
            LadybirdBridge.nativeDispatchKeyEvent(keyCode, false, event.metaState)
        }
        return super.onKeyUp(keyCode, event)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildBottomToolbar(): LinearLayout {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(COLOR_CHROME_BG)
            setPadding(dp(8), dp(8), dp(8), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        }

        backBtn = makeButton("←") { if (canGoBack) LadybirdBridge.nativeGoBack() }
        forwardBtn = makeButton("→") { if (canGoForward) LadybirdBridge.nativeGoForward() }
        val reloadBtn = makeButton("↻") { LadybirdBridge.nativeReload() }

        addressBar = EditText(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(38), 1f).apply {
                marginStart = dp(4)
                marginEnd = dp(6)
            }
            background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor(COLOR_SURFACE)
                setStroke(dp(1), COLOR_BORDER)
            }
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
                    setText(if (currentUrl == HOME_URL) "" else currentUrl)
                    selectAll()
                } else {
                    setText(displayHost(currentUrl))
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
        }

        shieldBtn = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(42), dp(34))
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            setOnClickListener {
                shieldEnabled = !shieldEnabled
                getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean(KEY_SHIELD_ENABLED, shieldEnabled)
                    .apply()
                refreshShieldUi()
                Toast.makeText(
                    this@MainActivity,
                    if (shieldEnabled) "Privacy shield ON" else "Privacy shield OFF",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }

        bar.addView(backBtn)
        bar.addView(forwardBtn)
        bar.addView(reloadBtn)
        bar.addView(addressBar)
        bar.addView(shieldBtn)

        refreshShieldUi()
        syncNavButtons()
        return bar
    }

    private fun navigate(raw: String) {
        val trimmed = raw.trim()
        val url = when {
            trimmed.isEmpty() || trimmed.equals("openbro://home", ignoreCase = true) -> HOME_URL
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            trimmed.startsWith("about:") -> trimmed
            trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
            else -> "https://duckduckgo.com/?q=${URLEncoder.encode(trimmed, "UTF-8")}"
        }
        val finalUrl = if (shieldEnabled && !url.startsWith("about:")) {
            OpenBroCoreBridge.stripTrackingParams(url)
        } else {
            url
        }
        currentUrl = finalUrl
        addressBar.setText(displayHost(finalUrl))
        LadybirdBridge.nativeLoadUrl(finalUrl)
    }

    private fun refreshShieldUi() {
        shieldBtn.background = GradientDrawable().apply {
            cornerRadius = dp(10).toFloat()
            setColor(if (shieldEnabled) Color.parseColor("#2A0F12") else COLOR_SURFACE)
            setStroke(dp(1), if (shieldEnabled) COLOR_CRIMSON else COLOR_BORDER)
        }
        shieldBtn.setTextColor(if (shieldEnabled) COLOR_CRIMSON_LIGHT else COLOR_MUTED)
        shieldBtn.text = if (shieldEnabled) "ON" else "OFF"
    }

    private fun syncNavButtons() {
        backBtn.alpha = if (canGoBack) 1f else 0.3f
        forwardBtn.alpha = if (canGoForward) 1f else 0.3f
    }

    private fun makeButton(label: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(32), dp(34))
            gravity = Gravity.CENTER
            text = label
            setTextColor(COLOR_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            setOnClickListener { onClick() }
        }
    }

    private fun displayHost(rawUrl: String): String {
        if (rawUrl == HOME_URL) return "openbro://home"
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

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value.toFloat(),
        resources.displayMetrics,
    ).toInt()

    // LadybirdBridge.Listener callbacks
    override fun onPageStarted(url: String) = runOnUiThread {
        currentUrl = url
        progressBar.visibility = View.VISIBLE
        progressBar.progress = 10
        if (!addressBar.hasFocus()) addressBar.setText(displayHost(url))
    }

    override fun onPageFinished(url: String, success: Boolean) = runOnUiThread {
        currentUrl = url
        progressBar.visibility = View.INVISIBLE
        progressBar.progress = 100
        if (!addressBar.hasFocus()) addressBar.setText(displayHost(url))
    }

    override fun onUrlChanged(url: String) = runOnUiThread {
        currentUrl = url
        if (!addressBar.hasFocus()) addressBar.setText(displayHost(url))
    }

    override fun onTitleChanged(title: String) = runOnUiThread {
        // Hook for tab drawer title updates.
    }

    override fun onProgressChanged(progress: Int) = runOnUiThread {
        progressBar.progress = progress.coerceIn(0, 100)
        progressBar.visibility = if (progress in 1..99) View.VISIBLE else View.INVISIBLE
    }

    override fun onNavigationStateChanged(canGoBack: Boolean, canGoForward: Boolean) = runOnUiThread {
        this.canGoBack = canGoBack
        this.canGoForward = canGoForward
        syncNavButtons()
    }

    override fun onEngineError(message: String) = runOnUiThread {
        statusBanner.text = message
        statusBanner.visibility = View.VISIBLE
    }

    companion object {
        private const val HOME_URL = "about:home"
        private const val PREFS_NAME = "openbro_ladybird_prefs"
        private const val KEY_SHIELD_ENABLED = "shield_enabled"

        private val COLOR_AMOLED_BG = Color.parseColor("#000000")
        private val COLOR_CHROME_BG = Color.parseColor("#0B0E13")
        private val COLOR_SURFACE = Color.parseColor("#141922")
        private val COLOR_BORDER = Color.parseColor("#262D3B")
        private val COLOR_TEXT = Color.parseColor("#EEF1F6")
        private val COLOR_MUTED = Color.parseColor("#7D8696")
        private val COLOR_CRIMSON = Color.parseColor("#FF2424")
        private val COLOR_CRIMSON_LIGHT = Color.parseColor("#FF6B6B")
    }
}

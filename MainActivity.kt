package com.example.mybrowser

import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private data class BrowserTab(val web: WebView, var title: String = "New tab", var url: String = "about:blank")

    private val tabs = mutableListOf<BrowserTab>()
    private var activeIndex = -1
    private lateinit var webHost: FrameLayout
    private lateinit var address: EditText
    private lateinit var tabCount: TextView
    private lateinit var progress: ProgressBar
    private lateinit var tabStrip: LinearLayout
    private lateinit var root: LinearLayout
    private val bookmarks = mutableListOf<Pair<String, String>>()
    private val history = mutableListOf<Pair<String, String>>()
    private val prefs by lazy { getSharedPreferences("my_browser", Context.MODE_PRIVATE) }
    private var desktopMode = false

    private val blue = Color.rgb(26, 115, 232)
    private val ink = Color.rgb(32, 33, 36)
    private val muted = Color.rgb(95, 99, 104)
    private val pageBg = Color.rgb(248, 250, 253)
    private val line = Color.rgb(232, 234, 237)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        loadSavedData()
        buildShell()
        addTab("about:blank")
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun text(value: String, size: Float = 15f, color: Int = ink, bold: Boolean = false): TextView {
        return TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            gravity = Gravity.CENTER
            if (bold) setTypeface(null, android.graphics.Typeface.BOLD)
            includeFontPadding = false
        }
    }

    private fun button(label: String, onClick: () -> Unit): TextView {
        return text(label, 20f, muted).apply {
            setPadding(dp(10), dp(8), dp(10), dp(8))
            setOnClickListener { onClick() }
            isClickable = true
            isFocusable = true
        }
    }

    private fun buildShell() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
        }

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(6))
            setBackgroundColor(Color.WHITE)
        }
        val logo = text("M", 18f, Color.WHITE, true).apply {
            setBackgroundColor(blue)
            val size = dp(34)
            layoutParams = LinearLayout.LayoutParams(size, size).apply { rightMargin = dp(8) }
            background = rounded(blue, 18)
        }
        top.addView(logo)

        address = EditText(this).apply {
            textSize = 14f
            singleLine = true
            hint = "Search or enter address"
            setTextColor(ink)
            setHintTextColor(muted)
            setPadding(dp(14), 0, dp(8), 0)
            background = rounded(pageBg, 28)
            imeOptions = EditorInfo.IME_ACTION_GO
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            setSelectAllOnFocus(true)
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE) {
                    navigateFromAddress()
                    true
                } else false
            }
        }
        top.addView(address, LinearLayout.LayoutParams(0, dp(42), 1f))

        top.addView(button("＋") { addTab("about:blank") })
        tabCount = button("1") { showTabs() }
        top.addView(tabCount)
        top.addView(button("⋮") { showMenu() })
        root.addView(top)

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            visibility = View.GONE
            progressTintList = android.content.res.ColorStateList.valueOf(blue)
        }
        root.addView(progress, LinearLayout.LayoutParams(-1, dp(2)))

        tabStrip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(8), dp(2), dp(8), dp(6))
            setBackgroundColor(Color.WHITE)
        }
        val tabScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(tabStrip)
        }
        root.addView(tabScroll, LinearLayout.LayoutParams(-1, dp(38)))

        webHost = FrameLayout(this).apply { setBackgroundColor(Color.WHITE) }
        root.addView(webHost, LinearLayout.LayoutParams(-1, 0, 1f))

        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(4), dp(8), dp(4))
            setBackgroundColor(Color.WHITE)
            elevation = dp(8).toFloat()
        }
        bottom.addView(button("‹") { goBack() }, LinearLayout.LayoutParams(0, dp(48), 1f))
        bottom.addView(button("›") { goForward() }, LinearLayout.LayoutParams(0, dp(48), 1f))
        bottom.addView(button("⌂") { goHome() }, LinearLayout.LayoutParams(0, dp(48), 1f))
        bottom.addView(button("☆") { saveBookmark() }, LinearLayout.LayoutParams(0, dp(48), 1f))
        bottom.addView(button("↻") { currentWeb()?.reload() }, LinearLayout.LayoutParams(0, dp(48), 1f))
        root.addView(bottom)
        setContentView(root)
    }

    private fun rounded(color: Int, radius: Int): android.graphics.drawable.GradientDrawable =
        android.graphics.drawable.GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
        }

    private fun addTab(url: String) {
        val web = WebView(this)
        configureWebView(web)
        val tab = BrowserTab(web)
        tabs.add(tab)
        webHost.addView(web, FrameLayout.LayoutParams(-1, -1))
        activateTab(tabs.lastIndex)
        if (url == "about:blank") showHome(web) else web.loadUrl(url)
        refreshTabs()
    }

    private fun configureWebView(web: WebView) {
        web.setBackgroundColor(Color.WHITE)
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            loadsImagesAutomatically = true
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = true
            displayZoomControls = false
            cacheMode = WebSettings.LOAD_DEFAULT
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            if (android.os.Build.VERSION.SDK_INT >= 26) safeBrowsingEnabled = true
            userAgentString = WebSettings.getDefaultUserAgent(this@MainActivity)
        }
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = false
            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                val index = tabs.indexOfFirst { it.web == web }
                if (index >= 0 && url != null) tabs[index].url = url
                if (web == currentWeb()) {
                    address.setText(url ?: "")
                    progress.visibility = View.VISIBLE
                    progress.progress = 8
                }
            }
            override fun onPageFinished(view: WebView?, url: String?) {
                val index = tabs.indexOfFirst { it.web == web }
                if (index >= 0) {
                    tabs[index].url = url ?: tabs[index].url
                    tabs[index].title = web.title?.takeIf { it.isNotBlank() } ?: (url ?: "Page")
                    if (url != null && url.startsWith("http")) addHistory(tabs[index].title, url)
                }
                if (web == currentWeb()) {
                    address.setText(url ?: "")
                    progress.visibility = View.GONE
                    refreshTabs()
                }
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                if (web == currentWeb()) {
                    progress.visibility = if (newProgress >= 100) View.GONE else View.VISIBLE
                    progress.progress = newProgress
                }
            }
            override fun onReceivedTitle(view: WebView?, title: String?) {
                val index = tabs.indexOfFirst { it.web == web }
                if (index >= 0 && !title.isNullOrBlank()) tabs[index].title = title
                refreshTabs()
            }
        }
        web.setDownloadListener(DownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            try {
                val request = DownloadManager.Request(Uri.parse(url))
                    .setMimeType(mimeType)
                    .addRequestHeader("User-Agent", userAgent)
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setTitle(android.webkit.URLUtil.guessFileName(url, contentDisposition, mimeType))
                    .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,
                        android.webkit.URLUtil.guessFileName(url, contentDisposition, mimeType))
                val manager = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
                manager.enqueue(request)
                Toast.makeText(this, "Download started", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this, "Could not start download", Toast.LENGTH_SHORT).show()
            }
        })
    }

    private fun showHome(web: WebView) {
        val html = """
            <!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
            <style>
            *{box-sizing:border-box}body{margin:0;background:#f8fafd;color:#202124;font:15px Arial;text-align:center}
            .wrap{padding:16vh 22px 30px}.logo{margin:auto auto 18px;width:68px;height:68px;border-radius:22px;background:#1a73e8;color:white;font-size:38px;font-weight:bold;display:grid;place-items:center}
            h1{font-size:27px;margin:0 0 8px}p{color:#70757a;margin:0 0 26px}
            form{max-width:620px;margin:auto;background:white;border:1px solid #dfe3e8;border-radius:28px;padding:6px;display:flex;box-shadow:0 2px 8px #0001}
            input{flex:1;min-width:0;border:0;outline:0;padding:0 12px;font-size:16px}button{border:0;border-radius:22px;background:#1a73e8;color:white;padding:12px 18px;font-weight:bold}
            .tiles{max-width:450px;margin:36px auto;display:grid;grid-template-columns:repeat(4,1fr);gap:10px}
            a{color:#3c4043;text-decoration:none;font-size:12px}i{display:grid;place-items:center;margin:0 auto 9px;width:46px;height:46px;border-radius:50%;background:#e8f0fe;color:#1a73e8;font-style:normal;font-size:20px;font-weight:bold}
            </style></head><body><div class="wrap"><div class="logo">M</div><h1>My Browser</h1><p>Search or enter a website</p>
            <form onsubmit="event.preventDefault();let q=document.getElementById('q').value.trim();if(q){let u=/^[a-z]+:\\/\\//i.test(q)?q:(q.includes('.')&&!q.includes(' ')?'https://'+q:'https://www.google.com/search?q='+encodeURIComponent(q));location.href=u;}">
            <input id="q" placeholder="Search the web" autofocus><button>Search</button></form>
            <div class="tiles">
            <a href="https://www.google.com"><i>G</i>Google</a><a href="https://www.youtube.com"><i>▶</i>YouTube</a>
            <a href="https://www.wikipedia.org"><i>W</i>Wikipedia</a><a href="https://www.gmail.com"><i>✉</i>Gmail</a>
            </div></div></body></html>
        """.trimIndent()
        web.loadDataWithBaseURL("https://mybrowser.local/", html, "text/html", "UTF-8", null)
    }

    private fun currentWeb(): WebView? = if (activeIndex in tabs.indices) tabs[activeIndex].web else null

    private fun activateTab(index: Int) {
        if (index !in tabs.indices) return
        activeIndex = index
        tabs.forEachIndexed { i, tab -> tab.web.visibility = if (i == index) View.VISIBLE else View.GONE }
        address.setText(if (tabs[index].url == "about:blank") "" else tabs[index].url)
        tabCount.text = tabs.size.toString()
        refreshTabs()
    }

    private fun refreshTabs() {
        if (!::tabStrip.isInitialized) return
        tabStrip.removeAllViews()
        tabs.forEachIndexed { index, tab ->
            val label = (if (index == activeIndex) "● " else "") +
                (tab.title.take(13).ifBlank { "New tab" })
            val item = text(label, 12f, if (index == activeIndex) blue else muted, index == activeIndex).apply {
                setPadding(dp(12), dp(8), dp(12), dp(8))
                background = rounded(if (index == activeIndex) Color.rgb(232, 240, 254) else pageBg, 18)
                setOnClickListener { activateTab(index) }
            }
            val params = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(32))
            params.rightMargin = dp(6)
            tabStrip.addView(item, params)
        }
        if (::tabCount.isInitialized) tabCount.text = tabs.size.toString()
    }

    private fun navigateFromAddress() {
        val raw = address.text.toString().trim()
        if (raw.isEmpty()) return
        val url = when {
            raw.matches(Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://.*")) -> raw
            raw.contains(" ") || !raw.contains(".") -> "https://www.google.com/search?q=" + URLEncoder.encode(raw, "UTF-8")
            else -> "https://$raw"
        }
        currentWeb()?.loadUrl(url)
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(address.windowToken, 0)
        address.clearFocus()
    }

    private fun goBack() {
        val web = currentWeb() ?: return
        if (web.canGoBack()) web.goBack() else Toast.makeText(this, "No previous page", Toast.LENGTH_SHORT).show()
    }
    private fun goForward() {
        val web = currentWeb() ?: return
        if (web.canGoForward()) web.goForward() else Toast.makeText(this, "No next page", Toast.LENGTH_SHORT).show()
    }
    private fun goHome() { currentWeb()?.let { showHome(it) }; address.setText("") }

    private fun showTabs() {
        if (tabs.isEmpty()) return
        val labels = tabs.mapIndexed { i, t -> "${i + 1}. ${t.title}" }.toMutableList()
        labels.add("＋ New tab")
        AlertDialog.Builder(this).setTitle("Tabs (${tabs.size})")
            .setItems(labels.toTypedArray()) { _, which ->
                if (which == tabs.size) addTab("about:blank") else activateTab(which)
            }
            .setNegativeButton("Close current tab") { _, _ -> closeCurrentTab() }
            .setNeutralButton("Done", null).show()
    }

    private fun closeCurrentTab() {
        if (tabs.isEmpty() || activeIndex !in tabs.indices) return
        val old = tabs.removeAt(activeIndex)
        webHost.removeView(old.web)
        old.web.stopLoading()
        old.web.destroy()
        if (tabs.isEmpty()) addTab("about:blank")
        else activateTab((activeIndex - 1).coerceAtLeast(0))
        refreshTabs()
    }

    private fun showMenu() {
        val items = arrayOf("Bookmarks", "History", "Downloads", "Find in page", "Share page", "Desktop site", "Settings")
        AlertDialog.Builder(this).setItems(items) { _, which ->
            when (which) {
                0 -> showBookmarks()
                1 -> showHistory()
                2 -> openDownloads()
                3 -> findInPage()
                4 -> sharePage()
                5 -> toggleDesktopMode()
                6 -> showSettings()
            }
        }.show()
    }

    private fun saveBookmark() {
        val tab = tabs.getOrNull(activeIndex) ?: return
        if (!tab.url.startsWith("http")) {
            Toast.makeText(this, "Open a website before bookmarking", Toast.LENGTH_SHORT).show()
            return
        }
        if (bookmarks.none { it.second == tab.url }) {
            bookmarks.add(0, tab.title to tab.url)
            saveData()
        }
        Toast.makeText(this, "Bookmark saved", Toast.LENGTH_SHORT).show()
    }

    private fun showBookmarks() = showSavedList("Bookmarks", bookmarks)
    private fun showHistory() = showSavedList("History", history)

    private fun showSavedList(title: String, data: List<Pair<String, String>>) {
        if (data.isEmpty()) {
            AlertDialog.Builder(this).setTitle(title).setMessage("Nothing here yet.")
                .setPositiveButton("OK", null).show()
            return
        }
        val names = data.take(80).map { it.first + "\n" + it.second }.toTypedArray()
        AlertDialog.Builder(this).setTitle(title).setItems(names) { _, which ->
            val item = data[which]
            if (tabs.isEmpty()) addTab(item.second) else currentWeb()?.loadUrl(item.second)
        }.setNegativeButton("Close", null).show()
    }

    private fun addHistory(title: String, url: String) {
        if (url.startsWith("http")) {
            if (history.firstOrNull()?.second != url) {
                history.add(0, title to url)
                if (history.size > 300) history.removeAt(history.lastIndex)
                saveData()
            }
        }
    }

    private fun openDownloads() {
        try {
            startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))
        } catch (_: Exception) {
            Toast.makeText(this, "Downloads are available in your device's Downloads app", Toast.LENGTH_LONG).show()
        }
    }

    private fun findInPage() {
        val field = EditText(this).apply { hint = "Find text on this page" }
        AlertDialog.Builder(this).setTitle("Find in page").setView(field)
            .setPositiveButton("Find") { _, _ -> currentWeb()?.findAllAsync(field.text.toString()) }
            .setNegativeButton("Cancel", null).show()
    }

    private fun sharePage() {
        val tab = tabs.getOrNull(activeIndex) ?: return
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, tab.url)
        }
        startActivity(Intent.createChooser(send, "Share page"))
    }

    private fun toggleDesktopMode() {
        desktopMode = !desktopMode
        tabs.forEach { tab ->
            tab.web.settings.userAgentString = if (desktopMode) {
                "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
            } else WebSettings.getDefaultUserAgent(this)
            tab.web.settings.useWideViewPort = desktopMode
            tab.web.settings.loadWithOverviewMode = desktopMode
            tab.web.reload()
        }
        Toast.makeText(this, if (desktopMode) "Desktop site enabled" else "Mobile site enabled", Toast.LENGTH_SHORT).show()
    }

    private fun showSettings() {
        val message = "My Browser uses Android System WebView (Chromium-based) for web pages. Keep Android System WebView or Chrome updated for security updates.\n\nDesktop site: ${if (desktopMode) "On" else "Off"}\nTabs open: ${tabs.size}"
        AlertDialog.Builder(this).setTitle("Settings").setMessage(message)
            .setPositiveButton("OK", null).setNeutralButton("Clear browsing history") { _, _ ->
                history.clear()
                saveData()
                Toast.makeText(this, "History cleared", Toast.LENGTH_SHORT).show()
            }.show()
    }

    private fun loadSavedData() {
        try {
            val b = JSONArray(prefs.getString("bookmarks", "[]"))
            for (i in 0 until b.length()) {
                val o = b.getJSONObject(i); bookmarks.add(o.optString("title") to o.optString("url"))
            }
            val h = JSONArray(prefs.getString("history", "[]"))
            for (i in 0 until h.length()) {
                val o = h.getJSONObject(i); history.add(o.optString("title") to o.optString("url"))
            }
        } catch (_: Exception) { }
    }

    private fun saveData() {
        fun encode(items: List<Pair<String, String>>): String {
            val array = JSONArray()
            items.forEach { (title, url) ->
                array.put(JSONObject().put("title", title).put("url", url))
            }
            return array.toString()
        }
        prefs.edit().putString("bookmarks", encode(bookmarks))
            .putString("history", encode(history)).apply()
    }

    override fun onBackPressed() {
        val web = currentWeb()
        if (web?.canGoBack() == true) web.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
        tabs.forEach { it.web.stopLoading(); it.web.destroy() }
        tabs.clear()
        super.onDestroy()
    }
}

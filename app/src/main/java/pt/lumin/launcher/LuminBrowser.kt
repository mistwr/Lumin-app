package pt.lumin.launcher

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.net.URLEncoder

/** Dados do LUMIN Browser: motor de pesquisa, favoritos, histórico, definições. */
object BrowserStore {
    data class Engine(val id: String, val name: String, val url: String)

    val ENGINES = listOf(
        Engine("google", "Google", "https://www.google.com/search?q="),
        Engine("ddg", "DuckDuckGo (privado)", "https://duckduckgo.com/?q="),
        Engine("brave", "Brave Search", "https://search.brave.com/search?q="),
        Engine("bing", "Bing", "https://www.bing.com/search?q="),
        Engine("ecosia", "Ecosia (planta árvores)", "https://www.ecosia.org/search?q="),
    )

    private fun p(ctx: Context) = ctx.getSharedPreferences("lumin_browser", Context.MODE_PRIVATE)

    /** Chave aleatória desta instalação para o browser falar com o launcher sem outras apps se meterem. */
    fun askKey(ctx: Context): String = p(ctx).getString("ask_key", null)
        ?: java.util.UUID.randomUUID().toString().also { p(ctx).edit().putString("ask_key", it).apply() }

    fun engine(ctx: Context) = ENGINES.firstOrNull { it.id == p(ctx).getString("engine", "google") } ?: ENGINES[0]
    fun setEngine(ctx: Context, id: String) = p(ctx).edit().putString("engine", id).apply()
    fun adblock(ctx: Context) = p(ctx).getBoolean("adblock", true)
    fun setAdblock(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("adblock", v).apply()
    /** true = o LUMIN abre links no LUMIN Browser; false = Chrome. */
    fun preferLumin(ctx: Context) = p(ctx).getBoolean("prefer_lumin", true)
    fun setPreferLumin(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("prefer_lumin", v).apply()

    fun toUrl(ctx: Context, input: String): String {
        val t = input.trim()
        return when {
            t.startsWith("http://") || t.startsWith("https://") || t.startsWith("about:") -> t
            !t.contains(' ') && Regex("^[\\w-]+(\\.[\\w-]+)+(:\\d+)?(/.*)?$").matches(t) -> "https://$t"
            else -> engine(ctx).url + URLEncoder.encode(t, "UTF-8")
        }
    }

    private fun list(ctx: Context, key: String): JSONArray = runCatching { JSONArray(p(ctx).getString(key, "[]")) }.getOrDefault(JSONArray())
    private fun put(ctx: Context, key: String, a: JSONArray) = p(ctx).edit().putString(key, a.toString()).apply()

    fun history(ctx: Context): List<Pair<String, String>> = list(ctx, "history").let { a -> (0 until a.length()).map { a.getJSONObject(it).let { o -> o.optString("t") to o.optString("u") } } }
    fun addHistory(ctx: Context, title: String, url: String) {
        if (!url.startsWith("http")) return
        val old = history(ctx).filter { it.second != url }
        val a = JSONArray().put(JSONObject().put("t", title.take(120)).put("u", url))
        old.take(299).forEach { a.put(JSONObject().put("t", it.first).put("u", it.second)) }
        put(ctx, "history", a)
    }
    fun clearHistory(ctx: Context) = put(ctx, "history", JSONArray())

    fun bookmarks(ctx: Context): List<Pair<String, String>> = list(ctx, "bookmarks").let { a -> (0 until a.length()).map { a.getJSONObject(it).let { o -> o.optString("t") to o.optString("u") } } }
    fun toggleBookmark(ctx: Context, title: String, url: String): Boolean {
        val b = bookmarks(ctx)
        val exists = b.any { it.second == url }
        val nl = if (exists) b.filter { it.second != url } else listOf(title to url) + b
        put(ctx, "bookmarks", JSONArray().apply { nl.take(200).forEach { put(JSONObject().put("t", it.first).put("u", it.second)) } })
        return !exists
    }

    /** Domínios de publicidade/rastreio bloqueados. */
    private val BLOCK = listOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.", "pagead2.", "adnxs.com",
        "taboola.com", "outbrain.com", "criteo.com", "criteo.net", "amazon-adsystem.com", "pubmatic.com", "rubiconproject.com",
        "scorecardresearch.com", "moatads.com", "openx.net", "adsrvr.org", "casalemedia.com", "smartadserver.com", "teads.tv",
        "popads.net", "propellerads.com", "adform.net", "yieldmo.com", "sharethrough.com", "media.net", "zedo.com", "33across.com",
    )
    fun isAd(host: String) = BLOCK.any { host == it || host.endsWith(".$it") || host.contains(it) }

    /** Página inicial LUMIN (HTML local). */
    fun startPage(ctx: Context, private: Boolean): String {
        val eng = engine(ctx)
        val marks = (bookmarks(ctx).take(4) + listOf(
            "LUMIN AI" to "https://elaborate-begonia-9d097b.netlify.app/",
            "Poupar" to "https://luminai.pt/",
            "YouTube" to "https://m.youtube.com/",
            "Notícias" to "https://news.google.com/?hl=pt-PT&gl=PT&ceid=PT:pt-150",
            "Gmail" to "https://mail.google.com/",
            "Maps" to "https://maps.google.com/",
            "Wikipedia" to "https://pt.wikipedia.org/",
            "Tempo" to "https://www.ipma.pt/",
        )).distinctBy { it.second }.take(8)
        fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace("\"", "&quot;")
        val tiles = marks.joinToString("") { (t, u) ->
            "<a class='t' href=\"${esc(u)}\"><div class='i'>${esc(t.take(1).uppercase())}</div><span>${esc(t.take(12))}</span></a>"
        }
        return """<!doctype html><html lang="pt"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>${if (private) "Aba privada" else "LUMIN Browser"}</title><style>
*{box-sizing:border-box}body{margin:0;min-height:100vh;font-family:system-ui,sans-serif;color:#fff;
background:radial-gradient(120% 70% at 10% 0%,#3b2a8c 0%,transparent 55%),radial-gradient(90% 60% at 100% 40%,#0e5a6b 0%,transparent 60%),#05060f;
display:flex;flex-direction:column;align-items:center;padding:12vh 20px 40px}
h1{font-size:44px;letter-spacing:-1px;margin:0 0 4px;font-weight:800}.s{color:#9aa0c3;font-size:13px;margin-bottom:26px}
form{width:100%;max-width:520px}input{width:100%;padding:16px 20px;border-radius:30px;border:1px solid rgba(255,255,255,.25);
background:rgba(255,255,255,.08);color:#fff;font-size:17px;outline:none;backdrop-filter:blur(10px)}
.g{display:grid;grid-template-columns:repeat(4,1fr);gap:16px;margin-top:34px;width:100%;max-width:520px}
.t{display:flex;flex-direction:column;align-items:center;gap:6px;color:#dfe3ff;text-decoration:none;font-size:12px}
.i{width:56px;height:56px;border-radius:18px;display:flex;align-items:center;justify-content:center;font-weight:800;font-size:22px;
background:linear-gradient(135deg,rgba(184,166,255,.35),rgba(45,226,201,.25));border:1px solid rgba(255,255,255,.18)}
.p{margin-top:30px;color:#e8c77a;font-size:11px;letter-spacing:2px}</style></head><body>
<h1>${if (private) "🕶️ Privado" else "LUMIN"}</h1><div class="s">${if (private) "Esta aba não guarda histórico." else "Pesquisa com ${esc(eng.name)} · anúncios bloqueados"}</div>
<form onsubmit="location.href='${esc(eng.url)}'+encodeURIComponent(this.q.value);return false"><input name="q" placeholder="Pesquisa ou escreve um endereço" autocomplete="off"></form>
<div class="g">$tiles</div><div class="p">LUMIN BROWSER · EXCLUSIVO</div></body></html>"""
    }
}

/**
 * LUMIN Browser — o navegador do LUMIN: abas, pesquisa, favoritos, histórico, bloqueio de anúncios,
 * modo privado, modo computador e "Perguntar ao LUMIN" sobre a página.
 * Pode ser escolhido como navegador predefinido do telemóvel.
 */
class LuminBrowserActivity : ComponentActivity() {

    companion object {
        const val START = "about:lumin"
        fun open(ctx: Context, url: String? = null) {
            ctx.startActivity(Intent(ctx, LuminBrowserActivity::class.java).apply {
                if (url != null) data = Uri.parse(url)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        }
    }

    private class Tab(val web: WebView, val private: Boolean) {
        var title = "Nova aba"
        var desktop = false
    }

    private val tabs = mutableListOf<Tab>()
    private var current = -1
    private lateinit var frame: FrameLayout
    private lateinit var bar: EditText
    private lateinit var progress: ProgressBar
    private lateinit var tabsBtn: TextView
    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private var pendingPermission: PermissionRequest? = null
    private val bg = Color.parseColor("#07070B")
    private var blocked = 0

    private val pickFiles = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val cb = fileCallback ?: return@registerForActivityResult
        fileCallback = null
        cb.onReceiveValue(if (r.resultCode == Activity.RESULT_OK) WebChromeClient.FileChooserParams.parseResult(r.resultCode, r.data) else null)
    }
    private val askPerms = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { _ ->
        val req = pendingPermission ?: return@registerForActivityResult
        pendingPermission = null
        val ok = req.resources.filter {
            (it == PermissionRequest.RESOURCE_AUDIO_CAPTURE && has(Manifest.permission.RECORD_AUDIO)) ||
                (it == PermissionRequest.RESOURCE_VIDEO_CAPTURE && has(Manifest.permission.CAMERA))
        }
        if (ok.isEmpty()) req.deny() else req.grant(ok.toTypedArray())
    }
    private fun has(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED
    private val dp get() = resources.displayMetrics.density

    private val tab get() = tabs.getOrNull(current)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg; window.navigationBarColor = bg
        val syne = runCatching { ResourcesCompat.getFont(this, R.font.syne) }.getOrNull()

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(bg)
            setPadding((8 * dp).toInt(), (6 * dp).toInt(), (8 * dp).toInt(), (6 * dp).toInt())
        }
        fun round(c: String, r: Float = 22f) = GradientDrawable().apply { cornerRadius = r * dp; setColor(Color.parseColor(c)) }
        val home = TextView(this).apply {
            text = "L"; textSize = 18f; setTextColor(Color.BLACK); gravity = Gravity.CENTER; typeface = syne ?: Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; colors = intArrayOf(Color.parseColor("#B8A6FF"), Color.parseColor("#2DE2C9")) }
            layoutParams = LinearLayout.LayoutParams((38 * dp).toInt(), (38 * dp).toInt())
            setOnClickListener { load(START) }
        }
        bar = EditText(this).apply {
            hint = "Pesquisa ou endereço"; setHintTextColor(Color.parseColor("#7A7F9A")); setTextColor(Color.WHITE)
            textSize = 15f; maxLines = 1; isSingleLine = true
            inputType = InputType.TYPE_TEXT_VARIATION_URI or InputType.TYPE_CLASS_TEXT
            imeOptions = EditorInfo.IME_ACTION_GO
            background = round("#1B1B24")
            setPadding((14 * dp).toInt(), (8 * dp).toInt(), (14 * dp).toInt(), (8 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(0, (40 * dp).toInt(), 1f).apply { marginStart = (8 * dp).toInt(); marginEnd = (8 * dp).toInt() }
            setOnEditorActionListener { v, id, ev ->
                if (id == EditorInfo.IME_ACTION_GO || ev?.keyCode == KeyEvent.KEYCODE_ENTER) {
                    load(BrowserStore.toUrl(this@LuminBrowserActivity, v.text.toString()))
                    hideKeyboard(); clearFocus(); true
                } else false
            }
            setOnFocusChangeListener { _, f -> if (f) post { selectAll() } }
        }
        tabsBtn = TextView(this).apply {
            textSize = 13f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = GradientDrawable().apply { cornerRadius = 8 * dp; setStroke((1.5f * dp).toInt(), Color.WHITE) }
            layoutParams = LinearLayout.LayoutParams((30 * dp).toInt(), (30 * dp).toInt()).apply { marginEnd = (6 * dp).toInt() }
            setOnClickListener { showTabs() }
        }
        val menu = TextView(this).apply {
            text = "⋮"; textSize = 22f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams((34 * dp).toInt(), (40 * dp).toInt())
            setOnClickListener { showMenu() }
        }
        top.addView(home); top.addView(bar); top.addView(tabsBtn); top.addView(menu)

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progressTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#B8A6FF"))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (3 * dp).toInt())
        }
        frame = FrameLayout(this).apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f); setBackgroundColor(bg) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(bg)
            addView(top); addView(progress); addView(frame)
        }
        val outer = FrameLayout(this).apply { addView(root) }
        ViewCompat.setOnApplyWindowInsetsListener(outer) { v, insets ->
            val s = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            v.setPadding(0, s.top, 0, s.bottom); insets
        }
        setContentView(outer)
        CookieManager.getInstance().setAcceptCookie(true)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val t = tab
                when {
                    t != null && t.web.canGoBack() -> t.web.goBack()
                    tabs.size > 1 -> closeTab(current)
                    else -> finish()
                }
            }
        })
        newTab(urlFrom(intent) ?: START, private = false)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        urlFrom(intent)?.let { newTab(it, private = false) }
    }

    private fun urlFrom(i: Intent?): String? = when (i?.action) {
        Intent.ACTION_VIEW -> i.dataString
        Intent.ACTION_WEB_SEARCH, Intent.ACTION_SEARCH -> i.getStringExtra("query")?.let { BrowserStore.toUrl(this, it) }
        Intent.ACTION_SEND -> i.getStringExtra(Intent.EXTRA_TEXT)?.let { BrowserStore.toUrl(this, it) }
        else -> i?.dataString
    }

    private fun hideKeyboard() {
        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(bar.windowToken, 0)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun newTab(url: String, private: Boolean) {
        val web = WebView(this).apply { setBackgroundColor(bg) }
        val t = Tab(web, private)
        with(web.settings) {
            javaScriptEnabled = true; domStorageEnabled = true; databaseEnabled = !private
            loadWithOverviewMode = true; useWideViewPort = true; builtInZoomControls = true; displayZoomControls = false
            setSupportMultipleWindows(false); mediaPlaybackRequiresUserGesture = true
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            cacheMode = if (private) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
            allowFileAccess = false
            userAgentString = userAgentString.replace("; wv", "")
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, !private)
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean {
                val u = req.url
                if (u.scheme == "http" || u.scheme == "https") return false
                runCatching {
                    if (u.scheme == "intent") {
                        val i = Intent.parseUri(u.toString(), Intent.URI_INTENT_SCHEME)
                        runCatching { startActivity(i) }.getOrElse { i.getStringExtra("browser_fallback_url")?.let { view.loadUrl(it) } }
                    } else startActivity(Intent(Intent.ACTION_VIEW, u))
                }
                return true
            }
            override fun shouldInterceptRequest(view: WebView, req: WebResourceRequest): WebResourceResponse? {
                val host = req.url.host ?: return null
                if (BrowserStore.adblock(this@LuminBrowserActivity) && BrowserStore.isAd(host)) {
                    blocked++
                    return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                }
                return null
            }
            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                if (tab?.web === view) { progress.visibility = View.VISIBLE; if (!bar.hasFocus()) bar.setText(display(url)) }
            }
            override fun onPageFinished(view: WebView, url: String?) {
                if (tab?.web === view) { progress.visibility = View.GONE; if (!bar.hasFocus()) bar.setText(display(url)) }
                if (!t.private && url != null) BrowserStore.addHistory(this@LuminBrowserActivity, view.title ?: url, url)
                if (!t.private) CookieManager.getInstance().flush()
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, p: Int) { if (tab?.web === view) progress.progress = p }
            override fun onReceivedTitle(view: WebView, title: String?) { t.title = title ?: t.title }
            override fun onShowFileChooser(v: WebView, cb: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
                fileCallback?.onReceiveValue(null); fileCallback = cb
                return runCatching { pickFiles.launch(params.createIntent()); true }.getOrElse { fileCallback = null; false }
            }
            override fun onPermissionRequest(request: PermissionRequest) {
                val need = request.resources.mapNotNull {
                    when (it) {
                        PermissionRequest.RESOURCE_AUDIO_CAPTURE -> Manifest.permission.RECORD_AUDIO
                        PermissionRequest.RESOURCE_VIDEO_CAPTURE -> Manifest.permission.CAMERA
                        else -> null
                    }
                }
                if (need.isEmpty()) { request.deny(); return }
                runOnUiThread {
                    AlertDialog.Builder(this@LuminBrowserActivity)
                        .setMessage("${request.origin.host} quer usar o ${if (need.contains(Manifest.permission.CAMERA)) "câmara/microfone" else "microfone"}. Permitir?")
                        .setPositiveButton("Permitir") { _, _ ->
                            if (need.all { has(it) }) request.grant(request.resources) else { pendingPermission = request; askPerms.launch(need.toTypedArray()) }
                        }
                        .setNegativeButton("Recusar") { _, _ -> request.deny() }.show()
                }
            }
        }
        web.setDownloadListener { dUrl, ua, cd, mime, _ ->
            runCatching {
                if (!dUrl.startsWith("http")) { Toast.makeText(this, "Este ficheiro não pode ser descarregado aqui.", Toast.LENGTH_SHORT).show(); return@runCatching }
                val name = URLUtil.guessFileName(dUrl, cd, mime)
                val r = DownloadManager.Request(Uri.parse(dUrl)).setMimeType(mime).addRequestHeader("User-Agent", ua)
                    .addRequestHeader("Cookie", CookieManager.getInstance().getCookie(dUrl) ?: "").setTitle(name)
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
                (getSystemService(DOWNLOAD_SERVICE) as DownloadManager).enqueue(r)
                Toast.makeText(this, "A descarregar $name", Toast.LENGTH_SHORT).show()
            }
        }
        tabs += t
        switchTo(tabs.lastIndex)
        load(url)
    }

    private fun display(url: String?) = if (url == null || url.startsWith("data:") || url == "about:blank") "" else url

    private fun load(url: String) {
        val t = tab ?: return
        if (url == START) {
            t.web.loadDataWithBaseURL("https://lumin.local/", BrowserStore.startPage(this, t.private), "text/html", "utf-8", null)
            bar.setText("")
        } else t.web.loadUrl(url)
    }

    private fun switchTo(i: Int) {
        current = i
        frame.removeAllViews()
        tab?.let { t ->
            (t.web.parent as? ViewGroup)?.removeView(t.web)
            frame.addView(t.web, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            bar.setText(display(t.web.url))
            bar.setHintTextColor(if (t.private) Color.parseColor("#E8C77A") else Color.parseColor("#7A7F9A"))
            bar.hint = if (t.private) "🕶️ Aba privada" else "Pesquisa ou endereço"
        }
        tabsBtn.text = tabs.size.toString()
    }

    private fun closeTab(i: Int) {
        val t = tabs.getOrNull(i) ?: return
        tabs.removeAt(i)
        if (t.private) { runCatching { t.web.clearHistory(); t.web.clearCache(true) } }
        (t.web.parent as? ViewGroup)?.removeView(t.web); t.web.destroy()
        if (tabs.isEmpty()) { finish(); return }
        switchTo(minOf(i, tabs.lastIndex))
    }

    private fun showTabs() {
        val names = tabs.mapIndexed { i, t -> (if (i == current) "● " else "") + (if (t.private) "🕶️ " else "") + t.title.take(40) }
        AlertDialog.Builder(this).setTitle("Abas (${tabs.size})")
            .setItems(names.toTypedArray()) { _, i -> switchTo(i) }
            .setPositiveButton("+ Nova") { _, _ -> newTab(START, false) }
            .setNeutralButton("🕶️ Privada") { _, _ -> newTab(START, true) }
            .setNegativeButton("Fechar esta") { _, _ -> closeTab(current) }
            .show()
    }

    private fun showMenu() {
        val t = tab ?: return
        val url = t.web.url.orEmpty()
        val isMark = BrowserStore.bookmarks(this).any { it.second == url }
        val items = listOf(
            "✨ Perguntar ao LUMIN sobre esta página",
            if (isMark) "★ Remover dos favoritos" else "☆ Adicionar aos favoritos",
            "📚 Favoritos", "🕘 Histórico", "↗ Partilhar", "🌍 Traduzir para português",
            (if (t.desktop) "📱 Versão telemóvel" else "🖥️ Versão computador"),
            "🔍 Motor de pesquisa: ${BrowserStore.engine(this).name}",
            (if (BrowserStore.adblock(this)) "🛡️ Bloqueio de anúncios: ligado ($blocked bloqueados)" else "🛡️ Bloqueio de anúncios: desligado"),
            "🌐 Abrir no Chrome", "🗑️ Apagar histórico e cookies",
        )
        AlertDialog.Builder(this).setItems(items.toTypedArray()) { _, i ->
            when (i) {
                0 -> askLumin(t)
                1 -> Toast.makeText(this, if (BrowserStore.toggleBookmark(this, t.title, url)) "Adicionado aos favoritos ★" else "Removido", Toast.LENGTH_SHORT).show()
                2 -> pickFrom("Favoritos", BrowserStore.bookmarks(this))
                3 -> pickFrom("Histórico", BrowserStore.history(this).take(60))
                4 -> startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url), "Partilhar"))
                5 -> if (url.startsWith("http")) load("https://translate.google.com/translate?sl=auto&tl=pt&u=" + URLEncoder.encode(url, "UTF-8"))
                6 -> {
                    t.desktop = !t.desktop
                    val ua = WebSettings.getDefaultUserAgent(this).replace("; wv", "")
                    t.web.settings.userAgentString = if (t.desktop) "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36" else ua
                    t.web.settings.useWideViewPort = true
                    t.web.reload()
                }
                7 -> AlertDialog.Builder(this).setTitle("Motor de pesquisa")
                    .setItems(BrowserStore.ENGINES.map { it.name }.toTypedArray()) { _, j -> BrowserStore.setEngine(this, BrowserStore.ENGINES[j].id) }.show()
                8 -> { BrowserStore.setAdblock(this, !BrowserStore.adblock(this)); t.web.reload() }
                9 -> runCatching {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage("com.android.chrome"))
                }.onFailure { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                10 -> {
                    BrowserStore.clearHistory(this)
                    CookieManager.getInstance().removeAllCookies(null)
                    tabs.forEach { it.web.clearCache(true); it.web.clearHistory() }
                    Toast.makeText(this, "Histórico e cookies apagados.", Toast.LENGTH_SHORT).show()
                }
            }
        }.show()
    }

    private fun pickFrom(title: String, list: List<Pair<String, String>>) {
        if (list.isEmpty()) { Toast.makeText(this, "Ainda está vazio.", Toast.LENGTH_SHORT).show(); return }
        AlertDialog.Builder(this).setTitle(title)
            .setItems(list.map { it.first.ifBlank { it.second }.take(60) }.toTypedArray()) { _, i -> load(list[i].second) }.show()
    }

    /** Envia o texto da página para o chat do LUMIN (resumo/perguntas). */
    private fun askLumin(t: Tab) {
        t.web.evaluateJavascript("(function(){return (document.title||'')+'\\n'+(document.body?document.body.innerText:'').slice(0,1500)})()") { raw ->
            val text = runCatching { org.json.JSONTokener(raw).nextValue() as String }.getOrDefault("")
            if (text.isBlank()) { Toast.makeText(this, "Não consegui ler esta página.", Toast.LENGTH_SHORT).show(); return@evaluateJavascript }
            startActivity(Intent(this, MainActivity::class.java).setAction("pt.lumin.ASK")
                .putExtra("k", BrowserStore.askKey(this))
                .putExtra("q", "Resume em poucas frases esta página:\n$text")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        }
    }

    override fun onPause() { super.onPause(); CookieManager.getInstance().flush() }

    override fun onDestroy() {
        tabs.forEach { runCatching { (it.web.parent as? ViewGroup)?.removeView(it.web); it.web.destroy() } }
        super.onDestroy()
    }
}

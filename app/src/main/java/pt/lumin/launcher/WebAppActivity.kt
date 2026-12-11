package pt.lumin.launcher

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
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
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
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

/**
 * Apps web LUMIN em modo app (LUMIN AI, Webcraft…): ecrã inteiro, sessão guardada,
 * anexos, microfone/câmara, downloads. Logins Google abrem no Chrome (o Google bloqueia WebViews).
 */
class WebAppActivity : ComponentActivity() {

    companion object {
        private const val EXTRA_URL = "url"
        private const val EXTRA_TITLE = "title"

        fun open(ctx: Context, url: String, title: String) {
            ctx.startActivity(
                Intent(ctx, WebAppActivity::class.java)
                    .putExtra(EXTRA_URL, url).putExtra(EXTRA_TITLE, title)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }

        /** Domínios das apps LUMIN que abrem integradas. */
        fun isLuminWebApp(url: String): Boolean {
            val host = runCatching { Uri.parse(url).host.orEmpty() }.getOrDefault("")
            return host.endsWith("elaborate-begonia-9d097b.netlify.app")
        }
    }

    private lateinit var web: WebView
    private lateinit var progress: ProgressBar
    private lateinit var titleView: TextView
    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private var pendingPermission: PermissionRequest? = null

    private val pickFiles = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val cb = fileCallback ?: return@registerForActivityResult
        fileCallback = null
        cb.onReceiveValue(if (r.resultCode == Activity.RESULT_OK) WebChromeClient.FileChooserParams.parseResult(r.resultCode, r.data) ?: r.data?.clipData?.let { c -> Array(c.itemCount) { c.getItemAt(it).uri } } else null)
    }

    private val askPerms = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        val req = pendingPermission ?: return@registerForActivityResult
        pendingPermission = null
        val ok = req.resources.filter { r ->
            when (r) {
                PermissionRequest.RESOURCE_AUDIO_CAPTURE -> res[Manifest.permission.RECORD_AUDIO] == true || has(Manifest.permission.RECORD_AUDIO)
                PermissionRequest.RESOURCE_VIDEO_CAPTURE -> res[Manifest.permission.CAMERA] == true || has(Manifest.permission.CAMERA)
                else -> false
            }
        }
        if (ok.isEmpty()) req.deny() else req.grant(ok.toTypedArray())
    }

    private fun has(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

    private val bg = Color.parseColor("#07070B")

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        val url = intent.getStringExtra(EXTRA_URL) ?: run { finish(); return }
        val title = intent.getStringExtra(EXTRA_TITLE) ?: "LUMIN"
        val syne = runCatching { ResourcesCompat.getFont(this, R.font.syne) }.getOrNull()
        val dp = resources.displayMetrics.density

        // ---- barra LUMIN ----
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(bg)
            setPadding((8 * dp).toInt(), (6 * dp).toInt(), (8 * dp).toInt(), (6 * dp).toInt())
        }
        fun chip(text: String, onClick: () -> Unit) = TextView(this).apply {
            this.text = text
            textSize = 18f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            val s = (40 * dp).toInt()
            layoutParams = LinearLayout.LayoutParams(s, s)
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.parseColor("#1B1B24")) }
            setOnClickListener { onClick() }
        }
        val dot = View(this).apply {
            val s = (10 * dp).toInt()
            layoutParams = LinearLayout.LayoutParams(s, s).apply { marginStart = (12 * dp).toInt(); marginEnd = (8 * dp).toInt() }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                colors = intArrayOf(Color.parseColor("#B8A6FF"), Color.parseColor("#E8C77A"))
                gradientType = GradientDrawable.LINEAR_GRADIENT
            }
        }
        titleView = TextView(this).apply {
            text = title
            textSize = 17f
            setTextColor(Color.WHITE)
            typeface = syne ?: Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            maxLines = 1
        }
        val badge = TextView(this).apply {
            text = "EXCLUSIVO"
            textSize = 9f
            letterSpacing = 0.15f
            setTextColor(Color.parseColor("#E8C77A"))
            setPadding((8 * dp).toInt(), (3 * dp).toInt(), (8 * dp).toInt(), (3 * dp).toInt())
            background = GradientDrawable().apply {
                cornerRadius = 20 * dp
                setStroke((1 * dp).toInt(), Color.parseColor("#80E8C77A"))
            }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = (8 * dp).toInt() }
        }
        bar.addView(chip("✕") { finish() })
        bar.addView(dot)
        bar.addView(titleView)
        bar.addView(badge)
        bar.addView(chip("↻") { web.reload() })

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progressTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#B8A6FF"))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (3 * dp).toInt())
        }

        web = WebView(this).apply {
            setBackgroundColor(bg)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        with(web.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
            loadWithOverviewMode = true
            useWideViewPort = true
            allowFileAccess = false
            cacheMode = WebSettings.LOAD_DEFAULT
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            setSupportMultipleWindows(false)
            userAgentString = userAgentString.replace("; wv", "") + " LUMINLauncher/4"
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)

        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean = route(req.url)
            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) { progress.visibility = View.VISIBLE }
            override fun onPageFinished(view: WebView, url: String?) {
                progress.visibility = View.GONE
                CookieManager.getInstance().flush()
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, p: Int) { progress.progress = p }
            override fun onReceivedTitle(view: WebView, t: String?) {
                if (!t.isNullOrBlank() && !t.startsWith("http")) titleView.text = t.take(40)
            }
            override fun onShowFileChooser(v: WebView, cb: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
                fileCallback?.onReceiveValue(null)
                fileCallback = cb
                val i = runCatching { params.createIntent() }.getOrNull()
                    ?: Intent(Intent.ACTION_GET_CONTENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE)
                if (params.mode == FileChooserParams.MODE_OPEN_MULTIPLE) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                return runCatching { pickFiles.launch(i); true }.getOrElse { fileCallback = null; false }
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
                    if (need.all { has(it) }) request.grant(request.resources)
                    else { pendingPermission = request; askPerms.launch(need.toTypedArray()) }
                }
            }
        }
        web.setDownloadListener { dUrl, ua, cd, mime, _ ->
            runCatching {
                if (dUrl.startsWith("blob:") || dUrl.startsWith("data:")) {
                    Toast.makeText(this, "Usa o botão Partilhar dentro da app para guardar este ficheiro.", Toast.LENGTH_LONG).show()
                    return@runCatching
                }
                val name = URLUtil.guessFileName(dUrl, cd, mime)
                val r = DownloadManager.Request(Uri.parse(dUrl))
                    .setMimeType(mime)
                    .addRequestHeader("User-Agent", ua)
                    .addRequestHeader("Cookie", CookieManager.getInstance().getCookie(dUrl) ?: "")
                    .setTitle(name)
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
                (getSystemService(DOWNLOAD_SERVICE) as DownloadManager).enqueue(r)
                Toast.makeText(this, "A descarregar $name", Toast.LENGTH_SHORT).show()
            }
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            addView(bar)
            addView(progress)
            addView(web)
        }
        val frame = FrameLayout(this).apply { addView(root) }
        ViewCompat.setOnApplyWindowInsetsListener(frame) { v, insets ->
            val s = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            v.setPadding(0, s.top, 0, s.bottom)
            insets
        }
        setContentView(frame)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { if (web.canGoBack()) web.goBack() else finish() }
        })

        if (savedInstanceState != null) web.restoreState(savedInstanceState) else web.loadUrl(url)
    }

    /** true = tratado fora da WebView. */
    private fun route(u: Uri): Boolean {
        val scheme = u.scheme.orEmpty()
        val host = u.host.orEmpty()
        return when {
            scheme == "intent" -> {
                runCatching {
                    val i = Intent.parseUri(u.toString(), Intent.URI_INTENT_SCHEME)
                    runCatching { startActivity(i) }.getOrElse {
                        i.getStringExtra("browser_fallback_url")?.let { f -> web.loadUrl(f) }
                    }
                }
                true
            }
            scheme != "http" && scheme != "https" -> {
                runCatching { startActivity(Intent(Intent.ACTION_VIEW, u)) }
                true
            }
            // O Google não deixa fazer login dentro de WebViews → abre no Chrome
            host.endsWith("accounts.google.com") || host.endsWith("appleid.apple.com") -> {
                runCatching {
                    androidx.browser.customtabs.CustomTabsIntent.Builder().build().launchUrl(this, u)
                }
                true
            }
            host.endsWith("play.google.com") || host.endsWith("wa.me") || host.endsWith("api.whatsapp.com") -> {
                runCatching { startActivity(Intent(Intent.ACTION_VIEW, u)) }
                true
            }
            else -> false
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (::web.isInitialized) web.saveState(outState)
    }

    override fun onPause() {
        super.onPause()
        CookieManager.getInstance().flush()
    }

    override fun onDestroy() {
        if (::web.isInitialized) {
            (web.parent as? ViewGroup)?.removeView(web)
            web.destroy()
        }
        super.onDestroy()
    }
}

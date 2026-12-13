package pt.lumin.launcher.ui

import pt.lumin.launcher.norm
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Brush
import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.speech.RecognizerIntent
import androidx.compose.ui.draw.scale
import pt.lumin.launcher.hasPerm
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pt.lumin.launcher.AppEntry
import pt.lumin.launcher.AppRepo
import pt.lumin.launcher.ApkAsset
import pt.lumin.launcher.Cat
import pt.lumin.launcher.Catalog
import pt.lumin.launcher.LauncherViewModel
import pt.lumin.launcher.LeadState
import pt.lumin.launcher.ReleaseRepo
import pt.lumin.launcher.Screen
import pt.lumin.launcher.Service
import pt.lumin.launcher.start

// ---------- Ações sobre um serviço (partilhadas pelo Hub, Home e Chat) ----------

/** Abre um site no Chrome dentro da app (Custom Tabs): suporta logins Google, pagamentos e PWAs. */
fun openWeb(ctx: android.content.Context, vm: LauncherViewModel, url: String, title: String) {
    if (pt.lumin.launcher.WebAppActivity.isLuminWebApp(url)) {
        pt.lumin.launcher.WebAppActivity.open(ctx, url, title)
        return
    }
    if (pt.lumin.launcher.BrowserStore.preferLumin(ctx) && !url.contains("luminai.pt") && !url.contains("netlify.app")) {
        pt.lumin.launcher.LuminBrowserActivity.open(ctx, url)
        return
    }
    runCatching {
        val colors = androidx.browser.customtabs.CustomTabColorSchemeParams.Builder()
            .setToolbarColor(android.graphics.Color.parseColor("#07070B"))
            .setNavigationBarColor(android.graphics.Color.parseColor("#07070B"))
            .build()
        androidx.browser.customtabs.CustomTabsIntent.Builder()
            .setDefaultColorSchemeParams(colors)
            .setColorScheme(androidx.browser.customtabs.CustomTabsIntent.COLOR_SCHEME_DARK)
            .setShowTitle(true)
            .setUrlBarHidingEnabled(true)
            .build()
            .launchUrl(ctx, Uri.parse(url))
    }.onFailure { vm.go(Screen.Web(url, title)) }
}

fun openService(ctx: android.content.Context, vm: LauncherViewModel, s: Service) {
    vm.logService(s)
    val installed = Catalog.installed(s, vm.apps.value)
    when {
        s.id == "_notif" -> pt.lumin.launcher.NotificationStore.openSettings(ctx)
        s.id == "_assist" -> pt.lumin.launcher.Roles.assistantSettings(ctx)
        s.id == "poupar" -> vm.go(Screen.Poupar)
        s.id == "control" -> vm.go(Screen.Control)
        s.id == "kids" -> vm.go(Screen.Story)
        s.id == "browser" -> pt.lumin.launcher.LuminBrowserActivity.open(ctx)
        Catalog.studioView(s.id) != null -> pt.lumin.launcher.StudioActivity.open(ctx, Catalog.studioView(s.id)!!.ifEmpty { null })
        installed != null -> AppRepo.launch(ctx, installed)
        s.url != null -> openWeb(ctx, vm, s.url, s.name)
        Catalog.asset(s, vm.assets.value) != null -> installAsset(ctx, Catalog.asset(s, vm.assets.value)!!)
        else -> { vm.loadAssets(); vm.go(Screen.Hub) }
    }
}

fun installAsset(ctx: android.content.Context, a: ApkAsset) {
    val ok = ReleaseRepo.download(ctx, a)
    Toast.makeText(
        ctx,
        if (ok) "A descarregar ${a.name}… Toca na notificação quando terminar para instalar." else "A abrir o download no browser…",
        Toast.LENGTH_LONG
    ).show()
}

/**
 * Microfone do LUMIN: reconhecimento de voz dentro da app (sem o ecrã do Google).
 * Usa a internet quando existe (melhor qualidade) e só pede o modo offline se não houver ligação.
 */
@Composable
fun rememberVoiceInput(onText: (String) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    var active by remember { mutableStateOf(false) }
    var partial by remember { mutableStateOf("") }
    var level by remember { mutableStateOf(0f) }
    val recRef = remember { arrayOfNulls<android.speech.SpeechRecognizer>(1) }
    val latest = androidx.compose.runtime.rememberUpdatedState(onText)

    fun stop() { runCatching { recRef[0]?.cancel(); recRef[0]?.destroy() }; recRef[0] = null; active = false; partial = ""; level = 0f }

    fun begin() {
        if (!android.speech.SpeechRecognizer.isRecognitionAvailable(ctx)) {
            Toast.makeText(ctx, "Este telemóvel não tem reconhecimento de voz. Instala/ativa os «Serviços de voz da Google».", Toast.LENGTH_LONG).show(); return
        }
        runCatching { recRef[0]?.destroy() }
        val rec = android.speech.SpeechRecognizer.createSpeechRecognizer(ctx)
        recRef[0] = rec
        val online = runCatching {
            val cm = ctx.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
            cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        }.getOrDefault(true)
        rec.setRecognitionListener(object : android.speech.RecognitionListener {
            override fun onReadyForSpeech(p: android.os.Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rms: Float) { level = ((rms + 2f) / 12f).coerceIn(0f, 1f) }
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(t: Int, b: android.os.Bundle?) {}
            override fun onPartialResults(b: android.os.Bundle?) {
                partial = b?.getStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            }
            override fun onResults(b: android.os.Bundle?) {
                val t = b?.getStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                stop()
                if (t.isNotBlank()) latest.value(t)
            }
            override fun onError(e: Int) {
                stop()
                val msg = when (e) {
                    android.speech.SpeechRecognizer.ERROR_NO_MATCH, android.speech.SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Não percebi nada — tenta outra vez 🎙️"
                    android.speech.SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Preciso da permissão do microfone."
                    android.speech.SpeechRecognizer.ERROR_NETWORK, android.speech.SpeechRecognizer.ERROR_NETWORK_TIMEOUT, android.speech.SpeechRecognizer.ERROR_SERVER ->
                        "Sem ligação para reconhecer a voz. Liga a internet ou descarrega o português offline nos serviços de voz da Google."
                    13, 12 -> "O português offline não está instalado. Liga a internet ou instala-o nos serviços de voz da Google."
                    else -> "O reconhecimento de voz falhou (código $e). Tenta outra vez."
                }
                Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
            }
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-PT")
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, !online)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1400L)
        partial = ""; active = true
        runCatching { rec.startListening(i) }.onFailure { stop() }
    }

    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) begin() else Toast.makeText(ctx, "Sem microfone não consigo ouvir-te.", Toast.LENGTH_LONG).show()
    }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { stop() } }

    if (active) androidx.compose.ui.window.Dialog(onDismissRequest = { stop() }) {
        Column(
            Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(26.dp)).background(Color(0xFF14110C))
                .padding(24.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(120.dp).scale(1f + level * 0.35f).clip(androidx.compose.foundation.shape.CircleShape)
                        .background(androidx.compose.ui.graphics.Brush.radialGradient(listOf(Accent.copy(alpha = 0.5f), Color.Transparent)))
                )
                LuminOrb(72.dp, active = true) {}
            }
            Text("A ouvir…", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
            Text(partial.ifBlank { "Diz o que precisas 🎙️" }, color = Color.White.copy(alpha = if (partial.isBlank()) 0.5f else 0.9f),
                fontSize = 15.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
            Text("Cancelar", color = Accent, fontSize = 14.sp, modifier = Modifier.padding(top = 14.dp).clickable { stop() }.padding(8.dp))
        }
    }

    return {
        if (!hasPerm(ctx, android.Manifest.permission.RECORD_AUDIO)) askMic.launch(android.Manifest.permission.RECORD_AUDIO) else begin()
    }
}

// ---------------- Hub de serviços ----------------

@Composable
fun HubScreen(vm: LauncherViewModel) {
    val ctx = LocalContext.current
    val apps by vm.apps.collectAsStateWithLifecycle()
    val assets by vm.assets.collectAsStateWithLifecycle()
    val loading by vm.assetsLoading.collectAsStateWithLifecycle()
    var business by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (pt.lumin.launcher.BuildConfig.FIN) vm.loadAssets() }

    val visible = Catalog.all.filter { (it.cat == Cat.EMPRESAS) == business }
    val grouped = visible.groupBy { it.cat }

    Column(Modifier.fillMaxSize()) {
        TopBar("Serviços LUMIN", onBack = { vm.back() }) {
            Text(
                if (vm.session.collectAsStateWithLifecycle().value != null) "👤" else "Entrar",
                color = Accent, fontSize = 13.sp, fontFamily = Mono,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { vm.go(Screen.Account) }.padding(8.dp)
            )
            if (loading) CircularProgressIndicator(Modifier.size(20.dp).padding(end = 4.dp), color = Accent, strokeWidth = 2.dp)
            IconButton(onClick = { vm.loadAssets(force = true) }) { Icon(Icons.Filled.Refresh, "Atualizar", tint = TextDim) }
        }
        Row(Modifier.padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(false to "Para ti", true to "Para empresas").forEach { (b, label) ->
                FilterChip(
                    selected = business == b,
                    onClick = { business = b },
                    label = { Text(label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Accent, selectedLabelColor = Color.Black,
                        labelColor = Color.White
                    )
                )
            }
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp, 8.dp, 14.dp, 30.dp)) {
            grouped.forEach { (cat, list) ->
                item(key = "h_" + cat.name) {
                    Text(
                        cat.title, color = Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 14.dp, bottom = 6.dp)
                    )
                }
                items(list, key = { it.id }) { s ->
                    ServiceCard(
                        s = s,
                        installed = Catalog.installed(s, apps),
                        asset = Catalog.asset(s, assets),
                        onOpen = { openService(ctx, vm, s) },
                        onWeb = { s.url?.let { openWeb(ctx, vm, it, s.name) } },
                        onInstall = { a -> installAsset(ctx, a) }
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }
            val extras = Catalog.extras(assets)
            if (!business && extras.isNotEmpty()) {
                item(key = "h_extras") {
                    Column(Modifier.padding(top = 18.dp, bottom = 6.dp)) {
                        Text("✨ NOVAS APPS LUMIN", color = Gold, fontSize = 12.sp, fontFamily = Mono, fontWeight = FontWeight.Bold)
                        Text("Acabadas de sair — chegam aqui sozinhas.", color = TextDim, fontSize = 12.sp)
                    }
                }
                items(extras, key = { "x_" + it.name }) { a ->
                    val pretty = Catalog.prettyName(a.name)
                    val inst = apps.firstOrNull { norm(it.label).contains(norm(pretty)) }
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Surface1)
                            .border(1.dp, Gold.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.size(44.dp).clip(RoundedCornerShape(14.dp))
                                .background(Brush.linearGradient(listOf(Accent, Gold))),
                            contentAlignment = Alignment.Center
                        ) { Text(pretty.take(1), color = Color.Black, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
                        Spacer(Modifier.size(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(pretty, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                listOfNotNull(a.version?.let { "v$it" }, "%.0f MB".format(a.sizeMb), "EXCLUSIVO LUMIN").joinToString(" · "),
                                color = TextDim, fontSize = 11.sp, fontFamily = Mono
                            )
                        }
                        Text(
                            if (inst != null) "Abrir" else "Instalar",
                            color = Color.Black, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(CircleShape).background(if (inst != null) Accent else Gold)
                                .clickable { if (inst != null) AppRepo.launch(ctx, inst) else installAsset(ctx, a) }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
            item {
                Text(
                    "Apps em versão Beta estão em teste. Mais em luminai.pt",
                    color = TextDim, fontSize = 11.sp, modifier = Modifier.padding(top = 12.dp)
                )
            }
        }
    }
}

@Composable
private fun ServiceCard(
    s: Service,
    installed: AppEntry?,
    asset: ApkAsset?,
    onOpen: () -> Unit,
    onWeb: () -> Unit,
    onInstall: (ApkAsset) -> Unit,
) {
    val ctx = LocalContext.current
    val localVersion = installed?.let { ReleaseRepo.installedVersion(ctx, it.pkg) }
    val update = asset != null && installed != null && ReleaseRepo.isNewer(asset.version, localVersion)

    val style = pt.lumin.launcher.ui.LocalLook.current.style
    val shape = RoundedCornerShape(if (style == pt.lumin.launcher.LuminStyle.CALM) 18.dp else 24.dp)
    val exclusive = s.apk != null || s.id in setOf("poupar", "luminai", "webcraft", "agentes", "jarvis")
    Column(
        Modifier
            .fillMaxWidth()
            .then(
                when (style) {
                    pt.lumin.launcher.LuminStyle.GLASS -> Modifier.glass(shape)
                    else -> Modifier.clip(shape).background(Surface1)
                        .border(1.dp, Accent.copy(alpha = if (s.id == "poupar") 0.5f else 0.12f), shape)
                }
            )
            .then(if (s.id == "poupar") Modifier.border(1.dp, Gold.copy(alpha = 0.6f), shape) else Modifier)
            .clickable(enabled = !s.soon, onClick = onOpen)
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(16.dp))
                    .background(
                        if (exclusive) Brush.linearGradient(listOf(Accent.copy(alpha = 0.45f), Gold.copy(alpha = 0.30f)))
                        else Brush.linearGradient(listOf(Surface2, Surface2))
                    ),
                contentAlignment = Alignment.Center
            ) { Text(s.emoji, fontSize = 22.sp) }
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (s.beta) Tag("Beta")
                    if (s.soon) Tag("Brevemente")
                    if (installed != null) Tag("Instalada", Accent)
                }
                if (exclusive && !s.soon) Text(
                    "EXCLUSIVO LUMIN", color = Gold, fontSize = 9.sp, fontFamily = Mono, letterSpacing = 1.5.sp,
                    modifier = Modifier.padding(top = 1.dp, bottom = 2.dp)
                )
                Text(s.desc, color = TextDim, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (!s.soon) {
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    s.id == "poupar" -> PrimaryBtn("Pedir poupança grátis", onOpen)
                    installed != null -> {
                        PrimaryBtn("Abrir", onOpen)
                        if (update && asset != null) SecondaryBtn("Atualizar · v${asset.version}") { onInstall(asset) }
                    }
                    asset != null -> {
                        PrimaryBtn("Instalar · ${"%.0f".format(maxOf(1.0, asset.sizeMb))} MB") { onInstall(asset) }
                        if (s.url != null) SecondaryBtn("Usar na web", onWeb)
                    }
                    s.url != null -> PrimaryBtn("Abrir", onWeb)
                    else -> Text("Disponível em breve", color = TextDim, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun Tag(text: String, color: Color = TextDim) {
    Text(
        text, color = color, fontSize = 10.sp,
        modifier = Modifier
            .padding(start = 6.dp)
            .border(1.dp, color.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
            .padding(horizontal = 6.dp, vertical = 1.dp)
    )
}

@Composable
private fun PrimaryBtn(text: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = Accent),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
    ) { Text(text, color = Color.Black, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun SecondaryBtn(text: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        border = androidx.compose.foundation.BorderStroke(1.dp, Accent.copy(alpha = 0.4f)),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
    ) { Text(text, color = Accent, fontSize = 13.sp) }
}

// ---------------- Web dentro da app ----------------

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebScreen(vm: LauncherViewModel, url: String, title: String) {
    val ctx = LocalContext.current
    var progress by remember { mutableIntStateOf(0) }
    var pageTitle by remember { mutableStateOf(title) }
    val web = remember {
        WebView(ctx).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            setBackgroundColor(android.graphics.Color.parseColor("#07070B"))
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val u = request.url
                    return if (u.scheme == "http" || u.scheme == "https") false
                    else {
                        start(ctx, Intent(Intent.ACTION_VIEW, u))
                        true
                    }
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView, newProgress: Int) {
                    progress = newProgress
                }
                override fun onReceivedTitle(view: WebView, t: String?) {
                    if (!t.isNullOrBlank() && !t.startsWith("http")) pageTitle = t
                }
            }
            setDownloadListener { dUrl, _, contentDisposition, mime, _ ->
                runCatching {
                    val name = URLUtil.guessFileName(dUrl, contentDisposition, mime)
                    val req = DownloadManager.Request(Uri.parse(dUrl))
                        .setTitle(name)
                        .setMimeType(mime)
                        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                        .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
                    ctx.getSystemService(DownloadManager::class.java).enqueue(req)
                    Toast.makeText(ctx, "A descarregar $name…", Toast.LENGTH_SHORT).show()
                }.onFailure { start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(dUrl))) }
            }
            loadUrl(url)
        }
    }
    DisposableEffect(Unit) { onDispose { web.stopLoading(); web.destroy() } }
    BackHandler { if (web.canGoBack()) web.goBack() else vm.back() }

    Column(Modifier.fillMaxSize()) {
        TopBar(pageTitle, onBack = { vm.back() }) {
            IconButton(onClick = { start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(web.url ?: url))) }) {
                Icon(Icons.Filled.Share, "Abrir no browser", tint = TextDim)
            }
        }
        if (progress in 1..99) {
            LinearProgressIndicator(
                progress = { progress / 100f }, modifier = Modifier.fillMaxWidth().height(2.dp),
                color = Accent, trackColor = Color.Transparent
            )
        }
        AndroidView(factory = { web }, modifier = Modifier.fillMaxSize())
    }
}

// ---------------- Poupar na fatura (lead para a Soluções Diferentes) ----------------

@Composable
fun PouparScreen(vm: LauncherViewModel) {
    val state by vm.lead.collectAsStateWithLifecycle()
    var tipo by remember { mutableStateOf("Luz") }
    var operador by remember { mutableStateOf("") }
    var valor by remember { mutableStateOf("") }
    var nome by remember { mutableStateOf(vm.userName.value) }
    var telefone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf(vm.session.value?.email ?: "") }
    var consent by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { vm.resetLead() } }

    val phoneOk = telefone.count { it.isDigit() } >= 9
    val canSend = nome.isNotBlank() && phoneOk && consent && state != LeadState.Sending

    Column(Modifier.fillMaxSize()) {
        TopBar("Poupar na fatura", onBack = { vm.back() })
        if (state == LeadState.Ok) {
            Column(
                Modifier.fillMaxSize().padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("✅", fontSize = 56.sp)
                Spacer(Modifier.height(12.dp))
                Text("Pedido recebido!", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Um especialista da Soluções Diferentes vai ligar-te para mostrar quanto podes poupar. Sem compromisso.",
                    color = TextDim, fontSize = 14.sp
                )
                Spacer(Modifier.height(20.dp))
                PrimaryBtn("Voltar ao início") { vm.goHome() }
            }
            return
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "Diz-nos o que pagas hoje e um especialista da Soluções Diferentes compara por ti os tarifários " +
                    "da MEO, NOS, Vodafone, DIGI, Endesa, Iberdrola e outras. É grátis.",
                color = TextDim, fontSize = 14.sp
            )
            Text("O que queres baixar?", color = Color.White, fontWeight = FontWeight.SemiBold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("Luz", "Gás", "Luz + Gás", "Internet / TV", "Telemóvel", "Tudo")) { t ->
                    FilterChip(
                        selected = tipo == t, onClick = { tipo = t }, label = { Text(t) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Accent, selectedLabelColor = Color.Black, labelColor = Color.White
                        )
                    )
                }
            }
            SearchField(operador, { operador = it }, "Operador/fornecedor atual (opcional)")
            SearchField(valor, { valor = it.filter { c -> c.isDigit() || c == ',' || c == '.' } }, "Quanto pagas por mês? (€, opcional)",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            SearchField(nome, { nome = it }, "O teu nome *")
            SearchField(telefone, { telefone = it }, "Telemóvel *",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
            SearchField(email, { email = it }, "Email (opcional)",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { consent = !consent }) {
                Checkbox(
                    checked = consent, onCheckedChange = { consent = it },
                    colors = CheckboxDefaults.colors(checkedColor = Accent, checkmarkColor = Color.Black)
                )
                Text(
                    "Aceito ser contactado pela Soluções Diferentes / LUMIN AI sobre este pedido.",
                    color = TextDim, fontSize = 12.sp
                )
            }
            if (state == LeadState.Error) {
                Text("Não foi possível enviar agora. Verifica a internet e tenta outra vez.", color = Color(0xFFFF8A8A), fontSize = 13.sp)
            }
            Button(
                onClick = {
                    vm.sendLead(
                        mapOf(
                            "nome" to nome.trim(),
                            "telefone" to telefone.trim(),
                            "email" to email.trim(),
                            "empresa" to "",
                            "problema" to "Poupar na fatura: $tipo",
                            "objetivo" to buildString {
                                append("Pedido via LUMIN Launcher")
                                vm.leadNote.value?.let { append(" · ").append(it) }
                                if (operador.isNotBlank()) append(" · Atual: ").append(operador.trim())
                                if (valor.isNotBlank()) append(" · Paga ~").append(valor.trim()).append("€/mês")
                            },
                            "resultado" to "",
                            "form" to "lumin_launcher_poupar",
                        )
                    )
                },
                enabled = canSend,
                colors = ButtonDefaults.buttonColors(containerColor = Accent, disabledContainerColor = Surface2),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Text(
                    if (state == LeadState.Sending) "A enviar…" else "Quero poupar",
                    color = if (canSend) Color.Black else TextDim, fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(30.dp))
        }
    }
}

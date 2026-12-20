package pt.lumin.launcher

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext

sealed interface Screen {
    data object Customize : Screen
    data object Account : Screen
    data object Wallpapers : Screen
    data object EditHome : Screen
    data object VoiceCall : Screen
    data object Control : Screen
    data object Story : Screen
    data object Home : Screen
    data object Drawer : Screen
    data object Dialer : Screen
    data object Contacts : Screen
    data object Messages : Screen
    data class Thread(val key: String) : Screen
    data object Chat : Screen
    data object Hub : Screen
    data object Poupar : Screen
    data class Web(val url: String, val title: String) : Screen
}

data class ChatMsg(
    val fromUser: Boolean,
    val text: String,
    val serviceId: String? = null,
    /** Caminho/Uri de uma imagem anexada ou gerada. */
    val image: String? = null,
    val generated: Boolean = false,
    /** Prompt e contexto usados (para "Outra versão"). */
    val prompt: String? = null,
    val style: ImgStyle? = null,
    /** Resultados de pesquisa de imagens livres. */
    val gallery: List<FreeImage> = emptyList(),
    /** Gerada no próprio telemóvel (motor local). */
    val local: Boolean = false,
    /** Falhou: mostra botão para tentar outra vez. */
    val retry: Boolean = false,
)

sealed interface LeadState {
    data object Idle : LeadState
    data object Sending : LeadState
    data object Ok : LeadState
    data object Error : LeadState
}

class LauncherViewModel(app: Application) : AndroidViewModel(app) {

    val brain = LuminBrain(app, viewModelScope)
    val speaker = Speaker(app)

    private val _screen = MutableStateFlow<Screen>(Screen.Home)
    val screen = _screen.asStateFlow()
    private var previous: Screen = Screen.Home

    /** Todas as apps instaladas (incluindo ocultas). */
    val allApps = MutableStateFlow<List<AppEntry>>(emptyList())
    /** Apps visíveis (sem as ocultas). */
    val apps = MutableStateFlow<List<AppEntry>>(emptyList())
    val hidden = MutableStateFlow(LookStore.hidden(app))
    val look = MutableStateFlow(LookStore.load(app))
    val news = MutableStateFlow<List<News>>(emptyList())
    val widgetIds = MutableStateFlow(Widgets.ids(app))
    val requestWidgetPicker = MutableStateFlow(false)

    // ---------- Conta LUMIN ----------
    val session = MutableStateFlow(LuminAccount.load(app))
    val history = MutableStateFlow<List<HistoryItem>>(emptyList())
    val authBusy = MutableStateFlow(false)
    val authMsg = MutableStateFlow<String?>(null)

    fun signIn(email: String, password: String) = auth { LuminAccount.signIn(getApplication(), email, password) }

    fun signUp(email: String, password: String, name: String) = auth {
        LuminAccount.signUp(getApplication(), email, password, name.ifBlank { userName.value })
    }

    private fun auth(block: () -> AuthResult) {
        if (authBusy.value) return
        viewModelScope.launch {
            authBusy.value = true; authMsg.value = null
            when (val r = withContext(Dispatchers.IO) { block() }) {
                is AuthResult.Ok -> {
                    session.value = r.session
                    withContext(Dispatchers.IO) {
                        val remote = LuminAccount.displayName(getApplication())
                        if (remote != null && userName.value.isBlank()) saveProfileName(remote)
                        LuminAccount.upsertAccount(getApplication(), userName.value.ifBlank { remote })
                    }
                    loadHistory()
                }
                AuthResult.NeedsConfirmation -> authMsg.value = "Conta criada! Enviámos um email de confirmação — abre-o e depois entra aqui."
                is AuthResult.Fail -> authMsg.value = r.msg
            }
            authBusy.value = false
        }
    }

    private fun saveProfileName(n: String) {
        userName.value = n
        prefs.edit().putString("user_name", n).apply()
    }

    fun recover(email: String) {
        viewModelScope.launch {
            authBusy.value = true
            val ok = withContext(Dispatchers.IO) { LuminAccount.recover(email) }
            authMsg.value = if (ok) "Se o email tiver conta, recebes um link para mudar a password." else "Não foi possível enviar agora."
            authBusy.value = false
        }
    }

    fun signOut() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { LuminAccount.signOut(getApplication()) }
            session.value = null; history.value = emptyList()
        }
    }

    fun loadHistory() {
        if (session.value == null) return
        viewModelScope.launch {
            history.value = withContext(Dispatchers.IO) { LuminAccount.history(getApplication()) }
            session.value = LuminAccount.load(getApplication())
        }
    }

    fun logService(s: Service) {
        if (session.value == null || s.id.startsWith("_")) return
        viewModelScope.launch(Dispatchers.IO) { runCatching { LuminAccount.logService(getApplication(), s) } }
    }
    private var newsAt = 0L
    val contacts = MutableStateFlow<List<Contact>>(emptyList())
    val threads = MutableStateFlow<List<SmsThread>>(emptyList())
    val assets = MutableStateFlow<List<ApkAsset>>(emptyList())
    val assetsLoading = MutableStateFlow(false)
    val lead = MutableStateFlow<LeadState>(LeadState.Idle)
    val speakReplies = MutableStateFlow(false)
    val autoListen = MutableStateFlow(false)

    private val prefs = app.getSharedPreferences("lumin", android.content.Context.MODE_PRIVATE)

    /** Motor de imagem local (Stable Diffusion no telemóvel). */
    val imageEngine = ImageEngine(app, viewModelScope)
    /** true = usa o motor local quando estiver instalado; false = nuvem (rápido). */
    val useLocalImages = MutableStateFlow(prefs.getBoolean("img_local", false))
    private var localFails = 0
    fun setUseLocalImages(v: Boolean) { if (v) localFails = 0; useLocalImages.value = v; prefs.edit().putBoolean("img_local", v).apply() }
    val onboarded = MutableStateFlow(prefs.getBoolean("onboarded", false))
    val userName = MutableStateFlow(prefs.getString("user_name", "") ?: "")
    val city = MutableStateFlow(prefs.getString("city", "Porto") ?: "Porto")
    val weather = MutableStateFlow<Weather?>(null)
    val favs = MutableStateFlow<List<Contact>>(emptyList())
    private var weatherAt = 0L

    fun saveProfile(name: String, c: String) {
        userName.value = name.trim()
        city.value = c.trim().ifBlank { "Porto" }
        prefs.edit().putString("user_name", userName.value).putString("city", city.value).apply()
        weatherAt = 0L
        refreshWeather()
    }

    fun finishOnboarding() {
        prefs.edit().putBoolean("onboarded", true).apply()
        onboarded.value = true
        refreshWeather()
        loadFavorites()
    }

    fun restartOnboarding() {
        onboarded.value = false
    }

    fun refreshWeather(force: Boolean = false) {
        if (!force && System.currentTimeMillis() - weatherAt < 30 * 60_000 && weather.value != null) return
        weatherAt = System.currentTimeMillis()
        viewModelScope.launch {
            val w = withContext(Dispatchers.IO) { WeatherRepo.fetchHere(getApplication()) ?: WeatherRepo.fetch(city.value) }
            if (w != null) weather.value = w else weatherAt = 0L
        }
    }

    fun loadFavorites() {
        viewModelScope.launch { favs.value = withContext(Dispatchers.IO) { favorites(getApplication()) } }
    }

    /** Aberto pelo botão lateral / assistente: abre o chat já a ouvir. */
    fun assist() {
        go(Screen.Chat)
        autoListen.value = true
    }

    val chat = MutableStateFlow(
        listOf(
            ChatMsg(
                false,
                "Olá! Sou o LUMIN. 👋 Fala comigo por texto ou carrega no 🎤. Também faço coisas por ti: " +
                    "«abre o WhatsApp», «liga à Ana», «mensagem ao João: chego às 9»."
            )
        )
    )
    init {
        if (imageEngine.consumeCrash()) {
            setUseLocalImages(false)
            chat.value = chat.value + ChatMsg(false,
                "⚠️ A app fechou durante a última imagem local — o Stable Diffusion precisa de muita memória (≥ 8 GB de RAM). " +
                    "Desliguei o motor local: as imagens passam a ser feitas na nuvem, sem limites. Podes voltar a ligá-lo no cartão do 🎨.")
        }
    }
    val thinking = MutableStateFlow(false)
    /** Nota que o "Poupar" junta ao pedido (ex.: dados lidos de uma fatura). */
    val leadNote = MutableStateFlow<String?>(null)

    private val imgRe = Regex(
        "^(gera|gerar|cria|criar|desenha|desenhar|faz|fazer|imagina|mostra)(-me)?\\s+(uma?\\s+)?(imagem|foto|fotografia|desenho|ilustracao|logo|logotipo|wallpaper|poster|postal|cartao)\\s+(de\\s+|do\\s+|da\\s+|dos\\s+|das\\s+|com\\s+|para\\s+|sobre\\s+)?(.+)$"
    )

    /** Contexto escolhido no seletor 🎨 (null = deteta pelo pedido). */
    val imgStyle = MutableStateFlow<ImgStyle?>(null)

    private val searchRe = Regex("^(procura|pesquisa|busca|encontra|mostra)(-me)?\\s+(umas?\\s+|as\\s+|algumas\\s+)?(imagens|fotos|fotografias)\\s+(de\\s+|do\\s+|da\\s+|dos\\s+|das\\s+|com\\s+|sobre\\s+)?(.+)$")
    private val drawRe = Regex("^(desenha|pinta|ilustra)(-me)?\\s+(.{3,})$")
    private val thatRe = Regex("^(disso|isso|isto|disto|do que disseste|da resposta)$")

    fun searchImages(query: String) {
        if (thinking.value || query.isBlank()) return
        chat.value = chat.value + ChatMsg(true, "🔎 Imagens: $query")
        if (Safety.blocked(query)) { chat.value = chat.value + ChatMsg(false, Safety.REFUSAL); return }
        viewModelScope.launch {
            thinking.value = true
            val idx = chat.value.size
            chat.value = chat.value + ChatMsg(false, "A procurar imagens livres… 🔎")
            val res = withContext(Dispatchers.IO) { ImageSearch.search(query) }
            val list = chat.value.toMutableList()
            list[idx] = if (res.isEmpty()) ChatMsg(false, "Não encontrei imagens livres para «$query». Queres que eu gere uma? 🎨", prompt = query)
            else ChatMsg(false, "Encontrei ${res.size} imagens livres (Creative Commons) de «$query». Toca para ver, guardar ou partilhar.", gallery = res, prompt = query)
            chat.value = list
            thinking.value = false
        }
    }

    fun generateImage(prompt: String, echoUser: Boolean = true, forced: ImgStyle? = null) {
        if (thinking.value || prompt.isBlank()) return
        // "gera uma imagem disso" → usa o contexto da conversa
        var p = prompt.trim()
        if (thatRe.matches(norm(p))) {
            val last = chat.value.lastOrNull { !it.fromUser && it.image == null && it.gallery.isEmpty() && it.text.length > 10 }
            p = last?.text?.take(300) ?: p
        }
        val style = forced ?: imgStyle.value ?: ImgStyle.detect(norm(p))
        if (echoUser) chat.value = chat.value + ChatMsg(true, "${style.emoji} $p")
        if (Safety.blocked(p)) { chat.value = chat.value + ChatMsg(false, Safety.REFUSAL); return }
        val ramOk = imageEngine.ramOk()
        val local = false // motor de difusão suspenso até validação ABI protobuf
        viewModelScope.launch {
            if (useLocalImages.value && imageEngine.state.value is EngineState.Ready && !ramOk)
                chat.value = chat.value + ChatMsg(false, "ℹ️ Este telemóvel tem pouca RAM (%.0f GB) para o Stable Diffusion local — uso a nuvem.".format(Device.ramGb(getApplication())))
            thinking.value = true
            val idx = chat.value.size
            chat.value = chat.value + ChatMsg(false, if (local) "A preparar o motor no teu telemóvel… 📱" else "A criar a tua imagem · ${style.label}… 🎨")
            var f: java.io.File? = null
            var madeLocal = false
            if (local) {
                val en = toEnglishPrompt(p)
                brain.release() // liberta memória para o Stable Diffusion
                val t0 = System.currentTimeMillis()
                f = imageEngine.generate("$en, ${style.suffix}") { step, total ->
                    val secs = (System.currentTimeMillis() - t0) / 1000
                    setMsg(idx, "A pintar no teu telemóvel · passo $step/$total · ${secs}s 📱", null)
                }
                madeLocal = f != null
                if (f == null) {
                    localFails++
                    val why = imageEngine.lastError ?: "erro desconhecido"
                    if (localFails >= 2) {
                        setUseLocalImages(false)
                        setMsg(idx, "O motor local não funciona bem neste telemóvel ($why). Desliguei-o — passo a usar a nuvem. ☁️", null)
                    } else setMsg(idx, "O motor local falhou ($why) — a usar a nuvem… ☁️", null)
                } else localFails = 0
            }
            var madeArt = false
            if (f == null && isOnline()) f = withTimeoutOrNull(50_000) { kotlinx.coroutines.runInterruptible(Dispatchers.IO) {
                ImageGen.generate(getApplication(), p, style) { status -> setMsg(idx, status, null) }
            } }
            if (f == null) {
                // sem internet (ou nuvem indisponível) e sem motor local: arte offline LUMIN no próprio telemóvel
                setMsg(idx, "A desenhar no teu telemóvel (offline)… 🎨", null)
                f = withContext(Dispatchers.Default) {
                    runCatching { ProceduralArt.render(getApplication(), p, portrait = style == ImgStyle.POSTAL || style == ImgStyle.POSTER || style == ImgStyle.WALL) }.getOrNull()
                }
                madeArt = f != null
            }
            val list = chat.value.toMutableList()
            list[idx] = if (f != null) ChatMsg(
                false,
                "${style.emoji} ${style.label} · «${p.take(80)}»" + when {
                    madeLocal -> "\n🔒 Feita no teu telemóvel · grátis e privada"
                    madeArt -> "\n📴 Arte offline LUMIN — ilustração feita no telemóvel, sem internet e sem limites (não é IA de difusão). Com internet, uso a IA de imagens."
                    else -> ""
                },
                image = f.absolutePath, generated = true, prompt = p, style = style, local = madeLocal || madeArt)
            else ChatMsg(
                false,
                "Não consegui gerar a imagem: ${ImageGen.lastError ?: "erro desconhecido"}. Toca em «Tentar outra vez» daqui a uns segundos.",
                prompt = p, style = style, retry = true)
            chat.value = list
            thinking.value = false
        }
    }

    /** true = prefere sempre a IA online (mais inteligente); false = usa o modelo local quando existe. */
    val apiKey = MutableStateFlow(prefs.getString("api_key", "") ?: "").also { CloudBrain.userKey = it.value }
    fun setApiKey(k: String) { apiKey.value = k.trim(); CloudBrain.userKey = k.trim(); prefs.edit().putString("api_key", k.trim()).apply() }
    val cloudFirst = MutableStateFlow(prefs.getBoolean("cloud_first", true))
    fun setCloudFirst(v: Boolean) { cloudFirst.value = v; prefs.edit().putBoolean("cloud_first", v).apply() }
    val aiMode: String get() = if (brain.state.value is BrainState.Ready && (!cloudFirst.value || !isOnline())) "local" else "cloud"

    @Volatile var lastLocalError: String = ""

    fun isOnline(): Boolean = runCatching {
        val cm = getApplication<Application>().getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }.getOrDefault(true)

    /** Uma só porta para pensar: modelo local se estiver pronto (e preferido), senão IA online com alternativa local. */
    suspend fun think(
        turns: List<Pair<Boolean, String>>, system: String = LuminBrain.SYSTEM, withExample: Boolean = true,
        temperature: Float = 0.7f, onPartial: (String) -> Unit = {}
    ): String? {
        val localOk = brain.state.value is BrainState.Ready
        lastLocalError = ""
        suspend fun local(t: List<Pair<Boolean, String>>, sys: String, ex: Boolean): String? {
            val r = runCatching { brain.complete(t, sys, ex, temperature, onPartial) }
            r.exceptionOrNull()?.let { lastLocalError = (it.message ?: it.javaClass.simpleName).take(90); android.util.Log.e("LUMIN", "LLM local falhou", it) }
            return r.getOrNull()?.takeIf { it.isNotBlank() }
        }
        if (localOk && !cloudFirst.value) local(turns, system, withExample)?.let { return it }
        if (isOnline()) {
            val date = java.text.SimpleDateFormat("EEEE, d 'de' MMMM 'de' yyyy", java.util.Locale("pt", "PT")).format(java.util.Date())
            val nome = userName.value.substringBefore(' ').takeIf { it.isNotBlank() }
            val smart = system + "\n\nHoje é $date." + (if (nome != null) " A pessoa chama-se $nome." else "") +
                " Sê rigoroso e realmente útil: usa o contexto da conversa, raciocina antes de responder, nunca inventes factos (se não souberes, di-lo)," +
                " e responde de forma direta e completa, mas curta por defeito."
            CloudBrain.chat(turns, smart, temperature.toDouble())?.let { return it }
        } else CloudBrain.lastError = "sem internet"
        if (localOk) {
            // sem net (ou online falhou): modelo local — primeiro normal, depois pedido mínimo (evita estourar o contexto do modelo pequeno)
            if (cloudFirst.value) local(turns, system, withExample)?.let { return it }
            local(turns.takeLast(1), LuminBrain.SYSTEM, false)?.let { return it }
        }
        return null
    }

    /** O Stable Diffusion entende melhor inglês: o cérebro local traduz o pedido (se estiver ativo). */
    private suspend fun toEnglishPrompt(p: String): String {
        val sys = "You translate Portuguese image descriptions into short English prompts for an image generator. " +
            "Reply ONLY with the English prompt, no quotes, no explanations."
        val out = runCatching {
            withTimeoutOrNull(25_000) { think(listOf(true to p), system = sys, withExample = false, temperature = 0.2f) }
        }.getOrNull().orEmpty()
        val line = out.lineSequence().map { it.trim().trim('"', '«', '»') }.firstOrNull { it.isNotBlank() }.orEmpty()
        return if (line.length in 3..240 && line.count { it.code > 127 } < 4) line else p
    }

    /** Analisa um anexo (imagem, foto da câmara, PDF ou texto) e responde; reconhece faturas. */
    fun attachUri(uri: android.net.Uri, question: String) {
        if (thinking.value) return
        val q = question.trim()
        val ctx = getApplication<Application>()
        val mime = runCatching { ctx.contentResolver.getType(uri) }.getOrNull().orEmpty().lowercase()
        val name = Attach.displayName(ctx, uri)
        val isImg = mime.startsWith("image/") || (mime.isBlank() && uri.scheme == "file")
        chat.value = chat.value + ChatMsg(true, q.ifBlank { if (isImg) "📎 Imagem" else "📎 $name" }, image = if (isImg) uri.toString() else null)
        viewModelScope.launch {
            thinking.value = true
            val idx = chat.value.size
            chat.value = chat.value + ChatMsg(false, "A ler o anexo… 👀")
            val v: VisionResult = withContext(Dispatchers.IO) {
                runCatching {
                    withTimeoutOrNull(45_000) {
                    when {
                        isImg -> Vision.analyze(ctx, uri)
                        mime.contains("pdf") -> Vision.analyzeBitmaps(Attach.pdfPages(ctx, uri, 3))
                        else -> VisionResult(Attach.readText(ctx, uri), emptyList())
                    }
                    } ?: VisionResult("", emptyList())
                }.getOrElse { VisionResult("", emptyList()) }
            }
            val bill = Vision.bill(v.text)
            val reply: ChatMsg = when {
                bill != null -> {
                    val parts = listOfNotNull(
                        bill.supplier?.let { "fornecedor $it" }, bill.total?.let { "total $it €" },
                        bill.power?.let { "potência $it kVA" }, bill.kwh?.let { "consumo $it kWh" })
                    leadNote.value = "Fatura de ${bill.kind} lida pelo LUMIN: " + parts.joinToString(", ")
                    ChatMsg(false,
                        "É uma fatura de ${bill.kind}" + (if (parts.isNotEmpty()) " — " + parts.joinToString(", ") else "") +
                            ". 💡 Muitas famílias pagam a mais. Queres que um especialista da Soluções Diferentes compare por ti? É grátis e os dados já vão preenchidos.",
                        serviceId = "poupar")
                }
                v.text.isBlank() && v.labels.isEmpty() ->
                    ChatMsg(false, "Não consegui ler «$name». Tenta uma foto mais nítida, um PDF com texto ou um ficheiro .txt.")
                else -> {
                    val ctxText = buildString {
                        append("A pessoa enviou o anexo «").append(name).append("». ")
                        if (v.labels.isNotEmpty()) append("Objetos detetados: ").append(v.labels.joinToString(", ")).append(". ")
                        if (v.text.isNotBlank()) append("Conteúdo lido: \"").append(v.text.take(3500)).append("\". ")
                        append("Pedido: ").append(q.ifBlank { "Resume e explica o conteúdo em poucas frases." })
                    }
                    val r = runCatching { withTimeoutOrNull(70_000) { think(listOf(true to ctxText), withExample = false) { p -> if (p.isNotEmpty()) setMsg(idx, p, null) } } }.getOrNull()
                    ChatMsg(false, r?.takeIf { it.isNotBlank() } ?: fallbackVision(v))
                }
            }
            val list = chat.value.toMutableList(); if (idx in list.indices) list[idx] = reply else list.add(reply); chat.value = list
            thinking.value = false
        }
    }

    private fun fallbackVision(v: VisionResult): String = buildString {
        if (v.labels.isNotEmpty()) append("Vejo: ").append(v.labels.joinToString(", ")).append(". ")
        if (v.text.isNotBlank()) append("Texto na imagem:\n").append(v.text.take(600))
        if (isEmpty()) append("Não consegui identificar nada nesta imagem.")
    }

    fun go(s: Screen) {
        previous = _screen.value
        _screen.value = s
    }

    fun goHome() {
        _screen.value = Screen.Home
    }

    fun back() {
        _screen.value = when (val s = _screen.value) {
            is Screen.Thread -> Screen.Messages
            is Screen.Web, Screen.Poupar -> if (previous != s && previous != Screen.Home) previous else Screen.Home
            else -> Screen.Home
        }
        previous = Screen.Home
    }

    fun openChat(question: String? = null, viaVoice: Boolean = false) {
        go(Screen.Chat)
        if (!question.isNullOrBlank()) ask(question, viaVoice)
    }

    fun refreshApps() {
        viewModelScope.launch {
            allApps.value = withContext(Dispatchers.IO) {
                val ctx = getApplication<Application>()
                AppRepo.load(ctx).map { HomeStore.decorate(ctx, it) }
            }
            applyHidden()
        }
    }

    // ---------------- Histórias de Natal ----------------

    val story = MutableStateFlow<Story?>(null)
    val storyBusy = MutableStateFlow(false)
    val storyStatus = MutableStateFlow("")

    fun makeStory(hero: String, theme: String, extra: String, styleIdx: Int) {
        if (storyBusy.value) return
        storyBusy.value = true
        story.value = null
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val styleName = Stories.STYLES[styleIdx].first
            var st: Story? = null
            run {
                storyStatus.value = "O LUMIN está a escrever a história… ✍️"
                val raw = runCatching {
                    withTimeoutOrNull(90_000) {
                        think(listOf(true to Stories.prompt(hero.ifBlank { "Tomás" }, theme, extra)),
                            system = "És um contador de histórias de Natal para crianças. Escreves em português de Portugal, com ternura e magia.",
                            withExample = false, temperature = 0.85f)
                    }
                }.getOrNull().orEmpty()
                st = Stories.parse(raw, hero, theme, styleName)
            }
            if (st == null) st = Stories.offline(hero, theme, styleIdx)
            story.value = st
            val suffix = Stories.STYLES[styleIdx].second
            st.pages.forEachIndexed { i, pg ->
                storyStatus.value = "A ilustrar a página ${i + 1} de ${st.pages.size}… 🎨"
                val f = withContext(Dispatchers.IO) {
                    ImageGen.generate(ctx, "${pg.scene}, christmas, $suffix, no text", ImgStyle.AUTO)
                }
                val cur = story.value ?: return@launch
                story.value = cur.copy(pages = cur.pages.mapIndexed { j, p -> if (j == i) p.copy(image = f?.absolutePath) else p })
            }
            storyStatus.value = "História pronta! ✨"
            storyBusy.value = false
        }
    }

    // ---------------- LUMIN Control ----------------

    val myDevices = MutableStateFlow<List<LuminDevice>>(emptyList())
    val netDevices = MutableStateFlow<List<NetDevice>>(emptyList())
    val scanning = MutableStateFlow(false)
    val tvState = MutableStateFlow("")
    val tv = MutableStateFlow<TvRemote?>(null)

    fun refreshMyDevices() = viewModelScope.launch(Dispatchers.IO) {
        RemoteDevices.heartbeat(getApplication())
        myDevices.value = RemoteDevices.list(getApplication())
    }

    /** Envia um comando a outro LUMIN e devolve a resposta quando chegar (até ~60 s). */
    fun sendToDevice(id: String, cmd: String, arg: String? = null, onResult: (String) -> Unit) = viewModelScope.launch(Dispatchers.IO) {
        val ctx = getApplication<Application>()
        val cid = RemoteDevices.send(ctx, id, cmd, arg) ?: run { withContext(Dispatchers.Main) { onResult("Não consegui enviar — tens sessão iniciada?") }; return@launch }
        withContext(Dispatchers.Main) { onResult("Enviado… à espera do outro telemóvel ⏳") }
        repeat(30) {
            kotlinx.coroutines.delay(2000)
            RemoteDevices.result(ctx, cid)?.let { (st, res) ->
                withContext(Dispatchers.Main) { onResult((if (st == "done") "✅ " else "⚠️ ") + (res ?: st)) }
                return@launch
            }
        }
        withContext(Dispatchers.Main) { onResult("O outro telemóvel ainda não respondeu (pode estar sem internet ou desligado). O comando fica à espera.") }
    }

    fun scanNetwork() {
        if (scanning.value) return
        scanning.value = true
        viewModelScope.launch {
            netDevices.value = withContext(Dispatchers.IO) { NetScan.scan(getApplication()) }
            scanning.value = false
        }
    }

    fun connectTv(d: NetDevice) {
        tv.value?.close()
        val r = TvRemote(getApplication(), d) { st -> tvState.value = st }
        tv.value = r
        tvState.value = "A ligar…"
        prefs.edit().putString("last_tv", "${d.kind}|${d.ip}|${d.name}").apply()
        viewModelScope.launch(Dispatchers.IO) { r.connect() }
    }

    /** Liga à última TV usada (para comandos de voz). */
    fun lastTv(): TvRemote? {
        tv.value?.let { return it }
        val parts = prefs.getString("last_tv", null)?.split("|") ?: return null
        if (parts.size < 3) return null
        val d = NetDevice(parts[1], parts[2], "", runCatching { TvKind.valueOf(parts[0]) }.getOrDefault(TvKind.OTHER))
        connectTv(d)
        return tv.value
    }

    fun pressTv(k: RKey) { tv.value?.let { r -> viewModelScope.launch(Dispatchers.IO) { r.press(k) } } }

    /** "aumenta o volume da TV", "desliga a televisão", "põe a Netflix na TV"… */
    private fun tvVoice(t: String): String? {
        if (!(Regex("\\btv\\b").containsMatchIn(t) || t.contains("televis"))) return null
        val k = when {
            t.contains("netflix") -> RKey.NETFLIX
            t.contains("youtube") -> RKey.YOUTUBE
            t.contains("sobe") || t.contains("aumenta") || t.contains("mais alto") -> RKey.VOL_UP
            t.contains("baixa") || t.contains("diminui") || t.contains("mais baixo") -> RKey.VOL_DOWN
            t.contains("silencio") || t.contains("mute") || t.contains("cala") -> RKey.MUTE
            t.contains("proximo canal") || t.contains("canal a seguir") || t.contains("muda de canal") -> RKey.CH_UP
            t.contains("canal anterior") -> RKey.CH_DOWN
            t.contains("pausa") || t.contains("play") || t.contains("continua") -> RKey.PLAY
            t.contains("inicio") || t.contains("menu") -> RKey.HOME
            t.contains("desliga") || t.contains("liga") -> RKey.POWER
            else -> return null
        }
        val r = lastTv() ?: return "Ainda não ligaste nenhuma TV. Abre o LUMIN Control e escolhe a tua TV. 📺"
        viewModelScope.launch(Dispatchers.IO) {
            kotlinx.coroutines.delay(if (tvState.value.startsWith("Ligado") || r.dev.kind == TvKind.ROKU) 0 else 2500)
            r.press(k)
        }
        return "Feito na ${r.dev.name} 📺 (${k.label})"
    }

    private fun startRemoteLoop() = viewModelScope.launch(Dispatchers.IO) {
        val ctx = getApplication<Application>()
        var beat = 0L
        while (true) {
            if (LuminAccount.load(ctx) != null) {
                runCatching {
                    if (System.currentTimeMillis() - beat > 120_000) { RemoteDevices.heartbeat(ctx); beat = System.currentTimeMillis() }
                    RemoteDevices.pending(ctx).forEach { c ->
                        val (ok, res) = RemoteDevices.execute(ctx, c) { t -> speaker.speak(t) }
                        RemoteDevices.finish(ctx, c.id, ok, res)
                    }
                }
            }
            kotlinx.coroutines.delay(10_000)
        }
    }

    init {
        startRemoteLoop()
        // Novidade: o estilo Ouro (como no cartaz) passa a ser o ecrã principal uma vez — podes mudar em Personalizar.
        if (!prefs.getBoolean("mig_ouro", false)) {
            prefs.edit().putBoolean("mig_ouro", true).apply()
            setStyle(LuminStyle.OURO, false)
        }
    }

    // ---------------- Ecrã principal personalizável ----------------

    val homeItems = MutableStateFlow(HomeStore.items(app))
    /** Muda sempre que um ícone/nome é alterado (força a home a redesenhar). */
    val homeRev = MutableStateFlow(0)

    private fun saveHome(list: List<String>) {
        homeItems.value = list.distinct().take(HomeStore.MAX)
        HomeStore.saveItems(getApplication(), homeItems.value)
    }

    fun addToHome(key: String) { if (key !in homeItems.value) saveHome(homeItems.value + key) }
    fun removeFromHome(key: String) = saveHome(homeItems.value - key)
    fun moveHome(key: String, delta: Int) {
        val l = homeItems.value.toMutableList()
        val i = l.indexOf(key); val j = i + delta
        if (i < 0 || j !in l.indices) return
        l.removeAt(i); l.add(j, key); saveHome(l)
    }
    fun resetHome() = saveHome(HomeStore.DEFAULT)

    fun setIconEmoji(key: String, emoji: String) { HomeStore.setEmoji(getApplication(), key, emoji); iconsChanged() }
    fun setIconImage(key: String, uri: android.net.Uri) {
        viewModelScope.launch(Dispatchers.IO) { HomeStore.setImage(getApplication(), key, uri); withContext(Dispatchers.Main) { iconsChanged() } }
    }
    fun setCustomLabel(key: String, label: String?) { HomeStore.setLabel(getApplication(), key, label); iconsChanged() }
    fun resetCustom(key: String) { HomeStore.reset(getApplication(), key); iconsChanged() }
    private fun iconsChanged() { homeRev.value++; refreshApps() }

    private fun applyHidden() {
        val h = hidden.value
        apps.value = allApps.value.filter { it.key !in h }
    }

    fun setHidden(a: AppEntry, hide: Boolean) {
        hidden.value = if (hide) hidden.value + a.key else hidden.value - a.key
        LookStore.setHidden(getApplication(), hidden.value)
        applyHidden()
    }

    fun updateLook(f: (Look) -> Look) {
        look.value = f(look.value)
        LookStore.save(getApplication(), look.value)
        applyAccent()
    }

    /** Aplica a cor de destaque (fixa ou do wallpaper) a toda a app e ao wallpaper animado. */
    fun applyAccent() {
        pt.lumin.launcher.ui.applyPalette(look.value.style)
        prefs.edit().putString("lw_style", look.value.style.name).apply()
        val argb = LookStore.accentArgb(getApplication(), look.value.accent)
        pt.lumin.launcher.ui.accentState.value = androidx.compose.ui.graphics.Color(argb)
        prefs.edit().putInt("accent_argb", argb).apply()
    }

    // ---------------- 🎄 Modo Natal ----------------

    /** Modo Natal: neve na home, wallpapers e ideias de Natal. Liga-se sozinho de 1 dez a 6 jan (podes desligar). */
    val natal = MutableStateFlow(
        if (prefs.contains("natal")) prefs.getBoolean("natal", false) else Festive.isSeason()
    ).also { st -> prefs.edit().putBoolean("natal", st.value).apply() }

    fun setNatal(on: Boolean, wallpaper: Boolean = true) {
        natal.value = on
        prefs.edit().putBoolean("natal", on).apply()
        if (on && imgStyle.value == null) imgStyle.value = null
        if (wallpaper) viewModelScope.launch(Dispatchers.Default) {
            val st = look.value.style
            val idx = if (on) LuminWallpapers.all.indexOf(LuminWallpapers.festiveFor(st))
            else LuminWallpapers.all.indexOfFirst { it.family == st && !it.festive }
            if (idx >= 0) LuminWallpapers.apply(getApplication(), idx, android.app.WallpaperManager.FLAG_SYSTEM or android.app.WallpaperManager.FLAG_LOCK)
        }
    }

    /** Muda de estilo; opcionalmente aplica um wallpaper a condizer. */
    fun setStyle(st: LuminStyle, wallpaper: Boolean) {
        updateLook { it.copy(style = st, accent = st.defaultAccent) }
        if (wallpaper) viewModelScope.launch(Dispatchers.Default) {
            val idx = if (natal.value) LuminWallpapers.all.indexOf(LuminWallpapers.festiveFor(st))
                else LuminWallpapers.all.indexOfFirst { it.family == st && !it.festive }
            if (idx >= 0) LuminWallpapers.apply(getApplication(), idx, android.app.WallpaperManager.FLAG_SYSTEM or android.app.WallpaperManager.FLAG_LOCK)
            withContext(Dispatchers.Main) { applyAccent() }
        }
    }

    fun refreshNews(force: Boolean = false) {
        if (!force && System.currentTimeMillis() - newsAt < 20 * 60_000 && news.value.isNotEmpty()) return
        newsAt = System.currentTimeMillis()
        viewModelScope.launch {
            val n = withContext(Dispatchers.IO) { NewsRepo.fetch() }
            if (n.isNotEmpty()) news.value = n else newsAt = 0L
        }
    }

    fun addWidget(id: Int) {
        widgetIds.value = (widgetIds.value + id).distinct()
        Widgets.saveIds(getApplication(), widgetIds.value)
    }

    fun removeWidget(id: Int) {
        Widgets.remove(getApplication(), id)
        widgetIds.value = widgetIds.value - id
    }

    fun loadContacts() {
        viewModelScope.launch { contacts.value = withContext(Dispatchers.IO) { PhoneData.contacts(getApplication()) } }
    }

    fun loadThreads() {
        viewModelScope.launch { threads.value = withContext(Dispatchers.IO) { PhoneData.threads(getApplication()) } }
    }

    fun loadAssets(force: Boolean = false) {
        if (assetsLoading.value || (assets.value.isNotEmpty() && !force)) return
        viewModelScope.launch {
            assetsLoading.value = true
            val r = withContext(Dispatchers.IO) { runCatching { ReleaseRepo.fetch() }.getOrDefault(emptyList()) }
            if (r.isNotEmpty() || force) assets.value = r
            assetsLoading.value = false
        }
    }

    fun sendLead(data: Map<String, String>) {
        if (lead.value == LeadState.Sending) return
        viewModelScope.launch {
            lead.value = LeadState.Sending
            val ok = withContext(Dispatchers.IO) { Leads.send(getApplication(), data) }
            lead.value = if (ok) LeadState.Ok else LeadState.Error
        }
    }

    fun resetLead() {
        lead.value = LeadState.Idle
    }

    fun clearChat() {
        speaker.stop()
        chat.value = chat.value.take(1)
    }

    private var askJob: kotlinx.coroutines.Job? = null

    /** Liberta o LUMIN se algum pedido ficou preso (ex.: rede lenta). Usado ao iniciar chamadas. */
    fun resetBusy() {
        askJob?.cancel(); askJob = null
        thinking.value = false
        speaker.stop()
    }

    fun ask(text: String, viaVoice: Boolean = false) {
        val q = text.trim()
        if (q.isEmpty() || thinking.value) return
        val speak = viaVoice || speakReplies.value
        val history = chat.value.drop(1)
        chat.value = chat.value + ChatMsg(true, q)
        if (Safety.blocked(q)) { chat.value = chat.value + ChatMsg(false, Safety.REFUSAL); if (speak) speaker.speak(Safety.REFUSAL); return }
        // Textos longos (ex.: página enviada pelo LUMIN Browser) vão direto para a IA, sem comandos.
        val commands = q.length <= 220
        if (commands) norm(q).let { n ->
            if (n.contains("lumin control") || n.contains("comando universal") || n == "comando da tv") { chat.value = chat.value + ChatMsg(false, "A abrir o LUMIN Control 🎮"); go(Screen.Control); return }
            if (n.contains("historia de natal") || n.contains("conta-me uma historia") || n.contains("cria uma historia")) { go(Screen.Story); return }
            if (n.contains("chamada com o lumin") || n.contains("liga-me tu") || n == "vamos falar") { go(Screen.VoiceCall); return }
        }
        if (commands) tvVoice(norm(q))?.let { reply ->
            chat.value = chat.value + ChatMsg(false, reply)
            if (speak) speaker.speak(reply)
            return
        }
        if (commands) searchRe.find(norm(q))?.let { m ->
            chat.value = chat.value.dropLast(1)
            searchImages(m.groupValues[6].trim())
            return
        }
        if (commands) drawRe.find(norm(q))?.let { m ->
            chat.value = chat.value.dropLast(1)
            generateImage(m.groupValues[3].trim())
            return
        }
        if (commands) imgRe.find(norm(q))?.let { m ->
            chat.value = chat.value.dropLast(1)
            val noun = m.groupValues[4]
            val rest = m.groupValues[6].trim()
            // mantém o tipo pedido (logo, postal, wallpaper…) para escolher o contexto certo
            generateImage(if (noun == "imagem") rest else "$noun de $rest")
            return
        }
        val suggestion = Catalog.suggest(q)?.id
        thinking.value = true
        askJob = viewModelScope.launch {
            try {
            val ctx = getApplication<Application>()
            // Comandos rápidos primeiro (alarmes, tempo, lanterna…), antes de carregar contactos ou chamar a IA
            val smart = if (!commands) null else withContext(Dispatchers.Default) { Smart.handle(ctx, q, weather.value) }
            if (smart != null) {
                chat.value = chat.value + ChatMsg(false, smart.text, smart.serviceId)
                if (speak) speaker.speak(smart.text)
                return@launch
            }
            val cts = contacts.value.ifEmpty { withContext(Dispatchers.IO) { PhoneData.contacts(ctx) }.also { contacts.value = it } }
            val action = if (!commands) null else Actions.handle(ctx, q, apps.value, cts)
            if (action != null) {
                chat.value = chat.value + ChatMsg(false, action)
                if (speak) speaker.speak(action)
                return@launch
            }
            thinking.value = true
            val idx = chat.value.size
            chat.value = chat.value + ChatMsg(false, "…")
            var cur = history.takeLast(6).map { it.fromUser to it.text } + (true to q)
            var usedWeb = false
            val webQ = if (commands) WebIntent.query(q) else null
            if (webQ != null) {
                setMsg(idx, "🔎 A pesquisar na internet: «${webQ.take(60)}»…", null)
                val res = CloudBrain.web(webQ)
                val today = java.text.SimpleDateFormat("EEEE, d 'de' MMMM 'de' yyyy", java.util.Locale("pt", "PT")).format(java.util.Date())
                if (res.isNotBlank()) {
                    usedWeb = true
                    cur = cur.dropLast(1) + (true to "Pergunta: $q\n\nHoje é $today. Informação encontrada agora na internet:\n$res\n\n" +
                        "Responde em português de Portugal, de forma curta e direta, usando estes factos. Indica a data quando for relevante. Se a informação não chegar, diz honestamente que não encontraste.")
                } else setMsg(idx, "Não consegui pesquisar agora (sem ligação?) — vou responder com o que sei.", null)
            }
            val agentic = true
            val voiceNote = if (viaVoice) "\nEstás numa chamada de voz: responde em 1 a 3 frases curtas e naturais, sem listas, sem emojis e sem símbolos." else ""
            var sys = (if (agentic && commands && !usedWeb) Agent.systemPrompt(LuminBrain.SYSTEM) else LuminBrain.SYSTEM) + voiceNote
            var answer: String? = null
            var handled = false
            for (step in 0 until 5) {
                val out = runCatching {
                    withTimeoutOrNull(70_000) { think(cur, sys) { partial -> if (partial.isNotEmpty() && !partial.trimStart().startsWith("FERRAMENTA", true)) setMsg(idx, partial, null) } }
                }.getOrNull()
                if (out == null) break
                val st = if (sys.contains("FERRAMENTA:")) Agent.parse(out) else AgentStep.Say(out)
                if (st is AgentStep.Say) { answer = st.text; break }
                st as AgentStep.Tool
                when (st.name) {
                    "pesquisar" -> {
                        setMsg(idx, "🔎 A pesquisar «${st.arg}»…", null)
                        val res = CloudBrain.web(st.arg)
                        cur = cur + (false to out) + (true to "Resultado da pesquisa na internet:\n$res\n\nResponde agora ao pedido original, em português de Portugal, curto e claro, usando estes factos. Não uses ferramentas.")
                        sys = LuminBrain.SYSTEM + voiceNote
                    }
                    "desenhar" -> { chat.value = chat.value.take(idx); thinking.value = false; generateImage(st.arg, echoUser = false); handled = true }
                    "imagens" -> { chat.value = chat.value.take(idx); thinking.value = false; searchImages(st.arg); handled = true }
                    "historia" -> { chat.value = chat.value.take(idx); thinking.value = false; go(Screen.Story); handled = true }
                    "app" -> answer = Actions.handle(ctx, "abre ${st.arg}", apps.value, cts) ?: "Não encontrei a app «${st.arg}»."
                    "ligar" -> answer = Actions.handle(ctx, "liga ao ${st.arg}", apps.value, cts) ?: "Não encontrei «${st.arg}» nos contactos."
                    "bateria" -> { val (level, charging) = Device.battery(ctx); cur = cur + (false to out) + (true to "Resultado da bateria: $level%, a carregar: $charging. Responde ao pedido original."); sys = LuminBrain.SYSTEM + voiceNote }
                    "alarme", "temporizador", "lembrete" -> answer = Smart.handle(ctx, (if (st.name == "lembrete") "lembra-me" else st.name) + " " + st.arg, weather.value)?.text ?: "Indica uma hora ou duração válida."
                    "sms" -> answer = Actions.handle(ctx, "mensagem para ${st.arg}", apps.value, cts) ?: "Indica o contacto e a mensagem, separados por dois pontos."
                    "tempo" -> answer = withContext(Dispatchers.Default) { Smart.handle(ctx, "que tempo faz hoje", weather.value) }?.text ?: "Não consegui ver o tempo agora."
                }
                if (handled || answer != null) break
            }
            if (handled) return@launch
            if (answer == null) {
                val why = listOfNotNull(
                    CloudBrain.lastError.takeIf { it.isNotBlank() }?.let { "online: $it" },
                    lastLocalError.takeIf { it.isNotBlank() }?.let { "modelo local: $it" }).joinToString("; ")
                val hint = if (viaVoice) "Desculpa, não consegui pensar agora. Diz outra vez daqui a pouco."
                    else "Não consegui responder agora" + (if (why.isNotBlank()) " ($why)" else "") +
                        ". Tenta outra vez daqui a uns segundos — podes também tentar os comandos «abre…», «liga…» e «mensagem…»."
                answer = hint
            }
            setMsg(idx, if (usedWeb) answer + "\n\n🔎 Pesquisado agora na internet" else answer, suggestion)
            thinking.value = false
            if (speak) speaker.speak(answer)
            } finally { thinking.value = false }
        }
    }

    private fun setMsg(idx: Int, text: String, serviceId: String?) {
        val list = chat.value.toMutableList()
        if (idx in list.indices) {
            list[idx] = ChatMsg(false, text, serviceId)
            chat.value = list
        }
    }

    /** Sugere uma resposta a uma conversa SMS. */
    fun suggestReply(thread: SmsThread, onResult: (String) -> Unit) {
        viewModelScope.launch {
            thinking.value = true
            val recent = thread.messages.takeLast(6).joinToString("\n") {
                (if (it.incoming) thread.name else "Eu") + ": " + it.body.take(300)
            }
            val r = runCatching {
                withTimeoutOrNull(40_000) { think(
                    listOf(true to "Conversa por SMS:\n$recent\n\nEscreve só a minha próxima resposta (curta e natural, em português de Portugal), sem aspas nem explicações."),
                    withExample = false,
                    temperature = 0.6f
                ) }
            }.getOrNull().orEmpty()
            thinking.value = false
            onResult(r.trim().trim('"', '«', '»'))
        }
    }

    override fun onCleared() {
        speaker.shutdown()
        super.onCleared()
    }
}

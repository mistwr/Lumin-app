package pt.lumin.launcher

import android.app.Application
import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
import com.google.mediapipe.tasks.genai.llminference.PromptTemplates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

sealed interface BrainState {
    data object Missing : BrainState
    data class Downloading(val progress: Float, val mb: Int, val totalMb: Int) : BrainState
    data object Ready : BrainState
    data class Error(val msg: String) : BrainState
}

enum class Template { CHATML, GEMMA }

data class ModelSpec(
    val id: String,
    val name: String,
    val desc: String,
    val url: String,
    val fileName: String,
    val approxMb: Int,
    val template: Template,
)

/**
 * Cérebro LUMIN: modelos abertos (LiteRT/MediaPipe) descarregados uma vez e executados
 * 100% no telemóvel — sem internet, sem chaves, sem custos.
 */
class LuminBrain(private val app: Application, private val scope: CoroutineScope) {

    companion object {
        private const val HF = "https://huggingface.co/"

        val MODELS = listOf(
            ModelSpec(
                "leve", "Leve", "Qwen2.5 0.5B · rápido, para qualquer telemóvel",
                HF + "litert-community/Qwen2.5-0.5B-Instruct/resolve/main/Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task",
                "lumin-qwen2.5-0.5b-q8.task", 547, Template.CHATML
            ),
            ModelSpec(
                "avancado", "Avançado", "Qwen2.5 1.5B · bem mais esperto, para telemóveis bons",
                HF + "litert-community/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv1280.task",
                "lumin-qwen2.5-1.5b-q8.task", 1600, Template.CHATML
            ),
            ModelSpec(
                "gemma", "Gemma 3", "Gemma 3 1B da Google · alojado pela LUMIN AI",
                HF + "Miguelfer/lumin-brain/resolve/main/gemma3-1b-it-int4.task",
                "lumin-gemma3-1b-int4.task", 555, Template.GEMMA
            ),
        )

        val SYSTEM = """
            És o LUMIN, o assistente pessoal deste telemóvel, criado pela LUMIN AI (luminai.pt), uma empresa portuguesa do Porto.
            Falas sempre em português de Portugal, num tom simpático, próximo e prático, e tratas a pessoa por "tu".
            Ajudas com tudo no dia a dia: conversar, dar ideias, explicar coisas, receitas, escrever mensagens e textos, contas simples e conselhos.
            Dás respostas curtas e úteis (2 a 4 frases), a não ser que te peçam mais detalhe.
            Também conheces os serviços LUMIN: poupar na fatura da luz, gás, internet e telemóvel com a Soluções Diferentes,
            LUMIN Filmes, LUMIN Ementas, LUMIN Games e LUMIN Webcraft (sites para empresas).
        """.trimIndent().replace("\n", " ") + " " + Safety.RULE

        /** Exemplo que "ancora" o tom do modelo — evita respostas de recusa nos modelos pequenos. */
        val EXAMPLE = listOf(
            true to "Quem és?",
            false to "Sou o LUMIN, o teu assistente pessoal criado pela LUMIN AI. Posso conversar contigo, dar ideias, " +
                "explicar coisas e ajudar-te a usar o telemóvel, como ligar a alguém ou abrir uma app. Em que te posso ajudar?",
        )
    }

    private val prefs = app.getSharedPreferences("lumin", Context.MODE_PRIVATE)
    private val dm = app.getSystemService(DownloadManager::class.java)
    private val mutex = Mutex()
    private var poll: Job? = null
    private var engine: LlmInference? = null

    val state = MutableStateFlow<BrainState>(BrainState.Missing)
    val model = MutableStateFlow(
        MODELS.firstOrNull { it.id == prefs.getString("model_id", "leve") } ?: loadCustom() ?: MODELS[0])

    private fun loadCustom(): ModelSpec? = runCatching {
        val o = org.json.JSONObject(prefs.getString("custom_model", null) ?: return null)
        ModelSpec(o.getString("id"), o.getString("name"), o.getString("desc"), o.getString("url"), o.getString("file"),
            o.getInt("mb"), Template.valueOf(o.getString("tpl"))).takeIf { it.id == prefs.getString("model_id", "") }
    }.getOrNull()

    private fun wipeModels() {
        app.getExternalFilesDir("models")?.listFiles()?.forEach { runCatching { it.delete() } }
    }

    private fun fileFor(spec: ModelSpec) = File(app.getExternalFilesDir("models"), spec.fileName)
    private val modelFile: File get() = fileFor(model.value)

    init {
        refreshState()
    }

    fun refreshState() {
        val spec = model.value
        val f = modelFile
        if (prefs.getBoolean("model_ok", false) && f.exists() && f.length() > spec.approxMb * 700_000L) {
            state.value = BrainState.Ready
            return
        }
        val id = prefs.getLong("dl_id", -1L)
        if (id != -1L) startPolling(id)
        else if (state.value !is BrainState.Error) state.value = BrainState.Missing
    }

    fun startDownload(spec: ModelSpec = model.value) {
        poll?.cancel()
        prefs.getLong("dl_id", -1L).takeIf { it != -1L }?.let { runCatching { dm.remove(it) } }
        // Troca de modelo: liberta o anterior para não ocupar espaço a dobrar.
        runCatching { engine?.close() }
        engine = null
        // Preserva os outros modelos instalados.
        if (MODELS.none { it.id == spec.id }) prefs.edit().putString("custom_model", org.json.JSONObject()
            .put("id", spec.id).put("name", spec.name).put("desc", spec.desc).put("url", spec.url)
            .put("file", spec.fileName).put("mb", spec.approxMb).put("tpl", spec.template.name).toString()).apply()
        model.value = spec
        if (TaskArchive.valid(modelFile)) {
            prefs.edit().remove("dl_id").putBoolean("model_ok", true).putString("model_id", spec.id).apply()
            state.value = BrainState.Ready
            return
        }
        val req = DownloadManager.Request(Uri.parse(spec.url))
            .setTitle("Cérebro LUMIN · ${spec.name}")
            .setDescription("Modelo de IA local (~${spec.approxMb} MB)")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(app, "models", spec.fileName)
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(false)
        val id = dm.enqueue(req)
        prefs.edit().putLong("dl_id", id).putBoolean("model_ok", false).putString("model_id", spec.id).apply()
        state.value = BrainState.Downloading(0f, 0, spec.approxMb)
        startPolling(id)
    }

    private fun startPolling(id: Long) {
        poll?.cancel()
        poll = scope.launch(Dispatchers.IO) {
            while (isActive) {
                var finished = false
                val c = dm.query(DownloadManager.Query().setFilterById(id))
                c?.use {
                    if (!it.moveToFirst()) {
                        prefs.edit().remove("dl_id").apply()
                        state.value = BrainState.Missing
                        finished = true
                    } else {
                        val st = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                        val so = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                        val tot = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                        when (st) {
                            DownloadManager.STATUS_SUCCESSFUL -> {
                                // O DownloadManager pode gravar com outro nome (ex.: "modelo-1.task") — usa o ficheiro real.
                                runCatching {
                                    val loc = it.getString(it.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI))
                                    val real = loc?.let { u -> Uri.parse(u).path }?.let { p -> java.io.File(p) }
                                    if (real != null && real.exists() && real.absolutePath != modelFile.absolutePath) {
                                        modelFile.delete(); if (!real.renameTo(modelFile)) real.copyTo(modelFile, true).also { real.delete() }
                                    }
                                }
                                val okZip = TaskArchive.valid(modelFile)
                                if (!okZip) {
                                    runCatching { modelFile.delete() }
                                    prefs.edit().putBoolean("model_ok", false).remove("dl_id").apply()
                                    state.value = BrainState.Error("O download veio incompleto (${modelFile.length() / 1_048_576} MB). Tenta outra vez com Wi-Fi.")
                                } else {
                                    prefs.edit().putBoolean("model_ok", true).remove("dl_id").apply()
                                    state.value = BrainState.Ready
                                }
                                finished = true
                            }
                            DownloadManager.STATUS_FAILED -> {
                                val reason = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                                prefs.edit().remove("dl_id").apply()
                                state.value = BrainState.Error(
                                    if (reason == 404 || reason == 401 || reason == 403)
                                        "Este cérebro ainda não está disponível para download. Escolhe outro."
                                    else "O download falhou (código $reason). Verifica a internet e tenta outra vez."
                                )
                                finished = true
                            }
                            else -> state.value = BrainState.Downloading(
                                if (tot > 0) so.toFloat() / tot else 0f,
                                (so / 1_048_576).toInt(),
                                if (tot > 0) (tot / 1_048_576).toInt() else model.value.approxMb
                            )
                        }
                    }
                }
                if (c == null) finished = true
                if (finished) break
                delay(700)
            }
        }
    }

    /** Liberta a memória do modelo (ex.: antes de gerar imagens no telemóvel). Volta a carregar sozinho. */
    suspend fun release() = mutex.withLock {
        runCatching { engine?.close() }
        engine = null
    }

    fun deleteModel() {
        poll?.cancel()
        runCatching { engine?.close() }
        engine = null
        wipeModels()
        prefs.edit().putBoolean("model_ok", false).remove("dl_id").apply()
        state.value = BrainState.Missing
    }

    private fun engine(): LlmInference {
        engine?.let { return it }
        val opts = LlmInference.LlmInferenceOptions.builder()
            .setModelPath(modelFile.absolutePath)
            .setMaxTokens(1280)
            .setMaxTopK(40)
            .build()
        return LlmInference.createFromOptions(app, opts).also { engine = it }
    }

    private fun buildPrompt(system: String, turns: List<Pair<Boolean, String>>): String = when (model.value.template) {
        Template.CHATML -> buildString {
            append("<|im_start|>system\n").append(system).append("<|im_end|>\n")
            turns.forEach { (user, text) ->
                append(if (user) "<|im_start|>user\n" else "<|im_start|>assistant\n")
                append(text.take(700)).append("<|im_end|>\n")
            }
            append("<|im_start|>assistant\n")
        }
        Template.GEMMA -> buildString {
            turns.forEachIndexed { i, (user, text) ->
                append(if (user) "<start_of_turn>user\n" else "<start_of_turn>model\n")
                if (i == 0 && user) append(system).append("\n\n")
                append(text.take(700)).append("<end_of_turn>\n")
            }
            append("<start_of_turn>model\n")
        }
    }

    private fun clean(s: String) = squashRepeats(s
        .substringBefore("<|im_end|>").substringBefore("<|im_start|>").substringBefore("<|endoftext|>")
        .substringBefore("<end_of_turn>").substringBefore("<start_of_turn>")
        .trim())

    /** Corta ciclos do modelo pequeno ("as as as as…", frases repetidas). */
    private fun squashRepeats(s: String): String {
        var t = s.replace(Regex("""(\b[\p{L}\p{N}]{1,20}\b)(?:[\s,.!?]+\1\b){3,}""", RegexOption.IGNORE_CASE), "$1")
        t = t.replace(Regex("""(.{8,120}?)(?:\s*\1){2,}""", RegexOption.DOT_MATCHES_ALL), "$1")
        return t.trim()
    }

    /** O modelo entrou em ciclo? (mesma palavra/trecho muitas vezes seguidas no fim) */
    private fun looping(s: String): Boolean {
        val tail = s.takeLast(160)
        if (Regex("""(\b[\p{L}\p{N}]{1,20}\b)(?:[\s,.!?]+\1\b){5,}\W*$""", RegexOption.IGNORE_CASE).containsMatchIn(tail)) return true
        return Regex("""(.{10,60}?)(?:\s*\1){3,}\s*$""", RegexOption.DOT_MATCHES_ALL).containsMatchIn(tail)
    }

    /** Tira do histórico mensagens de erro e respostas estragadas — senão o modelo copia-as ("(402)", "as as as"). */
    private fun sanitize(turns: List<Pair<Boolean, String>>): List<Pair<Boolean, String>> = turns.mapNotNull { (u, t) ->
        if (u) return@mapNotNull u to t
        val bad = t.contains("Não consegui responder") || t.contains("(402)") || t.contains("quota grátis") || looping(t) ||
            Regex("""(\b\w{1,20}\b)(?:\s+\1\b){5,}""", RegexOption.IGNORE_CASE).containsMatchIn(t)
        if (bad) null else u to squashRepeats(t)
    }.let { l -> l.filterIndexed { i, p -> !(i > 0 && p.first && l[i - 1].first && i < l.size - 1) } }

    /** Gera resposta com streaming. turns = (éUtilizador, texto); a última tem de ser do utilizador. */
    suspend fun complete(
        turns: List<Pair<Boolean, String>>,
        system: String = SYSTEM,
        withExample: Boolean = true,
        temperature: Float = 0.7f,
        onPartial: (String) -> Unit = {}
    ): String = mutex.withLock {
        withContext(Dispatchers.IO) {
            val inf = try { engine() } catch (e: Throwable) {
                // ficheiro corrompido/incompleto: apaga e pede nova instalação
                engine = null
                // Preserva o ficheiro para diagnóstico; falha de runtime não prova corrupção.
                prefs.edit().putBoolean("model_ok", false).remove("dl_id").apply()
                state.value = BrainState.Error("Não consegui inicializar o modelo local. Verifica a compatibilidade ou reinstala em ⚙ Cérebro.")
                throw e
            }
            val empty = PromptTemplates.builder()
                .setUserPrefix("").setUserSuffix("")
                .setModelPrefix("").setModelSuffix("")
                .setSystemPrefix("").setSystemSuffix("")
                .build()
            val sessOpts = LlmInferenceSession.LlmInferenceSessionOptions.builder()
                .setTopK(40)
                .setTopP(0.95f)
                .setTemperature(temperature.coerceAtLeast(0.8f))
                .setRandomSeed((System.nanoTime() % 100000).toInt())
                .setPromptTemplates(empty)
                .build()
            val prefix = if (withExample) EXAMPLE else emptyList()
            var t = sanitize(turns).ifEmpty { turns.takeLast(1) }
            var prompt = buildPrompt(system, prefix + t)
            while (t.size > 1 && inf.sizeInTokens(prompt) > 800) {
                t = t.drop(1)
                prompt = buildPrompt(system, prefix + t)
            }
            LlmInferenceSession.createFromOptions(inf, sessOpts).use { session ->
                session.addQueryChunk(prompt)
                val sb = StringBuilder()
                var stopped = false
                val result = session.generateResponseAsync { partial, _ ->
                    if (stopped) return@generateResponseAsync
                    sb.append(partial)
                    if (looping(sb.toString()) || sb.length > 2500) {
                        stopped = true
                        runCatching { session.cancelGenerateResponseAsync() }
                    }
                    onPartial(clean(sb.toString()))
                }.let { f -> runCatching { f.get() }.getOrDefault(sb.toString()) }
                clean(result.ifBlank { sb.toString() })
            }
        }
    }
}

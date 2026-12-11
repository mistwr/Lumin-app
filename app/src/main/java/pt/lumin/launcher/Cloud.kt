package pt.lumin.launcher

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * IA online sem chave nem conta (Pollinations, modelos abertos). Serve quando o modelo local
 * ainda não está instalado — ou quando a pessoa quer respostas mais inteligentes que um modelo de 0,5B.
 */
object CloudBrain {
    private val http = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS).readTimeout(40, TimeUnit.SECONDS).callTimeout(45, TimeUnit.SECONDS).build()
    private val json = "application/json".toMediaType()

    @Volatile var lastError: String = ""
    /** Chave própria do utilizador (grátis em groq.com / aistudio.google.com / openrouter.ai). Fica só no telemóvel. */
    @Volatile var userKey: String = ""

    private fun byok(turns: List<Pair<Boolean, String>>, system: String, temperature: Double): String? {
        val k = userKey.trim(); if (k.isBlank()) return null
        val (url, model) = when {
            k.startsWith("gsk_") -> "https://api.groq.com/openai/v1/chat/completions" to "openai/gpt-oss-120b"
            k.startsWith("AIza") -> "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions" to "gemini-2.5-flash"
            k.startsWith("sk-or-") -> "https://openrouter.ai/api/v1/chat/completions" to "meta-llama/llama-3.3-70b-instruct:free"
            else -> { lastError = "Formato de chave não reconhecido"; return null }
        }
        val msgs = JSONArray().put(JSONObject().put("role", "system").put("content", system))
        turns.takeLast(12).forEach { (u, t) -> msgs.put(JSONObject().put("role", if (u) "user" else "assistant").put("content", t.take(4000))) }
        val body = JSONObject().put("model", model).put("messages", msgs).put("temperature", temperature).toString()
        return runCatching {
            http.newCall(Request.Builder().url(url).header("Authorization", "Bearer $k").post(body.toRequestBody(json)).build()).execute().use { r ->
                val s = r.body?.string().orEmpty()
                if (!r.isSuccessful) { lastError = "a tua chave devolveu HTTP ${r.code}"; return@use null }
                JSONObject(s).optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")?.optString("content").orEmpty().trim().takeIf { it.isNotBlank() }
            }
        }.getOrElse { lastError = it.message ?: "erro de rede"; null }
    }

    /** turns = (éUtilizador, texto). Devolve null se falhar (ver lastError). */
    suspend fun chat(turns: List<Pair<Boolean, String>>, system: String, temperature: Double = 0.7): String? = withContext(Dispatchers.IO) {
        val msgs = JSONArray().put(JSONObject().put("role", "system").put("content", system))
        turns.takeLast(10).forEach { (u, t) -> msgs.put(JSONObject().put("role", if (u) "user" else "assistant").put("content", t.take(3500))) }
        val body = JSONObject().put("model", "openai-fast").put("messages", msgs).put("temperature", temperature).put("private", true).toString()
        byok(turns, system, temperature)?.let { lastError = ""; return@withContext it }
        var last = ""
        repeat(3) { attempt ->
            runCatching {
                val req = Request.Builder().url("https://text.pollinations.ai/openai").post(body.toRequestBody(json)).build()
                http.newCall(req).execute().use { r ->
                    val s = r.body?.string().orEmpty()
                    if (!r.isSuccessful) { last = when (r.code) { 429 -> "demasiados pedidos (tenta daqui a uns segundos)"; 402 -> "quota grátis esgotada (402) — põe uma chave grátis em ⚙ Cérebro"; else -> "HTTP ${r.code}" }; if (r.code == 402) return@withContext run { lastError = last; null }; return@runCatching }
                    val txt = JSONObject(s).optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")?.optString("content").orEmpty().trim()
                    if (txt.isNotBlank()) { lastError = ""; return@withContext txt }
                    last = "resposta vazia"
                }
            }.onFailure { last = it.message ?: it.javaClass.simpleName }
            if (attempt < 2) kotlinx.coroutines.delay(if (attempt == 0) 1500L else 4500L)
        }
        // última tentativa: endpoint simples (GET) — funciona quando o formato OpenAI é recusado
        runCatching {
            val prompt = (system.take(600) + "\n\n" + turns.takeLast(3).joinToString("\n") { (if (it.first) "Utilizador: " else "LUMIN: ") + it.second.take(500) } + "\nLUMIN:")
            val url = "https://text.pollinations.ai/" + URLEncoder.encode(prompt, "UTF-8").replace("+", "%20") + "?model=openai-fast&private=true"
            http.newCall(Request.Builder().url(url).build()).execute().use { r ->
                val t = r.body?.string().orEmpty().trim()
                if (r.isSuccessful && t.isNotBlank() && !t.startsWith("{")) { lastError = ""; return@withContext t }
            }
        }
        lastError = last
        null
    }

    private const val UA = "Mozilla/5.0 (Linux; Android 14; LUMIN) AppleWebKit/537.36 Chrome/124 Mobile Safari/537.36 LuminLauncher/5.4"

    private fun fetch(url: String): String = http.newCall(Request.Builder().url(url).header("User-Agent", UA).header("Accept-Language", "pt-PT,pt;q=0.9").build())
        .execute().use { if (it.isSuccessful) it.body?.string().orEmpty() else "" }

    private fun clean(s: String) = android.text.Html.fromHtml(s, android.text.Html.FROM_HTML_MODE_LEGACY).toString().replace(Regex("\\s+"), " ").trim()

    /** Últimas notícias (Google Notícias RSS, PT). Boas para resultados, política, bolsa, tempo, "o que se passa". */
    fun news(query: String): String = runCatching {
        val xml = fetch("https://news.google.com/rss/search?q=${URLEncoder.encode(query, "UTF-8")}&hl=pt-PT&gl=PT&ceid=PT:pt-150")
        Regex("<item>(.*?)</item>", RegexOption.DOT_MATCHES_ALL).findAll(xml).take(6).joinToString("\n") { m ->
            val t = Regex("<title>(.*?)</title>", RegexOption.DOT_MATCHES_ALL).find(m.groupValues[1])?.groupValues?.get(1).orEmpty()
            val d = Regex("<pubDate>(.*?)</pubDate>").find(m.groupValues[1])?.groupValues?.get(1)?.take(16).orEmpty()
            "• [$d] ${clean(t)}"
        }
    }.getOrDefault("")

    private fun wiki(lang: String, q: String): String = runCatching {
        val url = "https://$lang.wikipedia.org/w/api.php?action=query&generator=search&gsrsearch=${URLEncoder.encode(q, "UTF-8")}&gsrlimit=3&prop=extracts&exintro=1&explaintext=1&exchars=600&format=json&redirects=1"
        val pages = JSONObject(fetch(url)).optJSONObject("query")?.optJSONObject("pages") ?: return@runCatching ""
        pages.keys().asSequence().map { pages.getJSONObject(it) }.sortedBy { it.optInt("index", 9) }
            .joinToString("\n") { "• ${it.optString("title")}: ${it.optString("extract").replace("\n", " ").take(550)}" }
    }.getOrDefault("")

    private fun ddg(q: String): String = runCatching {
        val o = JSONObject(fetch("https://api.duckduckgo.com/?q=${URLEncoder.encode(q, "UTF-8")}&format=json&no_html=1&skip_disambig=1"))
        buildString {
            o.optString("AbstractText").takeIf { it.isNotBlank() }?.let { append("• ").append(it.take(550)).append('\n') }
            val rel = o.optJSONArray("RelatedTopics")
            if (rel != null) for (i in 0 until minOf(3, rel.length())) rel.optJSONObject(i)?.optString("Text")?.takeIf { it.isNotBlank() }?.let { append("• ").append(it.take(200)).append('\n') }
        }
    }.getOrDefault("")

    /** Pesquisa sem chave, em paralelo: notícias + Wikipédia + DuckDuckGo. Devolve factos com data. */
    suspend fun web(query: String): String = withContext(Dispatchers.IO) {
        val q = query.take(140)
        val (n, w, d) = kotlinx.coroutines.coroutineScope {
            val a = async { news(q) }
            val b = async { wiki("pt", q).ifBlank { wiki("en", q) } }
            val c = async { ddg(q) }
            Triple(a, b, c)
        }
        val parts = buildList {
            n.await().takeIf { it.isNotBlank() }?.let { add("NOTÍCIAS RECENTES:\n$it") }
            w.await().takeIf { it.isNotBlank() }?.let { add("WIKIPÉDIA:\n$it") }
            d.await().takeIf { it.isNotBlank() }?.let { add("RESUMO:\n$it") }
        }
        if (parts.isEmpty()) "" else parts.joinToString("\n\n").take(3800)
    }
}

/** Um pedido da IA: ou resposta final, ou uma ferramenta a executar. */
sealed interface AgentStep {
    data class Say(val text: String) : AgentStep
    data class Tool(val name: String, val arg: String) : AgentStep
}

/**
 * LUMIN agentic: a IA decide se responde ou se usa uma ferramenta (pesquisar, desenhar, procurar imagens,
 * abrir app, ligar, tempo…). Protocolo simples — funciona também com modelos locais pequenos:
 *   FERRAMENTA: nome | argumento
 */
object Agent {
    val TOOLS = linkedMapOf(
        "pesquisar" to "procura factos atuais na internet (notícias, pessoas, preços, resultados, datas, dúvidas)",
        "desenhar" to "gera uma imagem nova a partir de uma descrição",
        "imagens" to "procura fotografias reais de um tema",
        "app" to "abre uma app do telemóvel (nome da app)",
        "ligar" to "liga a um contacto (nome)",
        "tempo" to "diz o tempo atual e a previsão",
        "historia" to "cria uma história ilustrada para crianças",
        "bateria" to "consulta a bateria",
        "alarme" to "prepara alarme (hora HH:mm)",
        "temporizador" to "prepara temporizador (ex.: 5 minutos)",
        "lembrete" to "prepara lembrete (texto e hora ou duração)",
        "sms" to "prepara SMS (contacto: mensagem)",
    )

    fun systemPrompt(base: String): String = base + "\n\nFERRAMENTAS disponíveis:\n" +
        TOOLS.entries.joinToString("\n") { "- ${it.key}: ${it.value}" } +
        "\n\nSe a pergunta precisa de uma ferramenta, responde APENAS com uma linha: FERRAMENTA: nome | argumento" +
        "\nSe sabes responder sozinho, responde normalmente em português de Portugal, sem falar de ferramentas." +
        "\nUsa «pesquisar» sempre que a pergunta dependa de coisas recentes ou que não sabes com certeza."

    private val re = Regex("(?i)FERRAMENTA\\s*:\\s*([a-zçã]+)\\s*\\|?\\s*(.*)")

    fun parse(out: String): AgentStep {
        val m = re.matchEntire(out.trim())
        if (m != null && m.groupValues[1].lowercase() in TOOLS) return AgentStep.Tool(m.groupValues[1].lowercase(), m.groupValues[2].trim().trim('"', '«', '»').lineSequence().first().take(200))
        return AgentStep.Say(out.trim())
    }
}

/** Catálogo de modelos abertos prontos a correr no telemóvel (formato .task do MediaPipe/LiteRT) no Hugging Face. */
data class HubModel(val repo: String, val file: String, val mb: Int, val family: String)

object ModelHub {
    private val http = OkHttpClient.Builder().connectTimeout(12, TimeUnit.SECONDS).readTimeout(25, TimeUnit.SECONDS).build()
    private val ok = Regex("(?i)(qwen|gemma|smollm|phi)")

    private fun get(url: String): String = http.newCall(Request.Builder().url(url).header("User-Agent", "LuminLauncher/5.3").build())
        .execute().use { it.body?.string().orEmpty() }

    /** Procura repositórios litert-community sem acesso restrito e lista os ficheiros .task. */
    suspend fun search(query: String): List<HubModel> = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        val repos = runCatching {
            val arr = JSONArray(get("https://huggingface.co/api/models?author=litert-community&search=$q&sort=downloads&limit=25"))
            (0 until arr.length()).map { arr.getJSONObject(it) }
                .filter { it.optString("gated", "false") == "false" && ok.containsMatchIn(it.optString("id")) }
                .map { it.getString("id") }.take(8)
        }.getOrDefault(emptyList())
        val out = mutableListOf<HubModel>()
        for (repo in repos) runCatching {
            val tree = JSONArray(get("https://huggingface.co/api/models/$repo/tree/main"))
            for (i in 0 until tree.length()) {
                val f = tree.getJSONObject(i)
                val path = f.optString("path")
                val size = f.optLong("size", f.optJSONObject("lfs")?.optLong("size") ?: 0L)
                // só modelos de chat pequenos o suficiente para um telemóvel (≤ 2,6 GB) e com contexto curto/médio
                if (path.endsWith(".task") && size in 50_000_000L..2_600_000_000L)
                    out += HubModel(repo, path, (size / 1_048_576).toInt(), repo.substringAfter('/'))
            }
        }
        out.sortedBy { it.mb }
    }

    fun spec(m: HubModel): ModelSpec {
        val tpl = if (m.repo.contains("gemma", true)) Template.GEMMA else Template.CHATML
        val id = "hub_" + (m.repo + m.file).hashCode().toUInt().toString(16)
        return ModelSpec(id, m.family.replace('-', ' '), "${m.file.removeSuffix(".task")} · do Hugging Face", 
            "https://huggingface.co/${m.repo}/resolve/main/${m.file}", "lumin-hub-$id.task", m.mb, tpl)
    }
}

/** Decide se uma pergunta pede informação atual da internet — sem depender do modelo escolher a ferramenta. */
object WebIntent {
    private val explicit = Regex("^(pesquisa|procura|googla|busca|descobre|vê|ve)(-me)?\\s+(na\\s+(internet|net|web)\\s+|online\\s+)?(sobre\\s+|por\\s+)?(.+)$")
    private val fresh = listOf(
        "hoje", "ontem", "amanha", "esta semana", "agora", "ultimo", "ultima", "ultimos", "ultimas", "atual", "atualmente", "recente",
        "noticia", "novidade", "resultado", "quem ganhou", "quanto custa", "preco", "cotacao", "bitcoin", "euromilhoes", "classificacao",
        "jogo do", "jogo de", "campeonato", "quem e o", "quem e a", "quem foi", "quando e o", "quando e a", "quando foi", "quando e que",
        "onde fica", "quantos habitantes", "capital de", "presidente", "primeiro-ministro", "o que aconteceu", "o que se passa", "na internet", "na net", "2026", "2027",
    )

    /** Devolve a consulta a pesquisar, ou null se não for caso disso. */
    fun query(raw: String): String? {
        val n = norm(raw).trim().trimEnd('?', '!', '.')
        if (n.length < 6) return null
        if (n.startsWith("abre") || n.startsWith("liga") || n.startsWith("mensagem") || n.startsWith("gera") || n.startsWith("cria") || n.startsWith("desenha")) return null
        explicit.find(n)?.let { m -> m.groupValues[6].trim().takeIf { it.length >= 3 }?.let { return it } }
        return if (fresh.any { n.contains(it) }) n else null
    }
}

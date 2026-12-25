package pt.lumin.launcher

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

enum class Cat(val title: String) {
    POUPAR("💡 Poupar"),
    IA("🤖 Inteligência artificial"),
    ENTRETENIMENTO("🎬 Entretenimento"),
    DIA("🧭 Dia a dia"),
    DINHEIRO("💰 Dinheiro"),
    EMPRESAS("🏢 Para empresas"),
}

data class Service(
    val id: String,
    val name: String,
    val emoji: String,
    val desc: String,
    val cat: Cat,
    val url: String? = null,
    val apk: String? = null,          // prefixo do ficheiro na release do GitHub
    val match: List<String> = emptyList(), // palavras para reconhecer a app instalada
    val soon: Boolean = false,
    val beta: Boolean = false,
)

data class ApkAsset(val name: String, val url: String, val sizeMb: Double, val version: String?)

object Catalog {
    private const val UTM = "utm_source=lumin_launcher&utm_medium=app"
    private fun u(base: String) = base + (if (base.contains("?")) "&" else "?") + UTM

    val all = listOf(
        // Poupar
        Service("poupar", "Poupar na fatura", "💡", "Luz, gás, internet e telemóvel. Pedido grátis, um especialista liga-te.", Cat.POUPAR),
        Service("simulador", "Simulador de energia", "⚡", "Compara tarifários de luz e vê quanto podes poupar.", Cat.POUPAR,
            url = u("https://simuladorsolucoesdiferentes.netlify.app/")),
        Service("loja", "Loja Soluções Diferentes", "🛒", "Produtos e ofertas da Soluções Diferentes.", Cat.POUPAR,
            url = u("https://solucoesdiferentes.myshopify.com/")),
        // IA
        Service("luminai", "LUMIN AI", "🤖", "Chat, imagens, ebooks, slides e redes sociais com IA.", Cat.IA,
            url = u("https://elaborate-begonia-9d097b.netlify.app/")),
        Service("animation", "LUMIN Animation", "🎬", "Histórias e desenhos animados com IA — especial Natal 🎄", Cat.IA,
            url = u("https://luminai.pt/animation/"), apk = "LUMIN-Animation", match = listOf("animation")),
        Service("agentes", "Agentes LUMIN", "🧠", "270+ especialistas em português: vendas, TikTok, apps, contratos, dinheiro… até sem internet.", Cat.IA),
        Service("studio", "LUMIN Estúdio", "✨", "Sites ao vivo, imagens, histórias, PDFs e APKs com IA.", Cat.IA),
        Service("music", "LUMIN Music", "🎵", "A IA compõe letra, acordes e instrumental.", Cat.IA),
        Service("pdfs", "LUMIN PDFs", "📄", "Propostas, orçamentos, CVs e relatórios em PDF.", Cat.IA),
        Service("apks", "Fábrica de APKs", "📦", "Transforma um site numa app Android.", Cat.IA),
        // Entretenimento
        Service("filmes", "LUMIN Filmes", "🎬", "Milhares de filmes e séries clássicos, a tocar na app.", Cat.ENTRETENIMENTO),
        Service("kids", "LUMIN Kids", "😊", "Histórias ilustradas e lidas em voz alta, criadas para os teus filhos.", Cat.ENTRETENIMENTO),
        Service("tv", "LUMIN TV", "📺", "Os filmes LUMIN no ecrã grande da tua televisão.", Cat.ENTRETENIMENTO, url = u("https://luminai.pt/tv/")),
        Service("games", "LUMIN Jogos", "🎮", "Jogos dentro da app, para toda a família — sem instalar nada.", Cat.ENTRETENIMENTO,
            url = u("https://luminai.pt/games/"), apk = "LUMIN-AI-GAMES", match = listOf("games", "natal")),
        Service("world", "LUMIN World", "🌍", "Um mundo para explorar, construir e jogar (em testes).", Cat.ENTRETENIMENTO,
            apk = "LUMIN-World", match = listOf("world"), beta = true),
        Service("portorun", "Porto Run: Lendas", "⚽", "Cromos, quiz e manager das lendas do futebol.", Cat.ENTRETENIMENTO,
            apk = "PortoRun", match = listOf("porto run", "portorun")),
        // Dia a dia
        Service("social", "LUMIN Social", "💬", "Fotos, vídeos e conversas encriptadas — funciona até sem internet.", Cat.DIA,
            url = u("https://mistwr.github.io/Lumin-app/social/"), match = listOf("social")),
        Service("browser", "LUMIN Browser", "🌐", "O navegador LUMIN: rápido, sem anúncios, com modo privado e IA.", Cat.DIA,
            match = listOf("lumin browser")),
        Service("control", "LUMIN Control", "🎮", "Comando universal: TV pelo Wi-Fi, infravermelhos e os teus outros telemóveis.", Cat.DIA,
            match = listOf("lumin control")),
        Service("emergency", "LUMIN Emergency", "🚨", "SOS 112, localização, lanterna, sirene e guias offline.", Cat.DIA),
        Service("ementas", "LUMIN Ementas", "🍽️", "Ementa semanal pelo teu orçamento, com lista de compras.", Cat.DIA),
        // Dinheiro
        Service("money", "LUMIN Money", "💰", "Cripto, câmbios e análise com IA.", Cat.DINHEIRO),
        Service("financeiro", "LUMIN Financeiro", "📊", "Controla despesas, receitas e orçamentos (em testes).", Cat.DINHEIRO,
            apk = "LUMIN-Financeiro", match = listOf("financeiro"), beta = true),
        Service("trader", "LUMIN AI Trader", "📈", "Análise de mercados com IA.", Cat.DINHEIRO,
            apk = "LUMIN-AI-Trader", match = listOf("trader"), beta = true),
        // Empresas
        Service("analise", "Análise grátis", "🔍", "Diagnóstico gratuito do teu negócio com IA.", Cat.EMPRESAS,
            url = u("https://luminai.pt/analise-gratuita/")),
        Service("webcraft", "LUMIN Webcraft", "🌐", "Sites criados ao vivo com IA — e viram APK.", Cat.EMPRESAS),
        Service("sddialer", "SD Dialer", "📞", "CRM e marcador para equipas comerciais.", Cat.EMPRESAS,
            url = u("https://luminai.pt/sd-dialer-empresas/")),

        Service("jarvis", "LUMIN Jarvis Enterprise", "🦾", "Assistente com IA que responde, organiza e automatiza o trabalho da tua empresa (em testes).", Cat.EMPRESAS,
            apk = "LUMIN-AI-JARVIS", match = listOf("jarvis"), beta = true),
        Service("seguranca", "LUMIN Security AI", "🛡️", "Segurança e testes autorizados com IA.", Cat.EMPRESAS,
            url = u("https://luminai.pt/seguranca/"), apk = "LUMIN-Security", match = listOf("security", "seguranca"), beta = true),
        Service("pro", "LUMIN Pro", "⭐", "Planos LUMIN AI com mais IA e apoio dedicado para profissionais.", Cat.EMPRESAS,
            url = u("https://luminai.pt/pro/")),
    ).filter { (BuildConfig.HEALTH || it.id != "emergency") && (BuildConfig.FIN || it.id != "money") }
        .mapNotNull { s ->
            // Versão Google Play: sem finanças/mercados, sem segurança ofensiva e sem descarregar APKs de fora da Play.
            when {
                BuildConfig.FIN -> s
                s.cat == Cat.DINHEIRO || s.id == "seguranca" -> null
                s.apk != null -> if (s.url != null) s.copy(apk = null) else null
                else -> s
            }
        }

    /** Ações especiais que o LUMIN sugere no chat (não aparecem no Hub). */
    val special = listOf(
        Service("_notif", "Ativar leitura de notificações", "🔔", "Permite ao LUMIN ler-te as notificações.", Cat.DIA),
        Service("_assist", "LUMIN no botão lateral", "🎙️", "Mantém o botão lateral premido para falar com o LUMIN.", Cat.DIA),
    )

    /** Serviços que abrem no Estúdio LUMIN (dentro da app). "" = início do Estúdio. */
    fun studioView(id: String): String? = when (id) {
        "studio" -> ""; "filmes" -> "films"; "emergency" -> if (BuildConfig.HEALTH) "sos" else null; "money" -> if (BuildConfig.FIN) "money" else null; "ementas" -> "menu"
        "music" -> "music"; "webcraft" -> "web"; "pdfs" -> "pdf"; "apks" -> "apk"; "agentes" -> "agents"; "games" -> "games"
        else -> null
    }

    fun byId(id: String) = all.firstOrNull { it.id == id } ?: special.firstOrNull { it.id == id }

    fun installed(s: Service, apps: List<AppEntry>): AppEntry? {
        if (s.match.isEmpty()) return null
        return apps.firstOrNull { a ->
            val l = norm(a.label)
            s.match.any { l.contains(it) } && (l.contains("lumin") || s.id == "portorun")
        }
    }

    fun asset(s: Service, assets: List<ApkAsset>): ApkAsset? =
        s.apk?.let { key -> assets.firstOrNull { it.name.startsWith(key, ignoreCase = true) } }

    /** Nome bonito a partir do ficheiro: "LUMIN-Foto-Magica-v1.2.apk" → "Foto Magica". */
    fun prettyName(file: String): String {
        val base = file.substringBeforeLast('.')
            .replace(Regex("[-_ ]v?\\d+(\\.\\d+)+.*$"), "")
            .replace(Regex("(?i)[-_ ]?(release|debug|signed|universal|arm64.*)$"), "")
            .replace(Regex("(?i)^lumin[-_ ]*(ai[-_ ]+)?"), "")
        val words = base.split(Regex("[-_ ]+")).filter { it.isNotBlank() }
        return words.joinToString(" ") { w -> if (w.length <= 3 && w.all { it.isUpperCase() }) w else w.replaceFirstChar { it.uppercase() } }
            .ifBlank { file.substringBeforeLast('.') }
    }

    /** APKs publicadas no GitHub que ainda não estão no catálogo — aparecem sozinhas no Hub. */
    fun extras(assets: List<ApkAsset>): List<ApkAsset> = assets
        .filter { a -> all.none { s -> s.apk != null && a.name.startsWith(s.apk, ignoreCase = true) } }
        .filterNot { it.name.startsWith("LUMIN-Launcher", ignoreCase = true) }
        .groupBy { prettyName(it.name).lowercase() }
        .map { (_, v) -> v.maxWithOrNull { x, y -> if (ReleaseRepo.isNewer(x.version, y.version ?: "0")) 1 else if (x.version == y.version) 0 else -1 } ?: v.first() }
        .sortedBy { prettyName(it.name) }

    /** Sugestão de serviço com base no que a pessoa escreveu no chat. */
    fun suggest(text: String): Service? {
        val t = " " + norm(text) + " "
        fun has(vararg w: String) = w.any { t.contains(it) }
        return when {
            has("fatura", "eletricidade", "electricidade", " luz ", " gas ", "tarifario", "fibra", "internet",
                " net ", "operadora", " meo", " nos ", "vodafone", " digi", "telemovel", "poupar", "pago muito") -> byId("poupar")
            BuildConfig.HEALTH && has("emergencia", " 112", "socorro", "primeiros socorros") -> byId("emergency")
            has(" filme", " serie", "cinema") -> byId("filmes")
            has("jantar", "almoco", "ementa", "receita", "lista de compras") -> byId("ementas")
            has(" site", "website", "loja online", "presenca online") -> byId("webcraft")
            has(" agente", "especialista", "consultor") -> byId("agentes")
            has(" jogo", " jogar", "jogos") -> byId("games")
            BuildConfig.FIN && has("criptomoeda", " cripto", "bitcoin", "bolsa", "acoes") -> byId("money")
            else -> null
        }
    }
}

object ReleaseRepo {
    private const val API = "https://api.github.com/repos/mistwr/lumin-apps/releases/latest"

    fun fetch(): List<ApkAsset> {
        val c = URL(API).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 15_000
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.setRequestProperty("User-Agent", "LUMIN-Launcher")
        return try {
            if (c.responseCode !in 200..299) return emptyList()
            val json = JSONObject(c.inputStream.bufferedReader().readText())
            val arr = json.optJSONArray("assets") ?: return emptyList()
            (0 until arr.length()).map { i ->
                val a = arr.getJSONObject(i)
                val name = a.getString("name")
                ApkAsset(
                    name = name,
                    url = a.getString("browser_download_url"),
                    sizeMb = a.optLong("size") / 1_048_576.0,
                    version = Regex("[-_]v?(\\d+(?:\\.\\d+)+)").find(name)?.groupValues?.get(1)
                )
            }.filter { it.name.endsWith(".apk", ignoreCase = true) }
        } finally {
            c.disconnect()
        }
    }

    fun installedVersion(ctx: Context, pkg: String): String? =
        runCatching { ctx.packageManager.getPackageInfo(pkg, 0).versionName }.getOrNull()

    fun isNewer(remote: String?, local: String?): Boolean {
        if (remote == null || local == null) return false
        val r = remote.trimStart('v').split(".").map { it.toIntOrNull() ?: 0 }
        val l = local.trimStart('v').split(Regex("[.\\-]")).map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(r.size, l.size)) {
            val a = r.getOrElse(i) { 0 }
            val b = l.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    /** Descarrega o APK para Transferências; a pessoa toca na notificação para instalar. */
    fun download(ctx: Context, asset: ApkAsset): Boolean = runCatching {
        val dm = ctx.getSystemService(DownloadManager::class.java)
        val req = DownloadManager.Request(Uri.parse(asset.url))
            .setTitle(asset.name)
            .setDescription("Toca aqui quando terminar para instalar")
            .setMimeType("application/vnd.android.package-archive")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, asset.name)
        dm.enqueue(req)
        true
    }.getOrElse {
        start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(asset.url)))
        false
    }
}

object Leads {
    private const val URL_LEADS = "https://imaginative-flan-e3a8a5.netlify.app/api/lumin/lead"

    fun send(ctx: Context, data: Map<String, String>): Boolean {
        val prefs = ctx.getSharedPreferences("lumin", Context.MODE_PRIVATE)
        val sid = prefs.getString("session_id", null) ?: java.util.UUID.randomUUID().toString().also {
            prefs.edit().putString("session_id", it).apply()
        }
        val body = JSONObject(
            data + mapOf(
                "page_url" to "android-app://pt.lumin.launcher/poupar",
                "utm" to "utm_source=lumin_launcher&utm_medium=app&utm_campaign=poupar",
                "session_id" to sid,
            )
        ).toString()
        val c = URL(URL_LEADS).openConnection() as HttpURLConnection
        return try {
            c.requestMethod = "POST"
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(body.toByteArray()) }
            val code = c.responseCode
            val resp = runCatching { (if (code < 400) c.inputStream else c.errorStream).bufferedReader().readText() }.getOrDefault("")
            code in 200..299 && runCatching { JSONObject(resp).optBoolean("ok", false) }.getOrDefault(false)
        } catch (e: Exception) {
            false
        } finally {
            c.disconnect()
        }
    }
}

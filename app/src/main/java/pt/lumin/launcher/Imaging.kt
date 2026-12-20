package pt.lumin.launcher

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.coroutines.resume

private suspend fun <T> Task<T>.await(): T? = suspendCancellableCoroutine { c ->
    addOnSuccessListener { c.resume(it) }
    addOnFailureListener { c.resume(null) }
}

// ---------------- Gerar imagens ----------------

/** Contextos de geração: cada um ajusta o estilo e o formato da imagem. */
enum class ImgStyle(val label: String, val emoji: String, val suffix: String, val w: Int, val h: Int, val keys: List<String>) {
    AUTO("Auto", "✨", "high quality, detailed, beautiful lighting", 1024, 1024, emptyList()),
    NATAL("Natal", "🎄", "cozy christmas atmosphere, warm fairy lights, snow, festive red and gold, magical, cinematic lighting, ultra detailed", 1024, 1024,
        listOf("natal", "natalicio", "natalicia", "pai natal", "presepio", "arvore de natal", "renas", "rena", "consoada", "boas festas", "neve")),
    POSTAL("Postal de Natal", "💌", "elegant christmas greeting card illustration, festive border, red and gold, snowflakes, warm cozy, empty space at the top for text, vertical", 896, 1280,
        listOf("postal", "cartao de natal", "postal de natal", "cartao de boas festas")),
    FOTO("Foto real", "📷", "photorealistic photograph, 35mm, natural light, sharp focus, ultra detailed", 1024, 1024,
        listOf("foto", "fotografia", "realista", "real")),
    WALL("Wallpaper", "📱", "phone wallpaper, vertical composition, cinematic, vivid colors, ultra detailed, no text", 768, 1365,
        listOf("wallpaper", "fundo", "papel de parede", "ecra")),
    LOGO("Logo", "🔷", "minimal vector logo, flat design, centered, clean white background, professional brand mark", 1024, 1024,
        listOf("logo", "logotipo", "marca", "icone")),
    POSTER("Post / Anúncio", "📣", "social media advertising visual, bold composition, studio lighting, commercial, eye-catching", 1080, 1350,
        listOf("anuncio", "post", "instagram", "poster", "cartaz", "publicidade", "promo")),
    PRODUTO("Produto", "🛍️", "professional product photography, studio softbox lighting, clean background, high-end commercial", 1024, 1024,
        listOf("produto", "loja", "embalagem")),
    ANIME("Anime", "🌸", "anime style illustration, studio quality, vibrant, detailed line art", 1024, 1024,
        listOf("anime", "manga", "desenho animado", "cartoon")),
    ARTE3D("3D", "🧊", "3d render, octane, soft global illumination, cute stylized, high detail", 1024, 1024,
        listOf("3d", "render", "boneco")),
    ARTE("Arte", "🎨", "digital painting, artstation trending, dramatic light, masterpiece", 1024, 1024,
        listOf("pintura", "arte", "quadro", "ilustracao"));

    companion object {
        fun detect(normPrompt: String): ImgStyle =
            listOf(POSTAL, NATAL).firstOrNull { st -> st.keys.any { normPrompt.contains(it) } } ?: entries.firstOrNull { st -> st.keys.any { k -> Regex("\\b" + Regex.escape(k) + "\\b").containsMatchIn(normPrompt) } } ?: AUTO
    }
}

/** Resultado de pesquisa de imagens livres (Openverse — Creative Commons). */
data class FreeImage(val thumb: String, val url: String, val title: String, val creator: String, val license: String, val page: String)

object ImageSearch {
    fun search(query: String, n: Int = 12): List<FreeImage> = runCatching {
        val u = "https://api.openverse.org/v1/images/?page_size=$n&mature=false&q=" + URLEncoder.encode(query, "UTF-8")
        val c = URL(u).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 15_000
        c.setRequestProperty("User-Agent", "LUMIN-Launcher")
        val body = try { c.inputStream.bufferedReader().readText() } finally { c.disconnect() }
        val arr = org.json.JSONObject(body).optJSONArray("results") ?: return emptyList()
        (0 until arr.length()).map { arr.getJSONObject(it) }.map { o ->
            FreeImage(
                thumb = o.optString("thumbnail").ifBlank { o.optString("url") },
                url = o.optString("url"),
                title = o.optString("title"),
                creator = o.optString("creator"),
                license = ("CC " + o.optString("license").uppercase() + " " + o.optString("license_version")).trim(),
                page = o.optString("foreign_landing_url"),
            )
        }.filter { it.thumb.startsWith("http") }
    }.getOrDefault(emptyList())

    /** Descarrega uma imagem (miniatura ou original) para cache e devolve o ficheiro. */
    fun fetch(ctx: Context, url: String): File? = runCatching {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 30_000
        c.setRequestProperty("User-Agent", "LUMIN-Launcher")
        try {
            if (c.responseCode !in 200..299) return null
            val dir = File(ctx.cacheDir, "web").apply { mkdirs() }
            val f = File(dir, "img_" + url.hashCode().toUInt().toString() + ".jpg")
            if (!f.exists() || f.length() == 0L) c.inputStream.use { i -> f.outputStream().use { i.copyTo(it) } }
            f
        } finally { c.disconnect() }
    }.getOrNull()
}

object ImageGen {
    /** Motivo da última falha (para mostrar ao utilizador). */
    @Volatile var lastError: String? = null

    private fun save(ctx: Context, bytes: ByteArray, ext: String = "jpg"): File {
        val dir = File(ctx.cacheDir, "gen").apply { mkdirs() }
        val f = File(dir, "lumin_${System.currentTimeMillis()}.jpg")
        if (ext == "jpg") f.writeBytes(bytes)
        else {
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return f.apply { writeBytes(bytes) }
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 94, it) }
        }
        return f
    }

    /** Pollinations (grátis). Devolve bytes da imagem ou null com lastError preenchido. */
    private fun pollinations(prompt: String, style: ImgStyle, model: String, enhance: Boolean): ByteArray? {
        val seed = (0..999_999).random()
        val url = "https://image.pollinations.ai/prompt/" + URLEncoder.encode(prompt.take(700), "UTF-8").replace("+", "%20") +
            "?width=${style.w}&height=${style.h}&nologo=true&private=true&safe=true&model=$model&seed=$seed" + if (enhance) "&enhance=true" else ""
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 5_000; c.readTimeout = 12_000
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) LUMINLauncher/4")
        c.setRequestProperty("Accept", "image/*")
        return try {
            val code = c.responseCode
            val type = c.contentType.orEmpty()
            if (code !in 200..299 || !type.startsWith("image")) {
                lastError = when (code) {
                    402 -> "quota de imagens indisponível (402)"
                    429 -> "o serviço grátis está ocupado (demasiados pedidos)"
                    in 500..599 -> "o serviço grátis está em baixo (erro $code)"
                    else -> "resposta inesperada ($code)"
                }
                null
            } else c.inputStream.use { it.readBytes() }.takeIf { it.size > 2_000 }
        } finally { c.disconnect() }
    }

    /** AI Horde: rede comunitária grátis de GPUs (mais lenta, mas quase sempre disponível). */
    private fun horde(prompt: String, style: ImgStyle, onStatus: (String) -> Unit): ByteArray? {
        fun req(path: String, body: String? = null): String {
            val c = URL("https://aihorde.net/api/v2/$path").openConnection() as HttpURLConnection
            c.connectTimeout = 20_000; c.readTimeout = 30_000
            c.setRequestProperty("apikey", "0000000000")
            c.setRequestProperty("Client-Agent", "LUMIN-Launcher:4:luminai.pt")
            c.setRequestProperty("Content-Type", "application/json")
            if (body != null) { c.requestMethod = "POST"; c.doOutput = true; c.outputStream.use { it.write(body.toByteArray()) } }
            return try { (if (c.responseCode in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.readText().orEmpty() } finally { c.disconnect() }
        }
        val w = if (style.w > style.h) 768 else 512
        val h = if (style.h > style.w) 768 else 512
        val body = org.json.JSONObject()
            .put("prompt", prompt.take(500))
            .put("params", org.json.JSONObject().put("width", w).put("height", h).put("steps", 20).put("n", 1))
            .put("nsfw", false).put("censor_nsfw", true).put("r2", true).put("trusted_workers", false)
            .toString()
        val id = org.json.JSONObject(req("generate/async", body)).optString("id").ifBlank { lastError = "rede comunitária indisponível"; return null }
        val t0 = System.currentTimeMillis()
        while (System.currentTimeMillis() - t0 < 180_000) {
            Thread.sleep(4_000)
            val st = runCatching { org.json.JSONObject(req("generate/check/$id")) }.getOrNull() ?: continue
            if (st.optBoolean("faulted")) { lastError = "a rede comunitária falhou"; return null }
            if (st.optBoolean("done")) {
                val gens = org.json.JSONObject(req("generate/status/$id")).optJSONArray("generations") ?: return null
                val imgUrl = gens.optJSONObject(0)?.optString("img").orEmpty()
                if (imgUrl.isBlank()) return null
                val c = URL(imgUrl).openConnection() as HttpURLConnection
                c.connectTimeout = 20_000; c.readTimeout = 60_000
                return try { c.inputStream.use { it.readBytes() } } finally { c.disconnect() }
            }
            val pos = st.optInt("queue_position")
            val secs = (System.currentTimeMillis() - t0) / 1000
            onStatus(if (pos > 0) "Na fila da rede comunitária · posição $pos · ${secs}s ⏳" else "A pintar na rede comunitária · ${secs}s 🎨")
        }
        lastError = "a rede comunitária demorou demasiado"
        return null
    }

    /**
     * Gera na nuvem com várias tentativas: Pollinations (flux) → Pollinations (turbo) → AI Horde.
     * onStatus mostra o que está a acontecer.
     */
    fun generate(ctx: Context, prompt: String, style: ImgStyle = ImgStyle.AUTO, onStatus: (String) -> Unit = {}): File? {
        lastError = null
        val full = "$prompt, ${style.suffix}"
        val attempts = listOf("flux" to true, "flux" to false, "turbo" to false)
        for ((i, a) in attempts.withIndex()) {
            val bytes = runCatching { pollinations(full, style, a.first, a.second) }
                .getOrElse { e ->
                    lastError = when (e) {
                        is java.net.UnknownHostException -> "sem internet (não encontro o servidor)"
                        is java.net.SocketTimeoutException -> "o servidor demorou demasiado"
                        else -> e.message ?: e.javaClass.simpleName
                    }
                    null
                }
            if (bytes != null) return save(ctx, bytes)
            if (lastError?.startsWith("sem internet") == true || lastError?.contains("(402)") == true) return null
            if (i < attempts.lastIndex) {
                onStatus("A tentar outra vez (${i + 2}/3)… ☁️")
                Thread.sleep(if (lastError?.contains("ocupado") == true) 6_000L else 2_000L)
            }
        }
        onStatus("Servidor rápido ocupado — a usar a rede comunitária (pode demorar ~1 min)… 🌍")
        val bytes = runCatching { horde(full, style, onStatus) }.getOrElse { lastError = it.message; null }
        return bytes?.let { save(ctx, it, "webp") }
    }

    /** Guarda em Imagens/LUMIN e devolve o Uri (também serve para partilhar). */
    fun saveToGallery(ctx: Context, file: File): Uri? = runCatching {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, file.name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/LUMIN")
        }
        val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        ctx.contentResolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
        uri
    }.getOrNull()

    fun share(ctx: Context, file: File) {
        val uri = saveToGallery(ctx, file) ?: return
        val i = Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        start(ctx, Intent.createChooser(i, "Partilhar imagem"))
    }
}

/** Carrega uma imagem reduzida (para mostrar no chat sem gastar memória). */
fun loadThumb(ctx: Context, src: String, max: Int = 900): Bitmap? = runCatching {
    val open = { if (src.startsWith("content:") || src.startsWith("file:")) ctx.contentResolver.openInputStream(Uri.parse(src)) else File(src).inputStream() }
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    open()?.use { BitmapFactory.decodeStream(it, null, o) }
    var s = 1
    while (o.outWidth / s > max || o.outHeight / s > max) s *= 2
    open()?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s }) }
}.getOrNull()

// ---------------- Ler imagens (no telemóvel, sem internet) ----------------

data class VisionResult(val text: String, val labels: List<String>)

data class Bill(val supplier: String?, val total: String?, val kwh: String?, val power: String?, val kind: String)

object Vision {
    private val labelPt = mapOf(
        "Person" to "pessoa", "Food" to "comida", "Dog" to "cão", "Cat" to "gato", "Car" to "carro", "Plant" to "planta",
        "Sky" to "céu", "Building" to "edifício", "Text" to "texto", "Paper" to "papel", "Smile" to "sorriso",
        "Flower" to "flor", "Tree" to "árvore", "Beach" to "praia", "Sea" to "mar", "Phone" to "telemóvel",
        "Computer" to "computador", "Screenshot" to "captura de ecrã", "Receipt" to "recibo", "Document" to "documento",
        "Clothing" to "roupa", "Shoe" to "sapato", "Bag" to "mala", "Cake" to "bolo", "Pizza" to "pizza", "Drink" to "bebida",
    )

    suspend fun analyze(ctx: Context, uri: Uri): VisionResult {
        val img = runCatching { InputImage.fromFilePath(ctx, uri) }.getOrNull() ?: return VisionResult("", emptyList())
        val text = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).process(img).await()?.text.orEmpty()
        val labels = ImageLabeling.getClient(ImageLabelerOptions.Builder().setConfidenceThreshold(0.7f).build())
            .process(img).await().orEmpty().map { labelPt[it.text] ?: it.text.lowercase() }
        return VisionResult(text.trim(), labels.take(6))
    }

    /** OCR de várias páginas (PDF) — junta o texto; etiquetas só da primeira. */
    suspend fun analyzeBitmaps(pages: List<android.graphics.Bitmap>): VisionResult {
        if (pages.isEmpty()) return VisionResult("", emptyList())
        val rec = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val sb = StringBuilder()
        for (pg in pages) sb.append(rec.process(InputImage.fromBitmap(pg, 0)).await()?.text.orEmpty()).append('\n')
        val text = sb.toString()
        return VisionResult(text.trim(), emptyList())
    }

    private val suppliers = listOf("EDP", "Endesa", "Iberdrola", "Galp", "Goldenergy", "Repsol", "SU Eletricidade", "Luzboa",
        "Coopernico", "MEO", "NOS", "Vodafone", "DIGI", "NOWO", "Plenitude", "Muon", "Ibelectra", "YesEnergy")

    /** Reconhece uma fatura de luz/gás/telecom e tira os números principais. */
    fun bill(text: String): Bill? {
        val n = norm(text)
        val isEnergy = n.contains("kwh") || n.contains("potencia contratada") || n.contains("eletricidade") || n.contains("electricidade") || n.contains("gas natural")
        val isTelecom = Regex("\\b(fibra|tarifario|pacote|mensalidade|internet|telemovel)\\b").containsMatchIn(n) && (n.contains("fatura") || n.contains("factura"))
        if (!isEnergy && !isTelecom) return null
        val supplier = suppliers.firstOrNull { text.contains(it, ignoreCase = true) }
        val total = Regex("(?i)(total\\s*(a\\s*pagar|da\\s*fatura|fatura)?|valor\\s*a\\s*pagar|montante)[^0-9]{0,25}(\\d{1,4}[.,]\\d{2})").find(text)?.groupValues?.get(3)
            ?: Regex("(\\d{1,4}[.,]\\d{2})\\s*€").findAll(text).map { it.groupValues[1] }.maxByOrNull { it.replace(",", ".").toDoubleOrNull() ?: 0.0 }
        val kwh = Regex("(?i)(\\d{1,5}(?:[.,]\\d+)?)\\s*kwh").find(text)?.groupValues?.get(1)
        val power = Regex("(?i)(\\d{1,2}[.,]\\d{1,2})\\s*kva").find(text)?.groupValues?.get(1)
        return Bill(supplier, total, kwh, power, if (isEnergy) (if (n.contains("gas natural")) "gás" else "luz") else "telecomunicações")
    }
}

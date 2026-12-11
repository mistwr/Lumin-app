package pt.lumin.launcher

import android.app.DownloadManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.StatFs
import com.google.mediapipe.framework.image.BitmapExtractor
import com.google.mediapipe.tasks.vision.imagegenerator.ImageGenerator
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
import java.util.zip.ZipInputStream

sealed interface EngineState {
    data object Missing : EngineState
    data class Downloading(val progress: Float, val mb: Int, val totalMb: Int) : EngineState
    data class Installing(val progress: Float) : EngineState
    data object Ready : EngineState
    data class Error(val msg: String) : EngineState
}

/**
 * Motor de imagem LOCAL: Stable Diffusion 1.5 a correr no próprio telemóvel (MediaPipe, GPU).
 * Ilimitado, grátis e privado — nada sai do telemóvel. Precisa de ~1,9 GB e de um telemóvel forte.
 */
class ImageEngine(private val app: Context, private val scope: CoroutineScope) {
    companion object {
        const val URL = "https://huggingface.co/On-device/stable-diffusion-v1-5-mediapipe/resolve/main/sd15-mediapipe.zip"
        const val SIZE_MB = 1818
        const val DEFAULT_STEPS = 20
    }

    val state = MutableStateFlow<EngineState>(EngineState.Missing)
    private val prefs = app.getSharedPreferences("lumin_imgengine", Context.MODE_PRIVATE)
    private val dm = app.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    private val base get() = app.getExternalFilesDir("imagegen")!!
    private val dir get() = File(base, "sd15")
    private val zip get() = File(base, "sd15.zip")
    private val ok get() = File(dir, ".ok")
    private var poll: Job? = null
    private var gen: ImageGenerator? = null
    private val lock = Mutex()
    /** Motivo da última falha do motor local. */
    @Volatile var lastError: String? = null

    init { refresh() }

    /** true se a app foi fechada a meio de uma geração (quase sempre falta de memória). Só devolve true uma vez. */
    fun consumeCrash(): Boolean {
        val c = prefs.getBoolean("gen_running", false)
        if (c) prefs.edit().putBoolean("gen_running", false).apply()
        return c
    }
    fun ramOk(): Boolean = pt.lumin.launcher.Device.ramGb(app) >= 6.3

    fun refresh() {
        if (ok.exists()) { state.value = EngineState.Ready; return }
        if (state.value is EngineState.Installing) return
        val id = prefs.getLong("dl", -1)
        when {
            id != -1L -> watch(id)
            zip.exists() && zip.length() > SIZE_MB * 1_000_000L -> install()
            state.value !is EngineState.Error -> state.value = EngineState.Missing
        }
    }

    fun freeGb(): Double = runCatching { StatFs(base.path).availableBytes / 1e9 }.getOrDefault(0.0)

    fun download() {
        if (freeGb() < 4.0) {
            state.value = EngineState.Error("Precisas de ~4 GB livres para instalar (tens %.1f GB).".format(freeGb()))
            return
        }
        poll?.cancel()
        runCatching { zip.delete(); dir.deleteRecursively() }
        val req = DownloadManager.Request(Uri.parse(URL))
            .setTitle("LUMIN · Motor de imagem local")
            .setDescription("Stable Diffusion no teu telemóvel (~1,9 GB)")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(app, "imagegen", "sd15.zip")
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(false)
        val id = dm.enqueue(req)
        prefs.edit().putLong("dl", id).apply()
        state.value = EngineState.Downloading(0f, 0, SIZE_MB)
        watch(id)
    }

    private fun watch(id: Long) {
        poll?.cancel()
        poll = scope.launch(Dispatchers.IO) {
            while (isActive) {
                val c = dm.query(DownloadManager.Query().setFilterById(id)) ?: break
                var done = false
                c.use {
                    if (!it.moveToFirst()) {
                        prefs.edit().remove("dl").apply(); state.value = EngineState.Missing; done = true
                    } else {
                        val st = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                        val so = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                        val tot = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                        when (st) {
                            DownloadManager.STATUS_SUCCESSFUL -> { prefs.edit().remove("dl").apply(); done = true; install() }
                            DownloadManager.STATUS_FAILED -> {
                                prefs.edit().remove("dl").apply(); done = true
                                state.value = EngineState.Error("O download falhou. Verifica a internet e o espaço livre.")
                            }
                            else -> state.value = EngineState.Downloading(
                                if (tot > 0) so.toFloat() / tot else 0f, (so / 1_048_576).toInt(),
                                if (tot > 0) (tot / 1_048_576).toInt() else SIZE_MB)
                        }
                    }
                }
                if (done) break
                delay(800)
            }
        }
    }

    /** Descompacta o modelo (1040 ficheiros de pesos) para a pasta do motor. */
    private fun install() {
        state.value = EngineState.Installing(0f)
        scope.launch(Dispatchers.IO) {
            runCatching {
                dir.deleteRecursively(); dir.mkdirs()
                val total = zip.length().toFloat()
                var read = 0L
                ZipInputStream(zip.inputStream().buffered(1 shl 16)).use { z ->
                    while (true) {
                        val e = z.nextEntry ?: break
                        val name = File(e.name).name
                        if (e.isDirectory || name.isBlank() || name.startsWith(".")) continue
                        File(dir, name).outputStream().buffered(1 shl 16).use { out ->
                            val buf = ByteArray(1 shl 16)
                            while (true) {
                                val n = z.read(buf); if (n < 0) break
                                out.write(buf, 0, n); read += n
                            }
                        }
                        state.value = EngineState.Installing((read / (total * 1.0f)).coerceIn(0f, 0.99f))
                    }
                }
                val count = dir.listFiles()?.size ?: 0
                if (count < 1000) error("modelo incompleto ($count ficheiros)")
                ok.writeText("sd15")
                zip.delete()
                state.value = EngineState.Ready
            }.onFailure {
                dir.deleteRecursively()
                state.value = EngineState.Error("Não consegui instalar o motor: ${it.message}. Tenta outra vez.")
            }
        }
    }

    fun delete() {
        poll?.cancel()
        prefs.getLong("dl", -1).takeIf { it != -1L }?.let { runCatching { dm.remove(it) } }
        prefs.edit().remove("dl").apply()
        scope.launch(Dispatchers.IO) {
            lock.withLock { runCatching { gen?.close() }; gen = null }
            runCatching { zip.delete(); dir.deleteRecursively() }
            state.value = EngineState.Missing
        }
    }

    /**
     * Gera uma imagem 512×512 no telemóvel. onStep(passo, total) mostra o progresso.
     * Devolve null se falhar (ex.: GPU sem suporte).
     */
    suspend fun generate(prompt: String, steps: Int = DEFAULT_STEPS, seed: Int = (0..99999).random(), onStep: (Int, Int) -> Unit = { _, _ -> }): File? =
        lock.withLock {
            withContext(Dispatchers.Default) {
                prefs.edit().putBoolean("gen_running", true).commit()
                runCatching<File> {
                    if ((dir.listFiles()?.size ?: 0) < 1000) error("modelo incompleto — reinstala o motor")
                    val g = gen ?: ImageGenerator.createFromOptions(
                        app,
                        ImageGenerator.ImageGeneratorOptions.builder()
                            .setImageGeneratorModelDirectory(dir.absolutePath)
                            .build()
                    ).also { gen = it }
                    g.setInputs(prompt, steps, seed)
                    var result: com.google.mediapipe.tasks.vision.imagegenerator.ImageGeneratorResult? = null
                    for (i in 0 until steps) {
                        val last = i == steps - 1
                        val r = g.execute(last)
                        if (last) result = r
                        onStep(i + 1, steps)
                    }
                    val bmp: Bitmap = BitmapExtractor.extract(result!!.generatedImage())
                    val out = File(File(app.cacheDir, "gen").apply { mkdirs() }, "lumin_local_${System.currentTimeMillis()}.jpg")
                    out.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 94, it) }
                    out
                }.onSuccess { lastError = null }.getOrElse { e ->
                    lastError = when (e) {
                        is OutOfMemoryError -> "memória insuficiente neste telemóvel"
                        else -> (e.message ?: e.javaClass.simpleName).take(160)
                    }
                    android.util.Log.e("LUMIN", "Motor local falhou", e)
                    runCatching { gen?.close() }; gen = null
                    null
                }.also { prefs.edit().putBoolean("gen_running", false).commit() }
            }
        }

    /** Fecha o motor para libertar ~2 GB de memória. */
    suspend fun release() = lock.withLock { runCatching { gen?.close() }; gen = null }
}

package pt.lumin.launcher

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.Locale

/**
 * Voz do LUMIN — escolhe sozinha a MELHOR voz portuguesa (pt-PT) instalada no telemóvel:
 * voz neural/online de alta qualidade quando há internet, voz local quando não há.
 * A pessoa pode escolher outra voz, a velocidade e o tom em Personalizar → Voz do LUMIN.
 */
class Speaker(ctx: Context) {
    private val app = ctx.applicationContext
    private val prefs = app.getSharedPreferences("lumin_voice", Context.MODE_PRIVATE)
    private var ready = false
    /** true enquanto o LUMIN está a falar (usado na chamada com a IA). */
    val speaking = MutableStateFlow(false)
    /** Vozes pt disponíveis (para o seletor). */
    val voices = MutableStateFlow<List<Voice>>(emptyList())
    val current = MutableStateFlow<String?>(null)

    var rate: Float
        get() = prefs.getFloat("rate", 1.0f)
        set(v) { prefs.edit().putFloat("rate", v).apply(); runCatching { tts.setSpeechRate(v) } }
    var pitch: Float
        get() = prefs.getFloat("pitch", 0.95f)
        set(v) { prefs.edit().putFloat("pitch", v).apply(); runCatching { tts.setPitch(v) } }

    private val tts: TextToSpeech = TextToSpeech(app) { status ->
        if (status == TextToSpeech.SUCCESS) {
            setup()
            ready = true
        }
    }

    private fun online(): Boolean = runCatching {
        val cm = app.getSystemService(ConnectivityManager::class.java)
        cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }.getOrDefault(false)

    private fun isPt(v: Voice) = v.locale.language == "pt"
    private fun isPtPt(v: Voice) = v.locale.language == "pt" && (v.locale.country.equals("PT", true) || v.name.contains("pt-pt", true) || v.name.contains("pt_PT", true))

    /** Pontua uma voz: português de Portugal, qualidade alta, neural/online se houver net, instalada. */
    private fun score(v: Voice, net: Boolean): Int {
        if (!isPt(v)) return -1000
        val feats = v.features ?: emptySet()
        if (feats.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) return -500
        var s = 0
        if (isPtPt(v)) s += 200
        s += v.quality / 2 // QUALITY_VERY_HIGH=500 → 250
        if (v.isNetworkConnectionRequired) s += if (net) 60 else -400
        if (v.latency <= Voice.LATENCY_NORMAL) s += 10
        if (v.name.contains("network", true) || v.name.contains("neural", true) || v.name.contains("wavenet", true)) s += if (net) 40 else -300
        if (v.name.contains("legacy", true)) s -= 50
        return s
    }

    private fun setup() {
        val loc = Locale("pt", "PT")
        val r = tts.setLanguage(loc)
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) tts.setLanguage(Locale("pt"))
        val all = runCatching { tts.voices?.toList() }.getOrNull().orEmpty().filter { isPt(it) }
        voices.value = all.sortedByDescending { score(it, true) }
        val chosen = prefs.getString("voice", null)?.let { n -> all.firstOrNull { it.name == n } }
            ?: all.maxByOrNull { score(it, online()) }
        chosen?.let { runCatching { tts.voice = it }; current.value = it.name }
        tts.setSpeechRate(rate)
        tts.setPitch(pitch)
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) { speaking.value = true }
            override fun onDone(id: String?) { if (id == "lumin_end") speaking.value = false }
            @Deprecated("API antiga") override fun onError(id: String?) { speaking.value = false }
            override fun onError(id: String?, code: Int) {
                speaking.value = false
                // Voz online falhou (sem net): volta à melhor voz local
                if (code == TextToSpeech.ERROR_NETWORK || code == TextToSpeech.ERROR_NETWORK_TIMEOUT) fallbackLocal()
            }
            override fun onStop(id: String?, interrupted: Boolean) { speaking.value = false }
        })
    }

    private fun fallbackLocal() {
        val local = voices.value.filter { !it.isNetworkConnectionRequired }.maxByOrNull { score(it, false) } ?: return
        runCatching { tts.voice = local }; current.value = local.name
    }

    /** Escolhe uma voz (null = automática, a melhor). */
    fun choose(name: String?) {
        prefs.edit().apply { if (name == null) remove("voice") else putString("voice", name) }.apply()
        if (ready) setup()
    }

    /** Nome amigável de uma voz ("Portugal · alta qualidade · online"). */
    fun describe(v: Voice): String {
        val country = if (isPtPt(v)) "Portugal" else if (v.locale.country.equals("BR", true)) "Brasil" else v.locale.displayCountry.ifBlank { "Português" }
        val q = when {
            v.quality >= Voice.QUALITY_VERY_HIGH -> "muito alta"
            v.quality >= Voice.QUALITY_HIGH -> "alta"
            else -> "normal"
        }
        val tag = Regex("-x-([a-z]{3,4})").find(v.name)?.groupValues?.get(1)?.uppercase() ?: v.name.takeLast(6)
        return "$country · $tag · qualidade $q" + if (v.isNetworkConnectionRequired) " · online" else " · offline"
    }

    /** Limpa emojis/markdown e fala por frases, com pausas naturais. */
    fun speak(text: String) {
        if (!ready) return
        val clean = text
            .replace(Regex("https?://\\S+"), "link")
            .replace(Regex("[\\p{So}\\p{Cn}\\uFE0F\\u200D]"), "")
            .replace(Regex("[*_#`>«»•]"), "")
            .replace("€", " euros").replace("%", " por cento").replace("kWh", " quilowatts hora").replace("kVA", " kVA")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (clean.isEmpty()) return
        val parts = clean.split(Regex("(?<=[.!?…:;])\\s+")).filter { it.isNotBlank() }.flatMap { s ->
            if (s.length <= 220) listOf(s) else s.chunked(220)
        }
        speaking.value = true
        val params = Bundle()
        parts.forEachIndexed { i, s ->
            val id = if (i == parts.lastIndex) "lumin_end" else "lumin_$i"
            tts.speak(s, if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, params, id)
            if (i != parts.lastIndex) tts.playSilentUtterance(140, TextToSpeech.QUEUE_ADD, "pause_$i")
        }
    }

    fun preview() = speak("Olá! Eu sou o LUMIN. Esta é a minha voz. Como posso ajudar-te hoje?")

    fun stop() {
        runCatching { tts.stop() }
        speaking.value = false
    }

    fun shutdown() {
        runCatching { tts.shutdown() }
    }

    companion object {
        /** Abre o ecrã do Android para instalar mais vozes (ex.: vozes Google de alta qualidade). */
        fun installVoices(ctx: Context) {
            runCatching { ctx.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                .onFailure { start(ctx, Intent("com.android.settings.TTS_SETTINGS")) }
        }
    }
}

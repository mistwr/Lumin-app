package pt.lumin.launcher

import android.app.Application
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** IA do telemóvel para o Estúdio (Agentes LUMIN sem internet). Usa o mesmo modelo instalado em ⚙ Cérebro. */
object LocalAi {
    fun interface Cb { fun on(text: String, done: Boolean, err: String?) }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile private var brain: LuminBrain? = null

    private fun get(c: Context): LuminBrain = brain ?: synchronized(this) {
        brain ?: LuminBrain(c.applicationContext as Application, scope).also { brain = it }
    }

    @JvmStatic fun ready(c: Context): Boolean = runCatching { get(c).apply { refreshState() }.state.value is BrainState.Ready }.getOrDefault(false)

    @JvmStatic fun ask(c: Context, system: String, prompt: String, cb: Cb) {
        scope.launch {
            var last = 0L
            try {
                val out = get(c).complete(listOf(true to prompt), system, withExample = false, temperature = 0.6f) { partial ->
                    val now = System.currentTimeMillis()
                    if (now - last > 120) { last = now; cb.on(partial, false, null) }
                }
                cb.on(out, true, null)
            } catch (e: Throwable) {
                cb.on("", true, e.message ?: "A IA do telemóvel não conseguiu responder.")
            }
        }
    }
}

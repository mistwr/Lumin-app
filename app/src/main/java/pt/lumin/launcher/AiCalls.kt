package pt.lumin.launcher

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * "A IA liga por ti": pede ao servidor de voz LUMIN (AutoCallAI / Sofia) para fazer uma chamada
 * telefónica real com um agente de IA, que fala, ouve e transcreve.
 *
 * O Android não deixa apps comuns ouvir o áudio das chamadas, por isso a chamada é feita
 * pelo servidor (SIP/Twilio/Asterisk) e o telemóvel recebe o resultado e a transcrição.
 *
 * Contrato: POST {url}  {"to","name","goal","lang"} → {"ok":true,"id":"..."}
 *           GET  {url}/{id}  → {"status":"...","summary":"...","transcript":[{"who":"ia|cliente","text":"..."}]}
 */
object AiCalls {
    private fun p(ctx: Context) = ctx.getSharedPreferences("lumin_aicalls", Context.MODE_PRIVATE)
    fun url(ctx: Context): String = p(ctx).getString("url", "").orEmpty()
    fun token(ctx: Context): String = p(ctx).getString("token", "").orEmpty()
    fun company(ctx: Context): String = p(ctx).getString("company", "").orEmpty()
    fun configure(ctx: Context, url: String, token: String, company: String = "") =
        p(ctx).edit().putString("url", url.trim().trimEnd('/')).putString("token", token.trim()).putString("company", company.trim()).apply()
    /** Servidor SD Voice AI Lab (Sofia): POST /api/calls com company_id/phone_number/objective. */
    fun isSofia(ctx: Context) = url(ctx).endsWith("/api/calls")
    fun isConfigured(ctx: Context) = url(ctx).startsWith("https://")

    private fun http(ctx: Context, method: String, u: String, body: String? = null): JSONObject {
        val c = URL(u).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 15_000; c.readTimeout = 30_000
        c.setRequestProperty("Content-Type", "application/json")
        token(ctx).takeIf { it.isNotBlank() }?.let { c.setRequestProperty("Authorization", "Bearer $it") }
        if (body != null) { c.doOutput = true; c.outputStream.use { it.write(body.toByteArray()) } }
        return try {
            val txt = (if (c.responseCode in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.readText().orEmpty()
            runCatching { JSONObject(txt) }.getOrDefault(JSONObject().put("ok", false).put("error", "HTTP ${c.responseCode}"))
        } finally { c.disconnect() }
    }

    /** Pede a chamada. Devolve o id ou uma mensagem de erro. */
    fun start(ctx: Context, to: String, name: String, goal: String): Result<String> = runCatching {
        if (isSofia(ctx)) {
            if (company(ctx).isBlank()) error("falta o company_id da empresa nas definições do servidor")
            val body = JSONObject().put("company_id", company(ctx)).put("phone_number", to).put("objective", goal)
                .put("agent_name", "Sofia").put("client_name", name.ifBlank { JSONObject.NULL })
            val r = http(ctx, "POST", url(ctx), body.toString())
            if (!r.has("call_id")) error(r.optString("error", "o servidor recusou o pedido"))
            return@runCatching r.optString("call_id")
        }
        val r = http(ctx, "POST", url(ctx), JSONObject().put("to", to).put("name", name).put("goal", goal).put("lang", "pt-PT").toString())
        if (!r.optBoolean("ok", r.has("id"))) error(r.optString("error", "o servidor recusou o pedido"))
        r.optString("id")
    }

    data class CallInfo(val status: String, val summary: String, val transcript: List<Pair<String, String>>)

    fun status(ctx: Context, id: String): CallInfo? = if (isSofia(ctx)) CallInfo("pedida à Sofia", "A Sofia está a tratar da chamada. O resultado e a transcrição ficam no painel SD Voice AI.", emptyList()) else runCatching {
        val r = http(ctx, "GET", url(ctx) + "/" + id)
        val arr = r.optJSONArray("transcript")
        CallInfo(
            r.optString("status"), r.optString("summary"),
            (0 until (arr?.length() ?: 0)).map { i -> arr!!.getJSONObject(i).let { it.optString("who") to it.optString("text") } }
        )
    }.getOrNull()
}

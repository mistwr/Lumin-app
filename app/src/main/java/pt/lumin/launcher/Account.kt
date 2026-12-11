package pt.lumin.launcher

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class LuminSession(
    val accessToken: String,
    val refreshToken: String,
    val expiresAt: Long,
    val userId: String,
    val email: String,
)

data class HistoryItem(val id: String, val name: String, val url: String, val cat: String, val ico: String, val at: String)

sealed interface AuthResult {
    data class Ok(val session: LuminSession) : AuthResult
    data object NeedsConfirmation : AuthResult
    data class Fail(val msg: String) : AuthResult
}

/**
 * Conta LUMIN: a mesma conta do ecossistema LUMIN AI (Supabase Auth do projeto principal).
 * Usa só a chave pública; cada pessoa só lê e escreve os seus próprios dados (RLS).
 */
object LuminAccount {
    private const val BASE = "https://ecfhxycxsmxqzgbhrolx.supabase.co"
    private const val KEY = "sb_publishable_eoa-bsoMvLR2JOmYO1fOmg_CITBsgwz"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("lumin_account", Context.MODE_PRIVATE)

    fun load(ctx: Context): LuminSession? {
        val p = prefs(ctx)
        val at = p.getString("at", null) ?: return null
        return LuminSession(at, p.getString("rt", "")!!, p.getLong("exp", 0), p.getString("uid", "")!!, p.getString("email", "")!!)
    }

    private fun save(ctx: Context, s: LuminSession) {
        prefs(ctx).edit().putString("at", s.accessToken).putString("rt", s.refreshToken).putLong("exp", s.expiresAt)
            .putString("uid", s.userId).putString("email", s.email).apply()
    }

    fun clear(ctx: Context) = prefs(ctx).edit().clear().apply()

    private class Resp(val code: Int, val body: String)

    private fun call(method: String, path: String, body: String? = null, token: String? = null, extra: Map<String, String> = emptyMap()): Resp {
        val c = URL(BASE + path).openConnection() as HttpURLConnection
        return try {
            c.requestMethod = method
            c.connectTimeout = 10_000; c.readTimeout = 15_000
            c.setRequestProperty("apikey", KEY)
            c.setRequestProperty("Content-Type", "application/json")
            if (token != null) c.setRequestProperty("Authorization", "Bearer $token")
            extra.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (body != null) { c.doOutput = true; c.outputStream.use { it.write(body.toByteArray()) } }
            val code = c.responseCode
            val text = runCatching { (if (code < 400) c.inputStream else c.errorStream)?.bufferedReader()?.readText() ?: "" }.getOrDefault("")
            Resp(code, text)
        } catch (e: Exception) {
            Resp(-1, e.message ?: "sem ligação")
        } finally {
            c.disconnect()
        }
    }

    private fun sessionFrom(json: JSONObject): LuminSession? {
        val at = json.optString("access_token").ifBlank { return null }
        val user = json.optJSONObject("user") ?: return null
        return LuminSession(
            at, json.optString("refresh_token"),
            System.currentTimeMillis() + json.optLong("expires_in", 3600) * 1000,
            user.optString("id"), user.optString("email")
        )
    }

    private fun errorMsg(r: Resp): String {
        if (r.code == -1) return "Sem ligação à internet."
        val j = runCatching { JSONObject(r.body) }.getOrNull()
        val raw = (j?.optString("msg")?.ifBlank { null } ?: j?.optString("error_description")?.ifBlank { null }
            ?: j?.optString("message")?.ifBlank { null } ?: "Erro ${r.code}").lowercase()
        return when {
            "invalid login" in raw || "invalid_grant" in raw -> "Email ou password errados."
            "already registered" in raw || "already exists" in raw -> "Este email já tem conta. Entra com ele."
            "email not confirmed" in raw -> "Ainda não confirmaste o email. Vê a tua caixa de correio."
            "password" in raw && ("6" in raw || "short" in raw || "weak" in raw) -> "A password é demasiado fraca (mínimo 6 caracteres)."
            "rate" in raw || r.code == 429 -> "Muitas tentativas. Espera um minuto."
            else -> raw.replaceFirstChar { it.uppercase() }
        }
    }

    fun signIn(ctx: Context, email: String, password: String): AuthResult {
        val r = call("POST", "/auth/v1/token?grant_type=password", JSONObject().put("email", email.trim()).put("password", password).toString())
        if (r.code !in 200..299) return AuthResult.Fail(errorMsg(r))
        val s = sessionFrom(JSONObject(r.body)) ?: return AuthResult.Fail("Resposta inesperada do servidor.")
        save(ctx, s)
        return AuthResult.Ok(s)
    }

    fun signUp(ctx: Context, email: String, password: String, name: String): AuthResult {
        val body = JSONObject().put("email", email.trim()).put("password", password)
            .put("data", JSONObject().put("display_name", name.trim()).put("source", "lumin_launcher"))
        val r = call("POST", "/auth/v1/signup", body.toString())
        if (r.code !in 200..299) return AuthResult.Fail(errorMsg(r))
        val s = sessionFrom(JSONObject(r.body)) ?: return AuthResult.NeedsConfirmation
        save(ctx, s)
        return AuthResult.Ok(s)
    }

    fun recover(email: String): Boolean =
        call("POST", "/auth/v1/recover", JSONObject().put("email", email.trim()).toString()).code in 200..299

    /** Devolve um token válido, renovando-o se estiver a expirar. */
    /** Pedido REST autenticado (PostgREST). Devolve (código, corpo) ou null sem sessão. */
    fun rest(ctx: Context, method: String, path: String, body: String? = null, extra: Map<String, String> = emptyMap()): Pair<Int, String>? {
        val t = token(ctx) ?: return null
        val r = call(method, "/rest/v1/$path", body, t, extra)
        return r.code to r.body
    }

    fun userId(ctx: Context): String? = load(ctx)?.userId

    fun token(ctx: Context): String? {
        val s = load(ctx) ?: return null
        if (System.currentTimeMillis() < s.expiresAt - 60_000) return s.accessToken
        val r = call("POST", "/auth/v1/token?grant_type=refresh_token", JSONObject().put("refresh_token", s.refreshToken).toString())
        if (r.code !in 200..299) {
            if (r.code in 400..499) clear(ctx)
            return null
        }
        val n = sessionFrom(JSONObject(r.body)) ?: return null
        save(ctx, n)
        return n.accessToken
    }

    fun signOut(ctx: Context) {
        token(ctx)?.let { call("POST", "/auth/v1/logout", "{}", it) }
        clear(ctx)
    }

    /** Cria/atualiza a linha da pessoa em lumin_accounts (sem mexer no tipo de conta). */
    fun upsertAccount(ctx: Context, name: String?) {
        val t = token(ctx) ?: return
        val s = load(ctx) ?: return
        val row = JSONObject().put("user_id", s.userId).put("email", s.email)
        if (!name.isNullOrBlank()) row.put("display_name", name.trim())
        call("POST", "/rest/v1/lumin_accounts?on_conflict=user_id", JSONArray().put(row).toString(), t,
            mapOf("Prefer" to "resolution=merge-duplicates,return=minimal"))
    }

    fun displayName(ctx: Context): String? {
        val t = token(ctx) ?: return null
        val s = load(ctx) ?: return null
        val r = call("GET", "/rest/v1/lumin_accounts?select=display_name&user_id=eq.${s.userId}", token = t)
        if (r.code !in 200..299) return null
        return runCatching { JSONArray(r.body).optJSONObject(0)?.optString("display_name")?.ifBlank { null } }.getOrNull()
    }

    private fun nowIso(): String = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.ROOT)
        .apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date())

    /** Regista o serviço usado (sincroniza entre telemóveis e com a LUMIN AI). */
    fun logService(ctx: Context, s: Service) {
        val t = token(ctx) ?: return
        val acc = load(ctx) ?: return
        val row = JSONObject().put("user_id", acc.userId).put("item_id", "launcher:" + s.id).put("item_name", s.name)
            .put("item_url", s.url ?: "").put("item_cat", s.cat.name.lowercase()).put("item_ico", s.emoji).put("watched_at", nowIso())
        call("POST", "/rest/v1/lumin_history?on_conflict=user_id,item_id", JSONArray().put(row).toString(), t,
            mapOf("Prefer" to "resolution=merge-duplicates,return=minimal"))
    }

    fun history(ctx: Context): List<HistoryItem> {
        val t = token(ctx) ?: return emptyList()
        val r = call("GET", "/rest/v1/lumin_history?select=item_id,item_name,item_url,item_cat,item_ico,watched_at&order=watched_at.desc&limit=12", token = t)
        if (r.code !in 200..299) return emptyList()
        return runCatching {
            val a = JSONArray(r.body)
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                HistoryItem(o.optString("item_id"), o.optString("item_name"), o.optString("item_url"), o.optString("item_cat"),
                    o.optString("item_ico").ifBlank { "✨" }, o.optString("watched_at"))
            }
        }.getOrDefault(emptyList())
    }
}

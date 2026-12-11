package pt.lumin.launcher

import android.accessibilityservice.AccessibilityService
import android.app.ActivityOptions
import android.app.PendingIntent
import android.app.RemoteInput
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.util.Xml
import android.view.accessibility.AccessibilityEvent
import org.xmlpull.v1.XmlPullParser
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

// ---------------- Abrir / responder / dispensar notificações ----------------

object NotifActions {
    private fun opts(): Bundle? =
        if (Build.VERSION.SDK_INT >= 34) ActivityOptions.makeBasic()
            .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle()
        else null

    fun open(ctx: Context, n: Notif) {
        val pi = n.contentIntent
        if (pi != null && runCatching { pi.send(ctx, 0, null, null, null, null, opts()) }.isSuccess) {
            dismiss(n); return
        }
        ctx.packageManager.getLaunchIntentForPackage(n.pkg)?.let { start(ctx, it) }
    }

    fun reply(ctx: Context, n: Notif, text: String): Boolean {
        val a = n.reply ?: return false
        val inputs = a.remoteInputs ?: return false
        return runCatching {
            val fill = Intent()
            val b = Bundle()
            inputs.filter { it.allowFreeFormInput }.forEach { b.putCharSequence(it.resultKey, text) }
            RemoteInput.addResultsToIntent(inputs, fill, b)
            a.actionIntent.send(ctx, 0, fill)
            true
        }.getOrDefault(false)
    }

    fun dismiss(n: Notif) {
        runCatching { LuminNotificationListener.instance?.cancelNotification(n.key) }
    }
}

// ---------------- Notícias de Portugal (Google Notícias RSS) ----------------

data class News(val title: String, val source: String, val link: String)

object NewsRepo {
    private const val FEED = "https://news.google.com/rss?hl=pt-PT&gl=PT&ceid=PT:pt-150"

    fun fetch(limit: Int = 8): List<News> = runCatching {
        val c = URL(FEED).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 8000
        c.setRequestProperty("User-Agent", "LUMIN-Launcher")
        val out = mutableListOf<News>()
        c.inputStream.use { ins ->
            val p = Xml.newPullParser()
            p.setInput(ins, "UTF-8")
            var inItem = false
            var title = ""; var link = ""; var source = ""
            var ev = p.eventType
            while (ev != XmlPullParser.END_DOCUMENT && out.size < limit) {
                if (ev == XmlPullParser.START_TAG) {
                    when (p.name) {
                        "item" -> { inItem = true; title = ""; link = ""; source = "" }
                        "title" -> if (inItem) title = p.nextText()
                        "link" -> if (inItem) link = p.nextText()
                        "source" -> if (inItem) source = p.nextText()
                    }
                } else if (ev == XmlPullParser.END_TAG && p.name == "item") {
                    inItem = false
                    val clean = if (source.isNotBlank()) title.removeSuffix(" - $source") else title
                    if (clean.isNotBlank() && link.isNotBlank()) out += News(clean, source, link)
                }
                ev = p.next()
            }
        }
        c.disconnect()
        out
    }.getOrDefault(emptyList())
}

// ---------------- Calculadora da pesquisa ----------------

object Calc {
    private val looksLikeMath = Regex("^[0-9.,+\\-*/x×÷()%\\s^]+$")

    fun tryEval(q: String): String? {
        val s = q.trim()
        if (!looksLikeMath.matches(s) || s.none { it in "+-*/x×÷^%" } || s.count { it.isDigit() } < 2) return null
        return runCatching {
            val v = Parser(s.replace("×", "*").replace("x", "*").replace("÷", "/").replace(",", ".").replace(" ", "")).parse()
            if (v.isNaN() || v.isInfinite()) null
            else if (v == Math.floor(v) && kotlin.math.abs(v) < 1e15) v.toLong().toString()
            else "%.6f".format(java.util.Locale("pt", "PT"), v).trimEnd('0').trimEnd(',')
        }.getOrNull()
    }

    private class Parser(val s: String) {
        var i = 0
        fun parse(): Double { val v = expr(); require(i == s.length); return v }
        fun expr(): Double {
            var v = term()
            while (i < s.length && (s[i] == '+' || s[i] == '-')) { val op = s[i++]; val r = term(); v = if (op == '+') v + r else v - r }
            return v
        }
        fun term(): Double {
            var v = factor()
            while (i < s.length && (s[i] == '*' || s[i] == '/' || s[i] == '%')) {
                val op = s[i++]
                if (op == '%') { v /= 100.0; continue }
                val r = factor(); v = if (op == '*') v * r else v / r
            }
            return v
        }
        fun factor(): Double {
            var v = unary()
            if (i < s.length && s[i] == '^') { i++; v = Math.pow(v, factor()) }
            return v
        }
        fun unary(): Double {
            if (i < s.length && s[i] == '-') { i++; return -unary() }
            if (i < s.length && s[i] == '(') { i++; val v = expr(); require(s[i++] == ')'); return v }
            val st = i
            while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
            return s.substring(st, i).toDouble()
        }
    }
}

// ---------------- Atalhos para definições na pesquisa ----------------

data class SettingShortcut(val label: String, val emoji: String, val action: String)

object SettingsSearch {
    private val all = listOf(
        listOf("wifi", "wi-fi", "internet", "rede") to SettingShortcut("Wi-Fi", "📶", Settings.ACTION_WIFI_SETTINGS),
        listOf("bluetooth", "fones", "auriculares") to SettingShortcut("Bluetooth", "🎧", Settings.ACTION_BLUETOOTH_SETTINGS),
        listOf("bateria", "energia", "poupanca") to SettingShortcut("Bateria", "🔋", Intent.ACTION_POWER_USAGE_SUMMARY),
        listOf("ecra", "brilho", "tela", "modo escuro") to SettingShortcut("Ecrã e brilho", "🔆", Settings.ACTION_DISPLAY_SETTINGS),
        listOf("som", "volume", "toque", "vibrar") to SettingShortcut("Som", "🔊", Settings.ACTION_SOUND_SETTINGS),
        listOf("localizacao", "gps") to SettingShortcut("Localização", "📍", Settings.ACTION_LOCATION_SOURCE_SETTINGS),
        listOf("armazenamento", "espaco", "memoria") to SettingShortcut("Armazenamento", "💾", Settings.ACTION_INTERNAL_STORAGE_SETTINGS),
        listOf("dados moveis", "dados", "rede movel") to SettingShortcut("Dados móveis", "📡", Settings.ACTION_DATA_ROAMING_SETTINGS),
        listOf("aplicacoes", "apps instaladas") to SettingShortcut("Aplicações", "📦", Settings.ACTION_APPLICATION_SETTINGS),
        listOf("notificacoes") to SettingShortcut("Notificações", "🔔", Settings.ACTION_APP_NOTIFICATION_SETTINGS),
        listOf("idioma", "teclado") to SettingShortcut("Idioma e teclado", "⌨️", Settings.ACTION_LOCALE_SETTINGS),
        listOf("definicoes", "configuracoes", "settings") to SettingShortcut("Definições", "⚙️", Settings.ACTION_SETTINGS),
    )

    fun match(q: String): List<SettingShortcut> {
        val n = norm(q)
        if (n.length < 3) return emptyList()
        return all.filter { (keys, _) -> keys.any { it.startsWith(n) || n.contains(it) } }.map { it.second }.take(3)
    }

    fun open(ctx: Context, s: SettingShortcut) {
        val i = Intent(s.action)
        if (s.action == Settings.ACTION_APP_NOTIFICATION_SETTINGS) i.putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
        if (runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isFailure) start(ctx, Intent(Settings.ACTION_SETTINGS))
    }

    fun webSearch(q: String) = "https://www.google.com/search?q=" + URLEncoder.encode(q, "UTF-8")
    fun webSearch(ctx: Context, q: String) = BrowserStore.toUrl(ctx, q)
}

// ---------------- Widgets do Android ----------------

object Widgets {
    const val HOST_ID = 0x4C55
    @Volatile private var host: AppWidgetHost? = null

    fun host(ctx: Context): AppWidgetHost = host ?: AppWidgetHost(ctx.applicationContext, HOST_ID).also { host = it }
    fun manager(ctx: Context): AppWidgetManager = AppWidgetManager.getInstance(ctx)

    fun ids(ctx: Context): List<Int> =
        ctx.getSharedPreferences("lumin", Context.MODE_PRIVATE).getString("widgets", "")!!
            .split(",").mapNotNull { it.toIntOrNull() }

    fun saveIds(ctx: Context, ids: List<Int>) =
        ctx.getSharedPreferences("lumin", Context.MODE_PRIVATE).edit().putString("widgets", ids.joinToString(",")).apply()

    fun providers(ctx: Context): List<AppWidgetProviderInfo> =
        manager(ctx).installedProviders.sortedBy { it.loadLabel(ctx.packageManager).lowercase() }

    fun remove(ctx: Context, id: Int) {
        runCatching { host(ctx).deleteAppWidgetId(id) }
        saveIds(ctx, ids(ctx) - id)
    }
}

// ---------------- Gestos (bloquear ecrã, abrir notificações) ----------------

class LuminAccessibility : AccessibilityService() {
    override fun onServiceConnected() { instance = this }
    override fun onUnbind(intent: Intent?): Boolean { instance = null; return super.onUnbind(intent) }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    companion object {
        @Volatile var instance: LuminAccessibility? = null

        fun isEnabled(ctx: Context): Boolean {
            val s = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            val me = ComponentName(ctx, LuminAccessibility::class.java).flattenToString()
            val sp = TextUtils.SimpleStringSplitter(':'); sp.setString(s)
            return sp.any { it.equals(me, ignoreCase = true) }
        }
    }
}

object Gestures {
    /** Bloqueia o ecrã (precisa do serviço de acessibilidade LUMIN ativo). */
    fun lock(ctx: Context): Boolean {
        val svc = LuminAccessibility.instance
        if (svc != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)
        }
        // Sem abrir as Definições sem aviso: a ativação é feita em Personalizar › Gestos, com a explicação.
        android.widget.Toast.makeText(ctx, "Ativa o LUMIN em Personalizar › Gestos para bloquear o ecrã", android.widget.Toast.LENGTH_LONG).show()
        return false
    }

    /** Abre a cortina de notificações. */
    @Suppress("WrongConstant")
    fun notifications(ctx: Context) {
        LuminAccessibility.instance?.let { if (it.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)) return }
        runCatching {
            val sbs = ctx.getSystemService("statusbar")
            Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(sbs)
        }
    }
}

@Suppress("unused")
fun openUrl(ctx: Context, url: String) = start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(url)))

@Suppress("unused")
private fun unusedPi(p: PendingIntent?) = p

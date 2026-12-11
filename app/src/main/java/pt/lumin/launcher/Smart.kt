package pt.lumin.launcher

import android.app.AlarmManager
import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val PT = Locale("pt", "PT")

// ---------------- Notificações (o LUMIN lê-as para ti) ----------------

data class Notif(
    val key: String, val app: String, val pkg: String, val title: String, val text: String, val time: Long,
    val contentIntent: android.app.PendingIntent? = null,
    val reply: Notification.Action? = null,
)

object NotificationStore {
    val items = MutableStateFlow<List<Notif>>(emptyList())

    fun isEnabled(ctx: Context) = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)

    fun openSettings(ctx: Context) = start(ctx, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
}

class LuminNotificationListener : NotificationListenerService() {
    private fun toNotif(sbn: StatusBarNotification): Notif? {
        if (sbn.packageName == packageName || !sbn.isClearable) return null
        // Ruído do sistema (USB, capturas, "a correr em 2.º plano"…) não interessa ao resumo
        if (sbn.packageName in setOf("com.android.systemui", "android", "com.android.providers.downloads", "com.samsung.android.lool")) return null
        val n = sbn.notification
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return null
        val ex = n.extras
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return null
        val app = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString()
        }.getOrDefault(sbn.packageName)
        val reply = n.actions?.firstOrNull { a -> a.remoteInputs?.any { it.allowFreeFormInput } == true }
        return Notif(sbn.key, app, sbn.packageName, title, text, sbn.postTime, n.contentIntent, reply)
    }

    private fun reload() {
        val list = runCatching { activeNotifications?.mapNotNull { toNotif(it) } }.getOrNull() ?: emptyList()
        NotificationStore.items.value = list.sortedByDescending { it.time }
    }

    override fun onListenerConnected() {
        instance = this
        reload()
    }

    override fun onListenerDisconnected() {
        instance = null
    }

    companion object {
        @Volatile var instance: LuminNotificationListener? = null
    }
    override fun onNotificationPosted(sbn: StatusBarNotification?) = reload()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = reload()
}

// ---------------- Meteorologia (Open-Meteo, grátis e sem chave) ----------------

data class Weather(val city: String, val temp: Int, val max: Int, val min: Int, val code: Int) {
    val emoji: String get() = weatherEmoji(code)
    val label: String get() = weatherLabel(code)
}

fun weatherEmoji(c: Int) = when (c) {
    0 -> "☀️"; 1, 2 -> "🌤️"; 3 -> "☁️"; 45, 48 -> "🌫️"
    in 51..57 -> "🌦️"; in 61..67, in 80..82 -> "🌧️"; in 71..77, 85, 86 -> "❄️"; in 95..99 -> "⛈️"
    else -> "🌡️"
}

fun weatherLabel(c: Int) = when (c) {
    0 -> "céu limpo"; 1, 2 -> "pouco nublado"; 3 -> "nublado"; 45, 48 -> "nevoeiro"
    in 51..57 -> "chuviscos"; in 61..67 -> "chuva"; in 80..82 -> "aguaceiros"; in 71..77, 85, 86 -> "neve"
    in 95..99 -> "trovoada"; else -> "tempo variável"
}

object WeatherRepo {
    private fun get(url: String): JSONObject {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 8000
        return try { JSONObject(c.inputStream.bufferedReader().readText()) } finally { c.disconnect() }
    }

    fun fetch(city: String): Weather? = runCatching {
        val g = get("https://geocoding-api.open-meteo.com/v1/search?count=1&language=pt&name=" + URLEncoder.encode(city, "UTF-8"))
            .getJSONArray("results").getJSONObject(0)
        fetchAt(g.getDouble("latitude"), g.getDouble("longitude"), g.getString("name"))
    }.getOrNull()

    /** Tempo exatamente onde estás (com a permissão de localização). */
    fun fetchHere(ctx: Context): Weather? = runCatching {
        if (ctx.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) != android.content.pm.PackageManager.PERMISSION_GRANTED) return null
        val lm = ctx.getSystemService(android.location.LocationManager::class.java)
        val loc = listOf(android.location.LocationManager.NETWORK_PROVIDER, android.location.LocationManager.PASSIVE_PROVIDER, android.location.LocationManager.GPS_PROVIDER)
            .mapNotNull { pr -> runCatching { lm.getLastKnownLocation(pr) }.getOrNull() }
            .maxByOrNull { it.time } ?: return null
        @Suppress("DEPRECATION")
        val name = runCatching {
            android.location.Geocoder(ctx, Locale("pt", "PT")).getFromLocation(loc.latitude, loc.longitude, 1)
                ?.firstOrNull()?.let { it.locality ?: it.subAdminArea ?: it.adminArea }
        }.getOrNull() ?: "Aqui"
        fetchAt(loc.latitude, loc.longitude, name)
    }.getOrNull()

    private fun fetchAt(lat: Double, lon: Double, name: String): Weather? = runCatching {
        val f = get(
            "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                "&current=temperature_2m,weather_code&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1"
        )
        val cur = f.getJSONObject("current")
        val d = f.getJSONObject("daily")
        Weather(
            name,
            Math.round(cur.getDouble("temperature_2m")).toInt(),
            Math.round(d.getJSONArray("temperature_2m_max").getDouble(0)).toInt(),
            Math.round(d.getJSONArray("temperature_2m_min").getDouble(0)).toInt(),
            cur.getInt("weather_code")
        )
    }.getOrNull()
}

// ---------------- Estado do telemóvel ----------------

object Device {
    fun battery(ctx: Context): Pair<Int, Boolean> {
        val i = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = i?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        return (if (level >= 0) level * 100 / scale else -1) to charging
    }

    fun nextAlarm(ctx: Context): Long? = ctx.getSystemService(AlarmManager::class.java)?.nextAlarmClock?.triggerTime

    fun ramGb(ctx: Context): Double {
        val am = ctx.getSystemService(android.app.ActivityManager::class.java)
        val mi = android.app.ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        return mi.totalMem / 1_073_741_824.0
    }
}

fun favorites(ctx: Context): List<Contact> {
    if (!hasPerm(ctx, android.Manifest.permission.READ_CONTACTS)) return emptyList()
    val out = LinkedHashMap<String, Contact>()
    runCatching {
        ctx.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
            ContactsContract.CommonDataKinds.Phone.STARRED + "=1", null,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " COLLATE NOCASE ASC"
        )?.use { c ->
            while (c.moveToNext()) {
                val n = c.getString(0) ?: continue
                val num = c.getString(1) ?: continue
                out.putIfAbsent(n, Contact(n, num))
            }
        }
    }
    return out.values.take(8)
}

// ---------------- Comandos inteligentes: alarmes, lembretes, resumo, notificações ----------------

data class SmartReply(val text: String, val serviceId: String? = null)

object Smart {
    private val timeRe = Regex("(?:as|para as|a|pelas)\\s+(\\d{1,2})(?:\\s*[:h]\\s*(\\d{2}))?\\s*(?:h|horas)?(\\s+da\\s+(?:tarde|noite))?")
    private val durRe = Regex("(\\d+|um|uma|meia)\\s*(segundos?|seg|minutos?|min|horas?|h)\\b")

    private fun duration(t: String): Int? {
        val m = durRe.find(t) ?: return null
        val n = when (val v = m.groupValues[1]) { "um", "uma" -> 1.0; "meia" -> 0.5; else -> v.toDouble() }
        val unit = m.groupValues[2]
        return when {
            unit.startsWith("seg") -> n
            unit.startsWith("min") -> n * 60
            else -> n * 3600
        }.toInt()
    }

    private fun clock(t: String): Pair<Int, Int>? {
        val m = timeRe.find(t) ?: return null
        var h = m.groupValues[1].toInt()
        val min = m.groupValues[2].ifEmpty { "0" }.toInt()
        if (m.groupValues[3].isNotBlank() && h < 12) h += 12
        if (h > 23 || min > 59) return null
        return h to min
    }

    private fun what(raw: String): String {
        val t = raw.trim()
        val m = Regex("(?i)lembra-?me\\s+(?:de\\s+|que\\s+|para\\s+)?(.*)").find(t) ?: return "Lembrete LUMIN"
        return m.groupValues[1]
            .replace(Regex("(?i)\\b(daqui a|dentro de|em)\\s+(\\d+|um|uma|meia)\\s*\\S+"), "")
            .replace(Regex("(?i)\\b(amanh[aã]\\s+)?(às|as|pelas)\\s+\\d{1,2}([:h]\\d{2})?\\s*(h|horas)?(\\s+da\\s+(tarde|noite))?"), "")
            .replace(Regex("(?i)\\bamanh[aã]\\b"), "")
            .trim().trim(',', '.').ifBlank { "Lembrete LUMIN" }
            .replaceFirstChar { it.uppercase() }
    }

    fun handle(ctx: Context, raw: String, weather: Weather?): SmartReply? {
        val t = norm(raw).trimEnd('.', '!', '?')

        ChatApps.handle(ctx, raw, t)?.let { return it }
        DeviceControl.handle(ctx, t)?.let { return it }

        // Agenda de hoje
        if (t.contains("agenda") || t.contains("compromisso") || t.contains("o que tenho hoje") || t.contains("reunioes hoje")) {
            if (ctx.checkSelfPermission(android.Manifest.permission.READ_CALENDAR) != android.content.pm.PackageManager.PERMISSION_GRANTED)
                return SmartReply("Para ver a tua agenda, dá-me acesso ao calendário em Personalizar → Permissões.")
            val ev = todayEvents(ctx)
            val hm = SimpleDateFormat("HH:mm", PT)
            return SmartReply(
                if (ev.isEmpty()) "Não tens mais compromissos hoje. 🙌"
                else "Hoje ainda tens:\n" + ev.joinToString("\n") { "• ${hm.format(Date(it.first))} — ${it.second}" }
            )
        }

        // Temporizador / lembrete com duração ("daqui a 10 minutos", "temporizador de 5 min")
        if ((t.contains("temporizador") || t.contains("daqui a") || t.contains("dentro de") ||
                (t.startsWith("lembra") && durRe.containsMatchIn(t))) && duration(t) != null
        ) {
            val secs = duration(t)!!
            val label = if (t.startsWith("lembra")) what(raw) else "LUMIN"
            start(ctx, Intent(AlarmClock.ACTION_SET_TIMER)
                .putExtra(AlarmClock.EXTRA_LENGTH, secs)
                .putExtra(AlarmClock.EXTRA_MESSAGE, label)
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true))
            val human = if (secs >= 3600) "${secs / 3600} h ${secs % 3600 / 60} min" else if (secs >= 60) "${secs / 60} min" else "$secs s"
            return SmartReply("Feito ⏱️ Aviso-te daqui a $human" + (if (label != "LUMIN") ": «$label»." else "."))
        }

        // Alarme ("acorda-me às 7", "alarme para as 7:30")
        if ((t.contains("alarme") || t.startsWith("acorda") || t.contains("desperta")) && clock(t) != null) {
            val (h, m) = clock(t)!!
            start(ctx, Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, h)
                .putExtra(AlarmClock.EXTRA_MINUTES, m)
                .putExtra(AlarmClock.EXTRA_MESSAGE, "LUMIN")
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true))
            return SmartReply("Alarme marcado para as %02d:%02d ⏰".format(h, m))
        }

        // Lembrete a uma hora ("lembra-me de ligar ao João às 18h", "amanhã às 9")
        if (t.startsWith("lembra") && clock(t) != null) {
            val (h, m) = clock(t)!!
            val label = what(raw)
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m); set(Calendar.SECOND, 0)
            }
            val tomorrow = t.contains("amanha") || cal.timeInMillis < System.currentTimeMillis()
            if (!tomorrow) {
                start(ctx, Intent(AlarmClock.ACTION_SET_ALARM)
                    .putExtra(AlarmClock.EXTRA_HOUR, h).putExtra(AlarmClock.EXTRA_MINUTES, m)
                    .putExtra(AlarmClock.EXTRA_MESSAGE, label).putExtra(AlarmClock.EXTRA_SKIP_UI, true))
                return SmartReply("Combinado 👍 Hoje às %02d:%02d lembro-te: «%s».".format(h, m, label))
            }
            cal.add(Calendar.DAY_OF_YEAR, 1)
            start(ctx, Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
                .putExtra(CalendarContract.Events.TITLE, label)
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, cal.timeInMillis)
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, cal.timeInMillis + 30 * 60_000)
                .putExtra(CalendarContract.Events.HAS_ALARM, 1))
            return SmartReply("Abri a agenda com «$label» para amanhã às %02d:%02d — só tens de guardar. 📅".format(h, m))
        }

        // Notificações
        if (t.contains("notificac") || t.contains("o que perdi") || t.contains("mensagens novas") || t.contains("quem me escreveu")) {
            if (!NotificationStore.isEnabled(ctx)) {
                return SmartReply("Para ler as tuas notificações preciso de autorização. Toca aqui em baixo e ativa o «LUMIN».", "_notif")
            }
            val list = NotificationStore.items.value
            if (list.isEmpty()) return SmartReply("Não tens notificações novas. Tudo em dia ✨")
            val byApp = list.groupBy { it.app }
            val head = "Tens ${list.size} notificaç${if (list.size == 1) "ão" else "ões"}" +
                " (" + byApp.entries.joinToString(", ") { "${it.value.size} ${it.key}" } + "):"
            val body = list.take(6).joinToString("\n") { n ->
                "• ${n.app} — " + listOf(n.title, n.text).filter { it.isNotBlank() }.joinToString(": ").take(110)
            }
            return SmartReply(head + "\n" + body)
        }

        // Resumo do dia
        if (t.contains("resum") && (t.contains("dia") || t.contains("hoje")) || t == "bom dia" || t.contains("como esta o meu dia")) {
            return SmartReply(daySummary(ctx, weather))
        }

        // Meteorologia
        if (t.contains("tempo") && (t.contains("hoje") || t.contains("como esta") || t.contains("vai estar")) || t.contains("chover") || t.contains("temperatura")) {
            return SmartReply(
                weather?.let { "Em ${it.city}: ${it.temp}° e ${it.label} ${it.emoji}. Hoje entre ${it.min}° e ${it.max}°." }
                    ?: "Ainda não consegui ver a meteorologia — verifica a internet."
            )
        }
        return null
    }

    /** Compromissos de hoje (com a permissão de calendário). */
    fun todayEvents(ctx: Context): List<Pair<Long, String>> = runCatching {
        if (ctx.checkSelfPermission(android.Manifest.permission.READ_CALENDAR) != android.content.pm.PackageManager.PERMISSION_GRANTED) return emptyList()
        val now = System.currentTimeMillis()
        val end = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59) }.timeInMillis
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .let { android.content.ContentUris.appendId(it, now); android.content.ContentUris.appendId(it, end); it }.build()
        ctx.contentResolver.query(uri, arrayOf(CalendarContract.Instances.BEGIN, CalendarContract.Instances.TITLE, CalendarContract.Instances.ALL_DAY),
            null, null, CalendarContract.Instances.BEGIN + " ASC")?.use { c ->
            buildList { while (c.moveToNext() && size < 8) { if (c.getInt(2) == 0) add(c.getLong(0) to (c.getString(1) ?: "Compromisso")) } }
        } ?: emptyList()
    }.getOrDefault(emptyList())

    fun daySummary(ctx: Context, weather: Weather?): String {
        val sb = StringBuilder()
        val now = Date()
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        sb.append(if (h < 13) "Bom dia! " else if (h < 20) "Boa tarde! " else "Boa noite! ")
        sb.append("Hoje é ").append(SimpleDateFormat("EEEE, d 'de' MMMM", PT).format(now)).append(". ")
        weather?.let { sb.append("Em ${it.city} estão ${it.temp}° e ${it.label} ${it.emoji} (máx. ${it.max}°). ") }
        val (bat, chg) = Device.battery(ctx)
        if (bat >= 0) sb.append("Tens a bateria a $bat%").append(if (chg) " e a carregar. " else if (bat < 25) " — convém carregar. " else ". ")
        todayEvents(ctx).let { ev ->
            if (ev.isNotEmpty()) {
                val hm = SimpleDateFormat("HH:mm", PT)
                sb.append(if (ev.size == 1) "Tens 1 compromisso: " else "Tens ${ev.size} compromissos hoje; o próximo é ")
                    .append(ev[0].second).append(" às ").append(hm.format(Date(ev[0].first))).append(". ")
            }
        }
        Device.nextAlarm(ctx)?.let { sb.append("O próximo alarme é ").append(SimpleDateFormat("EEEE 'às' HH:mm", PT).format(Date(it))).append(". ") }
        if (NotificationStore.isEnabled(ctx)) {
            val n = NotificationStore.items.value
            if (n.isNotEmpty()) sb.append("Tens ").append(notifSummary(n).replaceFirstChar { it.lowercase() }).append(" por ver.")
            else sb.append("Não tens notificações por ver.")
        }
        return sb.toString().trim()
    }
}

/** Ecrãs do sistema para tornar o LUMIN o ecrã inicial e o assistente do botão lateral. */
object Roles {
    fun assistantSettings(ctx: Context) {
        val tries = listOf(
            Intent(Settings.ACTION_VOICE_INPUT_SETTINGS),
            Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
            Intent(Settings.ACTION_SETTINGS),
        )
        for (i in tries) if (runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
    }

    fun isDefaultHome(ctx: Context): Boolean {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val r = ctx.packageManager.resolveActivity(i, 0)
        return r?.activityInfo?.packageName == ctx.packageName
    }

    @Suppress("unused")
    fun appDetails(ctx: Context) = start(ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName)))

    @Suppress("unused")
    val component = ComponentName("pt.lumin.launcher", "pt.lumin.launcher.MainActivity")
}

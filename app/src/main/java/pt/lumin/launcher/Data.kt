package pt.lumin.launcher

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Settings
import android.provider.Telephony
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ---------- Apps ----------

data class AppEntry(
    val label: String, val pkg: String, val activity: String, val icon: ImageBitmap,
    val category: String = "Ferramentas",
) {
    val key: String get() = "$pkg/$activity"
    val isLumin: Boolean
        get() = pkg.startsWith("pt.lumin.") || pkg.startsWith("com.lumin.") ||
            pkg.contains("lumin", ignoreCase = true) || label.contains("lumin", ignoreCase = true)
}

object AppRepo {
    fun load(ctx: Context): List<AppEntry> {
        val pm = ctx.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .filter { it.activityInfo.packageName != ctx.packageName }
            .mapNotNull { ri ->
                runCatching {
                    val label = ri.loadLabel(pm).toString()
                    AppEntry(
                        label = label,
                        pkg = ri.activityInfo.packageName,
                        activity = ri.activityInfo.name,
                        icon = ri.loadIcon(pm).toBitmap(144, 144).asImageBitmap(),
                        category = Categories.of(ctx, label, ri.activityInfo.packageName, ri.activityInfo.applicationInfo)
                    )
                }.getOrNull()
            }
            .distinctBy { it.pkg + "/" + it.activity }
            .sortedBy { it.label.lowercase(Locale.ROOT) }
    }

    /** Conta quantas vezes abres cada app (só no telemóvel) para mostrar as mais usadas. */
    fun countLaunch(ctx: Context, key: String) {
        val p = ctx.getSharedPreferences("lumin_usage", Context.MODE_PRIVATE)
        p.edit().putInt(key, p.getInt(key, 0) + 1).putLong("t:$key", System.currentTimeMillis()).apply()
    }

    /** Chaves das apps mais usadas (frequência com peso para uso recente). */
    fun mostUsed(ctx: Context, n: Int = 8): List<String> {
        val p = ctx.getSharedPreferences("lumin_usage", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        return p.all.filterKeys { !it.startsWith("t:") }.mapNotNull { (k, v) ->
            val c = (v as? Int) ?: return@mapNotNull null
            val days = (now - p.getLong("t:$k", 0L)) / 86_400_000.0
            k to c / (1.0 + days / 7.0)
        }.sortedByDescending { it.second }.take(n).map { it.first }
    }

    fun launch(ctx: Context, app: AppEntry) {
        countLaunch(ctx, app.key)
        val i = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(ComponentName(app.pkg, app.activity))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        runCatching { ctx.startActivity(i) }
    }

    fun details(ctx: Context, pkg: String) = start(
        ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))
    )

    fun uninstall(ctx: Context, pkg: String) = start(ctx, Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg")))
}

fun start(ctx: Context, i: Intent) {
    runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

fun hasPerm(ctx: Context, perm: String) =
    ContextCompat.checkSelfPermission(ctx, perm) == PackageManager.PERMISSION_GRANTED

// ---------- Telefone / SMS ----------

data class Contact(val name: String, val number: String)
data class Sms(val address: String, val body: String, val date: Long, val incoming: Boolean)
data class SmsThread(val key: String, val address: String, val name: String, val messages: List<Sms>) {
    val last: Sms get() = messages.last()
}

fun numberKey(addr: String): String {
    val d = addr.filter { it.isDigit() }
    return if (d.length >= 6) d.takeLast(9) else addr.lowercase(Locale.ROOT)
}

fun norm(s: String): String =
    Normalizer.normalize(s.lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").trim()

object PhoneData {
    fun contacts(ctx: Context): List<Contact> {
        if (!hasPerm(ctx, Manifest.permission.READ_CONTACTS)) return emptyList()
        val out = LinkedHashMap<String, Contact>()
        runCatching {
            ctx.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                null, null,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " COLLATE NOCASE ASC"
            )?.use { c ->
                while (c.moveToNext()) {
                    val n = c.getString(0) ?: continue
                    val num = c.getString(1) ?: continue
                    out.putIfAbsent(n + "|" + numberKey(num), Contact(n, num))
                }
            }
        }
        return out.values.toList()
    }

    fun threads(ctx: Context): List<SmsThread> {
        if (!hasPerm(ctx, Manifest.permission.READ_SMS)) return emptyList()
        val names = contacts(ctx).associate { numberKey(it.number) to it.name }
        val groups = LinkedHashMap<String, MutableList<Sms>>()
        runCatching {
            ctx.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.TYPE),
                null, null, Telephony.Sms.DATE + " DESC"
            )?.use { c ->
                var n = 0
                while (c.moveToNext() && n < 4000) {
                    n++
                    val addr = c.getString(0) ?: continue
                    val sms = Sms(addr, c.getString(1) ?: "", c.getLong(2), c.getInt(3) == Telephony.Sms.MESSAGE_TYPE_INBOX)
                    groups.getOrPut(numberKey(addr)) { mutableListOf() }.add(sms)
                }
            }
        }
        return groups.map { (k, list) ->
            val addr = list.first().address
            SmsThread(k, addr, names[k] ?: addr, list.take(300).reversed())
        }
    }
}

// ---------- Ações rápidas do LUMIN ----------

object Actions {
    fun call(ctx: Context, number: String) {
        val action = Intent.ACTION_DIAL
        start(ctx, Intent(action, Uri.parse("tel:" + Uri.encode(number))))
    }

    fun sms(ctx: Context, number: String, body: String = "") {
        start(ctx, Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number))).putExtra("sms_body", body))
    }

    private fun findContact(q: String, contacts: List<Contact>): Contact? {
        val n = norm(q)
        return contacts.firstOrNull { norm(it.name) == n }
            ?: contacts.firstOrNull { norm(it.name).startsWith(n) }
            ?: contacts.firstOrNull { norm(it.name).split(" ").any { p -> p == n } }
            ?: contacts.firstOrNull { norm(it.name).contains(n) }
    }

    private fun findApp(q: String, apps: List<AppEntry>): AppEntry? {
        val n = norm(q)
        return apps.firstOrNull { norm(it.label) == n }
            ?: apps.firstOrNull { norm(it.label).startsWith(n) }
            ?: apps.firstOrNull { norm(it.label).contains(n) }
            ?: fuzzyApp(n, apps)
    }

    private fun lev(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1); cur[0] = i
            for (j in 1..b.length) cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            prev = cur
        }
        return prev[b.length]
    }

    /** Tolera erros de escrita («wahtsapp» → WhatsApp). */
    fun fuzzyApp(n: String, apps: List<AppEntry>): AppEntry? {
        if (n.length < 4) return null
        val lim = if (n.length >= 7) 3 else 2
        return apps.map { it to minOf(lev(n, norm(it.label)), norm(it.label).split(' ').minOfOrNull { w -> lev(n, w) } ?: 99) }
            .filter { it.second <= lim }.minByOrNull { it.second }?.first
    }

    /** Devolve a resposta do LUMIN se reconheceu um comando; null se é conversa normal. */
    /** Tira as palavras de cortesia para os comandos funcionarem como se fala: «LUMIN, podes ligar à mãe, por favor?» → «ligar à mãe». */
    fun stripFillers(n: String): String {
        var t = n.trim().trimEnd('.', '!', '?', ' ')
        t = t.replace(Regex("^(ei |hey |ola |oi )?lumin[,:]?\\s*"), "")
        t = t.replace(Regex("[,]?\\s*(por favor|se faz favor|faz favor|obrigad[oa])$"), "")
        t = t.replace(Regex("^(por favor|se faz favor|faz favor)[,]?\\s*"), "")
        t = t.replace(Regex("^(podes|consegues|pode|podias|poderias|quero|queria|preciso de|preciso|gostava de|vamos)\\s+(me\\s+)?"), "")
        return t.trim().trimEnd(',', '.', '!', '?', ' ')
    }

    fun handle(ctx: Context, raw: String, apps: List<AppEntry>, contacts: List<Contact>): String? {
        val t = stripFillers(norm(raw))

        // só o nome de uma app (ou com erro de escrita): abre-a
        if (t.length in 4..20 && t.split(' ').size <= 2 && !t.startsWith("ola") && !t.startsWith("oi")) {
            (apps.firstOrNull { norm(it.label) == t } ?: fuzzyApp(t, apps))?.let { AppRepo.launch(ctx, it); return "A abrir ${it.label}… 🚀" }
        }

        Regex("^(abre|abrir|abra|abre-me|lanca|inicia)( a app| a aplicacao| o| a)? (.+)$").find(t)?.let { m ->
            val q = m.groupValues[3].trim()
            val app = findApp(q, apps) ?: return "Não encontrei nenhuma app chamada «$q»."
            AppRepo.launch(ctx, app)
            return "A abrir ${app.label}. 🚀"
        }

        Regex("^(liga|ligar|telefona|telefonar|chama|chamar|faz uma chamada)( para o| para a| para| ao| a| pro| pra)? (.+)$").find(t)?.let { m ->
            val q = m.groupValues[3].trim()
            val digits = q.filter { it.isDigit() || it == '+' }
            if (digits.count { it.isDigit() } >= 3) {
                Actions.call(ctx, digits)
                return "Número $digits preparado. Confirma a chamada no telefone. 📞"
            }
            if (contacts.isEmpty()) return "Ainda não tenho acesso aos contactos. Abre «Contactos» no dock e dá autorização."
            val c = findContact(q, contacts) ?: return "Não encontrei «$q» nos teus contactos."
            Actions.call(ctx, c.number)
            return "Chamada para ${c.name} preparada. Confirma no telefone. 📞"
        }

        val smsRe = Regex(
            "^(manda |envia |enviar |mandar )?(uma )?(mensagem|sms) (para o |para a |para |ao |à |a )(.+?)(:| a dizer | dizendo | que diga | que )(.+)$",
            RegexOption.IGNORE_CASE
        )
        smsRe.find(raw.trim())?.let { m ->
            val who = m.groupValues[5].trim()
            val body = m.groupValues[7].trim()
            val digits = who.filter { it.isDigit() || it == '+' }
            val number: String
            val name: String
            if (digits.count { it.isDigit() } >= 3) {
                number = digits; name = digits
            } else {
                if (contacts.isEmpty()) return "Ainda não tenho acesso aos contactos. Abre «Contactos» no dock e dá autorização."
                val c = findContact(who, contacts) ?: return "Não encontrei «$who» nos teus contactos."
                number = c.number; name = c.name
            }
            Actions.sms(ctx, number, body)
            return "Mensagem para $name pronta: «$body». Só tens de carregar em enviar. ✉️"
        }

        if (t.contains("que horas") || t == "horas") {
            return "São " + SimpleDateFormat("HH:mm", Locale("pt", "PT")).format(Date()) + "."
        }
        if (t.contains("que dia") || t.contains("data de hoje")) {
            return "Hoje é " + SimpleDateFormat("EEEE, d 'de' MMMM 'de' yyyy", Locale("pt", "PT")).format(Date()) + "."
        }
        return null
    }
}


/** Nome curto e bonito para ícones: "LUMIN AI Games" → "Games", "LUMIN AI" → "LUMIN AI". */
fun shortLabel(label: String): String {
    val stripped = label.replace(Regex("(?i)^lumin\\s*(ai)?\\s*[-:·]?\\s*"), "").trim()
    if (stripped.length < 3) return label
    val words = stripped.split(Regex("\\s+"))
    return words.joinToString(" ") { w ->
        if (w.length > 3 && w.all { !it.isLetter() || it.isUpperCase() }) w.lowercase().replaceFirstChar { it.uppercase() } else w
    }
}

/** Resumo de notificações em bom português. */
fun notifSummary(list: List<Notif>): String {
    if (list.isEmpty()) return "Sem notificações por ver"
    val top = list.groupBy { it.app }.entries.sortedByDescending { it.value.size }
    val n = list.size
    val head = if (n == 1) "1 notificação" else "$n notificações"
    return when {
        top.size == 1 -> "$head de ${top[0].key}"
        else -> "$head · ${top.take(2).joinToString(" e ") { it.key }}" + if (top.size > 2) " e mais" else ""
    }
}

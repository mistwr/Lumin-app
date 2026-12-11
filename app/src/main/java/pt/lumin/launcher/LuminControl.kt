package pt.lumin.launcher

import android.content.Context
import android.hardware.ConsumerIrManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.RingtoneManager
import android.net.wifi.WifiManager
import android.os.Build
import android.util.Base64
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.MulticastSocket
import java.net.SocketTimeoutException
import java.net.URL
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager

// =====================================================================
// LUMIN Control — comando universal
//  1) Os teus LUMIN: controlar outros telemóveis com LUMIN pela internet (conta LUMIN)
//  2) Na tua rede: TVs Samsung, LG e Roku pelo Wi-Fi
//  3) Infravermelhos: TVs antigas, se o telemóvel tiver emissor IR
// =====================================================================

enum class RKey(val label: String) {
    POWER("⏻"), VOL_UP("Vol +"), VOL_DOWN("Vol −"), MUTE("🔇"), CH_UP("P +"), CH_DOWN("P −"),
    UP("▲"), DOWN("▼"), LEFT("◀"), RIGHT("▶"), OK("OK"), BACK("↩"), HOME("⌂"), PLAY("⏯"),
    NETFLIX("Netflix"), YOUTUBE("YouTube"),
}

// ---------------------------------------------------------------------
// 1) Os teus dispositivos LUMIN (Supabase)
// ---------------------------------------------------------------------

data class LuminDevice(val id: String, val name: String, val model: String, val battery: Int?, val charging: Boolean, val lastSeen: String)
data class DeviceCmd(val id: String, val cmd: String, val arg: String?)

object RemoteDevices {
    private fun p(ctx: Context) = ctx.getSharedPreferences("lumin_control", Context.MODE_PRIVATE)

    fun myId(ctx: Context): String = p(ctx).getString("device_id", null) ?: UUID.randomUUID().toString().also {
        p(ctx).edit().putString("device_id", it).apply()
    }

    fun myName(ctx: Context): String = p(ctx).getString("device_name", null) ?: "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}"
    fun setMyName(ctx: Context, n: String) = p(ctx).edit().putString("device_name", n.trim().take(40)).apply()

    /** Regista/atualiza este telemóvel na conta (batimento). */
    fun heartbeat(ctx: Context): Boolean {
        val uid = LuminAccount.userId(ctx) ?: return false
        val (b, chg) = Device.battery(ctx)
        val body = JSONObject().put("id", myId(ctx)).put("user_id", uid).put("name", myName(ctx))
            .put("model", "${Build.MANUFACTURER} ${Build.MODEL}").put("battery", b).put("charging", chg)
            .put("last_seen", java.time.Instant.now().toString())
        val r = LuminAccount.rest(ctx, "POST", "lumin_devices?on_conflict=id", body.toString(),
            mapOf("Prefer" to "resolution=merge-duplicates,return=minimal")) ?: return false
        return r.first in 200..299
    }

    fun list(ctx: Context): List<LuminDevice> {
        val r = LuminAccount.rest(ctx, "GET", "lumin_devices?select=*&order=last_seen.desc") ?: return emptyList()
        if (r.first !in 200..299) return emptyList()
        val a = JSONArray(r.second)
        return (0 until a.length()).map { a.getJSONObject(it) }.map {
            LuminDevice(it.getString("id"), it.optString("name"), it.optString("model"),
                if (it.isNull("battery")) null else it.optInt("battery"), it.optBoolean("charging"), it.optString("last_seen"))
        }
    }

    fun send(ctx: Context, deviceId: String, cmd: String, arg: String? = null): String? {
        val uid = LuminAccount.userId(ctx) ?: return null
        val body = JSONObject().put("user_id", uid).put("device_id", deviceId).put("from_device", myId(ctx)).put("cmd", cmd)
        if (arg != null) body.put("arg", arg.take(500))
        val r = LuminAccount.rest(ctx, "POST", "lumin_device_commands", body.toString(), mapOf("Prefer" to "return=representation")) ?: return null
        if (r.first !in 200..299) return null
        return runCatching { JSONArray(r.second).getJSONObject(0).getString("id") }.getOrNull()
    }

    /** Resultado de um comando enviado (null enquanto pendente). */
    fun result(ctx: Context, cmdId: String): Pair<String, String?>? {
        val r = LuminAccount.rest(ctx, "GET", "lumin_device_commands?id=eq.$cmdId&select=status,result") ?: return null
        val o = runCatching { JSONArray(r.second).getJSONObject(0) }.getOrNull() ?: return null
        val st = o.optString("status")
        return if (st == "pending") null else st to o.optString("result").ifBlank { null }
    }

    fun pending(ctx: Context): List<DeviceCmd> {
        val r = LuminAccount.rest(ctx, "GET", "lumin_device_commands?device_id=eq.${myId(ctx)}&status=eq.pending&order=created_at.asc&limit=10") ?: return emptyList()
        if (r.first !in 200..299) return emptyList()
        val a = JSONArray(r.second)
        return (0 until a.length()).map { a.getJSONObject(it) }.map { DeviceCmd(it.getString("id"), it.getString("cmd"), it.optString("arg").ifBlank { null }) }
    }

    fun finish(ctx: Context, id: String, ok: Boolean, result: String?) {
        val body = JSONObject().put("status", if (ok) "done" else "failed").put("done_at", java.time.Instant.now().toString())
        if (result != null) body.put("result", result.take(1000))
        LuminAccount.rest(ctx, "PATCH", "lumin_device_commands?id=eq.$id", body.toString(), mapOf("Prefer" to "return=minimal"))
    }

    fun forget(ctx: Context, deviceId: String) { LuminAccount.rest(ctx, "DELETE", "lumin_devices?id=eq.$deviceId") }

    /** Executa um comando recebido de outro LUMIN da mesma conta. */
    fun execute(ctx: Context, c: DeviceCmd, say: (String) -> Unit): Pair<Boolean, String?> = runCatching {
        val am = ctx.getSystemService(AudioManager::class.java)
        when (c.cmd) {
            "ring" -> {
                am.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                val rt = RingtoneManager.getRingtone(ctx, uri)
                rt.audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
                rt.play()
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ runCatching { rt.stop() } }, 20_000)
                true to "A tocar durante 20 s 🔔"
            }
            "flash_on" -> DeviceControl.torch(ctx, true) to "Lanterna ligada"
            "flash_off" -> DeviceControl.torch(ctx, false) to "Lanterna desligada"
            "say" -> { say(c.arg.orEmpty()); true to "Disse: ${c.arg}" }
            "notify" -> {
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    android.widget.Toast.makeText(ctx, "📩 LUMIN: ${c.arg}", android.widget.Toast.LENGTH_LONG).show()
                }
                say("Mensagem: ${c.arg}")
                true to "Mostrado"
            }
            "volume_up" -> { repeat(3) { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0) }; true to "Volume mais alto" }
            "volume_down" -> { repeat(3) { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0) }; true to "Volume mais baixo" }
            "battery" -> { val (b, chg) = Device.battery(ctx); true to "$b%" + if (chg) " (a carregar)" else "" }
            "locate" -> {
                val loc = runCatching {
                    if (ctx.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) != android.content.pm.PackageManager.PERMISSION_GRANTED) null
                    else {
                        val lm = ctx.getSystemService(android.location.LocationManager::class.java)
                        lm.getProviders(true).mapNotNull { pr -> runCatching { lm.getLastKnownLocation(pr) }.getOrNull() }.maxByOrNull { it.time }
                    }
                }.getOrNull()
                if (loc == null) false to "Localização indisponível (sem permissão ou GPS desligado)"
                else true to "https://maps.google.com/?q=${loc.latitude},${loc.longitude}"
            }
            "open_url" -> {
                val u = c.arg.orEmpty()
                if (u.startsWith("https://")) { start(ctx, android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(u))); true to "Aberto" }
                else false to "Só abro links https"
            }
            else -> false to "Comando desconhecido"
        }
    }.getOrElse { false to (it.message ?: "erro") }
}

// ---------------------------------------------------------------------
// 2) TVs na rede Wi-Fi
// ---------------------------------------------------------------------

enum class TvKind(val label: String) { SAMSUNG("Samsung"), LG("LG webOS"), ROKU("Roku"), ANDROID("Android / Google TV"), OTHER("Dispositivo") }

data class NetDevice(val ip: String, val name: String, val maker: String, val kind: TvKind) {
    val key get() = "$kind@$ip"
}

object NetScan {
    private fun get(url: String, timeout: Int = 2500): String? = runCatching {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = timeout; c.readTimeout = timeout
        try { if (c.responseCode in 200..299) c.inputStream.bufferedReader().readText() else null } finally { c.disconnect() }
    }.getOrNull()

    private fun tag(xml: String, t: String) = Regex("<$t>([^<]*)</$t>").find(xml)?.groupValues?.get(1)?.trim()

    /** Procura dispositivos com SSDP/UPnP (TVs, boxes, colunas…). Demora ~4 s. */
    fun scan(ctx: Context): List<NetDevice> {
        val wifi = ctx.applicationContext.getSystemService(WifiManager::class.java)
        val lock = wifi.createMulticastLock("lumin-control").apply { setReferenceCounted(false); acquire() }
        val found = linkedMapOf<String, Pair<String, String>>() // ip -> (location, server/st)
        try {
            MulticastSocket(null).use { sock ->
                sock.reuseAddress = true
                sock.bind(null)
                sock.soTimeout = 1200
                val group = InetAddress.getByName("239.255.255.250")
                listOf("ssdp:all", "urn:dial-multiscreen-org:service:dial:1", "roku:ecp", "urn:samsung.com:device:RemoteControlReceiver:1", "urn:lge-com:service:webos-second-screen:1").forEach { st ->
                    val msg = "M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\nST: $st\r\n\r\n".toByteArray()
                    sock.send(DatagramPacket(msg, msg.size, group, 1900))
                }
                val end = System.currentTimeMillis() + 4000
                val buf = ByteArray(2048)
                while (System.currentTimeMillis() < end) {
                    val pk = DatagramPacket(buf, buf.size)
                    try { sock.receive(pk) } catch (_: SocketTimeoutException) { continue }
                    val txt = String(pk.data, 0, pk.length)
                    val ip = pk.address.hostAddress ?: continue
                    val loc = Regex("(?im)^location:\\s*(.+)$").find(txt)?.groupValues?.get(1)?.trim().orEmpty()
                    val srv = (Regex("(?im)^server:\\s*(.+)$").find(txt)?.groupValues?.get(1) ?: "") + " " +
                        (Regex("(?im)^st:\\s*(.+)$").find(txt)?.groupValues?.get(1) ?: "")
                    val prev = found[ip]
                    if (prev == null || (prev.first.isBlank() && loc.isNotBlank())) found[ip] = loc to srv
                    else found[ip] = prev.first to (prev.second + " " + srv)
                }
            }
        } catch (_: Exception) {
        } finally { runCatching { lock.release() } }

        return found.map { (ip, v) ->
            val (loc, srv) = v
            val xml = if (loc.isNotBlank()) get(loc) else null
            val name = xml?.let { tag(it, "friendlyName") } ?: ip
            val maker = xml?.let { tag(it, "manufacturer") }.orEmpty()
            val all = (srv + " " + maker + " " + name + " " + (xml?.let { tag(it, "modelName") } ?: "")).lowercase()
            val kind = when {
                "roku" in all -> TvKind.ROKU
                "samsung" in all && ("tv" in all || "tizen" in all || "remotecontrolreceiver" in all) -> TvKind.SAMSUNG
                "webos" in all || ("lg electronics" in all && "tv" in all) || "lge" in all -> TvKind.LG
                "android" in all || "google" in all || "chromecast" in all || "dial" in all -> TvKind.ANDROID
                else -> TvKind.OTHER
            }
            NetDevice(ip, name, maker, kind)
        }.sortedBy { if (it.kind == TvKind.OTHER) 1 else 0 }
    }
}

/** Liga a uma TV na rede e envia teclas. */
class TvRemote(private val ctx: Context, val dev: NetDevice, private val onState: (String) -> Unit) {
    private val prefs = ctx.getSharedPreferences("lumin_control", Context.MODE_PRIVATE)
    private var ws: WebSocket? = null
    private var pointer: WebSocket? = null
    private var msgId = 0

    private val client: OkHttpClient by lazy {
        // A TV usa certificado próprio (auto-assinado) dentro da tua rede: aceitamos só para este IP local.
        val tm = object : X509TrustManager {
            override fun checkClientTrusted(c: Array<out X509Certificate>?, a: String?) {}
            override fun checkServerTrusted(c: Array<out X509Certificate>?, a: String?) {}
            override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
        }
        val ssl = SSLContext.getInstance("TLS").apply { init(null, arrayOf(tm), SecureRandom()) }
        OkHttpClient.Builder()
            .sslSocketFactory(ssl.socketFactory, tm)
            .hostnameVerifier { host, _ -> host == dev.ip }
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .build()
    }

    fun connect() {
        when (dev.kind) {
            TvKind.SAMSUNG -> connectSamsung()
            TvKind.LG -> connectLg()
            TvKind.ROKU -> onState("Pronto ✅")
            TvKind.ANDROID -> onState("As Android/Google TV usam emparelhamento próprio — abre a app Google TV para as controlar.")
            TvKind.OTHER -> onState("Este dispositivo ainda não tem comando LUMIN.")
        }
    }

    fun close() { runCatching { ws?.close(1000, null); pointer?.close(1000, null) } }

    // ---- Samsung (Tizen) ----
    private fun connectSamsung() {
        val name = Base64.encodeToString("LUMIN Control".toByteArray(), Base64.NO_WRAP)
        val token = prefs.getString("tok:${dev.ip}", null)
        val url = "wss://${dev.ip}:8002/api/v2/channels/samsung.remote.control?name=$name" + (token?.let { "&token=$it" } ?: "")
        onState("A ligar… aceita o pedido na TV se aparecer.")
        ws = client.newWebSocket(Request.Builder().url(url).build(), object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                val o = runCatching { JSONObject(text) }.getOrNull() ?: return
                if (o.optString("event") == "ms.channel.connect") {
                    o.optJSONObject("data")?.optString("token")?.takeIf { it.isNotBlank() }?.let { prefs.edit().putString("tok:${dev.ip}", it).apply() }
                    onState("Ligado ✅")
                } else if (o.optString("event") == "ms.channel.unauthorized") onState("A TV recusou. Aceita o LUMIN na TV e tenta outra vez.")
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                // TVs mais antigas: porta 8001 sem cifra
                if (ws === webSocket) {
                    ws = client.newWebSocket(Request.Builder().url("ws://${dev.ip}:8001/api/v2/channels/samsung.remote.control?name=$name").build(), object : WebSocketListener() {
                        override fun onOpen(webSocket: WebSocket, response: Response) { onState("Ligado ✅") }
                        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { onState("Não consegui ligar à TV (${t.message}). A TV está ligada e na mesma rede?") }
                    })
                }
            }
        })
    }

    private fun samsungKey(k: RKey): String? = when (k) {
        RKey.POWER -> "KEY_POWER"; RKey.VOL_UP -> "KEY_VOLUP"; RKey.VOL_DOWN -> "KEY_VOLDOWN"; RKey.MUTE -> "KEY_MUTE"
        RKey.CH_UP -> "KEY_CHUP"; RKey.CH_DOWN -> "KEY_CHDOWN"; RKey.UP -> "KEY_UP"; RKey.DOWN -> "KEY_DOWN"
        RKey.LEFT -> "KEY_LEFT"; RKey.RIGHT -> "KEY_RIGHT"; RKey.OK -> "KEY_ENTER"; RKey.BACK -> "KEY_RETURN"
        RKey.HOME -> "KEY_HOME"; RKey.PLAY -> "KEY_PLAY"; else -> null
    }

    private fun samsungApp(id: String) {
        ws?.send(JSONObject().put("method", "ms.channel.emit").put("params", JSONObject().put("event", "ed.apps.launch").put("to", "host")
            .put("data", JSONObject().put("appId", id).put("action_type", "DEEP_LINK"))).toString())
    }

    // ---- LG webOS ----
    private fun connectLg() {
        val key = prefs.getString("lgkey:${dev.ip}", null)
        onState("A ligar… aceita o pedido na TV se aparecer.")
        fun open(url: String, fallback: String?) {
            ws = client.newWebSocket(Request.Builder().url(url).build(), object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    val manifest = JSONObject()
                        .put("manifestVersion", 1).put("appVersion", "1.1").put("signed", JSONObject()
                            .put("created", "20140509").put("appId", "pt.lumin.control").put("vendorId", "pt.lumin")
                            .put("localizedAppNames", JSONObject().put("", "LUMIN Control"))
                            .put("localizedVendorNames", JSONObject().put("", "LUMIN AI"))
                            .put("permissions", JSONArray(listOf("TEST_SECURE", "CONTROL_INPUT_TEXT", "CONTROL_MOUSE_AND_KEYBOARD", "READ_INSTALLED_APPS", "CONTROL_POWER", "CONTROL_AUDIO", "CONTROL_INPUT_TV", "LAUNCH", "LAUNCH_WEBAPP", "APP_TO_APP", "CONTROL_INPUT_MEDIA_PLAYBACK", "CONTROL_INPUT_JOYSTICK", "READ_INPUT_DEVICE_LIST", "WRITE_NOTIFICATION_TOAST")))
                            .put("serial", "2f930e2d2cfe083771f68e4fe7bb07"))
                        .put("permissions", JSONArray(listOf("LAUNCH", "LAUNCH_WEBAPP", "APP_TO_APP", "CONTROL_AUDIO", "CONTROL_INPUT_MEDIA_PLAYBACK", "CONTROL_POWER", "READ_INSTALLED_APPS", "CONTROL_INPUT_TV", "CONTROL_MOUSE_AND_KEYBOARD", "WRITE_NOTIFICATION_TOAST", "CONTROL_INPUT_JOYSTICK", "READ_INPUT_DEVICE_LIST")))
                        .put("signatures", JSONArray().put(JSONObject().put("signatureVersion", 1).put("signature", "")))
                    val payload = JSONObject().put("forcePairing", false).put("pairingType", "PROMPT").put("manifest", manifest)
                    if (key != null) payload.put("client-key", key)
                    webSocket.send(JSONObject().put("type", "register").put("id", "reg0").put("payload", payload).toString())
                }
                override fun onMessage(webSocket: WebSocket, text: String) {
                    val o = runCatching { JSONObject(text) }.getOrNull() ?: return
                    if (o.optString("type") == "registered") {
                        o.optJSONObject("payload")?.optString("client-key")?.takeIf { it.isNotBlank() }?.let { prefs.edit().putString("lgkey:${dev.ip}", it).apply() }
                        onState("Ligado ✅")
                        lgRequest("ssap://com.webos.service.networkinput/getPointerInputSocket", null, "ptr")
                    } else if (o.optString("id") == "ptr") {
                        o.optJSONObject("payload")?.optString("socketPath")?.takeIf { it.isNotBlank() }?.let { path ->
                            pointer = client.newWebSocket(Request.Builder().url(path).build(), object : WebSocketListener() {})
                        }
                    } else if (o.optString("type") == "error" && o.optString("id") == "reg0") onState("A TV recusou o emparelhamento.")
                }
                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    if (fallback != null) open(fallback, null) else onState("Não consegui ligar à TV LG (${t.message}).")
                }
            })
        }
        open("wss://${dev.ip}:3001", "ws://${dev.ip}:3000")
    }

    private fun lgRequest(uri: String, payload: JSONObject?, id: String = "c${msgId++}") {
        val o = JSONObject().put("type", "request").put("id", id).put("uri", uri)
        if (payload != null) o.put("payload", payload)
        ws?.send(o.toString())
    }

    private fun lgButton(name: String) { pointer?.send("type:button\nname:$name\n\n") }

    // ---- Roku (ECP) ----
    private fun roku(path: String) = Thread {
        runCatching {
            val c = URL("http://${dev.ip}:8060/$path").openConnection() as HttpURLConnection
            c.requestMethod = "POST"; c.connectTimeout = 3000; c.readTimeout = 3000; c.doOutput = true
            c.outputStream.use { }
            c.responseCode; c.disconnect()
        }
    }.start()

    fun press(k: RKey) {
        when (dev.kind) {
            TvKind.SAMSUNG -> when (k) {
                RKey.NETFLIX -> samsungApp("11101200001")
                RKey.YOUTUBE -> samsungApp("111299001912")
                else -> samsungKey(k)?.let { code ->
                    ws?.send(JSONObject().put("method", "ms.remote.control").put("params", JSONObject()
                        .put("Cmd", "Click").put("DataOfCmd", code).put("Option", "false").put("TypeOfRemote", "SendRemoteKey")).toString())
                }
            }
            TvKind.LG -> when (k) {
                RKey.POWER -> lgRequest("ssap://system/turnOff", null)
                RKey.VOL_UP -> lgRequest("ssap://audio/volumeUp", null)
                RKey.VOL_DOWN -> lgRequest("ssap://audio/volumeDown", null)
                RKey.MUTE -> lgButton("MUTE")
                RKey.CH_UP -> lgRequest("ssap://tv/channelUp", null)
                RKey.CH_DOWN -> lgRequest("ssap://tv/channelDown", null)
                RKey.UP -> lgButton("UP"); RKey.DOWN -> lgButton("DOWN"); RKey.LEFT -> lgButton("LEFT"); RKey.RIGHT -> lgButton("RIGHT")
                RKey.OK -> lgButton("ENTER"); RKey.BACK -> lgButton("BACK"); RKey.HOME -> lgButton("HOME")
                RKey.PLAY -> lgRequest("ssap://media.controls/play", null)
                RKey.NETFLIX -> lgRequest("ssap://system.launcher/launch", JSONObject().put("id", "netflix"))
                RKey.YOUTUBE -> lgRequest("ssap://system.launcher/launch", JSONObject().put("id", "youtube.leanback.v4"))
            }
            TvKind.ROKU -> roku(
                when (k) {
                    RKey.POWER -> "keypress/Power"; RKey.VOL_UP -> "keypress/VolumeUp"; RKey.VOL_DOWN -> "keypress/VolumeDown"
                    RKey.MUTE -> "keypress/VolumeMute"; RKey.CH_UP -> "keypress/ChannelUp"; RKey.CH_DOWN -> "keypress/ChannelDown"
                    RKey.UP -> "keypress/Up"; RKey.DOWN -> "keypress/Down"; RKey.LEFT -> "keypress/Left"; RKey.RIGHT -> "keypress/Right"
                    RKey.OK -> "keypress/Select"; RKey.BACK -> "keypress/Back"; RKey.HOME -> "keypress/Home"; RKey.PLAY -> "keypress/Play"
                    RKey.NETFLIX -> "launch/12"; RKey.YOUTUBE -> "launch/837"
                }
            )
            else -> {}
        }
    }

    /** Escrever texto na TV (pesquisas). */
    fun type(text: String) {
        when (dev.kind) {
            TvKind.SAMSUNG -> ws?.send(JSONObject().put("method", "ms.remote.control").put("params", JSONObject()
                .put("Cmd", Base64.encodeToString(text.toByteArray(), Base64.NO_WRAP)).put("DataOfCmd", "base64").put("TypeOfRemote", "SendInputString")).toString())
            TvKind.LG -> lgRequest("ssap://com.webos.service.ime/insertText", JSONObject().put("text", text).put("replace", 0))
            TvKind.ROKU -> text.forEach { ch -> roku("keypress/Lit_" + java.net.URLEncoder.encode(ch.toString(), "UTF-8")) }
            else -> {}
        }
    }
}

// ---------------------------------------------------------------------
// 3) Infravermelhos (telemóveis com emissor IR)
// ---------------------------------------------------------------------

enum class IrBrand(val label: String) { SAMSUNG("Samsung"), LG("LG") }

object IrRemote {
    fun available(ctx: Context): Boolean = runCatching { ctx.getSystemService(ConsumerIrManager::class.java)?.hasIrEmitter() == true }.getOrDefault(false)

    private fun code(b: IrBrand, k: RKey): Long? = when (b) {
        IrBrand.SAMSUNG -> when (k) {
            RKey.POWER -> 0xE0E040BFL; RKey.VOL_UP -> 0xE0E0E01FL; RKey.VOL_DOWN -> 0xE0E0D02FL; RKey.MUTE -> 0xE0E0F00FL
            RKey.CH_UP -> 0xE0E048B7L; RKey.CH_DOWN -> 0xE0E008F7L; RKey.UP -> 0xE0E006F9L; RKey.DOWN -> 0xE0E08679L
            RKey.LEFT -> 0xE0E0A659L; RKey.RIGHT -> 0xE0E046B9L; RKey.OK -> 0xE0E016E9L; RKey.BACK -> 0xE0E01AE5L
            RKey.HOME -> 0xE0E09E61L; RKey.PLAY -> 0xE0E0E21DL; else -> null
        }
        IrBrand.LG -> when (k) {
            RKey.POWER -> 0x20DF10EFL; RKey.VOL_UP -> 0x20DF40BFL; RKey.VOL_DOWN -> 0x20DFC03FL; RKey.MUTE -> 0x20DF906FL
            RKey.CH_UP -> 0x20DF00FFL; RKey.CH_DOWN -> 0x20DF807FL; RKey.UP -> 0x20DF02FDL; RKey.DOWN -> 0x20DF827DL
            RKey.LEFT -> 0x20DFE01FL; RKey.RIGHT -> 0x20DF609FL; RKey.OK -> 0x20DF22DDL; RKey.BACK -> 0x20DF14EBL
            RKey.HOME -> 0x20DFC23DL; RKey.PLAY -> 0x20DF0DF2L; else -> null
        }
    }

    /** Padrão de pulsos (µs) para NEC (LG) ou Samsung32. */
    fun pattern(b: IrBrand, value: Long): IntArray {
        val head = if (b == IrBrand.SAMSUNG) intArrayOf(4500, 4500) else intArrayOf(9000, 4500)
        val bits = (31 downTo 0).flatMap { i -> if ((value shr i) and 1L == 1L) listOf(560, 1690) else listOf(560, 560) }
        return head + bits.toIntArray() + intArrayOf(560, 40000)
    }

    fun send(ctx: Context, b: IrBrand, k: RKey): Boolean = runCatching {
        val c = code(b, k) ?: return false
        ctx.getSystemService(ConsumerIrManager::class.java).transmit(38000, pattern(b, c))
        true
    }.getOrDefault(false)
}

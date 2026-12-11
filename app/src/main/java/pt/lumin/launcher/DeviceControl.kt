package pt.lumin.launcher

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings

/** Comandos de voz para controlar o telemóvel: lanterna, Wi-Fi, volume, bloquear, câmara… */
object DeviceControl {
    @Volatile private var torchOn = false

    fun torch(ctx: Context, on: Boolean): Boolean = runCatching {
        val cm = ctx.getSystemService(CameraManager::class.java)
        val id = cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true } ?: return false
        cm.setTorchMode(id, on); torchOn = on; true
    }.getOrDefault(false)

    private fun panel(ctx: Context, action: String, fallback: String) {
        if (Build.VERSION.SDK_INT >= 29 && runCatching { ctx.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
        start(ctx, Intent(fallback))
    }

    /** Devolve uma resposta se o texto for um comando do telemóvel; null caso contrário. */
    fun handle(ctx: Context, t: String): SmartReply? {
        val am = ctx.getSystemService(AudioManager::class.java)
        fun has(vararg w: String) = w.any { t.contains(it) }
        val off = has("desliga", "apaga", "desativa", "tira")
        return when {
            has("lanterna", "luz do telemovel", "flash") -> {
                val on = !off && !(has("lanterna") && torchOn && !has("liga", "acende"))
                if (torch(ctx, on)) SmartReply(if (on) "Lanterna ligada 🔦" else "Lanterna desligada.")
                else SmartReply("Este telemóvel não me deixa controlar a lanterna.")
            }
            has("wi-fi", "wifi", "wi fi") && !has("password", "palavra") -> {
                panel(ctx, Settings.Panel.ACTION_WIFI, Settings.ACTION_WIFI_SETTINGS)
                SmartReply("Abri o Wi-Fi — é só tocar para ${if (off) "desligar" else "ligar"}. 📶")
            }
            has("dados moveis", "internet movel") -> {
                panel(ctx, Settings.Panel.ACTION_INTERNET_CONNECTIVITY, Settings.ACTION_WIRELESS_SETTINGS)
                SmartReply("Abri as ligações de internet. 📡")
            }
            has("bluetooth") -> {
                start(ctx, Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); SmartReply("Abri o Bluetooth. 🎧")
            }
            has("modo aviao") -> {
                start(ctx, Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)); SmartReply("Abri o modo de avião. ✈️")
            }
            has("nao incomodar", "silencio total") -> {
                start(ctx, Intent(Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS)); SmartReply("Abri o «Não incomodar». 🌙")
            }
            has("brilho") -> {
                start(ctx, Intent(Settings.ACTION_DISPLAY_SETTINGS)); SmartReply("Abri o ecrã para ajustares o brilho. ☀️")
            }
            has("sobe o volume", "aumenta o volume", "mais volume", "volume mais alto", "volume no maximo") -> {
                val max = has("maximo")
                if (max) am.setStreamVolume(AudioManager.STREAM_MUSIC, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC), AudioManager.FLAG_SHOW_UI)
                else repeat(2) { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI) }
                SmartReply("Volume ${if (max) "no máximo" else "mais alto"}. 🔊")
            }
            has("baixa o volume", "diminui o volume", "menos volume", "volume mais baixo") -> {
                repeat(2) { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI) }
                SmartReply("Volume mais baixo. 🔉")
            }
            has("silencia", "poe em silencio", "modo silencio", "poe o telemovel em silencio") -> {
                runCatching { am.ringerMode = AudioManager.RINGER_MODE_VIBRATE }
                SmartReply("Telemóvel em vibração. 📳")
            }
            has("tira uma foto", "tirar foto", "abre a camara", "abre a camera", "tira uma selfie") -> {
                start(ctx, Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)); SmartReply("Câmara aberta. 📸")
            }
            has("grava um video", "gravar video") -> {
                start(ctx, Intent(MediaStore.INTENT_ACTION_VIDEO_CAMERA)); SmartReply("Câmara de vídeo aberta. 🎥")
            }
            has("captura de ecra", "print do ecra", "screenshot", "tira um print") -> {
                val svc = LuminAccessibility.instance
                if (svc != null && Build.VERSION.SDK_INT >= 28 && svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT))
                    SmartReply("Captura feita. 📷")
                else SmartReply("Para tirar capturas por voz, ativa os Gestos LUMIN em Personalizar → Permissões.")
            }
            has("bloqueia o telemovel", "bloqueia o ecra", "tranca o telemovel", "bloquear ecra") -> {
                if (Gestures.lock(ctx)) SmartReply("Bloqueado. 🔒") else SmartReply("Ativa os Gestos LUMIN para eu poder bloquear o ecrã.")
            }
            has("bateria") && !has("poupar") -> {
                val (b, chg) = Device.battery(ctx)
                SmartReply("Tens $b% de bateria" + if (chg) " e está a carregar. ⚡" else ".")
            }
            has("definicoes", "configuracoes") && has("abre") -> {
                start(ctx, Intent(Settings.ACTION_SETTINGS)); SmartReply("Abri as definições. ⚙️")
            }
            else -> null
        }
    }
}

/** Ler e responder a WhatsApp/Messenger/Telegram por voz, através das notificações. */
object ChatApps {
    private val pkgs = mapOf(
        "whatsapp" to listOf("com.whatsapp", "com.whatsapp.w4b"),
        "telegram" to listOf("org.telegram.messenger", "org.telegram.plus"),
        "messenger" to listOf("com.facebook.orca"),
        "instagram" to listOf("com.instagram.android"),
        "signal" to listOf("org.thoughtcrime.securesms"),
    )

    private fun appIn(t: String) = pkgs.keys.firstOrNull { t.contains(it) }

    private val replyRe = Regex("^(responde|responder|diz|manda|envia)\\s+(ao|a|à|para o|para a|para)?\\s*([^:,]+?)\\s*(no whatsapp|no telegram|no messenger|no instagram)?\\s*[:,]\\s*(.+)$")

    fun handle(ctx: Context, raw: String, t: String): SmartReply? {
        // "responde ao João: já vou" / "diz à Ana no WhatsApp: chego às 8"
        replyRe.find(t)?.let { m ->
            val who = m.groupValues[3].trim()
            val text = raw.substringAfter(':', raw.substringAfter(',', "")).trim()
            if (who.isBlank() || text.isBlank()) return null
            val list = NotificationStore.items.value.filter { it.reply != null }
            val explicit = m.groupValues[4].isNotBlank()
            val n = list.firstOrNull { norm(it.title).contains(norm(who.removePrefix("mensagem ").removePrefix("para ").trim())) }
                ?: return if (!explicit) null /* deixa seguir para SMS */ else SmartReply(
                    if (!NotificationStore.isEnabled(ctx)) "Para responder por mim preciso de ler as notificações — ativa em Personalizar → Permissões."
                    else "Não encontrei uma mensagem recente de «$who» para responder. Só consigo responder a conversas que estão nas notificações."
                )
            return SmartReply("Abre a conversa em ${n.app} e confirma o envio para ${n.title}: «$text». Não enviei a mensagem.")
        }
        // "lê as mensagens do WhatsApp"
        val app = appIn(t) ?: return null
        if (!(t.contains("le ") || t.startsWith("le") || t.contains("ler") || t.contains("mensagens") || t.contains("o que") || t.contains("quem"))) return null
        if (!NotificationStore.isEnabled(ctx)) return SmartReply("Para ler o ${app.replaceFirstChar { it.uppercase() }} preciso de ler as notificações. Toca abaixo e ativa o «LUMIN».", "_notif")
        val list = NotificationStore.items.value.filter { it.pkg in pkgs.getValue(app) }
        val name = list.firstOrNull()?.app ?: app.replaceFirstChar { it.uppercase() }
        if (list.isEmpty()) return SmartReply("Não tens mensagens novas no $name. ✨")
        val body = list.take(8).joinToString("\n") { n -> "• ${n.title}: ${n.text.take(160)}" }
        return SmartReply("Tens ${list.size} mensage${if (list.size == 1) "m" else "ns"} no $name:\n$body\n\nPara responder diz: «responde ao ${list.first().title}: …»")
    }
}

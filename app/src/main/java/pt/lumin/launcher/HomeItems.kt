package pt.lumin.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File

/**
 * O que aparece no ecrã principal e como: lista de atalhos (apps ou serviços LUMIN),
 * nomes e ícones personalizados pela pessoa.
 *
 * Chaves: apps instaladas → "pacote/atividade"; serviços LUMIN → "svc:<id>".
 */
object HomeStore {
    private const val PREFS = "lumin_home"
    val DEFAULT = listOfNotNull("svc:animation", "svc:filmes", if (BuildConfig.HEALTH) "svc:emergency" else "svc:money", "svc:games")
    const val MAX = 8

    private fun p(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun items(ctx: Context): List<String> {
        val saved = p(ctx).getString("items", null)?.split("|")?.filter { it.isNotBlank() } ?: return DEFAULT
        // Novidade de Natal: a LUMIN Animation entra em primeiro lugar uma vez (podes tirar depois)
        if (!p(ctx).getBoolean("mig_animation", false)) {
            p(ctx).edit().putBoolean("mig_animation", true).apply()
            if ("svc:animation" !in saved) return (listOf("svc:animation") + saved).take(MAX).also { saveItems(ctx, it) }
        }
        return saved
    }

    fun saveItems(ctx: Context, list: List<String>) {
        p(ctx).edit().putString("items", list.distinct().take(MAX).joinToString("|")).apply()
    }

    // ---- nomes ----
    fun label(ctx: Context, key: String): String? = p(ctx).getString("label:$key", null)
    fun setLabel(ctx: Context, key: String, label: String?) {
        p(ctx).edit().apply { if (label.isNullOrBlank()) remove("label:$key") else putString("label:$key", label.trim()) }.apply()
    }

    // ---- ícones ----
    private fun iconFile(ctx: Context, key: String) =
        File(File(ctx.filesDir, "icons").apply { mkdirs() }, key.hashCode().toUInt().toString() + ".png")

    fun emoji(ctx: Context, key: String): String? = p(ctx).getString("emoji:$key", null)

    fun setEmoji(ctx: Context, key: String, emoji: String) {
        iconFile(ctx, key).delete()
        p(ctx).edit().putString("emoji:$key", emoji).apply()
    }

    /** Copia uma imagem da galeria, recorta ao centro em quadrado e guarda como ícone. */
    fun setImage(ctx: Context, key: String, uri: Uri): Boolean = runCatching {
        val src = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return false
        val side = minOf(src.width, src.height)
        val sq = Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
        val out = Bitmap.createScaledBitmap(sq, 192, 192, true)
        iconFile(ctx, key).outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
        p(ctx).edit().remove("emoji:$key").apply()
        true
    }.getOrDefault(false)

    fun reset(ctx: Context, key: String) {
        iconFile(ctx, key).delete()
        p(ctx).edit().remove("emoji:$key").remove("label:$key").apply()
    }

    fun hasCustom(ctx: Context, key: String) = emoji(ctx, key) != null || iconFile(ctx, key).exists() || label(ctx, key) != null

    /** Ícone personalizado (imagem ou emoji), ou null para usar o original. */
    fun customIcon(ctx: Context, key: String): Bitmap? {
        val f = iconFile(ctx, key)
        if (f.exists()) return BitmapFactory.decodeFile(f.absolutePath)
        return emoji(ctx, key)?.let { emojiIcon(it, key) }
    }

    /** Desenha um ícone premium: gradiente + emoji ao centro. */
    fun emojiIcon(emoji: String, seed: String, size: Int = 192): Bitmap {
        val palettes = listOf(
            intArrayOf(0xFF7B6CFF.toInt(), 0xFF2DE2C9.toInt()),
            intArrayOf(0xFFFF5E62.toInt(), 0xFFFF9F43.toInt()),
            intArrayOf(0xFF1E5BFF.toInt(), 0xFF00C2FF.toInt()),
            intArrayOf(0xFF0B5A3C.toInt(), 0xFFC8F36B.toInt()),
            intArrayOf(0xFFB0102E.toInt(), 0xFFE8B04A.toInt()),
            intArrayOf(0xFF2A2A3A.toInt(), 0xFF6C5CE7.toInt()),
        )
        val pal = palettes[(seed.hashCode() and 0x7fffffff) % palettes.size]
        val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, size.toFloat(), size.toFloat(), pal[0], pal[1], Shader.TileMode.CLAMP)
        c.drawRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), size * 0.28f, size * 0.28f, p)
        p.shader = null
        p.textSize = size * 0.52f
        p.textAlign = Paint.Align.CENTER
        val y = size / 2f - (p.descent() + p.ascent()) / 2f
        c.drawText(emoji, size / 2f, y, p)
        return b
    }

    /** Aplica nomes/ícones personalizados a uma app. */
    fun decorate(ctx: Context, a: AppEntry): AppEntry {
        val lbl = label(ctx, a.key)
        val ic = customIcon(ctx, a.key)
        return if (lbl == null && ic == null) a else a.copy(label = lbl ?: a.label, icon = ic?.asImageBitmap() ?: a.icon)
    }

    /** Transforma a lista de chaves em entradas prontas a mostrar na home. */
    fun resolve(ctx: Context, keys: List<String>, apps: List<AppEntry>): List<AppEntry> = keys.mapNotNull { key ->
        if (key.startsWith("svc:")) {
            val s = Catalog.byId(key.removePrefix("svc:")) ?: return@mapNotNull null
            val name = label(ctx, key) ?: shortLabel(s.name)
            val icon = customIcon(ctx, key)
            val installed = Catalog.installed(s, apps)
            when {
                installed != null -> installed.copy(label = name, icon = icon?.asImageBitmap() ?: installed.icon)
                else -> AppEntry(name, key, "", (icon ?: emojiIcon(s.emoji, key)).asImageBitmap(), "LUMIN")
            }
        } else apps.firstOrNull { it.key == key }
    }

    val EMOJIS = listOf(
        "🎬", "🚨", "🎄", "🎮", "🎵", "📺", "🤖", "💡", "💶", "📈", "🏠", "🍽️",
        "⚽", "🌍", "📷", "🎨", "✈️", "🚗", "🛒", "💬", "📞", "📧", "📅", "⏰",
        "❤️", "⭐", "🔥", "🌙", "☀️", "🎁", "🦁", "🐱", "🌸", "💎", "🚀", "🧠",
    )
}

package pt.lumin.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import java.io.File
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Arte offline LUMIN: ilustrações e postais desenhados no próprio telemóvel, sem internet, sem limites e sem
 * precisar de RAM de IA. Não é difusão — são cenas procedurais (Natal, noite, praia, montanha, espaço, cidade…)
 * com cores e detalhes diferentes a cada pedido e texto no centro (ex.: «Feliz Natal, Tomás!»).
 */
object ProceduralArt {
    private enum class Scene { NATAL, CIDADE, PRAIA, MONTANHA, ESPACO, FLORESTA, ABSTRATO }

    private fun scene(n: String): Scene = when {
        listOf("natal", "neve", "pai natal", "presepio", "boneco de neve", "inverno", "postal").any { n.contains(it) } -> Scene.NATAL
        listOf("praia", "mar ", "oceano", "por do sol", "verao", "ilha").any { n.contains(it) } -> Scene.PRAIA
        listOf("montanha", "serra", "neve nas", "alpes").any { n.contains(it) } -> Scene.MONTANHA
        listOf("espaco", "planeta", "galaxia", "estrela", "astronauta", "lua", "universo").any { n.contains(it) } -> Scene.ESPACO
        listOf("cidade", "predio", "skyline", "noite", "urbano", "rua").any { n.contains(it) } -> Scene.CIDADE
        listOf("floresta", "arvore", "bosque", "natureza", "jardim").any { n.contains(it) } -> Scene.FLORESTA
        else -> Scene.ABSTRATO
    }

    /** Texto para o centro: o que estiver entre aspas, "com o texto …", ou «Feliz Natal» nos postais. */
    private fun caption(raw: String, s: Scene): String? {
        Regex("[\"“«](.+?)[\"”»]").find(raw)?.let { return it.groupValues[1].take(40) }
        Regex("(?i)(?:com (?:o )?texto|a dizer|que diz)\\s+(.{2,40})$").find(raw.trim())?.let { return it.groupValues[1].trim() }
        val n = norm(raw)
        if (s == Scene.NATAL && (n.contains("postal") || n.contains("cartao") || n.contains("natal"))) {
            val nome = Regex("(?:para (?:o |a )?)([A-ZÁÉÍÓÚÂÊÔÃÕÇ][\\wáéíóúâêôãõç]+)").find(raw)?.groupValues?.get(1)
            return if (nome != null) "Feliz Natal, $nome!" else "Feliz Natal!"
        }
        return null
    }

    fun render(ctx: Context, prompt: String, portrait: Boolean = false): File {
        val n = norm(prompt)
        val sc = scene(n)
        val w = 1024; val h = if (portrait) 1365 else 1024
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val rnd = Random(prompt.hashCode())
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        when (sc) {
            Scene.NATAL -> natal(c, p, rnd, w, h)
            Scene.CIDADE -> cidade(c, p, rnd, w, h)
            Scene.PRAIA -> praia(c, p, rnd, w, h)
            Scene.MONTANHA -> montanha(c, p, rnd, w, h)
            Scene.ESPACO -> espaco(c, p, rnd, w, h)
            Scene.FLORESTA -> floresta(c, p, rnd, w, h)
            Scene.ABSTRATO -> abstrato(c, p, rnd, w, h)
        }
        caption(prompt, sc)?.let { text(c, it, w, h) }
        p.shader = null; p.color = Color.argb(110, 255, 255, 255); p.textSize = w * 0.026f; p.typeface = Typeface.MONOSPACE
        c.drawText("LUMIN · arte offline", w * 0.035f, h - w * 0.035f, p)
        val dir = File(ctx.cacheDir, "gen").apply { mkdirs() }
        val f = File(dir, "art_${System.currentTimeMillis()}.jpg")
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 93, it) }
        return f
    }

    // ---------- peças ----------
    private fun sky(c: Canvas, p: Paint, w: Int, h: Int, top: Int, bot: Int) {
        p.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), top, bot, Shader.TileMode.CLAMP); c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p); p.shader = null
    }
    private fun glow(c: Canvas, p: Paint, x: Float, y: Float, r: Float, col: Int, a: Int = 255) {
        p.shader = RadialGradient(x, y, r, intArrayOf(Color.argb(a, Color.red(col), Color.green(col), Color.blue(col)), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
        c.drawCircle(x, y, r, p); p.shader = null
    }
    private fun stars(c: Canvas, p: Paint, rnd: Random, w: Int, h: Int, n: Int, maxY: Float) {
        repeat(n) {
            p.color = Color.argb(80 + rnd.nextInt(175), 255, 250, 230)
            c.drawCircle(rnd.nextFloat() * w, rnd.nextFloat() * maxY, w * (0.0012f + rnd.nextFloat() * 0.0035f), p)
        }
    }
    private fun hills(c: Canvas, p: Paint, rnd: Random, w: Int, baseY: Float, amp: Float, col: Int, h: Int) {
        val path = Path(); path.moveTo(0f, h.toFloat()); path.lineTo(0f, baseY)
        val ph = rnd.nextFloat() * 6f; val fr = 1.2f + rnd.nextFloat()
        var x = 0f
        while (x <= w) { path.lineTo(x, baseY + amp * sin(ph + x / w * fr * 2 * PI).toFloat()); x += 12f }
        path.lineTo(w.toFloat(), h.toFloat()); path.close(); p.color = col; c.drawPath(path, p)
    }
    private fun pine(c: Canvas, p: Paint, x: Float, baseY: Float, hh: Float, col: Int, snow: Boolean) {
        val tiers = 4; val tw = hh * 0.55f
        p.color = Color.rgb(70, 45, 28); c.drawRect(x - hh * 0.04f, baseY - hh * 0.1f, x + hh * 0.04f, baseY, p)
        for (i in 0 until tiers) {
            val top = baseY - hh * (1f - i * 0.2f) + hh * 0.2f
            val bot = baseY - hh * (0.15f + (tiers - 1 - i) * 0.0f) - (tiers - 1 - i) * hh * 0.18f
            val half = tw * (0.35f + i * 0.2f) / 2f * 1.4f
            val pa = Path(); pa.moveTo(x, top); pa.lineTo(x - half, bot); pa.lineTo(x + half, bot); pa.close()
            p.color = col; c.drawPath(pa, p)
            if (snow) { p.color = Color.argb(220, 255, 255, 255); val s = Path(); s.moveTo(x, top); s.lineTo(x - half * 0.45f, top + (bot - top) * 0.45f); s.lineTo(x + half * 0.45f, top + (bot - top) * 0.45f); s.close(); c.drawPath(s, p) }
        }
    }
    private fun snowfall(c: Canvas, p: Paint, rnd: Random, w: Int, h: Int, n: Int) {
        repeat(n) { p.color = Color.argb(120 + rnd.nextInt(130), 255, 255, 255); c.drawCircle(rnd.nextFloat() * w, rnd.nextFloat() * h, w * (0.002f + rnd.nextFloat() * 0.006f), p) }
    }
    private fun house(c: Canvas, p: Paint, x: Float, y: Float, s: Float) {
        p.color = Color.rgb(120, 70, 45); c.drawRect(x, y - s, x + s * 1.4f, y, p)
        val roof = Path(); roof.moveTo(x - s * 0.1f, y - s); roof.lineTo(x + s * 0.7f, y - s * 1.6f); roof.lineTo(x + s * 1.5f, y - s); roof.close()
        p.color = Color.rgb(200, 210, 225); c.drawPath(roof, p)
        glow(c, p, x + s * 0.35f, y - s * 0.55f, s * 0.5f, Color.rgb(255, 200, 90), 130)
        p.color = Color.rgb(255, 214, 120); c.drawRect(x + s * 0.2f, y - s * 0.7f, x + s * 0.5f, y - s * 0.4f, p)
        c.drawRect(x + s * 0.9f, y - s * 0.7f, x + s * 1.2f, y - s * 0.4f, p)
        p.color = Color.rgb(70, 40, 25); c.drawRect(x + s * 0.62f, y - s * 0.5f, x + s * 0.82f, y, p)
    }
    private fun gift(c: Canvas, p: Paint, x: Float, y: Float, s: Float, col: Int) {
        p.color = col; c.drawRect(x, y - s, x + s, y, p)
        p.color = Color.argb(230, 255, 215, 90); c.drawRect(x + s * 0.43f, y - s, x + s * 0.57f, y, p); c.drawRect(x, y - s * 0.57f, x + s, y - s * 0.43f, p)
        c.drawCircle(x + s * 0.5f, y - s * 1.08f, s * 0.14f, p)
    }

    // ---------- cenas ----------
    private fun natal(c: Canvas, p: Paint, rnd: Random, w: Int, h: Int) {
        val pal = listOf(intArrayOf(0xFF0B1B3A.toInt(), 0xFF3A5B8C.toInt()), intArrayOf(0xFF1A0B2E.toInt(), 0xFF6A3B7C.toInt()), intArrayOf(0xFF081C15.toInt(), 0xFF2E6B52.toInt()))[rnd.nextInt(3)]
        sky(c, p, w, h, pal[0], pal[1])
        stars(c, p, rnd, w, h, 160, h * 0.5f)
        glow(c, p, w * (0.2f + rnd.nextFloat() * 0.6f), h * 0.16f, w * 0.2f, Color.rgb(255, 245, 210), 150)
        p.color = Color.rgb(255, 248, 225); c.drawCircle(w * 0.5f, h * 0.16f, 0f, p)
        hills(c, p, rnd, w, h * 0.66f, h * 0.035f, Color.rgb(205, 218, 235), h)
        house(c, p, w * (0.58f + rnd.nextFloat() * 0.18f), h * 0.74f, w * 0.1f)
        hills(c, p, rnd, w, h * 0.78f, h * 0.03f, Color.rgb(238, 244, 252), h)
        repeat(7) { pine(c, p, w * (0.05f + it * 0.14f + rnd.nextFloat() * 0.05f), h * (0.78f + rnd.nextFloat() * 0.08f), w * (0.16f + rnd.nextFloat() * 0.12f), Color.rgb(20, 90 + rnd.nextInt(50), 60), true) }
        repeat(3) { gift(c, p, w * (0.1f + it * 0.075f), h * 0.94f, w * (0.06f + rnd.nextFloat() * 0.03f), listOf(Color.rgb(200, 40, 50), Color.rgb(40, 120, 200), Color.rgb(40, 170, 90))[it]) }
        snowfall(c, p, rnd, w, h, 140)
        // luzes de Natal (fio)
        val cols = listOf(Color.rgb(255, 70, 70), Color.rgb(255, 210, 80), Color.rgb(90, 220, 140), Color.rgb(100, 170, 255))
        for (i in 0..20) { val x = i * w / 20f; val y = h * 0.04f + 26f * sin(i * 0.8f); glow(c, p, x, y, w * 0.026f, cols[i % 4], 200); p.color = cols[i % 4]; c.drawCircle(x, y, w * 0.007f, p) }
    }

    private fun cidade(c: Canvas, p: Paint, rnd: Random, w: Int, h: Int) {
        sky(c, p, w, h, Color.rgb(8, 10 + rnd.nextInt(20), 40 + rnd.nextInt(30)), Color.rgb(120 + rnd.nextInt(60), 60 + rnd.nextInt(40), 120))
        stars(c, p, rnd, w, h, 90, h * 0.45f)
        glow(c, p, w * 0.75f, h * 0.2f, w * 0.18f, Color.rgb(255, 235, 200), 160)
        for (layer in 0..2) {
            var x = -20f
            val base = h * (0.7f + layer * 0.06f)
            val tone = 24 + layer * 18
            while (x < w) {
                val bw = w * (0.05f + rnd.nextFloat() * 0.07f); val bh = h * (0.12f + rnd.nextFloat() * 0.3f) * (1f - layer * 0.18f)
                p.color = Color.rgb(tone, tone + 6, tone + 22); c.drawRect(x, base - bh, x + bw, h.toFloat(), p)
                if (layer == 2) {
                    val ws = bw / 5f
                    var yy = base - bh + ws
                    while (yy < base - ws) { var xx = x + ws; while (xx < x + bw - ws) { if (rnd.nextFloat() < 0.55f) { p.color = Color.argb(220, 255, 214, 120); c.drawRect(xx, yy, xx + ws * 0.8f, yy + ws * 0.9f, p) }; xx += ws * 1.5f }; yy += ws * 1.7f }
                }
                x += bw + w * 0.004f
            }
        }
    }

    private fun praia(c: Canvas, p: Paint, rnd: Random, w: Int, h: Int) {
        sky(c, p, w, h * 6 / 10, Color.rgb(40 + rnd.nextInt(40), 40, 110), Color.rgb(255, 150 + rnd.nextInt(60), 90))
        val horizon = h * 0.58f
        c.save(); c.clipRect(0f, 0f, w.toFloat(), horizon); sky(c, p, w, h, Color.rgb(70, 50, 140), Color.rgb(255, 160, 90)); c.restore()
        glow(c, p, w * 0.5f, horizon, w * 0.45f, Color.rgb(255, 210, 120), 200)
        p.color = Color.rgb(255, 238, 190); c.drawCircle(w * 0.5f, horizon - w * 0.03f, w * 0.09f, p)
        p.shader = LinearGradient(0f, horizon, 0f, h * 0.84f, Color.rgb(250, 160, 100), Color.rgb(20, 60, 110), Shader.TileMode.CLAMP); c.drawRect(0f, horizon, w.toFloat(), h * 0.84f, p); p.shader = null
        repeat(26) { val y = horizon + (h * 0.26f) * (it / 26f) * (it / 26f); p.color = Color.argb(150, 255, 235, 190); val ww = w * (0.04f + 0.06f * it / 26f); val cx = w * 0.5f + (rnd.nextFloat() - 0.5f) * w * 0.05f; c.drawRect(cx - ww, y, cx + ww, y + 3f + it * 0.25f, p) }
        hills(c, p, rnd, w, h * 0.86f, h * 0.012f, Color.rgb(236, 205, 150), h)
        // palmeira
        val bx = w * (0.15f + rnd.nextFloat() * 0.1f); p.color = Color.rgb(60, 40, 30); p.style = Paint.Style.STROKE; p.strokeWidth = w * 0.014f
        val tr = Path(); tr.moveTo(bx, h * 0.97f); tr.quadTo(bx + w * 0.05f, h * 0.8f, bx + w * 0.02f, h * 0.62f); c.drawPath(tr, p)
        p.strokeWidth = w * 0.01f; p.color = Color.rgb(20, 90, 60)
        for (i in 0..6) { val a = (-30 + i * 35) * PI / 180; val l = w * 0.14f; val ex = bx + w * 0.02f + (kotlin.math.cos(a) * l).toFloat(); val ey = h * 0.62f - (sin(a) * l * 0.5f).toFloat() + l * 0.25f; val q = Path(); q.moveTo(bx + w * 0.02f, h * 0.62f); q.quadTo((bx + ex) / 2, h * 0.58f - l * 0.2f, ex, ey); c.drawPath(q, p) }
        p.style = Paint.Style.FILL
    }

    private fun montanha(c: Canvas, p: Paint, rnd: Random, w: Int, h: Int) {
        sky(c, p, w, h, Color.rgb(30, 60 + rnd.nextInt(40), 130), Color.rgb(250, 190 + rnd.nextInt(40), 150))
        glow(c, p, w * (0.2f + rnd.nextFloat() * 0.6f), h * 0.22f, w * 0.18f, Color.rgb(255, 240, 200), 200)
        for (l in 0..3) {
            val base = h * (0.55f + l * 0.12f); val col = intArrayOf(Color.rgb(120, 130, 170), Color.rgb(90, 100, 140), Color.rgb(60, 72, 108), Color.rgb(30, 42, 70))[l]
            val path = Path(); path.moveTo(0f, h.toFloat()); path.lineTo(0f, base)
            var x = 0f
            while (x < w) { val peak = h * (0.1f + rnd.nextFloat() * 0.16f) * (1f - l * 0.2f); path.lineTo(x + w * 0.09f, base - peak); path.lineTo(x + w * 0.2f, base - peak * 0.15f); x += w * 0.2f }
            path.lineTo(w.toFloat(), h.toFloat()); path.close(); p.color = col; c.drawPath(path, p)
        }
        repeat(5) { pine(c, p, w * (0.05f + it * 0.2f), h * 0.98f, w * 0.22f, Color.rgb(15, 50, 45), false) }
    }

    private fun espaco(c: Canvas, p: Paint, rnd: Random, w: Int, h: Int) {
        sky(c, p, w, h, Color.rgb(4, 4, 16), Color.rgb(20, 8, 44))
        repeat(3) { glow(c, p, rnd.nextFloat() * w, rnd.nextFloat() * h, w * (0.25f + rnd.nextFloat() * 0.3f), listOf(Color.rgb(120, 60, 220), Color.rgb(40, 110, 230), Color.rgb(220, 70, 150))[it], 70) }
        stars(c, p, rnd, w, h, 320, h.toFloat())
        val px = w * (0.3f + rnd.nextFloat() * 0.4f); val py = h * (0.4f + rnd.nextFloat() * 0.25f); val r = w * (0.17f + rnd.nextFloat() * 0.1f)
        val base = listOf(Color.rgb(230, 120, 70), Color.rgb(90, 160, 230), Color.rgb(200, 170, 110))[rnd.nextInt(3)]
        p.shader = RadialGradient(px - r * 0.35f, py - r * 0.35f, r * 1.4f, intArrayOf(Color.WHITE and 0x00FFFFFF or (0xFF shl 24) or ((base and 0xFFFFFF) + 0x222222).coerceAtMost(0xFFFFFF), base, Color.rgb(10, 10, 30)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(px, py, r, p); p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = r * 0.09f; p.color = Color.argb(170, 255, 230, 190)
        c.save(); c.rotate(-18f, px, py); c.drawOval(RectF(px - r * 1.7f, py - r * 0.32f, px + r * 1.7f, py + r * 0.32f), p); c.restore(); p.style = Paint.Style.FILL
    }

    private fun floresta(c: Canvas, p: Paint, rnd: Random, w: Int, h: Int) {
        sky(c, p, w, h, Color.rgb(160, 210, 230), Color.rgb(250, 240, 200))
        glow(c, p, w * 0.75f, h * 0.15f, w * 0.3f, Color.rgb(255, 245, 190), 200)
        for (l in 0..2) { hills(c, p, rnd, w, h * (0.52f + l * 0.14f), h * 0.04f, Color.rgb(30 + l * 10, 110 - l * 25, 70 - l * 15), h); repeat(8) { pine(c, p, rnd.nextFloat() * w, h * (0.6f + l * 0.14f), w * (0.14f + l * 0.07f), Color.rgb(18 + l * 6, 100 - l * 22, 62 - l * 12), false) } }
    }

    private fun abstrato(c: Canvas, p: Paint, rnd: Random, w: Int, h: Int) {
        fun hue() = Color.HSVToColor(floatArrayOf(rnd.nextFloat() * 360f, 0.7f, 0.9f))
        sky(c, p, w, h, Color.HSVToColor(floatArrayOf(rnd.nextFloat() * 360f, 0.8f, 0.25f)), Color.HSVToColor(floatArrayOf(rnd.nextFloat() * 360f, 0.7f, 0.5f)))
        repeat(9) { glow(c, p, rnd.nextFloat() * w, rnd.nextFloat() * h, w * (0.15f + rnd.nextFloat() * 0.35f), hue(), 120) }
        p.style = Paint.Style.STROKE; p.strokeWidth = w * 0.004f
        repeat(14) { p.color = Color.argb(60 + rnd.nextInt(80), 255, 255, 255); c.drawCircle(w / 2f, h / 2f, w * (0.08f + it * 0.04f), p) }
        p.style = Paint.Style.FILL
    }

    private fun text(c: Canvas, t: String, w: Int, h: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC); textAlign = Paint.Align.CENTER }
        var size = w * 0.11f
        p.textSize = size
        while (p.measureText(t) > w * 0.88f && size > 24f) { size -= 4f; p.textSize = size }
        val y = h * 0.4f
        p.setShadowLayer(18f, 0f, 4f, Color.argb(200, 0, 0, 0)); p.color = Color.argb(60, 0, 0, 0); c.drawText(t, w / 2f + 4f, y + 6f, p)
        p.color = Color.WHITE; c.drawText(t, w / 2f, y, p)
    }
}

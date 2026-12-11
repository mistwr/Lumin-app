package pt.lumin.launcher

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.view.MotionEvent
import android.view.SurfaceHolder
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Um wallpaper LUMIN: família (estilo) + paleta. Gerado por código, nítido em qualquer ecrã. */
data class LuminWp(val name: String, val family: LuminStyle, val base: Int, val colors: IntArray, val festive: Boolean = false)

object LuminWallpapers {
    private fun c(hex: Long) = hex.toInt()

    val all = listOf(
        LuminWp("Vidro Violeta", LuminStyle.GLASS, c(0xFF05060F), intArrayOf(c(0xFF5B4DFF), c(0xFF18D6C0), c(0xFFE23FD0), c(0xFFC9D3FF))),
        LuminWp("Vidro Oceano", LuminStyle.GLASS, c(0xFF030914), intArrayOf(c(0xFF1E5BFF), c(0xFF00C2FF), c(0xFF2DE2A9), c(0xFFB8E6FF))),
        LuminWp("Vidro Pôr do Sol", LuminStyle.GLASS, c(0xFF0E0609), intArrayOf(c(0xFFFF5E62), c(0xFFFF9F43), c(0xFFB44CFF), c(0xFFFFD6A5))),
        LuminWp("Floresta", LuminStyle.BENTO, c(0xFF0D2A22), intArrayOf(c(0xFF123B30), c(0xFF1A4A3C), c(0xFFC8F36B), c(0xFFA0FFB8))),
        LuminWp("Terracota", LuminStyle.BENTO, c(0xFF2A140D), intArrayOf(c(0xFF3B1E14), c(0xFF4A2A1C), c(0xFFFFB86B), c(0xFFF3EEE4))),
        LuminWp("Aurora Verde", LuminStyle.CALM, c(0xFF050506), intArrayOf(c(0xFFA0FFB8), c(0xFF4FD1C5))),
        LuminWp("Aurora Azul", LuminStyle.CALM, c(0xFF040508), intArrayOf(c(0xFF8EC5FF), c(0xFF6C5CE7))),
        LuminWp("Neon Ciano", LuminStyle.NEON, c(0xFF03060F), intArrayOf(c(0xFF00E5FF), c(0xFFFF2BD6), c(0xFF6C5CE7), c(0xFFB8F6FF))),
        LuminWp("Neon Fúcsia", LuminStyle.NEON, c(0xFF08030F), intArrayOf(c(0xFFFF2BD6), c(0xFF00E5FF), c(0xFF7B2CFF), c(0xFFFFC6F4))),
        LuminWp("Terminal Verde", LuminStyle.TERMINAL, c(0xFF020804), intArrayOf(c(0xFF39FF88), c(0xFF0B8F4A))),
        LuminWp("Ouro LUMIN", LuminStyle.OURO, c(0xFF050403), intArrayOf(c(0xFFFFC83D), c(0xFFB8741A), c(0xFF3B6BFF), c(0xFFFFF1C2))),
        LuminWp("Aurora Âmbar", LuminStyle.CALM, c(0xFF070504), intArrayOf(c(0xFFFFC36B), c(0xFFFF6B6B))),
        // 🎄 Coleção de Natal
        LuminWp("Natal · Noite Mágica", LuminStyle.GLASS, c(0xFF040714), intArrayOf(c(0xFF1B3A8C), c(0xFFB3123A), c(0xFF0E6B4A), c(0xFFFFD27A)), festive = true),
        LuminWp("Natal · Vermelho Ouro", LuminStyle.GLASS, c(0xFF12030A), intArrayOf(c(0xFFB0102E), c(0xFFE8B04A), c(0xFF0B5A3C), c(0xFFFFE9B0)), festive = true),
        LuminWp("Natal · Neve Calma", LuminStyle.CALM, c(0xFF05070C), intArrayOf(c(0xFFFFD27A), c(0xFFE04060)), festive = true),
    )

    /** Primeiro wallpaper de Natal de um estilo (ou o primeiro de Natal). */
    fun festiveFor(style: LuminStyle): LuminWp = all.firstOrNull { it.festive && it.family == style } ?: all.first { it.festive }

    /** Pinheiros, luzes, estrela e neve a cair por cima do fundo. */
    private fun drawFestive(c: Canvas, wp: LuminWp, w: Float, h: Float, t: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val gold = wp.colors.last()
        // estrela com brilho
        val sx = w * 0.78f; val sy = h * 0.13f
        blob(c, p, sx, sy, w * 0.32f, gold, (90 + 30 * sin(t * 0.8f)).toInt())
        p.shader = null; p.color = a(gold, 245)
        val star = Path()
        for (i in 0 until 10) {
            val ang = -Math.PI / 2 + i * Math.PI / 5
            val rr = if (i % 2 == 0) w * 0.035f else w * 0.014f
            val x = sx + (rr * cos(ang)).toFloat(); val y = sy + (rr * sin(ang)).toFloat()
            if (i == 0) star.moveTo(x, y) else star.lineTo(x, y)
        }
        star.close(); c.drawPath(star, p)
        // luzes desfocadas (bokeh)
        val r = Random(11)
        val lights = intArrayOf(Color.rgb(255, 70, 90), gold, Color.rgb(90, 230, 150), Color.rgb(255, 255, 255))
        repeat(16) { i ->
            val x = r.nextFloat() * w; val y = h * (0.25f + r.nextFloat() * 0.45f)
            val tw = 0.55f + 0.45f * sin(t * (0.7f + i % 4 * 0.3f) + i)
            blob(c, p, x, y, w * (0.03f + r.nextFloat() * 0.05f), lights[i % lights.size], (120 * tw).toInt())
        }
        // grinalda de luzes em arco
        p.shader = null
        for (i in 0..22) {
            val f = i / 22f
            val x = w * f; val y = h * 0.22f + (h * 0.06f) * sin((f * Math.PI).toFloat())
            val on = 0.4f + 0.6f * ((sin(t * 2f + i * 1.3f) + 1f) / 2f)
            val col = lights[i % 3]
            blob(c, p, x, y, w * 0.022f, col, (200 * on).toInt())
            p.shader = null; p.color = a(col, (255 * on).toInt()); c.drawCircle(x, y, w * 0.006f, p)
        }
        // neve no chão
        p.shader = LinearGradient(0f, h * 0.83f, 0f, h, intArrayOf(a(Color.WHITE, 0), a(Color.WHITE, 60), a(Color.WHITE, 110)), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, h * 0.83f, w, h, p)
        // pinheiros em silhueta
        p.shader = null
        val trees = floatArrayOf(0.06f, 0.2f, 0.36f, 0.62f, 0.8f, 0.95f)
        val sizes = floatArrayOf(0.17f, 0.26f, 0.15f, 0.2f, 0.29f, 0.16f)
        trees.forEachIndexed { i, fx ->
            val tw = w * sizes[i]; val bx = w * fx; val by = h * 0.93f
            p.color = a(Color.rgb(6, 22, 18), 235)
            for (layer in 0 until 4) {
                val lw = tw * (1f - layer * 0.2f); val ly = by - layer * tw * 0.42f
                val path = Path()
                path.moveTo(bx - lw / 2, ly); path.lineTo(bx + lw / 2, ly); path.lineTo(bx, ly - tw * 0.62f); path.close()
                c.drawPath(path, p)
            }
            p.color = a(Color.WHITE, 70)
            c.drawCircle(bx, by - 4 * tw * 0.42f - tw * 0.05f, w * 0.004f, p)
        }
        // flocos de neve a cair
        val sr = Random(5)
        repeat(90) { i ->
            val speed = 0.012f + sr.nextFloat() * 0.03f
            val x0 = sr.nextFloat(); val y0 = sr.nextFloat()
            val size = w * (0.0015f + sr.nextFloat() * 0.004f)
            val y = ((y0 + t * speed) % 1f) * h
            val x = (x0 * w + sin(t * 0.6f + i) * w * 0.015f + w) % w
            p.color = a(Color.WHITE, 120 + (sr.nextFloat() * 120).toInt())
            c.drawCircle(x, y, size, p)
        }
    }

    private fun a(col: Int, al: Int) = Color.argb(al.coerceIn(0, 255), Color.red(col), Color.green(col), Color.blue(col))

    /** Textura de grão (papel/filme) que dá o acabamento premium. */
    fun grain(size: Int = 220, strength: Int = 14): Bitmap {
        val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val r = Random(7)
        val px = IntArray(size * size) {
            val v = r.nextInt(256)
            Color.argb(r.nextInt(strength), v, v, v)
        }
        b.setPixels(px, 0, size, 0, 0, size, size)
        return b
    }

    private val grainCache by lazy { grain() }

    private fun blob(c: Canvas, p: Paint, x: Float, y: Float, r: Float, col: Int, alpha: Int) {
        p.shader = RadialGradient(x, y, r, intArrayOf(a(col, alpha), a(col, alpha / 2), a(col, 0)), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(x, y, r, p)
    }

    private fun base0(col: Int, alpha: Int) = a(col, alpha)

    /** t = tempo (segundos) para a versão animada; 0 para estática. */
    fun draw(c: Canvas, wp: LuminWp, w: Float, h: Float, t: Float = 0f, grainOn: Boolean = true) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        c.drawColor(wp.base)
        val k = wp.colors
        when (wp.family) {
            LuminStyle.GLASS -> {
                blob(c, p, w * (0.08f + 0.06f * sin(t * 0.13f)), h * (0.14f + 0.03f * cos(t * 0.11f)), w * 1.05f, k[0], 235)
                blob(c, p, w * (0.98f + 0.05f * cos(t * 0.09f)), h * (0.47f + 0.04f * sin(t * 0.12f)), w * 0.95f, k[1], 225)
                blob(c, p, w * (0.12f + 0.05f * sin(t * 0.1f + 2)), h * (0.86f + 0.03f * cos(t * 0.08f)), w * 0.85f, k[2], 200)
                blob(c, p, w * (0.78f + 0.04f * cos(t * 0.15f)), h * (0.2f + 0.02f * sin(t * 0.14f)), w * 0.45f, k[3], 90)
                p.shader = LinearGradient(0f, h * 0.3f, w, h * 0.55f, intArrayOf(a(Color.WHITE, 0), a(Color.WHITE, 22), a(Color.WHITE, 0)), floatArrayOf(0.3f, 0.5f, 0.7f), Shader.TileMode.CLAMP)
                c.drawRect(0f, 0f, w, h, p)
            }
            LuminStyle.BENTO -> {
                p.shader = null
                c.save()
                c.rotate(8f + 4f * sin(t * 0.1f), w * 0.1f, h * 0.15f)
                p.color = k[0]
                c.drawOval(RectF(-w * 0.55f, -h * 0.22f, w * 0.75f, h * 0.38f), p)
                c.restore()
                p.color = k[1]
                c.drawCircle(w * (1.05f + 0.02f * cos(t * 0.12f)), h * 0.72f, w * 0.62f, p)
                p.color = k[2]
                c.drawCircle(w * 0.18f, h * (0.62f + 0.01f * sin(t * 0.3f)), w * 0.05f, p)
                p.color = k[3]
                val path = Path()
                val cx = w * 0.82f; val cy = h * 0.3f; val r0 = w * 0.075f
                for (i in 0..12) {
                    val ang = i / 12.0 * 2 * Math.PI
                    val rr = r0 * (if (i % 2 == 0) 1f else 0.78f)
                    val x = cx + (rr * cos(ang + t * 0.2)).toFloat(); val y = cy + (rr * sin(ang + t * 0.2)).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                c.drawPath(path, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = w * 0.012f; p.color = a(k[3], 110)
                c.drawArc(RectF(w * 0.08f, h * 0.8f, w * 0.48f, h * 0.8f + w * 0.4f), 180f, 180f, false, p)
                p.style = Paint.Style.FILL
            }
            LuminStyle.NEON -> {
                blob(c, p, w * 0.5f, h * (0.78f + 0.01f * sin(t * 0.3f)), w * 1.1f, k[1], 70)
                blob(c, p, w * 0.15f, h * 0.12f, w * 0.7f, k[0], 80)
                // grelha em perspetiva
                p.shader = null; p.style = Paint.Style.STROKE; p.strokeWidth = w * 0.0035f
                val hor = h * 0.62f
                for (i in 0..9) {
                    val f = ((i + (t * 0.25f) % 1f) / 10f)
                    val y = hor + (h - hor) * f * f
                    p.color = a(k[0], (30 + 120 * f).toInt()); c.drawLine(0f, y, w, y, p)
                }
                for (i in -8..8) {
                    p.color = a(k[0], 70)
                    c.drawLine(w * 0.5f + i * w * 0.012f, hor, w * 0.5f + i * w * 0.2f, h, p)
                }
                p.style = Paint.Style.FILL
                p.color = a(k[3], 230); c.drawCircle(w * 0.5f, hor - w * 0.12f, w * 0.1f, p)
                p.color = base0(k[1], 120); c.drawRect(0f, hor - w * 0.075f, w, hor - w * 0.06f, p)
            }
            LuminStyle.OURO -> {
                // halo dourado atrás do herói, planeta com luz na borda, estrelas
                blob(c, p, w * 0.5f, h * (0.3f + 0.01f * sin(t * 0.4f)), w * 0.8f, k[1], 85)
                blob(c, p, w * 0.5f, h * 0.3f, w * 0.38f, k[0], (60 + 20 * sin(t * 0.6f)).toInt())
                blob(c, p, w * 0.9f, h * 0.05f, w * 0.5f, k[2], 45)
                p.shader = null; p.style = Paint.Style.STROKE; p.strokeWidth = w * 0.004f
                for (i in 0..2) {
                    p.color = a(k[0], 60 - i * 18)
                    c.drawArc(RectF(-w * 0.35f - i * w * 0.05f, h * 0.9f + i * w * 0.02f, w * 1.35f + i * w * 0.05f, h * 1.5f), 195f, 150f, false, p)
                }
                p.style = Paint.Style.FILL
                val r = Random(5)
                repeat(70) { i ->
                    val tw = 0.5f + 0.5f * sin(t * 1.1f + i)
                    p.color = a(k[3], (30 + r.nextInt(120) * tw).toInt())
                    c.drawCircle(r.nextFloat() * w, r.nextFloat() * h, w * (0.0015f + r.nextFloat() * 0.002f), p)
                }
            }
            LuminStyle.TERMINAL -> {
                p.shader = null
                val r = Random(11)
                p.textSize = w * 0.03f; p.typeface = android.graphics.Typeface.MONOSPACE
                for (col in 0 until 14) {
                    val x = col * w / 14f + w * 0.01f
                    val speed = 0.4f + r.nextFloat()
                    val len = 6 + r.nextInt(10)
                    val head = ((t * speed * 3f + r.nextFloat() * 40f) % 50f)
                    for (j in 0 until len) {
                        val y = (head - j) * w * 0.045f
                        if (y < 0 || y > h) continue
                        p.color = a(k[0], (12 + (len - j) * 6).coerceAtMost(110))
                        c.drawText(if ((col + j + (t * 2).toInt()) % 3 == 0) "1" else "0", x, y, p)
                    }
                }
                blob(c, p, w * 0.5f, h * 1.0f, w * 1.0f, k[1], 60)
            }
            LuminStyle.CALM -> {
                val breathe = 0.85f + 0.15f * sin(t * 0.5f)
                val g = RadialGradient(0f, 0f, 1f, intArrayOf(a(k[0], (150 * breathe).toInt()), a(k[1], (70 * breathe).toInt()), a(k[1], 0)), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
                val m = Matrix()
                m.setScale(w * 0.95f, h * 0.32f)
                m.postTranslate(w * (0.5f + 0.05f * sin(t * 0.07f)), h * 1.02f)
                g.setLocalMatrix(m)
                p.shader = g
                c.drawRect(0f, 0f, w, h, p)
                p.shader = LinearGradient(0f, 0f, w, 0f, intArrayOf(a(k[0], 0), a(k[0], 110), a(k[0], 0)), null, Shader.TileMode.CLAMP)
                c.drawRect(0f, h * 0.725f, w, h * 0.725f + w * 0.003f, p)
                p.shader = null
                val r = Random(3)
                repeat(40) { i ->
                    val tw = 0.5f + 0.5f * sin(t * 1.3f + i)
                    p.color = a(Color.WHITE, (25 + r.nextInt(50) * tw).toInt())
                    c.drawCircle(r.nextFloat() * w, r.nextFloat() * h * 0.6f, w * 0.0018f, p)
                }
            }
        }
        if (wp.festive) drawFestive(c, wp, w, h, t)
        if (grainOn) {
            p.shader = BitmapShader(grainCache, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
            c.drawRect(0f, 0f, w, h, p)
        }
        p.shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(a(Color.BLACK, 40), a(Color.BLACK, 0), a(Color.BLACK, 70)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, p)
    }

    fun render(index: Int, w: Int, h: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        draw(Canvas(bmp), all[index], w.toFloat(), h.toFloat())
        return bmp
    }

    /** which: FLAG_SYSTEM, FLAG_LOCK ou ambos. */
    fun apply(ctx: Context, index: Int, which: Int): Boolean = runCatching {
        val dm = ctx.resources.displayMetrics
        val w = minOf(dm.widthPixels, 1440)
        val h = (w.toFloat() * dm.heightPixels / dm.widthPixels).toInt()
        WallpaperManager.getInstance(ctx).setBitmap(render(index, w, h), null, true, which)
        true
    }.getOrDefault(false)

    fun openLive(ctx: Context) {
        val i = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
            .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(ctx, LuminLiveWallpaper::class.java))
        if (runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isFailure) {
            start(ctx, Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
        }
    }
}

/** Wallpaper animado LUMIN: segue o estilo escolhido (luz líquida, formas ou aurora) e reage ao toque. */
class LuminLiveWallpaper : WallpaperService() {
    override fun onCreateEngine(): Engine = LuminEngine()

    inner class LuminEngine : Engine() {
        private val handler = Handler(Looper.getMainLooper())
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var w = 1f
        private var h = 1f
        private var visible = false
        private var t = 0f
        private val ripples = mutableListOf<FloatArray>()
        private val tick = Runnable { frame() }

        private fun currentWp(): LuminWp {
            val prefs = getSharedPreferences("lumin", MODE_PRIVATE)
            val style = runCatching { LuminStyle.valueOf(prefs.getString("lw_style", "GLASS")!!) }.getOrDefault(LuminStyle.GLASS)
            if (prefs.getBoolean("natal", false)) return LuminWallpapers.festiveFor(style)
            return LuminWallpapers.all.first { it.family == style && !it.festive }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            setTouchEventsEnabled(true)
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            w = width.toFloat(); h = height.toFloat(); frame()
        }

        override fun onVisibilityChanged(v: Boolean) {
            visible = v
            handler.removeCallbacks(tick)
            if (v) frame()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            visible = false
            handler.removeCallbacks(tick)
            super.onSurfaceDestroyed(holder)
        }

        override fun onTouchEvent(event: MotionEvent) {
            if (event.action == MotionEvent.ACTION_DOWN && ripples.size < 5) ripples += floatArrayOf(event.x, event.y, 0f)
        }

        private fun frame() {
            val holder = surfaceHolder
            val canvas = runCatching { holder.lockCanvas() }.getOrNull()
            if (canvas != null) {
                try {
                    t += 0.04f
                    LuminWallpapers.draw(canvas, currentWp(), w, h, t, grainOn = false)
                    paint.style = Paint.Style.STROKE
                    val it = ripples.iterator()
                    while (it.hasNext()) {
                        val r = it.next(); r[2] += 1f
                        paint.strokeWidth = w * 0.003f
                        paint.color = Color.argb((140 - r[2] * 3.5f).toInt().coerceAtLeast(0), 255, 255, 255)
                        canvas.drawCircle(r[0], r[1], r[2] * w * 0.014f, paint)
                        if (r[2] > 40) it.remove()
                    }
                    paint.style = Paint.Style.FILL
                } finally {
                    runCatching { holder.unlockCanvasAndPost(canvas) }
                }
            }
            handler.removeCallbacks(tick)
            if (visible) handler.postDelayed(tick, 40)
        }
    }
}

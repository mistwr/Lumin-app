package pt.lumin.launcher

import android.app.WallpaperManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Color as AColor

/** Os 3 estilos LUMIN: cada um muda o ecrã inicial, as cores e os wallpapers. */
enum class LuminStyle(val label: String, val tagline: String, val defaultAccent: AccentMode) {
    GLASS("Glass", "Vidro líquido e luz. Premium.", AccentMode.PURPLE),
    BENTO("Expressivo", "Blocos de cor, formas e relógio gigante.", AccentMode.LUMIN),
    CALM("Noite", "Minimal, texto e aurora. Foco total.", AccentMode.LUMIN),
    NEON("Neon", "Bordas de luz, grelha cyber e relógio digital.", AccentMode.BLUE),
    TERMINAL("Terminal", "Verde sobre preto. Tudo por comandos.", AccentMode.LUMIN),
    OURO("Ouro", "Preto e dourado: o LUMIN no centro e as apps numa grelha.", AccentMode.GOLD),
}

enum class IconShape(val label: String) { ORIGINAL("Original"), CIRCLE("Círculo"), SQUIRCLE("Arredondado"), SQUARE("Quadrado") }
enum class ClockStyle(val label: String) { BIG("Grande"), MONO("Digital"), MINIMAL("Discreto"), HIDDEN("Sem relógio") }
enum class AccentMode(val label: String, val argb: Long) {
    LUMIN("LUMIN", 0xFFA0FFB8), WALLPAPER("Do wallpaper", 0), BLUE("Azul", 0xFF8EC5FF),
    GOLD("Ouro", 0xFFFFC83D), PURPLE("Roxo", 0xFFC9A7FF), ORANGE("Laranja", 0xFFFFB86B), PINK("Rosa", 0xFFFF9EC7),
}

data class Look(
    val style: LuminStyle = LuminStyle.GLASS,
    val iconShape: IconShape = IconShape.ORIGINAL,
    val clock: ClockStyle = ClockStyle.BIG,
    val labels: Boolean = true,
    val accent: AccentMode = AccentMode.LUMIN,
    val columns: Int = 4,
    val doubleTapLock: Boolean = true,
    val swipeDownNotifs: Boolean = true,
    val homeNotifs: Boolean = true,
)

object LookStore {
    private fun p(ctx: Context) = ctx.getSharedPreferences("lumin", Context.MODE_PRIVATE)

    fun load(ctx: Context): Look {
        val s = p(ctx)
        return Look(
            style = runCatching { LuminStyle.valueOf(s.getString("look_style", "GLASS")!!) }.getOrDefault(LuminStyle.GLASS),
            iconShape = runCatching { IconShape.valueOf(s.getString("look_icon", "ORIGINAL")!!) }.getOrDefault(IconShape.ORIGINAL),
            clock = runCatching { ClockStyle.valueOf(s.getString("look_clock", "BIG")!!) }.getOrDefault(ClockStyle.BIG),
            labels = s.getBoolean("look_labels", true),
            accent = runCatching { AccentMode.valueOf(s.getString("look_accent", "LUMIN")!!) }.getOrDefault(AccentMode.LUMIN),
            columns = s.getInt("look_cols", 4),
            doubleTapLock = s.getBoolean("look_dtl", true),
            swipeDownNotifs = s.getBoolean("look_sdn", true),
            homeNotifs = s.getBoolean("look_hn", true),
        )
    }

    fun save(ctx: Context, l: Look) {
        p(ctx).edit()
            .putString("look_style", l.style.name)
            .putString("look_icon", l.iconShape.name).putString("look_clock", l.clock.name)
            .putBoolean("look_labels", l.labels).putString("look_accent", l.accent.name)
            .putInt("look_cols", l.columns).putBoolean("look_dtl", l.doubleTapLock)
            .putBoolean("look_sdn", l.swipeDownNotifs).putBoolean("look_hn", l.homeNotifs)
            .apply()
    }

    fun hidden(ctx: Context): Set<String> = p(ctx).getStringSet("hidden_apps", emptySet())!!.toSet()
    fun setHidden(ctx: Context, s: Set<String>) = p(ctx).edit().putStringSet("hidden_apps", s).apply()

    /** Cor de destaque: fixa, ou tirada do wallpaper e ajustada para ficar legível sobre fundo escuro. */
    fun accentArgb(ctx: Context, mode: AccentMode): Int {
        if (mode != AccentMode.WALLPAPER) return mode.argb.toInt()
        val c = runCatching {
            WallpaperManager.getInstance(ctx).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)?.let {
                it.secondaryColor?.toArgb()?.takeIf { col -> saturation(col) > 0.25f } ?: it.primaryColor.toArgb()
            }
        }.getOrNull() ?: return AccentMode.LUMIN.argb.toInt()
        val hsv = FloatArray(3)
        AColor.colorToHSV(c, hsv)
        hsv[1] = hsv[1].coerceIn(0.35f, 0.7f)
        hsv[2] = hsv[2].coerceAtLeast(0.92f)
        return AColor.HSVToColor(hsv)
    }

    private fun saturation(c: Int): Float {
        val hsv = FloatArray(3); AColor.colorToHSV(c, hsv); return hsv[1]
    }
}

// ---------------- Categorias automáticas da gaveta ----------------

object Categories {
    const val LUMIN = "LUMIN"
    private val rules = listOf(
        "IA" to listOf("chatgpt", "claude", "gemini", "copilot", "perplexity", "deepseek", "grok", "mistral", "le chat", "character.ai", "poe"),
        "Social" to listOf("whatsapp", "messenger", "instagram", "facebook", "telegram", "tiktok", "twitter", "threads", "snapchat",
            "signal", "discord", "linkedin", "reddit", "pinterest", "bitchat", "business suite"),
        "Finanças" to listOf("banco", "bank", "ctt", "cgd", "caixa", "millennium", "novo banco", "santander", "bpi", "revolut", "mb way",
            "mbway", "paypal", "wallet", "binance", "coinbase", "crypto", "trader", "betclic", "placard", "cartao", "money", "moey", "activobank"),
        "Compras" to listOf("amazon", "shein", "temu", "aliexpress", "olx", "vinted", "worten", "continente", "pingo doce", "lidl",
            "shopify", "ikea", "zara", "glovo", "uber eats", "bolt food", "coin master"),
        "Viagem e mapas" to listOf("maps", "waze", "uber", "bolt", "booking", "airbnb", "ryanair", "tap", "cp ", "comboios", "metro", "travel"),
        "Música e áudio" to listOf("spotify", "music", "deezer", "soundcloud", "shazam", "podcast", "radio", "band live"),
        "Vídeo e fotos" to listOf("youtube", "netflix", "capcut", "camera", "câmara", "galeria", "gallery", "photos", "fotos", "disney",
            "hbo", "max", "prime video", "twitch", "tv", "filmes", "cinema", "camscanner", "video", "vídeo"),
        "Produtividade" to listOf("office", "word", "excel", "powerpoint", "docs", "sheets", "drive", "gmail", "outlook", "calendar", "agenda",
            "notion", "pdf", "scanner", "teams", "zoom", "meet", "slack", "trello", "keep", "notas", "notes", "github", "cloudflare"),
    )

    fun of(ctx: Context, label: String, pkg: String, ai: ApplicationInfo?): String {
        val l = norm(label) + " " + pkg.lowercase()
        if (l.contains("lumin") || pkg.startsWith("pt.lumin")) return LUMIN
        rules.firstOrNull { (_, words) -> words.any { l.contains(it) } }?.let { return it.first }
        return when (ai?.category) {
            ApplicationInfo.CATEGORY_GAME -> "Jogos"
            ApplicationInfo.CATEGORY_SOCIAL -> "Social"
            ApplicationInfo.CATEGORY_AUDIO -> "Música e áudio"
            ApplicationInfo.CATEGORY_VIDEO, ApplicationInfo.CATEGORY_IMAGE -> "Vídeo e fotos"
            ApplicationInfo.CATEGORY_NEWS -> "Notícias"
            ApplicationInfo.CATEGORY_MAPS -> "Viagem e mapas"
            ApplicationInfo.CATEGORY_PRODUCTIVITY -> "Produtividade"
            else -> if (ai != null && (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0) "Sistema" else "Ferramentas"
        }
    }

    val order = listOf(LUMIN, "IA", "Social", "Jogos", "Vídeo e fotos", "Música e áudio", "Finanças", "Compras",
        "Viagem e mapas", "Notícias", "Produtividade", "Ferramentas", "Sistema")
}

package pt.lumin.launcher.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.compositionLocalOf
import pt.lumin.launcher.Look
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import pt.lumin.launcher.R

/** Fundo e superfícies vivos: mudam com o estilo (Glass, Expressivo, Noite). */
val bgState = mutableStateOf(Color(0xFF06071A))
val s1State = mutableStateOf(Color(0xFF141633))
val s2State = mutableStateOf(Color(0xFF1E2147))
val Bg: Color get() = bgState.value
val Surface1: Color get() = s1State.value
val Surface2: Color get() = s2State.value

fun applyPalette(style: pt.lumin.launcher.LuminStyle) {
    when (style) {
        pt.lumin.launcher.LuminStyle.GLASS -> { bgState.value = Color(0xFF06071A); s1State.value = Color(0xFF151735); s2State.value = Color(0xFF20234A) }
        pt.lumin.launcher.LuminStyle.BENTO -> { bgState.value = Color(0xFF0D2A22); s1State.value = Color(0xFF163D31); s2State.value = Color(0xFF1F5A47) }
        pt.lumin.launcher.LuminStyle.CALM -> { bgState.value = Color(0xFF050506); s1State.value = Color(0xFF111113); s2State.value = Color(0xFF1B1B1F) }
        pt.lumin.launcher.LuminStyle.NEON -> { bgState.value = Color(0xFF03060F); s1State.value = Color(0xFF0A1226); s2State.value = Color(0xFF112042) }
        pt.lumin.launcher.LuminStyle.OURO -> { bgState.value = Color(0xFF050403); s1State.value = Color(0xFF16110A); s2State.value = Color(0xFF271D0F) }
        pt.lumin.launcher.LuminStyle.TERMINAL -> { bgState.value = Color(0xFF020804); s1State.value = Color(0xFF07140B); s2State.value = Color(0xFF0D2214) }
    }
}

/** Cores fixas do estilo Expressivo. */
val Cream = Color(0xFFF3EEE4)
val Lime = Color(0xFFC8F36B)
val Mint = Color(0xFFA0FFB8)
val Peach = Color(0xFFFFB86B)
val Coral = Color(0xFFFF8A7A)
val Forest = Color(0xFF0D2A22)
/** Cor de destaque viva: muda com a personalização (LUMIN, cor do wallpaper, etc.) e toda a app acompanha. */
val accentState = mutableStateOf(Color(0xFFA0FFB8))
val Accent: Color get() = accentState.value
val Accent2: Color get() = lerp(accentState.value, Color(0xFF4FD1C5), 0.55f)

/** Preferências de aparência acessíveis em qualquer ecrã. */
val LocalLook = compositionLocalOf { Look() }
val TextDim = Color(0xFF9A9AAE)

/** Identidade LUMIN: Syne nos títulos, Space Mono nos números e etiquetas. */
@OptIn(ExperimentalTextApi::class)
val Syne = FontFamily(
    Font(R.font.syne, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.syne, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    Font(R.font.syne, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
    Font(R.font.syne, FontWeight.ExtraBold, variationSettings = FontVariation.Settings(FontVariation.weight(800))),
)

val Mono = FontFamily(
    Font(R.font.space_mono, FontWeight.Normal),
    Font(R.font.space_mono_bold, FontWeight.Bold),
)

private val base = Typography()
private val LuminType = Typography(
    displayLarge = base.displayLarge.copy(fontFamily = Syne),
    displayMedium = base.displayMedium.copy(fontFamily = Syne),
    headlineLarge = base.headlineLarge.copy(fontFamily = Syne, fontWeight = FontWeight.Bold),
    headlineMedium = base.headlineMedium.copy(fontFamily = Syne, fontWeight = FontWeight.Bold),
    headlineSmall = base.headlineSmall.copy(fontFamily = Syne, fontWeight = FontWeight.Bold),
    titleLarge = base.titleLarge.copy(fontFamily = Syne, fontWeight = FontWeight.Bold),
    titleMedium = base.titleMedium.copy(fontFamily = Syne, fontWeight = FontWeight.SemiBold),
    labelSmall = base.labelSmall.copy(fontFamily = Mono),
)

val TitleStyle = TextStyle(fontFamily = Syne, fontWeight = FontWeight.Bold)

@Composable
fun LuminTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent,
            onPrimary = Color.Black,
            secondary = Accent2,
            background = Bg,
            onBackground = Color.White,
            surface = Surface1,
            onSurface = Color.White,
            surfaceVariant = Surface2,
            onSurfaceVariant = TextDim,
        ),
        typography = LuminType,
        content = content
    )
}
val Gold = Color(0xFFE8C77A)

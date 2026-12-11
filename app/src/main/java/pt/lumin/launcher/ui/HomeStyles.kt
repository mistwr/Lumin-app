package pt.lumin.launcher.ui

import androidx.compose.ui.draw.drawWithContent
import pt.lumin.launcher.shortLabel
import pt.lumin.launcher.notifSummary
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pt.lumin.launcher.AppEntry
import pt.lumin.launcher.Notif
import pt.lumin.launcher.Weather

/** Tudo o que os três ecrãs iniciais precisam de mostrar e fazer. */
class HomeUi(
    val time: String,
    val date: String,
    val dateShort: String,
    val hello: String,
    val weather: Weather?,
    val battery: Pair<Int, Boolean>,
    val notifs: List<Notif>,
    val notifOn: Boolean,
    val luminApps: List<AppEntry>,
    val summary: String,
    val onAsk: () -> Unit,
    val onVoice: () -> Unit,
    val onWeather: () -> Unit,
    val onNotifs: () -> Unit,
    val onDay: () -> Unit,
    val onPoupar: () -> Unit,
    val onHub: () -> Unit,
    val onDrawer: () -> Unit,
    val onDialer: () -> Unit,
    val onMessages: () -> Unit,
    val onApp: (AppEntry) -> Unit,
    val onService: (String) -> Unit = {},
    val onProfile: () -> Unit = {},
)

/** Toque com mola (Material 3 Expressive): encolhe e volta com física. */
@Composable
fun Modifier.springClick(onClick: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(
        if (pressed) 0.94f else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium), label = "spring"
    )
    return this.graphicsLayer { scaleX = s; scaleY = s }.clickable(interactionSource = src, indication = null, onClick = onClick)
}

/** Vidro: translúcido, contorno fino e reflexo no topo. */
fun Modifier.glass(shape: Shape = RoundedCornerShape(28.dp)): Modifier = this
    .clip(shape)
    .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.07f))))
    .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.35f), Color.White.copy(alpha = 0.08f))), shape)

private val Iridescent = Brush.sweepGradient(listOf(Color(0xFF7B6CFF), Color(0xFF2DE2C9), Color(0xFFFF5BD8), Color(0xFF7B6CFF)))

@Composable
internal fun DockIcon(icon: ImageVector, desc: String, tint: Color, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).clip(CircleShape).springClick(onClick), contentAlignment = Alignment.Center) {
        Icon(icon, desc, tint = tint, modifier = Modifier.size(25.dp))
    }
}

@Composable
internal fun AppTile(a: AppEntry, size: Dp, shape: Shape, bg: Color?, label: Color, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(size + 18.dp).springClick(onClick)) {
        Box(
            Modifier.size(size).clip(shape).then(if (bg != null) Modifier.background(bg) else Modifier),
            contentAlignment = Alignment.Center
        ) { Image(a.icon, a.label, Modifier.size(if (bg != null) size * 0.72f else size)) }
        if (LocalLook.current.labels) {
            Text(shortLabel(a.label), color = label, fontSize = 11.sp, fontFamily = Syne,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

// =====================================================================
// A · GLASS — vidro líquido
// =====================================================================

@Composable
fun GlassHome(u: HomeUi, header: Modifier, search: @Composable () -> Unit, middle: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Column(header.fillMaxWidth().padding(top = 18.dp)) {
            Text(u.date, color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp, fontFamily = Mono, letterSpacing = 3.sp)
            if (LocalLook.current.clock != pt.lumin.launcher.ClockStyle.HIDDEN) Text(
                u.time,
                style = TextStyle(brush = Brush.verticalGradient(listOf(Color.White, Color.White.copy(alpha = 0.55f)))),
                fontSize = 96.sp, fontFamily = Syne, fontWeight = FontWeight.Bold, letterSpacing = (-4).sp, lineHeight = 96.sp
            )
            Text(u.hello, color = Color.White.copy(alpha = 0.92f), fontSize = 20.sp, fontFamily = Syne, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(18.dp))
        search()
    }
}

@Composable
fun GlassTiles(u: HomeUi) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f).heightIn(min = 140.dp).glass().springClick(u.onWeather).padding(16.dp)) {
            Text((u.weather?.city ?: "TEMPO").uppercase(), color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp, fontFamily = Mono)
            Text(u.weather?.let { "${it.temp}°" } ?: "—", color = Color.White, fontSize = 44.sp, fontFamily = Syne, fontWeight = FontWeight.Bold)
            Text(u.weather?.let { "${it.emoji} ${it.label} · ↑${it.max}° ↓${it.min}°" } ?: "A carregar…", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, maxLines = 2)
        }
        Column(Modifier.weight(1f).heightIn(min = 140.dp).glass().springClick(u.onDay).padding(16.dp)) {
            Text("LUMIN", color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp, fontFamily = Mono)
            Text(u.summary, color = Color.White, fontSize = 15.sp, fontFamily = Syne, fontWeight = FontWeight.SemiBold, lineHeight = 19.sp,
                maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
            Spacer(Modifier.weight(1f, fill = false))
            Text("Ver resumo →", color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        }
    }
    Row(
        Modifier.fillMaxWidth().glass().springClick(u.onPoupar).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            Text("⚡", fontSize = 18.sp)
        }
        Spacer(Modifier.size(14.dp))
        Column(Modifier.weight(1f)) {
            Text("Poupa na fatura da luz", color = Color.White, fontSize = 15.sp, fontFamily = Syne, fontWeight = FontWeight.SemiBold)
            Text("Simulação grátis · 2 min", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
        }
        Text("›", color = Color.White.copy(alpha = 0.7f), fontSize = 22.sp)
    }
}

@Composable
fun GlassApps(u: HomeUi) {
    if (u.luminApps.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        u.luminApps.take(8).chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                row.forEach { a -> AppTile(a, 60.dp, RoundedCornerShape(20.dp), null, Color.White.copy(alpha = 0.9f)) { u.onApp(a) } }
                repeat(4 - row.size) { Spacer(Modifier.width(78.dp)) }
            }
        }
    }
}

@Composable
fun GlassDock(u: HomeUi, modifier: Modifier, active: Boolean) {
    Row(
        modifier.fillMaxWidth().height(84.dp).glass(RoundedCornerShape(34.dp)),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically
    ) {
        DockIcon(Icons.Filled.Call, "Telefone", Color.White, u.onDialer)
        DockIcon(Icons.Filled.Email, "Mensagens", Color.White, u.onMessages)
        Box(
            Modifier.size(62.dp).clip(CircleShape).background(Iridescent).springClick(u.onAsk),
            contentAlignment = Alignment.Center
        ) {
            if (active) LuminOrb(40.dp, active = true) {} else
                Text("L", color = Color(0xFF05060F), fontSize = 26.sp, fontFamily = Syne, fontWeight = FontWeight.ExtraBold)
        }
        DockIcon(Icons.Filled.Star, "Serviços", Color.White, u.onHub)
        DockIcon(Icons.Filled.Menu, "Apps", Color.White, u.onDrawer)
    }
}

// =====================================================================
// B · EXPRESSIVO — blocos de cor
// =====================================================================

@Composable
fun BentoClock(u: HomeUi, header: Modifier) {
    Column(header.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Cream).padding(horizontal = 22.dp, vertical = 18.dp)) {
        Text(u.date, color = Forest.copy(alpha = 0.7f), fontSize = 12.sp, fontFamily = Mono, letterSpacing = 2.sp)
        if (LocalLook.current.clock != pt.lumin.launcher.ClockStyle.HIDDEN) {
            val parts = u.time.split(":")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(parts.getOrElse(0) { "" }, color = Forest, fontSize = 76.sp, fontFamily = Syne, fontWeight = FontWeight.ExtraBold, letterSpacing = (-3).sp)
                Text(":", color = Color(0xFF2F8F5B), fontSize = 76.sp, fontFamily = Syne, fontWeight = FontWeight.ExtraBold)
                Text(parts.getOrElse(1) { "" }, color = Forest, fontSize = 76.sp, fontFamily = Syne, fontWeight = FontWeight.ExtraBold, letterSpacing = (-3).sp)
            }
        }
        Text(u.hello, color = Forest, fontSize = 18.sp, fontFamily = Syne, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun BentoTiles(u: HomeUi, search: @Composable () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(
            Modifier.weight(1f).heightIn(min = 150.dp)
                .clip(RoundedCornerShape(topStart = CornerSize(50), topEnd = CornerSize(50), bottomEnd = CornerSize(30.dp), bottomStart = CornerSize(30.dp)))
                .background(Lime).springClick(u.onWeather).padding(horizontal = 18.dp, vertical = 16.dp)
        ) {
            Spacer(Modifier.height(10.dp))
            Text((u.weather?.city ?: "TEMPO").uppercase(), color = Forest, fontSize = 11.sp, fontFamily = Mono)
            Text(u.weather?.let { "${it.temp}°" } ?: "—", color = Forest, fontSize = 50.sp, fontFamily = Syne, fontWeight = FontWeight.ExtraBold)
            Text(u.weather?.label?.replaceFirstChar { it.uppercase() } ?: "", color = Forest, fontSize = 13.sp, fontFamily = Syne, fontWeight = FontWeight.SemiBold)
        }
        Column(Modifier.weight(1f).heightIn(min = 150.dp).clip(RoundedCornerShape(30.dp)).background(Mint).springClick(u.onAsk).padding(18.dp)) {
            Box(Modifier.size(46.dp).clip(RoundedCornerShape(16.dp)).background(Forest), contentAlignment = Alignment.Center) {
                Text("L", color = Mint, fontSize = 22.sp, fontFamily = Syne, fontWeight = FontWeight.ExtraBold)
            }
            Spacer(Modifier.height(22.dp))
            Text("Pergunta-me qualquer coisa", color = Forest, fontSize = 17.sp, fontFamily = Syne, fontWeight = FontWeight.Bold, lineHeight = 20.sp)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1.4f).clip(RoundedCornerShape(30.dp)).background(Surface2).springClick(u.onNotifs).padding(18.dp)) {
            val n = u.notifs.firstOrNull()
            Text(if (u.notifOn) "🔔 ${u.notifs.size} NOVAS" else "🔔 NOTIFICAÇÕES", color = Cream, fontSize = 11.sp, fontFamily = Mono)
            Text(
                n?.let { listOf(it.title, it.text).filter { s -> s.isNotBlank() }.joinToString(": ") } ?: if (u.notifOn) "Tudo em dia ✨" else "Toca para ativar",
                color = Cream, fontSize = 14.sp, fontFamily = Syne, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 8.dp)
            )
            n?.let { Text(it.app, color = Cream.copy(alpha = 0.7f), fontSize = 12.sp) }
        }
        Column(
            Modifier.weight(1f).clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp, bottomEnd = 30.dp, bottomStart = 8.dp))
                .background(Peach).springClick(u.onPoupar).padding(18.dp)
        ) {
            Text("⚡", fontSize = 20.sp)
            Text("Poupar na fatura", color = Forest, fontSize = 15.sp, fontFamily = Syne, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
        }
    }
    search()
}

@Composable
fun BentoApps(u: HomeUi) {
    if (u.luminApps.isEmpty()) return
    val shapes = listOf(CircleShape, RoundedCornerShape(22.dp), RoundedCornerShape(topStart = CornerSize(50), topEnd = CornerSize(50), bottomEnd = CornerSize(50), bottomStart = CornerSize(14.dp)), RoundedCornerShape(22.dp))
    val colors = listOf(Cream, Lime, Coral, Mint)
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        u.luminApps.take(8).chunked(4).forEachIndexed { r, row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                row.forEachIndexed { i, a -> val k = r * 4 + i; AppTile(a, 62.dp, shapes[k % 4], colors[k % 4], Cream) { u.onApp(a) } }
                repeat(4 - row.size) { Spacer(Modifier.width(80.dp)) }
            }
        }
    }
}

@Composable
fun BentoDock(u: HomeUi, modifier: Modifier) {
    Row(
        modifier.fillMaxWidth().height(80.dp).clip(RoundedCornerShape(40.dp)).background(Cream),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically
    ) {
        DockIcon(Icons.Filled.Call, "Telefone", Forest, u.onDialer)
        DockIcon(Icons.Filled.Email, "Mensagens", Forest, u.onMessages)
        Box(Modifier.size(58.dp).clip(RoundedCornerShape(20.dp)).background(Forest).springClick(u.onAsk), contentAlignment = Alignment.Center) {
            Text("L", color = Mint, fontSize = 24.sp, fontFamily = Syne, fontWeight = FontWeight.ExtraBold)
        }
        DockIcon(Icons.Filled.Star, "Serviços", Forest, u.onHub)
        DockIcon(Icons.Filled.Menu, "Apps", Forest, u.onDrawer)
    }
}

// =====================================================================
// C · NOITE — minimal, texto
// =====================================================================

@Composable
fun CalmHeader(u: HomeUi, header: Modifier) {
    Column(header.fillMaxWidth().padding(top = 26.dp)) {
        if (LocalLook.current.clock != pt.lumin.launcher.ClockStyle.HIDDEN)
            Text(u.time, color = Color.White, fontSize = 92.sp, fontFamily = Syne, fontWeight = FontWeight.Normal, letterSpacing = (-3).sp, lineHeight = 92.sp)
        val info = listOfNotNull(
            u.dateShort,
            u.weather?.let { "${it.city.uppercase()} ${it.temp}°" },
            if (u.battery.first >= 0) "${u.battery.first}%" else null
        ).joinToString(" · ")
        Text(info, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, fontFamily = Mono, letterSpacing = 3.sp, modifier = Modifier.padding(top = 12.dp))
        val sub = if (u.notifOn && u.notifs.isNotEmpty()) "${notifSummary(u.notifs)} · ${u.hello}" else u.hello
        Text(sub, color = Color.White.copy(alpha = 0.75f), fontSize = 15.sp, fontFamily = Syne, modifier = Modifier.padding(top = 10.dp).clickable { u.onNotifs() })
    }
}

@Composable
fun CalmList(u: HomeUi) {
    val counts = u.notifs.groupBy { it.pkg }.mapValues { it.value.size }
    @Composable
    fun Row1(label: String, tag: String?, accent: Boolean, onClick: () -> Unit) {
        Column(Modifier.fillMaxWidth().springClick(onClick)) {
            Row(Modifier.padding(vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(7.dp).clip(CircleShape)
                        .then(if (accent) Modifier.background(Accent) else Modifier.border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape))
                )
                Spacer(Modifier.size(14.dp))
                Text(label, color = Color.White, fontSize = 22.sp, fontFamily = Syne, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                tag?.let { Text(it, color = Color.White.copy(alpha = 0.45f), fontSize = 11.sp, fontFamily = Mono) }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.07f)))
        }
    }
    Row1("LUMIN", "IA", true, u.onAsk)
    Row1("Telefone", null, false, u.onDialer)
    Row1("Mensagens", null, false, u.onMessages)
    u.luminApps.take(6).forEach { a -> Row1(shortLabel(a.label), counts[a.pkg]?.toString(), false) { u.onApp(a) } }
    Row1("Poupar na fatura", "NOVO", false, u.onPoupar)
    Row1("Serviços", null, false, u.onHub)
}

@Composable
fun CalmBottom(u: HomeUi, search: @Composable () -> Unit, modifier: Modifier) {
    Column(modifier.fillMaxWidth()) {
        search()
        Text(
            "↑ TODAS AS APPS", color = Color.White.copy(alpha = 0.35f), fontSize = 10.sp, fontFamily = Mono, letterSpacing = 2.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp).clickable { u.onDrawer() }
        )
    }
}

/** Barra de pesquisa no estilo de cada tema. */
@Composable
fun StyledSearch(
    style: pt.lumin.launcher.LuminStyle,
    value: String,
    onChange: (String) -> Unit,
    onSubmit: (String) -> Unit,
    onVoice: () -> Unit,
) {
    val field: @Composable (Modifier, Color) -> Unit = { mod, textColor ->
        androidx.compose.foundation.text.BasicTextField(
            value = value, onValueChange = onChange, singleLine = true,
            textStyle = TextStyle(color = textColor, fontSize = 15.sp, fontFamily = Syne),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(Accent),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Send),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onAny = { onSubmit(value) }),
            modifier = mod,
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) Text("Pergunta ao LUMIN…", color = textColor.copy(alpha = 0.55f), fontSize = 15.sp, fontFamily = Syne)
                    inner()
                }
            }
        )
    }
    when (style) {
        pt.lumin.launcher.LuminStyle.GLASS -> Row(
            Modifier.fillMaxWidth().height(56.dp).glass(RoundedCornerShape(30.dp)).padding(start = 18.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Search, null, tint = Color.White, modifier = Modifier.size(22.dp))
            Spacer(Modifier.size(12.dp))
            field(Modifier.weight(1f), Color.White)
            Box(Modifier.size(44.dp).clip(CircleShape).springClick(onVoice), contentAlignment = Alignment.Center) { Text("🎤", fontSize = 18.sp) }
        }
        pt.lumin.launcher.LuminStyle.BENTO -> Row(
            Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(28.dp)).background(Surface1).padding(start = 18.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Search, null, tint = Cream, modifier = Modifier.size(22.dp))
            Spacer(Modifier.size(12.dp))
            field(Modifier.weight(1f), Cream)
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(16.dp)).background(Mint).springClick(onVoice), contentAlignment = Alignment.Center) { Text("🎤", fontSize = 18.sp) }
        }
        pt.lumin.launcher.LuminStyle.NEON -> Row(
            Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF03060F).copy(alpha = 0.7f))
                .border(1.5.dp, Accent, RoundedCornerShape(14.dp)).padding(start = 16.dp, end = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("›", color = Accent, fontSize = 22.sp, fontFamily = Mono)
            Spacer(Modifier.size(10.dp))
            field(Modifier.weight(1f), Color.White)
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).border(1.dp, Accent, RoundedCornerShape(10.dp)).springClick(onVoice), contentAlignment = Alignment.Center) { Text("🎤", fontSize = 16.sp) }
        }
        pt.lumin.launcher.LuminStyle.OURO -> Row(
            Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(26.dp)).background(Color(0xFF14100A).copy(alpha = 0.85f))
                .border(1.dp, Brush.horizontalGradient(listOf(Color(0xFFFFE08A), Color(0xFFB8741A))), RoundedCornerShape(26.dp))
                .padding(start = 18.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Search, null, tint = Accent, modifier = Modifier.size(20.dp))
            Spacer(Modifier.size(10.dp))
            field(Modifier.weight(1f), Color.White)
            Box(Modifier.size(38.dp).clip(CircleShape).background(Accent).springClick(onVoice), contentAlignment = Alignment.Center) { Text("🎤", fontSize = 15.sp) }
        }
        pt.lumin.launcher.LuminStyle.TERMINAL -> Row(
            Modifier.fillMaxWidth().height(52.dp).background(Color(0xFF020804).copy(alpha = 0.8f))
                .border(1.dp, Accent.copy(alpha = 0.6f)).padding(start = 14.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("lumin@phone:~$", color = Accent, fontSize = 12.sp, fontFamily = Mono)
            Spacer(Modifier.size(8.dp))
            field(Modifier.weight(1f), Accent)
            Box(Modifier.size(38.dp).springClick(onVoice), contentAlignment = Alignment.Center) { Text("🎤", fontSize = 16.sp) }
        }
        pt.lumin.launcher.LuminStyle.CALM -> Row(
            Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(26.dp))
                .background(Color(0xFF050506).copy(alpha = 0.55f)).border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(26.dp))
                .padding(start = 18.dp, end = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Search, null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(22.dp))
            Spacer(Modifier.size(12.dp))
            field(Modifier.weight(1f), Color.White)
            Box(Modifier.size(40.dp).clip(CircleShape).background(Accent).springClick(onVoice), contentAlignment = Alignment.Center) { Text("🎤", fontSize = 16.sp) }
        }
    }
}

/** Esbate o topo e o fundo de uma área com scroll (os cartões não "cortam" debaixo das apps). */
fun Modifier.fadeEdges(top: androidx.compose.ui.unit.Dp = 14.dp, bottom: androidx.compose.ui.unit.Dp = 36.dp): Modifier = this
    .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val h = size.height
        if (h <= 0f) return@drawWithContent
        val t = (top.toPx() / h).coerceIn(0f, 0.4f)
        val b = (bottom.toPx() / h).coerceIn(0f, 0.4f)
        drawRect(
            Brush.verticalGradient(
                0f to Color.Transparent, t to Color.Black, (1f - b) to Color.Black, 1f to Color.Transparent
            ),
            blendMode = androidx.compose.ui.graphics.BlendMode.DstIn
        )
    }

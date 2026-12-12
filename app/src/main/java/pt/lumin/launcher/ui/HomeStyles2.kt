package pt.lumin.launcher.ui

import androidx.compose.animation.core.animateFloat
import androidx.compose.runtime.getValue
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pt.lumin.launcher.ClockStyle
import pt.lumin.launcher.notifSummary
import pt.lumin.launcher.shortLabel

// =====================================================================
// D · NEON — bordas de luz
// =====================================================================

private fun Modifier.neon(shape: androidx.compose.ui.graphics.Shape, c: Color) = this
    .clip(shape).background(c.copy(alpha = 0.07f)).border(1.4.dp, c.copy(alpha = 0.85f), shape)

@Composable
fun NeonHeader(u: HomeUi, header: Modifier) {
    Column(header.fillMaxWidth().padding(top = 20.dp)) {
        Text("// ${u.date.uppercase()}", color = Accent, fontSize = 12.sp, fontFamily = Mono, letterSpacing = 2.sp)
        if (LocalLook.current.clock != ClockStyle.HIDDEN)
            Text(u.time, color = Color.White, fontSize = 72.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, letterSpacing = 2.sp,
                modifier = Modifier.padding(top = 4.dp))
        Text(u.hello, color = Accent, fontSize = 16.sp, fontFamily = Syne, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun NeonTiles(u: HomeUi, search: @Composable () -> Unit) {
    val pink = Color(0xFFFF2BD6)
    val shape = RoundedCornerShape(14.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f).heightIn(min = 130.dp).neon(shape, Accent).springClick(u.onWeather).padding(14.dp)) {
            Text((u.weather?.city ?: "TEMPO").uppercase(), color = Accent, fontSize = 10.sp, fontFamily = Mono)
            Text(u.weather?.let { "${it.temp}°" } ?: "—", color = Color.White, fontSize = 42.sp, fontFamily = Mono, fontWeight = FontWeight.Bold)
            Text(u.weather?.let { "${it.emoji} ${it.label}" } ?: "A carregar…", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, maxLines = 2)
        }
        Column(Modifier.weight(1f).heightIn(min = 130.dp).neon(shape, pink).springClick(u.onAsk).padding(14.dp)) {
            Text("LUMIN_AI", color = pink, fontSize = 10.sp, fontFamily = Mono)
            Text("Pergunta-me qualquer coisa", color = Color.White, fontSize = 16.sp, fontFamily = Syne, fontWeight = FontWeight.Bold,
                lineHeight = 19.sp, modifier = Modifier.padding(top = 8.dp))
            Spacer(Modifier.weight(1f, fill = false))
            Text("▌", color = pink, fontSize = 16.sp, fontFamily = Mono)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1.3f).neon(shape, Color(0xFF7B6CFF)).springClick(u.onNotifs).padding(14.dp)) {
            Text(if (u.notifOn) "NOTIFS · ${u.notifs.size}" else "NOTIFS", color = Color(0xFFB4ABFF), fontSize = 10.sp, fontFamily = Mono)
            Text(if (u.notifOn && u.notifs.isNotEmpty()) notifSummary(u.notifs) else if (u.notifOn) "Tudo em dia ✨" else "Toca para ativar",
                color = Color.White, fontSize = 13.sp, fontFamily = Syne, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        }
        Column(Modifier.weight(1f).neon(shape, Color(0xFFFFC857)).springClick(u.onPoupar).padding(14.dp)) {
            Text("⚡", fontSize = 18.sp)
            Text("Poupar na fatura", color = Color.White, fontSize = 14.sp, fontFamily = Syne, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
        }
    }
    search()
}

@Composable
fun NeonApps(u: HomeUi) {
    if (u.luminApps.isEmpty()) return
    val cols = listOf(Accent, Color(0xFFFF2BD6), Color(0xFF7B6CFF), Color(0xFFFFC857))
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        u.luminApps.take(8).chunked(4).forEachIndexed { r, row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                row.forEachIndexed { i, a ->
                    val col = cols[(r * 4 + i) % 4]
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(76.dp).springClick { u.onApp(a) }) {
                        Box(Modifier.size(60.dp).neon(RoundedCornerShape(16.dp), col), contentAlignment = Alignment.Center) {
                            androidx.compose.foundation.Image(a.icon, a.label, Modifier.size(40.dp))
                        }
                        if (LocalLook.current.labels)
                            Text(shortLabel(a.label), color = col, fontSize = 10.sp, fontFamily = Mono, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 5.dp))
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.width(76.dp)) }
            }
        }
    }
}

@Composable
fun NeonDock(u: HomeUi, modifier: Modifier) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier.fillMaxWidth().height(74.dp).neon(shape, Accent),
        horizontalArrangement = Arrangement.SpaceAround, verticalAlignment = Alignment.CenterVertically
    ) {
        DockIcon(Icons.Filled.Call, "Telefone", Accent, u.onDialer)
        DockIcon(Icons.Filled.Email, "Mensagens", Accent, u.onMessages)
        Box(Modifier.size(54.dp).neon(RoundedCornerShape(14.dp), Color(0xFFFF2BD6)).springClick(u.onAsk), contentAlignment = Alignment.Center) {
            Text("L", color = Color(0xFFFF2BD6), fontSize = 24.sp, fontFamily = Mono, fontWeight = FontWeight.Bold)
        }
        DockIcon(Icons.Filled.Star, "Serviços", Accent, u.onHub)
        DockIcon(Icons.Filled.Menu, "Apps", Accent, u.onDrawer)
    }
}

// =====================================================================
// E · TERMINAL — comandos
// =====================================================================

@Composable
fun TermHeader(u: HomeUi, header: Modifier) {
    Column(header.fillMaxWidth().padding(top = 22.dp)) {
        Text("lumin@phone:~$ date", color = Accent.copy(alpha = 0.7f), fontSize = 12.sp, fontFamily = Mono)
        if (LocalLook.current.clock != ClockStyle.HIDDEN)
            Text(u.time, color = Accent, fontSize = 64.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 2.dp))
        val info = listOfNotNull(u.dateShort, u.weather?.let { "${it.city} ${it.temp}°" }, if (u.battery.first >= 0) "bat ${u.battery.first}%" else null).joinToString("  |  ")
        Text(info, color = Accent.copy(alpha = 0.7f), fontSize = 12.sp, fontFamily = Mono)
        Text("> ${u.hello}", color = Accent, fontSize = 14.sp, fontFamily = Mono, modifier = Modifier.padding(top = 8.dp).clickable { u.onNotifs() })
    }
}

@Composable
fun TermList(u: HomeUi) {
    @Composable
    fun Line(cmd: String, note: String?, onClick: () -> Unit) {
        Row(Modifier.fillMaxWidth().springClick(onClick).padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("$ ", color = Accent.copy(alpha = 0.6f), fontSize = 17.sp, fontFamily = Mono)
            Text(cmd, color = Accent, fontSize = 17.sp, fontFamily = Mono, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            note?.let { Text("[$it]", color = Accent.copy(alpha = 0.5f), fontSize = 11.sp, fontFamily = Mono) }
        }
    }
    val counts = u.notifs.groupBy { it.pkg }.mapValues { it.value.size }
    Line("lumin --ask", "IA", u.onAsk)
    Line("phone", null, u.onDialer)
    Line("messages", null, u.onMessages)
    u.luminApps.take(6).forEach { a -> Line(shortLabel(a.label).lowercase().replace(" ", "-"), counts[a.pkg]?.toString(), { u.onApp(a) }) }
    Line("poupar --fatura", "NOVO", u.onPoupar)
    Line("services", null, u.onHub)
}

@Composable
fun TermBottom(u: HomeUi, search: @Composable () -> Unit, modifier: Modifier) {
    Column(modifier.fillMaxWidth()) {
        search()
        Text("ls /apps   ↑", color = Accent.copy(alpha = 0.45f), fontSize = 11.sp, fontFamily = Mono,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp).clickable { u.onDrawer() })
    }
}

// =====================================================================
// F · OURO — preto e dourado, herói LUMIN + grelha 3×3 + barra inferior
// =====================================================================

private val GoldHi = Color(0xFFFFE08A)
private val GoldMid = Color(0xFFFFC83D)
private val GoldLo = Color(0xFFB8741A)
private val GoldEdge get() = androidx.compose.ui.graphics.Brush.linearGradient(listOf(GoldHi, GoldLo, GoldHi))

private fun Modifier.goldBox(shape: androidx.compose.ui.graphics.Shape, fill: Float = 0.08f) = this
    .clip(shape)
    .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFFFFC83D).copy(alpha = fill + 0.04f), Color(0xFF0A0805).copy(alpha = 0.88f))))
    .border(1.2.dp, GoldEdge, shape)

@Composable
private fun GoldIconBtn(emoji: String, onClick: () -> Unit) {
    Box(Modifier.size(38.dp).goldBox(androidx.compose.foundation.shape.CircleShape, 0.1f).springClick(onClick), contentAlignment = Alignment.Center) {
        Text(emoji, fontSize = 16.sp)
    }
}

@Composable
fun GoldHeader(u: HomeUi, header: Modifier, onSearch: () -> Unit, onSettings: () -> Unit) {
    Row(header.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("∞", color = GoldHi, fontSize = 34.sp, fontWeight = FontWeight.Bold,
            style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(GoldMid, blurRadius = 16f)))
        Spacer(Modifier.size(8.dp))
        Column(Modifier.weight(1f)) {
            Text("LUMIN AI", color = GoldHi, fontSize = 11.sp, fontFamily = Mono, letterSpacing = 2.sp)
            Text("Launcher", color = Color.White, fontSize = 18.sp, fontFamily = Syne, fontWeight = FontWeight.Bold)
        }
        if (LocalLook.current.clock != ClockStyle.HIDDEN)
            Text(u.time, color = Color.White.copy(alpha = 0.85f), fontSize = 15.sp, fontFamily = Mono, modifier = Modifier.padding(end = 10.dp))
        GoldIconBtn("🔍", onSearch)
        Spacer(Modifier.size(8.dp))
        GoldIconBtn("⚙️", onSettings)
    }
}

/** Orbe dourado animado: halo, anéis de luz, partículas em órbita e o símbolo ∞ ao centro. */
@Composable
private fun GoldOrb(modifier: Modifier) {
    val tr = androidx.compose.animation.core.rememberInfiniteTransition(label = "gold")
    val spin by tr.animateFloat(0f, 360f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(24000, easing = androidx.compose.animation.core.LinearEasing)), label = "spin")
    val pulse by tr.animateFloat(0.85f, 1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(2600, easing = androidx.compose.animation.core.FastOutSlowInEasing), androidx.compose.animation.core.RepeatMode.Reverse), label = "pulse")
    Box(modifier, contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
            val c = center; val r = size.minDimension / 2f
            drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(listOf(GoldMid.copy(alpha = 0.45f * pulse), GoldLo.copy(alpha = 0.18f), Color.Transparent), c, r), r, c)
            drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(listOf(Color(0xFF1A1206), Color(0xFF050403)), c, r * 0.62f), r * 0.62f, c)
            listOf(0.62f, 0.76f, 0.9f).forEachIndexed { i, f ->
                drawCircle(GoldHi.copy(alpha = (0.75f - i * 0.2f) * pulse), r * f, c, style = androidx.compose.ui.graphics.drawscope.Stroke(width = (2.2f - i * 0.5f).dp.toPx()))
            }
            // arco de luz a rodar
            drawArc(
                androidx.compose.ui.graphics.Brush.sweepGradient(listOf(Color.Transparent, GoldHi, Color.Transparent), c),
                spin, 110f, false, topLeft = androidx.compose.ui.geometry.Offset(c.x - r * 0.76f, c.y - r * 0.76f),
                size = androidx.compose.ui.geometry.Size(r * 1.52f, r * 1.52f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
            )
            // partículas em órbita
            for (i in 0 until 14) {
                val a = Math.toRadians((spin * (if (i % 2 == 0) 1 else -1) * 0.6 + i * 360.0 / 14)).toFloat()
                val rr = r * (0.7f + 0.2f * ((i * 37) % 10) / 10f)
                drawCircle(GoldHi.copy(alpha = 0.35f + 0.5f * ((i * 53) % 10) / 10f), (1.2f + (i % 3)).dp.toPx(),
                    androidx.compose.ui.geometry.Offset(c.x + (kotlin.math.cos(a) * rr), c.y + (kotlin.math.sin(a) * rr)))
            }
        }
        Text("∞", color = GoldHi, fontSize = 64.sp, fontWeight = FontWeight.Bold,
            style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(GoldMid, blurRadius = 36f)))
    }
}

@Composable
fun GoldHero(u: HomeUi) {
    val tr = androidx.compose.animation.core.rememberInfiniteTransition(label = "wave")
    val ph by tr.animateFloat(0f, (2 * Math.PI).toFloat(), androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(2200, easing = androidx.compose.animation.core.LinearEasing)), label = "ph")
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        GoldOrb(Modifier.size(170.dp).springClick(u.onAsk))
        Text("LUMIN AI", color = Color.White, fontSize = 27.sp, fontFamily = Syne, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 2.dp))
        Text("Como posso ajudar?", color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp, fontFamily = Syne)
        Box(Modifier.fillMaxWidth().height(64.dp).padding(top = 6.dp), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
                val n = 44; val gap = size.width / n; val mid = size.height / 2f
                for (i in 0 until n) {
                    val x = gap * (i + 0.5f)
                    val dist = kotlin.math.abs(i - n / 2f) / (n / 2f)
                    val env = (1f - dist * dist).coerceAtLeast(0.08f)
                    val h = (mid * 0.95f) * env * (0.35f + 0.65f * kotlin.math.abs(kotlin.math.sin(ph + i * 0.55f)))
                    drawLine(GoldHi.copy(alpha = 0.25f + 0.65f * env), androidx.compose.ui.geometry.Offset(x, mid - h), androidx.compose.ui.geometry.Offset(x, mid + h),
                        strokeWidth = 2.2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                }
            }
            Box(
                Modifier.size(54.dp).clip(androidx.compose.foundation.shape.CircleShape)
                    .background(Color(0xFF0A0805)).border(1.5.dp, GoldEdge, androidx.compose.foundation.shape.CircleShape).springClick(u.onVoice),
                contentAlignment = Alignment.Center
            ) { Text("🎙️", fontSize = 22.sp) }
        }
    }
}

/** Atalhos de telefone e mensagens (continuam a existir no estilo Ouro). */
@Composable
fun GoldQuick(u: HomeUi) {
    val shape = RoundedCornerShape(26.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(Triple("📞", "Telefone", u.onDialer), Triple("💬", "Mensagens", u.onMessages)).forEach { (e, l, f) ->
            Row(
                Modifier.weight(1f).height(48.dp).goldBox(shape, 0.1f).springClick(f),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
            ) {
                Text(e, fontSize = 19.sp)
                Spacer(Modifier.size(8.dp))
                Text(l, color = Color.White, fontSize = 14.sp, fontFamily = Syne, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

private data class GoldTile(val id: String, val label: String)

@Composable
private fun GoldTileIcon(id: String) {
    when (id) {
        "luminai" -> Text("∞", color = GoldHi, fontSize = 34.sp, fontWeight = FontWeight.Bold,
            style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(GoldMid, blurRadius = 14f)))
        "emergency" -> Box(Modifier.size(34.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Color(0xFFE5201B)), contentAlignment = Alignment.Center) {
            Text("SOS", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
        }
        else -> Text(
            when (id) { "filmes" -> "🎞️"; "tv" -> "📺"; "games" -> "🎮"; "music" -> "🎵"; "ementas" -> "🍽️"; "studio" -> "🎬"; "animation" -> "🪄"; else -> "😊" },
            fontSize = 30.sp
        )
    }
}

@Composable
fun GoldGrid(u: HomeUi) {
    val tiles = listOf(
        GoldTile("luminai", "LUMIN AI"), *(if (pt.lumin.launcher.BuildConfig.HEALTH) arrayOf(GoldTile("emergency", "Emergency")) else arrayOf(GoldTile("ementas", "Ementas"))), GoldTile("filmes", "Filmes"),
        GoldTile("tv", "TV"), GoldTile("games", "Games"), GoldTile("music", "Music"),
        GoldTile("studio", "Studio"), GoldTile("animation", "Animation"), GoldTile("kids", "Kids"),
    )
    val shape = RoundedCornerShape(16.dp)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        tiles.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { t ->
                    Column(
                        Modifier.weight(1f).height(74.dp).goldBox(shape).springClick { u.onService(t.id) },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                    ) {
                        GoldTileIcon(t.id)
                        Text(t.label, color = Color.White, fontSize = 12.sp, fontFamily = Syne, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 3.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun GoldNav(u: HomeUi, modifier: Modifier) {
    val shape = RoundedCornerShape(32.dp)
    @Composable
    fun Item(icon: String, label: String, selected: Boolean, onClick: () -> Unit) {
        Column(
            Modifier.clip(RoundedCornerShape(24.dp)).then(if (selected) Modifier.goldBox(RoundedCornerShape(24.dp), 0.22f) else Modifier)
                .springClick(onClick).padding(horizontal = 14.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(icon, fontSize = 20.sp)
            Text(label, color = if (selected) GoldHi else Color.White.copy(alpha = 0.8f), fontSize = 10.sp, fontFamily = Syne,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
        }
    }
    Row(
        modifier.fillMaxWidth().height(70.dp).goldBox(shape, 0.04f).padding(horizontal = 6.dp),
        horizontalArrangement = Arrangement.SpaceAround, verticalAlignment = Alignment.CenterVertically
    ) {
        Item("🏠", "Início", true) {}
        Item("⊞", "Apps", false, u.onDrawer)
        Item("🎙️", "Assistente", false, u.onAsk)
        Item("📋", "Tarefas", false, u.onDay)
        Item("👤", "Perfil", false, u.onProfile)
    }
}

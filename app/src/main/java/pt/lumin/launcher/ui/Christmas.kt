package pt.lumin.launcher.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pt.lumin.launcher.Festive
import pt.lumin.launcher.LauncherViewModel
import pt.lumin.launcher.Screen
import kotlin.math.sin
import kotlin.random.Random

val XmasRed = Color(0xFFE0304E)
val XmasGreen = Color(0xFF1E8A5A)

/** Neve leve a cair por cima da home (não bloqueia toques). */
@Composable
fun SnowFall(modifier: Modifier = Modifier, count: Int = 55) {
    val flakes = remember {
        val r = Random(42)
        List(count) { floatArrayOf(r.nextFloat(), r.nextFloat(), 0.4f + r.nextFloat() * 1.2f, 1.2f + r.nextFloat() * 2.6f, r.nextFloat() * 6f) }
    }
    val t by rememberInfiniteTransition(label = "snow").animateFloat(
        0f, 1000f, infiniteRepeatable(tween(1_000_000, easing = LinearEasing), RepeatMode.Restart), label = "t"
    )
    Canvas(modifier.fillMaxSize()) {
        val sec = t
        flakes.forEach { f ->
            val y = ((f[1] + sec * 0.018f * f[2]) % 1f) * size.height
            val x = ((f[0] * size.width + sin(sec * 0.5f + f[4]) * 14.dp.toPx()) + size.width) % size.width
            drawCircle(Color.White.copy(alpha = 0.35f + 0.1f * f[2]), radius = f[3].dp.toPx() * 0.8f, center = Offset(x, y))
        }
    }
}

/** Cartão de Natal no Feed: contagem, postal, wallpapers. */
@Composable
fun ChristmasCard(vm: LauncherViewModel) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF3A0A16), Color(0xFF0B2A1E))))
            .border(1.dp, Gold.copy(alpha = 0.45f), RoundedCornerShape(26.dp))
            .padding(18.dp)
    ) {
        Text("🎄 MODO NATAL", color = Gold, fontSize = 11.sp, fontFamily = Mono, letterSpacing = 2.sp)
        Spacer(Modifier.size(4.dp))
        Text(Festive.headline(), color = Color.White, fontSize = 22.sp, fontFamily = Syne, fontWeight = FontWeight.ExtraBold)
        Text("Cria postais, wallpapers e imagens de Natal com o LUMIN.", color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp)
        Spacer(Modifier.size(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            XmasButton("🎬 História", Color(0xFF6B2FD6)) { vm.go(Screen.Story) }
            XmasButton("💌 Postal", XmasRed) {
                vm.openChat("Cria um postal de Natal para a minha família")
            }
            XmasButton("🖼️ Fundos", Color(0xFF2A2A3A)) { vm.go(Screen.Wallpapers) }
        }
        Spacer(Modifier.size(10.dp))
        val ctx = LocalContext.current
        Text(
            "✨ Época da Alegria: memória → história → música → videoclip",
            color = Color(0xFF140F05), fontSize = 13.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                .background(Brush.linearGradient(listOf(Color(0xFFF6E3A1), Color(0xFFE9C46A))))
                .clickable { openAlegria(ctx, vm, "feed") }.padding(horizontal = 12.dp, vertical = 10.dp)
        )
    }
}

/** Campanha «Bem-vindo à época da alegria»: abre o percurso no LUMIN AI Studio (mesma conta LUMIN). */
const val ALEGRIA_URL = "https://luminai.pt/studio/?from=launcher&utm_source=lumin_launcher&utm_medium=app&utm_campaign=epoca_alegria"

fun openAlegria(ctx: android.content.Context, vm: LauncherViewModel, where: String) {
    openWeb(ctx, vm, "$ALEGRIA_URL&utm_content=$where#alegria", "Época da Alegria")
}

/** Destaque na home (Modo Natal): preto e dourado, discreto. */
@Composable
fun AlegriaBanner(vm: LauncherViewModel) {
    val ctx = LocalContext.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF07070B), Color(0xFF2A2112), Color(0xFF07070B))))
            .border(1.dp, Gold.copy(alpha = 0.6f), RoundedCornerShape(24.dp))
            .springClick { openAlegria(ctx, vm, "home") }.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("✨", fontSize = 30.sp)
        Spacer(Modifier.size(12.dp))
        Column(Modifier.weight(1f)) {
            Text("BEM-VINDO À ÉPOCA DA ALEGRIA", color = Gold, fontSize = 10.sp, fontFamily = Mono, letterSpacing = 2.sp)
            Text("A tua vida. A tua história. A tua arte.", color = Color.White, fontSize = 16.sp, fontFamily = Syne, fontWeight = FontWeight.Bold)
            Text("Uma memória vira história, música e videoclip", color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
        }
        Text("→", color = Gold, fontSize = 22.sp)
    }
}

@Composable
private fun XmasButton(label: String, bg: Color, onClick: () -> Unit) {
    Text(
        label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(bg)
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
            .clickable { onClick() }.padding(horizontal = 12.dp, vertical = 9.dp)
    )
}

/** Interruptor do Modo Natal (Personalizar). */
@Composable
fun ChristmasToggle(vm: LauncherViewModel) {
    val on by vm.natal.collectAsStateWithLifecycle()
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF3A0A16), Color(0xFF0B2A1E))))
            .clickable { vm.setNatal(!on) }.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("🎄", fontSize = 26.sp)
        Spacer(Modifier.size(10.dp))
        Column(Modifier.weight(1f)) {
            Text("Modo Natal", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text("Neve na home, wallpaper de Natal e imagens festivas", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
        }
        Switch(
            checked = on, onCheckedChange = { vm.setNatal(it) },
            colors = SwitchDefaults.colors(checkedTrackColor = XmasRed, checkedThumbColor = Color.White)
        )
    }
}


/** Destaque na home: a LUMIN Animation de Natal. */
@Composable
fun StoryBanner(vm: LauncherViewModel) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF4A1170), Color(0xFF8C1530), Color(0xFF0B3A28))))
            .border(1.dp, Gold.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
            .springClick { vm.go(Screen.Story) }.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("🎬", fontSize = 34.sp)
        Spacer(Modifier.size(12.dp))
        Column(Modifier.weight(1f)) {
            Text("LUMIN ANIMATION · NATAL", color = Gold, fontSize = 10.sp, fontFamily = Mono, letterSpacing = 2.sp)
            Text("Cria a tua história de Natal", color = Color.White, fontSize = 17.sp, fontFamily = Syne, fontWeight = FontWeight.Bold)
            Text("Ilustrada, contada em voz alta e pronta a animar", color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
        }
        Text("→", color = Gold, fontSize = 22.sp)
    }
}

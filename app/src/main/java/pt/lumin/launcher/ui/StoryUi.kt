package pt.lumin.launcher.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import pt.lumin.launcher.Catalog
import pt.lumin.launcher.ImageGen
import pt.lumin.launcher.LauncherViewModel
import pt.lumin.launcher.Stories
import java.io.File

/** Histórias de Natal ilustradas e narradas — ligadas à LUMIN Animation. */
@Composable
fun StoryScreen(vm: LauncherViewModel) {
    val story by vm.story.collectAsStateWithLifecycle()
    val busy by vm.storyBusy.collectAsStateWithLifecycle()
    val status by vm.storyStatus.collectAsStateWithLifecycle()
    val userName by vm.userName.collectAsStateWithLifecycle()
    var hero by remember { mutableStateOf(userName) }
    var theme by remember { mutableStateOf(Stories.THEMES[0]) }
    var extra by remember { mutableStateOf("") }
    var style by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf(story == null) }

    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF2A0712), Color(0xFF07140F), Color(0xFF05060F))))
    ) {
        TopBar("Histórias de Natal", onBack = { vm.speaker.stop(); vm.back() }) {
            if (!editing) Text("Nova", color = Gold, fontSize = 13.sp,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { vm.speaker.stop(); editing = true }.padding(10.dp))
        }
        val s = story
        if (editing || s == null) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("🎬 LUMIN ANIMATION · NATAL", color = Gold, fontFamily = Mono, fontSize = 11.sp, letterSpacing = 2.sp)
                Text("Cria uma história de Natal mágica, ilustrada e contada em voz alta.", color = Color.White, fontSize = 22.sp,
                    fontFamily = Syne, fontWeight = FontWeight.Bold, lineHeight = 28.sp)
                SearchField(hero, { hero = it }, "Nome do herói (ex.: o teu filho)")
                Text("TEMA", color = TextDim, fontSize = 10.sp, fontFamily = Mono)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(Stories.THEMES) { t -> Chip(t, t == theme) { theme = t } }
                }
                Text("ESTILO", color = TextDim, fontSize = 10.sp, fontFamily = Mono)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(Stories.STYLES.size) { i -> Chip(Stories.STYLES[i].first, i == style) { style = i } }
                }
                SearchField(extra, { extra = it }, "Um detalhe especial (opcional): ex. adora futebol")
                Text(
                    "✨ Criar história", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                        .background(Brush.horizontalGradient(listOf(XmasRed, Color(0xFFB0102E), Gold.copy(alpha = 0.9f))))
                        .clickable(enabled = !busy) { vm.makeStory(hero, theme, extra, style); editing = false }
                        .padding(vertical = 16.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                Text("A história é escrita pelo cérebro LUMIN (se estiver ativo) e ilustrada pela IA na nuvem. Depois podes animá-la na LUMIN Animation.",
                    color = TextDim, fontSize = 12.sp)
                Spacer(Modifier.height(24.dp))
            }
        } else StoryBook(vm, s, busy, status)
    }
}

@Composable
private fun Chip(label: String, on: Boolean, onClick: () -> Unit) {
    Text(
        label, color = if (on) Color.Black else Color.White, fontSize = 13.sp,
        modifier = Modifier.clip(CircleShape).background(if (on) Gold else Surface2).clickable { onClick() }.padding(horizontal = 14.dp, vertical = 8.dp)
    )
}

@Composable
private fun StoryBook(vm: LauncherViewModel, s: pt.lumin.launcher.Story, busy: Boolean, status: String) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState { s.pages.size }
    var auto by remember { mutableStateOf(false) }
    val speaking by vm.speaker.speaking.collectAsStateWithLifecycle()

    // Narração automática: lê a página, passa à seguinte.
    LaunchedEffect(auto, pager.currentPage) {
        if (!auto) return@LaunchedEffect
        vm.speaker.speak(s.pages[pager.currentPage].text)
        delay(600)
        while (vm.speaker.speaking.value) delay(250)
        if (pager.currentPage < s.pages.lastIndex) pager.animateScrollToPage(pager.currentPage + 1) else auto = false
    }

    Column(Modifier.fillMaxSize()) {
        Text(s.title, color = Color.White, fontSize = 22.sp, fontFamily = Syne, fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(horizontal = 18.dp))
        Text(if (busy) status else "${s.style} · ${s.pages.size} páginas", color = if (busy) Gold else TextDim, fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp))
        HorizontalPager(pager, Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 18.dp), pageSpacing = 12.dp) { i ->
            val pg = s.pages[i]
            Column(
                Modifier.fillMaxSize().clip(RoundedCornerShape(26.dp)).background(Surface1)
                    .border(1.dp, Gold.copy(alpha = 0.3f), RoundedCornerShape(26.dp))
            ) {
                Box(Modifier.fillMaxWidth().weight(1.2f).background(Surface2), contentAlignment = Alignment.Center) {
                    if (pg.image != null) {
                        val bmp = remember(pg.image) { pt.lumin.launcher.loadThumb(ctx, pg.image, 1000)?.asImageBitmap() }
                        if (bmp != null) androidx.compose.foundation.Image(bmp, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                    } else if (busy) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = Gold, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                        Text("A ilustrar…", color = TextDim, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                    } else Text("🎄", fontSize = 60.sp)
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(18.dp)) {
                    Text("PÁGINA ${i + 1}", color = Gold, fontSize = 10.sp, fontFamily = Mono, letterSpacing = 2.sp)
                    Spacer(Modifier.height(6.dp))
                    Text(pg.text, color = Color.White, fontSize = 18.sp, lineHeight = 26.sp)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
        ) {
            MiniAction(if (auto || speaking) "⏸ Parar" else "▶ Contar história") {
                if (auto || speaking) { auto = false; vm.speaker.stop() } else auto = true
            }
            MiniAction("⬇ Guardar") {
                val n = s.pages.mapNotNull { it.image }.count { ImageGen.saveToGallery(ctx, File(it)) != null }
                Toast.makeText(ctx, "$n ilustrações guardadas em Imagens/LUMIN", Toast.LENGTH_SHORT).show()
            }
            MiniAction("🎬 Animar") {
                val text = s.title + "\n\n" + s.pages.joinToString("\n\n") { it.text }
                val cm = ctx.getSystemService(android.content.ClipboardManager::class.java)
                cm.setPrimaryClip(android.content.ClipData.newPlainText("História LUMIN", text))
                Toast.makeText(ctx, "História copiada — cola-a na LUMIN Animation ✨", Toast.LENGTH_LONG).show()
                Catalog.byId("animation")?.let { scope.launch { openService(ctx, vm, it) } }
            }
        }
    }
}

package pt.lumin.launcher.ui

import android.app.WallpaperManager
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pt.lumin.launcher.AccentMode
import pt.lumin.launcher.ClockStyle
import pt.lumin.launcher.IconShape
import pt.lumin.launcher.LauncherViewModel
import pt.lumin.launcher.LuminAccessibility
import pt.lumin.launcher.LuminWallpapers
import pt.lumin.launcher.NotificationStore
import pt.lumin.launcher.Roles
import pt.lumin.launcher.Screen
import pt.lumin.launcher.start

// ---------------- Personalizar ----------------

@Composable
fun CustomizeScreen(vm: LauncherViewModel) {
    val ctx = LocalContext.current
    val look by vm.look.collectAsStateWithLifecycle()
    val all by vm.allApps.collectAsStateWithLifecycle()
    val hidden by vm.hidden.collectAsStateWithLifecycle()
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1500); tick++ } }
    val a11y = remember(tick) { LuminAccessibility.isEnabled(ctx) }
    val notif = remember(tick) { NotificationStore.isEnabled(ctx) }

    Column(Modifier.fillMaxSize()) {
        TopBar("Personalizar", onBack = { vm.back() })
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Group("Voz do LUMIN") { VoicePanel(vm) }
            Group("Navegador") {
                var prefer by remember { mutableStateOf(pt.lumin.launcher.BrowserStore.preferLumin(ctx)) }
                NavRow("🌐", "Abrir links no LUMIN Browser", if (prefer) "Ligado — toca para usar o Chrome" else "Desligado — os links abrem no Chrome") {
                    prefer = !prefer; pt.lumin.launcher.BrowserStore.setPreferLumin(ctx, prefer)
                }
                NavRow("⭐", "Tornar o LUMIN Browser predefinido", "Escolhe «LUMIN Browser» em Navegador") {
                    pt.lumin.launcher.start(ctx, android.content.Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
                }
                NavRow("🚀", "Abrir o LUMIN Browser", "Abas, modo privado, sem anúncios") { pt.lumin.launcher.LuminBrowserActivity.open(ctx) }
            }
            Group("Ecrã principal") {
                NavRow("🧩", "Os teus atalhos", "Escolher apps, ordem, ícones e nomes") { vm.go(Screen.EditHome) }
            }
            Group("Época festiva") { ChristmasToggle(vm) }
            Group("Estilo") { StylePicker(vm) }
            val sess by vm.session.collectAsStateWithLifecycle()
            Group("Conta LUMIN") {
                NavRow("👤", if (sess != null) sess!!.email else "Entrar ou criar conta",
                    if (sess != null) "Sessão iniciada · serviços sincronizados" else "Uma só conta para todo o ecossistema LUMIN AI") { vm.go(Screen.Account) }
            }
            Group("Cor") {
                Options(AccentMode.entries, look.accent, { it.label }, dot = { m ->
                    if (m == AccentMode.WALLPAPER) null else Color(m.argb)
                }) { m -> vm.updateLook { it.copy(accent = m) } }
            }
            Group("Relógio") {
                Options(ClockStyle.entries, look.clock, { it.label }) { c -> vm.updateLook { it.copy(clock = c) } }
            }
            Group("Forma dos ícones") {
                Options(IconShape.entries, look.iconShape, { it.label }) { s -> vm.updateLook { it.copy(iconShape = s) } }
            }
            Group("Gaveta de apps") {
                Options(listOf(4, 5), look.columns, { "$it colunas" }) { n -> vm.updateLook { it.copy(columns = n) } }
                Toggle("Mostrar nomes das apps", look.labels) { v -> vm.updateLook { it.copy(labels = v) } }
            }
            Group("Wallpaper") {
                NavRow("🖼️", "Wallpapers LUMIN", "6 wallpapers e um wallpaper animado") { vm.go(Screen.Wallpapers) }
            }
            Group("Gestos") {
                if (pt.lumin.launcher.BuildConfig.A11Y) Toggle("Duplo toque no relógio bloqueia o ecrã", look.doubleTapLock) { v -> vm.updateLook { it.copy(doubleTapLock = v) } }
                if (pt.lumin.launcher.BuildConfig.A11Y && look.doubleTapLock && !a11y) {
                    NavRow("♿", "Ativar «LUMIN» em Acessibilidade", "Usado só para bloquear o ecrã e abrir as notificações. O LUMIN não lê nem envia o conteúdo do ecrã.") {
                        start(ctx, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    }
                }
                Toggle("Deslizar para baixo abre as notificações", look.swipeDownNotifs) { v -> vm.updateLook { it.copy(swipeDownNotifs = v) } }
                Text("Deslizar para cima abre todas as apps · para a direita abre o Feed.", color = TextDim, fontSize = 12.sp)
            }
            Group("Notificações") {
                Toggle("Mostrar notificações no ecrã inicial", look.homeNotifs) { v -> vm.updateLook { it.copy(homeNotifs = v) } }
                if (!notif) NavRow("🔔", "Autorizar o LUMIN a ler notificações", "Para as ver, responder e resumir") { NotificationStore.openSettings(ctx) }
            }
            Group("Apps ocultas (${hidden.size})") {
                if (hidden.isEmpty()) Text("Na gaveta, mantém uma app premida e escolhe «Esconder».", color = TextDim, fontSize = 12.sp)
                all.filter { it.key in hidden }.forEach { a ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Image(a.icon, null, Modifier.size(34.dp))
                        Spacer(Modifier.size(12.dp))
                        Text(a.label, color = Color.White, modifier = Modifier.weight(1f))
                        Text("Mostrar", color = Accent, fontFamily = Mono, fontSize = 12.sp,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { vm.setHidden(a, false) }.padding(8.dp))
                    }
                }
            }
            Group("Permissões e funcionalidades") { PermissionsPanel() }
            Group("Imagens com IA") { ImageEngineCard(vm, compact = false) }
            Group("LUMIN") {
                NavRow("🧠", "Cérebro de IA", "Escolher, trocar ou apagar o modelo") { vm.go(Screen.Chat) }
                NavRow("🎙️", "LUMIN no botão lateral", "Assistente digital → LUMIN") { Roles.assistantSettings(ctx) }
                NavRow("🏠", "Ecrã inicial predefinido", "Escolher LUMIN Launcher") { start(ctx, Intent(Settings.ACTION_HOME_SETTINGS)) }
                NavRow("✨", "Rever introdução", "Voltar a ver as boas-vindas") { vm.back(); vm.restartOnboarding() }
            }
            Text(
                "LUMIN Launcher " + runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrDefault("") +
                    " · LUMIN AI · luminai.pt",
                color = TextDim, fontSize = 11.sp, fontFamily = Mono, modifier = Modifier.padding(bottom = 30.dp)
            )
        }
    }
}

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title.uppercase(), color = Accent, fontSize = 11.sp, fontFamily = Mono, letterSpacing = 2.sp)
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Surface1).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) { content() }
    }
}

@Composable
private fun <T> Options(items: List<T>, selected: T, label: (T) -> String, dot: ((T) -> Color?)? = null, onPick: (T) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(items) { it ->
            FilterChip(
                selected = it == selected,
                onClick = { onPick(it) },
                label = { Text(label(it)) },
                leadingIcon = dot?.invoke(it)?.let { c -> { Box(Modifier.size(12.dp).clip(CircleShape).background(c)) } },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = Accent, selectedLabelColor = Color.Black, labelColor = Color.White
                )
            )
        }
    }
}

@Composable
private fun Toggle(text: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { onChange(!value) }) {
        Text(text, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Switch(
            checked = value, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = Accent)
        )
    }
}

@Composable
private fun NavRow(emoji: String, title: String, sub: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(emoji, fontSize = 20.sp)
        Spacer(Modifier.size(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(sub, color = TextDim, fontSize = 12.sp)
        }
        Text("›", color = TextDim, fontSize = 20.sp)
    }
}

// ---------------- Estilos ----------------

@Composable
fun StylePicker(vm: LauncherViewModel, compact: Boolean = false) {
    val look by vm.look.collectAsStateWithLifecycle()
    var withWp by remember { mutableStateOf(true) }
    val previews = remember {
        pt.lumin.launcher.LuminStyle.entries.associateWith { st ->
            val idx = LuminWallpapers.all.indexOfFirst { it.family == st && !it.festive }
            LuminWallpapers.render(idx, 216, 380).asImageBitmap()
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            pt.lumin.launcher.LuminStyle.entries.forEach { st ->
                val sel = look.style == st
                Column(
                    Modifier.width(118.dp).clip(RoundedCornerShape(18.dp))
                        .border(if (sel) 2.dp else 1.dp, if (sel) Accent else Color.White.copy(alpha = 0.1f), RoundedCornerShape(18.dp))
                        .springClick { vm.setStyle(st, withWp) }
                ) {
                    Box {
                        Image(previews[st]!!, null, Modifier.fillMaxWidth().aspectRatio(216f / 380f), contentScale = ContentScale.Crop)
                        Text(
                            when (st) { pt.lumin.launcher.LuminStyle.GLASS -> "09:41"; pt.lumin.launcher.LuminStyle.BENTO -> "09:41"; else -> "9:41" },
                            color = Color.White, fontFamily = Syne,
                            fontWeight = if (st == pt.lumin.launcher.LuminStyle.CALM) FontWeight.Normal else FontWeight.ExtraBold,
                            fontSize = 22.sp, maxLines = 1, softWrap = false, modifier = Modifier.padding(10.dp)
                        )
                        if (sel) Text("✓", color = Color.Black, fontSize = 14.sp, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
                            .clip(CircleShape).background(Accent).padding(horizontal = 7.dp, vertical = 2.dp))
                    }
                    Column(Modifier.background(Surface1).fillMaxWidth().padding(10.dp)) {
                        Text(st.label, color = Color.White, fontFamily = Syne, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        if (!compact) Text(st.tagline, color = TextDim, fontSize = 11.sp, lineHeight = 14.sp)
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { withWp = !withWp }) {
            androidx.compose.material3.Checkbox(checked = withWp, onCheckedChange = { withWp = it },
                colors = androidx.compose.material3.CheckboxDefaults.colors(checkedColor = Accent, checkmarkColor = Color.Black))
            Text("Aplicar também o wallpaper a condizer", color = Color.White, fontSize = 13.sp)
        }
    }
}

// ---------------- Wallpapers ----------------

@Composable
fun WallpapersScreen(vm: LauncherViewModel) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val look by vm.look.collectAsStateWithLifecycle()
    var chosen by remember { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }
    val previews = remember { LuminWallpapers.all.indices.map { LuminWallpapers.render(it, 270, 585).asImageBitmap() } }
    val natalOn by vm.natal.collectAsStateWithLifecycle()
    val order = remember(look.style, natalOn) {
        LuminWallpapers.all.indices.sortedBy { val w = LuminWallpapers.all[it]; (if (natalOn && w.festive) 0 else 2) + (if (w.family == look.style) 0 else 1) }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar("Wallpapers", onBack = { vm.back() })
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item(span = { GridItemSpan(2) }) {
                FeedCard(onClick = { LuminWallpapers.openLive(ctx) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LuminOrb(40.dp, active = true) { LuminWallpapers.openLive(ctx) }
                        Spacer(Modifier.size(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Wallpaper animado · ${look.style.label}", color = Color.White, fontFamily = Syne, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text("Move-se devagar, reage ao toque e segue o teu estilo.", color = TextDim, fontSize = 13.sp)
                        }
                    }
                }
            }
            items(order.size) { k ->
                val i = order[k]
                val wp = LuminWallpapers.all[i]
                Column(
                    Modifier.clip(RoundedCornerShape(20.dp)).springClick { chosen = i }
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(20.dp))
                ) {
                    Image(previews[i], null, Modifier.fillMaxWidth().aspectRatio(270f / 585f), contentScale = ContentScale.Crop)
                    Column(Modifier.background(Surface1).fillMaxWidth().padding(10.dp)) {
                        Text(wp.name, color = Color.White, fontFamily = Syne, fontWeight = FontWeight.SemiBold)
                        Text(wp.family.label.uppercase(), color = Accent, fontFamily = Mono, fontSize = 10.sp)
                    }
                }
            }
            item(span = { GridItemSpan(2) }) {
                TextButton(onClick = { start(ctx, Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Escolher wallpaper")) }) {
                    Text("Usar uma foto minha…", color = Accent)
                }
            }
        }
    }

    chosen?.let { i ->
        fun applyTo(which: Int) {
            busy = true
            scope.launch {
                val ok = withContext(Dispatchers.Default) { LuminWallpapers.apply(ctx, i, which) }
                busy = false; chosen = null
                Toast.makeText(ctx, if (ok) "Wallpaper aplicado" else "Não foi possível aplicar.", Toast.LENGTH_SHORT).show()
                vm.applyAccent()
            }
        }
        AlertDialog(
            onDismissRequest = { if (!busy) chosen = null },
            title = { Text("Aplicar «${LuminWallpapers.all[i].name}»", fontFamily = Syne, fontWeight = FontWeight.Bold) },
            text = { Text(if (busy) "A aplicar…" else "Onde queres usar este wallpaper?") },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(enabled = !busy, onClick = { applyTo(WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK) }) { Text("Ecrã inicial e bloqueio") }
                    TextButton(enabled = !busy, onClick = { applyTo(WallpaperManager.FLAG_SYSTEM) }) { Text("Só ecrã inicial") }
                    TextButton(enabled = !busy, onClick = { applyTo(WallpaperManager.FLAG_LOCK) }) { Text("Só ecrã de bloqueio") }
                }
            },
            containerColor = Surface1
        )
    }
}

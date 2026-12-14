package pt.lumin.launcher.ui

import pt.lumin.launcher.HomeStore
import pt.lumin.launcher.shortLabel
import pt.lumin.launcher.notifSummary
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import pt.lumin.launcher.Actions
import pt.lumin.launcher.AppRepo
import pt.lumin.launcher.BrainState
import pt.lumin.launcher.Calc
import pt.lumin.launcher.Catalog
import pt.lumin.launcher.ClockStyle
import pt.lumin.launcher.Device
import pt.lumin.launcher.Gestures
import pt.lumin.launcher.LauncherViewModel
import pt.lumin.launcher.LuminAccessibility
import pt.lumin.launcher.NotificationStore
import pt.lumin.launcher.Roles
import pt.lumin.launcher.Screen
import pt.lumin.launcher.SettingsSearch
import pt.lumin.launcher.Weather
import pt.lumin.launcher.hasPerm
import pt.lumin.launcher.norm
import pt.lumin.launcher.start
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val PT = Locale("pt", "PT")

@Composable
fun LuminApp(vm: LauncherViewModel) {
    val screen by vm.screen.collectAsStateWithLifecycle()
    val onboarded by vm.onboarded.collectAsStateWithLifecycle()
    val look by vm.look.collectAsStateWithLifecycle()

    CompositionLocalProvider(LocalLook provides look) {
        if (!onboarded) {
            OnboardingScreen(vm)
            return@CompositionLocalProvider
        }
        BackHandler(enabled = screen != Screen.Home) { vm.back() }

        Box(Modifier.fillMaxSize()) {
            HomeScreen(vm)
            AnimatedContent(
                targetState = screen,
                transitionSpec = { (fadeIn() + slideInVertically { it / 12 }) togetherWith fadeOut() },
                label = "screens"
            ) { s ->
                if (s == Screen.Home) {
                    Box(Modifier.size(0.dp))
                } else {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(Bg)
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                            .systemBarsPadding()
                            .imePadding()
                    ) {
                        when (s) {
                            Screen.Drawer -> DrawerScreen(vm)
                            Screen.Dialer -> DialerScreen(vm)
                            Screen.Contacts -> ContactsScreen(vm)
                            Screen.Messages -> MessagesScreen(vm)
                            is Screen.Thread -> ThreadScreen(vm, s.key)
                            Screen.Chat -> ChatScreen(vm)
                            Screen.Hub -> HubScreen(vm)
                            Screen.Poupar -> PouparScreen(vm)
                            is Screen.Web -> WebScreen(vm, s.url, s.title)
                            Screen.Customize -> CustomizeScreen(vm)
                            Screen.Account -> AccountScreen(vm)
                            Screen.Wallpapers -> WallpapersScreen(vm)
                            Screen.EditHome -> EditHomeScreen(vm)
                            Screen.VoiceCall -> VoiceCallScreen(vm)
                            Screen.Control -> ControlScreen(vm)
                            Screen.Story -> StoryScreen(vm)
                            Screen.Home -> {}
                        }
                    }
                }
            }
        }
    }
}

/** Ecrã inicial com duas páginas: Feed LUMIN (à esquerda) e Início. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(vm: LauncherViewModel) {
    val pager = rememberPagerState(initialPage = 1) { 2 }
    val screen by vm.screen.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    // Botão Início com o launcher aberto volta à página principal.
    LaunchedEffect(screen) { if (screen == Screen.Home && pager.currentPage != 1) pager.animateScrollToPage(1) }
    BackHandler(enabled = screen == Screen.Home && pager.currentPage == 0) { scope.launch { pager.animateScrollToPage(1) } }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0x22000000), Color(0x00000000), Color(0x55000000))))
    ) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), beyondViewportPageCount = 1) { page ->
            if (page == 0) FeedPage(vm) else HomePage(vm)
        }
        val natal by vm.natal.collectAsStateWithLifecycle()
        if (natal) SnowFall()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomePage(vm: LauncherViewModel) {
    val ctx = LocalContext.current
    val apps by vm.apps.collectAsStateWithLifecycle()
    val brain by vm.brain.state.collectAsStateWithLifecycle()
    val weather by vm.weather.collectAsStateWithLifecycle()
    val userName by vm.userName.collectAsStateWithLifecycle()
    val favs by vm.favs.collectAsStateWithLifecycle()
    val contacts by vm.contacts.collectAsStateWithLifecycle()
    val notifs by NotificationStore.items.collectAsStateWithLifecycle()
    val look = LocalLook.current
    val notifOn = remember(notifs) { NotificationStore.isEnabled(ctx) }
    var query by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var drag by remember { mutableFloatStateOf(0f) }
    val now by produceState(System.currentTimeMillis()) { while (true) { value = System.currentTimeMillis(); delay(1000) } }
    val homeKeys by vm.homeItems.collectAsStateWithLifecycle()
    val homeRev by vm.homeRev.collectAsStateWithLifecycle()
    val luminApps = remember(apps, homeKeys, homeRev) { HomeStore.resolve(ctx, homeKeys, apps) }
    val listen = rememberVoiceInput { t -> vm.openChat(t, viaVoice = true) }

    LaunchedEffect(query.isNotBlank()) {
        if (query.isNotBlank() && contacts.isEmpty() && hasPerm(ctx, android.Manifest.permission.READ_CONTACTS)) vm.loadContacts()
    }

    val gestures = Modifier
        .pointerInput(look.doubleTapLock) {
            detectTapGestures(
                onDoubleTap = {
                    if (look.doubleTapLock && !Gestures.lock(ctx)) {
                        Toast.makeText(ctx, "Ativa «LUMIN» em Acessibilidade para bloquear com duplo toque.", Toast.LENGTH_LONG).show()
                    }
                },
                onLongPress = { menu = true }
            )
        }
        .pointerInput(look.swipeDownNotifs) {
            detectVerticalDragGestures(
                onDragStart = { drag = 0f },
                onDragEnd = {
                    if (drag < -140f) vm.go(Screen.Drawer)
                    else if (drag > 140f && look.swipeDownNotifs) Gestures.notifications(ctx)
                    drag = 0f
                }
            ) { _, d -> drag += d }
        }

    val hour = java.util.Calendar.getInstance().apply { timeInMillis = now }.get(java.util.Calendar.HOUR_OF_DAY)
    val first = userName.split(" ").first()
    val ui = HomeUi(
        time = SimpleDateFormat("HH:mm", PT).format(Date(now)),
        date = SimpleDateFormat("EEEE · d MMM", PT).format(Date(now)).uppercase(PT),
        dateShort = SimpleDateFormat("EEE d MMM", PT).format(Date(now)).uppercase(PT).replace(".", ""),
        hello = (if (hour < 6) "Boa noite" else if (hour < 13) "Bom dia" else if (hour < 20) "Boa tarde" else "Boa noite") + (if (first.isNotBlank()) ", $first" else ""),
        weather = weather,
        battery = remember(now / 60_000) { Device.battery(ctx) },
        notifs = notifs,
        notifOn = notifOn,
        luminApps = luminApps,
        summary = when {
            notifOn && notifs.isNotEmpty() -> notifSummary(notifs)
            brain !is BrainState.Ready -> "Ativa o meu cérebro e fala comigo"
            else -> "Pergunta-me qualquer coisa"
        },
        onAsk = { vm.openChat() },
        onVoice = { listen() },
        onWeather = { vm.openChat("Como está o tempo hoje?") },
        onNotifs = { if (notifOn) vm.openChat("O que perdi?") else NotificationStore.openSettings(ctx) },
        onDay = { vm.openChat("Resume o meu dia") },
        onPoupar = { vm.go(Screen.Poupar) },
        onHub = { vm.go(Screen.Hub) },
        onDrawer = { vm.go(Screen.Drawer) },
        onDialer = { vm.go(Screen.Dialer) },
        onMessages = { vm.go(Screen.Messages) },
        onService = { id ->
            when (id) {
                "luminai" -> vm.openChat()
                "kids" -> vm.go(Screen.Story)
                else -> Catalog.byId(id)?.let { openService(ctx, vm, it) }
            }
        },
        onProfile = { vm.go(Screen.Account) },
        onApp = { a ->
            if (a.pkg.startsWith("svc:")) Catalog.byId(a.pkg.removePrefix("svc:"))?.let { openService(ctx, vm, it) }
            else AppRepo.launch(ctx, a)
        },
    )
    val search: @Composable () -> Unit = {
        StyledSearch(look.style, query, { query = it }, {
            if (it.isNotBlank()) {
                val m = apps.filter { a -> norm(a.label) == norm(it) }
                if (m.size == 1) AppRepo.launch(ctx, m[0]) else vm.openChat(it)
                query = ""
            }
        }, { listen() })
    }
    val natalOn by vm.natal.collectAsStateWithLifecycle()
    val extras: @Composable () -> Unit = {
        if (natalOn) AlegriaBanner(vm)
        if (natalOn) StoryBanner(vm)
        if (brain !is BrainState.Ready && brain !is BrainState.Downloading) {
            BrainCard(brain) { spec -> vm.brain.startDownload(spec ?: vm.brain.model.value) }
        }
        if (look.homeNotifs && notifOn && notifs.isNotEmpty() && look.style != pt.lumin.launcher.LuminStyle.BENTO) NotifCard(notifs.take(3), compact = true)
        if (favs.isNotEmpty()) {
            Column {
                SectionLabel("FAVORITOS")
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    favs.take(5).forEach { c ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { Actions.call(ctx, c.number) }.padding(4.dp)
                        ) {
                            Avatar(c.name, 46.dp)
                            Text(c.name.split(" ").first(), color = Color.White, fontSize = 11.sp, maxLines = 1)
                        }
                    }
                }
            }
        }
        WidgetArea(vm)
    }

    Box(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(horizontal = 20.dp)) {
        Column(Modifier.fillMaxSize()) {
            when (look.style) {
                pt.lumin.launcher.LuminStyle.GLASS -> {
                    GlassHome(ui, gestures, search) {}
                    Column(
                        Modifier.weight(1f).fillMaxWidth().fadeEdges().verticalScroll(rememberScrollState()).padding(top = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (query.isNotBlank()) UniversalResults(vm, query) { query = "" } else { GlassTiles(ui); extras() }
                    }
                    GlassApps(ui)
                    GlassDock(ui, gestures.padding(top = 16.dp, bottom = 8.dp), brain is BrainState.Downloading)
                }
                pt.lumin.launcher.LuminStyle.BENTO -> {
                    Spacer(Modifier.height(12.dp))
                    BentoClock(ui, gestures)
                    Column(
                        Modifier.weight(1f).fillMaxWidth().fadeEdges().verticalScroll(rememberScrollState()).padding(top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (query.isNotBlank()) { search(); UniversalResults(vm, query) { query = "" } } else { BentoTiles(ui, search); extras() }
                    }
                    BentoApps(ui)
                    BentoDock(ui, gestures.padding(top = 14.dp, bottom = 8.dp))
                }
                pt.lumin.launcher.LuminStyle.OURO -> {
                    var goldSearch by remember { mutableStateOf(false) }
                    GoldHeader(ui, gestures, onSearch = { goldSearch = !goldSearch }, onSettings = { vm.go(Screen.Customize) })
                    Column(
                        Modifier.weight(1f).fillMaxWidth().fadeEdges().verticalScroll(rememberScrollState()).padding(top = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (goldSearch || query.isNotBlank()) search()
                        if (query.isNotBlank()) UniversalResults(vm, query) { query = "" } else { GoldHero(ui); GoldQuick(ui); GoldGrid(ui); extras() }
                    }
                    GoldNav(ui, gestures.padding(top = 10.dp, bottom = 8.dp))
                }
                pt.lumin.launcher.LuminStyle.NEON -> {
                    NeonHeader(ui, gestures)
                    Column(
                        Modifier.weight(1f).fillMaxWidth().fadeEdges().verticalScroll(rememberScrollState()).padding(top = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (query.isNotBlank()) { search(); UniversalResults(vm, query) { query = "" } } else { NeonTiles(ui, search); extras() }
                    }
                    NeonApps(ui)
                    NeonDock(ui, gestures.padding(top = 14.dp, bottom = 8.dp))
                }
                pt.lumin.launcher.LuminStyle.TERMINAL -> {
                    TermHeader(ui, gestures)
                    Column(
                        Modifier.weight(1f).fillMaxWidth().fadeEdges().verticalScroll(rememberScrollState()).padding(top = 18.dp),
                    ) {
                        if (query.isNotBlank()) UniversalResults(vm, query) { query = "" } else {
                            TermList(ui)
                            Spacer(Modifier.height(16.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { extras() }
                        }
                    }
                    TermBottom(ui, search, gestures.padding(top = 12.dp, bottom = 8.dp))
                }
                pt.lumin.launcher.LuminStyle.CALM -> {
                    CalmHeader(ui, gestures)
                    Column(
                        Modifier.weight(1f).fillMaxWidth().fadeEdges().verticalScroll(rememberScrollState()).padding(top = 26.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        if (query.isNotBlank()) UniversalResults(vm, query) { query = "" } else {
                            CalmList(ui)
                            Spacer(Modifier.height(16.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { extras() }
                        }
                    }
                    CalmBottom(ui, search, gestures.padding(top = 12.dp, bottom = 8.dp))
                }
            }
        }

        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text("🎮  LUMIN Control") }, onClick = { menu = false; vm.go(Screen.Control) })
            DropdownMenuItem(text = { Text("📞  Chamada com o LUMIN") }, onClick = { menu = false; vm.go(Screen.VoiceCall) })
            DropdownMenuItem(text = { Text("🧩  Editar ecrã principal") }, onClick = { menu = false; vm.go(Screen.EditHome) })
            DropdownMenuItem(text = { Text("✨  Mudar estilo") }, onClick = { menu = false; vm.go(Screen.Customize) })
            DropdownMenuItem(text = { Text("👤  Conta LUMIN") }, onClick = { menu = false; vm.go(Screen.Account) })
            DropdownMenuItem(text = { Text("🖼️  Wallpapers") }, onClick = { menu = false; vm.go(Screen.Wallpapers) })
            DropdownMenuItem(text = { Text("🧩  Adicionar widget") }, onClick = { menu = false; vm.requestWidgetPicker.value = true })
            DropdownMenuItem(text = { Text("🏠  Usar como ecrã inicial") }, onClick = { menu = false; start(ctx, Intent(Settings.ACTION_HOME_SETTINGS)) })
            DropdownMenuItem(text = { Text("🎙️  LUMIN no botão lateral") }, onClick = { menu = false; Roles.assistantSettings(ctx) })
            DropdownMenuItem(text = { Text("⚙️  Definições do telemóvel") }, onClick = { menu = false; start(ctx, Intent(Settings.ACTION_SETTINGS)) })
        }
    }
}

/** Resultados da pesquisa: apps, contactos, calculadora, definições, web e LUMIN. */
@Composable
private fun UniversalResults(vm: LauncherViewModel, query: String, clear: () -> Unit) {
    val ctx = LocalContext.current
    val apps by vm.apps.collectAsStateWithLifecycle()
    val contacts by vm.contacts.collectAsStateWithLifecycle()
    val q = norm(query)
    val appHits = remember(apps, q) { apps.filter { norm(it.label).contains(q) }.sortedBy { !norm(it.label).startsWith(q) }.take(8) }
    val contactHits = remember(contacts, q) { if (q.length < 2) emptyList() else contacts.filter { norm(it.name).contains(q) }.take(4) }
    val calc = remember(query) { Calc.tryEval(query) }
    val settings = remember(q) { SettingsSearch.match(query) }

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Surface1.copy(alpha = 0.96f)).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        calc?.let { r ->
            ResultRow("🧮", "= $r", "Toca para copiar") {
                val cm = ctx.getSystemService(android.content.ClipboardManager::class.java)
                cm?.setPrimaryClip(android.content.ClipData.newPlainText("LUMIN", r))
                Toast.makeText(ctx, "Copiado: $r", Toast.LENGTH_SHORT).show()
            }
        }
        ResultRow("✨", "Perguntar ao LUMIN", "«$query»") { vm.openChat(query); clear() }
        if (appHits.isNotEmpty()) {
            appHits.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth()) { row.forEach { a -> AppIcon(a, 46.dp) { AppRepo.launch(ctx, a); clear() } } }
            }
        }
        contactHits.forEach { c ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { Actions.call(ctx, c.number); clear() }.padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Avatar(c.name, 34.dp)
                Spacer(Modifier.size(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(c.name, color = Color.White, fontSize = 14.sp)
                    Text(c.number, color = TextDim, fontSize = 12.sp)
                }
                Text("✉️", modifier = Modifier.clip(CircleShape).clickable { Actions.sms(ctx, c.number); clear() }.padding(8.dp))
                Icon(Icons.Filled.Call, null, tint = Accent)
            }
        }
        settings.forEach { s -> ResultRow(s.emoji, s.label, "Definições") { SettingsSearch.open(ctx, s); clear() } }
        ResultRow("🌐", "Pesquisar na web", "«$query»") {
            openWeb(ctx, vm, SettingsSearch.webSearch(ctx, query), query); clear()
        }
    }
}

@Composable
private fun ResultRow(emoji: String, title: String, sub: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(emoji, fontSize = 20.sp)
        Spacer(Modifier.size(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, color = TextDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun SectionLabel(text: String) {
    Text(text, color = Accent, fontSize = 11.sp, letterSpacing = 2.sp, fontFamily = Mono, modifier = Modifier.padding(bottom = 6.dp))
}

@Composable
private fun TodayRow(weather: Weather?, notifCount: Int, onWeather: () -> Unit, onNotifs: () -> Unit, onDay: () -> Unit) {
    val ctx = LocalContext.current
    val battery = remember(weather, notifCount) { Device.battery(ctx) }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        weather?.let { w -> item { Chip("${w.emoji} ${w.temp}° ${w.city}", onWeather) } }
        if (battery.first >= 0) item { Chip((if (battery.second) "⚡ " else "🔋 ") + "${battery.first}%", onDay) }
        if (notifCount >= 0) item { Chip("🔔 $notifCount", onNotifs) }
        item { Chip("✨ Resumo do dia", onDay) }
    }
}

@Composable
fun Chip(text: String, onClick: () -> Unit) {
    Text(
        text, color = Color.White, fontSize = 13.sp, fontFamily = Mono,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Surface1.copy(alpha = 0.8f))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    )
}

@Composable
private fun DockButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(Surface2), contentAlignment = Alignment.Center) {
            Icon(icon, label, tint = Accent, modifier = Modifier.size(22.dp))
        }
        if (LocalLook.current.labels) Text(label, color = Color.White, fontSize = 10.sp, modifier = Modifier.padding(top = 3.dp))
    }
}

@Suppress("unused")
private fun accessibilityOn(ctx: android.content.Context) = LuminAccessibility.isEnabled(ctx)

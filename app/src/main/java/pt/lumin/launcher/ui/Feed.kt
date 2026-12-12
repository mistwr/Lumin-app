package pt.lumin.launcher.ui

import pt.lumin.launcher.shortLabel
import pt.lumin.launcher.notifSummary
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pt.lumin.launcher.Catalog
import pt.lumin.launcher.LauncherViewModel
import pt.lumin.launcher.Notif
import pt.lumin.launcher.NotifActions
import pt.lumin.launcher.NotificationStore
import pt.lumin.launcher.Screen
import pt.lumin.launcher.Smart
import pt.lumin.launcher.Widgets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ---------------- Feed LUMIN (página à esquerda) ----------------

@Composable
fun FeedPage(vm: LauncherViewModel) {
    val ctx = LocalContext.current
    val weather by vm.weather.collectAsStateWithLifecycle()
    val news by vm.news.collectAsStateWithLifecycle()
    val notifs by NotificationStore.items.collectAsStateWithLifecycle()
    val notifOn = remember(notifs) { NotificationStore.isEnabled(ctx) }
    val summary = remember(weather, notifs.size) { Smart.daySummary(ctx, weather) }
    LaunchedEffect(Unit) { vm.refreshNews() }
    val natal by vm.natal.collectAsStateWithLifecycle()

    LazyColumn(
        Modifier.fillMaxSize().systemBarsPadding(),
        contentPadding = PaddingValues(18.dp, 16.dp, 18.dp, 40.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("FEED", color = Accent, fontSize = 12.sp, fontFamily = Mono, letterSpacing = 3.sp)
            Text("O teu dia", color = Color.White, fontSize = 34.sp, fontFamily = Syne, fontWeight = FontWeight.ExtraBold)
        }
        if (natal) item { ChristmasCard(vm) }
        item {
            FeedCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LuminOrb(30.dp) { vm.openChat("Resume o meu dia") }
                    Spacer(Modifier.size(8.dp))
                    Text("Resumo do LUMIN", color = Color.White, fontFamily = Syne, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    Text("🔊", fontSize = 18.sp, modifier = Modifier.clip(CircleShape).clickable { vm.speaker.speak(summary) }.padding(8.dp))
                }
                Spacer(Modifier.height(6.dp))
                Text(summary, color = Color.White.copy(alpha = 0.88f), fontSize = 14.sp, lineHeight = 20.sp)
            }
        }
        weather?.let { w ->
            item {
                FeedCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(w.emoji, fontSize = 44.sp)
                        Spacer(Modifier.size(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("${w.temp}°", color = Color.White, fontSize = 40.sp, fontFamily = Syne, fontWeight = FontWeight.ExtraBold)
                            Text("${w.city} · ${w.label}", color = TextDim, fontSize = 13.sp)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("↑ ${w.max}°", color = Color.White, fontFamily = Mono, fontSize = 14.sp)
                            Text("↓ ${w.min}°", color = TextDim, fontFamily = Mono, fontSize = 14.sp)
                        }
                    }
                }
            }
        }
        item {
            if (notifOn) {
                if (notifs.isNotEmpty()) NotifCard(notifs.take(6), compact = false)
            } else {
                FeedCard(onClick = { NotificationStore.openSettings(ctx) }) {
                    Text("🔔 Ver notificações aqui", color = Color.White, fontFamily = Syne, fontWeight = FontWeight.Bold)
                    Text("Toca para autorizar o LUMIN a mostrar e responder às tuas notificações.", color = TextDim, fontSize = 13.sp)
                }
            }
        }
        item {
            SectionLabel("SERVIÇOS LUMIN")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("poupar", "luminai", "emergency", "tv").filter { pt.lumin.launcher.BuildConfig.HEALTH || it != "emergency" }.mapNotNull { Catalog.byId(it) }.forEach { s ->
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Surface1)
                            .clickable { openService(ctx, vm, s) }.padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(s.emoji, fontSize = 24.sp)
                        Text(shortLabel(s.name).take(12), color = Color.White, fontSize = 11.sp, maxLines = 1)
                    }
                }
            }
        }
        if (news.isNotEmpty()) {
            item { SectionLabel("NOTÍCIAS DE PORTUGAL") }
            items(news) { n ->
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Surface1)
                        .clickable { openWeb(ctx, vm, n.link, n.source) }.padding(14.dp)
                ) {
                    Text(n.source.uppercase(Locale("pt", "PT")), color = Accent, fontSize = 10.sp, fontFamily = Mono, letterSpacing = 1.sp)
                    Text(n.title, color = Color.White, fontSize = 15.sp, lineHeight = 20.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        item {
            Text("Arrasta para a esquerda para voltar ao início →", color = TextDim.copy(alpha = 0.6f), fontSize = 11.sp, fontFamily = Mono)
        }
    }
}

@Composable
fun FeedCard(onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Surface1.copy(alpha = 0.94f))
            .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(22.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(16.dp)
    ) { content() }
}

// ---------------- Notificações com resposta rápida ----------------

@Composable
fun NotifCard(list: List<Notif>, compact: Boolean) {
    val ctx = LocalContext.current
    var replying by remember { mutableStateOf<String?>(null) }
    var text by remember { mutableStateOf("") }
    FeedCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🔔 Notificações", color = Color.White, fontFamily = Syne, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
            Text("${NotificationStore.items.value.size}", color = Accent, fontFamily = Mono, fontSize = 13.sp)
        }
        list.forEach { n ->
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { NotifActions.open(ctx, n) }, verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(
                        n.app + " · " + SimpleDateFormat("HH:mm", Locale("pt", "PT")).format(Date(n.time)),
                        color = Accent, fontSize = 10.sp, fontFamily = Mono
                    )
                    if (n.title.isNotBlank()) Text(n.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (n.text.isNotBlank()) Text(n.text, color = TextDim, fontSize = 13.sp, maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis)
                }
                if (n.reply != null) Text("↩", color = Accent, fontSize = 18.sp, modifier = Modifier.clip(CircleShape).clickable { replying = n.key; text = "" }.padding(horizontal = 8.dp, vertical = 2.dp))
                Text("✕", color = TextDim, fontSize = 15.sp, modifier = Modifier.clip(CircleShape).clickable { NotifActions.dismiss(n) }.padding(horizontal = 8.dp, vertical = 2.dp))
            }
            if (replying == n.key) {
                Spacer(Modifier.height(6.dp))
                SearchField(
                    text, { text = it }, "Responder a ${n.title.ifBlank { n.app }}…",
                    imeAction = androidx.compose.ui.text.input.ImeAction.Send,
                    onSubmit = {
                        if (it.isNotBlank()) {
                            val ok = NotifActions.reply(ctx, n, it)
                            Toast.makeText(ctx, if (ok) "Resposta enviada ✓" else "Não foi possível responder daqui.", Toast.LENGTH_SHORT).show()
                            replying = null
                        }
                    }
                )
            }
        }
    }
}

// ---------------- Widgets do Android ----------------

@Composable
fun WidgetArea(vm: LauncherViewModel) {
    val ctx = LocalContext.current
    val activity = ctx as? Activity
    val ids by vm.widgetIds.collectAsStateWithLifecycle()
    val askPicker by vm.requestWidgetPicker.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf(false) }
    var pendingId by remember { mutableIntStateOf(-1) }
    val density = LocalDensity.current

    val configure = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (pendingId != -1) {
            if (r.resultCode == Activity.RESULT_OK) vm.addWidget(pendingId) else Widgets.remove(ctx, pendingId)
            pendingId = -1
        }
    }

    fun finish(id: Int) {
        val info = Widgets.manager(ctx).getAppWidgetInfo(id)
        if (info?.configure != null) {
            pendingId = id
            val ok = runCatching {
                configure.launch(Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).setComponent(info.configure)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
            }.isSuccess
            if (!ok) { pendingId = -1; vm.addWidget(id) }
        } else vm.addWidget(id)
    }

    val bind = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val id = pendingId
        if (id != -1) {
            if (r.resultCode == Activity.RESULT_OK) { pendingId = -1; finish(id) }
            else { Widgets.remove(ctx, id); pendingId = -1 }
        }
    }

    fun pick(p: AppWidgetProviderInfo) {
        val id = Widgets.host(ctx).allocateAppWidgetId()
        if (Widgets.manager(ctx).bindAppWidgetIdIfAllowed(id, p.provider)) finish(id)
        else {
            pendingId = id
            bind.launch(
                Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, p.provider)
            )
        }
    }

    if (ids.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionLabel("WIDGETS")
                Spacer(Modifier.weight(1f))
                Text(if (editing) "Concluir" else "Editar", color = Accent, fontSize = 12.sp, fontFamily = Mono,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { editing = !editing }.padding(6.dp))
                Text("+", color = Accent, fontSize = 18.sp, modifier = Modifier.clip(CircleShape).clickable { vm.requestWidgetPicker.value = true }.padding(horizontal = 10.dp))
            }
            ids.forEach { id ->
                val info = remember(id) { Widgets.manager(ctx).getAppWidgetInfo(id) }
                if (info == null) return@forEach
                val minH = with(density) { info.minHeight.toDp() }.coerceAtLeast(90.dp)
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))) {
                    AndroidView(
                        factory = { c -> Widgets.host(c).createView(c.applicationContext, id, info).apply { setAppWidget(id, info) } },
                        modifier = Modifier.fillMaxWidth().heightIn(min = minH)
                    )
                    if (editing) {
                        Text("✕", color = Color.White, fontSize = 16.sp,
                            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).clip(CircleShape)
                                .background(Color(0xCCFF5A5A)).clickable { vm.removeWidget(id) }.padding(horizontal = 10.dp, vertical = 4.dp))
                    }
                }
            }
        }
    }

    if (askPicker && activity != null) {
        val providers = remember { Widgets.providers(ctx) }
        AlertDialog(
            onDismissRequest = { vm.requestWidgetPicker.value = false },
            title = { Text("Adicionar widget", fontFamily = Syne, fontWeight = FontWeight.Bold) },
            text = {
                LazyColumn(Modifier.heightIn(max = 460.dp)) {
                    items(providers) { p ->
                        val label = remember(p) { p.loadLabel(ctx.packageManager) }
                        val app = remember(p) {
                            runCatching { ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(p.provider.packageName, 0)).toString() }.getOrDefault("")
                        }
                        val icon = remember(p) { runCatching { p.loadIcon(ctx, 0)?.toBitmap(64, 64)?.asImageBitmap() }.getOrNull() }
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                                vm.requestWidgetPicker.value = false
                                pick(p)
                            }.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (icon != null) Image(icon, null, Modifier.size(32.dp)) else Text("🧩", fontSize = 22.sp)
                            Spacer(Modifier.size(12.dp))
                            Column {
                                Text(label, color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(app, color = TextDim, fontSize = 11.sp, maxLines = 1)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { vm.requestWidgetPicker.value = false }) { Text("Fechar") } },
            containerColor = Surface1
        )
    }
}

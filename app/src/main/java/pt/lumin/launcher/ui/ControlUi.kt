package pt.lumin.launcher.ui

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pt.lumin.launcher.IrBrand
import pt.lumin.launcher.IrRemote
import pt.lumin.launcher.LauncherViewModel
import pt.lumin.launcher.LuminAccount
import pt.lumin.launcher.LuminDevice
import pt.lumin.launcher.RKey
import pt.lumin.launcher.RemoteDevices
import pt.lumin.launcher.Screen
import pt.lumin.launcher.TvKind

private enum class Tab(val label: String) { REDE("📺 TV e rede"), LUMIN("📱 Os teus LUMIN"), IR("🔴 Infravermelhos") }

@Composable
fun ControlScreen(vm: LauncherViewModel) {
    val ctx = LocalContext.current
    val hasIr = remember { IrRemote.available(ctx) }
    var tab by remember { mutableStateOf(Tab.REDE) }
    Column(Modifier.fillMaxSize()) {
        TopBar("LUMIN Control", onBack = { vm.back() }) {
            Text("EXCLUSIVO", color = Gold, fontSize = 9.sp, fontFamily = Mono, modifier = Modifier.padding(end = 10.dp))
        }
        Text("O teu comando universal: TVs, boxes e os teus outros telemóveis.", color = TextDim, fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 18.dp))
        Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Tab.entries.filter { it != Tab.IR || hasIr }.forEach { t ->
                FilterChip(
                    selected = tab == t, onClick = { tab = t }, label = { Text(t.label, fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Accent, selectedLabelColor = Color.Black, labelColor = Color.White)
                )
            }
        }
        when (tab) {
            Tab.REDE -> NetTab(vm)
            Tab.LUMIN -> LuminTab(vm)
            Tab.IR -> IrTab()
        }
    }
}

// ---------------- TV e rede ----------------

@Composable
private fun NetTab(vm: LauncherViewModel) {
    val devices by vm.netDevices.collectAsStateWithLifecycle()
    val scanning by vm.scanning.collectAsStateWithLifecycle()
    val tv by vm.tv.collectAsStateWithLifecycle()
    val state by vm.tvState.collectAsStateWithLifecycle()
    var typing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (devices.isEmpty()) vm.scanNetwork() }

    val current = tv
    if (current != null) {
        Column(Modifier.fillMaxSize().padding(horizontal = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(current.dev.name, color = Color.White, fontSize = 18.sp, fontFamily = Syne, fontWeight = FontWeight.Bold)
                    Text("${current.dev.kind.label} · ${current.dev.ip} · $state", color = TextDim, fontSize = 12.sp)
                }
                MiniAction("Trocar") { current.close(); vm.tv.value = null }
            }
            Spacer(Modifier.height(12.dp))
            RemotePad(onKey = { vm.pressTv(it) }, onType = if (current.dev.kind in setOf(TvKind.SAMSUNG, TvKind.LG, TvKind.ROKU)) ({ typing = true }) else null)
        }
        if (typing) TypeDialog(onSend = { t -> current.type(t) }) { typing = false }
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (scanning) "A procurar na tua rede Wi-Fi…" else "${devices.size} dispositivo(s) encontrados", color = TextDim, fontSize = 13.sp, modifier = Modifier.weight(1f))
                if (scanning) CircularProgressIndicator(Modifier.size(18.dp), color = Accent, strokeWidth = 2.dp)
                else MiniAction("🔄 Procurar") { vm.scanNetwork() }
            }
        }
        items(devices, key = { it.key }) { d ->
            val supported = d.kind in setOf(TvKind.SAMSUNG, TvKind.LG, TvKind.ROKU)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Surface1)
                    .border(1.dp, if (supported) Accent.copy(alpha = 0.4f) else Color.Transparent, RoundedCornerShape(18.dp))
                    .clickable { vm.connectTv(d) }.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(if (d.kind == TvKind.OTHER) "📡" else "📺", fontSize = 26.sp)
                Spacer(Modifier.size(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(d.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text("${d.kind.label}${if (d.maker.isNotBlank()) " · " + d.maker else ""} · ${d.ip}", color = TextDim, fontSize = 11.sp)
                }
                Text(if (supported) "Controlar" else "Ver", color = if (supported) Accent else TextDim, fontSize = 12.sp, fontFamily = Mono)
            }
        }
        if (!scanning && devices.isEmpty()) item {
            Text(
                "Não encontrei nada. Confirma que o telemóvel e a TV estão no mesmo Wi-Fi e que a TV está ligada. " +
                    "Funciona com TVs Samsung (2016+), LG webOS e Roku.",
                color = TextDim, fontSize = 13.sp
            )
        }
        item {
            Text("Dica: depois de ligares uma TV, podes dizer ao LUMIN «aumenta o volume da TV» ou «põe a Netflix na TV».",
                color = Gold.copy(alpha = 0.8f), fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
        }
    }
}

@Composable
fun RemotePad(onKey: (RKey) -> Unit, onType: (() -> Unit)? = null) {
    @Composable
    fun K(k: RKey, size: Dp = 62.dp, bg: Color = Surface2, label: String = k.label) {
        Box(
            Modifier.size(size).clip(CircleShape).background(bg).border(1.dp, Color.White.copy(alpha = 0.08f), CircleShape)
                .springClick { onKey(k) },
            contentAlignment = Alignment.Center
        ) { Text(label, color = Color.White, fontSize = if (label.length > 3) 11.sp else 17.sp, textAlign = TextAlign.Center) }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            K(RKey.POWER, bg = Color(0xFFE0304E))
            K(RKey.HOME); K(RKey.BACK); K(RKey.MUTE)
        }
        // D-pad
        Box(
            Modifier.size(214.dp).clip(CircleShape)
                .background(Brush.radialGradient(listOf(Surface2, Surface1))).border(1.dp, Color.White.copy(alpha = 0.08f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.align(Alignment.TopCenter).padding(top = 8.dp)) { K(RKey.UP, 56.dp, Color.Transparent) }
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp)) { K(RKey.DOWN, 56.dp, Color.Transparent) }
            Box(Modifier.align(Alignment.CenterStart).padding(start = 8.dp)) { K(RKey.LEFT, 56.dp, Color.Transparent) }
            Box(Modifier.align(Alignment.CenterEnd).padding(end = 8.dp)) { K(RKey.RIGHT, 56.dp, Color.Transparent) }
            K(RKey.OK, 82.dp, Accent.copy(alpha = 0.35f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(30.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { K(RKey.VOL_UP); K(RKey.VOL_DOWN) }
            K(RKey.PLAY, 68.dp)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { K(RKey.CH_UP); K(RKey.CH_DOWN) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Netflix", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xFFB20710)).springClick { onKey(RKey.NETFLIX) }.padding(horizontal = 16.dp, vertical = 9.dp))
            Text("YouTube", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xFFCC0000)).springClick { onKey(RKey.YOUTUBE) }.padding(horizontal = 16.dp, vertical = 9.dp))
            if (onType != null) Text("⌨️ Escrever", color = Color.White, fontSize = 13.sp,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Surface2).springClick { onType() }.padding(horizontal = 16.dp, vertical = 9.dp))
        }
    }
}

@Composable
private fun TypeDialog(onSend: (String) -> Unit, onDone: () -> Unit) {
    var t by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDone, containerColor = Surface1,
        title = { Text("Escrever na TV", color = Color.White) },
        text = {
            OutlinedTextField(t, { t = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = Accent))
        },
        confirmButton = { TextButton(onClick = { if (t.isNotBlank()) onSend(t); onDone() }) { Text("Enviar", color = Accent) } },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancelar", color = TextDim) } }
    )
}

// ---------------- Os teus LUMIN ----------------

@Composable
private fun LuminTab(vm: LauncherViewModel) {
    val ctx = LocalContext.current
    val session by vm.session.collectAsStateWithLifecycle()
    val devices by vm.myDevices.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf<LuminDevice?>(null) }
    var feedback by remember { mutableStateOf("") }
    var sayDialog by remember { mutableStateOf<String?>(null) }
    val me = remember { RemoteDevices.myId(ctx) }
    LaunchedEffect(session) { if (session != null) vm.refreshMyDevices() }

    if (session == null) {
        Column(Modifier.padding(18.dp)) {
            Text("Entra na tua Conta LUMIN em todos os telemóveis e passam a aparecer aqui. Depois podes, de qualquer um:", color = Color.White, fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))
            listOf("🔔 Fazer tocar (para encontrar o telemóvel)", "📍 Ver onde está", "🗣️ Pôr o LUMIN a falar lá", "🔦 Ligar a lanterna", "🔋 Ver a bateria", "🔗 Abrir um link")
                .forEach { Text(it, color = TextDim, fontSize = 13.sp, modifier = Modifier.padding(vertical = 2.dp)) }
            Spacer(Modifier.height(14.dp))
            MiniAction("👤 Entrar na Conta LUMIN") { vm.go(Screen.Account) }
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${devices.size} telemóvel(eis) na tua conta", color = TextDim, fontSize = 13.sp, modifier = Modifier.weight(1f))
                MiniAction("🔄") { vm.refreshMyDevices() }
            }
        }
        items(devices, key = { it.id }) { d ->
            val isMe = d.id == me
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Surface1)
                    .border(1.dp, if (selected?.id == d.id) Accent else Color.Transparent, RoundedCornerShape(18.dp))
                    .clickable(enabled = !isMe) { selected = d; feedback = "" }.padding(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("📱", fontSize = 24.sp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(d.name + if (isMe) " (este)" else "", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(listOfNotNull(d.battery?.let { "🔋 $it%" + if (d.charging) "⚡" else "" }, "visto ${d.lastSeen.take(16).replace('T', ' ')}").joinToString(" · "),
                            color = TextDim, fontSize = 11.sp)
                    }
                }
                if (selected?.id == d.id) {
                    Spacer(Modifier.height(10.dp))
                    val send = { cmd: String, arg: String? -> vm.sendToDevice(d.id, cmd, arg) { feedback = it } }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MiniAction("🔔 Tocar") { send("ring", null) }
                        MiniAction("📍 Onde está") { send("locate", null) }
                        MiniAction("🔋 Bateria") { send("battery", null) }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MiniAction("🗣️ Falar") { sayDialog = "say" }
                        MiniAction("📩 Mensagem") { sayDialog = "notify" }
                        MiniAction("🔦 On") { send("flash_on", null) }
                        MiniAction("Off") { send("flash_off", null) }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MiniAction("🔊 +") { send("volume_up", null) }
                        MiniAction("🔉 −") { send("volume_down", null) }
                        MiniAction("🔗 Abrir link") { sayDialog = "open_url" }
                    }
                    if (feedback.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        val link = Regex("https://\\S+").find(feedback)?.value
                        Text(feedback, color = if (link != null) Accent else Color.White, fontSize = 13.sp,
                            modifier = if (link != null) Modifier.clickable { openWeb(ctx, vm, link, "Localização") } else Modifier)
                    }
                }
            }
        }
        item {
            Text("Os comandos chegam ao outro telemóvel em ~10 s, desde que tenha o LUMIN como ecrã inicial e internet.",
                color = TextDim, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
        }
    }
    sayDialog?.let { kind ->
        var t by remember(kind) { mutableStateOf(if (kind == "open_url") "https://" else "") }
        AlertDialog(
            onDismissRequest = { sayDialog = null }, containerColor = Surface1,
            title = { Text(when (kind) { "say" -> "O que digo lá?"; "notify" -> "Mensagem no ecrã"; else -> "Link a abrir" }, color = Color.White) },
            text = {
                OutlinedTextField(t, { t = it }, modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = Accent))
            },
            confirmButton = {
                TextButton(onClick = {
                    selected?.let { d -> if (t.isNotBlank()) vm.sendToDevice(d.id, kind, t) { feedback = it } }
                    sayDialog = null
                }) { Text("Enviar", color = Accent) }
            },
            dismissButton = { TextButton(onClick = { sayDialog = null }) { Text("Cancelar", color = TextDim) } }
        )
    }
}

// ---------------- Infravermelhos ----------------

@Composable
private fun IrTab() {
    val ctx = LocalContext.current
    var brand by remember { mutableStateOf(IrBrand.SAMSUNG) }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            IrBrand.entries.forEach { b ->
                FilterChip(selected = brand == b, onClick = { brand = b }, label = { Text(b.label) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Gold, selectedLabelColor = Color.Black, labelColor = Color.White))
            }
        }
        Text("Aponta o topo do telemóvel para a TV.", color = TextDim, fontSize = 12.sp, modifier = Modifier.padding(vertical = 8.dp))
        RemotePad(onKey = { k -> IrRemote.send(ctx, brand, k) })
    }
}

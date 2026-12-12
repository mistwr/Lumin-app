package pt.lumin.launcher.ui

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import pt.lumin.launcher.BrainState
import pt.lumin.launcher.Device
import pt.lumin.launcher.LauncherViewModel
import pt.lumin.launcher.LuminBrain
import pt.lumin.launcher.NotificationStore
import pt.lumin.launcher.Roles
import pt.lumin.launcher.hasPerm
import pt.lumin.launcher.start

private const val STEPS = 6

@Composable
fun OnboardingScreen(vm: LauncherViewModel) {
    var step by remember { mutableIntStateOf(0) }
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0B1A12), Bg, Bg)))
            .systemBarsPadding()
            .imePadding()
    ) {
        Column(Modifier.fillMaxSize().padding(24.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
                repeat(STEPS) { i ->
                    Box(
                        Modifier.height(4.dp).width(if (i == step) 28.dp else 12.dp).clip(CircleShape)
                            .background(if (i <= step) Accent else Surface2)
                    )
                }
            }
            AnimatedContent(
                targetState = step,
                transitionSpec = { (fadeIn() + slideInHorizontally { it / 6 }) togetherWith fadeOut() },
                modifier = Modifier.weight(1f),
                label = "onboarding"
            ) { s ->
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    when (s) {
                        0 -> WelcomeStep()
                        1 -> StyleStep(vm)
                        2 -> ProfileStep(vm)
                        3 -> PermissionsStep()
                        4 -> BrainStep(vm)
                        else -> HomeStep()
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (step > 0) TextButton(onClick = { step-- }) { Text("Voltar", color = TextDim) }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = { if (step < STEPS - 1) step++ else vm.finishOnboarding() },
                    colors = ButtonDefaults.buttonColors(containerColor = Accent),
                    modifier = Modifier.height(52.dp)
                ) {
                    Text(
                        when (step) { 0 -> "Começar"; STEPS - 1 -> "Entrar no LUMIN"; else -> "Continuar" },
                        color = Color.Black, fontFamily = Syne, fontWeight = FontWeight.Bold, fontSize = 16.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun Title(text: String) =
    Text(text, color = Color.White, fontFamily = Syne, fontWeight = FontWeight.ExtraBold, fontSize = 32.sp, lineHeight = 36.sp)

@Composable
private fun Sub(text: String) = Text(text, color = TextDim, fontSize = 15.sp, lineHeight = 21.sp)

@Composable
private fun WelcomeStep() {
    Spacer(Modifier.height(30.dp))
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { LuminOrb(120.dp, active = true) {} }
    Spacer(Modifier.height(20.dp))
    Title("Olá, eu sou\no LUMIN.")
    Sub(
        "O teu telemóvel, mais inteligente. Falo contigo, faço chamadas e mensagens, marco alarmes, " +
            "leio-te as notificações e ponho todos os serviços LUMIN AI à distância de um toque."
    )
    Text("Tudo em português. A IA corre no teu telemóvel.", color = Accent, fontFamily = Mono, fontSize = 12.sp)
}

@Composable
private fun StyleStep(vm: LauncherViewModel) {
    Title("Escolhe o teu\nestilo.")
    Sub("${pt.lumin.launcher.LuminStyle.entries.size} estilos num só launcher. Muda quando quiseres em Personalizar.")
    StylePicker(vm)
}

@Composable
private fun ProfileStep(vm: LauncherViewModel) {
    val name0 by vm.userName.collectAsStateWithLifecycle()
    val city0 by vm.city.collectAsStateWithLifecycle()
    var name by remember { mutableStateOf(name0) }
    var city by remember { mutableStateOf(city0) }
    LaunchedEffect(name, city) {
        delay(400)
        vm.saveProfile(name, city)
    }
    Title("Como te\nchamas?")
    Sub("Para te cumprimentar e mostrar o tempo da tua cidade.")
    SearchField(name, { name = it }, "O teu nome")
    SearchField(city, { city = it }, "A tua cidade (ex.: Porto)")
}

@Composable
private fun PermissionsStep() {
    Title("O que posso\nfazer por ti?")
    Sub("Escolhe o que me deixas usar. Podes mudar isto quando quiseres em Personalizar.")
    PermissionsPanel()
}

/** Todas as funcionalidades que precisam de autorização — usado no arranque e em Personalizar. */
@Composable
fun PermissionsPanel() {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1000); tick++ } }
    val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++ }
    fun ask(vararg p: String) = perms.launch(arrayOf(*p))
    var thenNotif by remember { mutableStateOf(false) }
    val permsAll = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        tick++
        // Depois das autorizações normais, abre logo o ecrã de acesso às notificações (o Android não deixa pedi-lo num diálogo)
        if (thenNotif && !NotificationStore.isEnabled(ctx)) NotificationStore.openSettings(ctx)
        thenNotif = false
    }
    fun runtimeAll(): Array<String> = buildList {
        add(Manifest.permission.READ_CONTACTS); add(Manifest.permission.CALL_PHONE)
        if (pt.lumin.launcher.BuildConfig.SMS_READ) add(Manifest.permission.READ_SMS)
        add(Manifest.permission.RECORD_AUDIO); add(Manifest.permission.ACCESS_COARSE_LOCATION)
        add(Manifest.permission.READ_CALENDAR); add(Manifest.permission.CAMERA)
        if (android.os.Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
    }.filter { !hasPerm(ctx, it) }.toTypedArray()
    var a11yInfo by remember { mutableStateOf(false) }
    if (a11yInfo) {
        // Divulgação destacada exigida pela Google Play antes de pedir o serviço de acessibilidade
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { a11yInfo = false },
            title = { Text("Serviço de acessibilidade") },
            text = { Text("O LUMIN Launcher usa a API de acessibilidade do Android só para duas ações que tu pedes: bloquear o ecrã com um duplo toque e abrir a cortina de notificações com um gesto.\n\nO LUMIN não lê, não guarda e não envia o conteúdo do teu ecrã nem o que escreves. Podes desligar quando quiseres em Definições › Acessibilidade.") },
            confirmButton = { TextButton(onClick = { a11yInfo = false
                pt.lumin.launcher.start(ctx, android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) { Text("Aceitar e abrir") } },
            dismissButton = { TextButton(onClick = { a11yInfo = false }) { Text("Agora não") } }
        )
    }

    androidx.compose.runtime.key(tick) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val missing = runtimeAll()
            val allDone = missing.isEmpty() && NotificationStore.isEnabled(ctx)
            Button(
                onClick = {
                    if (missing.isNotEmpty()) { thenNotif = true; permsAll.launch(missing) }
                    else if (!NotificationStore.isEnabled(ctx)) NotificationStore.openSettings(ctx)
                },
                enabled = !allDone,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.Black)
            ) { Text(if (allDone) "✓ Tudo ativado" else "Ativar tudo de uma vez", fontWeight = FontWeight.Bold, fontSize = 16.sp,
                modifier = Modifier.padding(vertical = 6.dp)) }
            PermSection("ESSENCIAL")
            PermRow("📞", "Chamadas e contactos", "Ligar e encontrar contactos por voz.",
                hasPerm(ctx, Manifest.permission.READ_CONTACTS) && hasPerm(ctx, Manifest.permission.CALL_PHONE)) {
                ask(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE)
            }
            if (pt.lumin.launcher.BuildConfig.SMS_READ) PermRow("💬", "Mensagens", "Ver as tuas conversas e sugerir respostas.",
                hasPerm(ctx, Manifest.permission.READ_SMS)) { ask(Manifest.permission.READ_SMS) }
            PermRow("🔔", "Ler notificações", "Dizer-te o que perdeste, responder e resumir o teu dia.",
                NotificationStore.isEnabled(ctx)) { NotificationStore.openSettings(ctx) }
            PermRow("🎙️", "Microfone", "Falar com o LUMIN e usar voz nas apps LUMIN.",
                hasPerm(ctx, Manifest.permission.RECORD_AUDIO)) { ask(Manifest.permission.RECORD_AUDIO) }

            PermSection("O TEU DIA")
            PermRow("📍", "Localização aproximada", "O tempo exatamente onde estás, sem escreveres a cidade.",
                hasPerm(ctx, Manifest.permission.ACCESS_COARSE_LOCATION)) { ask(Manifest.permission.ACCESS_COARSE_LOCATION) }
            PermRow("📅", "Calendário", "Os teus compromissos no resumo do dia e em «o que tenho hoje?».",
                hasPerm(ctx, Manifest.permission.READ_CALENDAR)) { ask(Manifest.permission.READ_CALENDAR) }
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                PermRow("📣", "Avisos do LUMIN", "Saber quando um download ou uma imagem fica pronta.",
                    hasPerm(ctx, Manifest.permission.POST_NOTIFICATIONS)) { ask(Manifest.permission.POST_NOTIFICATIONS) }
            }

            PermSection("CRIAR E PARTILHAR")
            PermRow("📷", "Câmara", "Tirar fotos e ler faturas diretamente nas apps LUMIN.",
                hasPerm(ctx, Manifest.permission.CAMERA)) { ask(Manifest.permission.CAMERA) }

            PermSection("CONTROLO TOTAL")
            if (pt.lumin.launcher.BuildConfig.A11Y) PermRow("👆", "Gestos", "Toque duplo para bloquear e deslizar para as notificações.",
                pt.lumin.launcher.LuminAccessibility.instance != null) { a11yInfo = true }
            PermRow("🏠", "LUMIN como ecrã inicial", "Abrir sempre o LUMIN no botão Início.",
                pt.lumin.launcher.Roles.isDefaultHome(ctx)) {
                pt.lumin.launcher.start(ctx, android.content.Intent(android.provider.Settings.ACTION_HOME_SETTINGS))
            }
            PermRow("🎙️", "LUMIN no botão lateral", "Carrega sem largar o botão lateral para falares comigo.",
                false, actionLabel = "Abrir") { pt.lumin.launcher.Roles.assistantSettings(ctx) }
        }
    }
}

@Composable
private fun PermSection(t: String) {
    Text(t, color = Accent, fontFamily = Mono, fontSize = 10.sp, letterSpacing = 2.sp, modifier = Modifier.padding(top = 6.dp))
}

@Composable
private fun PermRow(emoji: String, title: String, desc: String, granted: Boolean, actionLabel: String = "Ativar", onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Surface1)
            .border(1.dp, if (granted) Accent.copy(alpha = 0.5f) else Color.Transparent, RoundedCornerShape(18.dp))
            .clickable(enabled = !granted, onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(emoji, fontSize = 26.sp)
        Spacer(Modifier.size(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontFamily = Syne, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(desc, color = TextDim, fontSize = 13.sp)
        }
        Text(if (granted) "✓" else actionLabel, color = Accent, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = if (granted) 20.sp else 13.sp)
    }
}

@Composable
private fun BrainStep(vm: LauncherViewModel) {
    val ctx = LocalContext.current
    val state by vm.brain.state.collectAsStateWithLifecycle()
    val model by vm.brain.model.collectAsStateWithLifecycle()
    val ram = remember { Device.ramGb(ctx) }
    val recommended = if (ram >= 3.5) "gemma" else "leve"

    Title("Escolhe o meu\ncérebro.")
    Sub("Descarrego uma vez e depois funciono sem internet. O teu telemóvel tem ${"%.0f".format(ram)} GB de RAM.")
    LuminBrain.MODELS.forEach { m ->
        val selected = m.id == model.id && state !is BrainState.Missing && state !is BrainState.Error
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(if (selected) Accent.copy(alpha = 0.12f) else Surface1)
                .border(1.dp, if (selected) Accent else Color.Transparent, RoundedCornerShape(18.dp))
                .clickable { if (!(selected)) vm.brain.startDownload(m) }
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(m.name, color = Color.White, fontFamily = Syne, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                if (m.id == recommended) Text(
                    "  RECOMENDADO", color = Accent, fontFamily = Mono, fontSize = 10.sp
                )
                Spacer(Modifier.weight(1f))
                Text(if (m.approxMb >= 1000) "%.1f GB".format(m.approxMb / 1000f) else "${m.approxMb} MB", color = TextDim, fontFamily = Mono, fontSize = 12.sp)
            }
            Text(m.desc, color = TextDim, fontSize = 13.sp)
        }
    }
    when (val s = state) {
        is BrainState.Downloading -> {
            androidx.compose.material3.LinearProgressIndicator(
                progress = { s.progress }, modifier = Modifier.fillMaxWidth(), color = Accent, trackColor = Surface2
            )
            Text("A descarregar ${s.mb}/${s.totalMb} MB — podes continuar, termina sozinho.", color = TextDim, fontSize = 12.sp)
        }
        BrainState.Ready -> Text("✓ ${model.name} instalado e pronto.", color = Accent, fontSize = 13.sp)
        is BrainState.Error -> Text(s.msg, color = Color(0xFFFF8A8A), fontSize = 13.sp)
        else -> Text("Recomendo Wi-Fi. Podes saltar e escolher depois no chat.", color = TextDim, fontSize = 12.sp)
    }
}

@Composable
private fun HomeStep() {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1000); tick++ } }
    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { tick++ }

    Title("Último passo.")
    Sub("Faz do LUMIN o teu ecrã inicial e fala comigo sem abrir nada.")
    androidx.compose.runtime.key(tick) {
        PermRow("🏠", "Ecrã inicial", "O botão Início passa a abrir o LUMIN.", Roles.isDefaultHome(ctx)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val rm = ctx.getSystemService(RoleManager::class.java)
                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME)) {
                    runCatching { roleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_HOME)) }
                        .onFailure { start(ctx, Intent(Settings.ACTION_HOME_SETTINGS)) }
                    return@PermRow
                }
            }
            start(ctx, Intent(Settings.ACTION_HOME_SETTINGS))
        }
    }
    PermRow("🎙️", "LUMIN no botão lateral", "Em «Aplicação de assistente digital» escolhe LUMIN. Depois é só manter o botão premido.", false) {
        Roles.assistantSettings(ctx)
    }
    Text("Podes rever esta introdução no menu do ecrã inicial (toque longo).", color = TextDim, fontSize = 12.sp)
}

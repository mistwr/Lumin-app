package pt.lumin.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pt.lumin.launcher.Catalog
import pt.lumin.launcher.LauncherViewModel

@Composable
fun AccountScreen(vm: LauncherViewModel) {
    val session by vm.session.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        TopBar("Conta LUMIN", onBack = { vm.back() })
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (session == null) LoginForm(vm) else Profile(vm)
            Spacer(Modifier.height(30.dp))
        }
    }
}

@Composable
private fun LoginForm(vm: LauncherViewModel) {
    val busy by vm.authBusy.collectAsStateWithLifecycle()
    val msg by vm.authMsg.collectAsStateWithLifecycle()
    var create by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf(vm.userName.value) }
    var email by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { vm.authMsg.value = null }

    Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.Center) { LuminOrb(72.dp, active = busy) {} }
    Text("Uma conta para\ntudo o que é LUMIN.", color = Color.White, fontFamily = Syne, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, lineHeight = 32.sp)
    Text(
        "A mesma conta da LUMIN AI. Guarda os teus serviços, sincroniza entre telemóveis e preenche os pedidos por ti.",
        color = TextDim, fontSize = 14.sp
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(false to "Entrar", true to "Criar conta").forEach { (c, l) ->
            FilterChip(
                selected = create == c, onClick = { create = c; vm.authMsg.value = null }, label = { Text(l) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Accent, selectedLabelColor = Color.Black, labelColor = Color.White)
            )
        }
    }
    if (create) SearchField(name, { name = it }, "O teu nome")
    SearchField(email, { email = it.trim() }, "Email", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
    androidx.compose.material3.TextField(
        value = pass, onValueChange = { pass = it },
        placeholder = { Text(if (create) "Password (mín. 6 caracteres)" else "Password", color = TextDim) },
        singleLine = true, visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        shape = RoundedCornerShape(26.dp),
        colors = androidx.compose.material3.TextFieldDefaults.colors(
            focusedContainerColor = Surface1, unfocusedContainerColor = Surface1,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            cursorColor = Accent, focusedTextColor = Color.White, unfocusedTextColor = Color.White
        ),
        modifier = Modifier.fillMaxWidth()
    )
    msg?.let { Text(it, color = if (it.startsWith("Conta criada") || it.startsWith("Se o email")) Accent else Color(0xFFFF8A8A), fontSize = 13.sp) }
    val ok = email.contains("@") && pass.length >= 6 && !busy
    Button(
        onClick = { if (create) vm.signUp(email, pass, name) else vm.signIn(email, pass) },
        enabled = ok,
        colors = ButtonDefaults.buttonColors(containerColor = Accent, disabledContainerColor = Surface2),
        modifier = Modifier.fillMaxWidth().height(52.dp)
    ) {
        Text(if (busy) "Um momento…" else if (create) "Criar conta" else "Entrar",
            color = if (ok) Color.Black else TextDim, fontFamily = Syne, fontWeight = FontWeight.Bold, fontSize = 16.sp)
    }
    if (!create) TextButton(onClick = { if (email.contains("@")) vm.recover(email) else vm.authMsg.value = "Escreve primeiro o teu email." }) {
        Text("Esqueci-me da password", color = Accent)
    }
    Text("Os teus dados ficam na LUMIN AI e só tu tens acesso. Podes sair quando quiseres.", color = TextDim, fontSize = 11.sp)
}

@Composable
private fun Profile(vm: LauncherViewModel) {
    val ctx = LocalContext.current
    val session by vm.session.collectAsStateWithLifecycle()
    val name by vm.userName.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.loadHistory() }
    val s = session ?: return

    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(Accent.copy(alpha = 0.25f), Surface1))).padding(18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(56.dp).clip(CircleShape).background(Accent), contentAlignment = Alignment.Center) {
            Text((name.ifBlank { s.email }).first().uppercase(), color = Color.Black, fontFamily = Syne, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp)
        }
        Spacer(Modifier.size(14.dp))
        Column(Modifier.weight(1f)) {
            Text(name.ifBlank { "Conta LUMIN" }, color = Color.White, fontFamily = Syne, fontWeight = FontWeight.Bold, fontSize = 20.sp)
            Text(s.email, color = TextDim, fontSize = 13.sp)
        }
    }

    SectionLabel("OS TEUS SERVIÇOS RECENTES")
    if (history.isEmpty()) {
        Text("Ainda não usaste serviços com esta conta. Abre um em Serviços e aparece aqui — em todos os teus telemóveis.", color = TextDim, fontSize = 13.sp)
    } else {
        history.forEach { h ->
            val svc = Catalog.byId(h.id.removePrefix("launcher:"))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Surface1)
                    .clickable(enabled = svc != null || h.url.isNotBlank()) {
                        if (svc != null) openService(ctx, vm, svc) else openWeb(ctx, vm, h.url, h.name)
                    }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(h.ico, fontSize = 22.sp)
                Spacer(Modifier.size(12.dp))
                Text(h.name, color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Text("›", color = TextDim, fontSize = 20.sp)
            }
        }
    }
    Spacer(Modifier.height(6.dp))
    Pill("💡 Pedir poupança (dados já preenchidos)") { vm.go(pt.lumin.launcher.Screen.Poupar) }
    TextButton(onClick = { vm.signOut() }) { Text("Terminar sessão", color = Color(0xFFFF8A8A)) }
    var askDelete by remember { mutableStateOf(false) }
    TextButton(onClick = { askDelete = true }) { Text("Apagar conta e dados", color = Color(0xFFFF5A5A)) }
    if (askDelete) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { askDelete = false },
            title = { Text("Apagar conta LUMIN?") },
            text = { Text("Vamos apagar a tua conta (email, nome), o histórico e os dispositivos ligados, em até 30 dias. A sessão termina já neste telemóvel e abre-se o email do pedido para confirmares.") },
            confirmButton = { TextButton(onClick = {
                askDelete = false
                val mail = vm.session.value?.email ?: ""
                vm.signOut()
                runCatching {
                    ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_SENDTO,
                        android.net.Uri.parse("mailto:miguelferreiranoss@gmail.com?subject=" + android.net.Uri.encode("Apagar conta LUMIN") +
                            "&body=" + android.net.Uri.encode("Quero apagar a minha conta LUMIN e todos os dados. Email da conta: $mail")))
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                }.onFailure { pt.lumin.launcher.start(ctx, android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://mistwr.github.io/Lumin-app/apagar-conta.html"))) }
            }) { Text("Apagar", color = Color(0xFFFF5A5A)) } },
            dismissButton = { TextButton(onClick = { askDelete = false }) { Text("Cancelar") } }
        )
    }
}

package pt.lumin.launcher.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pt.lumin.launcher.AiCalls

/** "A IA liga por ti": o agente de voz LUMIN faz a chamada real e mostra a transcrição. */
@Composable
fun AiCallDialog(number0: String, name0: String, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var configured by remember { mutableStateOf(AiCalls.isConfigured(ctx)) }
    var url by remember { mutableStateOf(AiCalls.url(ctx)) }
    var token by remember { mutableStateOf(AiCalls.token(ctx)) }
    var company by remember { mutableStateOf(AiCalls.company(ctx)) }
    var number by remember { mutableStateOf(number0) }
    var name by remember { mutableStateOf(name0) }
    var goal by remember { mutableStateOf("") }
    var callId by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("") }
    var summary by remember { mutableStateOf("") }
    var transcript by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    val colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = Accent)

    LaunchedEffect(callId) {
        val id = callId ?: return@LaunchedEffect
        while (true) {
            val info = withContext(Dispatchers.IO) { AiCalls.status(ctx, id) }
            if (info != null) {
                status = info.status; summary = info.summary; transcript = info.transcript
                if (info.status in setOf("completed", "ended", "failed", "no-answer", "busy", "terminada", "pedida à Sofia")) break
            }
            delay(3000)
        }
    }

    AlertDialog(
        onDismissRequest = onDone, containerColor = Surface1,
        title = { Text(if (callId == null) "🎧 A IA liga por ti" else "Chamada da IA", color = Color.White, fontSize = 18.sp) },
        text = {
            Column {
                when {
                    !configured -> {
                        Text(
                            "A chamada é feita pelo teu servidor de voz LUMIN (AutoCallAI / Sofia): a IA liga, fala, ouve e transcreve. " +
                                "O telemóvel só mostra o resultado — o Android não deixa apps ouvir chamadas normais.",
                            color = TextDim, fontSize = 13.sp
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(url, { url = it }, label = { Text("Endereço do servidor (https://…/calls)") }, singleLine = true, colors = colors, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(token, { token = it }, label = { Text("Chave de acesso (opcional)") }, singleLine = true, colors = colors, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(company, { company = it }, label = { Text("company_id (só para a Sofia)") }, singleLine = true, colors = colors, modifier = Modifier.fillMaxWidth())
                        Text("Sofia: usa o endereço https://<o-teu-painel>/api/calls", color = TextDim, fontSize = 11.sp)
                    }
                    callId == null -> {
                        OutlinedTextField(number, { number = it }, label = { Text("Número") }, singleLine = true, colors = colors, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(name, { name = it }, label = { Text("Nome (opcional)") }, singleLine = true, colors = colors, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(goal, { goal = it }, label = { Text("O que a IA deve fazer?") }, colors = colors, modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("Ex.: marcar consulta para sexta de manhã") })
                        Spacer(Modifier.height(6.dp))
                        Text("A IA apresenta-se sempre como assistente virtual. Liga só a quem autorizou o contacto.", color = TextDim, fontSize = 11.sp)
                        if (status.isNotBlank()) Text(status, color = Coral, fontSize = 12.sp)
                    }
                    else -> {
                        Text("Estado: ${status.ifBlank { "a ligar…" }}", color = Accent, fontSize = 13.sp)
                        if (summary.isNotBlank()) Text(summary, color = Color.White, fontSize = 14.sp)
                        Spacer(Modifier.height(8.dp))
                        LazyColumn(Modifier.heightIn(max = 320.dp)) {
                            items(transcript) { (who, t) ->
                                Text((if (who.startsWith("ia", true)) "🤖 " else "👤 ") + t, color = Color.White, fontSize = 14.sp)
                                Spacer(Modifier.height(4.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            when {
                !configured -> TextButton(onClick = {
                    AiCalls.configure(ctx, url, token, company); configured = AiCalls.isConfigured(ctx)
                }) { Text("Guardar", color = Accent) }
                callId == null -> TextButton(enabled = !busy && number.isNotBlank() && goal.isNotBlank(), onClick = {
                    busy = true
                    scope.launch {
                        val r = withContext(Dispatchers.IO) { AiCalls.start(ctx, number, name, goal) }
                        busy = false
                        r.onSuccess { callId = it; status = "a ligar…" }.onFailure { status = "Falhou: ${it.message}" }
                    }
                }) { Text(if (busy) "A pedir…" else "📞 Ligar com IA", color = Accent) }
                else -> TextButton(onClick = onDone) { Text("Fechar", color = Accent) }
            }
        },
        dismissButton = {
            if (configured && callId == null) TextButton(onClick = { configured = false }) { Text("Servidor", color = TextDim) }
            else TextButton(onClick = onDone) { Text("Cancelar", color = TextDim) }
        }
    )
}

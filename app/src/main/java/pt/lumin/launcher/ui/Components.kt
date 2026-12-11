package pt.lumin.launcher.ui

import pt.lumin.launcher.shortLabel
import pt.lumin.launcher.notifSummary
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloat
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pt.lumin.launcher.AppEntry
import pt.lumin.launcher.BrainState
import pt.lumin.launcher.LuminBrain
import pt.lumin.launcher.ModelSpec

@Composable
fun TopBar(title: String, onBack: () -> Unit, actions: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", tint = Color.White)
        }
        Text(
            title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = Syne,
            modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        actions()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppIcon(
    app: AppEntry,
    size: Dp = 54.dp,
    labelColor: Color = Color.White,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Column(
        Modifier
            .width(size + 26.dp)
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val look = LocalLook.current
        val shape = when (look.iconShape) {
            pt.lumin.launcher.IconShape.CIRCLE -> CircleShape
            pt.lumin.launcher.IconShape.SQUIRCLE -> RoundedCornerShape(size * 0.3f)
            pt.lumin.launcher.IconShape.SQUARE -> RoundedCornerShape(size * 0.12f)
            else -> null
        }
        Image(app.icon, app.label, if (shape != null) Modifier.size(size).clip(shape) else Modifier.size(size))
        if (look.labels) {
            Spacer(Modifier.height(5.dp))
            Text(
                shortLabel(app.label), color = labelColor, fontSize = 11.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun LuminOrb(size: Dp = 58.dp, active: Boolean = false, onClick: () -> Unit) {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "orb")
    val pulse by t.animateFloat(
        initialValue = 1f, targetValue = if (active) 1.08f else 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(900), androidx.compose.animation.core.RepeatMode.Reverse
        ), label = "pulse"
    )
    val glow by t.animateFloat(
        initialValue = 0.15f, targetValue = if (active) 0.45f else 0.25f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(1400), androidx.compose.animation.core.RepeatMode.Reverse
        ), label = "glow"
    )
    Box(Modifier.size(size * 1.25f), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(size * 1.2f).graphicsLayer { scaleX = pulse; scaleY = pulse }
                .clip(CircleShape).background(Accent.copy(alpha = glow * 0.5f))
        )
        Box(
            Modifier
                .size(size)
                .graphicsLayer { scaleX = pulse; scaleY = pulse }
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(Accent, Accent2)))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Text("L", color = Color.Black, fontSize = (size.value * 0.45f).sp, fontWeight = FontWeight.Black, fontFamily = Syne)
        }
    }
}

@Composable
fun SearchField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    leading: ImageVector? = null,
    imeAction: ImeAction = ImeAction.Search,
    onSubmit: (String) -> Unit = {},
    keyboardOptions: KeyboardOptions? = null,
    trailing: @Composable (() -> Unit)? = null,
) {
    TextField(
        value = value,
        onValueChange = onChange,
        placeholder = { Text(placeholder, color = TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = leading?.let { { Icon(it, null, tint = Accent) } },
        trailingIcon = trailing,
        singleLine = true,
        shape = RoundedCornerShape(26.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Surface1.copy(alpha = 0.92f),
            unfocusedContainerColor = Surface1.copy(alpha = 0.85f),
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            cursorColor = Accent,
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
        ),
        keyboardOptions = keyboardOptions ?: KeyboardOptions(imeAction = imeAction),
        keyboardActions = KeyboardActions(onAny = { onSubmit(value) }),
        modifier = modifier.fillMaxWidth().border(1.dp, Accent.copy(alpha = 0.18f), RoundedCornerShape(26.dp))
    )
}

@Composable
fun BrainCard(state: BrainState, onDownload: (ModelSpec?) -> Unit) {
    if (state is BrainState.Ready) return
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Surface1.copy(alpha = 0.92f))
            .border(1.dp, Accent.copy(alpha = 0.25f), RoundedCornerShape(18.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        when (state) {
            is BrainState.Downloading -> {
                Text("A instalar o cérebro LUMIN…", color = Color.White, fontWeight = FontWeight.SemiBold)
                LinearProgressIndicator(
                    progress = { state.progress },
                    modifier = Modifier.fillMaxWidth(),
                    color = Accent, trackColor = Surface2
                )
                Text(
                    "${state.mb} / ${state.totalMb} MB · podes sair, continua em segundo plano",
                    color = TextDim, fontSize = 12.sp
                )
            }
            is BrainState.Error -> {
                Text(state.msg, color = Color(0xFFFF8A8A), fontSize = 13.sp)
                ModelButtons(onDownload)
            }
            else -> {
                Text("Ativa o LUMIN", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Text(
                    "Descarrega o cérebro de IA uma única vez. Depois funciona sem internet, " +
                        "sem contas e sem custos — tudo fica no teu telemóvel. Recomendo Wi-Fi.",
                    color = TextDim, fontSize = 13.sp
                )
                ModelButtons(onDownload)
            }
        }
    }
}

@Composable
private fun ModelButtons(onDownload: (ModelSpec?) -> Unit) {
    val leve = LuminBrain.MODELS.first { it.id == "leve" }
    val avancado = LuminBrain.MODELS.first { it.id == "avancado" }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { onDownload(leve) }, colors = ButtonDefaults.buttonColors(containerColor = Accent)) {
            Text("Leve · 550 MB", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        OutlinedButton(
            onClick = { onDownload(avancado) },
            border = androidx.compose.foundation.BorderStroke(1.dp, Accent.copy(alpha = 0.5f))
        ) { Text("Avançado · 1,6 GB", color = Accent, fontSize = 13.sp) }
    }
}

@Composable
fun ModelPicker(
    current: ModelSpec, cloudFirst: Boolean, onCloudFirst: (Boolean) -> Unit,
    apiKey: String = "", onApiKey: (String) -> Unit = {},
    onPick: (ModelSpec) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit
) {
    var hub by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var query by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("gemma") }
    var results by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<List<pt.lumin.launcher.HubModel>?>(null) }
    var loading by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    fun run() { loading = true; scope.launch { results = pt.lumin.launcher.ModelHub.search(query); loading = false } }
    fun size(mb: Int) = if (mb >= 1000) "%.1f GB".format(mb / 1000f) else "$mb MB"

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (hub) "Procurar modelos abertos" else "Cérebro do LUMIN") },
        text = {
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!hub) {
                    androidx.compose.material3.OutlinedTextField(
                        value = apiKey, onValueChange = onApiKey, singleLine = true,
                        label = { Text("Chave IA grátis (Groq gsk_… / Gemini AIza… / OpenRouter)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Cria uma chave grátis em console.groq.com → o LUMIN fica muito mais inteligente e rápido. A chave fica só no teu telemóvel.", fontSize = 11.sp, color = TextDim)
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Surface2).clickable { onCloudFirst(!cloudFirst) }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("☁️ Preferir IA online", color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text("Mais inteligente e com pesquisa na net. Sem isto, usa o modelo do telemóvel quando o tens.", color = TextDim, fontSize = 11.sp)
                        }
                        androidx.compose.material3.Switch(checked = cloudFirst, onCheckedChange = onCloudFirst)
                    }
                    Text("Modelos no telemóvel (funcionam sem internet)", color = TextDim, fontSize = 11.sp)
                    val all = if (LuminBrain.MODELS.any { it.id == current.id }) LuminBrain.MODELS else listOf(current) + LuminBrain.MODELS
                    all.forEach { m ->
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                .background(if (m.id == current.id) Accent.copy(alpha = 0.15f) else Surface2)
                                .clickable { onPick(m) }.padding(12.dp)
                        ) {
                            Text(m.name + "  ·  " + size(m.approxMb) + (if (m.id == current.id) "  ✓" else ""), color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text(m.desc, color = TextDim, fontSize = 12.sp)
                        }
                    }
                    Pill("🔎 Procurar mais modelos (Gemma, Qwen…)") { hub = true; if (results == null) run() }
                    Text("Trocar apaga o cérebro atual e descarrega o novo.", color = TextDim, fontSize = 11.sp)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.foundation.text.BasicTextField(
                            value = query, onValueChange = { query = it }, singleLine = true,
                            textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 15.sp),
                            cursorBrush = androidx.compose.ui.graphics.SolidColor(Accent),
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onAny = { run() }),
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Surface2).padding(12.dp)
                        )
                        Spacer(Modifier.size(8.dp))
                        Pill("Procurar") { run() }
                    }
                    when {
                        loading -> Text("A procurar no Hugging Face…", color = TextDim)
                        results.isNullOrEmpty() -> Text("Nada encontrado. Experimenta «qwen», «gemma» ou «smollm».", color = TextDim)
                        else -> results!!.forEach { m ->
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Surface2)
                                .clickable { onPick(pt.lumin.launcher.ModelHub.spec(m)) }.padding(12.dp)) {
                                Text(m.family.replace('-', ' ') + "  ·  " + size(m.mb), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(m.file, color = TextDim, fontSize = 11.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            }
                        }
                    }
                    Text("Só aparecem modelos abertos e de acesso livre. Modelos grandes precisam de telemóveis com muita RAM.", color = TextDim, fontSize = 11.sp)
                    Pill("← Voltar") { hub = false }
                }
            }
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Fechar") } },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDelete) { Text("Apagar cérebro", color = Color(0xFFFF8A8A)) }
        },
        containerColor = Surface1
    )
}

@Composable
fun MicButton(size: Dp = 50.dp, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape).background(Surface2).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text("🎤", fontSize = (size.value * 0.4f).sp) }
}

@Composable
fun Pill(text: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Accent.copy(alpha = 0.35f)),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp)
    ) { Text(text, color = Accent, fontSize = 12.sp) }
}

@Composable
fun Avatar(name: String, size: Dp = 42.dp) {
    Box(
        Modifier.size(size).clip(CircleShape).background(Surface2),
        contentAlignment = Alignment.Center
    ) {
        Text(
            name.trim().firstOrNull()?.uppercase() ?: "#",
            color = Accent, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.42f).sp
        )
    }
}

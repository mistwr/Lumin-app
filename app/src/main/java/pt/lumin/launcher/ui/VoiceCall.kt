package pt.lumin.launcher.ui

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import pt.lumin.launcher.LauncherViewModel
import pt.lumin.launcher.hasPerm

/**
 * Chamada com o LUMIN: conversa por voz contínua, mãos-livres, com transcrição ao vivo.
 * Ouve → pensa → fala → volta a ouvir, até desligares.
 */
@Composable
fun VoiceCallScreen(vm: LauncherViewModel) {
    val ctx = LocalContext.current
    val chat by vm.chat.collectAsStateWithLifecycle()
    val thinking by vm.thinking.collectAsStateWithLifecycle()
    val speaking by vm.speaker.speaking.collectAsStateWithLifecycle()
    val userName by vm.userName.collectAsStateWithLifecycle()
    var muted by remember { mutableStateOf(false) }
    var listening by remember { mutableStateOf(false) }
    var partial by remember { mutableStateOf("") }
    var level by remember { mutableStateOf(0f) }
    var seconds by remember { mutableIntStateOf(0) }
    var hasMic by remember { mutableStateOf(hasPerm(ctx, Manifest.permission.RECORD_AUDIO)) }
    var errors by remember { mutableIntStateOf(0) }
    var silent by remember { mutableIntStateOf(0) }
    val startIdx = remember { chat.size }
    val listState = rememberLazyListState()

    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasMic = it }
    LaunchedEffect(Unit) {
        vm.resetBusy() // um pedido antigo preso não pode impedir a chamada de ouvir
        if (!hasMic) askMic.launch(Manifest.permission.RECORD_AUDIO)
        val hello = if (userName.isNotBlank()) "Olá $userName! Estou a ouvir." else "Olá! Estou a ouvir, diz."
        vm.speaker.speak(hello)
    }
    LaunchedEffect(Unit) { while (true) { delay(1000); seconds++ } }

    val recognizer = remember { runCatching { SpeechRecognizer.createSpeechRecognizer(ctx) }.getOrNull() }
    val intent = remember {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-PT")
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
    }
    DisposableEffect(recognizer) {
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(p: Bundle?) { listening = true }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rms: Float) { level = ((rms + 2f) / 12f).coerceIn(0f, 1f) }
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() { listening = false }
            override fun onError(e: Int) { listening = false; level = 0f; silent++; errors++ }
            override fun onPartialResults(b: Bundle?) {
                partial = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            }
            override fun onResults(b: Bundle?) {
                listening = false; level = 0f
                val t = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                partial = ""
                if (t.isNotBlank()) { silent = 0; vm.ask(t, viaVoice = true) } else errors++
            }
            override fun onEvent(t: Int, b: Bundle?) {}
        })
        onDispose { runCatching { recognizer?.destroy() }; vm.speaker.stop() }
    }

    // Ciclo da conversa: quando ninguém está a falar nem a pensar, volta a ouvir.
    LaunchedEffect(thinking, speaking, muted, hasMic, errors) {
        if (recognizer == null || !hasMic || muted || thinking || speaking || listening) return@LaunchedEffect
        if (silent >= 6) { muted = true; silent = 0; return@LaunchedEffect } // ninguém fala: pausa para não apitar sem parar
        delay(350)
        runCatching { recognizer.startListening(intent) }
    }
    // Se o LUMIN demorar demasiado a pensar, não fica mudo: pede desculpa e volta a ouvir.
    LaunchedEffect(thinking) {
        if (!thinking) return@LaunchedEffect
        delay(45_000)
        vm.resetBusy()
        vm.speaker.speak("Desculpa, demorei demasiado. Diz outra vez.")
    }
    LaunchedEffect(muted) { if (muted) runCatching { recognizer?.cancel(); listening = false } }

    val msgs = chat.drop(startIdx)
    LaunchedEffect(msgs.size, msgs.lastOrNull()?.text?.length, partial) {
        val n = msgs.size + if (partial.isNotBlank()) 1 else 0
        if (n > 0) listState.animateScrollToItem(n - 1)
    }

    fun end() { runCatching { recognizer?.cancel() }; vm.speaker.stop(); vm.back() }
    BackHandler { end() }

    val pulse by rememberInfiniteTransition(label = "p").animateFloat(
        1f, 1.08f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "s"
    )
    val status = when {
        recognizer == null -> "Este telemóvel não tem reconhecimento de voz"
        !hasMic -> "Preciso do microfone"
        muted -> "Microfone em pausa"
        speaking -> "LUMIN a falar…"
        thinking -> "A pensar…"
        listening -> "A ouvir…"
        else -> "Um momento…"
    }

    Column(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0B0A24), Color(0xFF05060F), Color(0xFF000000))))
            .systemBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(28.dp))
        Text("CHAMADA COM A IA", color = Gold, fontFamily = Mono, fontSize = 11.sp, letterSpacing = 3.sp)
        Text("LUMIN", color = Color.White, fontFamily = Syne, fontWeight = FontWeight.ExtraBold, fontSize = 34.sp)
        Text("%02d:%02d · %s".format(seconds / 60, seconds % 60, status), color = TextDim, fontSize = 13.sp)
        Spacer(Modifier.height(22.dp))
        Box(contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(170.dp).scale(if (speaking) pulse else 1f + level * 0.25f).clip(CircleShape)
                    .background(Brush.radialGradient(listOf(Accent.copy(alpha = 0.45f), Color.Transparent)))
            )
            LuminOrb(110.dp, active = speaking || thinking || listening) {}
        }
        Spacer(Modifier.height(14.dp))
        // Transcrição ao vivo
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(msgs) { m ->
                Column(Modifier.fillMaxWidth(), horizontalAlignment = if (m.fromUser) Alignment.End else Alignment.Start) {
                    Text(if (m.fromUser) "Tu" else "LUMIN", color = if (m.fromUser) TextDim else Accent, fontSize = 10.sp, fontFamily = Mono)
                    Text(
                        m.text, color = Color.White.copy(alpha = if (m.fromUser) 0.8f else 1f), fontSize = 16.sp, lineHeight = 22.sp,
                        textAlign = if (m.fromUser) TextAlign.End else TextAlign.Start
                    )
                }
            }
            if (partial.isNotBlank()) item {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
                    Text("Tu", color = TextDim, fontSize = 10.sp, fontFamily = Mono)
                    Text(partial + "…", color = Color.White.copy(alpha = 0.5f), fontSize = 16.sp, textAlign = TextAlign.End)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(bottom = 28.dp, top = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CallButton(if (muted) "🎙️" else "🔇", if (muted) "Retomar" else "Pausa", Surface2) { muted = !muted }
            CallButton("📞", "Desligar", Color(0xFFE0304E), big = true) { end() }
            CallButton("⏭️", "Interromper", Surface2) { vm.speaker.stop() }
        }
    }
}

@Composable
private fun CallButton(emoji: String, label: String, bg: Color, big: Boolean = false, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(if (big) 76.dp else 60.dp).clip(CircleShape).background(bg)
                .border(1.dp, Color.White.copy(alpha = 0.1f), CircleShape).clickable { onClick() },
            contentAlignment = Alignment.Center
        ) { Text(emoji, fontSize = if (big) 30.sp else 24.sp) }
        Spacer(Modifier.height(6.dp))
        Text(label, color = TextDim, fontSize = 12.sp)
    }
}

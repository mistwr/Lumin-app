package pt.lumin.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pt.lumin.launcher.LauncherViewModel
import pt.lumin.launcher.Speaker

/** Escolher a voz do LUMIN, velocidade e tom. */
@Composable
fun VoicePanel(vm: LauncherViewModel) {
    val ctx = LocalContext.current
    val sp = vm.speaker
    val voices by sp.voices.collectAsStateWithLifecycle()
    val current by sp.current.collectAsStateWithLifecycle()
    var rate by remember { mutableFloatStateOf(sp.rate) }
    var pitch by remember { mutableFloatStateOf(sp.pitch) }
    var showAll by remember { mutableStateOf(false) }
    val sliderColors = SliderDefaults.colors(thumbColor = Accent, activeTrackColor = Accent, inactiveTrackColor = Surface2)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MiniAction("▶ Ouvir") { sp.preview() }
            MiniAction("✨ Automática (melhor)") { sp.choose(null); sp.preview() }
            MiniAction("⬇ Mais vozes") { Speaker.installVoices(ctx) }
        }
        Text("Velocidade ${"%.2f".format(rate)}×", color = TextDim, fontSize = 12.sp)
        Slider(rate, { rate = it }, valueRange = 0.7f..1.4f, onValueChangeFinished = { sp.rate = rate; sp.preview() }, colors = sliderColors)
        Text("Tom ${"%.2f".format(pitch)}", color = TextDim, fontSize = 12.sp)
        Slider(pitch, { pitch = it }, valueRange = 0.7f..1.3f, onValueChangeFinished = { sp.pitch = pitch; sp.preview() }, colors = sliderColors)
        if (voices.isEmpty()) {
            Text("Não encontrei vozes portuguesas. Toca em «Mais vozes» e instala «Português (Portugal)» no motor de voz da Google.",
                color = Coral, fontSize = 12.sp)
        } else {
            Text("VOZES EM PORTUGUÊS (${voices.size})", color = Gold, fontSize = 10.sp, fontFamily = Mono)
            (if (showAll) voices else voices.take(6)).forEach { v ->
                val on = v.name == current
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Surface2)
                        .border(1.dp, if (on) Accent else Color.Transparent, RoundedCornerShape(14.dp))
                        .clickable { sp.choose(v.name); sp.preview() }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (on) "●" else "○", color = if (on) Accent else TextDim, fontSize = 14.sp)
                    Spacer(Modifier.size(10.dp))
                    Text(sp.describe(v), color = Color.White, fontSize = 13.sp)
                }
            }
            if (voices.size > 6) Text(if (showAll) "Mostrar menos" else "Ver todas as vozes", color = Accent, fontSize = 12.sp,
                modifier = Modifier.clickable { showAll = !showAll }.padding(4.dp))
        }
        Spacer(Modifier.height(2.dp))
        Text("Dica: as vozes «online» da Google soam mais naturais. Sem internet, o LUMIN muda sozinho para uma voz offline.",
            color = TextDim, fontSize = 11.sp)
    }
}

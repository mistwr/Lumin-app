package pt.lumin.launcher.ui

import android.graphics.Bitmap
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pt.lumin.launcher.ChatMsg
import pt.lumin.launcher.EngineState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pt.lumin.launcher.FreeImage
import pt.lumin.launcher.ImageGen
import pt.lumin.launcher.ImageSearch
import pt.lumin.launcher.ImgStyle
import pt.lumin.launcher.LauncherViewModel
import pt.lumin.launcher.loadThumb
import java.io.File

/** Carrega um Bitmap em segundo plano (ficheiro local, content:// ou http). */
@Composable
private fun rememberBitmap(src: String, max: Int = 900): Bitmap? {
    val ctx = LocalContext.current
    var bmp by remember(src) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(src) {
        bmp = withContext(Dispatchers.IO) {
            val local = if (src.startsWith("http")) ImageSearch.fetch(ctx, src)?.absolutePath else src
            local?.let { loadThumb(ctx, it, max) }
        }
    }
    return bmp
}

@Composable
private fun ImageBox(src: String, ratio: Float, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val bmp = rememberBitmap(src)
    Box(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(listOf(Surface2, Surface1)))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
            .aspectRatio(ratio)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        contentAlignment = Alignment.Center
    ) {
        if (bmp != null) Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text("✨", fontSize = 28.sp, color = TextDim)
    }
}

/** Imagem enviada pela pessoa (anexo). */
@Composable
fun UserImage(m: ChatMsg) {
    val src = m.image ?: return
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.End) {
        ImageBox(src, 1f, Modifier.widthIn(max = 220.dp))
    }
}

/** Imagem gerada, com ações. */
@Composable
fun GeneratedImage(vm: LauncherViewModel, m: ChatMsg) {
    val ctx = LocalContext.current
    val path = m.image ?: return
    val st = m.style ?: ImgStyle.AUTO
    Column(Modifier.padding(top = 6.dp)) {
        ImageBox(path, if (m.local) 1f else st.w.toFloat() / st.h, Modifier.widthIn(max = 290.dp))
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MiniAction("⬇ Guardar") {
                val ok = ImageGen.saveToGallery(ctx, File(path)) != null
                Toast.makeText(ctx, if (ok) "Guardada em Imagens/LUMIN" else "Não foi possível guardar", Toast.LENGTH_SHORT).show()
            }
            MiniAction("↗ Partilhar") { ImageGen.share(ctx, File(path)) }
            m.prompt?.let { p -> MiniAction("🔄 Outra") { vm.generateImage(p, echoUser = false, forced = st) } }
            MiniAction("⚑ Denunciar") { pt.lumin.launcher.Safety.report(ctx, "imagem gerada por IA", "Pedido: ${m.prompt.orEmpty()}\nFicheiro: ${File(path).name}") }
        }
        m.prompt?.let { p ->
            Text(
                "✨ Alta qualidade na LUMIN AI →", color = Accent, fontSize = 12.sp,
                modifier = Modifier.padding(top = 6.dp).clip(RoundedCornerShape(10.dp))
                    .clickable { openWeb(ctx, vm, "https://elaborate-begonia-9d097b.netlify.app/", "LUMIN AI") }
                    .padding(vertical = 4.dp)
            )
        }
    }
}

/** Galeria de imagens livres (Openverse). */
@Composable
fun FreeGallery(vm: LauncherViewModel, m: ChatMsg) {
    val ctx = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var open by remember { mutableStateOf<FreeImage?>(null) }
    LazyRow(
        Modifier.padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(end = 12.dp)
    ) {
        items(m.gallery) { img -> ImageBox(img.thumb, 0.8f, Modifier.size(width = 130.dp, height = 162.dp)) { open = img } }
    }
    m.prompt?.let { p ->
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MiniAction("🎨 Gerar com IA") { vm.generateImage(p) }
            MiniAction("⚑ Denunciar") { pt.lumin.launcher.Safety.report(ctx, "imagens encontradas", "Pesquisa: $p\n" + m.gallery.joinToString("\n") { it.thumb }) }
        }
    }
    open?.let { img ->
        AlertDialog(
            onDismissRequest = { open = null },
            containerColor = Surface1,
            title = { Text(img.title.ifBlank { "Imagem livre" }, color = Color.White, fontSize = 16.sp) },
            text = {
                Column {
                    ImageBox(img.url.ifBlank { img.thumb }, 1f, Modifier.fillMaxWidth())
                    Spacer(Modifier.size(8.dp))
                    Text("${img.creator.ifBlank { "Autor desconhecido" }} · ${img.license}", color = TextDim, fontSize = 12.sp)
                    Text("Respeita a licença e cita o autor se publicares.", color = TextDim, fontSize = 11.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    open = null
                    scope.launch {
                        val f = withContext(Dispatchers.IO) { ImageSearch.fetch(ctx, img.url.ifBlank { img.thumb }) ?: ImageSearch.fetch(ctx, img.thumb) }
                        if (f != null) ImageGen.share(ctx, f)
                        else Toast.makeText(ctx, "Não consegui descarregar a imagem", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("Partilhar", color = Accent) }
            },
            dismissButton = {
                TextButton(onClick = { if (img.page.startsWith("http")) openWeb(ctx, vm, img.page, "Origem"); open = null }) { Text("Ver origem", color = TextDim) }
            }
        )
    }
}

@Composable
fun MiniAction(label: String, onClick: () -> Unit) {
    Text(
        label, color = Color.White, fontSize = 12.sp,
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Surface2)
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
            .clickable { onClick() }.padding(horizontal = 10.dp, vertical = 6.dp)
    )
}

/** Barra de contextos para gerar imagens. */
@Composable
fun StyleBar(selected: ImgStyle?, festive: Boolean = false, onPick: (ImgStyle?) -> Unit) {
    val list = remember(festive) {
        val xmas = listOf(ImgStyle.NATAL, ImgStyle.POSTAL)
        if (festive) listOf(ImgStyle.AUTO) + xmas + (ImgStyle.entries - xmas - ImgStyle.AUTO) else ImgStyle.entries.toList()
    }
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items(list) { st ->
            val on = (selected ?: ImgStyle.AUTO) == st
            Text(
                "${st.emoji} ${st.label}", fontSize = 12.sp,
                color = if (on) Color.Black else Color.White,
                modifier = Modifier.clip(CircleShape)
                    .background(if (on) Accent else Surface2)
                    .clickable { onPick(if (st == ImgStyle.AUTO) null else st) }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            )
        }
    }
}


/** Cartão do motor de imagem local: instalar, progresso, ligar/desligar. */
@Composable
fun ImageEngineCard(vm: LauncherViewModel, compact: Boolean = true) {
    val ctx = LocalContext.current
    val st by vm.imageEngine.state.collectAsStateWithLifecycle()
    val useLocal by vm.useLocalImages.collectAsStateWithLifecycle()
    val ram = remember { pt.lumin.launcher.Device.ramGb(ctx) }
    var confirmDelete by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = if (compact) 12.dp else 0.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(listOf(Surface1, Surface2)))
            .border(1.dp, Gold.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("📱", fontSize = 20.sp)
            Spacer(Modifier.size(8.dp))
            Column(Modifier.weight(1f)) {
                Text("Motor de imagem local", color = Color.White, fontSize = 14.sp)
                Text("Stable Diffusion no teu telemóvel · ilimitado e privado", color = TextDim, fontSize = 11.sp)
            }
            Text("EXCLUSIVO", color = Gold, fontSize = 9.sp, fontFamily = Mono)
        }
        Spacer(Modifier.size(8.dp))
        when (val s = st) {
            EngineState.Missing, is EngineState.Error -> {
                if (s is EngineState.Error) Text(s.msg, color = Coral, fontSize = 12.sp)
                Text(
                    "Descarrega ~1,9 GB (precisa de ~4 GB livres). Cada imagem demora 20–90 s." +
                        if (ram < 5.5) "\n⚠️ O teu telemóvel tem %.0f GB de RAM — pode ser lento ou não funcionar.".format(ram) else "",
                    color = TextDim, fontSize = 12.sp
                )
                Spacer(Modifier.size(6.dp))
                MiniAction("⬇ Instalar motor local (Wi-Fi)") { vm.imageEngine.download() }
            }
            is EngineState.Downloading -> {
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { s.progress }, color = Gold, trackColor = Surface2, modifier = Modifier.fillMaxWidth()
                )
                Text("A descarregar · ${s.mb} / ${s.totalMb} MB", color = TextDim, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
            }
            is EngineState.Installing -> {
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { s.progress }, color = Accent, trackColor = Surface2, modifier = Modifier.fillMaxWidth()
                )
                Text("A instalar… ${(s.progress * 100).toInt()}%", color = TextDim, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
            }
            EngineState.Ready -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (useLocal) "Ativo: as imagens são feitas no telemóvel" else "Desligado: a usar a nuvem (mais rápido)",
                    color = TextDim, fontSize = 12.sp, modifier = Modifier.weight(1f))
                androidx.compose.material3.Switch(
                    checked = useLocal, onCheckedChange = { vm.setUseLocalImages(it) },
                    colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = Gold, checkedThumbColor = Color.Black)
                )
            }
        }
        if (!compact && (st is EngineState.Ready || st is EngineState.Downloading)) {
            Text("Remover motor", color = TextDim, fontSize = 11.sp,
                modifier = Modifier.padding(top = 6.dp).clickable { confirmDelete = true })
        }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false }, containerColor = Surface1,
        title = { Text("Remover o motor local?", color = Color.White) },
        text = { Text("Liberta ~1,9 GB. Podes voltar a instalar quando quiseres.", color = TextDim) },
        confirmButton = { TextButton(onClick = { vm.imageEngine.delete(); confirmDelete = false }) { Text("Remover", color = Coral) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar", color = TextDim) } }
    )
}

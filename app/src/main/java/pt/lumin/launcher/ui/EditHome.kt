package pt.lumin.launcher.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pt.lumin.launcher.AppEntry
import pt.lumin.launcher.Catalog
import pt.lumin.launcher.HomeStore
import pt.lumin.launcher.LauncherViewModel
import pt.lumin.launcher.norm

/** Editar o ecrã principal: escolher, ordenar e personalizar os atalhos. */
@Composable
fun EditHomeScreen(vm: LauncherViewModel) {
    val ctx = LocalContext.current
    val keys by vm.homeItems.collectAsStateWithLifecycle()
    val apps by vm.apps.collectAsStateWithLifecycle()
    val rev by vm.homeRev.collectAsStateWithLifecycle()
    val entries = remember(keys, apps, rev) { keys.map { k -> k to HomeStore.resolve(ctx, listOf(k), apps).firstOrNull() } }
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize()) {
        TopBar("Ecrã principal", onBack = { vm.back() }) {
            Text("Repor", color = TextDim, fontSize = 13.sp,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { vm.resetHome() }.padding(10.dp))
        }
        Text(
            "Escolhe até ${HomeStore.MAX} atalhos. Toca num para mudar o ícone ou o nome.",
            color = TextDim, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 18.dp)
        )
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(entries, key = { it.first }) { (key, e) ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Surface1)
                        .clickable { editing = key }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (e != null) Image(e.icon, null, Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)))
                    else Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(Surface2))
                    Spacer(Modifier.size(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(e?.label ?: "App removida", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (key.startsWith("svc:")) "Serviço LUMIN" else "App", color = TextDim, fontSize = 11.sp)
                    }
                    SmallBtn("↑") { vm.moveHome(key, -1) }
                    SmallBtn("↓") { vm.moveHome(key, 1) }
                    SmallBtn("✕", Coral) { vm.removeFromHome(key) }
                }
            }
            if (keys.size < HomeStore.MAX) item {
                Text(
                    "+ Adicionar atalho", color = Color.Black, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Accent)
                        .clickable { adding = true }.padding(16.dp)
                )
            }
        }
    }
    if (adding) AddShortcutDialog(vm, apps, keys) { adding = false }
    editing?.let { k -> IconEditDialog(vm, k) { editing = null } }
}

@Composable
private fun SmallBtn(label: String, color: Color = Color.White, onClick: () -> Unit) {
    Text(
        label, color = color, fontSize = 16.sp,
        modifier = Modifier.padding(start = 4.dp).size(36.dp).clip(CircleShape).background(Surface2)
            .clickable { onClick() }.padding(top = 6.dp),
        textAlign = androidx.compose.ui.text.style.TextAlign.Center
    )
}

@Composable
private fun AddShortcutDialog(vm: LauncherViewModel, apps: List<AppEntry>, current: List<String>, onDone: () -> Unit) {
    var q by remember { mutableStateOf("") }
    val services = Catalog.all.filter { !it.soon && "svc:${it.id}" !in current }
    val list = apps.filter { it.key !in current && (q.isBlank() || norm(it.label).contains(norm(q))) }
    AlertDialog(
        onDismissRequest = onDone, containerColor = Surface1,
        title = { Text("Adicionar ao ecrã principal", color = Color.White, fontSize = 17.sp) },
        text = {
            Column {
                SearchField(q, { q = it }, "Procurar app…", Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    if (q.isBlank()) {
                        item { Text("SERVIÇOS LUMIN", color = Gold, fontSize = 10.sp, fontFamily = Mono, modifier = Modifier.padding(vertical = 6.dp)) }
                        items(services, key = { "s" + it.id }) { s ->
                            PickRow(s.emoji, s.name) { vm.addToHome("svc:${s.id}"); onDone() }
                        }
                        item { Text("APPS", color = Gold, fontSize = 10.sp, fontFamily = Mono, modifier = Modifier.padding(vertical = 6.dp)) }
                    }
                    items(list, key = { it.key }) { a ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { vm.addToHome(a.key); onDone() }.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Image(a.icon, null, Modifier.size(34.dp))
                            Spacer(Modifier.size(10.dp))
                            Text(a.label, color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDone) { Text("Fechar", color = TextDim) } }
    )
}

@Composable
private fun PickRow(emoji: String, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onClick() }.padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(Surface2), contentAlignment = Alignment.Center) { Text(emoji, fontSize = 18.sp) }
        Spacer(Modifier.size(10.dp))
        Text(label, color = Color.White, fontSize = 14.sp)
    }
}

/** Mudar ícone (emoji, foto da galeria ou original) e nome de um atalho/app. */
@Composable
fun IconEditDialog(vm: LauncherViewModel, key: String, onDone: () -> Unit) {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(HomeStore.label(ctx, key) ?: "") }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) { vm.setIconImage(key, uri); onDone() }
    }
    AlertDialog(
        onDismissRequest = onDone, containerColor = Surface1,
        title = { Text("Personalizar", color = Color.White, fontSize = 17.sp) },
        text = {
            Column {
                OutlinedTextField(
                    name, { name = it }, label = { Text("Nome (vazio = original)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = Accent)
                )
                Spacer(Modifier.height(12.dp))
                Text("ÍCONE", color = Gold, fontSize = 10.sp, fontFamily = Mono)
                Spacer(Modifier.height(6.dp))
                LazyVerticalGrid(GridCells.Fixed(6), Modifier.heightIn(max = 240.dp)) {
                    items(HomeStore.EMOJIS.size) { i ->
                        val e = HomeStore.EMOJIS[i]
                        Box(
                            Modifier.padding(3.dp).size(40.dp).clip(RoundedCornerShape(12.dp)).background(Surface2)
                                .clickable {
                                    vm.setIconEmoji(key, e)
                                    vm.setCustomLabel(key, name.ifBlank { null })
                                    onDone()
                                },
                            contentAlignment = Alignment.Center
                        ) { Text(e, fontSize = 20.sp) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MiniAction("🖼️ Foto da galeria") {
                        vm.setCustomLabel(key, name.ifBlank { null })
                        pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                    MiniAction("↺ Original") { vm.resetCustom(key); onDone() }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.setCustomLabel(key, name.ifBlank { null }); onDone() }) { Text("Guardar", color = Accent) }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancelar", color = TextDim) } }
    )
}

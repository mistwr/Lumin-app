package pt.lumin.launcher.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pt.lumin.launcher.Actions
import pt.lumin.launcher.AppEntry
import pt.lumin.launcher.AppRepo
import pt.lumin.launcher.BrainState
import pt.lumin.launcher.Catalog
import pt.lumin.launcher.LauncherViewModel
import pt.lumin.launcher.Screen
import pt.lumin.launcher.hasPerm
import pt.lumin.launcher.norm
import pt.lumin.launcher.start
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val PT = Locale("pt", "PT")

private fun shortTime(ms: Long): String {
    val now = Calendar.getInstance()
    val then = Calendar.getInstance().apply { timeInMillis = ms }
    val sameDay = now.get(Calendar.YEAR) == then.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
    return SimpleDateFormat(if (sameDay) "HH:mm" else "d MMM", PT).format(Date(ms))
}

// ---------------- Gaveta de apps ----------------

@Composable
fun DrawerScreen(vm: LauncherViewModel) {
    val ctx = LocalContext.current
    val apps by vm.apps.collectAsStateWithLifecycle()
    val look = LocalLook.current
    var q by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<AppEntry?>(null) }
    var editing by remember { mutableStateOf<String?>(null) }
    val cats = remember(apps) {
        val present = apps.groupBy { it.category }
        pt.lumin.launcher.Categories.order.filter { present.containsKey(it) }.map { it to present[it]!!.size } +
            present.keys.filter { it !in pt.lumin.launcher.Categories.order }.map { it to present[it]!!.size }
    }
    val top = remember(apps) {
        val keys = AppRepo.mostUsed(ctx, look.columns)
        keys.mapNotNull { k -> apps.firstOrNull { it.key == k } }
    }
    val list = remember(apps, q, cat) {
        apps.filter { (cat == null || it.category == cat) && (q.isBlank() || norm(it.label).contains(norm(q))) }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar("Apps (${apps.size})", onBack = { vm.back() }) {
            TextButton(onClick = { vm.go(Screen.Customize) }) { Text("Personalizar", color = Accent) }
        }
        SearchField(
            q, { q = it }, "Procurar apps…", Modifier.padding(horizontal = 14.dp),
            leading = Icons.Filled.Search,
            onSubmit = { list.firstOrNull()?.let { a -> AppRepo.launch(ctx, a) } }
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                androidx.compose.material3.FilterChip(
                    selected = cat == null, onClick = { cat = null }, label = { Text("Todas") },
                    colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Accent, selectedLabelColor = Color.Black, labelColor = Color.White)
                )
            }
            items(cats) { (c, n) ->
                androidx.compose.material3.FilterChip(
                    selected = cat == c, onClick = { cat = if (cat == c) null else c }, label = { Text("$c · $n") },
                    colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Accent, selectedLabelColor = Color.Black, labelColor = Color.White)
                )
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(look.columns),
            contentPadding = PaddingValues(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            if (q.isBlank() && cat == null && top.isNotEmpty()) {
                item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }, key = "top_h") {
                    Text("⭐ MAIS USADAS", color = Gold, fontSize = 10.sp, fontFamily = Mono, letterSpacing = 2.sp,
                        modifier = Modifier.padding(start = 6.dp, top = 2.dp, bottom = 4.dp))
                }
                items(top, key = { "top_" + it.key }) { a ->
                    Box(contentAlignment = Alignment.Center) {
                        AppIcon(a, size = if (look.columns >= 5) 46.dp else 54.dp, onLongClick = { selected = a }) { AppRepo.launch(ctx, a) }
                    }
                }
                item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }, key = "top_div") {
                    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 6.dp).height(1.dp).background(Color.White.copy(alpha = 0.08f)))
                }
            }
            items(list, key = { it.key }) { a ->
                Box(contentAlignment = Alignment.Center) {
                    AppIcon(a, size = if (look.columns >= 5) 46.dp else 54.dp, onLongClick = { selected = a }) { AppRepo.launch(ctx, a) }
                }
            }
        }
    }

    editing?.let { k -> IconEditDialog(vm, k) { editing = null } }
    selected?.let { a ->
        AlertDialog(
            onDismissRequest = { selected = null },
            icon = { Image(a.icon, null, Modifier.size(48.dp)) },
            title = { Text(a.label) },
            text = { Text(a.category + " · " + a.pkg, color = TextDim, fontSize = 12.sp) },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    val onHome = a.key in vm.homeItems.collectAsStateWithLifecycle().value
                    TextButton(onClick = { if (onHome) vm.removeFromHome(a.key) else vm.addToHome(a.key); selected = null }) {
                        Text(if (onHome) "Tirar do ecrã principal" else "⭐ Pôr no ecrã principal")
                    }
                    TextButton(onClick = { editing = a.key; selected = null }) { Text("🎨 Mudar ícone ou nome") }
                    TextButton(onClick = { vm.setHidden(a, true); selected = null }) { Text("Esconder da gaveta") }
                    TextButton(onClick = { AppRepo.details(ctx, a.pkg); selected = null }) { Text("Info da app") }
                    TextButton(onClick = { AppRepo.uninstall(ctx, a.pkg); selected = null }) { Text("Desinstalar", color = Color(0xFFFF8A8A)) }
                }
            },
            containerColor = Surface1
        )
    }
}

// ---------------- Telefone ----------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DialerScreen(vm: LauncherViewModel) {
    val ctx = LocalContext.current
    var number by remember { mutableStateOf("") }
    val contacts by vm.contacts.collectAsStateWithLifecycle()
    var pending by remember { mutableStateOf<String?>(null) }
    var aiCall by remember { mutableStateOf(false) }

    val callPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        pending?.let { n -> Actions.call(ctx, n) }
        pending = null
    }
    val contactsPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) vm.loadContacts()
    }
    LaunchedEffect(Unit) {
        if (hasPerm(ctx, Manifest.permission.READ_CONTACTS)) vm.loadContacts()
        else contactsPerm.launch(Manifest.permission.READ_CONTACTS)
    }

    fun call(n: String) {
        if (n.isBlank()) return
        if (hasPerm(ctx, Manifest.permission.CALL_PHONE)) Actions.call(ctx, n)
        else { pending = n; callPerm.launch(Manifest.permission.CALL_PHONE) }
    }

    val digits = number.filter { it.isDigit() }
    val suggestions = remember(contacts, digits) {
        if (digits.length < 2) emptyList()
        else contacts.filter { it.number.filter { c -> c.isDigit() }.contains(digits) }.take(4)
    }

    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        TopBar("Telefone", onBack = { vm.back() }) {
            TextButton(onClick = { vm.go(Screen.Contacts) }) { Text("Contactos", color = Accent) }
        }
        Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp)) {
            suggestions.forEach { c ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .clickable { call(c.number) }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Avatar(c.name, 34.dp)
                    Spacer(Modifier.size(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.name, color = Color.White, fontSize = 15.sp)
                        Text(c.number, color = TextDim, fontSize = 12.sp)
                    }
                    Icon(Icons.Filled.Call, null, tint = Accent)
                }
            }
        }
        Text(
            number.ifEmpty { " " }, color = Color.White, fontSize = 34.sp, fontFamily = Mono,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 20.dp)
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 6.dp)) {
            MiniAction("🤖 Falar com o LUMIN") { vm.go(Screen.VoiceCall) }
            MiniAction("🎧 A IA liga por ti") { aiCall = true }
        }
        val keys = listOf(
            "1" to "", "2" to "ABC", "3" to "DEF",
            "4" to "GHI", "5" to "JKL", "6" to "MNO",
            "7" to "PQRS", "8" to "TUV", "9" to "WXYZ",
            "*" to "", "0" to "+", "#" to ""
        )
        keys.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(22.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                row.forEach { (k, sub) ->
                    Column(
                        Modifier.size(74.dp).clip(CircleShape).background(Surface1)
                            .combinedClickable(
                                onClick = { number += k },
                                onLongClick = { if (k == "0") number += "+" else number += k }
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(k, color = Color.White, fontSize = 28.sp)
                        if (sub.isNotEmpty()) Text(sub, color = TextDim, fontSize = 9.sp, letterSpacing = 1.sp)
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(vertical = 18.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { if (number.isNotBlank()) Actions.sms(ctx, number) }) {
                Icon(Icons.Filled.Email, "SMS", tint = TextDim)
            }
            Box(
                Modifier.size(72.dp).clip(CircleShape).background(Color(0xFF2ECC71)).clickable { call(number) },
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Filled.Call, "Ligar", tint = Color.White, modifier = Modifier.size(32.dp)) }
            Box(
                Modifier.size(48.dp).clip(CircleShape)
                    .combinedClickable(onClick = { number = number.dropLast(1) }, onLongClick = { number = "" }),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Filled.Clear, "Apagar", tint = TextDim) }
        }
    }
    if (aiCall) AiCallDialog(number, contacts.firstOrNull { c -> digits.length >= 6 && c.number.filter { it.isDigit() }.endsWith(digits.takeLast(9)) }?.name.orEmpty()) { aiCall = false }
}

// ---------------- Contactos ----------------

@Composable
fun ContactsScreen(vm: LauncherViewModel) {
    val ctx = LocalContext.current
    val contacts by vm.contacts.collectAsStateWithLifecycle()
    var q by remember { mutableStateOf("") }
    var granted by remember { mutableStateOf(hasPerm(ctx, Manifest.permission.READ_CONTACTS)) }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        if (ok) vm.loadContacts()
    }
    LaunchedEffect(Unit) {
        if (granted) vm.loadContacts() else perm.launch(Manifest.permission.READ_CONTACTS)
    }
    val list = remember(contacts, q) {
        if (q.isBlank()) contacts
        else contacts.filter { norm(it.name).contains(norm(q)) || it.number.filter { c -> c.isDigit() }.contains(q.filter { c -> c.isDigit() }.ifEmpty { "§" }) }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar("Contactos (${contacts.size})", onBack = { vm.back() }) {
            IconButton(onClick = { start(ctx, Intent(Intent.ACTION_INSERT, android.provider.ContactsContract.Contacts.CONTENT_URI)) }) {
                Icon(Icons.Filled.Add, "Novo contacto", tint = Accent)
            }
        }
        if (!granted) {
            PermissionHint("Preciso de acesso aos contactos para os mostrar aqui.") { perm.launch(Manifest.permission.READ_CONTACTS) }
            return
        }
        SearchField(q, { q = it }, "Procurar nome ou número…", Modifier.padding(horizontal = 14.dp), leading = Icons.Filled.Search)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(10.dp)) {
            items(list, key = { it.name + it.number }) { c ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .clickable { Actions.call(ctx, c.number) }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Avatar(c.name)
                    Spacer(Modifier.size(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.name, color = Color.White, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(c.number, color = TextDim, fontSize = 13.sp)
                    }
                    IconButton(onClick = { Actions.sms(ctx, c.number) }) { Icon(Icons.Filled.Email, "SMS", tint = TextDim) }
                    IconButton(onClick = { Actions.call(ctx, c.number) }) { Icon(Icons.Filled.Call, "Ligar", tint = Accent) }
                }
            }
        }
    }
}

@Composable
private fun PermissionHint(text: String, onGrant: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text, color = TextDim, fontSize = 14.sp)
        Spacer(Modifier.height(12.dp))
        Button(onClick = onGrant, colors = ButtonDefaults.buttonColors(containerColor = Accent)) {
            Text("Dar acesso", color = Color.Black)
        }
    }
}

// ---------------- Mensagens ----------------

@Composable
fun MessagesScreen(vm: LauncherViewModel) {
    val ctx = LocalContext.current
    if (!pt.lumin.launcher.BuildConfig.SMS_READ) {
        // Versão Play: abre a app de mensagens do sistema
        LaunchedEffect(Unit) {
            runCatching {
                ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_MAIN)
                    .addCategory(android.content.Intent.CATEGORY_APP_MESSAGING)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure {
                runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
            vm.back()
        }
        return
    }
    val threads by vm.threads.collectAsStateWithLifecycle()
    var granted by remember { mutableStateOf(hasPerm(ctx, Manifest.permission.READ_SMS)) }
    var q by remember { mutableStateOf("") }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        granted = res[Manifest.permission.READ_SMS] == true
        if (granted) vm.loadThreads()
    }
    LaunchedEffect(Unit) {
        if (granted) vm.loadThreads()
        else perm.launch(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.READ_CONTACTS))
    }
    val list = remember(threads, q) {
        if (q.isBlank()) threads else threads.filter { norm(it.name).contains(norm(q)) || norm(it.last.body).contains(norm(q)) }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TopBar("Mensagens", onBack = { vm.back() }) {
                IconButton(onClick = { vm.loadThreads() }) { Icon(Icons.Filled.Refresh, "Atualizar", tint = TextDim) }
            }
            if (!granted) {
                PermissionHint("Preciso de acesso às SMS para mostrar as tuas conversas.") {
                    perm.launch(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.READ_CONTACTS))
                }
                return@Column
            }
            SearchField(q, { q = it }, "Procurar conversas…", Modifier.padding(horizontal = 14.dp), leading = Icons.Filled.Search)
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(10.dp, 10.dp, 10.dp, 90.dp)) {
                items(list, key = { it.key }) { t ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .clickable { vm.go(Screen.Thread(t.key)) }.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Avatar(t.name)
                        Spacer(Modifier.size(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(t.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                (if (t.last.incoming) "" else "Tu: ") + t.last.body,
                                color = TextDim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(shortTime(t.last.date), color = TextDim, fontSize = 11.sp)
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = { start(ctx, Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"))) },
            containerColor = Accent,
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp)
        ) { Icon(Icons.Filled.Add, "Nova mensagem", tint = Color.Black) }
    }
}

@Composable
fun ThreadScreen(vm: LauncherViewModel, key: String) {
    val ctx = LocalContext.current
    val threads by vm.threads.collectAsStateWithLifecycle()
    val brain by vm.brain.state.collectAsStateWithLifecycle()
    val thinking by vm.thinking.collectAsStateWithLifecycle()
    val thread = threads.firstOrNull { it.key == key }
    var text by remember { mutableStateOf("") }
    var hint by remember { mutableStateOf<String?>(null) }

    if (thread == null) {
        TopBar("Conversa", onBack = { vm.back() })
        return
    }
    Column(Modifier.fillMaxSize()) {
        TopBar(thread.name, onBack = { vm.back() }) {
            IconButton(onClick = { Actions.call(ctx, thread.address) }) { Icon(Icons.Filled.Call, "Ligar", tint = Accent) }
        }
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            reverseLayout = true,
            contentPadding = PaddingValues(12.dp)
        ) {
            items(thread.messages.reversed()) { m ->
                Bubble(m.body, fromMe = !m.incoming, meta = shortTime(m.date))
            }
        }
        hint?.let { Text(it, color = TextDim, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp)) }
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = {
                if (brain !is BrainState.Ready) { hint = "Ativa o cérebro LUMIN para ele sugerir respostas."; return@IconButton }
                hint = "O LUMIN está a pensar numa resposta…"
                vm.suggestReply(thread) { r -> if (r.isNotBlank()) text = r; hint = null }
            }, enabled = !thinking) { Icon(Icons.Filled.Star, "LUMIN sugere", tint = Accent) }
            SearchField(
                text, { text = it }, "Escrever mensagem…", Modifier.weight(1f),
                imeAction = ImeAction.Send,
                onSubmit = { if (it.isNotBlank()) { Actions.sms(ctx, thread.address, it); text = "" } }
            )
            IconButton(onClick = { if (text.isNotBlank()) { Actions.sms(ctx, thread.address, text); text = "" } }) {
                Icon(Icons.AutoMirrored.Filled.Send, "Enviar", tint = Accent)
            }
        }
    }
}

@Composable
private fun Bubble(text: String, fromMe: Boolean, meta: String? = null) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = if (fromMe) Arrangement.End else Arrangement.Start
    ) {
        Column(
            Modifier
                .widthIn(max = 300.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 18.dp, topEnd = 18.dp,
                        bottomStart = if (fromMe) 18.dp else 4.dp,
                        bottomEnd = if (fromMe) 4.dp else 18.dp
                    )
                )
                .background(if (fromMe) Accent else Surface2)
                .padding(horizontal = 14.dp, vertical = 9.dp)
        ) {
            Text(text, color = if (fromMe) Color.Black else Color.White, fontSize = 15.sp)
            if (meta != null) Text(
                meta, color = if (fromMe) Color.Black.copy(alpha = 0.55f) else TextDim, fontSize = 10.sp,
                modifier = Modifier.align(Alignment.End)
            )
        }
    }
}

// ---------------- Chat LUMIN ----------------

@Composable
fun ChatScreen(vm: LauncherViewModel) {
    val msgs by vm.chat.collectAsStateWithLifecycle()
    val brain by vm.brain.state.collectAsStateWithLifecycle()
    val thinking by vm.thinking.collectAsStateWithLifecycle()
    val model by vm.brain.model.collectAsStateWithLifecycle()
    val speak by vm.speakReplies.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    var text by remember { mutableStateOf("") }
    var picker by remember { mutableStateOf(false) }
    var drawMode by remember { mutableStateOf(false) }
    val imgStyle by vm.imgStyle.collectAsStateWithLifecycle()
    val natalOn by vm.natal.collectAsStateWithLifecycle()
    var attachMenu by remember { mutableStateOf(false) }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) { vm.attachUri(uri, text); text = "" }
    }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { vm.attachUri(uri, text); text = "" }
    }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp ->
        if (bmp != null) { vm.attachUri(pt.lumin.launcher.Attach.saveCamera(ctx, bmp), text); text = "" }
    }
    val listState = rememberLazyListState()
    val listen = rememberVoiceInput { t -> vm.ask(t, viaVoice = true) }
    val auto by vm.autoListen.collectAsStateWithLifecycle()
    LaunchedEffect(auto) {
        if (auto) {
            vm.autoListen.value = false
            listen()
        }
    }

    LaunchedEffect(msgs.size, msgs.lastOrNull()?.text?.length) {
        if (msgs.isNotEmpty()) listState.scrollToItem(msgs.size - 1)
    }

    Column(Modifier.fillMaxSize()) {
        TopBar("LUMIN", onBack = { vm.back() }) {
            Text(
                when (brain) {
                    BrainState.Ready -> if (thinking) "a pensar…" else if (vm.aiMode == "local") "${model.name} · local" else "☁️ online"
                    is BrainState.Downloading -> "a instalar…"
                    else -> if (thinking) "a pensar…" else "☁️ online"
                },
                color = if (brain == BrainState.Ready) Accent else TextDim, fontSize = 12.sp,
                modifier = Modifier.clickable { picker = true }.padding(end = 2.dp)
            )
            Text(
                "📞", fontSize = 18.sp,
                modifier = Modifier.clip(CircleShape).clickable { vm.go(Screen.VoiceCall) }.padding(8.dp)
            )
            Text(
                if (speak) "🔊" else "🔇", fontSize = 18.sp,
                modifier = Modifier.clip(CircleShape).clickable {
                    vm.speakReplies.value = !speak
                    if (speak) vm.speaker.stop()
                }.padding(8.dp)
            )
            IconButton(onClick = { vm.clearChat() }) { Icon(Icons.Filled.Refresh, "Nova conversa", tint = TextDim) }
            IconButton(onClick = { picker = true }) { Icon(Icons.Filled.Settings, "Cérebro", tint = TextDim) }
        }
        if (brain is BrainState.Downloading || brain is BrainState.Error) {
            Box(Modifier.padding(horizontal = 14.dp)) {
                BrainCard(brain) { spec -> vm.brain.startDownload(spec ?: model) }
            }
        } else if (brain !is BrainState.Ready) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("☁️ IA online ligada · pesquisa, imagens e apps", color = TextDim, fontSize = 11.sp, modifier = Modifier.weight(1f))
                Text("Instalar modo offline", color = Accent, fontSize = 11.sp, modifier = Modifier.clickable { picker = true }.padding(6.dp))
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(12.dp)
        ) {
            itemsIndexed(msgs) { _, m ->
                if (m.fromUser) {
                    UserImage(m)
                    Bubble(m.text, fromMe = true)
                } else Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
                    LuminOrb(28.dp, active = thinking && m === msgs.last()) {}
                    Spacer(Modifier.size(8.dp))
                    Column(Modifier.weight(1f)) {
                        Bubble(m.text, fromMe = false)
                        if (m.text.length > 20 && m.image == null && m.gallery.isEmpty() && m !== msgs.first()) Text(
                            "⚑ Denunciar", color = TextDim, fontSize = 11.sp,
                            modifier = Modifier.padding(start = 4.dp, top = 2.dp).clip(RoundedCornerShape(8.dp))
                                .clickable { pt.lumin.launcher.Safety.report(ctx, "resposta do assistente", m.text) }.padding(4.dp)
                        )
                        if (m.image != null && m.generated) GeneratedImage(vm, m)
                        if (m.gallery.isNotEmpty()) FreeGallery(vm, m)
                        if (m.retry && m.prompt != null) Row(Modifier.padding(top = 6.dp)) {
                            MiniAction("🔄 Tentar outra vez") { vm.generateImage(m.prompt, echoUser = false, forced = m.style) }
                        }
                        m.serviceId?.let { Catalog.byId(it) }?.let { s ->
                            Pill("${s.emoji} ${s.name} →") { openService(ctx, vm, s) }
                        }
                    }
                }
            }
        }
        if (msgs.size <= 1) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val ideas = if (natalOn) pt.lumin.launcher.Festive.ideas else listOf("Gera um wallpaper de Porto ao pôr do sol", "Quero pagar menos de luz", "Procura imagens de praias dos Açores", "Cria um logo para uma padaria", "Dá-me 3 ideias para o jantar")
                items(ideas) { i -> Pill(i) { vm.ask(i) } }
            }
        }
        if (drawMode) {
            Spacer(Modifier.height(6.dp))
            ImageEngineCard(vm)
            StyleBar(imgStyle, festive = natalOn) { vm.imgStyle.value = it }
        }
        val send: (String) -> Unit = { t ->
            if (t.isNotBlank()) { if (drawMode) vm.generateImage(t) else vm.ask(t) }
            text = ""
        }
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box {
                Text(
                    "📎", fontSize = 20.sp,
                    modifier = Modifier.clip(CircleShape).clickable(enabled = !thinking) { attachMenu = true }.padding(8.dp)
                )
                androidx.compose.material3.DropdownMenu(expanded = attachMenu, onDismissRequest = { attachMenu = false }) {
                    androidx.compose.material3.DropdownMenuItem(text = { Text("🖼️  Foto da galeria") }, onClick = { attachMenu = false; pickImage.launch("image/*") })
                    androidx.compose.material3.DropdownMenuItem(text = { Text("📷  Tirar foto") }, onClick = { attachMenu = false; takePhoto.launch(null) })
                    androidx.compose.material3.DropdownMenuItem(text = { Text("📄  PDF, fatura ou texto") }, onClick = {
                        attachMenu = false
                        pickFile.launch(arrayOf("application/pdf", "image/*", "text/*", "application/json"))
                    })
                }
            }
            Text(
                "🎨", fontSize = 20.sp,
                modifier = Modifier.clip(CircleShape).background(if (drawMode) Accent.copy(alpha = 0.35f) else Color.Transparent)
                    .clickable { drawMode = !drawMode }.padding(8.dp)
            )
            SearchField(
                text, { text = it }, if (drawMode) "Descreve a imagem…" else "Fala com o LUMIN…", Modifier.weight(1f),
                imeAction = ImeAction.Send,
                onSubmit = { send(it) }
            )
            Spacer(Modifier.size(6.dp))
            if (text.isBlank() && !thinking) {
                MicButton { listen() }
                return@Row
            }
            Box(
                Modifier.size(50.dp).clip(CircleShape)
                    .background(if (thinking) Surface2 else Accent)
                    .clickable(enabled = !thinking) { send(text) },
                contentAlignment = Alignment.Center
            ) { Icon(Icons.AutoMirrored.Filled.Send, "Enviar", tint = if (thinking) TextDim else Color.Black) }
        }
    }

    if (picker) {
        val cloudFirst by vm.cloudFirst.collectAsStateWithLifecycle()
        val apiKey by vm.apiKey.collectAsStateWithLifecycle()
        ModelPicker(
            current = model, cloudFirst = cloudFirst, onCloudFirst = { vm.setCloudFirst(it) },
            apiKey = apiKey, onApiKey = { vm.setApiKey(it) },
            onPick = { m ->
                picker = false
                if (!(m.id == model.id && brain == BrainState.Ready)) vm.brain.startDownload(m)
            },
            onDelete = { vm.brain.deleteModel(); picker = false },
            onDismiss = { picker = false }
        )
    }
}

package com.adveriumlab.replify.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adveriumlab.replify.data.AiSession
import com.adveriumlab.replify.data.Api
import com.adveriumlab.replify.data.CuItem
import com.adveriumlab.replify.data.CuStatus
import com.adveriumlab.replify.data.CuTask
import com.adveriumlab.replify.data.CuThread
import com.adveriumlab.replify.data.CuTree
import kotlinx.coroutines.launch
import java.time.OffsetDateTime

private val CU = Color(0xFF7B68EE)
private val CU_TINT = Color(0xFFF1EEFF)

private fun statusColor(hex: String?): Color = try {
    if (hex.isNullOrBlank()) Color(0xFF8E8E93) else Color(android.graphics.Color.parseColor(if (hex.startsWith("#")) hex else "#$hex"))
} catch (_: Exception) { Color(0xFF8E8E93) }

private fun whenText(iso: String?): String = iso?.let { runCatching { shortTime(OffsetDateTime.parse(it)) }.getOrNull() } ?: ""

// ------------------------------------------------------------ ClickUp home: the sidebar (Spaces and Channels)

@Composable
fun ClickUpHomeScreen(api: Api, nav: Nav, openMenu: () -> Unit) {
    var workspace by remember { mutableStateOf<String?>(null) }
    var checked by remember { mutableStateOf(false) }
    var tree by remember { mutableStateOf<CuTree?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    val open = remember { mutableStateListOf<String>() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(reload) {
        error = null
        try {
            workspace = api.clickUpWorkspace()
            checked = true
            if (workspace != null) tree = api.clickUpTree()
        } catch (e: Exception) { error = e.message; checked = true }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(Icons.Filled.Menu, "Open menu", openMenu) {
            if (workspace != null) IconButton(onClick = { reload++ }) { Icon(Icons.Filled.Refresh, contentDescription = "Refresh", tint = P.blue) }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            BigTitle("ClickUp", workspace?.let { "Workspace: $it" } ?: "Your tasks, comments and chat, with AI replies")
            error?.let { ErrorBox(it) { reload++ } }
            if (!checked) Loading()
            else if (workspace == null) ConnectClickUp(api) { reload++ }
            else {
                val t = tree
                if (t == null) Loading() else {
                    SectionTitle("Spaces")
                    Group {
                        if (t.spaces.isEmpty()) RowItem("No Spaces in this Workspace")
                        t.spaces.forEachIndexed { i, s ->
                            if (i > 0) Line()
                            val sOpen = s.id in open
                            RowItem(s.name, "${s.folders.size} folders · ${s.lists.size + s.folders.sumOf { it.lists.size }} lists",
                                lead = { Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(CU), contentAlignment = Alignment.Center) {
                                    Text(s.name.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold)
                                } },
                                trail = { Text(if (sOpen) "▾" else "▸", color = P.sub, fontSize = 18.sp) },
                                onClick = { if (sOpen) open.remove(s.id) else open.add(s.id) })
                            if (sOpen) {
                                s.folders.forEach { f ->
                                    val fOpen = f.id in open
                                    Text((if (fOpen) "▾  " else "▸  ") + f.name, Modifier.fillMaxWidth()
                                        .clickable { if (fOpen) open.remove(f.id) else open.add(f.id) }
                                        .padding(start = 40.dp, top = 10.dp, bottom = 10.dp, end = 16.dp), color = P.text, fontSize = 15.5.sp)
                                    if (fOpen) f.lists.forEach { l ->
                                        Text("☰  " + l.name + (l.tasks?.let { "  ·  $it" } ?: ""), Modifier.fillMaxWidth()
                                            .clickable { nav.go(Screen.ClickUpList(l.id, l.name)) }
                                            .padding(start = 64.dp, top = 9.dp, bottom = 9.dp, end = 16.dp), color = P.blue, fontSize = 15.sp)
                                    }
                                }
                                s.lists.forEach { l ->
                                    Text("☰  " + l.name + (l.tasks?.let { "  ·  $it" } ?: ""), Modifier.fillMaxWidth()
                                        .clickable { nav.go(Screen.ClickUpList(l.id, l.name)) }
                                        .padding(start = 40.dp, top = 9.dp, bottom = 9.dp, end = 16.dp), color = P.blue, fontSize = 15.sp)
                                }
                            }
                        }
                    }
                    SectionTitle("Channels")
                    t.channelsError?.let { InfoBox("Chat channels could not be loaded: $it") }
                    Group {
                        if (t.channels.isEmpty() && t.channelsError == null) RowItem("No chat channels")
                        t.channels.forEachIndexed { i, ch ->
                            if (i > 0) Line()
                            RowItem((if (ch.kind == "CHANNEL") "# " else "") + ch.name, ch.kind.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() },
                                onClick = { nav.go(Screen.ClickUpThread("channel", ch.id, ch.name)) })
                        }
                    }
                    Text("Disconnect ClickUp", Modifier.padding(16.dp).clickable {
                        scope.launch { try { api.disconnectClickUp(); tree = null; reload++ } catch (e: Exception) { error = e.message } }
                    }, color = P.red)
                }
            }
        }
    }
}

@Composable
private fun ConnectClickUp(api: Api, onDone: () -> Unit) {
    var token by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    SectionTitle("Connect ClickUp")
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("1. In ClickUp, tap your picture → Settings → Apps.\n2. Under API Token, tap Generate (or Copy).\n3. Paste it here. It starts with pk_.",
            color = P.sub, fontSize = 14.5.sp)
        Field(token, { token = it.trim(); error = null }, "ClickUp API token", password = true)
        error?.let { Text(it, color = P.red, fontSize = 14.sp) }
        PrimaryButton("Connect", modifier = Modifier.fillMaxWidth(), busy = busy, enabled = token.length >= 10, onClick = {
            busy = true
            scope.launch {
                try { api.connectClickUp(token); onDone() } catch (e: Exception) { error = e.message } finally { busy = false }
            }
        })
        Text("The token is stored encrypted on your server. Replify reads your tasks and chat, and writes only when you press Send.",
            color = P.sub, fontSize = 13.sp)
    }
}

// ------------------------------------------------------------ the tasks of one list

@Composable
fun ClickUpListScreen(api: Api, nav: Nav, listId: String, name: String) {
    var tasks by remember { mutableStateOf<List<CuTask>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) { try { tasks = api.clickUpTasks(listId); error = null } catch (e: Exception) { error = e.message } }
    Column(Modifier.fillMaxSize()) {
        TopBar(Icons.AutoMirrored.Filled.ArrowBack, "Back", { nav.back() }, name) {
            IconButton(onClick = { reload++ }) { Icon(Icons.Filled.Refresh, contentDescription = "Refresh", tint = P.blue) }
        }
        error?.let { ErrorBox(it) { reload++ } }
        val list = tasks
        if (list == null && error == null) Loading()
        if (list != null) LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            if (list.isEmpty()) item { Text("No tasks in this list.", Modifier.padding(16.dp), color = P.sub) }
            // Grouped by status, like ClickUp's list view.
            list.groupBy { it.status.ifBlank { "No status" } }.forEach { (st, group) ->
                item {
                    Row(Modifier.padding(start = 16.dp, top = 16.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.clip(RoundedCornerShape(6.dp)).background(statusColor(group.first().color)).padding(horizontal = 8.dp, vertical = 3.dp)) {
                            Text(st.uppercase(), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Text("  ${group.size}", color = P.sub, fontSize = 13.sp)
                    }
                }
                items(group, key = { it.id }) { t ->
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 3.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(P.card)
                        .clickable { nav.go(Screen.ClickUpThread("task", t.id, t.name)) }.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(statusColor(t.color)))
                            Text("  " + t.name, color = P.text, fontSize = 15.5.sp)
                        }
                        val meta = listOfNotNull(t.assignees.takeIf { it.isNotEmpty() }?.joinToString(", "), t.due?.let { "due " + whenText(it) })
                        if (meta.isNotEmpty()) Text(meta.joinToString(" · "), color = P.sub, fontSize = 13.sp, modifier = Modifier.padding(start = 18.dp, top = 2.dp))
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------ one task's comments, or one chat channel

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ClickUpThreadScreen(api: Api, nav: Nav, kind: String, refId: String, name: String, contactId: String?) {
    var thread by remember { mutableStateOf<CuThread?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var text by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var ai by remember { mutableStateOf<AiSession?>(null) }
    var aiBusy by remember { mutableStateOf(false) }
    var instruction by remember { mutableStateOf("") }
    var linking by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<String?>(null) }
    var showDetails by remember { mutableStateOf(false) }
    var statuses by remember { mutableStateOf<List<CuStatus>?>(null) }
    val selected = remember { mutableStateListOf<String>() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val context = LocalContext.current

    LaunchedEffect(reload) {
        try { thread = api.clickUpThread(kind, refId, name); error = null } catch (e: Exception) { error = e.message }
    }
    LaunchedEffect(thread?.items?.size) { thread?.items?.let { if (it.isNotEmpty()) listState.scrollToItem(it.size - 1) } }
    val clientId = contactId ?: thread?.clients?.firstOrNull()?.first

    fun askAi() {
        aiBusy = true; error = null
        scope.launch {
            try {
                ai = api.clickUpAi(kind, refId, name, selected.toList(), clientId)
                selected.clear()
            } catch (e: Exception) { error = e.message } finally { aiBusy = false }
        }
    }

    fun send(body: String) {
        sending = true
        scope.launch {
            try {
                api.clickUpSend(kind, refId, name, body, clientId)
                text = ""; ai = null; info = "Sent to ClickUp."
                reload++
            } catch (e: Exception) { error = e.message } finally { sending = false }
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(Icons.AutoMirrored.Filled.ArrowBack, "Back", { nav.back() }, (if (kind == "channel") "# " else "") + name) {
            IconButton(onClick = { linking = true }) { Icon(Icons.Filled.Person, contentDescription = "Link to a client", tint = P.blue) }
            IconButton(onClick = { reload++ }) { Icon(Icons.Filled.Refresh, contentDescription = "Refresh", tint = P.blue) }
        }
        val th = thread
        th?.task?.let { t ->
            Row(Modifier.padding(horizontal = 16.dp).clickable { showDetails = !showDetails }, verticalAlignment = Alignment.CenterVertically) {
                // Tap the status to change it in ClickUp.
                Box(Modifier.clip(RoundedCornerShape(6.dp)).background(statusColor(t.color)).clickable {
                    val lid = t.listId
                    if (lid != null) scope.launch {
                        try { statuses = api.clickUpStatuses(lid) } catch (e: Exception) { error = e.message }
                    }
                }.padding(horizontal = 8.dp, vertical = 3.dp)) {
                    Text(t.status.uppercase() + " ▾", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Text("  " + listOfNotNull(t.list, t.assignees.joinToString(", ").ifBlank { null }, t.due?.let { "due " + whenText(it) })
                    .joinToString(" · ") + if (t.description.isNotBlank()) (if (showDetails) "  ▾" else "  ▸ details") else "",
                    color = P.sub, fontSize = 13.sp)
            }
            if (showDetails && t.description.isNotBlank()) Text(t.description, Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                .heightIn(max = 200.dp).verticalScroll(rememberScrollState()), color = P.text, fontSize = 14.sp)
            if (t.subtasks.isNotEmpty()) {
                Text("Subtasks", Modifier.padding(start = 16.dp, top = 6.dp), color = P.sub, fontSize = 13.sp)
                t.subtasks.forEach { st ->
                    Row(Modifier.fillMaxWidth().clickable { nav.go(Screen.ClickUpThread("task", st.id, st.name, contactId)) }
                        .padding(horizontal = 16.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(9.dp).clip(RoundedCornerShape(3.dp)).background(statusColor(st.color)))
                        Text("  ${st.name}", color = P.blue, fontSize = 14.5.sp)
                        Text("  ${st.status}", color = P.sub, fontSize = 12.sp)
                    }
                }
            }
        }
        th?.clients?.takeIf { it.isNotEmpty() }?.let { cs ->
            Text("Client: " + cs.joinToString(", ") { it.second } + ". Comments also go to their chat.",
                Modifier.padding(horizontal = 16.dp, vertical = 4.dp), color = CU, fontSize = 13.sp)
        }
        error?.let { ErrorBox(it) { reload++ } }
        info?.let { InfoBox(it) }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (th == null && error == null) Loading()
            if (th != null) LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (th.items.isEmpty()) item { Text(if (kind == "task") "No comments yet." else "No messages yet.", color = P.sub) }
                items(th.items, key = { it.id }) { c ->
                    CuComment(c, c.id in selected,
                        onClick = { if (selected.isNotEmpty()) { if (c.id in selected) selected.remove(c.id) else if (selected.size < 10) selected.add(c.id) } },
                        onLongClick = { if (c.id !in selected && selected.size < 10) selected.add(c.id) })
                }
            }
        }
        // AI replies: Use (put in the box), Copy, or Send straight to ClickUp.
        ai?.let { s ->
            Column(Modifier.fillMaxWidth().background(CU_TINT).heightIn(max = 340.dp).verticalScroll(rememberScrollState()).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                s.explanation?.meaning?.takeIf { it.isNotBlank() }?.let { Text(it, color = P.sub, fontSize = 13.5.sp) }
                if (s.error != null) Text(s.error, color = P.red)
                s.replies.forEach { r ->
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White).padding(10.dp)) {
                        Text(r.label, color = CU, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        Text(r.text, color = P.text, fontSize = 15.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(top = 4.dp)) {
                            Text("Use", color = P.blue, modifier = Modifier.clickable { text = r.text; ai = null }.padding(vertical = 6.dp))
                            Text("Copy", color = P.blue, modifier = Modifier.clickable { copySecret(context, "reply", r.text); info = "Copied." }.padding(vertical = 6.dp))
                            Text("Send", color = CU, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable(enabled = !sending) { send(r.text) }.padding(vertical = 6.dp))
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(instruction, { instruction = it }, Modifier.weight(1f), placeholder = { Text("Change it: shorter, add the price…") },
                        singleLine = true)
                    TextButton(enabled = instruction.isNotBlank() && !aiBusy, onClick = {
                        aiBusy = true
                        scope.launch {
                            try { ai = api.writeReplies(s.id, null, s.moodId, instruction.trim()); instruction = "" }
                            catch (e: Exception) { error = e.message } finally { aiBusy = false }
                        }
                    }) { Text(if (aiBusy) "…" else "Write again", color = CU) }
                }
                Text("Close", color = P.sub, modifier = Modifier.clickable { ai = null }.padding(4.dp))
            }
        }
        Column(Modifier.fillMaxWidth().background(P.card).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().heightIn(max = 160.dp),
                placeholder = { Text(if (kind == "task") "Comment on this task" else "Message #$name") })
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                SoftButton(when {
                    aiBusy -> "Writing…"
                    selected.isEmpty() -> "AI reply"
                    else -> "AI reply to ${selected.size}"
                }, { askAi() }, enabled = !aiBusy && th != null)
                if (text.isNotBlank()) SoftButton("Copy", { copySecret(context, "reply", text); info = "Copied." })
                Spacer(Modifier.weight(1f))
                PrimaryButton(if (sending) "Sending…" else "Send", { send(text.trim()) }, enabled = text.isNotBlank() && !sending)
            }
            if (selected.isEmpty()) Text("Press and hold comments to choose which ones the AI answers.", color = P.sub, fontSize = 12.5.sp)
        }
    }

    statuses?.let { list ->
        AlertDialog(
            onDismissRequest = { statuses = null },
            title = { Text("Change status") },
            text = {
                Column {
                    list.forEach { st ->
                        Row(Modifier.fillMaxWidth().clickable {
                            statuses = null
                            scope.launch {
                                try { api.clickUpSetStatus(refId, st.name); info = "Status changed to ${st.name}."; reload++ }
                                catch (e: Exception) { error = e.message }
                            }
                        }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(statusColor(st.color)))
                            Text("  " + st.name.uppercase(), color = P.text, fontSize = 15.sp)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { statuses = null }) { Text("Close", color = P.sub) } },
        )
    }

    if (linking) {
        AlertDialog(
            onDismissRequest = { linking = false },
            title = { Text("Link to a client") },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    Text("Comments here will also show in the client's chat (ClickUp tab), and AI replies will know them.", color = P.sub, fontSize = 13.5.sp)
                    ContactPicker(api, nav) { c ->
                        linking = false
                        scope.launch {
                            try { api.linkClickUp(c.id, kind, refId, name); info = "Linked to ${c.name}."; reload++ }
                            catch (e: Exception) { error = e.message }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { linking = false }) { Text("Close", color = P.sub) } },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CuComment(c: CuItem, isSelected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    // ClickUp style: every comment on the left with the writer's initial, name and time.
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
        .then(if (isSelected) Modifier.border(2.5.dp, P.blue, RoundedCornerShape(12.dp)) else Modifier)
        .background(if (c.me) CU_TINT else Color.White)
        .combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(10.dp)) {
        Box(Modifier.size(32.dp).clip(RoundedCornerShape(50)).background(if (c.me) CU else Color(0xFF5F6B7A)), contentAlignment = Alignment.Center) {
            Text(c.userName.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (c.me) "You" else c.userName, color = P.text, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp)
                Text("  " + whenText(c.at) + if (isSelected) " · chosen" else "", color = P.sub, fontSize = 12.sp)
            }
            Text(c.text, color = P.text, fontSize = 15.sp)
        }
    }
}

package com.adveriumlab.replify.ui

import android.app.DatePickerDialog
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adveriumlab.replify.data.AiSession
import com.adveriumlab.replify.data.Api
import com.adveriumlab.replify.data.CuItem
import com.adveriumlab.replify.data.CuMember
import com.adveriumlab.replify.data.CuPerson
import com.adveriumlab.replify.data.CuStatus
import com.adveriumlab.replify.data.CuTask
import com.adveriumlab.replify.data.CuThread
import com.adveriumlab.replify.data.CuTree
import com.adveriumlab.replify.data.CuWorkspace
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

/* ClickUp inside Replify, laid out like ClickUp: a Workspace switcher, Spaces → Folders → Lists, Channels and
   direct messages, a List or Board view per list, and tasks with status, assignees, due date, priority,
   description, subtasks and comments. AI replies can be copied or sent; nothing is sent until you press Send. */

private val CU = Color(0xFF7B68EE)
private val SPACE_COLORS = listOf(0xFF7B68EE, 0xFF0AB4FF, 0xFFF9BE33, 0xFFEE5E99, 0xFF1DB954, 0xFFFF7800)
private val PRIORITIES = listOf(Triple(1, "Urgent", "#f50000"), Triple(2, "High", "#f8ae00"), Triple(3, "Normal", "#6fddff"), Triple(4, "Low", "#9aa0a6"))

private fun hexColor(hex: String?, fallback: Color = Color(0xFF87909E)): Color = try {
    if (hex.isNullOrBlank()) fallback else Color(android.graphics.Color.parseColor(if (hex.startsWith("#")) hex else "#$hex"))
} catch (_: Exception) { fallback }

private fun whenText(iso: String?): String = iso?.let { runCatching { shortTime(OffsetDateTime.parse(it)) }.getOrNull() } ?: ""

private fun dueText(iso: String?): Pair<String, Boolean>? {
    val d = iso?.let { runCatching { OffsetDateTime.parse(it).local().toLocalDate() }.getOrNull() } ?: return null
    val today = LocalDate.now()
    val label = when (d) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        today.minusDays(1) -> "Yesterday"
        else -> d.format(DateTimeFormatter.ofPattern(if (d.year == today.year) "MMM d" else "MMM d, yy"))
    }
    return label to d.isBefore(today)
}

private fun personColor(name: String, hex: String? = null): Color =
    if (!hex.isNullOrBlank()) hexColor(hex) else Color(SPACE_COLORS[name.sumOf { it.code } % SPACE_COLORS.size])

@Composable
private fun CuAvatar(name: String, initials: String? = null, color: String? = null, size: Int = 24) {
    Box(Modifier.size(size.dp).clip(RoundedCornerShape(50)).background(personColor(name, color)), contentAlignment = Alignment.Center) {
        Text((initials?.ifBlank { null } ?: name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1) }).uppercase(),
            color = Color.White, fontSize = (size * 0.4f).sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun StatusPill(name: String, color: String?, onClick: (() -> Unit)? = null) {
    val c = hexColor(color)
    Row(Modifier.clip(RoundedCornerShape(6.dp)).background(c.copy(alpha = 0.18f))
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).clip(RoundedCornerShape(50)).border(2.dp, c, RoundedCornerShape(50)))
        Text("  " + name.ifBlank { "no status" }.uppercase(), color = P.text, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        if (onClick != null) Icon(Lu.down, contentDescription = null, tint = P.sub, modifier = Modifier.padding(start = 4.dp).size(14.dp))
    }
}

@Composable
private fun MetaChip(icon: ImageVector, text: String, tint: Color = P.sub, textColor: Color = P.sub, onClick: (() -> Unit)? = null) {
    Row(Modifier.clip(RoundedCornerShape(6.dp)).border(1.dp, P.line, RoundedCornerShape(6.dp))
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .padding(horizontal = 6.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
        Text(" $text", color = textColor, fontSize = 12.sp)
    }
}

// ------------------------------------------------------------ ClickUp home: Workspace switcher, Spaces, Channels

@Composable
fun ClickUpHomeScreen(api: Api, nav: Nav, openMenu: () -> Unit) {
    var workspace by remember { mutableStateOf<String?>(null) }
    var checked by remember { mutableStateOf(false) }
    var tree by remember { mutableStateOf<CuTree?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var switching by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    val closed = remember { mutableStateListOf<String>() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(reload) {
        error = null
        try {
            workspace = api.clickUpWorkspace()
            checked = true
            tree = if (workspace != null) api.clickUpTree() else null
        } catch (e: Exception) { error = e.message; checked = true }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(Lu.menu, "Open menu", openMenu, "ClickUp") {
            if (workspace != null) IconButton(onClick = { reload++ }) { Icon(Lu.refresh, contentDescription = "Refresh", tint = P.blue) }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            error?.let { ErrorBox(it) { reload++ } }
            if (!checked) Loading()
            else if (workspace == null || adding) {
                BigTitle(if (adding) "Add a ClickUp account" else "ClickUp", "Tasks, comments and chat, with AI replies")
                ConnectClickUp(api, onCancel = if (adding) ({ adding = false }) else null) { adding = false; reload++ }
            } else {
                val t = tree
                if (t == null) Loading() else {
                    // Workspace switcher, like the button at the top of ClickUp's sidebar.
                    Row(Modifier.padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(P.card)
                        .clickable { switching = true }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)).background(CU), contentAlignment = Alignment.Center) {
                            Text(t.teamName.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        }
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(t.teamName, color = P.text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (t.workspaces.size > 1) "${t.workspaces.size} Workspaces · tap to switch" else "Tap to add another ClickUp account",
                                color = P.sub, fontSize = 13.sp)
                        }
                        Icon(Lu.switch, contentDescription = "Switch Workspace", tint = P.sub)
                    }
                    SectionTitle("Spaces")
                    Group {
                        if (t.spaces.isEmpty()) RowItem("No Spaces in this Workspace")
                        t.spaces.forEachIndexed { i, s ->
                            if (i > 0) Line()
                            val sOpen = s.id !in closed
                            RowItem(s.name, "${s.lists.size + s.folders.sumOf { it.lists.size }} lists",
                                lead = { Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(hexColor(s.color, Color(SPACE_COLORS[i % SPACE_COLORS.size]))),
                                    contentAlignment = Alignment.Center) { Text(s.name.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold) } },
                                trail = { Icon(if (sOpen) Lu.down else Lu.next, contentDescription = null, tint = P.sub) },
                                onClick = { if (sOpen) closed.add(s.id) else closed.remove(s.id) })
                            if (sOpen) {
                                s.folders.forEach { f ->
                                    val fOpen = f.id !in closed
                                    NavLine(Lu.folder, f.name, 40, P.text) { if (fOpen) closed.add(f.id) else closed.remove(f.id) }
                                    if (fOpen) f.lists.forEach { l -> NavLine(Lu.list, l.name, 64, P.text, l.tasks) { nav.go(Screen.ClickUpList(l.id, l.name)) } }
                                }
                                s.lists.forEach { l -> NavLine(Lu.list, l.name, 40, P.text, l.tasks) { nav.go(Screen.ClickUpList(l.id, l.name)) } }
                            }
                        }
                    }
                    val chans = t.channels.filter { it.kind == "CHANNEL" }
                    val dms = t.channels.filter { it.kind != "CHANNEL" }
                    SectionTitle("Channels")
                    t.channelsError?.let { InfoBox("Chat could not be loaded: $it") }
                    Group {
                        if (chans.isEmpty() && t.channelsError == null) RowItem("No channels")
                        chans.forEachIndexed { i, ch ->
                            if (i > 0) Line()
                            RowItem(ch.name, lead = { Icon(Lu.hash, contentDescription = null, tint = P.sub) },
                                onClick = { nav.go(Screen.ClickUpThread("channel", ch.id, ch.name)) })
                        }
                    }
                    if (dms.isNotEmpty()) {
                        SectionTitle("Direct messages")
                        Group {
                            dms.forEachIndexed { i, ch ->
                                if (i > 0) Line()
                                RowItem(ch.name, lead = { CuAvatar(ch.name, size = 28) }, onClick = { nav.go(Screen.ClickUpThread("channel", ch.id, ch.name)) })
                            }
                        }
                    }
                }
            }
        }
    }

    if (switching) {
        val ws = tree?.workspaces ?: emptyList()
        AlertDialog(
            onDismissRequest = { switching = false },
            title = { Text("Workspaces") },
            text = {
                Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState())) {
                    ws.forEach { w -> WorkspaceRow(w) {
                        switching = false
                        if (!w.active) scope.launch { try { api.openClickUpWorkspace(w.id); reload++ } catch (e: Exception) { error = e.message } }
                    } }
                    Line()
                    Row(Modifier.fillMaxWidth().clickable { switching = false; adding = true }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Lu.userPlus, contentDescription = null, tint = P.blue)
                        Text("  Add a ClickUp account", color = P.blue, fontSize = 15.sp)
                    }
                    ws.firstOrNull { it.active }?.let { cur ->
                        Row(Modifier.fillMaxWidth().clickable {
                            switching = false
                            scope.launch { try { api.removeClickUpWorkspace(cur.id); reload++ } catch (e: Exception) { error = e.message } }
                        }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Lu.trash, contentDescription = null, tint = P.red)
                            Text("  Remove \"${cur.teamName}\" from Replify", color = P.red, fontSize = 15.sp)
                        }
                    }
                    Text("Switching here also switches the web app. ClickUp itself is never changed by removing.", color = P.sub, fontSize = 12.5.sp)
                }
            },
            confirmButton = { TextButton(onClick = { switching = false }) { Text("Close", color = P.sub) } },
        )
    }
}

@Composable
private fun WorkspaceRow(w: CuWorkspace, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (w.active) P.purpleTint else Color.Transparent)
        .clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(28.dp).clip(RoundedCornerShape(7.dp)).background(CU), contentAlignment = Alignment.Center) {
            Text(w.teamName.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text(w.teamName, color = P.text, fontSize = 15.sp, fontWeight = if (w.active) FontWeight.SemiBold else FontWeight.Normal)
            Text(w.meName + if (w.last4.isNotBlank()) " · token …${w.last4}" else "", color = P.sub, fontSize = 12.5.sp)
        }
        if (w.active) Icon(Lu.check, contentDescription = "Open now", tint = CU)
    }
}

@Composable
private fun NavLine(icon: ImageVector, text: String, indent: Int, color: Color, count: Int? = null, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = indent.dp, top = 10.dp, bottom = 10.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = P.sub, modifier = Modifier.size(18.dp))
        Text("  $text", color = color, fontSize = 15.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (count != null && count > 0) Text("$count", color = P.sub, fontSize = 12.5.sp)
    }
}

@Composable
private fun ConnectClickUp(api: Api, onCancel: (() -> Unit)?, onDone: () -> Unit) {
    var token by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("1. In ClickUp, tap your picture → Settings → Apps.\n2. Under API Token, tap Generate (or Copy).\n3. Paste it here. It starts with pk_.\n\nEvery Workspace this token can open is added. For another ClickUp account, sign in there and add its token too.",
            color = P.sub, fontSize = 14.5.sp)
        Field(token, { token = it.trim(); error = null }, "ClickUp API token", password = true)
        error?.let { Text(it, color = P.red, fontSize = 14.sp) }
        PrimaryButton("Connect", modifier = Modifier.fillMaxWidth(), busy = busy, enabled = token.length >= 10, onClick = {
            busy = true
            scope.launch {
                try { api.connectClickUp(token); onDone() } catch (e: Exception) { error = e.message } finally { busy = false }
            }
        })
        if (onCancel != null) SoftButton("Cancel", onCancel, modifier = Modifier.fillMaxWidth())
        Text("The token is stored encrypted on your server. Replify writes to ClickUp only when you press Add, Send or change a task.",
            color = P.sub, fontSize = 13.sp)
    }
}

// ------------------------------------------------------------ one list: List view or Board view

@Composable
fun ClickUpListScreen(api: Api, nav: Nav, listId: String, name: String) {
    var tasks by remember { mutableStateOf<List<CuTask>?>(null) }
    var statuses by remember { mutableStateOf<List<CuStatus>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var board by remember { mutableStateOf(true) }
    var addTo by remember { mutableStateOf<String?>(null) }       // status of the column where a task is being added
    var moving by remember { mutableStateOf<CuTask?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(reload) {
        try {
            tasks = api.clickUpTasks(listId)
            statuses = runCatching { api.clickUpStatuses(listId) }.getOrDefault(statuses)
            error = null
        } catch (e: Exception) { error = e.message }
    }
    Column(Modifier.fillMaxSize()) {
        TopBar(Lu.back, "Back", { nav.back() }, name) {
            IconButton(onClick = { addTo = statuses.firstOrNull()?.name ?: "" }) { Icon(Lu.add, contentDescription = "Add task", tint = P.blue) }
            IconButton(onClick = { reload++ }) { Icon(Lu.refresh, contentDescription = "Refresh", tint = P.blue) }
        }
        Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ViewTab(Lu.list, "List", !board) { board = false }
            ViewTab(Lu.kanban, "Board", board) { board = true }
        }
        error?.let { ErrorBox(it) { reload++ } }
        info?.let { InfoBox(it) }
        val list = tasks
        if (list == null && error == null) Loading()
        if (list != null) {
            val top = list.filter { it.parent == null }
            val order = (statuses.map { it.name } + top.map { it.status }).distinct()
            val colorOf = statuses.associate { it.name to it.color } + top.associate { it.status to it.color }.filterKeys { k -> statuses.none { it.name == k } }
            if (board) {
                Row(Modifier.fillMaxSize().horizontalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    order.forEach { st ->
                        val cards = top.filter { it.status == st }
                        val c = hexColor(colorOf[st])
                        Column(Modifier.width(272.dp).clip(RoundedCornerShape(12.dp)).background(c.copy(alpha = 0.09f))
                            .verticalScroll(rememberScrollState()).padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                StatusPill(st, colorOf[st])
                                Text("  ${cards.size}", color = P.sub, fontSize = 13.sp)
                            }
                            cards.forEach { t -> TaskCard(t, list.count { it.parent == t.id }, onOpen = { nav.go(Screen.ClickUpThread("task", t.id, t.name)) }, onMove = { moving = t }) }
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { addTo = st }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Lu.add, contentDescription = null, tint = P.sub, modifier = Modifier.size(16.dp))
                                Text("  Add Task", color = P.sub, fontSize = 14.sp)
                            }
                        }
                    }
                }
            } else LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                if (top.isEmpty()) item { Text("No tasks in this list.", Modifier.padding(16.dp), color = P.sub) }
                order.forEach { st ->
                    val group = top.filter { it.status == st }
                    item(key = "h_$st") {
                        Row(Modifier.padding(start = 16.dp, top = 16.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            StatusPill(st, colorOf[st])
                            Text("  ${group.size}", color = P.sub, fontSize = 13.sp)
                            Spacer(Modifier.weight(1f))
                            Text("+ Add", color = P.blue, fontSize = 14.sp, modifier = Modifier.clickable { addTo = st }.padding(horizontal = 16.dp, vertical = 4.dp))
                        }
                    }
                    items(group, key = { it.id }) { t ->
                        Box(Modifier.padding(horizontal = 16.dp, vertical = 3.dp)) {
                            TaskCard(t, list.count { it.parent == t.id }, onOpen = { nav.go(Screen.ClickUpThread("task", t.id, t.name)) }, onMove = { moving = t })
                        }
                    }
                }
            }
        }
    }

    addTo?.let { st ->
        var title by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { addTo = null },
            title = { Text("New task" + if (st.isNotBlank()) " in ${st.uppercase()}" else "") },
            text = { OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), placeholder = { Text("Task name") }, singleLine = true) },
            confirmButton = {
                TextButton(enabled = title.isNotBlank(), onClick = {
                    val n = title.trim(); addTo = null
                    scope.launch {
                        try { api.clickUpCreateTask(listId, n, st.ifBlank { null }); info = "Task added."; reload++ } catch (e: Exception) { error = e.message }
                    }
                }) { Text("Add", color = CU) }
            },
            dismissButton = { TextButton(onClick = { addTo = null }) { Text("Cancel", color = P.sub) } },
        )
    }
    moving?.let { t ->
        StatusDialog(statuses, t.status, onDismiss = { moving = null }) { st ->
            moving = null
            scope.launch {
                try { api.clickUpEditTask(t.id, JSONObject().put("status", st)); info = "Moved to ${st.uppercase()}."; reload++ } catch (e: Exception) { error = e.message }
            }
        }
    }
}

@Composable
private fun ViewTab(icon: ImageVector, text: String, on: Boolean, onClick: () -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(9.dp)).background(if (on) P.purpleTint else P.card).clickable(onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = if (on) CU else P.sub, modifier = Modifier.size(16.dp))
        Text("  $text", color = if (on) CU else P.sub, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@OptIn(ExperimentalFoundationApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun TaskCard(t: CuTask, subtasks: Int, onOpen: () -> Unit, onMove: () -> Unit) {
    // Tap opens the task; press and hold moves it to another status (like dragging a card in ClickUp).
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(P.card).border(1.dp, P.line, RoundedCornerShape(10.dp))
        .combinedClickable(onClick = onOpen, onLongClick = onMove).padding(11.dp)) {
        if (t.tags.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.padding(bottom = 6.dp)) {
            t.tags.take(3).forEach { Text(it, color = P.purple, fontSize = 11.5.sp, modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(P.purpleTint).padding(horizontal = 6.dp, vertical = 1.dp)) }
        }
        Text(t.name, color = P.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        androidx.compose.foundation.layout.FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (t.people.isNotEmpty()) Row { t.people.take(3).forEach { p -> CuAvatar(p.name, p.initials, p.color, 22) } }
            dueText(t.due)?.let { (label, late) ->
                val red = late && !t.closed
                MetaChip(Lu.calendar, label, tint = if (red) P.red else P.sub, textColor = if (red) P.red else P.sub)
            }
            t.priority?.let { MetaChip(Lu.flag, it.name, tint = hexColor(it.color)) }
            if (subtasks > 0) MetaChip(Lu.subtask, "$subtasks")
            if (t.comments > 0) MetaChip(Lu.comment, "${t.comments}")
        }
    }
}

@Composable
private fun StatusDialog(statuses: List<CuStatus>, current: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Status") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                if (statuses.isEmpty()) Text("Loading statuses…", color = P.sub)
                statuses.forEach { st ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(if (st.name == current) P.purpleTint else Color.Transparent)
                        .clickable { onPick(st.name) }.padding(vertical = 10.dp, horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        StatusPill(st.name, st.color)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = P.sub) } },
    )
}

// ------------------------------------------------------------ one task (details + activity), or one chat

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
    var showDetails by remember { mutableStateOf(true) }
    var statuses by remember { mutableStateOf<List<CuStatus>?>(null) }
    var members by remember { mutableStateOf<List<CuMember>?>(null) }
    var priorityOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<String?>(null) }      // "name", "description" or "subtask"
    val selected = remember { mutableStateListOf<String>() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val context = LocalContext.current

    LaunchedEffect(reload) {
        try { thread = api.clickUpThread(kind, refId, name); error = null } catch (e: Exception) { error = e.message }
    }
    LaunchedEffect(thread?.items?.size) { thread?.items?.let { if (it.isNotEmpty()) listState.scrollToItem(it.size - 1) } }
    val clientId = contactId ?: thread?.clients?.firstOrNull()?.first

    fun change(changes: JSONObject, done: String) {
        scope.launch {
            try { api.clickUpEditTask(refId, changes); info = done; reload++ } catch (e: Exception) { error = e.message }
        }
    }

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
        TopBar(Lu.back, "Back", { nav.back() }, if (kind == "channel") "# $name" else name) {
            IconButton(onClick = { linking = true }) { Icon(Lu.person, contentDescription = "Link to a client", tint = P.blue) }
            IconButton(onClick = { reload++ }) { Icon(Lu.refresh, contentDescription = "Refresh", tint = P.blue) }
        }
        val th = thread
        th?.task?.let { t ->
            Column(Modifier.fillMaxWidth().heightIn(max = 380.dp).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t.list ?: "", color = P.sub, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Text(if (showDetails) "Hide details" else "Show details", color = P.blue, fontSize = 13.sp,
                        modifier = Modifier.clickable { showDetails = !showDetails }.padding(4.dp))
                }
                Row(Modifier.clickable { editing = "name" }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(t.name, color = P.text, fontSize = 21.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Icon(Lu.edit, contentDescription = "Rename", tint = P.sub, modifier = Modifier.size(16.dp))
                }
                if (showDetails) {
                    Prop(Lu.checkCircle, "Status") {
                        StatusPill(t.status, t.color) {
                            val lid = t.listId
                            if (lid != null) scope.launch { try { statuses = api.clickUpStatuses(lid) } catch (e: Exception) { error = e.message } }
                        }
                    }
                    Prop(Lu.users, "Assignees") {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            t.people.forEach { p -> PersonChip(p) { change(JSONObject().put("remove_assignees", org.json.JSONArray().put(p.id.toLongOrNull() ?: 0L)), "${p.name} removed.") } }
                            MetaChip(Lu.userPlus, "Add") { scope.launch { try { members = api.clickUpMembers() } catch (e: Exception) { error = e.message } } }
                        }
                    }
                    Prop(Lu.calendar, "Due date") {
                        val due = dueText(t.due)
                        MetaChip(Lu.calendar, due?.first ?: "Empty", tint = if (due?.second == true && !t.closed) P.red else P.sub,
                            textColor = if (due == null) P.sub else P.text) {
                            val d = t.due?.let { runCatching { OffsetDateTime.parse(it).local().toLocalDate() }.getOrNull() } ?: LocalDate.now()
                            DatePickerDialog(context, { _, y, m, day ->
                                change(JSONObject().put("due", "%04d-%02d-%02dT09:00:00".format(y, m + 1, day)), "Due date saved.")
                            }, d.year, d.monthValue - 1, d.dayOfMonth).show()
                        }
                        if (t.due != null) Text("  Clear", color = P.sub, fontSize = 13.sp,
                            modifier = Modifier.clickable { change(JSONObject().put("clear_due", true), "Due date cleared.") }.padding(6.dp))
                    }
                    Prop(Lu.flag, "Priority") {
                        val pr = t.priority
                        MetaChip(Lu.flag, pr?.name ?: "Empty", tint = if (pr != null) hexColor(pr.color) else P.sub, textColor = if (pr != null) P.text else P.sub) { priorityOpen = true }
                    }
                    if (t.tags.isNotEmpty()) Prop(Lu.tag, "Tags") { Text(t.tags.joinToString(", "), color = P.purple, fontSize = 13.5.sp) }
                    Text("Description", color = P.sub, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
                    Text(t.description.ifBlank { "Add a description" }, color = if (t.description.isBlank()) P.sub else P.text, fontSize = 14.5.sp,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { editing = "description" }.padding(vertical = 6.dp))
                    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Subtasks · ${t.subtasks.size}", color = P.sub, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text("+ Add subtask", color = P.blue, fontSize = 13.5.sp, modifier = Modifier.clickable { editing = "subtask" }.padding(4.dp))
                    }
                    t.subtasks.forEach { st ->
                        Row(Modifier.fillMaxWidth().clickable { nav.go(Screen.ClickUpThread("task", st.id, st.name, contactId)) }
                            .padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(9.dp).clip(RoundedCornerShape(3.dp)).background(hexColor(st.color)))
                            Text("  ${st.name}", color = P.text, fontSize = 14.5.sp, modifier = Modifier.weight(1f))
                            StatusPill(st.status, st.color)
                        }
                    }
                }
            }
            Line()
        }
        th?.clients?.takeIf { it.isNotEmpty() }?.let { cs ->
            Text("Client: " + cs.joinToString(", ") { it.second } + ". Comments also go to their chat.",
                Modifier.padding(horizontal = 16.dp, vertical = 4.dp), color = CU, fontSize = 13.sp)
        }
        error?.let { ErrorBox(it) { reload++ } }
        info?.let { InfoBox(it) }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (th == null && error == null) Loading()
            if (th != null) LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (th.items.isEmpty()) item { Text(if (kind == "task") "No comments yet." else "No messages yet.", color = P.sub, modifier = Modifier.padding(4.dp)) }
                items(th.items, key = { it.id }) { c ->
                    CuComment(c, c.id in selected,
                        onClick = { if (selected.isNotEmpty()) { if (c.id in selected) selected.remove(c.id) else if (selected.size < 10) selected.add(c.id) } },
                        onLongClick = { if (c.id !in selected && selected.size < 10) selected.add(c.id) })
                }
            }
        }
        // AI replies: Use (put in the box), Copy, or Send straight to ClickUp.
        ai?.let { s ->
            Column(Modifier.fillMaxWidth().background(P.purpleTint).heightIn(max = 340.dp).verticalScroll(rememberScrollState()).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Lu.sparkles, contentDescription = null, tint = CU, modifier = Modifier.size(18.dp))
                    Text("  AI replies", color = P.text, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    IconButton(onClick = { ai = null }) { Icon(Lu.close, contentDescription = "Close", tint = P.sub) }
                }
                s.explanation?.meaning?.takeIf { it.isNotBlank() }?.let { Text(it, color = P.sub, fontSize = 13.5.sp) }
                if (s.error != null) Text(s.error, color = P.red)
                s.replies.forEach { r ->
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(P.card).padding(10.dp)) {
                        Text(r.label, color = CU, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        Text(r.text, color = P.text, fontSize = 15.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                            MetaChip(Lu.edit, "Use", tint = P.blue, textColor = P.blue) { text = r.text; ai = null }
                            MetaChip(Lu.copy, "Copy", tint = P.blue, textColor = P.blue) { copySecret(context, "reply", r.text); info = "Copied." }
                            MetaChip(Lu.send, "Send", tint = CU, textColor = CU) { if (!sending) send(r.text) }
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
            }
        }
        Column(Modifier.fillMaxWidth().background(P.card).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().heightIn(max = 160.dp),
                placeholder = { Text(if (kind == "task") "Write a comment…" else "Message $name…") })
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
        StatusDialog(list, thread?.task?.status ?: "", onDismiss = { statuses = null }) { st ->
            statuses = null
            change(JSONObject().put("status", st), "Status changed to ${st.uppercase()}.")
        }
    }

    members?.let { ms ->
        val have = thread?.task?.people?.map { it.id }?.toSet() ?: emptySet()
        AlertDialog(
            onDismissRequest = { members = null },
            title = { Text("Assign to") },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    ms.filter { it.id !in have }.forEach { m ->
                        Row(Modifier.fillMaxWidth().clickable {
                            members = null
                            change(JSONObject().put("add_assignees", org.json.JSONArray().put(m.id.toLongOrNull() ?: 0L)), "${m.name} assigned.")
                        }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            CuAvatar(m.name, size = 28)
                            Text("  " + m.name + if (m.me) " (you)" else "", color = P.text, fontSize = 15.sp)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { members = null }) { Text("Close", color = P.sub) } },
        )
    }

    if (priorityOpen) {
        AlertDialog(
            onDismissRequest = { priorityOpen = false },
            title = { Text("Priority") },
            text = {
                Column {
                    PRIORITIES.forEach { (n, label, color) ->
                        Row(Modifier.fillMaxWidth().clickable { priorityOpen = false; change(JSONObject().put("priority", n), "Priority saved.") }
                            .padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Lu.flag, contentDescription = null, tint = hexColor(color))
                            Text("  $label", color = P.text, fontSize = 15.sp)
                        }
                    }
                    Row(Modifier.fillMaxWidth().clickable { priorityOpen = false; change(JSONObject().put("priority", 0), "Priority cleared.") }
                        .padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Lu.close, contentDescription = null, tint = P.sub)
                        Text("  Clear", color = P.sub, fontSize = 15.sp)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { priorityOpen = false }) { Text("Close", color = P.sub) } },
        )
    }

    editing?.let { what ->
        val t = thread?.task
        var value by remember(what) { mutableStateOf(when (what) { "name" -> t?.name ?: ""; "description" -> t?.description ?: ""; else -> "" }) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(when (what) { "name" -> "Task name"; "description" -> "Description"; else -> "New subtask" }) },
            text = {
                OutlinedTextField(value, { value = it }, Modifier.fillMaxWidth().heightIn(min = if (what == "description") 160.dp else 56.dp),
                    singleLine = what != "description")
            },
            confirmButton = {
                TextButton(enabled = what == "description" || value.isNotBlank(), onClick = {
                    editing = null
                    when (what) {
                        "name" -> change(JSONObject().put("name", value.trim()), "Name saved.")
                        "description" -> change(JSONObject().put("description", value), "Description saved.")
                        else -> {
                            val lid = t?.listId
                            if (lid != null) scope.launch {
                                try { api.clickUpCreateTask(lid, value.trim(), parent = refId); info = "Subtask added."; reload++ } catch (e: Exception) { error = e.message }
                            }
                        }
                    }
                }) { Text(if (what == "subtask") "Add" else "Save", color = CU) }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel", color = P.sub) } },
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

@Composable
private fun Prop(icon: ImageVector, label: String, value: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.width(112.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = P.sub, modifier = Modifier.size(16.dp))
            Text("  $label", color = P.sub, fontSize = 13.5.sp)
        }
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) { value() }
    }
}

@Composable
private fun PersonChip(p: CuPerson, onRemove: () -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(50)).border(1.dp, P.line, RoundedCornerShape(50)).clickable(onClick = onRemove)
        .padding(start = 2.dp, end = 8.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        CuAvatar(p.name, p.initials, p.color, 22)
        Text(" ${p.name}", color = P.text, fontSize = 13.sp)
        Icon(Lu.close, contentDescription = "Remove ${p.name}", tint = P.sub, modifier = Modifier.padding(start = 3.dp).size(13.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CuComment(c: CuItem, isSelected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    // ClickUp style: every comment on the left with the writer's picture, name and time.
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
        .then(if (isSelected) Modifier.border(2.dp, CU, RoundedCornerShape(12.dp)) else Modifier)
        .background(if (isSelected) P.purpleTint else Color.Transparent)
        .combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(8.dp)) {
        CuAvatar(if (c.me) "You" else c.userName, size = 32)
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

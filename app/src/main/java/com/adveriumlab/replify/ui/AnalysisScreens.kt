package com.adveriumlab.replify.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.adveriumlab.replify.data.Analysis
import com.adveriumlab.replify.data.Api
import com.adveriumlab.replify.data.AssistantChat
import com.adveriumlab.replify.data.Contact
import com.adveriumlab.replify.data.FoundMessage
import com.adveriumlab.replify.data.ReportFormat
import com.adveriumlab.replify.data.ReportItem
import com.adveriumlab.replify.data.Schedule
import com.adveriumlab.replify.data.TASK_KINDS
import com.adveriumlab.replify.data.TaskItem
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId

private fun copyText(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Replify", text))
    Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
}

private fun kindChip(kind: String): ChipKind = when (kind) {
    "promise" -> ChipKind.Purple
    "request" -> ChipKind.Amber
    else -> ChipKind.Plain
}

private fun dueText(t: TaskItem): String? {
    val due = t.dueAt ?: return null
    val late = !t.done && due.isBefore(OffsetDateTime.now())
    return (if (late) "Late · " else "Due ") + shortTime(due)
}

/** One task row with a tick box. Used on Tasks, Today and Client analysis. */
@Composable
fun TaskRow(t: TaskItem, showClient: Boolean, onToggle: () -> Unit, onOpen: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().let { if (onOpen != null) it.clickable(onClick = onOpen) else it }.padding(start = 4.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = t.done, onCheckedChange = { onToggle() }, colors = CheckboxDefaults.colors(checkedColor = P.green))
        Column(Modifier.weight(1f)) {
            Text(t.title, fontSize = 15.5.sp, color = if (t.done) P.sub else P.text)
            val parts = listOfNotNull(if (showClient) t.contactName else null, dueText(t), if (t.source == "ai") "found by AI" else null)
            if (parts.isNotEmpty()) Text(parts.joinToString(" · "), fontSize = 13.sp, color = P.sub)
        }
        Chip(TASK_KINDS[t.kind] ?: t.kind, kindChip(t.kind))
    }
}

// ------------------------------------------------------------ Tasks

@Composable
fun TasksScreen(api: Api, nav: Nav, openMenu: () -> Unit) {
    var tab by remember { mutableStateOf("open") }
    var kind by remember { mutableStateOf("all") }
    var list by remember { mutableStateOf<List<TaskItem>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<TaskItem?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(tab, reload) {
        error = null
        list = null
        try { list = api.tasks(tab) } catch (e: Exception) { error = e.message }
    }

    fun toggle(t: TaskItem) {
        scope.launch {
            try { api.setTaskDone(t.id, !t.done); reload++ } catch (e: Exception) { error = e.message }
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(Icons.Filled.Menu, "Open menu", openMenu) {
            IconButton(onClick = { reload++ }) { Icon(Icons.Filled.Refresh, contentDescription = "Refresh", tint = P.blue) }
            IconButton(onClick = { adding = true }) { Icon(Icons.Filled.Add, contentDescription = "Add task", tint = P.blue) }
        }
        BigTitle("Tasks", "Promises you made, requests from clients, and your to-dos")
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Pill("Open", tab == "open") { tab = "open" } }
            item { Pill("Done", tab == "done") { tab = "done" } }
            item { Spacer(Modifier.widthIn(min = 8.dp)) }
            item { Pill("All kinds", kind == "all") { kind = "all" } }
            items(TASK_KINDS.entries.toList()) { (k, label) -> Pill(label, kind == k) { kind = k } }
        }
        if (error != null) ErrorBox(error ?: "") { reload++ }
        val shown = list?.filter { kind == "all" || it.kind == kind }
        when {
            shown == null && error == null -> Loading()
            shown != null && shown.isEmpty() -> Column(Modifier.padding(top = 12.dp)) {
                InfoBox(if (tab == "open") "Nothing open. Open a client and tap \"Analyze\" — the AI finds promises and requests in the chat." else "No finished tasks yet.")
            }
            shown != null -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 12.dp)) {
                item {
                    Group {
                        shown.forEachIndexed { i, t ->
                            if (i > 0) Line()
                            TaskRow(t, showClient = true, onToggle = { toggle(t) }, onOpen = { editing = t })
                        }
                    }
                }
            }
        }
    }

    if (adding) {
        TaskDialog(api, null, null, onDone = { adding = false; reload++ }, onCancel = { adding = false })
    }
    val e = editing
    if (e != null) {
        TaskDialog(api, e, e.contactId, onDone = { editing = null; reload++ }, onCancel = { editing = null },
            onOpenClient = e.contactId?.let { cid -> { editing = null; nav.go(Screen.Client(cid)) } })
    }
}

/** Add a task, or look at / delete one. A due date is picked as "today / tomorrow / in a week / none". */
@Composable
fun TaskDialog(
    api: Api,
    task: TaskItem?,
    contactId: String?,
    onDone: () -> Unit,
    onCancel: () -> Unit,
    onOpenClient: (() -> Unit)? = null,
) {
    var title by remember { mutableStateOf(task?.title ?: "") }
    var kind by remember { mutableStateOf(task?.kind ?: "todo") }
    var due by remember { mutableStateOf("none") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun dueAt(): OffsetDateTime? {
        val zone = ZoneId.systemDefault()
        val day = when (due) {
            "today" -> LocalDate.now()
            "tomorrow" -> LocalDate.now().plusDays(1)
            "week" -> LocalDate.now().plusDays(7)
            else -> return null
        }
        return day.atTime(18, 0).atZone(zone).toOffsetDateTime()
    }

    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(if (task == null) "New task" else "Task") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (task == null) {
                    Field(title, { title = it }, "What needs doing?", singleLine = false, minLines = 2)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TASK_KINDS.forEach { (k, label) -> Pill(label, kind == k) { kind = k } }
                    }
                    Text("Due", color = P.sub, fontSize = 13.sp)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Pill("None", due == "none") { due = "none" }
                        Pill("Today", due == "today") { due = "today" }
                        Pill("Tomorrow", due == "tomorrow") { due = "tomorrow" }
                        Pill("1 week", due == "week") { due = "week" }
                    }
                } else {
                    Text(task.title, fontSize = 16.sp, color = P.text)
                    Text(listOfNotNull(TASK_KINDS[task.kind], task.contactName, dueText(task),
                        if (task.source == "ai") "found by AI" else "added by you").joinToString(" · "), color = P.sub, fontSize = 13.5.sp)
                    if (onOpenClient != null) TextButton(onClick = onOpenClient) { Text("Open client chat", color = P.blue) }
                }
                if (error != null) Text(error ?: "", color = P.red, fontSize = 13.5.sp)
            }
        },
        confirmButton = {
            if (task == null) {
                TextButton(enabled = title.isNotBlank() && !busy, onClick = {
                    busy = true
                    scope.launch {
                        try { api.addTask(title.trim(), kind, contactId, dueAt()); onDone() } catch (e: Exception) { error = e.message; busy = false }
                    }
                }) { Text("Add", fontWeight = FontWeight.SemiBold) }
            } else {
                TextButton(onClick = {
                    scope.launch {
                        try { api.setTaskDone(task.id, !task.done); onDone() } catch (e: Exception) { error = e.message }
                    }
                }) { Text(if (task.done) "Mark open" else "Mark done", fontWeight = FontWeight.SemiBold) }
            }
        },
        dismissButton = {
            Row {
                if (task != null) {
                    TextButton(onClick = {
                        scope.launch {
                            try { api.deleteTask(task.id); onDone() } catch (e: Exception) { error = e.message }
                        }
                    }) { Text("Delete", color = P.red) }
                }
                TextButton(onClick = onCancel) { Text("Close") }
            }
        },
    )
}

// ------------------------------------------------------------ Client analysis

@Composable
fun ClientAnalysisListScreen(api: Api, nav: Nav, openMenu: () -> Unit) {
    var list by remember { mutableStateOf<List<Contact>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) {
        error = null
        try { list = api.contacts() } catch (e: Exception) { error = e.message }
    }
    Column(Modifier.fillMaxSize()) {
        TopBar(Icons.Filled.Menu, "Open menu", openMenu)
        BigTitle("Client analysis", "Pick a client. The AI reads the chat and finds topics, promises and requests.")
        if (error != null) ErrorBox(error ?: "") { reload++ }
        val l = list
        when {
            l == null && error == null -> Loading()
            l != null && l.isEmpty() -> InfoBox("No clients yet. Add a client first.")
            l != null -> LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                item {
                    Group {
                        l.forEachIndexed { i, c ->
                            if (i > 0) Line()
                            RowItem(c.name, c.business, lead = { Avatar(c.name, 36) }) { nav.go(Screen.ClientAnalysis(c.id)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ClientAnalysisScreen(api: Api, nav: Nav, contactId: String) {
    var contact by remember { mutableStateOf<Contact?>(null) }
    var analysis by remember { mutableStateOf<Analysis?>(null) }
    var tasks by remember { mutableStateOf<List<TaskItem>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var days by remember { mutableIntStateOf(30) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var adding by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(reload) {
        error = null
        try {
            contact = api.contact(contactId)
            analysis = api.latestAnalysis(contactId)
            tasks = api.tasks("open", contactId)
        } catch (e: Exception) { error = e.message }
        loaded = true
    }

    fun run() {
        busy = true
        error = null
        note = null
        scope.launch {
            try {
                val a = api.analyze(contactId, days)
                analysis = a
                tasks = api.tasks("open", contactId)
                note = "Done: ${a.newTasks} new task(s), ${a.doneTasks} marked done."
            } catch (e: Exception) { error = e.message }
            busy = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(Icons.AutoMirrored.Filled.ArrowBack, "Back", { nav.back() }, contact?.name ?: "") {
            IconButton(onClick = { nav.go(Screen.Client(contactId)) }) { Text("Chat", color = P.blue, fontWeight = FontWeight.SemiBold) }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            BigTitle("Analysis", contact?.name)
            Text("Read the last", Modifier.padding(start = 16.dp, top = 4.dp, bottom = 6.dp), color = P.sub, fontSize = 13.5.sp)
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(7, 30, 90).forEach { d -> Pill("$d days", days == d) { days = d } }
            }
            PrimaryButton(if (analysis == null) "Analyze this client" else "Analyze again", { run() },
                Modifier.fillMaxWidth().padding(16.dp), busy = busy)
            if (note != null) InfoBox(note ?: "")
            if (error != null) ErrorBox(error ?: "")
            if (!loaded) Box(Modifier.fillMaxWidth().height(160.dp)) { Loading() }
            val a = analysis
            if (loaded && a == null && !busy) {
                InfoBox("Not analyzed yet. The AI will read the chat, group it into topics, and list what you promised and what the client asked for. It never sends anything.")
            }
            if (a != null) {
                SectionTitle("Summary")
                Group {
                    Column(Modifier.padding(16.dp)) {
                        SelectionContainer { Text(a.summary, fontSize = 15.5.sp, color = P.text) }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (a.moodTrend != null) Chip("Mood: ${a.moodTrend}", ChipKind.Blue)
                            Chip("${a.messageCount} messages · ${a.days} days")
                        }
                        Text("Analyzed ${fullTime(a.createdAt)}", Modifier.padding(top = 6.dp), fontSize = 12.5.sp, color = P.sub)
                    }
                }
                if (a.missed.isNotEmpty()) {
                    SectionTitle("Might be missed")
                    Group {
                        a.missed.forEachIndexed { i, m ->
                            if (i > 0) Line()
                            RowItem(m, titleColor = P.red)
                        }
                    }
                }
                if (a.topics.isNotEmpty()) {
                    SectionTitle("Topics")
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        // Simple wrap: show the first 6; the rest are counted.
                        a.topics.take(6).forEach { t -> Chip("${t.name} · ${t.count}", ChipKind.Plain) }
                    }
                    if (a.topics.size > 6) Text("+${a.topics.size - 6} more", Modifier.padding(start = 16.dp, top = 4.dp), color = P.sub, fontSize = 13.sp)
                }
            }
            SectionTitle("Open work · ${tasks.size}", "Add") { adding = true }
            if (tasks.isEmpty()) {
                Group { RowItem("Nothing open for this client") }
            } else {
                Group {
                    tasks.forEachIndexed { i, t ->
                        if (i > 0) Line()
                        TaskRow(t, showClient = false, onToggle = {
                            scope.launch {
                                try { api.setTaskDone(t.id, true); tasks = api.tasks("open", contactId) } catch (e: Exception) { error = e.message }
                            }
                        })
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            SoftButton("Ask the Assistant about ${contact?.name ?: "this client"}", { nav.go(Screen.Assistant(contactId)) },
                Modifier.fillMaxWidth().padding(horizontal = 16.dp))
        }
    }
    if (adding) {
        TaskDialog(api, null, contactId, onDone = { adding = false; reload++ }, onCancel = { adding = false })
    }
}

// ------------------------------------------------------------ Insights & reports

@Composable
fun InsightsScreen(api: Api, nav: Nav, openMenu: () -> Unit) {
    var formats by remember { mutableStateOf<List<ReportFormat>>(emptyList()) }
    var reports by remember { mutableStateOf<List<ReportItem>?>(null) }
    var schedule by remember { mutableStateOf<Schedule?>(null) }
    var formatId by remember { mutableStateOf<String?>(null) }
    var days by remember { mutableIntStateOf(1) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var viewing by remember { mutableStateOf<ReportItem?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(reload) {
        error = null
        try {
            formats = api.reportFormats()
            if (formatId == null) formatId = formats.firstOrNull()?.id
            reports = api.reports()
            schedule = api.schedule()
        } catch (e: Exception) { error = e.message }
    }

    fun saveSchedule(s: Schedule) {
        schedule = s
        scope.launch { try { schedule = api.saveSchedule(s) } catch (e: Exception) { error = e.message } }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(Icons.Filled.Menu, "Open menu", openMenu) {
            IconButton(onClick = { reload++ }) { Icon(Icons.Filled.Refresh, contentDescription = "Refresh", tint = P.blue) }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            BigTitle("Insights & reports", "A short report on all your clients, written by the AI")
            if (error != null) ErrorBox(error ?: "") { reload++ }
            SectionTitle("Make a report")
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(formats) { f -> Pill(f.name, formatId == f.id) { formatId = f.id } }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1 to "Today", 3 to "3 days", 7 to "7 days", 30 to "30 days").forEach { (d, label) -> Pill(label, days == d) { days = d } }
            }
            PrimaryButton("Make report", {
                busy = true
                error = null
                scope.launch {
                    try {
                        val r = api.makeReport(days, formatId, null)
                        reports = listOf(r) + (reports ?: emptyList())
                        viewing = r
                    } catch (e: Exception) { error = e.message }
                    busy = false
                }
            }, Modifier.fillMaxWidth().padding(16.dp), busy = busy)

            SectionTitle("Every day, automatically")
            val s = schedule
            Group {
                RowItem("Daily report", if (s?.enabled == true) "Made at ${hourLabel(s.hour)} (server time zone in Settings)" else "Off",
                    trail = { Switch(checked = s?.enabled == true, onCheckedChange = { on -> saveSchedule((s ?: Schedule(false, 9, 1, formatId)).copy(enabled = on)) }) })
                if (s?.enabled == true) {
                    Line()
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Time", color = P.sub, fontSize = 14.sp)
                        listOf(8, 9, 12, 18, 21).forEach { h -> Pill(hourLabel(h), s.hour == h) { saveSchedule(s.copy(hour = h)) } }
                    }
                    Line()
                    LazyRow(Modifier.padding(vertical = 10.dp), contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(formats) { f -> Pill(f.name, (s.formatId ?: formats.firstOrNull()?.id) == f.id) { saveSchedule(s.copy(formatId = f.id)) } }
                    }
                }
            }

            SectionTitle("Saved reports")
            val r = reports
            when {
                r == null && error == null -> Box(Modifier.fillMaxWidth().height(120.dp)) { Loading() }
                r != null && r.isEmpty() -> Group { RowItem("No reports yet") }
                r != null -> Group {
                    r.forEachIndexed { i, rep ->
                        if (i > 0) Line()
                        RowItem(rep.title, (if (rep.automatic) "Automatic · " else "") + fullTime(rep.createdAt),
                            trail = { if (rep.automatic) Chip("Daily", ChipKind.Green) }) { viewing = rep }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            InfoBox("Report formats can be added or changed in Admin → Reports later. The four built-in ones are always there.")
        }
    }

    val o = viewing
    if (o != null) {
        val context = LocalContext.current
        AlertDialog(
            onDismissRequest = { viewing = null },
            title = { Text(o.title) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    SelectionContainer { Text(o.content, fontSize = 15.sp, color = P.text) }
                }
            },
            confirmButton = { TextButton(onClick = { copyText(context, o.content) }) { Text("Copy", fontWeight = FontWeight.SemiBold) } },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        scope.launch {
                            try { api.deleteReport(o.id); reports = reports?.filter { it.id != o.id }; viewing = null } catch (e: Exception) { error = e.message }
                        }
                    }) { Text("Delete", color = P.red) }
                    TextButton(onClick = { viewing = null }) { Text("Close") }
                }
            },
        )
    }
}

private fun hourLabel(h: Int): String = when {
    h == 0 -> "12 AM"
    h < 12 -> "$h AM"
    h == 12 -> "12 PM"
    else -> "${h - 12} PM"
}

// ------------------------------------------------------------ Assistant

@Composable
fun AssistantScreen(api: Api, nav: Nav, contactId: String?, openMenu: () -> Unit) {
    var chat by remember { mutableStateOf<AssistantChat?>(null) }
    var contact by remember { mutableStateOf<Contact?>(null) }
    var question by remember { mutableStateOf("") }
    var days by remember { mutableIntStateOf(7) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val context = LocalContext.current

    LaunchedEffect(contactId) {
        if (contactId != null) try { contact = api.contact(contactId); days = 30 } catch (_: Exception) {}
    }
    val turns = chat?.turns ?: emptyList()
    LaunchedEffect(turns.size) { if (turns.isNotEmpty()) listState.animateScrollToItem(turns.size - 1) }

    fun send(q: String) {
        if (q.isBlank() || busy) return
        busy = true
        error = null
        scope.launch {
            try {
                chat = api.ask(q.trim(), chat?.id, contactId, days)
                question = ""
            } catch (e: Exception) { error = e.message }
            busy = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        if (contactId == null) {
            TopBar(Icons.Filled.Menu, "Open menu", openMenu, "Assistant") {
                if (chat != null) IconButton(onClick = { chat = null }) { Icon(Icons.Filled.Add, contentDescription = "New chat", tint = P.blue) }
            }
        } else {
            TopBar(Icons.AutoMirrored.Filled.ArrowBack, "Back", { nav.back() }, "Assistant · ${contact?.name ?: ""}")
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (turns.isEmpty()) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
                    BigTitle("Ask about your clients", if (contactId == null) "The AI reads your saved messages, tasks and analyses. It answers; it never sends anything." else "Questions about ${contact?.name ?: "this client"} only.")
                    val ideas = if (contactId == null) listOf("Who is waiting for my reply?", "What did I promise this week?", "Which client seems unhappy?", "Summarize today")
                    else listOf("What does this client want right now?", "What did I promise them?", "How is their mood lately?", "What should I say next?")
                    Group {
                        ideas.forEachIndexed { i, q ->
                            if (i > 0) Line()
                            RowItem(q, onClick = { send(q) })
                        }
                    }
                }
            } else {
                LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(turns) { t ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = if (t.fromMe) Arrangement.End else Arrangement.Start) {
                            Column(
                                Modifier.widthIn(max = 320.dp).clip(RoundedCornerShape(16.dp)).background(if (t.fromMe) P.blue else P.card)
                                    .clickable { if (!t.fromMe) copyText(context, t.text) }.padding(12.dp),
                            ) {
                                Text(t.text, color = if (t.fromMe) Color.White else P.text, fontSize = 15.sp)
                                if (!t.fromMe) Text("Tap to copy", Modifier.padding(top = 4.dp), color = P.sub, fontSize = 11.5.sp)
                            }
                        }
                    }
                    if (busy) item { Text("Thinking…", color = P.sub) }
                }
            }
        }
        if (error != null) ErrorBox(error ?: "")
        Column(Modifier.fillMaxWidth().background(P.card).padding(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Look back", color = P.sub, fontSize = 13.sp)
                listOf(1, 7, 30).forEach { d -> Pill(if (d == 1) "Today" else "$d days", days == d) { days = d } }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(question, { question = it }, "Your question", Modifier.weight(1f), singleLine = false, minLines = 1)
                PrimaryButton("Ask", { send(question) }, enabled = question.isNotBlank(), busy = busy)
            }
        }
    }
}

// ------------------------------------------------------------ Search

@Composable
fun SearchScreen(api: Api, nav: Nav, openMenu: () -> Unit) {
    var q by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<FoundMessage>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun go() {
        if (q.trim().length < 2) return
        busy = true
        error = null
        scope.launch {
            try { found = api.searchMessages(q.trim()) } catch (e: Exception) { error = e.message }
            busy = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(Icons.Filled.Menu, "Open menu", openMenu)
        BigTitle("Search", "Find any word in every client's messages")
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Field(q, { q = it }, "Word or name", Modifier.weight(1f))
            PrimaryButton("Search", { go() }, enabled = q.trim().length >= 2, busy = busy)
        }
        if (error != null) ErrorBox(error ?: "")
        val f = found
        if (f != null && f.isEmpty()) InfoBox("Nothing found for \"$q\".")
        if (!f.isNullOrEmpty()) {
            LazyColumn(contentPadding = PaddingValues(vertical = 12.dp)) {
                item {
                    Group {
                        f.forEachIndexed { i, m ->
                            if (i > 0) Line()
                            RowItem(m.text, (if (m.fromMe) "You → " else "") + m.contactName + " · " + shortTime(m.sentAt)) {
                                nav.go(Screen.Client(m.contactId))
                            }
                        }
                    }
                }
            }
        }
    }
}

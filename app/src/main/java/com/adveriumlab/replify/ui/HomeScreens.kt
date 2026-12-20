package com.adveriumlab.replify.ui

import kotlinx.coroutines.launch

import androidx.compose.runtime.rememberCoroutineScope

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adveriumlab.replify.Replify
import com.adveriumlab.replify.data.Api
import com.adveriumlab.replify.data.Contact
import com.adveriumlab.replify.data.Today
import java.time.LocalDate
import java.time.format.DateTimeFormatter

// ------------------------------------------------------------ Today (the home screen)

@Composable
fun TodayScreen(api: Api, nav: Nav, openMenu: () -> Unit) {
    var data by remember { mutableStateOf<Today?>(null) }
    var due by remember { mutableStateOf<List<com.adveriumlab.replify.data.TaskItem>>(emptyList()) }
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(reload) {
        error = null
        try { data = api.today() } catch (e: Exception) { error = e.message }
        try { due = api.todayTasks() } catch (_: Exception) { }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(Icons.Filled.Menu, "Open menu", openMenu) {
            IconButton(onClick = { reload++ }) { Icon(Icons.Filled.Refresh, contentDescription = "Refresh", tint = P.blue) }
            IconButton(onClick = { nav.go(Screen.AddMessage(null)) }) {
                Box(Modifier.size(34.dp).clip(CircleShape).background(P.blue), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Add, contentDescription = "Add message", tint = Color.White)
                }
            }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            BigTitle("Today", LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM")))
            UpdateBanner()
            val cap = Replify.capture
            Group {
                RowItem(
                    title = when {
                        cap.paused -> "Capture is paused"
                        cap.lastCaptureAt > 0 -> "Capture is on"
                        else -> "Set up automatic capture"
                    },
                    subtitle = when {
                        cap.paused -> "Tap to resume"
                        cap.lastCaptureAt > 0 -> "Last message ${shortTime(java.time.OffsetDateTime.ofInstant(java.time.Instant.ofEpochMilli(cap.lastCaptureAt), java.time.ZoneId.systemDefault()))}" +
                            (if (cap.pendingCount > 0) " · ${cap.pendingCount} waiting to send" else "")
                        else -> "Allow Replify to read WhatsApp, once"
                    },
                    lead = { Tile(if (cap.lastCaptureAt > 0 && !cap.paused) Icons.Filled.Check else Icons.Filled.Warning,
                        if (cap.lastCaptureAt > 0 && !cap.paused) Color(0xFF34A853) else Color(0xFFE8890C)) },
                    onClick = { nav.root(Screen.Capture) },
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Quick("Add message", Icons.Filled.Add, Modifier.weight(1f)) { nav.go(Screen.AddMessage(null)) }
                Quick("Paste from copy", Icons.Filled.Create, Modifier.weight(1f)) { nav.go(Screen.Paste(null, false)) }
                Quick("Import chat", Icons.Filled.Share, Modifier.weight(1f)) { nav.go(Screen.Paste(null, true)) }
            }
            if (error != null) ErrorBox(error ?: "") { reload++ }
            val d = data
            if (d == null && error == null) {
                Box(Modifier.fillMaxWidth().height(200.dp)) { Loading() }
            } else if (d != null) {
                SectionTitle("Needs reply · ${d.needsReply.size}", "Inbox") { nav.root(Screen.Inbox) }
                if (d.needsReply.isEmpty()) {
                    Group { RowItem("Nobody is waiting for you", "All caught up.") }
                } else {
                    Group {
                        d.needsReply.forEachIndexed { i, c ->
                            if (i > 0) Line()
                            ContactRow(c, showWaiting = true) { nav.go(Screen.Client(c.id)) }
                        }
                    }
                }
                if (due.isNotEmpty()) {
                    SectionTitle("Due today · ${due.size}", "Tasks") { nav.root(Screen.Tasks) }
                    Group {
                        due.forEachIndexed { i, t ->
                            if (i > 0) Line()
                            TaskRow(t, showClient = true, onToggle = {
                                scope.launch {
                                    try { api.setTaskDone(t.id, true); due = api.todayTasks() } catch (e: Exception) { error = e.message }
                                }
                            }, onOpen = t.contactId?.let { cid -> { nav.go(Screen.ClientAnalysis(cid)) } })
                        }
                    }
                }
                SectionTitle("Summary")
                Group {
                    RowItem("Clients", trail = { Text("${d.contacts}", color = P.sub) }, onClick = { nav.root(Screen.Inbox) })
                    Line()
                    RowItem("Messages added today", trail = { Text("${d.messagesToday}", color = P.sub) })
                }
            }
        }
    }
}

@Composable
private fun Quick(label: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(P.card).clickable(onClick = onClick).padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(P.blueTint), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = P.blue)
        }
        Spacer(Modifier.height(6.dp))
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = P.text, maxLines = 2,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
fun ContactRow(c: Contact, showWaiting: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Avatar(c.name)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(c.name, Modifier.weight(1f, fill = false), fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = P.text,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!c.business.isNullOrBlank()) {
                    Text(" · ${c.business}", Modifier.weight(1f, fill = false), fontSize = 14.sp, color = P.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.weight(0.01f))
                Text(shortTime(c.lastMessageAt), fontSize = 13.sp, color = if (c.needsReply) P.red else P.sub, fontWeight = FontWeight.SemiBold)
            }
            if (!c.lastPreview.isNullOrBlank()) {
                Text(c.lastPreview, fontSize = 14.5.sp, color = P.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                c.channels.map { it.channel }.distinct().take(3).forEach { Chip(it) }
                if (c.needsReply) Chip(if (showWaiting) "Waiting ${waitingFor(c.lastIncomingAt)}" else "Needs reply", ChipKind.Red)
            }
        }
    }
}

// ------------------------------------------------------------ Inbox

@Composable
fun InboxScreen(api: Api, nav: Nav, openMenu: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var onlyWaiting by remember { mutableStateOf(false) }
    var items by remember { mutableStateOf<List<Contact>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(query, reload) {
        error = null
        try { items = api.contacts(query) } catch (e: Exception) { error = e.message }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(Icons.Filled.Menu, "Open menu", openMenu) {
            IconButton(onClick = { reload++ }) { Icon(Icons.Filled.Refresh, contentDescription = "Refresh", tint = P.blue) }
            IconButton(onClick = { nav.go(Screen.ContactEdit(null)) }) {
                Box(Modifier.size(34.dp).clip(CircleShape).background(P.blue), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Add, contentDescription = "New client", tint = Color.White)
                }
            }
        }
        BigTitle("Inbox", "All channels")
        Field(query, { query = it }, "Search clients", Modifier.padding(horizontal = 16.dp))
        LazyRow(Modifier.padding(vertical = 10.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Pill("All", !onlyWaiting) { onlyWaiting = false } }
            item { Pill("Needs reply", onlyWaiting) { onlyWaiting = true } }
        }
        if (error != null) ErrorBox(error ?: "") { reload++ }
        val list = items?.let { all -> if (onlyWaiting) all.filter { it.needsReply } else all }
        when {
            list == null && error == null -> Loading()
            list != null && list.isEmpty() -> Column(Modifier.padding(16.dp)) {
                Text(if (query.isBlank()) "No clients yet. Tap + to add one, or use Import chat on Today." else "Nothing found.", color = P.sub)
            }
            list != null -> LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                items(list, key = { it.id }) { c ->
                    Column(Modifier.clip(RoundedCornerShape(0.dp)).background(P.card)) {
                        ContactRow(c) { nav.go(Screen.Client(c.id)) }
                        Line()
                    }
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

// ------------------------------------------------------------ placeholder for later steps

@Composable
fun SoonScreen(title: String, note: String, openMenu: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        TopBar(Icons.Filled.Menu, "Open menu", openMenu)
        BigTitle(title)
        InfoBox(note)
    }
}

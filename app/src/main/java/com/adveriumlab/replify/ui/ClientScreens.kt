package com.adveriumlab.replify.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adveriumlab.replify.Replify
import com.adveriumlab.replify.data.Api
import com.adveriumlab.replify.data.CHANNELS
import com.adveriumlab.replify.data.ChannelAddress
import com.adveriumlab.replify.data.Contact
import com.adveriumlab.replify.data.Message
import com.adveriumlab.replify.data.NewMessage
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

// ------------------------------------------------------------ one client: all channels in one timeline

@Composable
fun ClientScreen(api: Api, nav: Nav, contactId: String) {
    var contact by remember { mutableStateOf<Contact?>(null) }
    var messages by remember { mutableStateOf<List<Message>?>(null) }
    var channelFilter by remember { mutableStateOf("All") }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var chosen by remember { mutableStateOf<Message?>(null) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var attach by remember { mutableStateOf<List<android.net.Uri>>(emptyList()) }
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments()) { picked -> attach = picked.take(10) }
    val pickFiles = { picker.launch(arrayOf("image/*", "audio/*", "video/*", "application/*", "text/*")) }

    LaunchedEffect(reload) {
        error = null
        try {
            contact = api.contact(contactId)
            messages = api.messages(contactId)
        } catch (e: Exception) {
            error = e.message
        }
    }

    val shown = messages?.let { all -> if (channelFilter == "All") all else all.filter { it.channel == channelFilter } }
    LaunchedEffect(shown?.size) { if (!shown.isNullOrEmpty()) listState.scrollToItem(shown.size - 1) }

    Column(Modifier.fillMaxSize()) {
        TopBar(Icons.AutoMirrored.Filled.ArrowBack, "Back", { nav.back() }, contact?.name ?: "") {
            IconButton(onClick = { reload++ }) { Icon(Icons.Filled.Refresh, contentDescription = "Refresh", tint = P.blue) }
            IconButton(onClick = { nav.go(Screen.ClientAnalysis(contactId)) }) { Icon(Icons.Filled.Info, contentDescription = "Analysis and tasks", tint = P.blue) }
            IconButton(onClick = { nav.go(Screen.ContactEdit(contactId)) }) { Icon(Icons.Filled.Edit, contentDescription = "Edit client", tint = P.blue) }
            IconButton(onClick = { nav.go(Screen.AddMessage(contactId)) }) { Icon(Icons.Filled.Add, contentDescription = "Add message", tint = P.blue) }
        }
        val c = contact
        if (c != null) {
            Text(listOfNotNull(c.business, c.tag.replaceFirstChar { it.uppercase() }).joinToString(" · "),
                Modifier.padding(start = 16.dp, bottom = 6.dp), color = P.sub, fontSize = 14.sp)
            val used = (messages ?: emptyList()).map { it.channel }.distinct()
            if (used.size > 1) {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { Pill("All", channelFilter == "All") { channelFilter = "All" } }
                    items(used) { ch -> Pill(ch, channelFilter == ch) { channelFilter = ch } }
                }
            }
        }
        if (error != null) ErrorBox(error ?: "") { reload++ }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                shown == null && error == null -> Loading()
                shown != null && shown.isEmpty() -> Column(Modifier.padding(16.dp)) {
                    Text("No messages yet.", color = P.sub)
                    Spacer(Modifier.height(10.dp))
                    SoftButton("Paste from copy", { nav.go(Screen.Paste(contactId, false)) })
                    Spacer(Modifier.height(8.dp))
                    SoftButton("Import WhatsApp chat", { nav.go(Screen.Paste(contactId, true)) })
                    Spacer(Modifier.height(8.dp))
                    SoftButton("Attach a photo, voice or file", { pickFiles() })
                }
                shown != null -> LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(shown, key = { it.id }) { m -> Bubble(m, onMedia = { nav.go(Screen.MediaDetail(it)) }) { chosen = m } }
                }
            }
        }
        if (c != null && !messages.isNullOrEmpty()) {
            Row(Modifier.fillMaxWidth().background(P.card).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SoftButton("Paste", { nav.go(Screen.Paste(contactId, false)) })
                SoftButton("Attach", { pickFiles() })
                PrimaryButton("AI reply", { nav.go(Screen.AiReply(contactId, null)) }, Modifier.weight(1f))
            }
        }
    }

    val cc = contact
    if (attach.isNotEmpty() && cc != null) {
        androidx.compose.ui.window.Dialog(onDismissRequest = { attach = emptyList() }) {
            Column(Modifier.clip(RoundedCornerShape(18.dp)).background(P.ground).verticalScroll(rememberScrollState())) {
                UploadPanel(api, cc, attach, onFinished = { attach = emptyList(); reload++ }, onCancel = { attach = emptyList() })
            }
        }
    }

    val m = chosen
    if (m != null) {
        AlertDialog(
            onDismissRequest = { chosen = null },
            title = { Text(if (m.fromMe) "Your message" else "Their message") },
            text = { Text(m.text.take(300), color = P.text) },
            confirmButton = {
                if (!m.fromMe) TextButton(onClick = { chosen = null; nav.go(Screen.AiReply(contactId, m.id)) }) { Text("AI reply to this") }
            },
            dismissButton = {
                TextButton(onClick = {
                    chosen = null
                    scope.launch {
                        try { api.deleteMessage(m.id); reload++ } catch (e: Exception) { error = e.message }
                    }
                }) { Text("Move to Trash", color = P.red) }
            },
        )
    }
}

@Composable
private fun Bubble(m: Message, onMedia: (String) -> Unit, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (m.fromMe) Alignment.End else Alignment.Start) {
        if (!m.fromMe && !m.senderName.isNullOrBlank()) {
            Text(m.senderName, Modifier.padding(start = 10.dp, bottom = 2.dp), color = P.purple, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        Text(
            m.text,
            Modifier.widthIn(max = 300.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(if (m.fromMe) P.blue else P.card)
                .clickable(onClick = onClick)
                .padding(horizontal = 13.dp, vertical = 9.dp),
            color = if (m.fromMe) Color.White else P.text,
            fontSize = 15.5.sp,
        )
        m.media.forEach { f ->
            Row(
                Modifier.padding(top = 4.dp).widthIn(max = 300.dp).clip(RoundedCornerShape(12.dp)).background(P.field)
                    .clickable { onMedia(f.id) }.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(kindIcon(f.kind), contentDescription = null, tint = kindColor(f.kind), modifier = Modifier.size(18.dp))
                Text(f.filename, Modifier.padding(start = 6.dp), color = P.text, fontSize = 13.5.sp, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
        }
        Text(
            buildString {
                append(shortTime(m.sentAt))
                append(" · ").append(m.channel)
                if (m.incomplete) append(" · incomplete")
            },
            Modifier.padding(top = 2.dp, start = 4.dp, end = 4.dp), color = P.sub, fontSize = 12.sp,
        )
    }
}

// ------------------------------------------------------------ choose a client (used by Add message and Paste)

@Composable
fun ContactPicker(api: Api, nav: Nav, initialQuery: String = "", onPick: (Contact) -> Unit) {
    var query by remember { mutableStateOf(initialQuery) }
    var items by remember { mutableStateOf<List<Contact>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(query) {
        try { items = api.contacts(query); error = null } catch (e: Exception) { error = e.message }
    }
    Column {
        SectionTitle("Which client?", "New client") { nav.go(Screen.ContactEdit(null)) }
        Field(query, { query = it }, "Search", Modifier.padding(horizontal = 16.dp))
        Spacer(Modifier.height(8.dp))
        if (error != null) ErrorBox(error ?: "")
        val list = items
        if (list != null) {
            if (list.isEmpty()) Text("No clients found. Tap New client.", Modifier.padding(16.dp), color = P.sub)
            Group {
                list.take(30).forEachIndexed { i, c ->
                    if (i > 0) Line()
                    RowItem(c.name, c.business, lead = { Avatar(c.name, 34) }, onClick = { onPick(c) })
                }
            }
        }
    }
}

// ------------------------------------------------------------ add one message by hand

private val dateFmt = DateTimeFormatter.ofPattern("d/M/yyyy")
private val timeFmt24 = DateTimeFormatter.ofPattern("H:mm")

@Composable
fun AddMessageScreen(api: Api, nav: Nav, contactId: String?) {
    var contact by remember { mutableStateOf<Contact?>(null) }
    var direction by remember { mutableStateOf("in") }
    var channel by remember { mutableStateOf("WhatsApp") }
    var text by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now().format(dateFmt)) }
    var time by remember { mutableStateOf(LocalTime.now().format(timeFmt24)) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var done by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(contactId) {
        if (contactId != null) try { contact = api.contact(contactId) } catch (e: Exception) { error = e.message }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(Icons.AutoMirrored.Filled.ArrowBack, "Back", { nav.back() }, "Add message")
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            val c = contact
            if (c == null) {
                ContactPicker(api, nav) { contact = it }
            } else {
            Group { RowItem(c.name, c.business, lead = { Avatar(c.name, 34) }, trail = { Text("Change", color = P.blue) },
                onClick = { if (contactId == null) contact = null }) }
            SectionTitle("Who wrote it?")
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("${c.name.substringBefore(' ')} (client)", direction == "in") { direction = "in" }
                Pill("Me", direction == "out") { direction = "out" }
            }
            SectionTitle("Channel")
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(CHANNELS) { ch -> Pill(ch, channel == ch) { channel = ch } }
            }
            SectionTitle("Message")
            Field(text, { text = it }, "What was said", Modifier.padding(horizontal = 16.dp), singleLine = false, minLines = 4)
            SectionTitle("When")
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field(date, { date = it }, "Date (d/m/yyyy)", Modifier.weight(1f))
                Field(time, { time = it }, "Time (24h)", Modifier.weight(1f))
            }
            if (error != null) ErrorBox(error ?: "")
            if (done != null) InfoBox(done ?: "")
            Spacer(Modifier.height(16.dp))
            PrimaryButton("Save message", modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(), enabled = text.isNotBlank(), busy = busy, onClick = {
                val sentAt = try {
                    LocalDate.parse(date.trim(), dateFmt).atTime(LocalTime.parse(time.trim(), timeFmt24))
                        .atZone(ZoneId.systemDefault()).toOffsetDateTime()
                } catch (e: Exception) {
                    error = "Check the date (like 17/12/2026) and time (like 21:40)."
                    null
                }
                if (sentAt != null) {
                    busy = true
                    error = null
                    scope.launch {
                        try {
                            val r = api.addMessages(c.id, listOf(NewMessage(direction, text.trim(), sentAt, channel, "manual")))
                            done = if (r.saved == 1) "Saved." else "This message was already saved."
                            text = ""
                        } catch (e: Exception) {
                            error = e.message
                        } finally {
                            busy = false
                        }
                    }
                }
            })
            Spacer(Modifier.height(10.dp))
            SoftButton("Open client", { nav.replace(Screen.Client(c.id)) }, Modifier.padding(horizontal = 16.dp).fillMaxWidth())
            }
        }
    }
}

// ------------------------------------------------------------ create or edit a client

private val EDIT_CHANNELS = listOf(
    "WhatsApp" to "WhatsApp number (with country code, like +8801…)",
    "Email" to "Email address",
    "ClickUp" to "ClickUp name",
    "LinkedIn" to "LinkedIn profile or name",
    "Facebook" to "Facebook name",
    "Instagram" to "Instagram handle",
    "Fiverr" to "Fiverr username",
    "Upwork" to "Upwork name",
)

@Composable
fun ContactEditScreen(api: Api, nav: Nav, contactId: String?) {
    var loaded by remember { mutableStateOf(contactId == null) }
    var name by remember { mutableStateOf("") }
    var business by remember { mutableStateOf("") }
    var tag by remember { mutableStateOf("client") }
    var notes by remember { mutableStateOf("") }
    var track by remember { mutableStateOf(true) }
    var isGroup by remember { mutableStateOf(false) }
    val addresses = remember { mutableStateListOf(*Array(EDIT_CHANNELS.size) { "" }) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(contactId) {
        if (contactId != null) {
            try {
                val c = api.contact(contactId)
                name = c.name
                business = c.business ?: ""
                tag = c.tag
                notes = c.notes ?: ""
                track = c.track
                isGroup = c.isGroup
                EDIT_CHANNELS.forEachIndexed { i, (ch, _) -> addresses[i] = c.address(ch) ?: "" }
                loaded = true
            } catch (e: Exception) {
                error = e.message
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(Icons.AutoMirrored.Filled.ArrowBack, "Back", { nav.back() }, if (contactId == null) "New client" else "Edit client")
        if (!loaded) {
            if (error != null) ErrorBox(error ?: "") else Loading()
        } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Field(name, { name = it }, "Name (as saved in your phone)")
            Field(business, { business = it }, "Business (optional)")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("client" to "Client", "lead" to "Lead", "personal" to "Personal").forEach { (k, label) ->
                    Pill(label, tag == k) { tag = k }
                }
            }
            Text("CHANNELS", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = P.sub, modifier = Modifier.padding(top = 8.dp))
            Text("One client can have many channels. All their messages show in one timeline.", color = P.sub, fontSize = 13.5.sp)
            EDIT_CHANNELS.forEachIndexed { i, (_, hint) ->
                Field(addresses[i], { addresses[i] = it }, hint,
                    keyboard = when (i) { 0 -> KeyboardType.Phone; 1 -> KeyboardType.Email; else -> KeyboardType.Text })
            }
            Field(notes, { notes = it }, "Notes for you and the AI (optional)", singleLine = false, minLines = 3)
            Group(Modifier.padding(horizontal = 0.dp)) {
                RowItem("Capture this client's messages", "WhatsApp messages are saved automatically. Off = nothing is saved.",
                    trail = { Switch(checked = track, onCheckedChange = { track = it }) })
                Line()
                RowItem("This is a WhatsApp group", "Write the group's name exactly as in WhatsApp. Each message keeps who wrote it.",
                    trail = { Switch(checked = isGroup, onCheckedChange = { isGroup = it }) })
            }
            if (error != null) Text(error ?: "", color = P.red)
            PrimaryButton(if (contactId == null) "Add client" else "Save", modifier = Modifier.fillMaxWidth(), enabled = name.isNotBlank(), busy = busy, onClick = {
                busy = true
                error = null
                val chans = EDIT_CHANNELS.mapIndexedNotNull { i, (ch, _) ->
                    addresses[i].trim().takeIf { it.isNotEmpty() }?.let { ChannelAddress(ch, it) }
                }
                scope.launch {
                    try {
                        if (contactId == null) {
                            val c = api.createContact(name.trim(), business.trim().ifEmpty { null }, tag, notes.trim().ifEmpty { null }, chans, track, isGroup)
                            Replify.capture.refreshTracked(force = true)
                            nav.replace(Screen.Client(c.id))
                        } else {
                            api.updateContact(contactId, name.trim(), business.trim().ifEmpty { null }, tag, notes.trim().ifEmpty { null }, chans, track, isGroup)
                            Replify.capture.refreshTracked(force = true)
                            nav.back()
                        }
                    } catch (e: Exception) {
                        error = e.message
                    } finally {
                        busy = false
                    }
                }
            })
            if (contactId != null) {
                SoftButton("Move client to Trash", { confirmDelete = true }, Modifier.fillMaxWidth(), danger = true)
            }
        }
    }

    if (confirmDelete && contactId != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Move to Trash?") },
            text = { Text("The client and their messages can be restored for 30 days.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        try { api.deleteContact(contactId); nav.root(Screen.Inbox) } catch (e: Exception) { error = e.message }
                    }
                }) { Text("Move to Trash", color = P.red) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

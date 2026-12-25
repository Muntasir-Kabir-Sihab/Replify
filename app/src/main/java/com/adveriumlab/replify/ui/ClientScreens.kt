package com.adveriumlab.replify.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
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
import androidx.compose.material.icons.filled.Star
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
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.adveriumlab.replify.data.ChannelCount
import com.adveriumlab.replify.data.CuLink
import com.adveriumlab.replify.data.PlatformList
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

// ------------------------------------------------------------ one client: a tab per platform, or All

private const val ALL = "All"

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ClientScreen(api: Api, nav: Nav, contactId: String) {
    var contact by remember { mutableStateOf<Contact?>(null) }
    var messages by remember { mutableStateOf<List<Message>?>(null) }
    var tabs by remember { mutableStateOf<List<ChannelCount>>(emptyList()) }
    var channelFilter by rememberSaveable(contactId) { mutableStateOf(ALL) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var chosen by remember { mutableStateOf<Message?>(null) }
    var addingTab by remember { mutableStateOf(false) }
    val selected = remember { mutableStateListOf<String>() }
    var cuLinks by remember { mutableStateOf<List<CuLink>>(emptyList()) }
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
            tabs = api.contactChannels(contactId)
        } catch (e: Exception) {
            error = e.message
        }
    }

    // ClickUp tab: the tasks and channels linked to this client, and their newest comments.
    LaunchedEffect(channelFilter) {
        if (channelFilter.equals("ClickUp", true)) {
            cuLinks = runCatching { api.clickUpLinks(contactId) }.getOrDefault(emptyList())
            if (cuLinks.isNotEmpty() && runCatching { api.syncClickUp(contactId) }.getOrDefault(0) > 0) reload++
        }
    }

    val shown = messages?.let { all -> if (channelFilter == ALL) all else all.filter { it.channel.equals(channelFilter, true) } }
    LaunchedEffect(shown?.size, channelFilter) { if (!shown.isNullOrEmpty()) listState.scrollToItem(shown.size - 1) }
    val selecting = selected.isNotEmpty()
    val one = channelFilter.takeIf { it != ALL }

    Column(Modifier.fillMaxSize()) {
        if (selecting) {
            TopBar(Icons.AutoMirrored.Filled.ArrowBack, "Stop choosing", { selected.clear() }, "${selected.size} chosen")
        } else {
            TopBar(Icons.AutoMirrored.Filled.ArrowBack, "Back", { nav.back() }, contact?.name ?: "") {
                IconButton(onClick = { reload++ }) { Icon(Icons.Filled.Refresh, contentDescription = "Refresh", tint = P.blue) }
                IconButton(onClick = { nav.go(Screen.ClientAnalysis(contactId)) }) { Icon(Icons.Filled.Info, contentDescription = "Analysis and tasks", tint = P.blue) }
                IconButton(onClick = { nav.go(Screen.Assistant(contactId)) }) { Icon(Icons.Filled.Star, contentDescription = "Ask AI about this client", tint = P.blue) }
                IconButton(onClick = { nav.go(Screen.AddMessage(contactId, channelFilter.takeIf { it != ALL })) }) { Icon(Icons.Filled.Add, contentDescription = "Add message", tint = P.blue) }
            }
        }
        val c = contact
        if (c != null) {
            val sub = listOfNotNull(c.business, c.tag.replaceFirstChar { it.uppercase() }).joinToString(" · ")
            Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(sub, Modifier.weight(1f), color = P.sub, fontSize = 14.sp)
                Text("Edit client", Modifier.clickable { nav.go(Screen.ContactEdit(contactId)) }, color = P.blue, fontSize = 14.sp)
            }
            // Platform tabs: All, then every platform this client has used, then + to open another one.
            val names = tabs.map { it.channel }.let { if (one != null && one !in it) it + one else it }
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 6.dp)) {
                item { Pill("All ${messages?.size ?: ""}".trim(), channelFilter == ALL) { channelFilter = ALL; selected.clear() } }
                items(names) { ch ->
                    val t = tabs.firstOrNull { it.channel == ch }
                    val label = buildString {
                        append(ch)
                        if (t != null) append(" ").append(t.messages)
                        if (t?.waiting == true) append(" •")
                    }
                    Pill(label, channelFilter == ch) { channelFilter = ch; selected.clear() }
                }
                item { Pill("+", false) { addingTab = true } }
            }
        }
        if (error != null) ErrorBox(error ?: "") { reload++ }
        if (channelFilter.equals("ClickUp", true) && c != null) {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 6.dp)) {
                items(cuLinks) { l ->
                    Pill((if (l.kind == "channel") "# " else "☐ ") + l.name, false) {
                        if (l.kind == "task" || l.kind == "channel") nav.go(Screen.ClickUpThread(l.kind, l.refId, l.name, contactId))
                        else nav.go(Screen.ClickUp)
                    }
                }
                item { Pill(if (cuLinks.isEmpty()) "Open ClickUp and link a task to ${c.name}" else "Open ClickUp", false) { nav.go(Screen.ClickUp) } }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                shown == null && error == null -> Loading()
                shown != null && shown.isEmpty() -> Column(Modifier.padding(16.dp)) {
                    Text(if (one == null) "No messages yet." else "No $one messages with ${c?.name ?: "this client"} yet.", color = P.sub)
                    Spacer(Modifier.height(10.dp))
                    SoftButton(if (one == null) "Paste from copy" else "Paste $one messages", { nav.go(Screen.Paste(contactId, false, channel = one)) })
                    Spacer(Modifier.height(8.dp))
                    if (one == null || one == "WhatsApp") {
                        SoftButton("Import WhatsApp chat", { nav.go(Screen.Paste(contactId, true)) })
                        Spacer(Modifier.height(8.dp))
                    }
                    SoftButton("Attach a photo, voice or file", { pickFiles() })
                }
                shown != null && channelFilter.equals("Email", true) -> LazyColumn(Modifier.fillMaxSize(), state = listState,
                    contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Email: one thread per subject, newest thread at the bottom like the other tabs.
                    shown.groupBy { (it.subject ?: "").removePrefix("Re: ").removePrefix("RE: ").trim().ifEmpty { "(no subject)" } }
                        .entries.sortedBy { e -> e.value.maxOf { it.sentAt ?: java.time.OffsetDateTime.MIN } }
                        .forEach { (subj, group) ->
                            item(key = "subj-$subj") {
                                Text("✉  $subj · ${group.size}", Modifier.padding(top = 6.dp), color = P.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            }
                            items(group, key = { it.id }) { m ->
                                Bubble(m, showChannel = false, isSelected = m.id in selected,
                                    onMedia = { nav.go(Screen.MediaDetail(it)) },
                                    onClick = {
                                        if (selecting) { if (m.id in selected) selected.remove(m.id) else if (selected.size < 10) selected.add(m.id) }
                                        else chosen = m
                                    },
                                    onLongClick = { if (m.id !in selected && selected.size < 10) selected.add(m.id) })
                            }
                        }
                }
                shown != null -> LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(shown, key = { it.id }) { m ->
                        Bubble(m, showChannel = channelFilter == ALL, isSelected = m.id in selected,
                            onMedia = { nav.go(Screen.MediaDetail(it)) },
                            onClick = {
                                if (selecting) { if (m.id in selected) selected.remove(m.id) else if (selected.size < 10) selected.add(m.id) }
                                else chosen = m
                            },
                            onLongClick = { if (m.id !in selected && selected.size < 10) selected.add(m.id) })
                    }
                }
            }
        }
        if (c != null && !messages.isNullOrEmpty()) {
            Row(Modifier.fillMaxWidth().background(P.card).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (selecting) {
                    SoftButton("Cancel", { selected.clear() })
                    PrimaryButton(if (selected.size == 1) "AI reply to this" else "AI reply to these ${selected.size}", {
                        val ids = (shown ?: emptyList()).filter { it.id in selected }.map { it.id }
                        selected.clear()
                        nav.go(Screen.AiReply(contactId, null, ids))
                    }, Modifier.weight(1f))
                } else {
                    SoftButton("Paste", { nav.go(Screen.Paste(contactId, false, channel = one)) })
                    SoftButton("Attach", { pickFiles() })
                    PrimaryButton(if (one == null) "AI reply" else "AI reply · $one", { nav.go(Screen.AiReply(contactId, null, channel = one)) },
                        Modifier.weight(1f))
                }
            }
            if (!selecting) Text("Tip: press and hold a message to choose 1, 2 or 3 messages for one reply.",
                Modifier.fillMaxWidth().background(P.card).padding(start = 16.dp, end = 16.dp, bottom = 10.dp), color = P.sub, fontSize = 12.5.sp)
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

    if (addingTab) {
        val have = tabs.map { it.channel.lowercase() }.toSet()
        AlertDialog(
            onDismissRequest = { addingTab = false },
            title = { Text("Open a platform") },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    PlatformList.names.filter { it.lowercase() !in have }.forEach { p ->
                        Text(p, Modifier.fillMaxWidth().clickable { channelFilter = p; addingTab = false }.padding(vertical = 11.dp),
                            color = P.text, fontSize = 16.sp)
                        Line()
                    }
                    Text("Add your own platform", Modifier.fillMaxWidth().clickable { addingTab = false; nav.go(Screen.Platforms) }
                        .padding(vertical = 11.dp), color = P.blue, fontSize = 16.sp)
                }
            },
            confirmButton = { TextButton(onClick = { addingTab = false }) { Text("Close", color = P.sub) } },
        )
    }

    val m = chosen
    if (m != null) {
        AlertDialog(
            onDismissRequest = { chosen = null },
            title = { Text(if (m.fromMe) "Your message · ${m.channel}" else "Their message · ${m.channel}") },
            text = { Text(m.text.take(300), color = P.text) },
            confirmButton = {
                Row {
                    TextButton(onClick = { chosen = null; selected.add(m.id) }) { Text("Choose more") }
                    if (!m.fromMe) TextButton(onClick = { chosen = null; nav.go(Screen.AiReply(contactId, m.id)) }) { Text("AI reply to this") }
                }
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

/** How a message looks on each platform: WhatsApp green, email as a card, ClickUp purple, SMS like iMessage. */
private data class Look(val inBg: Color, val outBg: Color, val outText: Color, val accent: Color, val card: Boolean = false)

private fun lookOf(channel: String): Look = when (channel.lowercase()) {
    "whatsapp" -> Look(Color.White, Color(0xFFD9FDD3), Color(0xFF111B21), Color(0xFF1FA855))
    "email" -> Look(Color.White, Color(0xFFEAF2FD), Color(0xFF1C1C1E), Color(0xFF0A66C2), card = true)
    "clickup" -> Look(Color.White, Color(0xFFEFEBFF), Color(0xFF1C1C1E), Color(0xFF7B68EE))
    "sms" -> Look(Color(0xFFE9E9EB), Color(0xFF0A84FF), Color.White, Color(0xFF34C759))
    "linkedin" -> Look(Color.White, Color(0xFFE8F1FB), Color(0xFF1C1C1E), Color(0xFF0A66C2))
    "upwork" -> Look(Color.White, Color(0xFFE9F7E6), Color(0xFF1C1C1E), Color(0xFF14A800))
    "fiverr" -> Look(Color.White, Color(0xFFE6F7EE), Color(0xFF1C1C1E), Color(0xFF1DBF73))
    "facebook" -> Look(Color.White, Color(0xFF0866FF), Color.White, Color(0xFF0866FF))
    "instagram" -> Look(Color.White, Color(0xFF7B3FE4), Color.White, Color(0xFFD62976))
    else -> Look(Color.White, Color(0xFF0066CC), Color.White, Color(0xFF6C6C70))
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Bubble(m: Message, showChannel: Boolean, isSelected: Boolean, onMedia: (String) -> Unit,
                   onClick: () -> Unit, onLongClick: () -> Unit) {
    val look = lookOf(m.channel)
    val ring = if (isSelected) Modifier.border(2.5.dp, P.blue, RoundedCornerShape(18.dp)) else Modifier
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (look.card) Alignment.Start else if (m.fromMe) Alignment.End else Alignment.Start) {
        if (!m.fromMe && !m.senderName.isNullOrBlank()) {
            Text(m.senderName, Modifier.padding(start = 10.dp, bottom = 2.dp), color = P.purple, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        if (look.card) {
            // Email: a full-width card with who wrote it, like a mail thread.
            Column(Modifier.fillMaxWidth().then(ring).clip(RoundedCornerShape(14.dp))
                .background(if (m.fromMe) look.outBg else look.inBg)
                .combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(14.dp)) {
                Text((if (m.fromMe) "You wrote" else "They wrote") + (m.subject?.let { " · $it" } ?: ""), color = look.accent,
                    fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(m.text, color = P.text, fontSize = 15.sp)
            }
        } else {
            Row(Modifier.widthIn(max = 310.dp).height(IntrinsicSize.Min).then(ring).clip(RoundedCornerShape(18.dp))
                .background(if (m.fromMe) look.outBg else look.inBg)
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)) {
                if (m.channel.equals("ClickUp", true) && !m.fromMe) {
                    Box(Modifier.width(4.dp).fillMaxHeight().background(look.accent))
                }
                Text(m.text, Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                    color = if (m.fromMe) look.outText else P.text, fontSize = 15.5.sp)
            }
        }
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
        Row(Modifier.padding(top = 2.dp, start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (showChannel) {
                Box(Modifier.size(7.dp).clip(RoundedCornerShape(50)).background(look.accent))
                Spacer(Modifier.width(5.dp))
            }
            Text(
                buildString {
                    append(shortTime(m.sentAt))
                    append(" · ").append(m.channel)
                    if (m.incomplete) append(" · incomplete")
                    if (isSelected) append(" · chosen")
                },
                color = P.sub, fontSize = 12.sp,
            )
        }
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
fun AddMessageScreen(api: Api, nav: Nav, contactId: String?, startChannel: String? = null) {
    var contact by remember { mutableStateOf<Contact?>(null) }
    var direction by remember { mutableStateOf("in") }
    var channel by remember { mutableStateOf(startChannel ?: "WhatsApp") }
    var subject by remember { mutableStateOf("") }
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
                items(PlatformList.names) { ch -> Pill(ch, channel == ch) { channel = ch } }
            }
            SectionTitle("Message")
            if (channel.equals("Email", true)) {
                Field(subject, { subject = it }, "Subject", Modifier.padding(horizontal = 16.dp))
                Spacer(Modifier.height(8.dp))
            }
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
                            val r = api.addMessages(c.id, listOf(NewMessage(direction, text.trim(), sentAt, channel, "manual",
                                subject = subject.trim().ifEmpty { null }.takeIf { channel.equals("Email", true) })))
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

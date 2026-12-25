package com.adveriumlab.replify.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adveriumlab.replify.data.Api
import com.adveriumlab.replify.data.PlatformList
import com.adveriumlab.replify.data.Contact
import com.adveriumlab.replify.data.NewMessage
import com.adveriumlab.replify.data.ParseResult
import com.adveriumlab.replify.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.zip.ZipInputStream

private const val MAX_TEXT_BYTES = 12 * 1024 * 1024     // the chat text itself; a .zip with media may be much bigger
private const val SAVE_BATCH = 2000

/**
 * Paste from copy (WhatsApp, ClickUp, Email or any chat) or import a WhatsApp "Export chat" file.
 * The server splits the text; nothing is saved until you tap Save.
 */
@Composable
fun PasteScreen(api: Api, store: Store, nav: Nav, contactId: String?, importMode: Boolean, sharedText: String?, openMenu: () -> Unit,
                fileUri: String? = null, nameHint: String? = null, startChannel: String? = null) {
    var contact by remember { mutableStateOf<Contact?>(null) }
    var channel by remember { mutableStateOf(startChannel ?: "WhatsApp") }
    var text by remember { mutableStateOf(sharedText ?: "") }
    var fileNote by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<ParseResult?>(null) }
    var meSender by remember { mutableStateOf<String?>(null) }
    val fromMe = remember { mutableStateListOf<Boolean>() }      // used when the AI split the text
    var skipMedia by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var done by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    LaunchedEffect(contactId) {
        if (contactId != null) try { contact = api.contact(contactId) } catch (e: Exception) { error = e.message }
    }

    // A WhatsApp export shared straight to Replify: read it at once.
    LaunchedEffect(fileUri) {
        if (fileUri == null) return@LaunchedEffect
        try {
            val (name, content) = withContext(Dispatchers.IO) { readChatFile(context, Uri.parse(fileUri)) }
            text = content
            fileNote = "$name · ${content.lines().size} lines"
        } catch (e: Exception) {
            error = e.message ?: "Could not read the exported chat."
        }
    }

    suspend fun split(c: Contact) {
        busy = true
        error = null
        done = null
        try {
            val offset = ZoneId.systemDefault().rules.getOffset(Instant.now()).totalSeconds / 60
            val r = api.parse(text, c.name, offset)
            result = r
            fromMe.clear()
            r.messages.forEach { fromMe.add(it.sender == "me") }
            meSender = guessMe(r, c.name, store.userName)
        } catch (e: Exception) {
            error = e.message
        } finally {
            busy = false
        }
    }

    // Shared export: as soon as the client is chosen, split the chat into messages.
    LaunchedEffect(contact?.id, text.isNotBlank()) {
        val c = contact
        if (fileUri != null && c != null && text.isNotBlank() && result == null && !busy) split(c)
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val (name, content) = withContext(Dispatchers.IO) { readChatFile(context, uri) }
                    text = content
                    fileNote = "$name · ${content.lines().size} lines"
                    result = null
                    error = null
                } catch (e: Exception) {
                    error = e.message ?: "Could not read the file."
                }
            }
        }
    }

    val isRoot = nav.stack.size == 1
    Column(Modifier.fillMaxSize()) {
        if (isRoot) TopBar(Icons.Filled.Menu, "Open menu", openMenu, "")
        else TopBar(Icons.AutoMirrored.Filled.ArrowBack, "Back", { nav.back() }, "")
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            BigTitle(if (importMode) "Import chat" else "Paste from copy",
                if (importMode) "WhatsApp → chat → ⋮ → More → Export chat → Without media → Replify or Files"
                else "Select messages in WhatsApp, ClickUp, Email or any chat, copy, and paste here.")
            val c = contact
            if (c == null) {
                if (fileNote != null) InfoBox("Chat file ready: ${fileNote}. Choose the client it belongs to." +
                    (nameHint?.let { " WhatsApp calls this chat \"$it\"." } ?: ""))
                if (error != null) ErrorBox(error ?: "")
                ContactPicker(api, nav, nameHint ?: "") { contact = it }
            } else {
                Group {
                    RowItem(c.name, c.business, lead = { Avatar(c.name, 34) },
                        trail = { if (contactId == null) Text("Change", color = P.blue) },
                        onClick = { if (contactId == null) { contact = null; result = null } })
                }
                SectionTitle("Channel")
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(PlatformList.names) { ch -> Pill(ch, channel == ch) { channel = ch } }
                }

                if (importMode) {
                    SectionTitle("File")
                    SoftButton(if (fileNote == null) "Choose the exported file (.txt or .zip)" else "Choose another file",
                        { picker.launch(arrayOf("text/plain", "application/zip", "application/x-zip-compressed", "*/*")) },
                        Modifier.padding(horizontal = 16.dp).fillMaxWidth())
                    if (fileNote != null) Text(fileNote ?: "", Modifier.padding(horizontal = 32.dp, vertical = 6.dp), color = P.sub)
                } else {
                    SectionTitle("Pasted text")
                    Field(text, { text = it; result = null }, "Paste here", Modifier.padding(horizontal = 16.dp), singleLine = false, minLines = 6)
                }

                if (result == null) {
                    Spacer(Modifier.height(14.dp))
                    PrimaryButton("Split into messages", modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
                        enabled = text.isNotBlank(), busy = busy, onClick = { scope.launch { split(c) } })
                }

                val r = result
                if (r != null) {
                    if (r.method == "pattern") {
                        SectionTitle("Which name is you?")
                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(r.senders) { s -> Pill(s, meSender == s) { meSender = s } }
                            item { Pill("None of these", meSender == null) { meSender = null } }
                        }
                    } else {
                        InfoBox(if (r.method == "ai") "The AI split the text. Check who wrote each message." else "No dates found, so this is one message. Check who wrote it.")
                    }
                    val mediaCount = r.messages.count { it.media }
                    if (mediaCount > 0) {
                        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = skipMedia, onCheckedChange = { skipMedia = it })
                            Text("Skip $mediaCount media placeholders (\"<Media omitted>\")", color = P.text, fontSize = 14.5.sp)
                        }
                    }
                    SectionTitle("${r.messages.size} messages · check who said what")
                    Group {
                        r.messages.take(150).forEachIndexed { i, m ->
                            if (i > 0) Line()
                            val mine = if (r.method == "pattern") m.sender == meSender else fromMe.getOrElse(i) { false }
                            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (r.method == "pattern") {
                                        Chip(if (mine) "Me" else c.name.substringBefore(' '), if (mine) ChipKind.Blue else ChipKind.Plain)
                                    } else {
                                        Pill(c.name.substringBefore(' '), !mine) { fromMe[i] = false }
                                        Pill("Me", mine) { fromMe[i] = true }
                                    }
                                    Text(shortTime(m.sentAt), color = P.sub, fontSize = 13.sp)
                                    if (m.media) Chip("Media", ChipKind.Amber)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(m.text, color = P.text, fontSize = 15.sp, maxLines = 4, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (r.messages.size > 150) {
                            Line()
                            Text("…and ${r.messages.size - 150} more", Modifier.padding(16.dp), color = P.sub)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    PrimaryButton("Save messages", modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(), busy = busy, onClick = {
                        busy = true
                        error = null
                        val now = OffsetDateTime.now()
                        val n = r.messages.size
                        val list = r.messages.mapIndexedNotNull { i, m ->
                            if (skipMedia && m.media) return@mapIndexedNotNull null
                            val mine = if (r.method == "pattern") m.sender == meSender else fromMe.getOrElse(i) { false }
                            // Without a date, keep the order by spacing them one second apart, ending now.
                            val at = m.sentAt ?: now.minusSeconds((n - i).toLong())
                            NewMessage(if (mine) "out" else "in", m.text, at, channel, if (importMode) "export" else "paste")
                        }
                        scope.launch {
                            try {
                                // Long chats are sent in parts so one request never gets too big.
                                var saved = 0
                                var skipped = 0
                                list.chunked(SAVE_BATCH).forEach { part ->
                                    val res = api.addMessages(c.id, part)
                                    saved += res.saved
                                    skipped += res.skipped
                                }
                                done = "Saved $saved new message(s) to ${c.name}'s chat." + if (skipped > 0) " $skipped were already saved." else ""
                                result = null
                                if (!importMode) text = ""
                            } catch (e: Exception) {
                                error = e.message
                            } finally {
                                busy = false
                            }
                        }
                    })
                    Text("Nothing is saved until you tap Save. The same message is never saved twice.",
                        Modifier.padding(horizontal = 32.dp, vertical = 8.dp), color = P.sub, fontSize = 13.sp)
                }
                if (error != null) ErrorBox(error ?: "")
                if (done != null) {
                    InfoBox(done ?: "")
                    PrimaryButton("Open ${c.name}'s chat", { nav.go(Screen.Client(c.id)) }, Modifier.padding(horizontal = 16.dp).fillMaxWidth())
                }
            }
        }
    }
}

/** If there are two names and one is the client, the other one is you. */
private fun guessMe(r: ParseResult, contactName: String, myName: String?): String? {
    if (r.method != "pattern") return null
    myName?.let { mine -> r.senders.firstOrNull { it.equals(mine, ignoreCase = true) }?.let { return it } }
    val others = r.senders.filterNot { it.equals(contactName, ignoreCase = true) || contactName.startsWith(it, ignoreCase = true) }
    return if (others.size == 1) others.first() else null
}

/**
 * Reads a WhatsApp export: a .txt file, or the chat .txt inside a .zip (photos and voice in the zip are skipped).
 * The zip is read as a stream, so an export "with media" works too.
 */
private fun readChatFile(context: Context, uri: Uri): Pair<String, String> {
    val resolver = context.contentResolver
    val name = try {
        resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    } catch (_: Exception) { null } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "chat.txt"
    val head = resolver.openInputStream(uri)?.use { input ->
        val b = ByteArray(4)
        val n = input.read(b)
        if (n <= 0) ByteArray(0) else b.copyOf(n)
    } ?: throw IllegalStateException("Could not open the file.")
    val isZip = head.size >= 2 && head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte()
    if (!isZip) {
        val bytes = resolver.openInputStream(uri)?.use { readLimited(it) } ?: throw IllegalStateException("Could not open the file.")
        return name to bytes.toString(Charsets.UTF_8)
    }
    resolver.openInputStream(uri)?.use { input ->
        ZipInputStream(input.buffered()).use { zip ->
            var best: Pair<String, String>? = null
            var entry = zip.nextEntry
            while (entry != null) {
                val n = entry.name.substringAfterLast('/')
                if (!entry.isDirectory && n.endsWith(".txt", ignoreCase = true)) {
                    val found = n to readLimited(zip).toString(Charsets.UTF_8)
                    // WhatsApp names it "_chat.txt" (iPhone) or "WhatsApp Chat with ….txt" (Android).
                    if (n.equals("_chat.txt", true) || n.contains("WhatsApp", true)) return found
                    if (best == null) best = found
                }
                entry = zip.nextEntry
            }
            best?.let { return it }
        }
    }
    throw IllegalStateException("No chat text (.txt) found in the zip file.")
}

private fun readLimited(input: java.io.InputStream): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(64 * 1024)
    while (true) {
        val n = input.read(buf)
        if (n < 0) break
        out.write(buf, 0, n)
        if (out.size() > MAX_TEXT_BYTES) throw IllegalStateException("The chat text is too large (over 12 MB). Export a shorter chat.")
    }
    return out.toByteArray()
}

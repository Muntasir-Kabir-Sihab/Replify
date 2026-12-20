package com.adveriumlab.replify.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.adveriumlab.replify.data.Api
import com.adveriumlab.replify.data.Contact
import com.adveriumlab.replify.data.MEDIA_KINDS
import com.adveriumlab.replify.data.MediaItem
import com.adveriumlab.replify.data.sizeText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

fun kindIcon(kind: String): ImageVector = when (kind) {
    "image" -> Icons.Filled.Star
    "audio" -> Icons.Filled.PlayArrow
    "video" -> Icons.Filled.AccountBox
    else -> Icons.Filled.Create
}

fun kindColor(kind: String): Color = when (kind) {
    "image" -> Color(0xFF34A853)
    "audio" -> Color(0xFFE8890C)
    "video" -> Color(0xFF6B3FB8)
    else -> Color(0xFF1A73E8)
}

private fun aiLine(m: MediaItem): String? = when (m.aiStatus) {
    "pending" -> "AI is reading…"
    "done" -> m.aiText?.lineSequence()?.firstOrNull { it.isNotBlank() }?.take(120)
    "failed" -> "Not read: " + (m.aiError ?: "error")
    "unsupported" -> if (m.kind == "video") "Stored (the AI does not read videos)" else (m.aiError ?: "Stored only")
    else -> null
}

/** Where a downloaded copy is kept on the phone (cleared by Android when space is low). */
private fun cacheFile(context: Context, m: MediaItem): File =
    File(File(context.cacheDir, "media/${m.id}"), m.filename.replace('/', '_'))

/** Opens a downloaded file in another app (gallery, music player, PDF reader …). */
fun openFile(context: Context, file: File, mime: String) {
    val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
    val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        context.startActivity(Intent.createChooser(intent, "Open with"))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "No app on this phone can open this file.", Toast.LENGTH_LONG).show()
    }
}

private fun decodePreview(file: File, maxSide: Int = 1400): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    if (bounds.outWidth <= 0) return null
    var sample = 1
    while (bounds.outWidth / sample > maxSide || bounds.outHeight / sample > maxSide) sample *= 2
    return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
}

@Composable
fun MediaRow(m: MediaItem, showClient: Boolean, onClick: () -> Unit) {
    val parts = listOfNotNull(if (showClient) m.contactName else null, sizeText(m.size), shortTime(m.createdAt))
    RowItem(
        title = m.caption?.takeIf { it.isNotBlank() } ?: m.filename,
        subtitle = parts.joinToString(" · ") + (aiLine(m)?.let { "\n$it" } ?: ""),
        lead = { Tile(kindIcon(m.kind), kindColor(m.kind)) },
        onClick = onClick,
    )
}

// ------------------------------------------------------------ Files

@Composable
fun FilesScreen(api: Api, nav: Nav, openMenu: () -> Unit) {
    var kind by remember { mutableStateOf<String?>(null) }
    var q by remember { mutableStateOf("") }
    var list by remember { mutableStateOf<List<MediaItem>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(kind, reload) {
        error = null
        try { list = api.mediaList(kind = kind, q = q) } catch (e: Exception) { error = e.message }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(Icons.Filled.Menu, "Open menu", openMenu) {
            IconButton(onClick = { reload++ }) { Icon(Icons.Filled.Refresh, contentDescription = "Refresh", tint = P.blue) }
        }
        BigTitle("Files", "Photos, voice, video and documents from your clients")
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Pill("All", kind == null) { kind = null } }
            items(MEDIA_KINDS.entries.toList()) { (k, label) -> Pill(label, kind == k) { kind = k } }
        }
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Field(q, { q = it }, "Search names, captions and what the AI read", Modifier.weight(1f))
            SoftButton("Find", { reload++ })
        }
        if (error != null) ErrorBox(error ?: "") { reload++ }
        val l = list
        when {
            l == null && error == null -> Loading()
            l != null && l.isEmpty() -> InfoBox("No files yet. In WhatsApp, long-press a photo, voice message or document → Share → Replify. Or open a client and tap \"Attach\".")
            l != null -> LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                item {
                    Group {
                        l.forEachIndexed { i, m ->
                            if (i > 0) Line()
                            MediaRow(m, showClient = true) { nav.go(Screen.MediaDetail(m.id)) }
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------ one file

@Composable
fun MediaDetailScreen(api: Api, nav: Nav, id: String) {
    val context = LocalContext.current
    var item by remember { mutableStateOf<MediaItem?>(null) }
    var preview by remember { mutableStateOf<ImageBitmap?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    var confirmDelete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(reload) {
        error = null
        try {
            val m = api.mediaItem(id)
            item = m
            if (m.kind == "image" && preview == null && m.mime != "image/heic" && m.mime != "image/heif") {
                val f = api.downloadMedia(m.id, cacheFile(context, m))
                preview = withContext(Dispatchers.Default) { decodePreview(f) }
            }
        } catch (e: Exception) { error = e.message }
    }
    // While the AI is still reading, look again every few seconds.
    LaunchedEffect(item?.aiStatus) {
        if (item?.aiStatus == "pending") {
            kotlinx.coroutines.delay(4000)
            reload++
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(Icons.AutoMirrored.Filled.ArrowBack, "Back", { nav.back() }, item?.filename ?: "")
        val m = item
        if (error != null) ErrorBox(error ?: "") { reload++ }
        if (m == null) {
            if (error == null) Loading()
        } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            val p = preview
            if (p != null) {
                Image(p, contentDescription = m.caption ?: m.filename,
                    modifier = Modifier.padding(16.dp).fillMaxWidth().heightIn(max = 420.dp).clip(RoundedCornerShape(14.dp)),
                    contentScale = ContentScale.Fit)
            }
            Group {
                RowItem(m.filename, listOfNotNull(MEDIA_KINDS[m.kind], sizeText(m.size), fullTime(m.createdAt)).joinToString(" · "),
                    lead = { Tile(kindIcon(m.kind), kindColor(m.kind)) })
                Line()
                RowItem("Client", trail = { Text(m.contactName ?: "", color = P.sub) }, onClick = { nav.go(Screen.Client(m.contactId)) })
                if (!m.caption.isNullOrBlank()) {
                    Line()
                    RowItem("Caption", m.caption)
                }
            }
            SectionTitle(when (m.kind) { "audio" -> "What was said"; "document" -> "Text in the file"; else -> "What the AI sees" })
            Group {
                Column(Modifier.padding(16.dp)) {
                    when (m.aiStatus) {
                        "done" -> SelectionContainer { Text(m.aiText ?: "", fontSize = 15.sp, color = P.text) }
                        "pending" -> Text("The AI is reading the file…", color = P.sub)
                        "failed" -> Text(m.aiError ?: "Could not read the file.", color = P.red)
                        "unsupported" -> Text(if (m.kind == "video") "Videos are stored only; the AI does not watch them." else (m.aiError ?: "Stored only."), color = P.sub)
                        else -> Text("Not read yet.", color = P.sub)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.padding(horizontal = 16.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton("Open", {
                    busy = true
                    scope.launch {
                        try { openFile(context, api.downloadMedia(m.id, cacheFile(context, m)), m.mime) } catch (e: Exception) { error = e.message }
                        busy = false
                    }
                }, busy = busy)
                if (m.kind != "video" && m.aiStatus in setOf("failed", "unsupported", "done", "none")) {
                    SoftButton("Read again", {
                        busy = true
                        scope.launch {
                            try { item = api.readMediaAgain(m.id) } catch (e: Exception) { error = e.message }
                            busy = false
                        }
                    }, enabled = !busy)
                }
                SoftButton("Delete", { confirmDelete = true }, danger = true)
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this file?") },
            text = { Text("It goes to the Trash for 30 days. The message in the chat stays.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        try { api.deleteMedia(id); nav.back() } catch (e: Exception) { error = e.message }
                    }
                }) { Text("Delete", color = P.red, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

// ------------------------------------------------------------ sending files to the server

/** Asks who sent the file(s) and an optional caption, then uploads them one by one. */
@Composable
fun UploadPanel(api: Api, contact: Contact, uris: List<Uri>, onFinished: (Int) -> Unit, onCancel: (() -> Unit)? = null) {
    val context = LocalContext.current
    val names = remember(uris) { uris.map { api.describeFile(context.contentResolver, it).first } }
    var fromMe by remember { mutableStateOf(false) }
    var caption by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var done by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var notes by remember { mutableStateOf<List<String>>(emptyList()) }
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxWidth()) {
        SectionTitle(if (uris.size == 1) "File for ${contact.name}" else "${uris.size} files for ${contact.name}")
        Group {
            names.forEachIndexed { i, n ->
                if (i > 0) Line()
                RowItem(n, if (i < done) "Saved" else null)
            }
        }
        SectionTitle("Who sent it?")
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("${contact.name} sent it", !fromMe) { fromMe = false }
            Pill("I sent it", fromMe) { fromMe = true }
        }
        Spacer(Modifier.height(8.dp))
        Field(caption, { caption = it }, "Caption (optional)", Modifier.padding(horizontal = 16.dp), singleLine = false)
        if (error != null) ErrorBox(error ?: "")
        notes.forEach { InfoBox(it) }
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (onCancel != null) SoftButton("Cancel", onCancel, enabled = !busy)
            PrimaryButton(if (busy) "Saving ${done + 1} of ${uris.size}…" else "Save", {
                busy = true
                error = null
                scope.launch {
                    val found = mutableListOf<String>()
                    for ((i, u) in uris.withIndex()) {
                        if (i < done) continue
                        try {
                            val r = api.uploadMedia(context.contentResolver, u, contact.id, fromMe, caption.ifBlank { null })
                            if (r.duplicate) found += "\"${r.filename}\" was already saved."
                            done = i + 1
                        } catch (e: Exception) {
                            error = "\"${names[i]}\": ${e.message}"
                            break
                        }
                    }
                    notes = found
                    busy = false
                    if (done == uris.size) onFinished(done)
                }
            }, Modifier.weight(1f), busy = busy)
        }
    }
}

/** Opened when files are shared to Replify from WhatsApp or another app. */
@Composable
fun ShareFilesScreen(api: Api, nav: Nav, uris: List<String>) {
    var contact by remember { mutableStateOf<Contact?>(null) }
    val parsed = remember(uris) { uris.map { Uri.parse(it) } }
    val context = LocalContext.current
    Column(Modifier.fillMaxSize()) {
        TopBar(Icons.AutoMirrored.Filled.ArrowBack, "Back", { if (contact != null) contact = null else nav.root(Screen.Today) }, "Save files")
        Box(Modifier.weight(1f).fillMaxWidth().background(P.ground)) {
            val c = contact
            if (c == null) {
                ContactPicker(api, nav) { contact = it }
            } else {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    UploadPanel(api, c, parsed, onFinished = { n ->
                        Toast.makeText(context, if (n == 1) "Saved" else "$n files saved", Toast.LENGTH_SHORT).show()
                        nav.root(Screen.Today)
                        nav.go(Screen.Client(c.id))
                    }, onCancel = { contact = null })
                }
            }
        }
    }
}

package com.adveriumlab.replify.ui

import android.app.Activity
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adveriumlab.replify.Replify
import com.adveriumlab.replify.data.Api
import com.adveriumlab.replify.data.CHANNELS
import com.adveriumlab.replify.data.Contact
import com.adveriumlab.replify.data.NewMessage
import kotlinx.coroutines.launch

/**
 * Opened from the floating icon: "Paste a copied message".
 * Copy a client's message in any app (Messenger, Gmail, Upwork …), tap the icon, pick the client and save.
 */
@Composable
fun QuickPasteScreen(api: Api, nav: Nav, channelHint: String, contactHint: String?) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val focused = LocalWindowInfo.current.isWindowFocused
    val scope = rememberCoroutineScope()
    val cap = Replify.capture

    var text by remember { mutableStateOf("") }
    var triedClipboard by remember { mutableStateOf(false) }
    var channel by remember { mutableStateOf(if (channelHint in CHANNELS) channelHint else "Other") }
    var fromMe by remember { mutableStateOf(false) }
    var sender by remember { mutableStateOf("") }
    var all by remember { mutableStateOf<List<Contact>?>(null) }
    var query by remember { mutableStateOf("") }
    var chosen by remember { mutableStateOf<Contact?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    // Android lets an app read the clipboard only while it is on screen and focused.
    LaunchedEffect(focused) {
        if (focused && !triedClipboard) {
            triedClipboard = true
            val clip = clipboard.getText()?.text?.trim().orEmpty()
            if (clip.isNotEmpty() && text.isEmpty()) text = clip
        }
    }
    LaunchedEffect(Unit) {
        try {
            val list = api.contacts()
            all = list
            val want = contactHint ?: cap.quickContactId
            chosen = list.firstOrNull { it.id == want }
        } catch (e: Exception) { error = e.message }
    }

    fun leave() {
        // Back to the app the message was copied from.
        nav.root(Screen.Today)
        (context as? Activity)?.moveTaskToBack(true)
    }

    fun save(thenReply: Boolean) {
        val c = chosen ?: return
        busy = true
        error = null
        scope.launch {
            try {
                val r = api.addMessages(c.id, listOf(NewMessage(if (fromMe) "out" else "in", text.trim(), null, channel, "paste",
                    senderName = sender.trim().ifEmpty { null })))
                cap.quickContactId = c.id
                Toast.makeText(context, if (r.saved > 0) "Saved for ${c.name}" else "Already saved", Toast.LENGTH_SHORT).show()
                if (thenReply) {
                    nav.root(Screen.Today)
                    nav.go(Screen.AiReply(c.id, null))
                } else {
                    leave()
                }
            } catch (e: Exception) { error = e.message }
            busy = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(Icons.AutoMirrored.Filled.ArrowBack, "Back", { leave() }, "Paste a copied message")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            Field(text, { text = it }, "The message", Modifier.padding(horizontal = 16.dp), singleLine = false, minLines = 4,
                placeholder = "Copy the message in the other app first. It appears here.")
            if (text.isEmpty()) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    SoftButton("Paste from clipboard", {
                        val clip = clipboard.getText()?.text?.trim().orEmpty()
                        if (clip.isEmpty()) error = "Nothing is copied. Copy the message first." else text = clip
                    })
                }
            }

            SectionTitle("Who wrote it?")
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("The client", !fromMe) { fromMe = false }
                Pill("Me", fromMe) { fromMe = true }
            }

            SectionTitle("Where did it come from?")
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(CHANNELS) { ch -> Pill(ch, channel == ch) { channel = ch } }
            }

            SectionTitle("Which client?", "New client") { nav.go(Screen.ContactEdit(null)) }
            val c = chosen
            if (c != null) {
                Group {
                    RowItem(c.name, c.business, lead = { Avatar(c.name, 36) },
                        trail = { Icon(Icons.Filled.Check, contentDescription = "Chosen", tint = P.green) },
                        onClick = { chosen = null })
                }
                Text("Tap to choose someone else", Modifier.padding(start = 20.dp, top = 4.dp), color = P.sub, fontSize = 13.sp)
            } else {
                Field(query, { query = it }, "Search clients", Modifier.padding(horizontal = 16.dp))
                Spacer(Modifier.height(8.dp))
                val list = all
                if (list == null) {
                    Text("Loading clients…", Modifier.padding(16.dp), color = P.sub)
                } else {
                    val shown = list.filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) ||
                        (it.business?.contains(query.trim(), ignoreCase = true) == true) }.take(12)
                    if (shown.isEmpty()) Text("No client found. Tap New client.", Modifier.padding(16.dp), color = P.sub)
                    else Group {
                        shown.forEachIndexed { i, x ->
                            if (i > 0) Line()
                            RowItem(x.name, x.business, lead = { Avatar(x.name, 36) }, onClick = { chosen = x })
                        }
                    }
                }
            }
            if (c != null && c.isGroup && !fromMe) {
                Spacer(Modifier.height(8.dp))
                Field(sender, { sender = it }, "Who wrote it in the group? (optional)", Modifier.padding(horizontal = 16.dp))
            }
            if (error != null) ErrorBox(error ?: "")
        }
        Row(Modifier.fillMaxWidth().background(P.card).padding(12.dp).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val ready = chosen != null && text.isNotBlank() && !busy
            SoftButton("Save", { save(false) }, enabled = ready)
            if (!fromMe) PrimaryButton("Save & AI reply", { save(true) }, enabled = ready, busy = busy)
        }
    }
}

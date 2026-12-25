package com.adveriumlab.replify.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adveriumlab.replify.Replify
import com.adveriumlab.replify.data.AiSession
import com.adveriumlab.replify.data.Api
import com.adveriumlab.replify.data.Contact
import com.adveriumlab.replify.data.Mood
import com.adveriumlab.replify.data.NewMessage
import kotlinx.coroutines.launch
import java.time.OffsetDateTime

/** Explain -> ask what you want to say -> 3 replies. Replify never sends; you send it yourself. */
@Composable
fun AiReplyScreen(api: Api, nav: Nav, contactId: String, messageId: String?, messageIds: List<String> = emptyList(),
                  channel: String? = null) {
    var session by remember { mutableStateOf<AiSession?>(null) }
    var contact by remember { mutableStateOf<Contact?>(null) }
    var moods by remember { mutableStateOf<List<Mood>>(emptyList()) }
    var answer by remember { mutableStateOf("") }
    var moodId by remember { mutableStateOf<String?>(null) }
    var instruction by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf<String?>("Reading the message…") }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    fun start() {
        busy = "Reading the message…"
        error = null
        scope.launch {
            try {
                // Messages just read from WhatsApp may still be waiting on the phone: send them first.
                runCatching { Replify.capture.sendNow() }
                if (contact == null) contact = api.contact(contactId)
                if (moods.isEmpty()) moods = runCatching { api.moods() }.getOrDefault(emptyList())
                val s = api.startAi(contactId, messageId, messageIds, channel)
                session = s
                moodId = s.moodId ?: contact?.defaultMoodId
            } catch (e: Exception) {
                error = e.message
            } finally {
                busy = null
            }
        }
    }

    LaunchedEffect(Unit) { start() }

    fun writeReplies() {
        val s = session ?: return
        busy = "Writing 3 replies…"
        error = null
        scope.launch {
            try {
                session = api.writeReplies(s.id, answer.trim().ifEmpty { null }, moodId, instruction.trim().ifEmpty { null })
            } catch (e: Exception) {
                error = e.message
            } finally {
                busy = null
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(Icons.AutoMirrored.Filled.ArrowBack, "Back", { nav.back() }, "AI reply · ${contact?.name ?: ""}")
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            val s = session
            if (s != null) {
                SectionTitle("New message")
                Card { Text(s.messageText, fontSize = 16.sp, color = P.text) }

                val e = s.explanation
                if (e != null) {
                    SectionTitle("1 · What it means")
                    Card {
                        Text(e.meaning, fontSize = 16.5.sp, lineHeight = 25.sp, color = P.text)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            when (e.urgency) {
                                "high" -> Chip("Urgent", ChipKind.Red)
                                "low" -> Chip("Not urgent")
                                else -> Chip("Normal", ChipKind.Blue)
                            }
                            if (e.senderMood.isNotBlank()) Chip("Mood: ${e.senderMood}", ChipKind.Amber)
                            if (e.simple) Chip("Simple", ChipKind.Green)
                        }
                        e.requests.forEach { Text("• $it", Modifier.padding(top = 4.dp), color = P.text, fontSize = 15.sp) }
                    }

                    SectionTitle("2 · What do you want to say?")
                    Card {
                        if (e.questionForUser.isNotBlank()) {
                            Text(e.questionForUser, Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(P.purpleTint)
                                .padding(horizontal = 12.dp, vertical = 10.dp), color = P.purple, fontSize = 16.sp)
                            Spacer(Modifier.height(10.dp))
                        }
                        if (e.quickAnswers.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 8.dp)) {
                                items(e.quickAnswers) { q -> Pill(q, answer == q) { answer = q } }
                            }
                        }
                        Field(answer, { answer = it }, "In your own words",
                            singleLine = false, minLines = 2, placeholder = if (e.simple) "Optional for simple messages" else "e.g. no pause, lower budget 50%")
                        Spacer(Modifier.height(10.dp))
                        Text("MOOD", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = P.sub)
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item { Pill("Natural", moodId == null) { moodId = null } }
                            items(moods, key = { it.id }) { m -> Pill(m.name, moodId == m.id) { moodId = m.id } }
                        }
                        if (s.replies.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            Field(instruction, { instruction = it }, "Extra instruction (shorter, more formal…)")
                        }
                        Spacer(Modifier.height(12.dp))
                        PrimaryButton(if (s.replies.isEmpty()) "Write 3 replies" else "Write new replies", { writeReplies() },
                            Modifier.fillMaxWidth(), busy = busy != null)
                    }
                }

                if (s.replies.isNotEmpty()) {
                    SectionTitle("3 · Replies")
                    s.replies.forEachIndexed { i, r ->
                        Card(Modifier.padding(bottom = 10.dp)) {
                            Text("${i + 1} · ${r.label}".uppercase(), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = P.sub)
                            Spacer(Modifier.height(6.dp))
                            Text(r.text, fontSize = 16.sp, lineHeight = 23.sp, color = P.text)
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SoftButton("Copy", {
                                    clipboard.setText(AnnotatedString(r.text))
                                    Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                                }, Modifier.weight(1f))
                                PrimaryButton(putLabel(s.channel), { putInTextBox(context, contact, s.channel, r.text, Regex("^\\(Email subject: (.*)\\)").find(s.messageText)?.groupValues?.get(1)) { clipboard.setText(AnnotatedString(r.text)) } },
                                    Modifier.weight(1.4f))
                            }
                            TextButton(onClick = {
                                contact?.let { c ->
                                    scope.launch {
                                        try {
                                            api.addMessages(c.id, listOf(NewMessage("out", r.text, OffsetDateTime.now(), s.channel ?: "WhatsApp", "manual")))
                                            Toast.makeText(context, "Saved as your reply", Toast.LENGTH_SHORT).show()
                                        } catch (e: Exception) {
                                            error = e.message
                                        }
                                    }
                                }
                            }) { Text("I sent this, save it", color = P.blue) }
                        }
                    }
                    Text("Replify never sends messages. You always send them yourself.", Modifier.padding(horizontal = 32.dp, vertical = 6.dp),
                        color = P.sub, fontSize = 13.sp)
                }
            }
            if (error != null) ErrorBox(error ?: "", if (session == null) ({ start() }) else null)
            val b = busy
            if (b != null) {
                Spacer(Modifier.height(16.dp))
                Loading(b)
            }
        }
    }
}

@Composable
private fun Card(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(P.card).padding(14.dp)) {
        content()
    }
}

private fun putLabel(channel: String?) = when (channel) {
    "WhatsApp", null -> "Put in WhatsApp"
    "Email" -> "Put in email"
    "SMS" -> "Put in SMS"
    else -> if (channel != null && SITES.containsKey(channel)) "Copy & open $channel" else "Copy for $channel"
}

/** Inbox pages of platforms that have no "open with text" link: the reply is copied, then the inbox opens. */
private val SITES = mapOf(
    "LinkedIn" to "https://www.linkedin.com/messaging/", "Upwork" to "https://www.upwork.com/ab/messages/",
    "Fiverr" to "https://www.fiverr.com/inbox", "Facebook" to "https://www.facebook.com/messages/",
    "Instagram" to "https://www.instagram.com/direct/inbox/", "ClickUp" to "https://app.clickup.com/",
)

/** Opens the chat with the reply already in the text box. The user presses Send. */
private fun putInTextBox(context: Context, contact: Contact?, channel: String?, text: String, subject: String? = null, copy: () -> Unit) {
    fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
    try {
        when (channel ?: "WhatsApp") {
            "WhatsApp" -> {
                val digits = contact?.address("WhatsApp")?.filter { it.isDigit() }
                if (digits.isNullOrEmpty()) {
                    copy()
                    toast("Copied. Add the client's WhatsApp number to open the chat directly.")
                } else {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits?text=" + Uri.encode(text))))
                }
            }
            "Email" -> {
                val addr = contact?.address("Email")
                if (addr.isNullOrBlank()) {
                    copy()
                    toast("Copied. Add the client's email to open it directly.")
                } else {
                    val subj = subject?.let { "subject=" + Uri.encode(if (it.startsWith("Re:", true)) it else "Re: $it") + "&" } ?: ""
                    context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + Uri.encode(addr) + "?" + subj + "body=" + Uri.encode(text))))
                }
            }
            "SMS" -> {
                val number = (contact?.address("SMS") ?: contact?.address("Phone") ?: contact?.address("WhatsApp"))?.filter { it.isDigit() || it == '+' }
                if (number.isNullOrEmpty()) {
                    copy()
                    toast("Copied. Add the client's phone number to open SMS directly.")
                } else {
                    context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$number")).putExtra("sms_body", text))
                }
            }
            in SITES.keys -> {
                copy()
                toast("Copied. Paste it in $channel.")
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SITES.getValue(channel!!))))
            }
            else -> {
                copy()
                toast("Copied. Paste it in $channel.")
            }
        }
    } catch (e: ActivityNotFoundException) {
        copy()
        toast("Copied. The app to open was not found.")
    }
}

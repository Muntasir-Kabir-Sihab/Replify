package com.adveriumlab.replify.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Google Play asks for a clear, separate explanation and a "yes" from the person before an app asks for
 * Accessibility or notification access. These dialogs are that explanation; the answer is remembered.
 */
enum class Disclosure(val key: String, val title: String, val points: List<String>) {
    NOTIFICATIONS(
        "disclosure_notifications",
        "Reading WhatsApp notifications",
        listOf(
            "What Replify reads: the WhatsApp notifications on this phone (sender name and message text).",
            "What it keeps: only messages from the clients you marked \"Capture\". Everything else is ignored on the phone and never leaves it.",
            "Where it goes: the kept messages are saved to your Replify server so you can see them, get AI replies and reports. When you ask for an AI reply, the text needed is sent to the AI provider whose key you added.",
            "It is never sold or used for ads. You can switch it off any time in Replify → Screen icon & capture.",
        ),
    ),
    SCREEN(
        "disclosure_screen",
        "Accessibility: reading the open WhatsApp chat",
        listOf(
            "Replify uses Android's Accessibility service. It is not an accessibility tool for disabilities; it uses this service for these features:",
            "1. Read the WhatsApp chat you open, only for clients you marked \"Capture\", so messages that notifications cut short are saved in full.",
            "2. Show the round Replify button over the screen (AI reply, paste a copied message). In other apps it only notes which app is open; it never reads their content.",
            "Replify never types, taps or sends anything for you.",
            "Where it goes: the kept messages are saved to your Replify server, and, when you ask for a reply, the needed text goes to your chosen AI provider. Never sold, never used for ads.",
            "You can switch it off any time in Android settings or in Replify → Screen icon & capture.",
        ),
    ),
}

fun agreed(context: Context, d: Disclosure): Boolean =
    context.getSharedPreferences("replify_consent", Context.MODE_PRIVATE).getBoolean(d.key, false)

private fun saveAnswer(context: Context, d: Disclosure, yes: Boolean) =
    context.getSharedPreferences("replify_consent", Context.MODE_PRIVATE).edit().putBoolean(d.key, yes).apply()

@Composable
fun DisclosureDialog(context: Context, d: Disclosure, onAgree: () -> Unit, onDecline: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDecline,
        title = { Text(d.title) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                d.points.forEach { Text(it, fontSize = 15.sp, color = P.text) }
                Text("Tap \"Agree\" to continue to the Android setting. \"No thanks\" keeps it off.", fontSize = 13.5.sp, color = P.sub)
            }
        },
        confirmButton = { TextButton(onClick = { saveAnswer(context, d, true); onAgree() }) { Text("Agree", fontWeight = FontWeight.SemiBold) } },
        dismissButton = { TextButton(onClick = { saveAnswer(context, d, false); onDecline() }) { Text("No thanks") } },
    )
}

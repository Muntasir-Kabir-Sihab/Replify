package com.adveriumlab.replify

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.adveriumlab.replify.ui.AppRoot
import com.adveriumlab.replify.ui.ReplifyTheme
import com.adveriumlab.replify.ui.Screen

class MainActivity : ComponentActivity() {

    // Where to start: text shared from another app opens "Paste from copy";
    // the floating icon opens the AI reply for that client.
    private var startScreen by mutableStateOf<Screen?>(null)
    private var openCount by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Replify.init(this)
        com.adveriumlab.replify.ui.ThemeChoice.mode = Replify.store.theme
        startScreen = screenFor(intent)
        setContent {
            ReplifyTheme {
                // A new share or icon tap restarts the screens at the right place.
                key(openCount) {
                    AppRoot(Replify.api, Replify.store, startScreen)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val s = screenFor(intent)
        if (s != null) {
            startScreen = s
            openCount++
        }
    }

    override fun onResume() {
        super.onResume()
        // Send anything waiting and keep the tracked list fresh whenever the app is opened.
        Replify.capture.refreshTracked()
        Replify.capture.refreshConfig()
        Replify.capture.sendSoon()
        lifecycleScope.launch { Replify.updater.check() }      // at most every 3 hours
    }

    private fun screenFor(intent: Intent?): Screen? {
        if (intent == null) return null
        if (intent.action == ACTION_QUICK_PASTE) {
            return Screen.QuickPaste(intent.getStringExtra(EXTRA_CHANNEL) ?: "Other", intent.getStringExtra(EXTRA_CONTACT_ID))
        }
        if (intent.action == ACTION_OPEN_AI) {
            val id = intent.getStringExtra(EXTRA_CONTACT_ID)
            if (!id.isNullOrBlank()) return Screen.AiReply(id, null)
        }
        if (intent.action == Intent.ACTION_SEND) {
            // A WhatsApp "Export chat" file goes to Import chat (its messages are added to the client's chat);
            // shared text (a copied chat) goes to Paste; any other file (photo, voice, document) goes to Save files.
            val text = intent.getStringExtra(Intent.EXTRA_TEXT)
            val stream = streamOf(intent)
            if (stream != null) {
                chatExport(intent, listOf(stream))?.let { return it }
                return Screen.ShareFiles(listOf(stream.toString()))
            }
            if (!text.isNullOrBlank()) return Screen.Paste(null, false, text)
        }
        if (intent.action == Intent.ACTION_SEND_MULTIPLE) {
            val list = streamsOf(intent)
            chatExport(intent, list)?.let { return it }
            if (list.isNotEmpty()) return Screen.ShareFiles(list.take(10).map { it.toString() })
        }
        return null
    }

    /**
     * WhatsApp's "Export chat" shares one .txt (or a .zip with the .txt and media), with a subject like
     * "WhatsApp Chat with Rahim". Returns the Import screen for it, or null when the share is something else.
     */
    private fun chatExport(intent: Intent, uris: List<Uri>): Screen? {
        if (uris.isEmpty()) return null
        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty()
        val names = uris.map { it to displayName(it) }
        val fromWhatsApp = subject.contains("WhatsApp", ignoreCase = true) ||
            intent.`package`?.contains("whatsapp") == true ||
            names.any { (_, n) -> n.contains("WhatsApp", ignoreCase = true) || n.equals("_chat.txt", ignoreCase = true) }
        val chat = names.firstOrNull { (_, n) -> n.endsWith(".txt", ignoreCase = true) }
            ?: names.firstOrNull { (_, n) -> n.endsWith(".zip", ignoreCase = true) }
        if (chat == null) return null
        // A single .txt shared on its own is almost always a chat export, even from a file manager.
        if (!fromWhatsApp && !(uris.size == 1 && chat.second.endsWith(".txt", ignoreCase = true))) return null
        val hint = Regex("(?i)(?:WhatsApp (?:Chat|চ্যাট) (?:with|-)\\s*)(.+?)(?:\\.(?:txt|zip))?$")
            .find(subject.ifBlank { chat.second })?.groupValues?.get(1)?.trim()
        return Screen.Paste(null, true, fileUri = chat.first.toString(), nameHint = hint)
    }

    private fun displayName(uri: Uri): String = try {
        contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: uri.lastPathSegment.orEmpty()
    } catch (_: Exception) {
        uri.lastPathSegment.orEmpty()
    }

    @Suppress("DEPRECATION")
    private fun streamOf(intent: Intent): Uri? =
        if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else intent.getParcelableExtra(Intent.EXTRA_STREAM)

    @Suppress("DEPRECATION")
    private fun streamsOf(intent: Intent): List<Uri> =
        (if (Build.VERSION.SDK_INT >= 33) intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)) ?: emptyList()

    companion object {
        const val ACTION_OPEN_AI = "com.adveriumlab.replify.OPEN_AI"
        const val EXTRA_CONTACT_ID = "contact_id"
        const val ACTION_QUICK_PASTE = "com.adveriumlab.replify.QUICK_PASTE"
        const val EXTRA_CHANNEL = "channel"
    }
}

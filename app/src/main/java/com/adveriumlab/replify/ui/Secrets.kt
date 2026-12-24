package com.adveriumlab.replify.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/** Copies a secret without showing it in the clipboard preview (Android 13+). */
fun copySecret(context: Context, label: String, value: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText(label, value)
    if (Build.VERSION.SDK_INT >= 33) {
        clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
    }
    cm.setPrimaryClip(clip)
}

/**
 * A saved key shown as ••••abcd with an eye button. The eye asks for the person's own password,
 * then shows the whole key with a Copy button. [reveal] calls the server and returns the key.
 */
@Composable
fun SecretLine(masked: String, what: String, reveal: suspend (String) -> String) {
    var shown by remember { mutableStateOf<String?>(null) }
    var asking by remember { mutableStateOf(false) }
    val context = LocalContext.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(shown ?: masked, Modifier.weight(1f, fill = false), color = P.text, fontSize = 13.5.sp, fontFamily = FontFamily.Monospace)
        IconButton(onClick = { if (shown != null) shown = null else asking = true }) {
            Icon(if (shown != null) EyeOffIcon else EyeIcon, contentDescription = if (shown != null) "Hide $what" else "Show $what", tint = P.blue)
        }
        val value = shown
        if (value != null) {
            IconButton(onClick = { copySecret(context, what, value) }) { Icon(CopyIcon, contentDescription = "Copy $what", tint = P.blue) }
        }
    }
    if (asking) PasswordDialog("Show the $what", "Type your Replify password to see the whole $what.",
        onDone = { pw -> reveal(pw).also { shown = it } }, onClose = { asking = false })
}

/** Asks for the person's own password. [onDone] throws with a readable message when it is wrong. */
@Composable
fun PasswordDialog(title: String, text: String, onDone: suspend (String) -> Unit, onClose: () -> Unit) {
    var pw by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(text, color = P.sub, fontSize = 14.sp)
                Field(pw, { pw = it; error = null }, "Your password", password = true)
                error?.let { Text(it, color = P.red, fontSize = 13.5.sp) }
            }
        },
        confirmButton = {
            TextButton(enabled = pw.isNotBlank() && !busy, onClick = {
                busy = true
                scope.launch {
                    try { onDone(pw); onClose() } catch (e: Exception) { error = e.message ?: "Could not check the password." } finally { busy = false }
                }
            }) { Text(if (busy) "Checking…" else "Show", color = P.blue) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel", color = P.sub) } },
    )
}

/** Choose a model from a long list, with search. Any name can also be typed. */
@Composable
fun ModelPickerDialog(models: List<String>, current: String?, onPick: (String) -> Unit, onClose: () -> Unit) {
    var query by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Choose a model") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(query, { query = it }, "Search or type a model name")
                val list = models.filter { it.contains(query.trim(), ignoreCase = true) }.take(80)
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    list.forEach { m ->
                        Text(m, Modifier.fillMaxWidth().clickable { onPick(m); onClose() }.padding(vertical = 10.dp, horizontal = 4.dp),
                            color = if (m == current) P.blue else P.text, fontSize = 15.sp)
                        Line()
                    }
                    if (list.isEmpty()) Text("No model with that name in the list.", Modifier.padding(8.dp), color = P.sub)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = query.isNotBlank(), onClick = { onPick(query.trim()); onClose() }) { Text("Use \"${query.trim()}\"", color = P.blue) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Close", color = P.sub) } },
    )
}

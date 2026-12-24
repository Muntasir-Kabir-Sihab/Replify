package com.adveriumlab.replify.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adveriumlab.replify.data.Api
import com.adveriumlab.replify.data.ApiKeyItem
import com.adveriumlab.replify.data.Delivery
import com.adveriumlab.replify.data.IntegrationOptions
import com.adveriumlab.replify.data.WebhookItem
import kotlinx.coroutines.launch

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
}

/** A row of tick boxes: one per option (permission or event). */
@Composable
private fun Ticks(options: Map<String, String>, picked: Set<String>, onChange: (Set<String>) -> Unit) {
    Column {
        options.forEach { (k, label) ->
            Row(
                Modifier.fillMaxWidth().clickable { onChange(if (k in picked) picked - k else picked + k) }.padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = k in picked, onCheckedChange = { onChange(if (k in picked) picked - k else picked + k) })
                Column {
                    Text(k, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = P.text)
                    Text(label, fontSize = 12.5.sp, color = P.sub)
                }
            }
        }
    }
}

/** Shows a key or secret one time, with a copy button. */
@Composable
private fun ShowOnce(title: String, value: String, note: String, onClose: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = {},          // closing needs the button, so it is not lost by a stray tap
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SelectionContainer { Text(value, fontFamily = FontFamily.Monospace, fontSize = 14.sp, color = P.text) }
                Text(note, color = P.red, fontSize = 13.5.sp)
            }
        },
        confirmButton = { TextButton(onClick = { copyToClipboard(context, title, value) }) { Text("Copy", fontWeight = FontWeight.SemiBold) } },
        dismissButton = { TextButton(onClick = onClose) { Text("I saved it") } },
    )
}

// ------------------------------------------------------------ API keys

@Composable
fun ApiKeysScreen(api: Api, nav: Nav, openMenu: () -> Unit) {
    var keys by remember { mutableStateOf<List<ApiKeyItem>?>(null) }
    var options by remember { mutableStateOf<IntegrationOptions?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var adding by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<ApiKeyItem?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(reload) {
        error = null
        try {
            options = options ?: api.integrationOptions()
            keys = api.apiKeys()
        } catch (e: Exception) { error = e.message }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(Icons.Filled.Menu, "Open menu", openMenu) {
            IconButton(onClick = { reload++ }) { Icon(Icons.Filled.Refresh, contentDescription = "Refresh", tint = P.blue) }
            IconButton(onClick = { adding = true }) { Icon(Icons.Filled.Add, contentDescription = "New key", tint = P.blue) }
        }
        BigTitle("API keys", "Let other programs (Zapier, Make, n8n, your scripts) add messages or read data")
        if (error != null) ErrorBox(error ?: "") { reload++ }
        val l = keys
        when {
            l == null && error == null -> Loading()
            l != null -> LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                item {
                    if (l.isEmpty()) InfoBox("No keys yet. Tap + to make one. Give each program its own key, with only the permissions it needs.")
                    else Group {
                        l.forEachIndexed { i, k ->
                            if (i > 0) Line()
                            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.Top) {
                                Column(Modifier.weight(1f)) {
                                    Text(k.name, color = P.text, fontSize = 16.sp)
                                    if (k.canReveal) SecretLine("${k.prefix}••••••••", "key") { pw -> api.revealApiKey(k.id, pw) }
                                    else Text("${k.prefix}… (made before keys could be shown again)", color = P.sub, fontSize = 13.sp)
                                    Text(k.scopes.joinToString(", ") +
                                        "\nUsed ${k.useCount}× · " + (k.lastUsedAt?.let { "last ${shortTime(it)}" } ?: "never used") +
                                        " · " + (k.expiresAt?.let { "expires ${fullTime(it).substringBefore(",")}" } ?: "never expires"),
                                        color = P.sub, fontSize = 13.5.sp)
                                }
                                TextButton(onClick = { deleting = k }) { Text("Delete", color = P.red) }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    InfoBox("Server address for programs: ${serverAddress()}/api/v1/ext/…  · Send the key in the header X-API-Key. The full guide is API-BN.md.")
                }
            }
        }
    }

    val o = options
    if (adding && o != null) {
        var name by remember { mutableStateOf("") }
        var picked by remember { mutableStateOf(setOf("messages:write")) }
        var days by remember { mutableStateOf<Int?>(90) }
        var busy by remember { mutableStateOf(false) }
        var err by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("New API key") },
            text = {
                Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field(name, { name = it }, "Name (e.g. Zapier email)")
                    Text("What may it do?", color = P.sub, fontSize = 13.sp)
                    Ticks(o.scopes, picked) { picked = it }
                    Text("Expires", color = P.sub, fontSize = 13.sp)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(30, 90, 365).forEach { d -> Pill("$d days", days == d) { days = d } }
                        Pill("Never", days == null) { days = null }
                    }
                    if (err != null) Text(err ?: "", color = P.red, fontSize = 13.sp)
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank() && picked.isNotEmpty() && !busy, onClick = {
                    busy = true
                    scope.launch {
                        try {
                            val k = api.createApiKey(name.trim(), picked.toList(), days)
                            adding = false
                            shown = k.key
                            reload++
                        } catch (e: Exception) { err = e.message }
                        busy = false
                    }
                }) { Text("Make key", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("Cancel") } },
        )
    }
    val key = shown
    if (key != null) {
        ShowOnce("Your new API key", key, "Copy it now and keep it secret. You can see it again later with your password (tap the eye next to the key). Anyone with this key can do what you allowed.") { shown = null }
    }
    val d = deleting
    if (d != null) {
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete \"${d.name}\"?") },
            text = { Text("It stops working at once. Programs using it will get \"wrong key\". It stays in the Trash for 30 days.") },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    scope.launch { try { api.deleteApiKey(d.id); reload++ } catch (e: Exception) { error = e.message } }
                }) { Text("Delete", color = P.red, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

private fun serverAddress(): String = com.adveriumlab.replify.Replify.store.server

// ------------------------------------------------------------ Webhooks

@Composable
fun WebhooksScreen(api: Api, nav: Nav, openMenu: () -> Unit) {
    var hooks by remember { mutableStateOf<List<WebhookItem>?>(null) }
    var options by remember { mutableStateOf<IntegrationOptions?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var adding by remember { mutableStateOf(false) }
    var secret by remember { mutableStateOf<String?>(null) }
    var viewing by remember { mutableStateOf<WebhookItem?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(reload) {
        error = null
        try {
            options = options ?: api.integrationOptions()
            hooks = api.webhooks()
        } catch (e: Exception) { error = e.message }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(Icons.Filled.Menu, "Open menu", openMenu) {
            IconButton(onClick = { reload++ }) { Icon(Icons.Filled.Refresh, contentDescription = "Refresh", tint = P.blue) }
            IconButton(onClick = { adding = true }) { Icon(Icons.Filled.Add, contentDescription = "New webhook", tint = P.blue) }
        }
        BigTitle("Webhooks", "Replify calls an address (Zapier, Make, n8n, Slack …) when something happens")
        if (error != null) ErrorBox(error ?: "") { reload++ }
        if (info != null) InfoBox(info ?: "")
        val l = hooks
        when {
            l == null && error == null -> Loading()
            l != null -> LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                item {
                    if (l.isEmpty()) InfoBox("No webhooks yet. Tap + and paste the address your program gives you (it must start with https://).")
                    else Group {
                        l.forEachIndexed { i, h ->
                            if (i > 0) Line()
                            RowItem(
                                h.name,
                                h.url + "\n" + h.events.joinToString(", ") + when {
                                    !h.active -> " · OFF" + (h.lastError?.let { ": $it" } ?: "")
                                    h.failCount > 0 -> " · failing: ${h.lastError ?: h.lastStatus}"
                                    h.lastSentAt != null -> " · last sent ${shortTime(h.lastSentAt)}"
                                    else -> ""
                                },
                                trail = {
                                    Switch(checked = h.active, onCheckedChange = { on ->
                                        scope.launch { try { api.setWebhookActive(h.id, on); reload++ } catch (e: Exception) { error = e.message } }
                                    })
                                },
                                onClick = { viewing = h },
                            )
                        }
                    }
                }
            }
        }
    }

    val o = options
    if (adding && o != null) {
        var name by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("https://") }
        var picked by remember { mutableStateOf(setOf("message.received")) }
        var busy by remember { mutableStateOf(false) }
        var err by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("New webhook") },
            text = {
                Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field(name, { name = it }, "Name (e.g. Slack alert)")
                    Field(url, { url = it }, "Address (https://…)")
                    Text("When should Replify call it?", color = P.sub, fontSize = 13.sp)
                    Ticks(o.events, picked) { picked = it }
                    if (err != null) Text(err ?: "", color = P.red, fontSize = 13.sp)
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank() && url.length > 10 && picked.isNotEmpty() && !busy, onClick = {
                    busy = true
                    scope.launch {
                        try {
                            val h = api.createWebhook(name.trim(), url, picked.toList())
                            adding = false
                            secret = h.secret
                            reload++
                        } catch (e: Exception) { err = e.message }
                        busy = false
                    }
                }) { Text("Add", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("Cancel") } },
        )
    }
    val sec = secret
    if (sec != null) {
        ShowOnce("Signing secret", sec, "Your program can use this to check that calls really come from Replify. You can see it again later in the webhook, with your password.") { secret = null }
    }
    val v = viewing
    if (v != null) {
        var list by remember(v.id) { mutableStateOf<List<Delivery>?>(null) }
        var busy by remember { mutableStateOf(false) }
        LaunchedEffect(v.id) { try { list = api.deliveries(v.id) } catch (e: Exception) { error = e.message } }
        AlertDialog(
            onDismissRequest = { viewing = null },
            title = { Text(v.name) },
            text = {
                Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(v.url, color = P.sub, fontSize = 13.sp)
                    SecretLine("Signing secret ••••••••", "signing secret") { pw -> api.revealWebhookSecret(v.id, pw) }
                    Text("Last calls", fontWeight = FontWeight.SemiBold, color = P.text)
                    val d = list
                    if (d == null) Text("Loading…", color = P.sub)
                    else if (d.isEmpty()) Text("No calls yet. Tap Test.", color = P.sub)
                    else d.take(15).forEach { x ->
                        Text("${shortTime(x.createdAt)} · ${x.event} · " + when (x.status) {
                            "sent" -> "OK"
                            "pending" -> "will try again (${x.attempts} tries)"
                            else -> "failed: ${x.error ?: x.code}"
                        }, fontSize = 13.sp, color = if (x.status == "sent") P.text else P.red)
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SoftButton("Test", {
                            busy = true
                            scope.launch {
                                try {
                                    val problem = api.testWebhook(v.id)
                                    info = if (problem == null) "\"${v.name}\": the test call worked." else "\"${v.name}\": $problem"
                                    list = api.deliveries(v.id)
                                } catch (e: Exception) { error = e.message }
                                busy = false
                            }
                        }, enabled = !busy && v.active)
                        SoftButton("New secret", {
                            scope.launch { try { secret = api.newWebhookSecret(v.id).secret; viewing = null } catch (e: Exception) { error = e.message } }
                        })
                        SoftButton("Delete", {
                            scope.launch { try { api.deleteWebhook(v.id); viewing = null; reload++ } catch (e: Exception) { error = e.message } }
                        }, danger = true)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { viewing = null }) { Text("Close") } },
        )
    }
}

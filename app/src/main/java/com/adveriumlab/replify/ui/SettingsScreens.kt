package com.adveriumlab.replify.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adveriumlab.replify.BuildConfig
import com.adveriumlab.replify.data.AiKey
import com.adveriumlab.replify.data.DetectedKey
import com.adveriumlab.replify.data.ProviderInfo
import com.adveriumlab.replify.data.AiSettings
import com.adveriumlab.replify.data.Api
import com.adveriumlab.replify.data.Mood
import com.adveriumlab.replify.data.PROVIDERS
import com.adveriumlab.replify.data.Store
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

private val EXPLAIN_LANGUAGES = listOf("Bengali", "English", "Hindi", "Urdu", "Arabic", "Spanish", "French", "German")
private val REPLY_LANGUAGES = listOf("Match sender") + EXPLAIN_LANGUAGES

@Composable
fun SettingsScreen(api: Api, store: Store, nav: Nav, openMenu: () -> Unit, onSignedOut: () -> Unit) {
    var settings by remember { mutableStateOf<AiSettings?>(null) }
    var moods by remember { mutableStateOf<List<Mood>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        try {
            settings = api.aiSettings()
            moods = api.moods()
        } catch (e: Exception) {
            error = e.message
        }
    }

    fun save(change: JSONObject) {
        scope.launch {
            try { settings = api.saveAiSettings(change) } catch (e: Exception) { error = e.message }
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(Lu.menu, "Open menu", openMenu)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            BigTitle("Settings")
            UpdateBanner()
            Group { RowItem(store.userName ?: "", (store.userEmail ?: "") + if (store.userRole == "admin") " · Admin" else " · Member", lead = { Avatar(store.userName ?: "?", 40) }) }
            if (error != null) ErrorBox(error ?: "")

            // Light / dark: saved on the account, so the web app and Admin change too.
            SectionTitle("Look")
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("system" to "System", "light" to "Light", "dark" to "Dark").forEach { (k, label) ->
                    Pill(label, ThemeChoice.mode == k) {
                        val before = ThemeChoice.mode
                        ThemeChoice.mode = k
                        scope.launch { try { api.saveTheme(k) } catch (e: Exception) { ThemeChoice.mode = before; error = e.message } }
                    }
                }
            }
            Text("The web app and Admin use the same choice.", Modifier.padding(horizontal = 16.dp, vertical = 6.dp), color = P.sub, fontSize = 13.sp)

            SectionTitle("ClickUp")
            Group {
                RowItem("ClickUp Workspaces", "Connect, switch or remove ClickUp accounts", lead = { Tile(Lu.board, Color(0xFF7B68EE)) },
                    onClick = { nav.root(Screen.ClickUp) })
            }

            SectionTitle("Platforms")
            Group {
                RowItem("Platforms", "WhatsApp, Email, ClickUp and the ones you add yourself",
                    lead = { Tile(Lu.add, Color(0xFF0B8457)) }, onClick = { nav.go(Screen.Platforms) })
            }

            SectionTitle("AI")
            Group {
                RowItem("AI providers & keys", "Paste any AI key: Claude, OpenAI, Gemini, Groq, DeepSeek and more",
                    lead = { Tile(Lu.lock, Color(0xFF6B3FB8)) }, onClick = { nav.root(Screen.AiKeys) })
                Line()
                RowItem("Use admin's AI key", "Coming soon. For now, use your own API key.", titleColor = P.sub,
                    trail = { Switch(checked = false, onCheckedChange = null, enabled = false) })
            }
            val s = settings
            if (s != null) {
                SectionTitle("Before writing replies")
                Group {
                    listOf(
                        "smart" to "Smart: simple messages get replies right away; decisions are asked first",
                        "always" to "Always ask what I want to say",
                        "never" to "Never ask, give 3 replies right away",
                    ).forEachIndexed { i, (k, label) ->
                        if (i > 0) Line()
                        Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = s.askMode == k, onClick = { save(JSONObject().put("ask_mode", k)) })
                            Text(label, color = P.text, fontSize = 15.sp)
                        }
                    }
                }
                SectionTitle("Explain messages in")
                Choices(EXPLAIN_LANGUAGES, s.explainLanguage) { save(JSONObject().put("explain_language", it)) }
                SectionTitle("Write replies in")
                Choices(REPLY_LANGUAGES, s.replyLanguage) { save(JSONObject().put("reply_language", it)) }
                SectionTitle("Default mood")
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { Pill("Natural", s.defaultMoodId == null) { save(JSONObject().put("default_mood_id", JSONObject.NULL)) } }
                    items(moods, key = { it.id }) { m -> Pill(m.name, s.defaultMoodId == m.id) { save(JSONObject().put("default_mood_id", m.id)) } }
                }
            }

            if (s != null) {
                SectionTitle("Analysis")
                Group {
                    RowItem("Analyze clients every morning", "After 6 AM, clients with new messages are analyzed once a day (uses your AI key)",
                        trail = { Switch(checked = s.autoAnalyze, onCheckedChange = { on -> save(JSONObject().put("auto_analyze", on)) }) })
                }
                SectionTitle("My time zone")
                Choices(TIME_ZONES, s.timezone) { save(JSONObject().put("timezone", it)) }
            }

            if (s != null) {
                SectionTitle("About me (the AI writes as you)")
                var about by remember(s.aboutMe) { mutableStateOf(s.aboutMe ?: "") }
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field(about, { about = it }, "About me", singleLine = false, minLines = 3,
                        placeholder = "For example: I run Google Ads for local businesses in NZ and Australia.")
                    if (about != (s.aboutMe ?: "")) SoftButton("Save", { save(JSONObject().put("about_me", about.trim().ifBlank { null } ?: JSONObject.NULL)) })
                }
            }

            SectionTitle("Connections")
            Group {
                RowItem("API keys", "For Zapier, Make, n8n or your own scripts", lead = { Tile(Lu.key, Color(0xFF0B6BD3)) }, onClick = { nav.root(Screen.ApiKeys) })
                Line()
                RowItem("Webhooks", "Replify tells another app when something happens", lead = { Tile(Lu.link, Color(0xFF0B8457)) }, onClick = { nav.root(Screen.Webhooks) })
            }

            SectionTitle("Password")
            var curPw by remember { mutableStateOf("") }
            var newPw by remember { mutableStateOf("") }
            var pwNote by remember { mutableStateOf<String?>(null) }
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(curPw, { curPw = it }, "Current password", password = true)
                Field(newPw, { newPw = it }, "New password (12+ characters)", password = true)
                pwNote?.let { Text(it, color = P.sub, fontSize = 13.5.sp) }
                SoftButton("Change password", {
                    scope.launch {
                        try { api.changePassword(curPw, newPw); curPw = ""; newPw = ""; pwNote = "Password changed. Your other devices are signed out." }
                        catch (e: Exception) { pwNote = e.message }
                    }
                }, enabled = curPw.isNotBlank() && newPw.length >= 12)
            }

            SectionTitle("Screen icon & capture")
            Group { RowItem("Automatic WhatsApp capture", "Permissions, switches, status and the realme setup steps", onClick = { nav.root(Screen.Capture) }) }

            SectionTitle("About")
            Group {
                UpdateSettingsRows()
                Line()
                RowItem("Server", trail = { Text(store.server.removePrefix("https://"), color = P.sub) })
            }
            Spacer(Modifier.height(20.dp))
            SoftButton("Sign out", {
                scope.launch {
                    api.logout()
                    onSignedOut()
                }
            }, Modifier.padding(horizontal = 16.dp).fillMaxWidth(), danger = true)
        }
    }
}

private val TIME_ZONES = listOf("Asia/Dhaka", "Pacific/Auckland", "Australia/Sydney", "Australia/Melbourne", "Australia/Brisbane",
    "Australia/Perth", "Europe/London", "America/New_York", "America/Los_Angeles", "UTC")

@Composable
private fun Choices(options: List<String>, selected: String, onPick: (String) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(options) { o -> Pill(if (o == "Bengali") "বাংলা" else o.substringAfter("/").replace('_', ' '), selected == o) { onPick(o) } }
    }
}

// ------------------------------------------------------------ the account's own AI keys

@Composable
fun AiKeysScreen(api: Api, nav: Nav, openMenu: () -> Unit) {
    var keys by remember { mutableStateOf<List<AiKey>?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var modelsFor by remember { mutableStateOf<Pair<AiKey, List<String>>?>(null) }
    var deleting by remember { mutableStateOf<AiKey?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(reload) {
        try { keys = api.aiKeys() } catch (e: Exception) { message = false to (e.message ?: "Error") }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(Lu.menu, "Open menu", openMenu)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            BigTitle("AI keys", "Paste a key and Replify finds the company and its models. Keys are stored encrypted.")
            message?.let { (ok, text) -> if (ok) InfoBox(text) else ErrorBox(text) }
            val list = keys
            if (list == null) Loading()
            else if (list.isNotEmpty()) {
                SectionTitle("Your keys")
                Group {
                    list.forEachIndexed { i, k ->
                        if (i > 0) Line()
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                            Text(k.label, color = P.text, fontSize = 16.sp)
                            Text("${PROVIDERS[k.provider] ?: k.provider} · ${k.model ?: "no model yet"}", color = P.sub, fontSize = 13.5.sp)
                            if (k.last4 != null) SecretLine("••••••••${k.last4}", "key") { pw -> api.revealAiKey(k.id, pw) }
                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                Text("Test", color = P.blue, modifier = Modifier.padding(vertical = 6.dp).clickable {
                                    message = true to "Testing ${k.label}…"
                                    scope.launch {
                                        message = try { api.testAiKey(k.id) } catch (e: Exception) { false to (e.message ?: "Error") }
                                        reload++
                                    }
                                })
                                Text("Change model", color = P.blue, modifier = Modifier.padding(vertical = 6.dp).clickable {
                                    scope.launch {
                                        try { modelsFor = k to api.aiKeyModels(k.id) } catch (e: Exception) { message = false to (e.message ?: "Error") }
                                    }
                                })
                                Text("Delete", color = P.red, modifier = Modifier.padding(vertical = 6.dp).clickable { deleting = k })
                            }
                        }
                    }
                }
            }
            AddAiKey(api) { text -> message = true to text; reload++ }
        }
    }

    modelsFor?.let { (k, models) ->
        ModelPickerDialog(models, k.model, onPick = { m ->
            scope.launch {
                try {
                    api.editAiKey(k.id, JSONObject().put("default_model", m))
                    message = true to "${k.label} now uses $m."
                    reload++
                } catch (e: Exception) { message = false to (e.message ?: "Error") }
            }
        }, onClose = { modelsFor = null })
    }
    deleting?.let { k ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete ${k.label}?") },
            text = { Text("It goes to the Trash. An admin can bring it back for 30 days.", color = P.sub) },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    scope.launch { try { api.deleteAiKey(k.id); reload++ } catch (e: Exception) { message = false to (e.message ?: "Error") } }
                }) { Text("Delete", color = P.red) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel", color = P.sub) } },
        )
    }
}

/** Paste a key: the server finds the company and picks a model. "Set it up manually" for any other company. */
@Composable
private fun AddAiKey(api: Api, onAdded: (String) -> Unit) {
    var apiKey by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<DetectedKey?>(null) }
    var checking by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    var manual by remember { mutableStateOf(false) }
    var provider by remember { mutableStateOf("auto") }
    var baseUrl by remember { mutableStateOf("") }
    var providers by remember { mutableStateOf<List<ProviderInfo>>(emptyList()) }
    var picking by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // Check the key a moment after it is pasted.
    LaunchedEffect(apiKey, baseUrl, manual) {
        found = null
        problem = null
        val k = apiKey.trim()
        val b = if (manual) baseUrl.trim() else ""
        if (k.length < 16 && b.isEmpty()) return@LaunchedEffect
        delay(700)
        checking = true
        try {
            val d = api.detectAiKey(k.ifEmpty { null }, b.ifEmpty { null })
            found = d
            model = d.defaultModel ?: ""
            if (!manual) provider = d.provider
        } catch (e: Exception) {
            problem = e.message ?: "Could not check the key."
        } finally {
            checking = false
        }
    }
    LaunchedEffect(manual) {
        if (manual && providers.isEmpty()) try { providers = api.aiProviders() } catch (_: Exception) { }
    }

    SectionTitle("Add a key")
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Field(apiKey, { apiKey = it.trim() }, "Paste your API key", password = true)
        when {
            checking -> Text("Checking the key…", color = P.sub, fontSize = 14.sp)
            found != null -> {
                val d = found!!
                Text("Found: ${d.name} · ${d.models.size} models", color = P.green, fontSize = 14.5.sp)
            }
            problem != null -> Text(problem ?: "", color = P.red, fontSize = 14.sp)
        }
        val d = found
        if (d != null || manual) {
            RowItem("Model", model.ifBlank { "Choose a model" }, trail = { Text("Change", color = P.blue) },
                onClick = { picking = true })
        }
        Field(label, { label = it }, "Name (optional)", placeholder = d?.let { "My ${it.name.substringBefore(" (")} key" })
        Text(if (manual) "Hide manual setup" else "Set it up manually", color = P.blue, fontSize = 14.5.sp,
            modifier = Modifier.padding(vertical = 4.dp).clickable { manual = !manual })
        if (manual) {
            Text("Company", color = P.sub, fontSize = 13.sp)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Pill("Find it from the key", provider == "auto") { provider = "auto" } }
                items(providers) { p -> Pill(p.name, provider == p.id) { provider = p.id } }
            }
            Field(baseUrl, { baseUrl = it.trim() }, "Server address (Base URL)", placeholder = "https://api.example.com/v1")
            Text("Needed for Ollama, \"Other\" or a company that is not in the list. It usually ends in /v1.",
                color = P.sub, fontSize = 13.sp)
        }
        PrimaryButton("Add key", modifier = Modifier.fillMaxWidth(), busy = busy,
            enabled = apiKey.isNotBlank() || (manual && baseUrl.isNotBlank()), onClick = {
                busy = true
                scope.launch {
                    try {
                        val p = if (manual && provider != "auto") provider else (found?.provider ?: "auto")
                        val k = api.addAiKey(p, label.trim().ifEmpty { null }, apiKey.trim().ifEmpty { null },
                            model.trim().ifEmpty { null }, if (manual) baseUrl.trim().ifEmpty { null } else null)
                        apiKey = ""; label = ""; model = ""; baseUrl = ""; found = null; manual = false; provider = "auto"
                        onAdded("${k.label} added with ${k.model ?: "no model"}. Tap Test to check it.")
                    } catch (e: Exception) {
                        problem = e.message ?: "Error"
                    } finally {
                        busy = false
                    }
                }
            })
    }
    if (picking) ModelPickerDialog(found?.models ?: emptyList(), model, onPick = { model = it }, onClose = { picking = false })
}

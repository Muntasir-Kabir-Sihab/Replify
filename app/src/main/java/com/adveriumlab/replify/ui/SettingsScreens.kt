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
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import com.adveriumlab.replify.data.AiSettings
import com.adveriumlab.replify.data.Api
import com.adveriumlab.replify.data.Mood
import com.adveriumlab.replify.data.PROVIDERS
import com.adveriumlab.replify.data.Store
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
        TopBar(Icons.Filled.Menu, "Open menu", openMenu)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            BigTitle("Settings")
            UpdateBanner()
            Group { RowItem(store.userName ?: "", store.userEmail, lead = { Avatar(store.userName ?: "?", 40) }) }
            if (error != null) ErrorBox(error ?: "")

            SectionTitle("AI")
            Group {
                RowItem("AI providers & keys", "Your own API key (Claude, OpenAI, Gemini, OpenRouter …)",
                    lead = { Tile(Icons.Filled.Lock, Color(0xFF6B3FB8)) }, onClick = { nav.root(Screen.AiKeys) })
                Line()
                RowItem("Use admin's AI key", "Coming soon — use your own API key for now", titleColor = P.sub,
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
    var provider by remember { mutableStateOf("anthropic") }
    var label by remember { mutableStateOf("") }
    var apiKey by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("") }
    var baseUrl by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(reload) {
        try { keys = api.aiKeys() } catch (e: Exception) { message = false to (e.message ?: "Error") }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(Icons.Filled.Menu, "Open menu", openMenu)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            BigTitle("AI keys", "Your key is stored encrypted on the server. Only the last 4 characters are shown.")
            message?.let { (ok, text) -> if (ok) InfoBox(text) else ErrorBox(text) }
            val list = keys
            if (list == null) Loading()
            else if (list.isNotEmpty()) {
                SectionTitle("Your keys")
                Group {
                    list.forEachIndexed { i, k ->
                        if (i > 0) Line()
                        RowItem(k.label, "${PROVIDERS[k.provider] ?: k.provider} · ${k.model ?: "no model"} · ••••${k.last4 ?: ""}",
                            trail = {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Test", color = P.blue, modifier = Modifier.padding(6.dp).clickable {
                                        scope.launch {
                                            message = try { api.testAiKey(k.id) } catch (e: Exception) { false to (e.message ?: "Error") }
                                        }
                                    })
                                    Text("Delete", color = P.red, modifier = Modifier.padding(6.dp).clickable {
                                        scope.launch {
                                            try { api.deleteAiKey(k.id); reload++ } catch (e: Exception) { message = false to (e.message ?: "Error") }
                                        }
                                    })
                                }
                            })
                    }
                }
            }

            SectionTitle("Add a key")
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(PROVIDERS.keys.toList()) { p -> Pill(PROVIDERS[p] ?: p, provider == p) { provider = p } }
            }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Field(label, { label = it }, "Name, e.g. My Claude key")
                Field(apiKey, { apiKey = it }, if (provider == "ollama") "API key (usually not needed)" else "API key", password = true)
                Field(model, { model = it }, "Model, e.g. claude-sonnet-5-5")
                if (provider == "ollama" || provider == "custom") Field(baseUrl, { baseUrl = it }, "Server address (Base URL)")
                PrimaryButton("Add key", modifier = Modifier.fillMaxWidth(), busy = busy,
                    enabled = label.isNotBlank() && (apiKey.isNotBlank() || provider == "ollama"), onClick = {
                        busy = true
                        scope.launch {
                            try {
                                api.addAiKey(provider, label.trim(), apiKey.trim().ifEmpty { null }, model.trim().ifEmpty { null }, baseUrl.trim().ifEmpty { null })
                                label = ""; apiKey = ""; model = ""; baseUrl = ""
                                message = true to "Key added. Tap Test to check it."
                                reload++
                            } catch (e: Exception) {
                                message = false to (e.message ?: "Error")
                            } finally {
                                busy = false
                            }
                        }
                    })
            }
        }
    }
}

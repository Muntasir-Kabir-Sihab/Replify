package com.adveriumlab.replify.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adveriumlab.replify.data.Api
import com.adveriumlab.replify.data.Platform
import kotlinx.coroutines.launch

/** Settings → Platforms: the built-in list, plus platforms you add yourself (Telegram, Slack, Viber ...). */
@Composable
fun PlatformsScreen(api: Api, nav: Nav) {
    var list by remember { mutableStateOf<List<Platform>?>(null) }
    var name by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(reload) {
        try { list = api.platforms(); error = null } catch (e: Exception) { error = e.message }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(Icons.AutoMirrored.Filled.ArrowBack, "Back", { nav.back() }, "Platforms")
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            BigTitle("Platforms", "Each platform gets its own tab in a client's chat. The AI still reads all of them together.")
            error?.let { ErrorBox(it) }
            info?.let { InfoBox(it) }
            SectionTitle("Add a platform")
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Field(name, { name = it }, "Name", placeholder = "For example: Telegram")
                PrimaryButton("Add", modifier = Modifier.fillMaxWidth(), busy = busy, enabled = name.isNotBlank(), onClick = {
                    busy = true
                    scope.launch {
                        try {
                            api.addPlatform(name.trim())
                            info = "${name.trim()} added. Open a client and tap + above the chat to use it."
                            name = ""
                            reload++
                        } catch (e: Exception) { error = e.message } finally { busy = false }
                    }
                })
            }
            val l = list
            if (l == null) Loading() else {
                val own = l.filter { !it.builtIn }
                if (own.isNotEmpty()) {
                    SectionTitle("Added by you")
                    Group {
                        own.forEachIndexed { i, p ->
                            if (i > 0) Line()
                            RowItem(p.name, "Messages saved on it stay if you remove it", trail = {
                                TextButton(onClick = {
                                    scope.launch {
                                        try { api.removePlatform(p.name); reload++ } catch (e: Exception) { error = e.message }
                                    }
                                }) { Text("Remove", color = P.red) }
                            })
                        }
                    }
                }
                SectionTitle("Built in")
                Group {
                    l.filter { it.builtIn }.forEachIndexed { i, p ->
                        if (i > 0) Line()
                        RowItem(p.name, when (p.name) {
                            "WhatsApp" -> "Read by the app automatically, or import an exported chat"
                            "ClickUp" -> "Connect with an API key in the next update"
                            else -> "Paste, share or attach the messages"
                        })
                    }
                }
                Text("Messages from Facebook, Instagram, LinkedIn, Fiverr and Upwork come in by Paste, Share or Attach, " +
                    "because these sites do not let other apps read or send messages.",
                    Modifier.padding(16.dp), color = P.sub, fontSize = 13.sp)
            }
        }
    }
}

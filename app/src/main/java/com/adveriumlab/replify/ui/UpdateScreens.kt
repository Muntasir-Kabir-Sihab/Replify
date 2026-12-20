package com.adveriumlab.replify.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adveriumlab.replify.Replify
import com.adveriumlab.replify.data.Release
import com.adveriumlab.replify.data.sizeText
import kotlinx.coroutines.launch

/** The steps of updating; shared by the window and the "must update" screen. */
@Composable
private fun UpdateSteps(rel: Release, onLater: (() -> Unit)?) {
    val context = LocalContext.current
    val updater = Replify.updater
    var progress by remember { mutableFloatStateOf(0f) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var needsPermission by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun start() {
        error = null
        if (!updater.canInstall()) {
            needsPermission = true
            return
        }
        needsPermission = false
        busy = true
        scope.launch {
            try {
                val file = updater.download(rel) { progress = it }
                updater.install(context, file)
            } catch (e: Exception) {
                error = e.message
            }
            busy = false
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Version ${rel.version} · ${sizeText(rel.size)}   (you have ${updater.currentVersion})", color = P.sub, fontSize = 14.sp)
        if (!rel.notes.isNullOrBlank()) {
            Text("What's new", fontWeight = FontWeight.SemiBold, color = P.text)
            Text(rel.notes, color = P.text, fontSize = 15.sp)
        }
        if (busy) {
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = P.blue)
            Text(if (progress < 1f) "Downloading… ${(progress * 100).toInt()}%" else "Checking the file…", color = P.sub, fontSize = 13.5.sp)
        }
        if (needsPermission) {
            Text("Android needs your OK, once: allow Replify to install apps. Switch it on, come back, and tap Update again.",
                color = P.text, fontSize = 14.5.sp)
            SoftButton("Open the setting", { context.startActivity(updater.installPermissionIntent()) }, Modifier.fillMaxWidth())
        }
        if (error != null) Text(error ?: "", color = P.red, fontSize = 14.sp)
        Text("Your data stays: the update installs over the app you have. Android shows its own Install button; tap it.",
            color = P.sub, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (onLater != null) SoftButton("Later", onLater, enabled = !busy)
            PrimaryButton("Update", { start() }, Modifier.weight(1f), busy = busy)
        }
    }
}

/** Shown on Today and in Settings when a newer app is waiting. */
@Composable
fun UpdateBanner() {
    val rel = Replify.updater.available
    if (rel != null) UpdateBannerFor(rel)
}

@Composable
private fun UpdateBannerFor(rel: Release) {
    var showing by remember { mutableStateOf(false) }
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(P.blueTint).clickable { showing = true }.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Refresh, contentDescription = null, tint = P.blue)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text("New version ${rel.version}", fontWeight = FontWeight.SemiBold, color = P.text)
            Text("Tap to update", color = P.sub, fontSize = 13.5.sp)
        }
        Text("Update", color = P.blue, fontWeight = FontWeight.SemiBold)
    }
    if (showing) {
        AlertDialog(
            onDismissRequest = { showing = false },
            title = { Text("Update Replify") },
            text = { Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) { UpdateSteps(rel) { showing = false } } },
            confirmButton = {},
        )
    }
}

/** When the Admin marked the update as required: only this screen until the app is updated. */
@Composable
fun RequiredUpdateScreen(rel: Release) {
    Column(
        Modifier.fillMaxSize().background(P.ground).verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Spacer(Modifier.height(40.dp))
        Text("Please update Replify", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = P.text)
        Spacer(Modifier.height(8.dp))
        Text("This version no longer works with the server. The update takes a minute and keeps all your data.",
            color = P.sub, fontSize = 16.sp)
        Spacer(Modifier.height(20.dp))
        Column(Modifier.clip(RoundedCornerShape(16.dp)).background(Color.White).padding(18.dp)) {
            UpdateSteps(rel, onLater = null)
        }
    }
}

/** Settings rows: the version you have, and a button to look for a newer one. */
@Composable
fun UpdateSettingsRows() {
    val updater = Replify.updater
    var checking by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    RowItem("App version", trail = { Text("${updater.currentVersion} (${updater.currentCode})", color = P.sub) })
    Line()
    if (!com.adveriumlab.replify.BuildConfig.SELF_UPDATE) {
        RowItem("Updates", "This version is updated by Google Play")
        return
    }
    RowItem(
        if (checking) "Checking…" else "Check for updates",
        note ?: updater.lastError,
        titleColor = P.blue,
        onClick = {
            if (!checking) {
                checking = true
                scope.launch {
                    val r = updater.check(force = true)
                    note = when {
                        updater.lastError != null -> null
                        r == null -> "You have the newest version."
                        else -> "Version ${r.version} is ready — see the blue box above."
                    }
                    checking = false
                }
            }
        },
    )
}

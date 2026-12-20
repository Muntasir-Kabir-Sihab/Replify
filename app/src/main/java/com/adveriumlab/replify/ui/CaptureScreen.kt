package com.adveriumlab.replify.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import com.adveriumlab.replify.Replify
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

private fun notificationAccess(c: Context) = NotificationManagerCompat.getEnabledListenerPackages(c).contains(c.packageName)

private fun screenAccess(c: Context): Boolean {
    val enabled = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
    return enabled.split(':').any { it.startsWith(c.packageName + "/") && it.endsWith("ScreenService") }
}

private fun batteryFree(c: Context) = (c.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(c.packageName)

private fun openSettings(c: Context, action: String, data: Uri? = null) {
    runCatching { c.startActivity(Intent(action).apply { if (data != null) this.data = data; addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }) }
        .onFailure { runCatching { c.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
}

private fun ago(ms: Long): String = if (ms <= 0) "Never" else DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(ms))

@Composable
fun CaptureScreen(nav: Nav, openMenu: () -> Unit) {
    val context = LocalContext.current
    val cap = Replify.capture
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    // Re-read the permissions and status every 2 seconds while this screen is open
    // (so it updates when you come back from the phone's settings).
    LaunchedEffect(Unit) {
        while (true) {
            delay(2000)
            tick++
        }
    }
    var readNotifications by remember { mutableStateOf(cap.readNotifications) }
    var screenCapture by remember { mutableStateOf(cap.screenCapture) }
    var showIcon by remember { mutableStateOf(cap.showIcon) }
    var iconEverywhere by remember { mutableStateOf(cap.iconEverywhere) }
    var paused by remember { mutableStateOf(cap.paused) }
    var asking by remember { mutableStateOf<Disclosure?>(null) }
    val screenReading = com.adveriumlab.replify.BuildConfig.SCREEN_READING

    val refreshedAt = tick   // reading tick makes this screen refresh every 2 seconds
    val notif = notificationAccess(context)
    val screen = screenReading && screenAccess(context)
    val battery = batteryFree(context)
    val tracked = cap.tracked()
    val pending = cap.pendingCount

    Column(Modifier.fillMaxSize()) {
        TopBar(Icons.Filled.Menu, "Open menu", openMenu)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            val (state, kind) = when {
                paused -> "Paused" to ChipKind.Amber
                !notif && !screen -> "Not set up" to ChipKind.Red
                notif && (screen || !screenReading) -> "Capturing" to ChipKind.Green
                else -> "Partly on" to ChipKind.Amber
            }
            BigTitle("Screen icon & capture")
            Group {
                RowItem("Status", "Only clients marked \"Capture\" are saved. Everyone else is ignored.", trail = { Chip(state, kind) })
            }

            SectionTitle("Phone permissions")
            Group {
                RowItem("Read WhatsApp notifications", if (notif) "Allowed" else "Tap to allow Replify in the list",
                    trail = { Chip(if (notif) "On" else "Off", if (notif) ChipKind.Green else ChipKind.Red) },
                    onClick = { asking = Disclosure.NOTIFICATIONS })
                if (screenReading) {
                    Line()
                    RowItem("Read the open chat + floating icon", if (screen) "Allowed" else "Tap → Installed apps → Replify → On",
                        trail = { Chip(if (screen) "On" else "Off", if (screen) ChipKind.Green else ChipKind.Red) },
                        onClick = { asking = Disclosure.SCREEN })
                }
                Line()
                RowItem("Battery: no restriction", if (battery) "Replify can run in the background" else "Tap → find Replify → Don't optimise / Allow",
                    trail = { Chip(if (battery) "On" else "Off", if (battery) ChipKind.Green else ChipKind.Amber) },
                    onClick = { openSettings(context, Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS) })
                Line()
                RowItem("App info (restricted settings, auto launch)", "If a switch above is grey or blocked, start here",
                    onClick = { openSettings(context, Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)) })
            }

            SectionTitle("Switches")
            Group {
                RowItem("Read WhatsApp notifications", trail = {
                    Switch(checked = readNotifications, onCheckedChange = { readNotifications = it; cap.readNotifications = it })
                })
                Line()
                if (screenReading) {
                    RowItem("Read the open chat", "Off = nothing is read from the screen", trail = {
                        Switch(checked = screenCapture, onCheckedChange = { screenCapture = it; cap.screenCapture = it })
                    })
                    Line()
                    RowItem("Show the floating icon", "Over chats of clients you capture: AI reply and paste", trail = {
                        Switch(checked = showIcon, onCheckedChange = { showIcon = it; cap.showIcon = it })
                    })
                    Line()
                    RowItem("Icon in other apps too", "To paste a message you copied in Messenger, Gmail, Upwork … Those apps are never read.", trail = {
                        Switch(checked = iconEverywhere, enabled = showIcon, onCheckedChange = { iconEverywhere = it; cap.iconEverywhere = it })
                    })
                } else {
                    RowItem("Paste a copied message", "Long-press the Replify app icon → \"Paste a copied message\"", onClick = {
                        nav.go(Screen.QuickPaste("Other", null))
                    })
                }
                Line()
                RowItem("Pause everything", "Also in Quick Settings: add the Replify tile", trail = {
                    Switch(checked = paused, onCheckedChange = { paused = it; cap.paused = it })
                })
            }

            SectionTitle("Clients being captured · ${tracked.size}", "Refresh") { cap.refreshTracked(force = true) }
            Group {
                if (tracked.isEmpty()) {
                    RowItem("Nobody yet", "Open a client → Edit → turn on \"Capture this client\". New clients are captured by default.")
                } else {
                    tracked.take(20).forEachIndexed { i, t ->
                        if (i > 0) Line()
                        RowItem(t.name, if (t.phones.isEmpty()) "No WhatsApp number: matched by the saved name" else "Number ends …${t.phones.first().takeLast(4)}")
                    }
                }
            }
            Text("The name must be exactly as saved in your phone, or add the WhatsApp number to the client.",
                Modifier.padding(horizontal = 32.dp, vertical = 6.dp), color = P.sub, fontSize = 13.sp)

            SectionTitle("Activity")
            Group {
                RowItem("Last message captured", trail = { Text(ago(cap.lastCaptureAt), color = P.sub, fontSize = 14.sp) })
                Line()
                RowItem("Last sent to the server", trail = { Text(ago(cap.lastSentAt), color = P.sub, fontSize = 14.sp) })
                Line()
                RowItem("Waiting to send", if (pending > 0) "Sent automatically when the internet is back" else null,
                    trail = { Text("$pending", color = if (pending > 0) P.amber else P.sub) })
                Line()
                RowItem("Last WhatsApp notification read", trail = { Text(ago(cap.lastNotificationAt), color = P.sub, fontSize = 14.sp) })
                Line()
                RowItem("Last chat screen read", trail = { Text(ago(cap.lastScreenReadAt), color = P.sub, fontSize = 14.sp) })
            }
            val err = cap.lastError
            if (err != null) ErrorBox("Last problem: $err")
            Spacer(Modifier.height(10.dp))
            SoftButton("Send waiting messages now", { scope.launch { cap.sendNow(); tick++ } }, Modifier.padding(horizontal = 16.dp).fillMaxWidth())

            SectionTitle("realme 14T Pro: one-time setup")
            Group {
                Steps(
                    "1. Settings → Apps → App management → Replify → ⋮ (top right) → Allow restricted settings. (Needed because Replify was not installed from Play Store.)",
                    "2. Back here: tap \"Read WhatsApp notifications\" → turn on Replify → Allow.",
                    "3. Tap \"Read the open chat + floating icon\" → Installed apps (or Downloaded apps) → Replify → On → Allow.",
                    "4. Replify app info → Battery usage → Allow background activity (and Allow foreground activity).",
                    "5. Replify app info → Auto launch (or \"Allow auto launch\") → On.",
                    "6. Open Recent apps, pull down on Replify (or tap ⋮) → Lock, so realme does not close it.",
                    "7. Optional: pull down Quick Settings → ✎ edit → drag the Replify tile in, to pause capture with one tap.",
                )
            }
            Text("Replify never types, taps or sends anything in WhatsApp, and never reads other apps.",
                Modifier.padding(horizontal = 32.dp, vertical = 8.dp), color = P.sub, fontSize = 13.sp)
        }
    }

    val d = asking
    if (d != null) {
        DisclosureDialog(context, d, onAgree = {
            asking = null
            if (d == Disclosure.NOTIFICATIONS) openSettings(context, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            else openSettings(context, Settings.ACTION_ACCESSIBILITY_SETTINGS)
        }, onDecline = { asking = null })
    }
}

@Composable
private fun Steps(vararg lines: String) {
    Column(Modifier.padding(16.dp)) {
        lines.forEach { Text(it, Modifier.padding(bottom = 8.dp), color = P.text, fontSize = 14.5.sp) }
    }
}

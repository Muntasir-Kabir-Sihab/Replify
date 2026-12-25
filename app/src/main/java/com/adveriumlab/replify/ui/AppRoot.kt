package com.adveriumlab.replify.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adveriumlab.replify.Replify
import com.adveriumlab.replify.data.Api
import com.adveriumlab.replify.data.Store
import kotlinx.coroutines.launch

/** Every screen the app can show. */
sealed interface Screen {
    data object Today : Screen
    data object Inbox : Screen
    data class Client(val id: String) : Screen
    data class ContactEdit(val id: String?) : Screen
    data class AddMessage(val contactId: String?, val channel: String? = null) : Screen
    data class Paste(val contactId: String?, val importMode: Boolean, val text: String? = null,
                     val fileUri: String? = null, val nameHint: String? = null, val channel: String? = null) : Screen
    data class AiReply(val contactId: String, val messageId: String?, val messageIds: List<String> = emptyList(),
                       val channel: String? = null) : Screen
    data object Platforms : Screen
    data object ClickUp : Screen
    data object Database : Screen
    data class DatabaseTable(val name: String, val label: String) : Screen
    data class ClickUpList(val id: String, val name: String) : Screen
    data class ClickUpThread(val kind: String, val refId: String, val name: String, val contactId: String? = null) : Screen
    data object Settings : Screen
    data object AiKeys : Screen
    data object Capture : Screen
    data object Tasks : Screen
    data object Insights : Screen
    data object AnalysisList : Screen
    data class ClientAnalysis(val id: String) : Screen
    data class Assistant(val contactId: String?) : Screen
    data object Search : Screen
    data object Files : Screen
    data class MediaDetail(val id: String) : Screen
    data class ShareFiles(val uris: List<String>) : Screen
    data object ApiKeys : Screen
    data object Webhooks : Screen
    data class QuickPaste(val channel: String, val contactId: String?) : Screen
    data class Soon(val title: String, val note: String) : Screen
}

class Nav(start: Screen) {
    val stack = mutableStateListOf(start)
    val current: Screen get() = stack.last()
    fun go(s: Screen) { stack.add(s) }
    fun root(s: Screen) { stack.clear(); stack.add(s) }
    fun back(): Boolean = if (stack.size > 1) { stack.removeAt(stack.size - 1); true } else false
    /** Replace the current screen (for example after saving a new client). */
    fun replace(s: Screen) { stack.removeAt(stack.size - 1); stack.add(s) }
}

@Composable
fun AppRoot(api: Api, store: Store, start: Screen?) {
    var signedIn by remember { mutableStateOf(store.signedIn) }
    LaunchedEffect(Unit) { api.onSignedOut = { signedIn = false } }

    LaunchedEffect(Unit) { Replify.updater.check() }
    val required = Replify.updater.available?.takeIf { it.required }
    Box(Modifier.fillMaxSize().background(P.ground).systemBarsPadding().imePadding()) {
        if (required != null) {
            RequiredUpdateScreen(required)
        } else if (!signedIn) {
            LoginScreen(api, store) { signedIn = true }
        } else {
            MainShell(api, store, start) { signedIn = false }
        }
    }
}

@Composable
private fun MainShell(api: Api, store: Store, start: Screen?, onSignedOut: () -> Unit) {
    val nav = remember {
        Nav(Screen.Today).apply { if (start != null) go(start) }
    }
    LaunchedEffect(Unit) {
        // After signing in: fetch the clients to capture and the screen labels.
        Replify.capture.refreshTracked(force = true)
        Replify.capture.refreshConfig(force = true)
        runCatching { api.platforms() }
    }
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val openMenu: () -> Unit = { scope.launch { drawer.open() } }

    BackHandler(enabled = drawer.isOpen || nav.stack.size > 1) {
        if (drawer.isOpen) scope.launch { drawer.close() } else nav.back()
    }

    fun pick(s: Screen) {
        scope.launch { drawer.close() }
        nav.root(s)
    }

    fun soon(title: String, note: String) = pick(Screen.Soon(title, note))

    ModalNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = drawer.isOpen,
        drawerContent = {
            ModalDrawerSheet(Modifier.width(316.dp), drawerContainerColor = P.card) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
                    Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(store.userName ?: "?")
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(store.userName ?: "", fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = P.text)
                            Text(store.userEmail ?: "", fontSize = 13.sp, color = P.sub)
                        }
                    }
                    val cur = nav.stack.first()
                    DrawerGroup("Work")
                    DrawerItem("Today", Icons.Filled.Home, cur == Screen.Today) { pick(Screen.Today) }
                    DrawerItem("Inbox", Icons.Filled.Email, cur == Screen.Inbox) { pick(Screen.Inbox) }
                    DrawerItem("Clients", Icons.Filled.Person, false) { pick(Screen.Inbox) }
                    DrawerItem("Tasks", Icons.Filled.CheckCircle, cur == Screen.Tasks) { pick(Screen.Tasks) }
                    DrawerItem("Search", Icons.Filled.Search, cur == Screen.Search) { pick(Screen.Search) }
                    DrawerItem("ClickUp", Icons.Filled.CheckCircle, cur == Screen.ClickUp) { pick(Screen.ClickUp) }
                    DrawerItem("Incomplete & pending", Icons.Filled.Warning, false) { soon("Incomplete & pending", "Cut-off messages are completed automatically when you open the chat. Open promises and requests are on the Tasks screen.") }
                    DrawerGroup("AI")
                    DrawerItem("Assistant", Icons.Filled.Star, cur == Screen.Assistant(null)) { pick(Screen.Assistant(null)) }
                    DrawerItem("Knowledge", Icons.Filled.Info, false) { soon("Knowledge", "For now, add Knowledge in the Admin panel (Admin → Knowledge). An app screen comes later.") }
                    DrawerItem("Insights & reports", Icons.Filled.DateRange, cur == Screen.Insights) { pick(Screen.Insights) }
                    DrawerItem("Client analysis", Icons.Filled.Face, cur == Screen.AnalysisList) { pick(Screen.AnalysisList) }
                    DrawerItem("Skills", Icons.Filled.Build, false) { soon("Skills", "For now, write Skills in the Admin panel (Admin → Skills).") }
                    DrawerItem("Moods", Icons.Filled.Favorite, false) { soon("Moods", "For now, change Moods in the Admin panel (Admin → Moods). You can pick a mood on every reply.") }
                    DrawerGroup("Data")
                    DrawerItem("Import & add", Icons.Filled.Add, (cur as? Screen.Paste) != null) { pick(Screen.Paste(null, false)) }
                    DrawerItem("Files", Icons.AutoMirrored.Filled.List, cur == Screen.Files) { pick(Screen.Files) }
                    DrawerItem("Database", Icons.Filled.Build, cur == Screen.Database) { pick(Screen.Database) }
                    DrawerItem("Topics & categories", Icons.Filled.Create, false) { pick(Screen.AnalysisList) }
                    DrawerItem("Platforms", Icons.Filled.Share, cur == Screen.Platforms) { pick(Screen.Platforms) }
                    DrawerItem("Trash", Icons.Filled.Delete, false) { soon("Trash", "Deleted items stay 30 days. For now, restore them in the Admin panel (Admin → Trash).") }
                    DrawerGroup("System")
                    DrawerItem("Settings", Icons.Filled.Settings, cur == Screen.Settings) { pick(Screen.Settings) }
                    DrawerItem("Screen icon & capture", Icons.Filled.Notifications, cur == Screen.Capture) { pick(Screen.Capture) }
                    DrawerItem("AI providers & keys", Icons.Filled.Lock, cur == Screen.AiKeys) { pick(Screen.AiKeys) }
                    DrawerItem("API keys", Icons.Filled.AccountBox, cur == Screen.ApiKeys) { pick(Screen.ApiKeys) }
                    DrawerItem("Webhooks", Icons.AutoMirrored.Filled.Send, cur == Screen.Webhooks) { pick(Screen.Webhooks) }
                    DrawerItem("Status", Icons.Filled.ThumbUp, false) { pick(Screen.Capture) }
                    if (store.userRole == "admin") {
                        DrawerItem("Admin (web)", Icons.Filled.AccountCircle, false) {
                            scope.launch { drawer.close() }
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(store.server + "/admin")))
                        }
                    }
                }
            }
        },
    ) {
        Box(Modifier.fillMaxSize().background(P.ground)) {
            when (val s = nav.current) {
                Screen.Today -> TodayScreen(api, nav, openMenu)
                Screen.Inbox -> InboxScreen(api, nav, openMenu)
                is Screen.Client -> ClientScreen(api, nav, s.id)
                is Screen.ContactEdit -> ContactEditScreen(api, nav, s.id)
                is Screen.AddMessage -> AddMessageScreen(api, nav, s.contactId, s.channel)
                is Screen.Paste -> PasteScreen(api, store, nav, s.contactId, s.importMode, s.text, openMenu, s.fileUri, s.nameHint, s.channel)
                is Screen.AiReply -> AiReplyScreen(api, nav, s.contactId, s.messageId, s.messageIds, s.channel)
                Screen.Platforms -> PlatformsScreen(api, nav)
                Screen.ClickUp -> ClickUpHomeScreen(api, nav, openMenu)
                Screen.Database -> DatabaseScreen(api, nav, openMenu)
                is Screen.DatabaseTable -> DatabaseTableScreen(api, nav, s.name, s.label)
                is Screen.ClickUpList -> ClickUpListScreen(api, nav, s.id, s.name)
                is Screen.ClickUpThread -> ClickUpThreadScreen(api, nav, s.kind, s.refId, s.name, s.contactId)
                Screen.Settings -> SettingsScreen(api, store, nav, openMenu, onSignedOut)
                Screen.AiKeys -> AiKeysScreen(api, nav, openMenu)
                Screen.Capture -> CaptureScreen(nav, openMenu)
                Screen.Tasks -> TasksScreen(api, nav, openMenu)
                Screen.Insights -> InsightsScreen(api, nav, openMenu)
                Screen.AnalysisList -> ClientAnalysisListScreen(api, nav, openMenu)
                is Screen.ClientAnalysis -> ClientAnalysisScreen(api, nav, s.id)
                is Screen.Assistant -> AssistantScreen(api, nav, s.contactId, openMenu)
                Screen.Search -> SearchScreen(api, nav, openMenu)
                Screen.Files -> FilesScreen(api, nav, openMenu)
                is Screen.MediaDetail -> MediaDetailScreen(api, nav, s.id)
                is Screen.ShareFiles -> ShareFilesScreen(api, nav, s.uris)
                Screen.ApiKeys -> ApiKeysScreen(api, nav, openMenu)
                Screen.Webhooks -> WebhooksScreen(api, nav, openMenu)
                is Screen.QuickPaste -> QuickPasteScreen(api, nav, s.channel, s.contactId)
                is Screen.Soon -> SoonScreen(s.title, s.note, openMenu)
            }
        }
    }
}

@Composable
private fun DrawerGroup(name: String) {
    Text(name.uppercase(), Modifier.padding(start = 28.dp, top = 14.dp, bottom = 4.dp), fontSize = 11.5.sp,
        fontWeight = FontWeight.SemiBold, color = P.sub)
}

@Composable
private fun DrawerItem(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    NavigationDrawerItem(
        label = { Text(label, fontSize = 15.5.sp) },
        selected = selected,
        onClick = onClick,
        icon = { Icon(icon, contentDescription = null) },
        modifier = Modifier.padding(horizontal = 12.dp),
        colors = NavigationDrawerItemDefaults.colors(
            selectedContainerColor = P.blueTint, selectedTextColor = P.blue, selectedIconColor = P.blue,
            unselectedContainerColor = P.card, unselectedTextColor = P.text, unselectedIconColor = P.sub,
        ),
    )
}

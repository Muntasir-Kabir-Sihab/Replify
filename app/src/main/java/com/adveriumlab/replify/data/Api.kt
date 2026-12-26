package com.adveriumlab.replify.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okio.source
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class ApiException(val code: Int, message: String) : Exception(message)

/** Everything the app asks the Replify server. All calls run off the main thread. */
class Api(private val store: Store) {

    private val http = OkHttpClient.Builder()
        // Lets the Admin see which app version each person uses (Admin → Users).
        .addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder()
                .header("X-Replify-App", "${com.adveriumlab.replify.BuildConfig.VERSION_NAME} (${com.adveriumlab.replify.BuildConfig.VERSION_CODE})")
                .build())
        }
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(150, TimeUnit.SECONDS)   // AI answers can take a while
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val refreshLock = Mutex()

    /** Called when the session cannot be renewed, so the app can show the sign-in screen. */
    var onSignedOut: (() -> Unit)? = null

    // ------------------------------------------------------------ low level

    private fun send(method: String, path: String, body: Any?, token: String?): Pair<Int, String> {
        val builder = Request.Builder().url(store.server + path)
        if (token != null) builder.header("Authorization", "Bearer $token")
        val reqBody = body?.toString()?.toRequestBody(jsonType)
        when (method) {
            "GET" -> builder.get()
            "DELETE" -> if (reqBody != null) builder.delete(reqBody) else builder.delete()
            else -> builder.method(method, reqBody ?: "{}".toRequestBody(jsonType))
        }
        try {
            http.newCall(builder.build()).execute().use { r ->
                return r.code to (r.body?.string() ?: "")
            }
        } catch (e: IOException) {
            throw ApiException(0, "Cannot reach the server. Check the internet connection.")
        }
    }

    private fun errorText(code: Int, body: String): String {
        val detail = runCatching {
            val o = JSONObject(body)
            when (val d = o.opt("detail")) {
                is String -> d
                is JSONArray -> (0 until d.length()).joinToString("; ") { d.optJSONObject(it)?.optString("msg") ?: "" }
                else -> null
            }
        }.getOrNull()
        return when {
            !detail.isNullOrBlank() -> detail
            code == 404 -> "Not found."
            code >= 500 -> "The server had a problem ($code). Try again."
            else -> "Request failed ($code)."
        }
    }

    private suspend fun renew(usedToken: String?): Boolean = refreshLock.withLock {
        // Another call may have renewed it already.
        if (store.accessToken != null && store.accessToken != usedToken) return@withLock true
        val refresh = store.refreshToken ?: return@withLock false
        val (code, text) = send("POST", "/api/v1/auth/refresh", JSONObject().put("refresh_token", refresh), null)
        if (code != 200) return@withLock false
        val o = JSONObject(text)
        store.accessToken = o.getString("access_token")
        store.refreshToken = o.getString("refresh_token")
        true
    }

    private suspend fun call(method: String, path: String, body: Any? = null, auth: Boolean = true): String =
        withContext(Dispatchers.IO) {
            var token = if (auth) store.accessToken else null
            var (code, text) = send(method, path, body, token)
            if (auth && code == 401) {
                if (renew(token)) {
                    token = store.accessToken
                    val again = send(method, path, body, token)
                    code = again.first
                    text = again.second
                } else {
                    store.clearSession()
                    withContext(Dispatchers.Main) { onSignedOut?.invoke() }
                    throw ApiException(401, "Please sign in again.")
                }
            }
            if (code !in 200..299) throw ApiException(code, errorText(code, text))
            text
        }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    // ------------------------------------------------------------ sign in

    suspend fun login(server: String, email: String, password: String, device: String) {
        store.server = server
        val text = call("POST", "/api/v1/auth/login",
            JSONObject().put("email", email.trim()).put("password", password).put("device_name", device), auth = false)
        val o = JSONObject(text)
        store.accessToken = o.getString("access_token")
        store.refreshToken = o.getString("refresh_token")
        val me = JSONObject(call("GET", "/api/v1/auth/me"))
        store.userName = me.optString("name")
        store.userEmail = me.optString("email")
        store.userRole = me.optString("role")
        store.theme = me.optString("theme", "system")
    }

    /** The account (name, role, look). Called when the app opens, so a change made on the web shows here too. */
    suspend fun refreshMe(): String {
        val me = JSONObject(call("GET", "/api/v1/auth/me"))
        store.userName = me.optString("name")
        store.userEmail = me.optString("email")
        store.userRole = me.optString("role")
        store.theme = me.optString("theme", "system")
        return store.theme
    }

    /** Saves the look (system, light or dark) on the account: the web app and Admin change too. */
    suspend fun saveTheme(theme: String) {
        call("PATCH", "/api/v1/auth/me", JSONObject().put("theme", theme))
        store.theme = theme
    }

    suspend fun changePassword(current: String, new: String) {
        call("POST", "/api/v1/auth/password", JSONObject().put("current_password", current).put("new_password", new))
    }

    suspend fun logout() {
        val refresh = store.refreshToken
        if (refresh != null) runCatching { call("POST", "/api/v1/auth/logout", JSONObject().put("refresh_token", refresh), auth = false) }
        store.clearSession()
    }

    // ------------------------------------------------------------ clients and messages

    suspend fun today(): Today = Today.from(JSONObject(call("GET", "/api/v1/today")))

    suspend fun contacts(query: String = ""): List<Contact> =
        JSONArray(call("GET", "/api/v1/contacts?q=" + enc(query))).mapObjects { Contact.from(it) }

    suspend fun contact(id: String): Contact = Contact.from(JSONObject(call("GET", "/api/v1/contacts/$id")))

    private fun contactJson(name: String, business: String?, tag: String, notes: String?, channels: List<ChannelAddress>, track: Boolean, isGroup: Boolean) =
        JSONObject()
            .put("name", name)
            .put("track", track)
            .put("is_group", isGroup)
            .put("business", business ?: JSONObject.NULL)
            .put("tag", tag)
            .put("notes", notes ?: JSONObject.NULL)
            .put("channels", JSONArray().apply { channels.forEach { put(it.toJson()) } })

    suspend fun createContact(name: String, business: String?, tag: String, notes: String?, channels: List<ChannelAddress>, track: Boolean, isGroup: Boolean = false): Contact =
        Contact.from(JSONObject(call("POST", "/api/v1/contacts", contactJson(name, business, tag, notes, channels, track, isGroup))))

    suspend fun updateContact(id: String, name: String, business: String?, tag: String, notes: String?, channels: List<ChannelAddress>, track: Boolean, isGroup: Boolean = false): Contact =
        Contact.from(JSONObject(call("PATCH", "/api/v1/contacts/$id", contactJson(name, business, tag, notes, channels, track, isGroup))))

    suspend fun deleteContact(id: String) {
        call("DELETE", "/api/v1/contacts/$id")
    }

    suspend fun messages(contactId: String, channel: String? = null): List<Message> {
        val only = channel?.let { "&channel=" + java.net.URLEncoder.encode(it, "UTF-8") } ?: ""
        return JSONArray(call("GET", "/api/v1/contacts/$contactId/messages?limit=500$only")).mapObjects { Message.from(it) }
    }

    /** The platforms a client has written on, for the tabs above the chat. */
    suspend fun contactChannels(contactId: String): List<ChannelCount> =
        JSONArray(call("GET", "/api/v1/contacts/$contactId/channels")).mapObjects { ChannelCount.from(it) }

    suspend fun platforms(): List<Platform> =
        JSONArray(call("GET", "/api/v1/channels")).mapObjects { Platform(it.optString("name"), it.optBoolean("built_in")) }
            .also { list -> PlatformList.names = list.map { it.name } }

    suspend fun addPlatform(name: String) {
        call("POST", "/api/v1/channels", JSONObject().put("name", name))
    }

    suspend fun removePlatform(name: String) {
        call("DELETE", "/api/v1/channels/" + java.net.URLEncoder.encode(name, "UTF-8").replace("+", "%20"))
    }

    /** Saves messages in batches of 1000. */
    suspend fun addMessages(contactId: String, items: List<NewMessage>): SaveResult {
        var saved = 0
        var skipped = 0
        items.chunked(1000).forEach { chunk ->
            val body = JSONObject().put("messages", JSONArray().apply { chunk.forEach { put(it.toJson()) } })
            val o = JSONObject(call("POST", "/api/v1/contacts/$contactId/messages", body))
            saved += o.optInt("saved")
            skipped += o.optInt("skipped")
        }
        return SaveResult(saved, skipped)
    }

    suspend fun deleteMessage(id: String) {
        call("DELETE", "/api/v1/messages/$id")
    }

    suspend fun parse(text: String, contactName: String?, tzOffsetMinutes: Int): ParseResult =
        ParseResult.from(JSONObject(call("POST", "/api/v1/parse", JSONObject()
            .put("text", text)
            .put("contact_name", contactName ?: JSONObject.NULL)
            .put("tz_offset_minutes", tzOffsetMinutes))))

    // ------------------------------------------------------------ AI

    /** Reply to one message, several chosen messages, or the newest message (on one platform when [channel] is set). */
    suspend fun startAi(contactId: String, messageId: String?, messageIds: List<String> = emptyList(), channel: String? = null): AiSession =
        AiSession.from(JSONObject(call("POST", "/api/v1/contacts/$contactId/ai", JSONObject()
            .put("message_id", messageId ?: JSONObject.NULL)
            .put("message_ids", if (messageIds.isEmpty()) JSONObject.NULL else JSONArray(messageIds))
            .put("channel", channel ?: JSONObject.NULL))))

    suspend fun writeReplies(sessionId: String, answer: String?, moodId: String?, instruction: String?): AiSession =
        AiSession.from(JSONObject(call("POST", "/api/v1/ai/sessions/$sessionId/replies", JSONObject()
            .put("answer", answer ?: JSONObject.NULL)
            .put("mood_id", moodId ?: JSONObject.NULL)
            .put("instruction", instruction ?: JSONObject.NULL))))

    suspend fun moods(): List<Mood> = JSONArray(call("GET", "/api/v1/ai/moods")).mapObjects { Mood.from(it) }

    suspend fun aiSettings(): AiSettings = AiSettings.from(JSONObject(call("GET", "/api/v1/ai/settings")))

    suspend fun saveAiSettings(changes: JSONObject): AiSettings =
        AiSettings.from(JSONObject(call("PATCH", "/api/v1/ai/settings", changes)))

    suspend fun aiKeys(): List<AiKey> = JSONArray(call("GET", "/api/v1/ai/keys")).mapObjects { AiKey.from(it) }

    /** provider "auto" lets the server work out the company from the key. */
    suspend fun addAiKey(provider: String, label: String?, apiKey: String?, model: String?, baseUrl: String?): AiKey =
        AiKey.from(JSONObject(call("POST", "/api/v1/ai/keys", JSONObject()
            .put("provider", provider)
            .put("label", label ?: JSONObject.NULL)
            .put("api_key", apiKey ?: JSONObject.NULL)
            .put("default_model", model ?: JSONObject.NULL)
            .put("base_url", baseUrl ?: JSONObject.NULL))))

    suspend fun detectAiKey(apiKey: String?, baseUrl: String?): DetectedKey =
        DetectedKey.from(JSONObject(call("POST", "/api/v1/ai/keys/detect", JSONObject()
            .put("api_key", apiKey ?: JSONObject.NULL)
            .put("base_url", baseUrl ?: JSONObject.NULL))))

    suspend fun aiProviders(): List<ProviderInfo> = JSONArray(call("GET", "/api/v1/ai/providers")).mapObjects {
        ProviderInfo(it.optString("id"), it.optString("name"), it.optBoolean("needs_base_url"), it.optBoolean("needs_key", true))
    }

    suspend fun aiKeyModels(id: String): List<String> {
        val a = JSONObject(call("GET", "/api/v1/ai/keys/$id/models")).optJSONArray("models") ?: return emptyList()
        return (0 until a.length()).map { a.getString(it) }
    }

    suspend fun editAiKey(id: String, changes: JSONObject): AiKey = AiKey.from(JSONObject(call("PATCH", "/api/v1/ai/keys/$id", changes)))

    // ------------------------------------------------------------ ClickUp

    /** null when ClickUp is not connected; otherwise the Workspace name. */
    suspend fun clickUpWorkspace(): String? {
        val o = JSONObject(call("GET", "/api/v1/clickup/connection"))
        return if (o.optBoolean("connected")) o.optString("team_name") else null
    }

    suspend fun connectClickUp(token: String): String =
        JSONObject(call("POST", "/api/v1/clickup/connection", JSONObject().put("token", token))).optString("team_name")

    suspend fun disconnectClickUp() {
        call("DELETE", "/api/v1/clickup/connection")
    }

    suspend fun clickUpTree(): CuTree = cuTree(JSONObject(call("GET", "/api/v1/clickup/tree")))

    /** Every connected ClickUp Workspace (from one or more ClickUp accounts). */
    suspend fun clickUpWorkspaces(): List<CuWorkspace> =
        JSONArray(call("GET", "/api/v1/clickup/connections")).mapObjects { cuWorkspace(it) }

    /** Switches Workspace; the web opens the same one. */
    suspend fun openClickUpWorkspace(id: String) {
        call("POST", "/api/v1/clickup/connections/$id/open")
    }

    suspend fun removeClickUpWorkspace(id: String) {
        call("DELETE", "/api/v1/clickup/connections/$id")
    }

    suspend fun clickUpMembers(): List<CuMember> =
        JSONArray(call("GET", "/api/v1/clickup/members")).mapObjects { CuMember(it.optString("id"), it.optString("name"), it.optBoolean("me")) }

    /** Adds a task (or a subtask, with parent) in ClickUp. Only when the person presses Add. */
    suspend fun clickUpCreateTask(listId: String, name: String, status: String? = null, parent: String? = null): CuTask {
        val o = JSONObject().put("name", name)
        if (status != null) o.put("status", status)
        if (parent != null) o.put("parent", parent)
        return cuTask(JSONObject(call("POST", "/api/v1/clickup/lists/$listId/tasks", o)))
    }

    /** Changes a task: name, description, status, priority (0 clears), due (yyyy-MM-ddTHH:mm:ss) or clear_due, assignees. */
    suspend fun clickUpEditTask(taskId: String, changes: JSONObject): CuTask =
        cuTask(JSONObject(call("PATCH", "/api/v1/clickup/tasks/$taskId", changes)))

    suspend fun clickUpTasks(listId: String): List<CuTask> =
        JSONArray(call("GET", "/api/v1/clickup/lists/$listId/tasks")).mapObjects { cuTask(it) }

    suspend fun clickUpThread(kind: String, refId: String, name: String): CuThread =
        if (kind == "task") cuThread(JSONObject(call("GET", "/api/v1/clickup/tasks/$refId")), "comments")
        else cuThread(JSONObject(call("GET", "/api/v1/clickup/channels/$refId/messages?name=" +
            java.net.URLEncoder.encode(name, "UTF-8"))), "messages")

    /** Sends only when the person pressed Send. */
    suspend fun clickUpSend(kind: String, refId: String, name: String, text: String, contactId: String?) {
        val path = if (kind == "task") "/api/v1/clickup/tasks/$refId/comments" else "/api/v1/clickup/channels/$refId/messages"
        call("POST", path, JSONObject().put("text", text).put("name", name).put("contact_id", contactId ?: JSONObject.NULL))
    }

    suspend fun clickUpAi(kind: String, refId: String, name: String, itemIds: List<String>, contactId: String?): AiSession =
        AiSession.from(JSONObject(call("POST", "/api/v1/clickup/ai", JSONObject()
            .put("kind", kind).put("ref_id", refId).put("name", name)
            .put("item_ids", if (itemIds.isEmpty()) JSONObject.NULL else JSONArray(itemIds))
            .put("contact_id", contactId ?: JSONObject.NULL))))

    suspend fun clickUpStatuses(listId: String): List<CuStatus> =
        JSONArray(call("GET", "/api/v1/clickup/lists/$listId/statuses")).mapObjects { CuStatus(it.optString("status"), it.str("color")) }

    suspend fun clickUpSetStatus(taskId: String, status: String) {
        call("PUT", "/api/v1/clickup/tasks/$taskId/status", JSONObject().put("status", status))
    }

    suspend fun clickUpLinks(contactId: String): List<CuLink> =
        JSONArray(call("GET", "/api/v1/contacts/$contactId/clickup")).mapObjects {
            CuLink(it.optString("id"), it.optString("kind"), it.optString("ref_id"), it.optString("name"))
        }

    suspend fun linkClickUp(contactId: String, kind: String, refId: String, name: String) {
        call("POST", "/api/v1/contacts/$contactId/clickup", JSONObject().put("kind", kind).put("ref_id", refId).put("name", name))
    }

    suspend fun unlinkClickUp(contactId: String, linkId: String) {
        call("DELETE", "/api/v1/contacts/$contactId/clickup/$linkId")
    }

    suspend fun dbOverview(): JSONObject = JSONObject(call("GET", "/api/v1/database/overview"))

    suspend fun dbTable(name: String, offset: Int = 0): JSONObject = JSONObject(call("GET", "/api/v1/database/table/$name?limit=50&offset=$offset"))

    suspend fun syncClickUp(contactId: String): Int =
        JSONObject(call("POST", "/api/v1/contacts/$contactId/clickup/sync")).optInt("saved")

    /** The whole saved key, after the person types their own password. */
    suspend fun revealAiKey(id: String, password: String): String =
        JSONObject(call("POST", "/api/v1/ai/keys/$id/reveal", JSONObject().put("password", password))).optString("api_key")

    suspend fun testAiKey(id: String): Pair<Boolean, String> {
        val o = JSONObject(call("POST", "/api/v1/ai/keys/$id/test"))
        return o.optBoolean("ok") to o.optString("message")
    }

    suspend fun deleteAiKey(id: String) {
        call("DELETE", "/api/v1/ai/keys/$id")
    }

    // ------------------------------------------------------------ automatic capture

    suspend fun tracked(): JSONArray = JSONArray(call("GET", "/api/v1/app/tracked"))

    suspend fun captureConfig(): JSONObject = JSONObject(call("GET", "/api/v1/app/capture-config"))

    suspend fun sendCapture(items: JSONArray): JSONObject =
        JSONObject(call("POST", "/api/v1/capture", JSONObject().put("items", items)))

    suspend fun reportProblem(kind: String, detail: String, appVersion: String, device: String) {
        call("POST", "/api/v1/app/problem", JSONObject()
            .put("kind", kind).put("detail", detail).put("app_version", appVersion).put("device", device))
    }

    // ------------------------------------------------------------ analysis (step 6)

    suspend fun tasks(status: String = "open", contactId: String? = null): List<TaskItem> {
        val q = "?status=$status" + (if (contactId != null) "&contact_id=$contactId" else "")
        return JSONArray(call("GET", "/api/v1/tasks$q")).mapObjects { TaskItem.from(it) }
    }

    suspend fun todayTasks(): List<TaskItem> = JSONArray(call("GET", "/api/v1/today/tasks")).mapObjects { TaskItem.from(it) }

    suspend fun addTask(title: String, kind: String, contactId: String?, dueAt: java.time.OffsetDateTime?): TaskItem =
        TaskItem.from(JSONObject(call("POST", "/api/v1/tasks", JSONObject()
            .put("title", title).put("kind", kind)
            .put("contact_id", contactId ?: JSONObject.NULL)
            .put("due_at", dueAt?.toString() ?: JSONObject.NULL))))

    suspend fun setTaskDone(id: String, done: Boolean): TaskItem =
        TaskItem.from(JSONObject(call("PATCH", "/api/v1/tasks/$id", JSONObject().put("status", if (done) "done" else "open"))))

    suspend fun deleteTask(id: String) {
        call("DELETE", "/api/v1/tasks/$id")
    }

    suspend fun analyze(contactId: String, days: Int = 30): Analysis =
        Analysis.from(JSONObject(call("POST", "/api/v1/contacts/$contactId/analyze", JSONObject().put("days", days))))

    suspend fun latestAnalysis(contactId: String): Analysis? {
        val text = call("GET", "/api/v1/contacts/$contactId/analysis").trim()
        return if (text == "null" || text.isEmpty()) null else Analysis.from(JSONObject(text))
    }

    suspend fun reportFormats(): List<ReportFormat> = JSONArray(call("GET", "/api/v1/report-formats")).mapObjects { ReportFormat.from(it) }

    suspend fun reports(): List<ReportItem> = JSONArray(call("GET", "/api/v1/reports")).mapObjects { ReportItem.from(it) }

    suspend fun makeReport(days: Int, formatId: String?, contactId: String?): ReportItem =
        ReportItem.from(JSONObject(call("POST", "/api/v1/reports", JSONObject()
            .put("days", days)
            .put("format_id", formatId ?: JSONObject.NULL)
            .put("contact_id", contactId ?: JSONObject.NULL))))

    suspend fun deleteReport(id: String) {
        call("DELETE", "/api/v1/reports/$id")
    }

    suspend fun schedule(): Schedule = Schedule.from(JSONObject(call("GET", "/api/v1/report-schedule")))

    suspend fun saveSchedule(s: Schedule): Schedule = Schedule.from(JSONObject(call("PUT", "/api/v1/report-schedule", JSONObject()
        .put("enabled", s.enabled).put("hour", s.hour).put("days", s.days).put("format_id", s.formatId ?: JSONObject.NULL))))

    suspend fun ask(question: String, chatId: String?, contactId: String?, days: Int): AssistantChat =
        AssistantChat.from(JSONObject(call("POST", "/api/v1/assistant", JSONObject()
            .put("question", question)
            .put("chat_id", chatId ?: JSONObject.NULL)
            .put("contact_id", contactId ?: JSONObject.NULL)
            .put("days", days))))

    suspend fun searchMessages(q: String): List<FoundMessage> =
        JSONObject(call("GET", "/api/v1/search?q=" + enc(q))).arr("messages").mapObjects { FoundMessage.from(it) }

    // ------------------------------------------------------------ media (step 7)

    /** Sends a request whose body is built fresh for each try (a file can only be streamed once). */
    private suspend fun callWith(path: String, makeBody: () -> RequestBody): String = withContext(Dispatchers.IO) {
        fun once(token: String?): Pair<Int, String> {
            val b = Request.Builder().url(store.server + path).post(makeBody())
            if (token != null) b.header("Authorization", "Bearer $token")
            try {
                uploadHttp.newCall(b.build()).execute().use { r -> return r.code to (r.body?.string() ?: "") }
            } catch (e: IOException) {
                throw ApiException(0, "Upload failed. Check the internet connection and try again.")
            }
        }
        var token = store.accessToken
        var (code, text) = once(token)
        if (code == 401) {
            if (renew(token)) {
                token = store.accessToken
                val again = once(token)
                code = again.first
                text = again.second
            } else {
                store.clearSession()
                withContext(Dispatchers.Main) { onSignedOut?.invoke() }
                throw ApiException(401, "Please sign in again.")
            }
        }
        if (code !in 200..299) throw ApiException(code, errorText(code, text))
        text
    }

    private val uploadHttp by lazy {
        http.newBuilder().writeTimeout(10, TimeUnit.MINUTES).readTimeout(5, TimeUnit.MINUTES).build()
    }

    /** Name and type of a file picked on the phone; adds the extension when Android left it out. */
    fun describeFile(resolver: android.content.ContentResolver, uri: android.net.Uri): Triple<String, String, Long> {
        var name: String? = null
        var size = -1L
        runCatching {
            resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME, android.provider.OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    name = c.getString(0)
                    if (!c.isNull(1)) size = c.getLong(1)
                }
            }
        }
        val type = resolver.getType(uri) ?: "application/octet-stream"
        var n = (name ?: uri.lastPathSegment?.substringAfterLast('/') ?: "file").ifBlank { "file" }
        if (!n.contains('.')) {
            val ext = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(type)
            if (ext != null) n = "$n.$ext"
        }
        return Triple(n, type, size)
    }

    suspend fun uploadMedia(
        resolver: android.content.ContentResolver,
        uri: android.net.Uri,
        contactId: String,
        fromMe: Boolean,
        caption: String?,
    ): MediaItem {
        val (name, type, size) = describeFile(resolver, uri)
        val text = callWith("/api/v1/media") {
            val fileBody = object : RequestBody() {
                override fun contentType() = type.toMediaTypeOrNull()
                override fun contentLength() = size
                override fun writeTo(sink: okio.BufferedSink) {
                    val input = resolver.openInputStream(uri) ?: throw IOException("Cannot open the file")
                    input.use { sink.writeAll(it.source()) }
                }
            }
            val b = MultipartBody.Builder().setType(MultipartBody.FORM)
                .addFormDataPart("contact_id", contactId)
                .addFormDataPart("direction", if (fromMe) "out" else "in")
                .addFormDataPart("file", name, fileBody)
            if (!caption.isNullOrBlank()) b.addFormDataPart("caption", caption.trim())
            b.build()
        }
        return MediaItem.from(JSONObject(text))
    }

    suspend fun mediaList(contactId: String? = null, kind: String? = null, q: String? = null): List<MediaItem> {
        val params = listOfNotNull(
            contactId?.let { "contact_id=$it" }, kind?.let { "kind=$it" },
            q?.takeIf { it.isNotBlank() }?.let { "q=" + enc(it.trim()) },
        )
        val path = "/api/v1/media" + if (params.isEmpty()) "" else "?" + params.joinToString("&")
        return JSONArray(call("GET", path)).mapObjects { MediaItem.from(it) }
    }

    suspend fun mediaItem(id: String): MediaItem = MediaItem.from(JSONObject(call("GET", "/api/v1/media/$id")))

    suspend fun readMediaAgain(id: String): MediaItem = MediaItem.from(JSONObject(call("POST", "/api/v1/media/$id/read")))

    suspend fun deleteMedia(id: String) {
        call("DELETE", "/api/v1/media/$id")
    }

    /** Downloads the file into `dest` (kept as a cache; reused when it is already there). */
    suspend fun downloadMedia(id: String, dest: java.io.File): java.io.File = withContext(Dispatchers.IO) {
        if (dest.isFile && dest.length() > 0) return@withContext dest
        fun once(token: String?): Int {
            val b = Request.Builder().url(store.server + "/api/v1/media/$id/file").get()
            if (token != null) b.header("Authorization", "Bearer $token")
            try {
                uploadHttp.newCall(b.build()).execute().use { r ->
                    if (r.code == 200) {
                        dest.parentFile?.mkdirs()
                        val tmp = java.io.File(dest.path + ".part")
                        r.body?.byteStream()?.use { input -> tmp.outputStream().use { input.copyTo(it) } }
                        if (!tmp.renameTo(dest)) throw IOException("Cannot save the file")
                    }
                    return r.code
                }
            } catch (e: IOException) {
                throw ApiException(0, "Download failed. Check the internet connection.")
            }
        }
        var token = store.accessToken
        var code = once(token)
        if (code == 401 && renew(token)) {
            token = store.accessToken
            code = once(token)
        }
        when (code) {
            200 -> dest
            401 -> throw ApiException(401, "Please sign in again.")
            404 -> throw ApiException(404, "File not found.")
            410 -> throw ApiException(410, "The file is missing on the server.")
            else -> throw ApiException(code, "Download failed ($code).")
        }
    }

    // ------------------------------------------------------------ API keys and webhooks (step 8)

    suspend fun integrationOptions(): IntegrationOptions = IntegrationOptions.from(JSONObject(call("GET", "/api/v1/integrations/options")))

    suspend fun apiKeys(): List<ApiKeyItem> = JSONArray(call("GET", "/api/v1/api-keys")).mapObjects { ApiKeyItem.from(it) }

    suspend fun createApiKey(name: String, scopes: List<String>, expiresDays: Int?): ApiKeyItem =
        ApiKeyItem.from(JSONObject(call("POST", "/api/v1/api-keys", JSONObject()
            .put("name", name).put("scopes", JSONArray(scopes)).put("expires_days", expiresDays ?: JSONObject.NULL))))

    suspend fun deleteApiKey(id: String) {
        call("DELETE", "/api/v1/api-keys/$id")
    }

    suspend fun revealApiKey(id: String, password: String): String =
        JSONObject(call("POST", "/api/v1/api-keys/$id/reveal", JSONObject().put("password", password))).optString("key")

    suspend fun revealWebhookSecret(id: String, password: String): String =
        JSONObject(call("POST", "/api/v1/webhooks/$id/reveal", JSONObject().put("password", password))).optString("secret")

    suspend fun webhooks(): List<WebhookItem> = JSONArray(call("GET", "/api/v1/webhooks")).mapObjects { WebhookItem.from(it) }

    suspend fun createWebhook(name: String, url: String, events: List<String>): WebhookItem =
        WebhookItem.from(JSONObject(call("POST", "/api/v1/webhooks", JSONObject()
            .put("name", name).put("url", url.trim()).put("events", JSONArray(events)))))

    suspend fun setWebhookActive(id: String, active: Boolean): WebhookItem =
        WebhookItem.from(JSONObject(call("PATCH", "/api/v1/webhooks/$id", JSONObject().put("is_active", active))))

    suspend fun newWebhookSecret(id: String): WebhookItem = WebhookItem.from(JSONObject(call("POST", "/api/v1/webhooks/$id/secret")))

    /** Returns null when the test call worked, otherwise what went wrong. */
    suspend fun testWebhook(id: String): String? {
        val o = JSONObject(call("POST", "/api/v1/webhooks/$id/test"))
        return if (o.optBoolean("ok")) null else (o.str("error") ?: "Failed")
    }

    suspend fun deliveries(id: String): List<Delivery> = JSONArray(call("GET", "/api/v1/webhooks/$id/deliveries")).mapObjects { Delivery.from(it) }

    suspend fun deleteWebhook(id: String) {
        call("DELETE", "/api/v1/webhooks/$id")
    }
}

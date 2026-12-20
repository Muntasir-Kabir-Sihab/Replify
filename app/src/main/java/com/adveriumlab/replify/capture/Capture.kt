package com.adveriumlab.replify.capture

import android.content.Context
import android.os.Build
import com.adveriumlab.replify.BuildConfig
import com.adveriumlab.replify.data.Api
import com.adveriumlab.replify.data.ApiException
import com.adveriumlab.replify.data.Store
import com.adveriumlab.replify.data.strings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

/** One message seen on the phone, before it is sent to the server. */
data class CaptureItem(
    val name: String,          // chat title on the phone (saved name, or the number)
    val phone: String?,
    val direction: String,     // in | out
    val text: String,
    val sentAtMillis: Long,
    val source: String,        // notification | screen
    val incomplete: Boolean,
    val sender: String? = null,   // who wrote it, in a WhatsApp group
    val group: Boolean = false,   // seen in a group chat
) {
    fun key(): String = "$direction|${name.lowercase()}|${normalize(text)}|${sentAtMillis / 60_000}"

    fun toJson(): JSONObject = JSONObject()
        .put("name", name)
        .put("phone", phone ?: JSONObject.NULL)
        .put("direction", direction)
        .put("text", text)
        .put("sent_at", Instant.ofEpochMilli(sentAtMillis).toString())
        .put("source", source)
        .put("incomplete", incomplete)
        .put("channel", "WhatsApp")
        .put("sender", sender ?: JSONObject.NULL)
        .put("group", group)

    companion object {
        fun normalize(t: String) = t.lowercase().replace(Regex("\\s+"), " ").trim().removeSuffix("…").removeSuffix("...").trim()
    }
}

data class Tracked(val id: String, val name: String, val phones: List<String>, val isGroup: Boolean = false)

/** Screen labels for reading WhatsApp; downloaded from the server so they can change without a new app. */
data class CaptureConfig(
    val packages: List<String>,
    val titleIds: List<String>,
    val messageTextIds: List<String>,
    val timeIds: List<String>,
    val outgoingIds: List<String>,
    val readMore: List<String>,
    val maxScreenAgeHours: Int,
    val senderNameIds: List<String> = listOf("name_in_group", "name_in_group_tv"),
) {
    companion object {
        val DEFAULT = CaptureConfig(
            packages = listOf("com.whatsapp", "com.whatsapp.w4b"),
            titleIds = listOf("conversation_contact_name"),
            messageTextIds = listOf("message_text"),
            timeIds = listOf("date"),
            outgoingIds = listOf("status"),
            readMore = listOf("Read more", "আরও পড়ুন", "Leer más"),
            maxScreenAgeHours = 12,
        )

        fun from(o: JSONObject): CaptureConfig {
            fun list(key: String, fallback: List<String>) = o.optJSONArray(key)?.strings()?.filter { it.isNotBlank() }?.ifEmpty { null } ?: fallback
            return CaptureConfig(
                packages = list("packages", DEFAULT.packages),
                titleIds = list("title_ids", DEFAULT.titleIds),
                messageTextIds = list("message_text_ids", DEFAULT.messageTextIds),
                timeIds = list("time_ids", DEFAULT.timeIds),
                outgoingIds = list("outgoing_marker_ids", DEFAULT.outgoingIds),
                readMore = list("read_more_texts", DEFAULT.readMore),
                maxScreenAgeHours = o.optInt("max_screen_age_hours", DEFAULT.maxScreenAgeHours),
                senderNameIds = list("sender_name_ids", DEFAULT.senderNameIds),
            )
        }
    }
}

/**
 * The capture engine shared by the notification reader and the screen reader.
 * - Only messages of clients marked "Capture" leave the phone.
 * - Messages wait in a queue on the phone when there is no internet, and are sent later.
 * - The same message is not sent twice.
 */
class Capture(context: Context, private val store: Store, private val api: Api) {

    private val prefs = context.getSharedPreferences("replify_capture", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queueLock = Any()
    private val sendLock = Mutex()
    private val recent = LinkedHashSet<String>()

    // ------------------------------------------------------------ switches (each one separate)

    var readNotifications: Boolean
        get() = prefs.getBoolean("read_notifications", true)
        set(v) = prefs.edit().putBoolean("read_notifications", v).apply()

    var screenCapture: Boolean
        get() = prefs.getBoolean("screen_capture", true)
        set(v) = prefs.edit().putBoolean("screen_capture", v).apply()

    var showIcon: Boolean
        get() = prefs.getBoolean("show_icon", true)
        set(v) = prefs.edit().putBoolean("show_icon", v).apply()

    /** Also show the icon in other apps (only to paste a copied message; other apps are never read). */
    var iconEverywhere: Boolean
        get() = prefs.getBoolean("icon_everywhere", true)
        set(v) = prefs.edit().putBoolean("icon_everywhere", v).apply()

    /** The client last used in "Paste a copied message", offered first next time. */
    var quickContactId: String?
        get() = prefs.getString("quick_contact_id", null)
        set(v) = prefs.edit().putString("quick_contact_id", v).apply()

    /** Pause everything (Quick Settings tile). */
    var paused: Boolean
        get() = prefs.getBoolean("paused", false)
        set(v) = prefs.edit().putBoolean("paused", v).apply()

    // ------------------------------------------------------------ status for the Capture screen

    val lastCaptureAt: Long get() = prefs.getLong("last_capture_at", 0)
    val lastSentAt: Long get() = prefs.getLong("last_sent_at", 0)
    val lastError: String? get() = prefs.getString("last_error", null)
    val lastScreenReadAt: Long get() = prefs.getLong("last_screen_read_at", 0)
    val lastNotificationAt: Long get() = prefs.getLong("last_notification_at", 0)

    fun markNotificationSeen() = prefs.edit().putLong("last_notification_at", System.currentTimeMillis()).apply()
    fun markScreenRead() = prefs.edit().putLong("last_screen_read_at", System.currentTimeMillis()).apply()

    val pendingCount: Int get() = synchronized(queueLock) { readQueue().length() }

    // ------------------------------------------------------------ tracked clients (kept on the phone)

    fun tracked(): List<Tracked> {
        val raw = prefs.getString("tracked", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                Tracked(o.getString("id"), o.getString("name"), o.optJSONArray("phones")?.strings() ?: emptyList(),
                    o.optBoolean("is_group", false))
            }
        }.getOrDefault(emptyList())
    }

    /** Finds a tracked client by the chat title: the saved name, or the phone number when the name is not saved. */
    fun match(title: String): Tracked? {
        val t = title.trim().lowercase().replace(Regex("\\s+"), " ")
        val d = title.filter { it.isDigit() }.takeLast(10)
        return tracked().firstOrNull { tr ->
            tr.name.trim().lowercase().replace(Regex("\\s+"), " ") == t || (d.length >= 7 && tr.phones.any { it == d })
        }
    }

    fun refreshTracked(force: Boolean = false) {
        if (!store.signedIn) return
        val age = System.currentTimeMillis() - prefs.getLong("tracked_at", 0)
        if (!force && age < 15 * 60_000) return
        scope.launch {
            runCatching {
                val arr = api.tracked()
                prefs.edit().putString("tracked", arr.toString()).putLong("tracked_at", System.currentTimeMillis()).apply()
            }
        }
    }

    // ------------------------------------------------------------ screen labels from the server

    @Volatile private var cachedConfig: CaptureConfig? = null

    fun config(): CaptureConfig {
        cachedConfig?.let { return it }
        val raw = prefs.getString("config", null)
        val cfg = raw?.let { runCatching { CaptureConfig.from(JSONObject(it)) }.getOrNull() } ?: CaptureConfig.DEFAULT
        cachedConfig = cfg
        return cfg
    }

    fun refreshConfig(force: Boolean = false) {
        if (!store.signedIn) return
        val age = System.currentTimeMillis() - prefs.getLong("config_at", 0)
        if (!force && age < 30 * 60_000) return
        scope.launch {
            runCatching {
                val o = api.captureConfig()
                prefs.edit().putString("config", o.toString()).putLong("config_at", System.currentTimeMillis()).apply()
                cachedConfig = CaptureConfig.from(o)
            }
        }
    }

    // ------------------------------------------------------------ adding and sending

    /** Keeps only tracked clients and new messages, puts them in the queue, and tries to send. */
    fun add(items: List<CaptureItem>) {
        if (paused || !store.signedIn || items.isEmpty()) return
        // A group is kept only when it is marked as a group in Replify (and a person only when it is not).
        val fresh = items.filter { item ->
            val t = match(item.name) ?: item.phone?.let { match(it) }
            t != null && t.isGroup == item.group
        }
            .filter { synchronized(recent) { recent.add(it.key()) } }
        synchronized(recent) {
            while (recent.size > 1500) recent.remove(recent.first())
        }
        if (fresh.isEmpty()) return
        synchronized(queueLock) {
            val q = readQueue()
            fresh.forEach { q.put(it.toJson()) }
            // Never let the queue grow without limit (keep the newest 3000).
            val trimmed = if (q.length() > 3000) JSONArray().apply { for (i in q.length() - 3000 until q.length()) put(q.get(i)) } else q
            prefs.edit().putString("queue", trimmed.toString()).putLong("last_capture_at", System.currentTimeMillis()).apply()
        }
        sendSoon()
        refreshTracked()
        refreshConfig()
    }

    fun sendSoon() {
        scope.launch { sendNow() }
    }

    /** Sends everything waiting in the queue. Safe to call often. */
    suspend fun sendNow() {
        if (!store.signedIn) return
        sendLock.withLock {
            while (true) {
                val batch = synchronized(queueLock) {
                    val q = readQueue()
                    JSONArray().apply { for (i in 0 until minOf(q.length(), 200)) put(q.get(i)) }
                }
                if (batch.length() == 0) return
                try {
                    api.sendCapture(batch)
                    synchronized(queueLock) {
                        val q = readQueue()
                        val rest = JSONArray().apply { for (i in batch.length() until q.length()) put(q.get(i)) }
                        prefs.edit().putString("queue", rest.toString()).putLong("last_sent_at", System.currentTimeMillis())
                            .remove("last_error").apply()
                    }
                } catch (e: ApiException) {
                    prefs.edit().putString("last_error", e.message).apply()
                    if (e.code == 422) {
                        // A bad item would block the queue forever: drop this batch.
                        synchronized(queueLock) {
                            val q = readQueue()
                            val rest = JSONArray().apply { for (i in batch.length() until q.length()) put(q.get(i)) }
                            prefs.edit().putString("queue", rest.toString()).apply()
                        }
                    } else {
                        return
                    }
                } catch (e: Exception) {
                    prefs.edit().putString("last_error", e.message ?: "Send failed").apply()
                    return
                }
            }
        }
    }

    private fun readQueue(): JSONArray = runCatching { JSONArray(prefs.getString("queue", "[]")) }.getOrDefault(JSONArray())

    // ------------------------------------------------------------ problems (e.g. WhatsApp changed its screen)

    fun reportProblem(kind: String, detail: String) {
        val key = "problem_at_$kind"
        if (System.currentTimeMillis() - prefs.getLong(key, 0) < 6 * 3600_000L) return   // at most every 6 hours
        prefs.edit().putLong(key, System.currentTimeMillis()).apply()
        scope.launch {
            runCatching { api.reportProblem(kind, detail, BuildConfig.VERSION_NAME, "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE}") }
        }
    }
}

package com.adveriumlab.replify.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.time.OffsetDateTime

/* Small helpers: org.json returns "null" text for JSON null, so read optional values carefully. */
fun JSONObject.str(key: String): String? = if (!has(key) || isNull(key)) null else optString(key)
fun JSONObject.time(key: String): OffsetDateTime? = str(key)?.let { runCatching { OffsetDateTime.parse(it) }.getOrNull() }
fun JSONObject.arr(key: String): JSONArray = if (!has(key) || isNull(key)) JSONArray() else optJSONArray(key) ?: JSONArray()
fun <T> JSONArray.mapObjects(f: (JSONObject) -> T): List<T> = (0 until length()).map { f(getJSONObject(it)) }
fun JSONArray.strings(): List<String> = (0 until length()).map { optString(it) }

val CHANNELS = listOf("WhatsApp", "Email", "ClickUp", "Facebook", "Instagram", "LinkedIn", "Fiverr", "Upwork", "SMS", "Phone", "Other")

/** The platforms of this account: the built-in ones plus the ones added in Settings → Platforms. */
object PlatformList {
    var names by androidx.compose.runtime.mutableStateOf(CHANNELS)
}

/** One platform tab above a client's chat. */
data class ChannelCount(val channel: String, val messages: Int, val waiting: Boolean) {
    companion object {
        fun from(o: JSONObject) = ChannelCount(o.optString("channel"), o.optInt("messages"), o.optBoolean("waiting"))
    }
}

data class Platform(val name: String, val builtIn: Boolean)

data class ChannelAddress(val channel: String, val address: String) {
    fun toJson(): JSONObject = JSONObject().put("channel", channel).put("address", address)

    companion object {
        fun from(o: JSONObject) = ChannelAddress(o.optString("channel"), o.optString("address"))
    }
}

data class Contact(
    val id: String,
    val name: String,
    val business: String?,
    val tag: String,
    val notes: String?,
    val track: Boolean,
    val isGroup: Boolean = false,
    val defaultMoodId: String?,
    val replyLanguage: String?,
    val channels: List<ChannelAddress>,
    val lastMessageAt: OffsetDateTime?,
    val lastIncomingAt: OffsetDateTime?,
    val lastPreview: String?,
    val needsReply: Boolean,
) {
    fun address(channel: String): String? = channels.firstOrNull { it.channel == channel }?.address

    companion object {
        fun from(o: JSONObject) = Contact(
            id = o.getString("id"),
            name = o.optString("name"),
            business = o.str("business"),
            tag = o.optString("tag", "client"),
            notes = o.str("notes"),
            track = o.optBoolean("track", true),
            isGroup = o.optBoolean("is_group", false),
            defaultMoodId = o.str("default_mood_id"),
            replyLanguage = o.str("reply_language"),
            channels = o.arr("channels").mapObjects { ChannelAddress.from(it) },
            lastMessageAt = o.time("last_message_at"),
            lastIncomingAt = o.time("last_incoming_at"),
            lastPreview = o.str("last_preview"),
            needsReply = o.optBoolean("needs_reply", false),
        )
    }
}

data class Message(
    val id: String,
    val direction: String,
    val text: String,
    val sentAt: OffsetDateTime?,
    val channel: String,
    val source: String,
    val incomplete: Boolean,
    val media: List<MediaRef> = emptyList(),
    val senderName: String? = null,
    val subject: String? = null,
) {
    val fromMe: Boolean get() = direction == "out"

    companion object {
        fun from(o: JSONObject) = Message(
            id = o.getString("id"),
            direction = o.optString("direction"),
            text = o.optString("text"),
            sentAt = o.time("sent_at"),
            channel = o.optString("channel", "WhatsApp"),
            source = o.optString("source", "manual"),
            incomplete = o.optBoolean("incomplete", false),
            media = o.arr("media").mapObjects { MediaRef(it.getString("id"), it.optString("kind"), it.optString("filename")) },
            senderName = o.str("sender_name"),
            subject = o.str("subject"),
        )
    }
}

/** A message to save. */
data class NewMessage(
    val direction: String,
    val text: String,
    val sentAt: OffsetDateTime?,
    val channel: String,
    val source: String,
    val senderName: String? = null,
    val subject: String? = null,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("sender_name", senderName ?: JSONObject.NULL)
        .put("subject", subject ?: JSONObject.NULL)
        .put("direction", direction)
        .put("text", text)
        .put("channel", channel)
        .put("source", source)
        .apply { if (sentAt != null) put("sent_at", sentAt.toString()) }
}

data class SaveResult(val saved: Int, val skipped: Int)

data class ParsedMessage(val sender: String, val text: String, val sentAt: OffsetDateTime?, val media: Boolean)

data class ParseResult(val method: String, val senders: List<String>, val messages: List<ParsedMessage>) {
    companion object {
        fun from(o: JSONObject) = ParseResult(
            method = o.optString("method"),
            senders = o.arr("senders").strings(),
            messages = o.arr("messages").mapObjects {
                ParsedMessage(it.optString("sender"), it.optString("text"), it.time("sent_at"), it.optBoolean("media", false))
            },
        )
    }
}

data class Today(val needsReply: List<Contact>, val contacts: Int, val messagesToday: Int) {
    companion object {
        fun from(o: JSONObject) = Today(
            needsReply = o.arr("needs_reply").mapObjects { Contact.from(it) },
            contacts = o.optInt("contacts"),
            messagesToday = o.optInt("messages_today"),
        )
    }
}

data class Explanation(
    val meaning: String,
    val requests: List<String>,
    val urgency: String,
    val senderMood: String,
    val senderLanguage: String,
    val simple: Boolean,
    val needsDecision: Boolean,
    val questionForUser: String,
    val quickAnswers: List<String>,
) {
    companion object {
        fun from(o: JSONObject) = Explanation(
            meaning = o.optString("meaning"),
            requests = o.arr("requests").strings(),
            urgency = o.optString("urgency", "normal"),
            senderMood = o.optString("sender_mood"),
            senderLanguage = o.optString("sender_language"),
            simple = o.optBoolean("simple"),
            needsDecision = o.optBoolean("needs_decision"),
            questionForUser = o.optString("question_for_user"),
            quickAnswers = o.arr("quick_answers").strings(),
        )
    }
}

data class Reply(val label: String, val text: String)

data class AiSession(
    val id: String,
    val status: String,
    val contactName: String?,
    val channel: String?,
    val messageText: String,
    val explanation: Explanation?,
    val userAnswer: String?,
    val moodId: String?,
    val replies: List<Reply>,
    val error: String?,
) {
    companion object {
        fun from(o: JSONObject) = AiSession(
            id = o.getString("id"),
            status = o.optString("status"),
            contactName = o.str("contact_name"),
            channel = o.str("channel"),
            messageText = o.optString("message_text"),
            explanation = o.optJSONObject("explanation")?.let { Explanation.from(it) },
            userAnswer = o.str("user_answer"),
            moodId = o.str("mood_id"),
            replies = o.arr("replies").mapObjects { Reply(it.optString("label"), it.optString("text")) },
            error = o.str("error"),
        )
    }
}

data class Mood(val id: String, val name: String) {
    companion object {
        fun from(o: JSONObject) = Mood(o.getString("id"), o.optString("name"))
    }
}

data class AiSettings(
    val askMode: String,
    val explainLanguage: String,
    val replyLanguage: String,
    val defaultMoodId: String?,
    val aboutMe: String?,
    val autoAnalyze: Boolean = false,
    val timezone: String = "Asia/Dhaka",
) {
    companion object {
        fun from(o: JSONObject) = AiSettings(
            askMode = o.optString("ask_mode", "smart"),
            explainLanguage = o.optString("explain_language", "Bengali"),
            replyLanguage = o.optString("reply_language", "Match sender"),
            defaultMoodId = o.str("default_mood_id"),
            aboutMe = o.str("about_me"),
            autoAnalyze = o.optBoolean("auto_analyze", false),
            timezone = o.optString("timezone", "Asia/Dhaka"),
        )
    }
}

data class AiKey(
    val id: String,
    val provider: String,
    val label: String,
    val last4: String?,
    val model: String?,
    val baseUrl: String?,
    val active: Boolean = true,
) {
    companion object {
        fun from(o: JSONObject) = AiKey(
            id = o.getString("id"),
            provider = o.optString("provider"),
            label = o.optString("label"),
            last4 = o.str("key_last4"),
            model = o.str("default_model"),
            baseUrl = o.str("base_url"),
            active = o.optBoolean("is_active", true),
        )
    }
}

/** What the server found out about a pasted key: the company, its models and a good default. */
data class DetectedKey(val provider: String, val name: String, val baseUrl: String, val models: List<String>, val defaultModel: String?) {
    companion object {
        fun from(o: JSONObject) = DetectedKey(
            provider = o.optString("provider"),
            name = o.optString("name"),
            baseUrl = o.optString("base_url"),
            models = o.optJSONArray("models")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(),
            defaultModel = o.str("default_model"),
        )
    }
}

data class ProviderInfo(val id: String, val name: String, val needsBaseUrl: Boolean, val needsKey: Boolean)

/** Company names for showing a saved key. The full list for "Set it up manually" comes from the server. */
val PROVIDERS = linkedMapOf(
    "anthropic" to "Anthropic (Claude)",
    "openai" to "OpenAI (ChatGPT)",
    "gemini" to "Google Gemini",
    "openrouter" to "OpenRouter",
    "groq" to "Groq",
    "xai" to "xAI (Grok)",
    "deepseek" to "DeepSeek",
    "mistral" to "Mistral",
    "perplexity" to "Perplexity",
    "together" to "Together AI",
    "fireworks" to "Fireworks",
    "cerebras" to "Cerebras",
    "nvidia" to "NVIDIA",
    "huggingface" to "Hugging Face",
    "moonshot" to "Moonshot (Kimi)",
    "qwen" to "Alibaba Qwen",
    "cohere" to "Cohere",
    "ollama" to "Ollama (own server)",
    "custom" to "Other (OpenAI-compatible)",
)

// ------------------------------------------------------------ analysis (step 6)

val TASK_KINDS = linkedMapOf("promise" to "I promised", "request" to "They asked", "todo" to "To do")

data class TaskItem(
    val id: String,
    val contactId: String?,
    val contactName: String?,
    val kind: String,
    val title: String,
    val dueAt: OffsetDateTime?,
    val status: String,
    val source: String,
) {
    val done: Boolean get() = status == "done"

    companion object {
        fun from(o: JSONObject) = TaskItem(
            id = o.getString("id"),
            contactId = o.str("contact_id"),
            contactName = o.str("contact_name"),
            kind = o.optString("kind", "todo"),
            title = o.optString("title"),
            dueAt = o.time("due_at"),
            status = o.optString("status", "open"),
            source = o.optString("source", "manual"),
        )
    }
}

data class TopicInfo(val id: String, val name: String, val count: Int)

data class Analysis(
    val id: String,
    val days: Int,
    val messageCount: Int,
    val summary: String,
    val moodTrend: String?,
    val missed: List<String>,
    val topics: List<TopicInfo>,
    val newTasks: Int,
    val doneTasks: Int,
    val createdAt: OffsetDateTime?,
) {
    companion object {
        fun from(o: JSONObject) = Analysis(
            id = o.getString("id"),
            days = o.optInt("days"),
            messageCount = o.optInt("message_count"),
            summary = o.optString("summary"),
            moodTrend = o.str("mood_trend"),
            missed = o.arr("missed").strings(),
            topics = o.arr("topics").mapObjects { TopicInfo(it.optString("id"), it.optString("name"), it.optInt("count")) },
            newTasks = o.optInt("new_tasks"),
            doneTasks = o.optInt("done_tasks"),
            createdAt = o.time("created_at"),
        )
    }
}

data class ReportFormat(val id: String, val name: String, val instructions: String, val builtin: Boolean) {
    companion object {
        fun from(o: JSONObject) = ReportFormat(o.getString("id"), o.optString("name"), o.optString("instructions"), o.optBoolean("builtin"))
    }
}

data class ReportItem(val id: String, val title: String, val days: Int, val content: String, val automatic: Boolean, val createdAt: OffsetDateTime?) {
    companion object {
        fun from(o: JSONObject) = ReportItem(o.getString("id"), o.optString("title"), o.optInt("days"), o.optString("content"),
            o.optBoolean("automatic"), o.time("created_at"))
    }
}

data class Schedule(val enabled: Boolean, val hour: Int, val days: Int, val formatId: String?) {
    companion object {
        fun from(o: JSONObject) = Schedule(o.optBoolean("enabled"), o.optInt("hour", 9), o.optInt("days", 1), o.str("format_id"))
    }
}

data class ChatTurn(val fromMe: Boolean, val text: String)

data class AssistantChat(val id: String, val title: String, val turns: List<ChatTurn>) {
    companion object {
        fun from(o: JSONObject) = AssistantChat(
            id = o.getString("id"),
            title = o.optString("title"),
            turns = o.arr("turns").mapObjects { ChatTurn(it.optString("role") == "user", it.optString("text")) },
        )
    }
}

data class FoundMessage(val id: String, val contactId: String, val contactName: String, val fromMe: Boolean, val text: String, val sentAt: OffsetDateTime?) {
    companion object {
        fun from(o: JSONObject) = FoundMessage(o.getString("id"), o.getString("contact_id"), o.optString("contact_name"),
            o.optString("direction") == "out", o.optString("text"), o.time("sent_at"))
    }
}


// ------------------------------------------------------------ media (step 7)

data class MediaRef(val id: String, val kind: String, val filename: String)

val MEDIA_KINDS = linkedMapOf("image" to "Photos", "audio" to "Voice", "video" to "Video", "document" to "Documents")

data class MediaItem(
    val id: String,
    val contactId: String,
    val contactName: String?,
    val messageId: String?,
    val kind: String,
    val filename: String,
    val mime: String,
    val size: Long,
    val caption: String?,
    val aiStatus: String,
    val aiText: String?,
    val aiError: String?,
    val createdAt: OffsetDateTime?,
    val duplicate: Boolean,
) {
    companion object {
        fun from(o: JSONObject) = MediaItem(
            id = o.getString("id"),
            contactId = o.getString("contact_id"),
            contactName = o.str("contact_name"),
            messageId = o.str("message_id"),
            kind = o.optString("kind"),
            filename = o.optString("filename"),
            mime = o.optString("mime"),
            size = o.optLong("size"),
            caption = o.str("caption"),
            aiStatus = o.optString("ai_status", "none"),
            aiText = o.str("ai_text"),
            aiError = o.str("ai_error"),
            createdAt = o.time("created_at"),
            duplicate = o.optBoolean("duplicate", false),
        )
    }
}

fun sizeText(bytes: Long): String = when {
    bytes >= 1024L * 1024 -> String.format(java.util.Locale.US, "%.1f MB", bytes / 1048576.0)
    bytes >= 1024 -> "${bytes / 1024} KB"
    else -> "$bytes B"
}


// ------------------------------------------------------------ API keys and webhooks (step 8)

data class ApiKeyItem(
    val id: String,
    val name: String,
    val prefix: String,
    val scopes: List<String>,
    val expiresAt: OffsetDateTime?,
    val lastUsedAt: OffsetDateTime?,
    val useCount: Long,
    val key: String?,
    val canReveal: Boolean = false,
) {
    companion object {
        fun from(o: JSONObject) = ApiKeyItem(
            id = o.getString("id"), name = o.optString("name"), prefix = o.optString("prefix"),
            scopes = o.arr("scopes").strings(), expiresAt = o.time("expires_at"), lastUsedAt = o.time("last_used_at"),
            useCount = o.optLong("use_count"), key = o.str("key"), canReveal = o.optBoolean("can_reveal"),
        )
    }
}

data class WebhookItem(
    val id: String,
    val name: String,
    val url: String,
    val events: List<String>,
    val active: Boolean,
    val failCount: Int,
    val lastStatus: Int?,
    val lastError: String?,
    val lastSentAt: OffsetDateTime?,
    val secret: String?,
) {
    companion object {
        fun from(o: JSONObject) = WebhookItem(
            id = o.getString("id"), name = o.optString("name"), url = o.optString("url"), events = o.arr("events").strings(),
            active = o.optBoolean("is_active", true), failCount = o.optInt("fail_count"),
            lastStatus = if (o.isNull("last_status")) null else o.optInt("last_status"),
            lastError = o.str("last_error"), lastSentAt = o.time("last_sent_at"), secret = o.str("secret"),
        )
    }
}

data class Delivery(val event: String, val status: String, val attempts: Int, val code: Int?, val error: String?, val createdAt: OffsetDateTime?) {
    companion object {
        fun from(o: JSONObject) = Delivery(o.optString("event"), o.optString("status"), o.optInt("attempts"),
            if (o.isNull("response_status")) null else o.optInt("response_status"), o.str("error"), o.time("created_at"))
    }
}

/** Names of permissions and events, as the server describes them. */
data class IntegrationOptions(val scopes: Map<String, String>, val events: Map<String, String>) {
    companion object {
        private fun JSONObject.toMap(): Map<String, String> = keys().asSequence().associateWith { optString(it) }
        fun from(o: JSONObject) = IntegrationOptions(o.getJSONObject("scopes").toMap(), o.getJSONObject("events").toMap())
    }
}

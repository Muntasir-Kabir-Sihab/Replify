package com.adveriumlab.replify.capture

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import com.adveriumlab.replify.Replify

/**
 * Reads WhatsApp notifications. Only reads; never replies, never dismisses, never touches other apps' notifications.
 * Only messages from clients marked "Capture" are kept (filtered in Capture.add).
 */
class WhatsAppNotificationService : NotificationListenerService() {

    override fun onCreate() {
        super.onCreate()
        Replify.init(this)
    }

    override fun onListenerConnected() {
        Replify.capture.refreshTracked(force = true)
        Replify.capture.refreshConfig()
        Replify.capture.sendSoon()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val cap = Replify.capture
        if (cap.paused || !cap.readNotifications) return
        if (sbn.packageName !in cap.config().packages) return
        try {
            val items = read(sbn.notification)
            if (items.isNotEmpty()) {
                cap.markNotificationSeen()
                cap.add(items)
            }
        } catch (e: Exception) {
            cap.reportProblem("notification_read_failed", e.toString().take(300))
        }
    }

    private fun read(n: Notification): List<CaptureItem> {
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return emptyList()
        val extras = n.extras
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)
        val isGroup = style?.isGroupConversation ?: extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false)
        if (isGroup) return readGroup(n, style)
        val title = (style?.conversationTitle ?: extras.getCharSequence(Notification.EXTRA_TITLE))?.toString()?.trim()
        if (title.isNullOrEmpty() || title.equals("WhatsApp", true) || title.equals("WhatsApp Business", true)) return emptyList()

        val out = mutableListOf<CaptureItem>()
        if (style != null && style.messages.isNotEmpty()) {
            for (m in style.messages) {
                val text = m.text?.toString()?.trim() ?: continue
                if (skip(text)) continue
                // In a chat notification, a message with no person is one you sent (for example, replied from the notification).
                val fromMe = m.person == null
                val chat = if (fromMe) title else (m.person?.name?.toString()?.trim()?.ifEmpty { null } ?: title)
                out.add(CaptureItem(
                    name = chat,
                    phone = null,
                    direction = if (fromMe) "out" else "in",
                    text = text,
                    sentAtMillis = if (m.timestamp > 0) m.timestamp else System.currentTimeMillis(),
                    source = "notification",
                    incomplete = cutOff(text),
                ))
            }
        } else {
            val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim() ?: return emptyList()
            if (skip(text) || Regex("^\\d+ new messages?").containsMatchIn(text)) return emptyList()
            out.add(CaptureItem(title, null, "in", text, if (n.`when` > 0) n.`when` else System.currentTimeMillis(), "notification", cutOff(text)))
        }
        return out
    }

    /** A WhatsApp group: the title is the group's name, each message has its writer. */
    private fun readGroup(n: Notification, style: NotificationCompat.MessagingStyle?): List<CaptureItem> {
        val extras = n.extras
        val rawTitle = (style?.conversationTitle ?: extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)
            ?: extras.getCharSequence(Notification.EXTRA_TITLE))?.toString()?.trim() ?: return emptyList()
        // "Ad Team (3 messages)" → "Ad Team"; an old-style title "Ad Team: Karim" → group "Ad Team", writer "Karim".
        var group = rawTitle.replace(Regex("\\s*\\(\\d+\\s+\\S+\\)\\s*$"), "").trim()
        var titleSender: String? = null
        if (style == null && group.contains(": ")) {
            titleSender = group.substringAfterLast(": ").trim()
            group = group.substringBeforeLast(": ").trim()
        }
        if (group.isEmpty() || group.equals("WhatsApp", true)) return emptyList()
        val out = mutableListOf<CaptureItem>()
        if (style != null && style.messages.isNotEmpty()) {
            for (m in style.messages) {
                val text = m.text?.toString()?.trim() ?: continue
                if (skip(text)) continue
                val fromMe = m.person == null
                out.add(CaptureItem(
                    name = group, phone = null, direction = if (fromMe) "out" else "in", text = text,
                    sentAtMillis = if (m.timestamp > 0) m.timestamp else System.currentTimeMillis(), source = "notification",
                    incomplete = cutOff(text), sender = if (fromMe) null else m.person?.name?.toString()?.trim(), group = true,
                ))
            }
        } else {
            val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim() ?: return emptyList()
            if (skip(text) || Regex("^\\d+ new messages?").containsMatchIn(text)) return emptyList()
            out.add(CaptureItem(group, null, "in", text, if (n.`when` > 0) n.`when` else System.currentTimeMillis(), "notification",
                cutOff(text), sender = titleSender, group = true))
        }
        return out
    }

    private fun cutOff(text: String) = text.endsWith("…") || text.endsWith("...")

    private fun skip(text: String): Boolean {
        val t = text.trim()
        if (t.isEmpty()) return true
        if (Regex("^Reacted\\b.*\\bto\\b", RegexOption.IGNORE_CASE).containsMatchIn(t)) return true   // reactions are not messages
        if (t.equals("This message was deleted", true) || t.equals("You deleted this message", true)) return true
        if (t.startsWith("Checking for new messages", true)) return true
        return false
    }
}

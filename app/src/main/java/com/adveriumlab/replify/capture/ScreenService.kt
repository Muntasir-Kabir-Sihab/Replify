package com.adveriumlab.replify.capture

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.adveriumlab.replify.Replify
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Reads the WhatsApp chat that is open on the screen (only when you open it) and shows the floating Replify icon.
 * It only reads WhatsApp. For other apps it looks only at which app is in front (to show the paste-only icon).
 * It never types, taps or sends anything anywhere.
 */
class ScreenService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var scanQueued = false
    private var icon: FloatingIcon? = null
    private var emptyChats = 0
    private var lastTitle: String? = null

    /** Home screen apps: the icon is not shown on the home screen. */
    private val launchers: Set<String> by lazy {
        val home = android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME)
        runCatching { packageManager.queryIntentActivities(home, 0).map { it.activityInfo.packageName }.toSet() }.getOrDefault(emptySet())
    }

    /** Not in a tracked chat: show the paste-only icon when that is switched on, otherwise nothing. */
    private fun genericOrHide(pkg: String) {
        val cap = Replify.capture
        if (cap.iconEverywhere && cap.showIcon && !cap.paused) icon?.showGeneric(pkg) else icon?.hide()
    }

    override fun onServiceConnected() {
        Replify.init(this)
        icon = FloatingIcon(this)
        Replify.capture.refreshTracked(force = true)
        Replify.capture.refreshConfig()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        val cfg = Replify.capture.config()
        if (pkg !in cfg.packages) {
            // Another app came to the front. Only its package name is looked at; its content is never read.
            if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && pkg != packageName && !isSystemUi(pkg)) {
                val cap = Replify.capture
                if (cap.iconEverywhere && cap.showIcon && !cap.paused && pkg !in launchers) icon?.showGeneric(pkg) else icon?.hide()
                lastTitle = null
            }
            return
        }
        if (!scanQueued) {
            scanQueued = true
            handler.postDelayed({ scanQueued = false; scan() }, 900)
        }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        icon?.hide()
        super.onDestroy()
    }

    /** The notification shade and keyboards come on top of WhatsApp; they should not hide the icon. */
    private fun isSystemUi(pkg: String) =
        pkg == "com.android.systemui" || pkg.contains("inputmethod", ignoreCase = true) || pkg.contains("keyboard", ignoreCase = true)

    private fun ids(pkg: String, names: List<String>) = names.map { if (it.contains(":id/")) it else "$pkg:id/$it" }

    private fun scan() {
        val cap = Replify.capture
        val root = rootInActiveWindow ?: return
        val pkg = root.packageName?.toString() ?: return
        val cfg = cap.config()
        if (pkg !in cfg.packages) { icon?.hide(); return }

        val title = ids(pkg, cfg.titleIds).firstNotNullOfOrNull { id ->
            root.findAccessibilityNodeInfosByViewId(id).firstOrNull()?.text?.toString()?.trim()?.ifEmpty { null }
        }
        if (title == null) {        // not inside a chat (chat list, status, calls …)
            genericOrHide(pkg)
            lastTitle = null
            return
        }

        val tracked = cap.match(title)
        if (tracked != null && cap.showIcon && !cap.paused) icon?.showForChat(title, tracked.id, pkg) else genericOrHide(pkg)
        if (tracked == null || cap.paused || !cap.screenCapture) {
            lastTitle = title
            return
        }

        val items = readMessages(root, pkg, cfg, title, tracked.isGroup)
        cap.markScreenRead()

        // Self-test: a chat is open but no message bubble was found -> WhatsApp may have changed its screen.
        if (title != lastTitle) {
            emptyChats = if (items.isEmpty() && root.findAccessibilityNodeInfosByViewId(ids(pkg, cfg.messageTextIds).first()).isEmpty()) emptyChats + 1 else 0
            if (emptyChats >= 3) {
                cap.reportProblem("labels_not_found", "Chat '$title' is open but no message text was found with ${cfg.messageTextIds}. WhatsApp may have changed its screen.")
                emptyChats = 0
            }
        }
        lastTitle = title
        cap.add(items)
    }

    private fun readMessages(root: AccessibilityNodeInfo, pkg: String, cfg: CaptureConfig, title: String, group: Boolean): List<CaptureItem> {
        val out = mutableListOf<CaptureItem>()
        val senderIds = ids(pkg, cfg.senderNameIds)
        var lastSender: String? = null     // in a group, the name is shown only on the first of several messages in a row
        val timeIds = ids(pkg, cfg.timeIds)
        val outIds = ids(pkg, cfg.outgoingIds)
        val now = System.currentTimeMillis()
        val maxAge = cfg.maxScreenAgeHours * 3600_000L
        for (id in ids(pkg, cfg.messageTextIds)) {
            for (node in root.findAccessibilityNodeInfosByViewId(id)) {
                var text = node.text?.toString()?.trim() ?: continue
                if (text.isEmpty() || text == "This message was deleted" || text == "You deleted this message") continue
                var incomplete = false
                for (rm in cfg.readMore) {
                    if (text.endsWith(rm)) {
                        text = text.removeSuffix(rm).trim()
                        incomplete = true
                    }
                }
                // Find the time and the "sent" tick in the same bubble: walk up a few levels.
                var timeText: String? = null
                var outgoing = false
                var sender: String? = null
                var p: AccessibilityNodeInfo? = node.parent
                var level = 0
                while (p != null && level < 4 && timeText == null) {
                    timeText = timeIds.firstNotNullOfOrNull { tid -> p?.findAccessibilityNodeInfosByViewId(tid)?.firstOrNull()?.text?.toString() }
                    if (timeText != null) outgoing = outIds.any { oid -> p?.findAccessibilityNodeInfosByViewId(oid)?.isNotEmpty() == true }
                    if (group && sender == null) sender = senderIds.firstNotNullOfOrNull { sid ->
                        p?.findAccessibilityNodeInfosByViewId(sid)?.firstOrNull()?.text?.toString()?.trim()?.ifEmpty { null } }
                    p = p.parent
                    level++
                }
                val at = timeToday(timeText ?: continue, now) ?: continue
                if (now - at > maxAge) continue
                if (group && !outgoing) {
                    if (sender != null) lastSender = sender else sender = lastSender
                }
                out.add(CaptureItem(title, null, if (outgoing) "out" else "in", text, at, "screen", incomplete,
                    sender = if (group && !outgoing) sender else null, group = group))
            }
        }
        return out
    }

    /** "9:40 PM" or "21:40" on today's date; a time later than now means yesterday. */
    private fun timeToday(s: String, now: Long): Long? {
        val m = Regex("(\\d{1,2})[:.](\\d{2})\\s*([AaPp])?\\.?\\s*[Mm]?").find(s) ?: return null
        var h = m.groupValues[1].toInt()
        val min = m.groupValues[2].toInt()
        val ap = m.groupValues[3].lowercase()
        if (ap == "p" && h < 12) h += 12
        if (ap == "a" && h == 12) h = 0
        if (h > 23 || min > 59) return null
        val zone = ZoneId.systemDefault()
        var at = LocalDate.now(zone).atTime(LocalTime.of(h, min)).atZone(zone).toInstant().toEpochMilli()
        if (at > now + 60_000) at -= 24 * 3600_000L
        return at
    }
}

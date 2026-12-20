package com.adveriumlab.replify.capture

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.adveriumlab.replify.MainActivity
import kotlin.math.abs

/**
 * The round Replify button.
 * - Over a tracked client's WhatsApp chat, its menu offers "AI reply" and "Paste a copied message".
 * - In other apps (when switched on) it offers "Paste a copied message" only. Other apps are never read.
 * Tap: open the menu. Drag: move it. Drag to the bottom of the screen: hide it for this chat or app.
 */
class FloatingIcon(private val service: AccessibilityService) {

    private val wm = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val prefs = service.getSharedPreferences("replify_capture", Context.MODE_PRIVATE)
    private var view: View? = null
    private var params: WindowManager.LayoutParams? = null
    private var menu: View? = null

    private var contactId: String? = null      // set only over a tracked client's WhatsApp chat
    private var title: String? = null
    private var pkg: String? = null
    private var hiddenFor: String? = null      // chat title or app package hidden by dragging down

    private fun dp(v: Int) = (v * service.resources.displayMetrics.density).toInt()

    /** Over a tracked client's WhatsApp chat. */
    fun showForChat(title: String, contactId: String, pkg: String) {
        if (hiddenFor == title) return
        if (hiddenFor != null) hiddenFor = null
        this.title = title
        this.contactId = contactId
        this.pkg = pkg
        if (view == null) add()
    }

    /** In any other app (or a WhatsApp screen that is not a tracked chat). */
    fun showGeneric(pkg: String) {
        if (hiddenFor == pkg) return
        hiddenFor = null
        this.title = null
        this.contactId = null
        this.pkg = pkg
        closeMenu()
        if (view == null) add()
    }

    fun hide() {
        closeMenu()
        view?.let { runCatching { wm.removeView(it) } }
        view = null
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun add() {
        val size = dp(52)
        val v = TextView(service).apply {
            text = "R"
            setTextColor(Color.WHITE)
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            contentDescription = "Replify menu"
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#0066CC"))
                setStroke(dp(2), Color.WHITE)
            }
            elevation = dp(6).toFloat()
        }
        val metrics = service.resources.displayMetrics
        val lp = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = prefs.getInt("icon_x", metrics.widthPixels - size - dp(8))
            y = prefs.getInt("icon_y", metrics.heightPixels / 3)
        }

        val slop = ViewConfiguration.get(service).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var moved = false
        v.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY; startX = lp.x; startY = lp.y; moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX
                    val dy = e.rawY - downY
                    if (abs(dx) > slop || abs(dy) > slop) {
                        if (!moved) closeMenu()
                        moved = true
                    }
                    if (moved) {
                        lp.x = startX + dx.toInt()
                        lp.y = startY + dy.toInt()
                        runCatching { wm.updateViewLayout(v, lp) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        if (menu != null) closeMenu() else showMenu()
                    } else if (e.rawY > metrics.heightPixels - dp(120)) {
                        // Dropped at the bottom: hide for this chat (or this app).
                        hiddenFor = title ?: pkg
                        hide()
                    } else {
                        prefs.edit().putInt("icon_x", lp.x).putInt("icon_y", lp.y).apply()
                    }
                    true
                }
                else -> false
            }
        }
        runCatching {
            wm.addView(v, lp)
            view = v
            params = lp
        }
    }

    // ------------------------------------------------------------ the menu

    private fun item(label: String, sub: String?, onClick: () -> Unit): View = LinearLayout(service).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(12), dp(16), dp(12))
        addView(TextView(service).apply {
            text = label
            textSize = 16f
            setTextColor(Color.parseColor("#1C1C1E"))
            typeface = Typeface.DEFAULT_BOLD
        })
        if (sub != null) addView(TextView(service).apply {
            text = sub
            textSize = 13f
            setTextColor(Color.parseColor("#6E6E73"))
        })
        isClickable = true
        setOnClickListener { closeMenu(); onClick() }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showMenu() {
        val iconLp = params ?: return
        val metrics = service.resources.displayMetrics
        val box = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(Color.WHITE)
                setStroke(dp(1), Color.parseColor("#E5E5EA"))
            }
            elevation = dp(10).toFloat()
            val id = contactId
            if (id != null) {
                addView(item("AI reply", "for ${title ?: "this client"}") { launch(MainActivity.ACTION_OPEN_AI, id) })
            }
            addView(item("Paste a copied message", "Copy it first, then tap here") { launch(MainActivity.ACTION_QUICK_PASTE, id) })
            addView(item("Open Replify", null) { launch(Intent.ACTION_MAIN, null) })
            // Tapping outside closes the menu.
            setOnTouchListener { _, e -> if (e.actionMasked == MotionEvent.ACTION_OUTSIDE) { closeMenu(); true } else false }
        }
        val width = dp(250)
        val lp = WindowManager.LayoutParams(
            width, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            // Beside the icon, on the side with more room.
            x = if (iconLp.x > metrics.widthPixels / 2) (iconLp.x - width - dp(8)).coerceAtLeast(dp(8)) else iconLp.x + dp(60)
            y = iconLp.y.coerceIn(dp(24), (metrics.heightPixels - dp(260)).coerceAtLeast(dp(24)))
        }
        runCatching {
            wm.addView(box, lp)
            menu = box
        }
    }

    private fun closeMenu() {
        menu?.let { runCatching { wm.removeView(it) } }
        menu = null
    }

    private fun launch(action: String, contact: String?) {
        val intent = Intent(service, MainActivity::class.java).apply {
            this.action = action
            if (contact != null) putExtra(MainActivity.EXTRA_CONTACT_ID, contact)
            putExtra(MainActivity.EXTRA_CHANNEL, channelFor(pkg))
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        runCatching { service.startActivity(intent) }
    }

    companion object {
        /** A first guess of the channel from the app the message was copied in (it can be changed). */
        fun channelFor(pkg: String?): String = when {
            pkg == null -> "Other"
            pkg.startsWith("com.whatsapp") -> "WhatsApp"
            pkg == "com.facebook.orca" || pkg == "com.facebook.katana" || pkg == "com.facebook.mlite" -> "Facebook"
            pkg.startsWith("com.instagram") -> "Instagram"
            pkg.startsWith("com.linkedin") -> "LinkedIn"
            pkg.contains("upwork") -> "Upwork"
            pkg.contains("fiverr") -> "Fiverr"
            pkg.contains("clickup") -> "ClickUp"
            pkg == "com.google.android.gm" || pkg.contains("outlook") || pkg.contains("mail") -> "Email"
            pkg.contains("messaging") || pkg.contains("mms") || pkg.contains(".sms") -> "SMS"
            pkg.contains("dialer") || pkg.contains("contacts") -> "Phone"
            else -> "Other"
        }
    }
}

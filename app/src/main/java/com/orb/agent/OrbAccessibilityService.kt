package com.orb.agent

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

class UiNode(
    val id: Int,
    val role: String,
    val label: String,
    val bounds: Rect,
    val node: AccessibilityNodeInfo,
    val clickable: Boolean,
    val editable: Boolean,
    val scrollable: Boolean
)

class Snapshot(
    val pkg: String,
    val text: String,
    val nodes: Map<Int, UiNode>,
    val w: Int,
    val h: Int
)

class OrbAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: OrbAccessibilityService? = null
    }

    private lateinit var store: Store
    private lateinit var wm: WindowManager
    private lateinit var speaker: Speaker
    private lateinit var recorder: Recorder
    private lateinit var mindMap: MindMapEngine
    private var agent: Agent? = null
    private val main = Handler(Looper.getMainLooper())

    private var ball: BallView? = null
    private var ballLp: WindowManager.LayoutParams? = null
    private var scan: ScanView? = null
    private var panel: PanelView? = null
    private var panelLp: WindowManager.LayoutParams? = null

    private val blockedPkgs = listOf(
        "bank", "bhim", "paytm", "phonepe", "wallet", "authenticator",
        "keepass", "bitwarden", "lastpass", "1password", "passwordmanager"
    )

    // ---------------------------------------------------------------- lifecycle

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        try {
            store = Store(this)
            wm = getSystemService(WINDOW_SERVICE) as WindowManager
            speaker = Speaker(this)
            recorder = Recorder(this)
            mindMap = MindMapEngine(this)
            agent = Agent(this, store, recorder, speaker)
            refreshBall()
        } catch (e: Exception) {
            // never crash: a crash makes Android switch the service off
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        cleanup()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        cleanup()
        super.onDestroy()
    }

    private fun cleanup() {
        instance = null
        try {
            agent?.cancel()
            removeAllOverlays()
            speaker.shutdown()
        } catch (e: Exception) {
        }
    }

    // ---------------------------------------------------------------- overlays

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    fun refreshBall() {
        main.post {
            try {
                if (store.ball) showBall() else hideBall()
            } catch (e: Exception) {
            }
        }
    }

    private fun showBall() {
        if (ball != null) return
        val v = BallView(this)
        val lp = WindowManager.LayoutParams(
            dp(60), dp(60),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = resources.displayMetrics.widthPixels - dp(72)
        lp.y = resources.displayMetrics.heightPixels / 3
        v.onTap = { agent?.onBallTap() }
        v.onDrag = { dx, dy ->
            lp.x = (lp.x + dx).toInt().coerceIn(0, resources.displayMetrics.widthPixels - dp(60))
            lp.y = (lp.y + dy).toInt().coerceIn(0, resources.displayMetrics.heightPixels - dp(60))
            try {
                wm.updateViewLayout(v, lp)
            } catch (e: Exception) {
            }
        }
        wm.addView(v, lp)
        ball = v
        ballLp = lp
    }

    private fun hideBall() {
        ball?.let {
            try {
                wm.removeView(it)
            } catch (e: Exception) {
            }
        }
        ball = null
        ballLp = null
    }

    fun ballState(s: Int) {
        main.post { ball?.state = s }
    }

    fun ballLevel(l: Float) {
        ball?.level = l
    }

    fun showScan() {
        if (scan != null) return
        try {
            val v = ScanView(this)
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            )
            wm.addView(v, lp)
            scan = v
        } catch (e: Exception) {
        }
    }

    fun hideScan() {
        scan?.let {
            try {
                wm.removeView(it)
            } catch (e: Exception) {
            }
        }
        scan = null
    }

    private fun ensurePanel(): PanelView? {
        panel?.let { return it }
        return try {
            val v = PanelView(this)
            val lp = WindowManager.LayoutParams(
                resources.displayMetrics.widthPixels - dp(24),
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            )
            lp.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            lp.y = dp(64)
            v.onStop = { agent?.cancel() }
            wm.addView(v, lp)
            panel = v
            panelLp = lp
            v
        } catch (e: Exception) {
            null
        }
    }

    fun showPanel(text: String) {
        main.post {
            val p = ensurePanel()
            p?.setText(text)
            p?.setAsk(false)
        }
    }

    fun showAsk(q: String, onYes: () -> Unit, onNo: () -> Unit) {
        main.post {
            val p = ensurePanel()
            p?.setText(q)
            p?.onYes = onYes
            p?.onNo = onNo
            p?.setAsk(true)
        }
    }

    fun hideAsk() {
        main.post { panel?.setAsk(false) }
    }

    fun hidePanelLater(ms: Long) {
        main.postDelayed({
            if (agent?.state == 0) removePanel()
        }, ms)
    }

    private fun removePanel() {
        panel?.let {
            try {
                wm.removeView(it)
            } catch (e: Exception) {
            }
        }
        panel = null
        panelLp = null
    }

    private fun removeAllOverlays() {
        hideScan()
        removePanel()
        hideBall()
    }

    private fun setTouchable(on: Boolean) {
        fun upd(v: View?, lp: WindowManager.LayoutParams?) {
            if (v == null || lp == null) return
            lp.flags = if (on) {
                lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            } else {
                lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            }
            try {
                wm.updateViewLayout(v, lp)
            } catch (e: Exception) {
            }
        }
        upd(ball, ballLp)
        upd(panel, panelLp)
    }

    // ---------------------------------------------------------------- device info

    fun scanMindMap(): Int {
        return try {
            mindMap.scan().size
        } catch (e: Exception) {
            0
        }
    }

    fun mindMapSummary(): String {
        return try {
            val apps = mindMap.saved()
            if (apps.isEmpty()) return "No app inventory available."

            apps.groupBy { it.category }
                .toSortedMap()
                .entries
                .joinToString("\n") { entry ->
                    entry.key + ": " + entry.value.joinToString(", ") { it.name }
                }
        } catch (e: Exception) {
            "App inventory unavailable."
        }
    }

    fun installedApps(): List<String> {
        return try {
            val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            packageManager.queryIntentActivities(i, 0)
                .map { it.loadLabel(packageManager).toString() }
                .distinct().sorted().take(160)
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun navMode(): String {
        return try {
            val fsg = Settings.Global.getInt(contentResolver, "force_fsg_nav_bar", 0)
            val mode = Settings.Secure.getInt(contentResolver, "navigation_mode", 0)
            if (fsg == 1 || mode == 2) {
                "full-screen gestures (swipe up from the bottom for home, swipe in from the edge for back)"
            } else if (mode == 1) {
                "2-button navigation"
            } else {
                "3-button navigation (back, home, recents)"
            }
        } catch (e: Exception) {
            "unknown"
        }
    }

    // ---------------------------------------------------------------- reading the screen

    private fun currentPackage(): String =
        try {
            rootInActiveWindow?.packageName?.toString() ?: ""
        } catch (e: Exception) {
            ""
        }

    suspend fun readScreen(): Snapshot {
        var root: AccessibilityNodeInfo? = null
        for (i in 0 until 6) {
            root = try {
                rootInActiveWindow
            } catch (e: Exception) {
                null
            }
            if (root != null) break
            delay(300)
        }
        val dm = resources.displayMetrics
        val w = dm.widthPixels
        val h = dm.heightPixels
        if (root == null) {
            return Snapshot("", "SCREEN: could not be read right now (empty).", emptyMap(), w, h)
        }
        val pkg = root.packageName?.toString() ?: ""
        if (blockedPkgs.any { pkg.lowercase().contains(it) }) {
            return Snapshot(
                pkg,
                "APP: $pkg\nSCREEN HIDDEN: this app looks sensitive (bank, payments or passwords). For privacy you cannot read or control it. Tell the user.",
                emptyMap(), w, h
            )
        }
        val list = ArrayList<UiNode>()
        collect(root, list, 0)
        val sb = StringBuilder()
        sb.append("APP: ").append(pkg).append('\n')
        sb.append("SCREEN: ").append(w).append('x').append(h).append('\n')
        val map = LinkedHashMap<Int, UiNode>()
        for (n in list) {
            map[n.id] = n
            sb.append('[').append(n.id).append("] ").append(n.role)
            if (n.label.isNotEmpty()) sb.append(" \"").append(n.label).append('"')
            val flags = ArrayList<String>()
            if (n.clickable) flags.add("click")
            if (n.editable) flags.add("edit")
            if (n.scrollable) flags.add("scroll")
            if (flags.isNotEmpty()) sb.append(" (").append(flags.joinToString(",")).append(')')
            sb.append(" @").append(n.bounds.centerX()).append(',').append(n.bounds.centerY()).append('\n')
        }
        if (list.isEmpty()) sb.append("(no readable elements)\n")
        return Snapshot(pkg, sb.toString(), map, w, h)
    }

    private fun collect(n: AccessibilityNodeInfo?, out: MutableList<UiNode>, depth: Int) {
        if (n == null || out.size >= 120 || depth > 28) return
        try {
            if (n.isVisibleToUser) {
                var label = if (n.isPassword) {
                    "[password field]"
                } else {
                    (n.text ?: n.contentDescription ?: n.hintText ?: "").toString()
                }
                label = label.replace('\n', ' ').trim()
                if (label.length > 60) label = label.substring(0, 60)
                val interesting = label.isNotEmpty() || n.isClickable || n.isEditable ||
                    n.isScrollable || n.isLongClickable
                if (interesting) {
                    val r = Rect()
                    n.getBoundsInScreen(r)
                    if (r.width() > 0 && r.height() > 0) {
                        val role = (n.className?.toString() ?: "View").substringAfterLast('.')
                        out.add(
                            UiNode(
                                out.size + 1, role, label, r, n,
                                n.isClickable, n.isEditable, n.isScrollable
                            )
                        )
                    }
                }
            }
            for (i in 0 until n.childCount) {
                collect(n.getChild(i), out, depth + 1)
            }
        } catch (e: Exception) {
        }
    }

    // ---------------------------------------------------------------- gestures

    private suspend fun dispatch(g: GestureDescription): Boolean =
        suspendCancellableCoroutine { cont ->
            val started = try {
                dispatchGesture(g, object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(false)
                    }
                }, null)
            } catch (e: Exception) {
                false
            }
            if (!started && cont.isActive) cont.resume(false)
        }

    private suspend fun tapXY(x: Float, y: Float, hold: Long): Boolean {
        val p = Path()
        p.moveTo(x, y)
        val s = GestureDescription.StrokeDescription(p, 0, hold)
        setTouchable(false)
        try {
            return dispatch(GestureDescription.Builder().addStroke(s).build())
        } finally {
            setTouchable(true)
        }
    }

    suspend fun clickNode(n: UiNode): String {
        var cur: AccessibilityNodeInfo? = n.node
        var hops = 0
        while (cur != null && hops < 6) {
            if (cur.isClickable) {
                val ok = try {
                    cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                } catch (e: Exception) {
                    false
                }
                if (ok) return "Clicked [${n.id}] \"${n.label}\"."
            }
            cur = try {
                cur.parent
            } catch (e: Exception) {
                null
            }
            hops++
        }
        val ok = tapXY(n.bounds.centerX().toFloat(), n.bounds.centerY().toFloat(), 70)
        return if (ok) "Tapped [${n.id}] \"${n.label}\" by touch." else "Tap on [${n.id}] failed."
    }

    suspend fun longPressNode(n: UiNode): String {
        val ok = try {
            n.node.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)
        } catch (e: Exception) {
            false
        }
        if (ok) return "Long-pressed [${n.id}] \"${n.label}\"."
        val t = tapXY(n.bounds.centerX().toFloat(), n.bounds.centerY().toFloat(), 900)
        return if (t) "Long-pressed [${n.id}] \"${n.label}\" by touch." else "Long press on [${n.id}] failed."
    }

    suspend fun drag(x1: Float, y1: Float, x2: Float, y2: Float): String {
        setTouchable(false)
        try {
            val p1 = Path()
            p1.moveTo(x1, y1)
            p1.lineTo(x1, y1 + 1f)
            val s1 = GestureDescription.StrokeDescription(p1, 0, 900, true)
            val ok1 = dispatch(GestureDescription.Builder().addStroke(s1).build())
            if (!ok1) return "Drag failed (could not press and hold)."
            val p2 = Path()
            p2.moveTo(x1, y1 + 1f)
            p2.lineTo(x2, y2)
            val s2 = s1.continueStroke(p2, 0, 800, false)
            val ok2 = dispatch(GestureDescription.Builder().addStroke(s2).build())
            return if (ok2) "Dragged from ($x1,$y1) to ($x2,$y2)." else "Drag failed while moving."
        } finally {
            setTouchable(true)
        }
    }

    suspend fun scroll(dir: String, snap: Snapshot): String {
        val scrollable = snap.nodes.values.filter { it.scrollable }
            .maxByOrNull { it.bounds.width() * it.bounds.height() }
        val forward = dir == "down" || dir == "right"
        if (scrollable != null) {
            val ok = try {
                scrollable.node.performAction(
                    if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                    else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
                )
            } catch (e: Exception) {
                false
            }
            if (ok) return "Scrolled $dir."
        }
        val w = snap.w.toFloat()
        val h = snap.h.toFloat()
        val p = Path()
        when (dir) {
            "down" -> { p.moveTo(w / 2, h * 0.72f); p.lineTo(w / 2, h * 0.3f) }
            "up" -> { p.moveTo(w / 2, h * 0.3f); p.lineTo(w / 2, h * 0.72f) }
            "right" -> { p.moveTo(w * 0.8f, h / 2); p.lineTo(w * 0.2f, h / 2) }
            else -> { p.moveTo(w * 0.2f, h / 2); p.lineTo(w * 0.8f, h / 2) }
        }
        setTouchable(false)
        try {
            val ok = dispatch(
                GestureDescription.Builder()
                    .addStroke(GestureDescription.StrokeDescription(p, 0, 350)).build()
            )
            return if (ok) "Swiped to scroll $dir." else "Scroll failed."
        } finally {
            setTouchable(true)
        }
    }

    // ---------------------------------------------------------------- typing / keys / apps

    fun typeText(id: Int, text: String, snap: Snapshot): String {
        var target: AccessibilityNodeInfo? = null
        val byId = snap.nodes[id]
        if (byId != null && byId.editable) target = byId.node
        if (target == null) {
            target = try {
                rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            } catch (e: Exception) {
                null
            }
        }
        if (target == null) {
            target = snap.nodes.values.firstOrNull { it.editable }?.node
        }
        if (target == null) return "No text field found. Click a text field first."
        try {
            target.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        } catch (e: Exception) {
        }
        val args = Bundle()
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        val ok = try {
            target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        } catch (e: Exception) {
            false
        }
        return if (ok) "Typed \"$text\"." else "Typing failed. Click the text field first, then try again."
    }

    fun pressEnter(): String {
        if (Build.VERSION.SDK_INT >= 30) {
            val f = try {
                rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            } catch (e: Exception) {
                null
            }
            if (f != null) {
                val ok = try {
                    f.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
                } catch (e: Exception) {
                    false
                }
                if (ok) return "Pressed Enter."
            }
        }
        return "Enter is not available here. Tap the search or send button on the screen instead."
    }

    fun global(type: String): String {
        val action = when (type) {
            "back" -> GLOBAL_ACTION_BACK
            "home" -> GLOBAL_ACTION_HOME
            "recents" -> GLOBAL_ACTION_RECENTS
            "notifications" -> GLOBAL_ACTION_NOTIFICATIONS
            else -> GLOBAL_ACTION_QUICK_SETTINGS
        }
        val ok = try {
            performGlobalAction(action)
        } catch (e: Exception) {
            false
        }
        return if (ok) "Done: $type." else "Could not do $type."
    }

    suspend fun openApp(name: String): String {
        val entry = try {
            mindMap.findApp(name)
        } catch (e: Exception) {
            null
        } ?: return "App \"$name\" nahi mila. Mind Map mein app available nahi hai."

        val launchIntent = packageManager.getLaunchIntentForPackage(entry.packageName)
            ?: return "Cannot launch \"$name\"."

        launchIntent.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
        )

        try {
            startActivity(launchIntent)
        } catch (e: Exception) {
            return "Launch of \"$name\" was blocked: " + (e.message ?: "")
        }

        delay(1600)
        val cur = currentPackage()
        return if (cur == entry.packageName) {
            "Opened ${entry.name}."
        } else {
            "Tried to open ${entry.name}, but current screen shows $cur."
        }
    }
}

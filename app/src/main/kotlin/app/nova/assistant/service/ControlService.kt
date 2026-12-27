package app.nova.assistant.service

import android.content.ComponentName
import android.content.Context
import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import app.nova.core.Matcher
import app.nova.core.Results
import app.nova.core.ScreenAction

/**
 * Optional screen control by voice: back, scroll, tap a button by name, type.
 * It looks at the screen only while carrying out a command, and keeps nothing.
 */
class ControlService : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        active = this
    }

    override fun onDestroy() {
        if (active === this) active = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    fun perform(action: ScreenAction): Boolean = when (action) {
        ScreenAction.BACK -> performGlobalAction(GLOBAL_ACTION_BACK)
        ScreenAction.HOME -> performGlobalAction(GLOBAL_ACTION_HOME)
        ScreenAction.RECENTS -> performGlobalAction(GLOBAL_ACTION_RECENTS)
        ScreenAction.NOTIFICATIONS -> performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
        ScreenAction.QUICK_SETTINGS -> performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
        ScreenAction.LOCK -> Build.VERSION.SDK_INT >= 28 && performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
        ScreenAction.POWER -> performGlobalAction(GLOBAL_ACTION_POWER_DIALOG)
        ScreenAction.SCREENSHOT -> Build.VERSION.SDK_INT >= 28 && performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
        ScreenAction.SCROLL_DOWN -> scroll(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
        ScreenAction.SCROLL_UP -> scroll(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
    }

    private fun nodes(): Sequence<AccessibilityNodeInfo> = sequence {
        val queue = ArrayDeque(listOfNotNull(rootInActiveWindow))
        var seen = 0
        while (queue.isNotEmpty() && seen++ < 3000) {
            val node = queue.removeFirst()
            yield(node)
            for (i in 0 until node.childCount) node.getChild(i)?.let(queue::add)
        }
    }

    private fun scroll(action: Int): Boolean {
        fun area(node: AccessibilityNodeInfo) = Rect().also(node::getBoundsInScreen).let { it.width().toLong() * it.height() }
        return nodes().filter { it.isScrollable && it.isVisibleToUser }.sortedByDescending(::area).any { it.performAction(action) }
    }

    fun tap(label: String): Boolean {
        val best = nodes().filter { it.isVisibleToUser }.mapNotNull { node ->
            val score = listOfNotNull(node.text, node.contentDescription).maxOfOrNull { Matcher.score(label, it.toString().take(80)) }
            if (score != null && score >= 0.85) node to score else null
        }.maxByOrNull { it.second }?.first ?: return false
        return press(best)
    }

    /** The words are often inside the thing that takes the tap, so walk outwards to it. */
    private fun press(node: AccessibilityNodeInfo): Boolean {
        var target: AccessibilityNodeInfo? = node
        while (target != null && !target.isClickable) target = target.parent
        return target?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
    }

    fun type(text: String): Boolean {
        val field = rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
        if (!field.isEditable || field.isPassword) return false
        val already = if (field.isShowingHintText) "" else field.text?.toString().orEmpty()
        val full = if (already.isEmpty()) text else "$already $text"
        return field.performAction(
            AccessibilityNodeInfo.ACTION_SET_TEXT,
            Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, full) },
        )
    }

    /** Waits up to five seconds for a button to appear in [packageName], then presses it once. */
    fun tapWhenShown(packageName: String, labels: List<String>, attempts: Int = 20, failed: () -> Unit) {
        main.postDelayed({
            val here = rootInActiveWindow?.packageName == packageName
            val button = if (!here) null else nodes().firstOrNull { node ->
                node.isVisibleToUser && labels.any { it.equals(node.contentDescription?.toString(), true) || it.equals(node.text?.toString(), true) }
            }
            if (button == null || !press(button)) if (attempts > 1) tapWhenShown(packageName, labels, attempts - 1, failed) else failed()
        }, 250)
    }

    /**
     * Waits for [packageName] to show what it found for [query], and presses the best result once.
     * Stops early when the app is already [playing] by itself. [timed] is for lists that say how long each result is.
     */
    fun playResult(packageName: String, query: String, timed: Boolean, playing: () -> Boolean, attempts: Int = 16, failed: () -> Unit) {
        // The app gets a moment to start by itself before anything is pressed.
        main.postDelayed({
            if (playing()) return@postDelayed
            val height = resources.displayMetrics.heightPixels.toFloat()
            val seen = if (rootInActiveWindow?.packageName != packageName) emptyList() else nodes().filter { it.isVisibleToUser && !it.isEditable }.mapNotNull { node ->
                val text = (node.contentDescription ?: node.text)?.toString()?.ifBlank { null } ?: return@mapNotNull null
                node to Results.Line(text, Rect().also(node::getBoundsInScreen).top / height)
            }.toList()
            val best = Results.best(query, seen.map { it.second }, timed)
            if (best != null && press(seen[best].first)) return@postDelayed
            if (attempts > 1) playResult(packageName, query, timed, playing, attempts - 1, failed) else failed()
        }, if (attempts == 16) 2500 else 500)
    }

    companion object {
        @Volatile var active: ControlService? = null
            private set
    }
}

/** False in the version installed from a file, which leaves out what Google Play Protect blocks. */
val Context.isFull: Boolean
    get() = runCatching { packageManager.getServiceInfo(ComponentName(this, ControlService::class.java), 0) }.isSuccess

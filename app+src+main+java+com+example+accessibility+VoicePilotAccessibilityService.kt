package com.example.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import android.widget.TextView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference

private const val TAG = "VoicePilotA11y"

data class ScreenNodeTarget(
    val number: Int,
    val label: String,
    val bounds: Rect,
    val nodeRef: WeakReference<AccessibilityNodeInfo>
)

enum class ScrollDirection {
    DOWN, UP, LEFT, RIGHT
}

object AccessibilityBridge {
    private val _isServiceConnected = MutableStateFlow(false)
    val isServiceConnected: StateFlow<Boolean> = _isServiceConnected.asStateFlow()

    private val _showNumberedOverlay = MutableStateFlow(false)
    val showNumberedOverlay: StateFlow<Boolean> = _showNumberedOverlay.asStateFlow()

    private val _interactiveNodeCount = MutableStateFlow(0)
    val interactiveNodeCount: StateFlow<Int> = _interactiveNodeCount.asStateFlow()

    private val _activePackageName = MutableStateFlow<String?>(null)
    val activePackageName: StateFlow<String?> = _activePackageName.asStateFlow()

    @Volatile
    private var serviceRef: WeakReference<VoicePilotAccessibilityService>? = null

    fun attachService(service: VoicePilotAccessibilityService) {
        serviceRef = WeakReference(service)
        _isServiceConnected.value = true
    }

    fun detachService() {
        serviceRef = null
        _isServiceConnected.value = false
        _interactiveNodeCount.value = 0
    }

    fun updateActivePackage(pkg: String?) {
        _activePackageName.value = pkg
    }

    fun updateNodeCount(count: Int) {
        _interactiveNodeCount.value = count
    }

    fun setNumberedOverlay(enabled: Boolean) {
        _showNumberedOverlay.value = enabled
        serviceRef?.get()?.refreshNumberedOverlay()
    }

    fun isAccessibilityEnabledInSystem(context: Context): Boolean {
        if (_isServiceConnected.value) return true
        val expectedComponent = ComponentName(context, VoicePilotAccessibilityService::class.java)
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            val component = ComponentName.unflattenFromString(splitter.next())
            if (component == expectedComponent) return true
        }
        return false
    }

    fun performGlobal(action: Int): Boolean {
        return serviceRef?.get()?.performGlobalAction(action) ?: false
    }

    fun takeScreenshot(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return serviceRef?.get()?.performGlobalAction(
                AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT
            ) ?: false
        }
        return false
    }

    fun lockScreen(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return serviceRef?.get()?.performGlobalAction(
                AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN
            ) ?: false
        }
        return false
    }

    fun scroll(direction: ScrollDirection): Boolean {
        return serviceRef?.get()?.performScroll(direction) ?: false
    }

    fun clickNumber(number: Int): Pair<Boolean, String?> {
        return serviceRef?.get()?.clickTargetByNumber(number) ?: (false to null)
    }

    fun clickByText(query: String): Pair<Boolean, String?> {
        return serviceRef?.get()?.clickTargetByText(query) ?: (false to null)
    }

    fun readVisibleScreenText(): String? {
        return serviceRef?.get()?.collectVisibleScreenText()
    }
}

class VoicePilotAccessibilityService : AccessibilityService() {

    private var windowManager: WindowManager? = null
    private var overlayContainer: FrameLayout? = null
    private val currentTargets = mutableListOf<ScreenNodeTarget>()

    override fun onServiceConnected() {
        super.onServiceConnected()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        AccessibilityBridge.attachService(this)
        refreshNumberedOverlay()
        Log.d(TAG, "VoicePilotAccessibilityService connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event?.packageName?.toString()?.let { AccessibilityBridge.updateActivePackage(it) }
        if (AccessibilityBridge.showNumberedOverlay.value) {
            refreshNumberedOverlay()
        } else {
            indexScreenTargetsOnly()
        }
    }

    override fun onInterrupt() {
        removeOverlay()
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        removeOverlay()
        AccessibilityBridge.detachService()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        removeOverlay()
        AccessibilityBridge.detachService()
        super.onDestroy()
    }

    fun refreshNumberedOverlay() {
        indexScreenTargetsOnly()
        if (!AccessibilityBridge.showNumberedOverlay.value) {
            removeOverlay()
            return
        }
        val wm = windowManager ?: return
        val container = overlayContainer ?: FrameLayout(this).also { frame ->
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            )
            params.gravity = Gravity.TOP or Gravity.START
            runCatching {
                wm.addView(frame, params)
                overlayContainer = frame
            }.onFailure {
                Log.e(TAG, "Failed to attach accessibility overlay", it)
            }
        }

        container.removeAllViews()
        val density = resources.displayMetrics.density
        val badgeSize = (24 * density).toInt()

        currentTargets.forEach { target ->
            val badge = TextView(this).apply {
                text = target.number.toString()
                textSize = 11f
                setTextColor(Color.parseColor("#00211B"))
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#00E5C3"))
                    setStroke((1.5f * density).toInt(), Color.parseColor("#0A0E14"))
                }
            }
            val lp = FrameLayout.LayoutParams(badgeSize, badgeSize).apply {
                leftMargin = (target.bounds.left - badgeSize / 3).coerceAtLeast(4)
                topMargin = (target.bounds.top - badgeSize / 3).coerceAtLeast(4)
            }
            container.addView(badge, lp)
        }
    }

    private fun removeOverlay() {
        val frame = overlayContainer ?: return
        runCatching {
            windowManager?.removeViewImmediate(frame)
        }
        overlayContainer = null
    }

    private fun indexScreenTargetsOnly() {
        val root = rootInActiveWindow ?: return
        val collected = mutableListOf<ScreenNodeTarget>()
        collectInteractiveNodes(root, collected, maxTargets = 36)
        currentTargets.clear()
        currentTargets.addAll(collected)
        AccessibilityBridge.updateNodeCount(currentTargets.size)
    }

    private fun collectInteractiveNodes(
        node: AccessibilityNodeInfo,
        out: MutableList<ScreenNodeTarget>,
        maxTargets: Int
    ) {
        if (out.size >= maxTargets) return
        if (node.isVisibleToUser && (node.isClickable || node.isCheckable || node.isEditable)) {
            val rect = Rect()
            node.getBoundsInScreen(rect)
            if (rect.width() > 16 && rect.height() > 16) {
                val label = (node.text?.toString()?.takeIf { it.isNotBlank() }
                    ?: node.contentDescription?.toString()?.takeIf { it.isNotBlank() }
                    ?: "Element ${out.size + 1}").trim()
                out.add(
                    ScreenNodeTarget(
                        number = out.size + 1,
                        label = label,
                        bounds = rect,
                        nodeRef = WeakReference(node)
                    )
                )
            }
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectInteractiveNodes(child, out, maxTargets)
            if (out.size >= maxTargets) break
        }
    }

    fun clickTargetByNumber(number: Int): Pair<Boolean, String?> {
        if (currentTargets.isEmpty()) indexScreenTargetsOnly()
        val target = currentTargets.firstOrNull { it.number == number } ?: return false to null
        val clickedNode = target.nodeRef.get()?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
        if (clickedNode) return true to target.label
        val tapDispatched = dispatchTap(target.bounds.centerX().toFloat(), target.bounds.centerY().toFloat())
        return tapDispatched to target.label
    }

    fun clickTargetByText(query: String): Pair<Boolean, String?> {
        val root = rootInActiveWindow ?: return false to null
        val normalizedQuery = query.trim().lowercase()
        if (normalizedQuery.isEmpty()) return false to null

        val matchingNode = findNodeByText(root, normalizedQuery)
        if (matchingNode != null) {
            var cursor: AccessibilityNodeInfo? = matchingNode
            while (cursor != null) {
                if (cursor.isClickable && cursor.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    val label = matchingNode.text?.toString()
                        ?: matchingNode.contentDescription?.toString()
                        ?: query
                    return true to label
                }
                cursor = cursor.parent
            }
            val rect = Rect()
            matchingNode.getBoundsInScreen(rect)
            if (rect.width() > 0 && rect.height() > 0) {
                val ok = dispatchTap(rect.centerX().toFloat(), rect.centerY().toFloat())
                return ok to (matchingNode.text?.toString() ?: query)
            }
        }
        return false to null
    }

    private fun findNodeByText(node: AccessibilityNodeInfo, query: String): AccessibilityNodeInfo? {
        val text = node.text?.toString()?.lowercase()
        val desc = node.contentDescription?.toString()?.lowercase()
        if ((text != null && text.contains(query)) || (desc != null && desc.contains(query))) {
            if (node.isVisibleToUser) return node
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val match = findNodeByText(child, query)
            if (match != null) return match
        }
        return null
    }

    fun performScroll(direction: ScrollDirection): Boolean {
        val dm = resources.displayMetrics
        val cx = dm.widthPixels / 2f
        val cy = dm.heightPixels / 2f
        val path = Path()
        when (direction) {
            ScrollDirection.DOWN -> {
                path.moveTo(cx, dm.heightPixels * 0.72f)
                path.lineTo(cx, dm.heightPixels * 0.28f)
            }
            ScrollDirection.UP -> {
                path.moveTo(cx, dm.heightPixels * 0.28f)
                path.lineTo(cx, dm.heightPixels * 0.72f)
            }
            ScrollDirection.LEFT -> {
                path.moveTo(dm.widthPixels * 0.2f, cy)
                path.lineTo(dm.widthPixels * 0.8f, cy)
            }
            ScrollDirection.RIGHT -> {
                path.moveTo(dm.widthPixels * 0.8f, cy)
                path.lineTo(dm.widthPixels * 0.2f, cy)
            }
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 280L)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    private fun dispatchTap(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 80L)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun collectVisibleScreenText(): String? {
        val root = rootInActiveWindow ?: return null
        val segments = linkedSetOf<String>()
        collectTextSegments(root, segments)
        return if (segments.isEmpty()) null else segments.take(18).joinToString(". ")
    }

    private fun collectTextSegments(node: AccessibilityNodeInfo, out: MutableSet<String>) {
        if (out.size >= 18) return
        if (node.isVisibleToUser) {
            node.text?.toString()?.trim()?.takeIf { it.length > 1 }?.let { out.add(it) }
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectTextSegments(child, out)
        }
    }
}

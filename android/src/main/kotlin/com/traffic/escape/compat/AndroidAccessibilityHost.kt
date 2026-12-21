package com.traffic.escape.compat

import android.content.Context
import android.graphics.Rect
import android.view.accessibility.AccessibilityEvent
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeProvider
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo.RangeInfo
import android.widget.FrameLayout
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.traffic.escape.compat.ui.AccessibilityControlRole
import com.traffic.escape.compat.ui.ScreenAccessibilityControl
import com.traffic.escape.compat.ui.ScreenAccessibilityRegistry
import com.traffic.escape.compat.ui.ScreenAccessibilitySnapshot
import kotlin.math.roundToInt

internal class AndroidAccessibilityHost(context: Context) : FrameLayout(context) {
    private var focusedVirtualId: Int? = null
    private var focusedControl: ScreenAccessibilityControl? = null
    private var hoveredVirtualId: Int? = null
    private var hoveredControl: ScreenAccessibilityControl? = null

    private val nodeProvider = object : AccessibilityNodeProvider() {
        override fun createAccessibilityNodeInfo(virtualViewId: Int): AccessibilityNodeInfo? {
            val snapshot = ScreenAccessibilityRegistry.snapshot()
            if (virtualViewId == HOST_VIEW_ID) {
                return AccessibilityNodeInfo.obtain(this@AndroidAccessibilityHost).apply {
                    packageName = context.packageName
                    className = FrameLayout::class.java.name
                    contentDescription = "Car Parking Puzzle controls"
                    isFocusable = true
                    setBoundsInParent(Rect(0, 0, width, height))
                    snapshot.controls.indices.forEach { index ->
                        addChild(this@AndroidAccessibilityHost, index + FIRST_CONTROL_ID)
                    }
                }
            }

            val controlIndex = virtualViewId - FIRST_CONTROL_ID
            val control = snapshot.controls.getOrNull(controlIndex) ?: return null
            return createControlNode(virtualViewId, control, snapshot)
        }

        override fun performAction(virtualViewId: Int, action: Int, arguments: android.os.Bundle?): Boolean {
            if (virtualViewId == HOST_VIEW_ID) return super.performAction(virtualViewId, action, arguments)
            val controlIndex = virtualViewId - FIRST_CONTROL_ID
            val control = ScreenAccessibilityRegistry.snapshot().controls.getOrNull(controlIndex)
                ?: return false
            return when (action) {
                AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS -> {
                    focusedVirtualId = virtualViewId
                    focusedControl = control
                    sendVirtualEvent(virtualViewId, control, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED)
                    true
                }
                AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS -> {
                    if (focusedVirtualId == virtualViewId) {
                        focusedVirtualId = null
                        focusedControl = null
                        sendVirtualEvent(
                            virtualViewId,
                            control,
                            AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED
                        )
                    }
                    true
                }
                AccessibilityNodeInfo.ACTION_CLICK -> {
                    if (control.role == AccessibilityControlRole.TEXT || !control.enabled) {
                        false
                    } else {
                        dispatchControlClick(control)
                    }
                }
                AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.id -> {
                    if (control.role != AccessibilityControlRole.SLIDER || !control.enabled) {
                        false
                    } else {
                        val progress = arguments
                            ?.getFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE)
                            ?: control.value
                            ?: 0.5f
                        dispatchControlClick(control, progress.coerceIn(0f, 1f))
                    }
                }
                else -> false
            }
        }
    }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        contentDescription = "Car Parking Puzzle controls"
        isFocusable = true
        isClickable = false
    }

    override fun getAccessibilityNodeProvider(): AccessibilityNodeProvider = nodeProvider

    override fun dispatchHoverEvent(event: MotionEvent): Boolean {
        val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        if (manager?.isEnabled != true || !manager.isTouchExplorationEnabled || width <= 0 || height <= 0) {
            return super.dispatchHoverEvent(event)
        }

        when (event.actionMasked) {
            MotionEvent.ACTION_HOVER_ENTER, MotionEvent.ACTION_HOVER_MOVE -> {
                val snapshot = ScreenAccessibilityRegistry.snapshot()
                val xWorld = event.x / width * snapshot.worldWidth
                val yWorld = (height - event.y) / height * snapshot.worldHeight
                val index = snapshot.controlIndexAtWorldPoint(xWorld, yWorld)
                updateHoveredControl(
                    index?.plus(FIRST_CONTROL_ID),
                    index?.let(snapshot.controls::get)
                )
                return true
            }
            MotionEvent.ACTION_HOVER_EXIT -> {
                updateHoveredControl(null, null)
                return true
            }
            else -> return super.dispatchHoverEvent(event)
        }
    }

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.packageName = context.packageName
        info.className = FrameLayout::class.java.name
        info.contentDescription = "Car Parking Puzzle controls"
        info.isFocusable = true
        ScreenAccessibilityRegistry.snapshot().controls.indices.forEach { index ->
            info.addChild(this, index + FIRST_CONTROL_ID)
        }
    }

    fun notifyAccessibilityTreeChanged() {
        val previousFocus = focusedControl
        if (previousFocus != null) {
            val controls = ScreenAccessibilityRegistry.snapshot().controls
            val focusedIndex = controls.indexOfFirst {
                it.label == previousFocus.label &&
                    it.bounds == previousFocus.bounds &&
                    it.role == previousFocus.role
            }
            if (focusedIndex >= 0) {
                focusedVirtualId = focusedIndex + FIRST_CONTROL_ID
                focusedControl = controls[focusedIndex]
            } else {
                focusedVirtualId = null
                focusedControl = null
            }
        }
        val previousHover = hoveredControl
        if (previousHover != null) {
            val controls = ScreenAccessibilityRegistry.snapshot().controls
            val hoveredIndex = controls.indexOfFirst {
                it.label == previousHover.label &&
                    it.bounds == previousHover.bounds &&
                    it.role == previousHover.role
            }
            if (hoveredIndex >= 0) {
                hoveredVirtualId = hoveredIndex + FIRST_CONTROL_ID
                hoveredControl = controls[hoveredIndex]
            } else {
                hoveredVirtualId?.let {
                    sendVirtualEvent(it, previousHover, AccessibilityEvent.TYPE_VIEW_HOVER_EXIT)
                }
                hoveredVirtualId = null
                hoveredControl = null
            }
        }
        sendAccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED)
    }

    private fun createControlNode(
        virtualId: Int,
        control: ScreenAccessibilityControl,
        snapshot: ScreenAccessibilitySnapshot
    ): AccessibilityNodeInfo {
        val bounds = toViewBounds(control, snapshot)
        return AccessibilityNodeInfo.obtain(this, virtualId).apply {
            packageName = context.packageName
            className = when (control.role) {
                AccessibilityControlRole.TEXT -> "android.widget.TextView"
                AccessibilityControlRole.BUTTON -> "android.widget.Button"
                AccessibilityControlRole.SWITCH -> "android.widget.Switch"
                AccessibilityControlRole.SLIDER -> "android.widget.SeekBar"
            }
            contentDescription = control.label
            isFocusable = true
            isClickable = control.role == AccessibilityControlRole.BUTTON ||
                control.role == AccessibilityControlRole.SWITCH
            isEnabled = control.enabled
            isVisibleToUser = true
            isCheckable = control.role == AccessibilityControlRole.SWITCH
            control.checked?.let { isChecked = it }
            setBoundsInParent(bounds)
            val screenBounds = Rect(bounds)
            val location = IntArray(2)
            getLocationOnScreen(location)
            screenBounds.offset(location[0], location[1])
            setBoundsInScreen(screenBounds)
            addAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)
            addAction(AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS)
            when (control.role) {
                AccessibilityControlRole.TEXT -> Unit
                AccessibilityControlRole.BUTTON, AccessibilityControlRole.SWITCH ->
                    if (control.enabled) addAction(AccessibilityNodeInfo.ACTION_CLICK)
                AccessibilityControlRole.SLIDER -> {
                    rangeInfo = RangeInfo.obtain(
                        RangeInfo.RANGE_TYPE_FLOAT,
                        0f,
                        1f,
                        control.value ?: 0f
                    )
                    if (control.enabled) {
                        addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS)
                    }
                }
            }
            if (focusedVirtualId == virtualId) isAccessibilityFocused = true
        }
    }

    private fun dispatchControlClick(control: ScreenAccessibilityControl, sliderValue: Float? = null): Boolean {
        if (width <= 0 || height <= 0) return false
        val snapshot = ScreenAccessibilityRegistry.snapshot()
        val bounds = control.bounds
        val xWorld = if (sliderValue == null) {
            bounds.left + bounds.width / 2f
        } else {
            bounds.left + bounds.width * sliderValue
        }
        val yWorld = bounds.bottom + bounds.height / 2f
        val screenX = (xWorld / snapshot.worldWidth * Gdx.graphics.width).roundToInt()
        val screenY = ((snapshot.worldHeight - yWorld) / snapshot.worldHeight * Gdx.graphics.height)
            .roundToInt()
        val app = Gdx.app ?: return false
        app.postRunnable {
            val processor = Gdx.input.inputProcessor ?: return@postRunnable
            processor.touchDown(screenX, screenY, 0, Input.Buttons.LEFT)
            processor.touchUp(screenX, screenY, 0, Input.Buttons.LEFT)
        }
        return true
    }

    private fun toViewBounds(
        control: ScreenAccessibilityControl,
        snapshot: ScreenAccessibilitySnapshot
    ): Rect {
        val bounds = control.bounds
        val left = (bounds.left / snapshot.worldWidth * width).roundToInt().coerceIn(0, width)
        val right = (bounds.right / snapshot.worldWidth * width).roundToInt().coerceIn(left, width)
        val top = ((snapshot.worldHeight - bounds.top) / snapshot.worldHeight * height)
            .roundToInt().coerceIn(0, height)
        val bottom = ((snapshot.worldHeight - bounds.bottom) / snapshot.worldHeight * height)
            .roundToInt().coerceIn(top, height)
        return Rect(left, top, right, bottom)
    }

    private fun sendVirtualEvent(virtualId: Int, control: ScreenAccessibilityControl, type: Int) {
        val event = AccessibilityEvent.obtain(type).apply {
            packageName = context.packageName
            className = when (control.role) {
                AccessibilityControlRole.TEXT -> "android.widget.TextView"
                AccessibilityControlRole.BUTTON -> "android.widget.Button"
                AccessibilityControlRole.SWITCH -> "android.widget.Switch"
                AccessibilityControlRole.SLIDER -> "android.widget.SeekBar"
            }
            contentDescription = control.label
            isEnabled = control.enabled
            setSource(this@AndroidAccessibilityHost, virtualId)
        }
        parent?.requestSendAccessibilityEvent(this, event)
    }

    private fun updateHoveredControl(
        virtualId: Int?,
        control: ScreenAccessibilityControl?
    ) {
        if (hoveredVirtualId == virtualId && hoveredControl == control) return
        hoveredVirtualId?.let { previousId ->
            hoveredControl?.let { previous ->
                sendVirtualEvent(previousId, previous, AccessibilityEvent.TYPE_VIEW_HOVER_EXIT)
            }
        }
        hoveredVirtualId = virtualId
        hoveredControl = control
        if (virtualId != null && control != null) {
            sendVirtualEvent(virtualId, control, AccessibilityEvent.TYPE_VIEW_HOVER_ENTER)
        }
    }

    companion object {
        private const val FIRST_CONTROL_ID = 1
    }
}

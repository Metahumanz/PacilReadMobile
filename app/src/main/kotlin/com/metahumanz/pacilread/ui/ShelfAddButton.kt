package com.metahumanz.pacilread.ui

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityManager
import androidx.appcompat.widget.AppCompatButton
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.metahumanz.pacilread.storage.SettingsStore

/** A finger can continue straight from the add control into one of the menu rows. */
internal class ShelfAddButton @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, style: Int = androidx.appcompat.R.attr.buttonStyle,
) : AppCompatButton(context, attrs, style) {
    // The first row overlaps the source. A little finger jitter must not pick it.
    private val slop = maxOf(ViewConfiguration.get(context).scaledTouchSlop, (18 * resources.displayMetrics.density).toInt())
    private var pointer = -1
    private var startX = 0f
    private var startY = 0f
    private var moved = false
    var pressTime = 0L
        private set
    var menu: ShelfAddMenu? = null
    val glass get() = background is HomeButtonGlass

    // Keyboard, accessibility and touch all go through the same action. Don't
    // create a second popup while the first one is returning to the button.
    override fun performClick(): Boolean = menu == null && super.performClick()

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            pointer = -1
            if (!glass || !isEnabled || event.buttonState and MotionEvent.BUTTON_SECONDARY != 0 ||
                context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true ||
                ViewCompat.getRootWindowInsets(this)?.isVisible(WindowInsetsCompat.Type.ime()) == true ||
                !TransitionMotionModeHelper.isFluidMode(SettingsStore(context))) {
                return super.onTouchEvent(event)
            }
            pointer = event.getPointerId(0)
            startX = event.rawX
            startY = event.rawY
            moved = false
            pressTime = event.eventTime
            isPressed = true
            performClick()
            return true
        }
        if (pointer == -1) return super.onTouchEvent(event)
        val ended = event.actionMasked == MotionEvent.ACTION_UP
        val cancelled = event.actionMasked == MotionEvent.ACTION_CANCEL ||
            event.actionMasked == MotionEvent.ACTION_POINTER_DOWN || event.getPointerId(0) != pointer
        val dx = event.rawX - startX
        val dy = event.rawY - startY
        moved = moved || dx * dx + dy * dy > slop * slop
        if (moved || cancelled) menu?.carry(event.rawX, event.rawY, ended, cancelled)
        if (ended || cancelled) resetPress()
        return true
    }

    fun resetPress() {
        pointer = -1
        pressTime = 0L
        isPressed = false
    }
}

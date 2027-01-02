package com.metahumanz.pacilread.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.Outline
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.animation.AccelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.window.BackEvent
import android.window.OnBackAnimationCallback
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.annotation.RequiresApi
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.metahumanz.pacilread.R
import com.metahumanz.pacilread.storage.SettingsStore
import com.metahumanz.pacilread.theme.AppThemeTokens
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/** The same layout, transitions and back callbacks work in a window or over the shelf. */
internal class HomeOverlay(
    private val activity: Activity,
    private val tokens: AppThemeTokens,
    private val menu: Boolean = false,
    private val canClose: Boolean = true,
    private val darkSurface: Boolean = tokens.isDark,
    private val menuRadiusDp: Float = GlassPanelStyle.MENU.radius(tokens.cardRadiusDp),
    private val onClosed: (() -> Unit)? = null,
) : DefaultLifecycleObserver {
    private val density = activity.resources.displayMetrics.density
    val fluid = TransitionMotionModeHelper.isFluidMode(SettingsStore(activity))
    private val scrim = ColorDrawable(Color.TRANSPARENT)
    private val host = FrameLayout(activity)
    private lateinit var panel: View
    private var rows: View? = null
    private var fromX = 0f
    private var fromY = 0f
    private var coveredControl: View? = null
    private var controlAlpha = 1f
    private var initialWidth = 0f
    private var initialHeight = 0f
    private var progress = 0f
    private var leaving = false
    private var animator: ValueAnimator? = null
    private var unregister: (() -> Unit)? = null
    private var removeFromShelf: (() -> Unit)? = null
    private var closedNotified = false
    val isShowing: Boolean get() = host.isAttachedToWindow && !leaving
    val dialog by lazy(LazyThreadSafetyMode.NONE) { PanelDialog() }

    inner class PanelDialog : Dialog(activity, android.R.style.Theme_Material_Light_NoActionBar) {
        init { prepareWindow(this) }

        fun finish(action: () -> Unit) = this@HomeOverlay.finish(action)
        fun requestCancel() = this@HomeOverlay.requestCancel()

        @Deprecated("Legacy Android back key")
        override fun onBackPressed() = requestCancel()

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            (activity as? LifecycleOwner)?.lifecycle?.addObserver(this@HomeOverlay)
            if (Build.VERSION.SDK_INT >= 33 && canClose) registerBack(onBackInvokedDispatcher)
        }

        override fun onDetachedFromWindow() {
            release()
            super.onDetachedFromWindow()
        }
    }

    private fun prepareWindow(target: Dialog) = with(target) {
        setOwnerActivity(activity)
        setCancelable(canClose)
        setCanceledOnTouchOutside(false)
        val w = requireNotNull(window)
        WindowCompat.setDecorFitsSystemWindows(w, false)
        w.setWindowAnimations(0)
        w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        @Suppress("DEPRECATION")
        w.statusBarColor = Color.TRANSPARENT
        @Suppress("DEPRECATION")
        w.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= 29) w.isNavigationBarContrastEnforced = false
        WindowCompat.getInsetsController(w, w.decorView).apply {
            isAppearanceLightStatusBars = !darkSurface
            isAppearanceLightNavigationBars = !darkSurface
        }
        setContentView(host)
        w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    }

    init {
        host.background = scrim
        host.clipChildren = false
        host.clipToPadding = false
        if (canClose) host.setOnClickListener { requestCancel() }
        host.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        ViewCompat.setOnApplyWindowInsetsListener(host) { view, insets ->
            val safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() or
                WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime())
            val gap = ((if (menu) 19 else 8) * density).roundToInt()
            val top = ((if (menu) 6 else 8) * density).roundToInt()
            var bottom = safe.bottom + gap
            if (menu) {
                val dock = activity.findViewById<View>(R.id.bottom_navigation)
                if (dock != null && dock.isShown && dock.height > 0) {
                    val bounds = android.graphics.Rect()
                    if (dock.getGlobalVisibleRect(bounds)) {
                        bottom = maxOf(bottom, dock.rootView.height - bounds.top + (6 * density).roundToInt())
                    }
                }
            }
            view.setPadding(safe.left + gap, safe.top + top, safe.right + gap, bottom)
            insets
        }
    }

    fun present(view: View, anchor: View? = null, content: View? = null) {
        panel = view
        rows = content
        if (menu) {
            // A compact control is replaced by its expanding menu. A book cover stays put.
            coveredControl = anchor?.takeIf { it.width <= 108 * density && it.height <= 72 * density }
            controlAlpha = coveredControl?.alpha ?: 1f
            if (view !is ShelfAddMenu) panel.outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    val radius = menuRadiusDp * density
                    val roundness = ((1f - progress) * 1.6f).coerceIn(0f, 1f)
                    val end = min(view.width, view.height) * .5f
                    outline.setRoundRect(0, 0, view.width, view.height, radius + (end - radius) * roundness)
                }
            }
        }
        // Consume taps in the gaps inside the panel without swallowing child clicks.
        panel.isClickable = true
        panel.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        val width = if (menu) ViewGroup.LayoutParams.WRAP_CONTENT else ViewGroup.LayoutParams.MATCH_PARENT
        host.addView(panel, FrameLayout.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT,
            if (menu) Gravity.TOP or Gravity.START else Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
        var first = true
        host.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            if (menu) positionMenu(anchor)
            render(progress)
            if (first) {
                first = false
                animateTo(1f, opening = true)
            }
        }
        if (view is ShelfAddMenu && Build.VERSION.SDK_INT >= 34) attachToShelf()
        else dialog.show()
    }

    @RequiresApi(34)
    private fun attachToShelf() {
        // Keep the source, moving glass and menu in one frame. The actual content
        // is a sibling, so it can still be sampled without capturing this overlay.
        val parent = activity.findViewById<FrameLayout>(android.R.id.content)
        val shelf = activity.findViewById<ViewGroup>(R.id.main_root)
        val accessibility = shelf.importantForAccessibility
        val focusPolicy = shelf.descendantFocusability
        shelf.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        shelf.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        host.isFocusableInTouchMode = true
        removeFromShelf = {
            parent.removeView(host)
            shelf.descendantFocusability = focusPolicy
            shelf.importantForAccessibility = accessibility
            release()
        }
        parent.addView(host, FrameLayout.LayoutParams(-1, -1))
        host.requestFocus()
        ViewCompat.getRootWindowInsets(parent)?.let { ViewCompat.dispatchApplyWindowInsets(host, it) }
        (activity as? LifecycleOwner)?.lifecycle?.addObserver(this)
        registerBack(activity.onBackInvokedDispatcher, OnBackInvokedDispatcher.PRIORITY_OVERLAY)
    }

    private fun positionMenu(anchor: View?) {
        val area = PopupArea(host.paddingLeft, host.paddingTop, host.width - host.paddingRight,
            host.height - host.paddingBottom)
        val rect = android.graphics.Rect()
        val attached = anchor != null && anchor.getGlobalVisibleRect(rect)
        if (attached) {
            val pos = IntArray(2)
            anchor!!.rootView.getLocationOnScreen(pos)
            rect.offset(pos[0], pos[1])
            host.getLocationOnScreen(pos)
            rect.offset(-pos[0], -pos[1])
        } else {
            rect.set(host.width / 2, host.height / 2, host.width / 2, host.height / 2)
        }
        val w = panel.width
        val h = panel.height
        val x = rect.centerX()
        val y = rect.centerY()
        val overlap = min(rect.height() / 2, (22 * density).roundToInt())
        val top = when {
            panel is ShelfAddMenu -> rect.top - (8 * density).roundToInt()
            !attached || rect.height() > 100 * density -> y - h / 2
            y - overlap + h <= area.bottom -> y - overlap
            else -> y + overlap - h
        }
        val left = area.clampLeft(if (panel is ShelfAddMenu) rect.right - w else x - w / 2, w)
        val target = area.clampTop(top, h)
        panel.layout(left, target, left + w, target + h)
        fromX = x - left - w / 2f
        fromY = y - target - h / 2f
        initialWidth = rect.width().coerceIn((32 * density).toInt(), (72 * density).toInt()).toFloat()
        initialHeight = rect.height().coerceIn((32 * density).toInt(), (44 * density).toInt()).toFloat()
        (panel as? ShelfAddMenu)?.position(x - left.toFloat(), y - target.toFloat(), initialHeight)
    }

    private fun render(value: Float) {
        progress = value
        if (panel.width == 0 || panel.height == 0) return
        val p = value.coerceIn(0f, 1f)
        if (menu) {
            if (panel is ShelfAddMenu) return
            // Do not remove the source before the new window has drawn its first frame.
            coveredControl?.alpha = controlAlpha * (1f - p * 2.4f).coerceAtLeast(0f)
            panel.invalidateOutline()
            val remaining = (1f - value) * if (fluid) 1f else .12f
            panel.translationX = fromX * remaining
            panel.translationY = fromY * remaining
            panel.scaleX = 1f - remaining * (1f - initialWidth / panel.width)
            panel.scaleY = 1f - remaining * (1f - initialHeight / panel.height)
            panel.alpha = (p * (if (fluid) 5f else 1f)).coerceAtMost(1f)
            val reveal = if (leaving) ((p - .56f) / .41f).coerceIn(0f, 1f)
                else ((p - .24f) / .70f).coerceIn(0f, 1f)
            rows?.alpha = reveal
            if (Build.VERSION.SDK_INT >= 31 && fluid) {
                val blur = (1 - reveal) * 4 * density
                rows?.setRenderEffect(if (blur < .5f) null else
                    RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.CLAMP))
            }
        } else {
            scrim.color = Color.argb(((if (tokens.isDark) 102 else 54) * p).roundToInt(), 0, 0, 0)
            panel.translationY = (host.height - panel.top) * (1f - value)
        }
    }

    private fun stopMotion() {
        animator?.removeAllListeners()
        animator?.cancel()
        animator = null
    }

    private fun animateTo(target: Float, opening: Boolean = false, done: (() -> Unit)? = null) {
        stopMotion()
        val start = progress
        val returning = target > 0f
        val addMenu = panel as? ShelfAddMenu
        addMenu?.begin()
        val time = when {
            !fluid -> 175L
            opening -> if (menu) OverlayMotion.MENU_MS else OverlayMotion.SHEET_MS
            returning -> 300L
            addMenu != null -> ShelfAddMotion.CLOSE_MS
            else -> ((if (menu) 315 else 275) * start.coerceIn(.42f, 1f)).toLong()
        }
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = time
            interpolator = if (returning || addMenu != null) LinearInterpolator() else AccelerateInterpolator(.9f)
            addUpdateListener {
                val t = it.animatedValue as Float
                if (addMenu != null) {
                    addMenu.animate(t, opening, returning)
                    return@addUpdateListener
                }
                val f = when {
                    !returning -> t
                    fluid -> OverlayMotion.opening(t, menu)
                    else -> 1f - (1f - t) * (1f - t)
                }
                render(start + (target - start) * f)
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    render(target)
                    animator = null
                    done?.invoke()
                }
            })
            start()
        }
    }

    fun finish(action: () -> Unit = {}) {
        if (leaving || !host.isAttachedToWindow) return
        leaving = true
        animateTo(0f) {
            if (!host.isAttachedToWindow) return@animateTo
            removeFromShelf?.invoke() ?: dialog.dismiss()
            if (!activity.isDestroyed && !activity.isFinishing) action()
        }
    }

    fun requestCancel() {
        if (leaving || !canClose || !host.isAttachedToWindow) return
        leaving = true
        animateTo(0f) {
            if (host.isAttachedToWindow) removeFromShelf?.invoke() ?: dialog.cancel()
        }
    }

    fun dismissImmediate() {
        if (leaving || !host.isAttachedToWindow) return
        leaving = true
        stopMotion()
        removeFromShelf?.invoke() ?: dialog.dismiss()
    }

    override fun onDestroy(owner: LifecycleOwner) {
        removeFromShelf?.invoke() ?: dialog.dismiss()
    }

    @RequiresApi(33)
    private fun registerBack(
        dispatcher: OnBackInvokedDispatcher, priority: Int = OnBackInvokedDispatcher.PRIORITY_DEFAULT,
    ) {
        val callback = if (Build.VERSION.SDK_INT >= 34 && fluid) predictiveCallback()
            else OnBackInvokedCallback { requestCancel() }
        dispatcher.registerOnBackInvokedCallback(priority, callback)
        unregister = { dispatcher.unregisterOnBackInvokedCallback(callback) }
    }

    @RequiresApi(34)
    private fun predictiveCallback() = object : OnBackAnimationCallback {
        private var start = 1f
        override fun onBackStarted(backEvent: BackEvent) {
            if (leaving) return
            stopMotion()
            start = progress
            (panel as? ShelfAddMenu)?.begin()
        }
        override fun onBackProgressed(backEvent: BackEvent) {
            if (leaving) return
            val addMenu = panel as? ShelfAddMenu
            if (addMenu != null) addMenu.preview(backEvent.progress)
            else render(start * OverlayMotion.predict(backEvent.progress, menu))
        }
        override fun onBackCancelled() {
            if (!leaving) animateTo(1f)
        }
        override fun onBackInvoked() = requestCancel()
    }

    private fun release() {
        removeFromShelf = null
        (activity as? LifecycleOwner)?.lifecycle?.removeObserver(this)
        coveredControl?.alpha = controlAlpha
        coveredControl = null
        unregister?.invoke()
        unregister = null
        stopMotion()
        if (!closedNotified) {
            closedNotified = true
            onClosed?.invoke()
        }
    }

    /** Drag the header only. Lists, sliders and text selection keep their native touch streams. */
    @SuppressLint("ClickableViewAccessibility")
    fun enableDrag(handle: View) {
        if (!canClose) return
        val slop = ViewConfiguration.get(activity).scaledTouchSlop
        var y = 0f
        var atDown = 1f
        var dragging = false
        var velocity: VelocityTracker? = null
        handle.setOnTouchListener { _, event ->
            if (leaving) return@setOnTouchListener true
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                velocity?.recycle()
                velocity = VelocityTracker.obtain()
                y = event.rawY
                atDown = progress
                dragging = false
            }
            val raw = MotionEvent.obtain(event)
            raw.offsetLocation(event.rawX - event.x, event.rawY - event.y)
            velocity?.addMovement(raw)
            raw.recycle()
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    val dy = event.rawY - y
                    if (!dragging && abs(dy) > slop) {
                        stopMotion()
                        dragging = true
                        atDown = progress
                    }
                    if (dragging) {
                        val p = atDown - dy / (host.height - panel.top).coerceAtLeast(1)
                        render(if (p > 1f) 1f + min(.035f, (p - 1f) * .12f) else p.coerceAtLeast(0f))
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    velocity?.computeCurrentVelocity(1000)
                    val speed = (velocity?.yVelocity ?: 0f) / density
                    velocity?.recycle()
                    velocity = null
                    if (dragging) {
                        if (event.actionMasked == MotionEvent.ACTION_UP &&
                            OverlayMotion.shouldDismiss(progress, speed)) requestCancel()
                        else animateTo(1f)
                    }
                }
            }
            true
        }
    }
}

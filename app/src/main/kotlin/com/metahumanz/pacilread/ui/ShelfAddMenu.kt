package com.metahumanz.pacilread.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ScrollView
import kotlin.math.roundToInt

/** A fixed hit area with a moving face, independently moving rows and the original add glyph. */
@SuppressLint("ViewConstructor") // Built only from a live anchor and its menu rows, never from XML.
internal class ShelfAddMenu(
    private val source: ShelfAddButton,
    private val scroll: ScrollView,
    private val options: ViewGroup,
    private val cancel: () -> Unit,
) : FrameLayout(source.context) {
    private val dp = resources.displayMetrics.density
    private val downAt = source.pressTime
    private val durationScale = if (Build.VERSION.SDK_INT >= 33) ValueAnimator.getDurationScale() else 1f
    private val glyph = View(context).apply {
        // Only the symbol travels. Cloning its sized LayerDrawable a second time
        // can apply the display density twice on devices with fractional density.
        background = (source.foreground as? LayerDrawable)?.getDrawable(0)?.constantState?.newDrawable()?.mutate()
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val clip = Path()
    private val hit = Rect()
    private val windowOrigin = IntArray(2)
    private var selected: View? = null
    private var motion: ShelfAddMotion? = null
    private var start: ShelfAddFrame? = null
    private var openingFrame = false
    var frame: ShelfAddFrame? = null
        private set

    init {
        clipChildren = false
        clipToPadding = false
        scroll.elevation = 0f
        addView(scroll, LayoutParams(-2, -2))
        val glyphSize = (22 * dp).toInt()
        addView(glyph, LayoutParams(glyphSize, glyphSize))
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                val f = frame ?: return
                outline.setRoundRect(
                    ((f.x - f.width / 2) * dp).roundToInt(), ((f.y - f.height / 2) * dp).roundToInt(),
                    ((f.x + f.width / 2) * dp).roundToInt(), ((f.y + f.height / 2) * dp).roundToInt(),
                    f.radius * dp,
                )
                outline.alpha = .57f * f.material
            }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        source.menu = this
        // The menu and the anchor are drawn by the same window in the same frame.
        source.alpha = 0f
    }

    override fun onDetachedFromWindow() {
        if (source.menu === this) {
            source.menu = null
            source.resetPress()
        }
        selected?.isPressed = false
        selected = null
        super.onDetachedFromWindow()
    }

    fun position(x: Float, y: Float, diameter: Float) {
        val geometry = ShelfAddMotion(width / dp, height / dp, x / dp, y / dp, diameter / dp)
        val settled = frame != null && frame == motion?.open(1f)
        motion = geometry
        // Installing the captured background can request another layout before
        // the first vsync. Never replace a live frame with a fully open menu.
        if (frame == null) showFrame(geometry.open(0f))
        else if (settled) showFrame(geometry.open(1f))
    }

    fun begin() { start = frame }

    fun animate(time: Float, opening: Boolean, returning: Boolean) {
        val geometry = motion ?: return
        val from = start ?: return
        openingFrame = opening
        showFrame(when {
            opening -> {
                val elapsed = if (downAt > 0) SystemClock.uptimeMillis() - downAt else 0L
                geometry.open(ShelfAddMotion.openingFraction(time, elapsed, durationScale))
            }
            returning -> from.toward(geometry.open(1f), OverlayMotion.opening(time, true).coerceAtMost(1f))
            else -> geometry.close(from, time)
        })
    }

    fun preview(progress: Float) {
        val geometry = motion ?: return
        val from = start ?: return
        // Keep the choices legible during a cancellable edge pull.
        val t = 1 - OverlayMotion.predict(progress, menu = true)
        showFrame(from.toward(geometry.open(0f), t).copy(blur = from.blur + 3 * t))
    }

    private fun showFrame(f: ShelfAddFrame) {
        frame = f
        elevation = 14 * dp * f.material
        invalidateOutline()
        clip.rewind()
        clip.addRoundRect(
            (f.x - f.width / 2) * dp, (f.y - f.height / 2) * dp,
            (f.x + f.width / 2) * dp, (f.y + f.height / 2) * dp,
            f.radius * dp, f.radius * dp, Path.Direction.CW,
        )
        val zoom = f.width * dp / width.coerceAtLeast(1)
        scroll.scaleX = zoom
        scroll.scaleY = zoom
        scroll.translationX = f.x * dp - width / 2f
        scroll.translationY = f.y * dp - height / 2f
        scroll.alpha = f.content
        glyph.translationX = f.buttonX * dp - glyph.width / 2f
        glyph.translationY = f.buttonY * dp - glyph.height / 2f
        glyph.scaleX = f.buttonRadius * 2 * dp / source.width.coerceAtLeast(1)
        glyph.scaleY = glyph.scaleX
        glyph.alpha = f.glyph
        if (Build.VERSION.SDK_INT >= 31) {
            fun blur(view: View, radius: Float) {
                if (view.alpha == 0f) return
                val r = radius * dp
                view.setRenderEffect(if (r < .3f) null else RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP))
            }
            blur(scroll, f.blur)
            blur(glyph, if (openingFrame) 4 * (1 - f.glyph) else 0f)
        }
        invalidate()
    }

    override fun drawChild(canvas: Canvas, child: View, drawingTime: Long): Boolean {
        if (child !== scroll) return super.drawChild(canvas, child, drawingTime)
        val count = canvas.save()
        canvas.clipPath(clip)
        val result = super.drawChild(canvas, child, drawingTime)
        canvas.restoreToCount(count)
        return result
    }

    fun carry(x: Float, y: Float, end: Boolean, cancelled: Boolean) {
        if (!isAttachedToWindow) return
        // MotionEvent uses screen coordinates. The popup root may be offset in split screen.
        rootView.getLocationOnScreen(windowOrigin)
        val localX = x.toInt() - windowOrigin[0]
        val localY = y.toInt() - windowOrigin[1]
        val row = if (cancelled) null else (0 until options.childCount).firstNotNullOfOrNull { i ->
            options.getChildAt(i).takeIf {
                it.isClickable && it.getGlobalVisibleRect(hit) && hit.contains(localX, localY)
            }
        }
        if (selected !== row) {
            selected?.isPressed = false
            row?.isPressed = true
            selected = row
        }
        if (end || cancelled) {
            selected?.isPressed = false
            selected = null
            if (!cancelled) {
                if (row != null) row.performClick() else cancel()
            }
        }
    }
}

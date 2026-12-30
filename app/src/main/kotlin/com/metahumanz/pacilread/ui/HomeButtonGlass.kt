package com.metahumanz.pacilread.ui

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.Drawable
import com.metahumanz.pacilread.theme.AppThemeTokens
import com.metahumanz.pacilread.theme.DynamicPaletteEngine
import kotlin.math.min

/** A shared translucent face for circular and capsule controls on the home surfaces. */
internal class HomeButtonGlass(
    tokens: AppThemeTokens,
    private val density: Float,
    fill: Int? = null,
) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dark = tokens.isDark
    private val coloured = fill != null
    private val tint = DynamicPaletteEngine.blend(tokens.appSurfaceRaised, tokens.liquidGlassBase, .26f)
    private val face = fill ?: DynamicPaletteEngine.withAlpha(
        DynamicPaletteEngine.blend(tint, if (dark) Color.WHITE else tokens.textPrimary,
            if (dark) .065f else .022f), (tokens.glassOpacityPercent * .008f).coerceIn(.4f, .86f),
    )
    private val pressed = if (coloured) DynamicPaletteEngine.blend(face, Color.WHITE, .14f)
        else if (dark) 0x47FFFFFF else 0xEFFFFFFF.toInt()
    private var stroke: Shader? = null
    private var reflection: Shader? = null
    private var opacity = 255
    private var active = false

    override fun isStateful() = true

    override fun onStateChange(state: IntArray): Boolean {
        val down = android.R.attr.state_pressed in state || android.R.attr.state_focused in state
        if (active == down) return false
        active = down
        invalidateSelf()
        return true
    }

    override fun onBoundsChange(bounds: Rect) {
        if (bounds.isEmpty) return
        // Measure the reflections across the short side so a wide action has the
        // same edge thickness as the add button beside it.
        val top = bounds.top.toFloat()
        val bottom = bounds.bottom.toFloat()
        val side = when {
            coloured -> 0x19000000
            dark -> 0x48FFFFFF
            else -> 0x42000000
        }
        val end = if (dark) 0x26FFFFFF else 0x16000000
        val bright = when {
            coloured -> 0x38FFFFFF
            dark -> 0x70FFFFFF
            else -> 0xF0FFFFFF.toInt()
        }
        stroke = LinearGradient(0f, top, 0f, bottom,
            intArrayOf(end, side, end), null, Shader.TileMode.CLAMP)
        reflection = LinearGradient(0f, top, 0f, bottom,
            intArrayOf(bright, 0x00FFFFFF, 0x00FFFFFF, bright),
            floatArrayOf(0f, .32f, .68f, 1f), Shader.TileMode.CLAMP)
    }

    override fun draw(canvas: Canvas) {
        val radius = min(bounds.width(), bounds.height()) * .5f
        fun capsule(d: Float) {
            canvas.drawRoundRect(bounds.left + d, bounds.top + d, bounds.right - d, bounds.bottom - d,
                radius - d, radius - d, paint)
        }
        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = if (active) pressed else face
        paint.alpha = Color.alpha(paint.color) * opacity / 255
        capsule(0f)
        paint.style = Paint.Style.STROKE
        paint.alpha = opacity
        paint.shader = stroke
        paint.strokeWidth = .62f * density
        capsule(paint.strokeWidth * .5f)
        paint.shader = reflection
        paint.strokeWidth = 1.22f * density
        capsule(1.2f * density)
    }

    override fun setAlpha(alpha: Int) { opacity = alpha; invalidateSelf() }
    override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter; invalidateSelf() }
    @Deprecated("Deprecated in Android")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

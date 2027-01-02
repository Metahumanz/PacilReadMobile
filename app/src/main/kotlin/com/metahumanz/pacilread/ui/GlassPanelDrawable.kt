package com.metahumanz.pacilread.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.Log
import android.view.View
import androidx.annotation.RequiresApi
import kotlin.math.min
import kotlin.math.sqrt

/** Draw the background only. The view still owns elevation, hit testing and all transitions. */
internal class GlassPanelDrawable(
    private val style: GlassPanelStyle,
    private val radiusDp: Float,
    private val tint: Int,
    private val dark: Boolean,
    private val ultra: Boolean,
    private val density: Float,
    private val width: Float,
    private val height: Float,
    private val capture: GlassPanelCapture,
    private val detailImage: Bitmap,
    private val hazeImage: Bitmap,
    accelerated: Boolean,
) : Drawable() {
    private val radius = radiusDp * density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val detail = scene(detailImage)
    private val haze = scene(hazeImage)
    private val shader = if (Build.VERSION.SDK_INT >= 33 && accelerated) makeShader() else null
    private var scale = 1f
    private var dx = 0f
    private var dy = 0f
    private var addFrame: ShelfAddFrame? = null

    // A toolbar can keep the same geometry while both input images change under it.
    fun refreshScene() {
        if (Build.VERSION.SDK_INT >= 33 && shader is RuntimeShader) {
            shader.setInputShader("detail", detail)
            shader.setInputShader("haze", haze)
        }
    }

    private fun scene(bitmap: Bitmap, depth: Float = 0f) =
        BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(Matrix().apply {
                setScale(capture.widthPx.toFloat() / bitmap.width, capture.heightPx.toFloat() / bitmap.height)
                postTranslate(-capture.inset.toFloat(), -capture.inset.toFloat())
                if (depth > 0f) {
                    postScale(width / (width - 2 * depth), height / (height - 2 * depth),
                        width / 2f, height / 2f)
                }
            })
        }

    @RequiresApi(33)
    private fun makeShader(): Shader? = try {
        RuntimeShader(GlassPanelShader.SOURCE).apply {
            GlassPanelShader.prepare(this, detail, haze, width, height, density, radiusDp, tint, style, dark, ultra)
            setFloatUniform("pose", 1f, 0f, 0f)
            setFloatUniform("plate", 0f, 0f, 0f, 0f)
            setFloatUniform("bubble", 0f, 0f, 0f, 0f)
            setFloatUniform("transition", 0f, 0f)
        }
    } catch (error: RuntimeException) {
        Log.w("PacilGlass", "Using Canvas panel", error)
        null
    }

    // Read the existing animation and predictive-back transforms. Never install another
    // touch listener, play a competing animator, or recapture the page on each frame.
    fun follow(panel: View, root: View) {
        if (panel is ShelfAddMenu) {
            val f = panel.frame ?: return
            if (addFrame === f) return
            addFrame = f
            if (Build.VERSION.SDK_INT >= 33 && shader is RuntimeShader) {
                shader.setFloatUniform("plate", f.x, f.y, f.width / 2, f.height / 2)
                shader.setFloatUniform("bubble", f.buttonX, f.buttonY, f.buttonRadius, f.join)
                shader.setFloatUniform("transition", f.radius, f.material)
            }
            invalidateSelf()
            return
        }
        if (Build.VERSION.SDK_INT < 33 || shader !is RuntimeShader) return
        val parentScale = if (root === panel) 1f else root.scaleX
        val s = panel.scaleX * parentScale
        val x = (panel.translationX + (1 - panel.scaleX) * (panel.pivotX - width / 2)) / density
        val y = (panel.translationY + (1 - panel.scaleY) * (panel.pivotY - height / 2)) / density
        if (scale == s && dx == x && dy == y) return
        scale = s
        dx = x
        dy = y
        shader.setFloatUniform("pose", s, x, y)
        invalidateSelf()
    }

    override fun draw(canvas: Canvas) {
        val f = addFrame
        if (f != null) {
            if (canvas.isHardwareAccelerated && shader != null) {
                paint.shader = shader
                val pad = f.join * .25f + 1f
                canvas.drawRect(
                    (minOf(f.x - f.width / 2, f.buttonX - f.buttonRadius) - pad) * density,
                    (minOf(f.y - f.height / 2, f.buttonY - f.buttonRadius) - pad) * density,
                    (maxOf(f.x + f.width / 2, f.buttonX + f.buttonRadius) + pad) * density,
                    (maxOf(f.y + f.height / 2, f.buttonY + f.buttonRadius) + pad) * density, paint,
                )
            } else {
                paint.shader = null
                paint.color = tint or android.graphics.Color.BLACK
                canvas.drawCircle(f.buttonX * density, f.buttonY * density, f.buttonRadius * density, paint)
                canvas.drawRoundRect(
                    (f.x - f.width / 2) * density, (f.y - f.height / 2) * density,
                    (f.x + f.width / 2) * density, (f.y + f.height / 2) * density,
                    f.radius * density, f.radius * density, paint,
                )
            }
            return
        }
        if (canvas.isHardwareAccelerated && shader != null) {
            paint.shader = shader
            canvas.drawRoundRect(0f, 0f, width, height, radius, radius, paint)
        } else {
            drawFallback(canvas)
        }
    }

    private val rim by lazy(LazyThreadSafetyMode.NONE) {
        LinearGradient(0f, 0f, width * .22f, height,
            intArrayOf(0xDFFFFFFF.toInt(), 0x20FFFFFF, 0x24000000, 0xAAFFFFFF.toInt()),
            floatArrayOf(0f, .28f, .65f, 1f), Shader.TileMode.CLAMP)
    }

    // Pre-Android 13: approximate a curved lens with concentric refracted samples.
    // Each band uses a different local transform of the same captured frame.
    private class Band(val inset: Float, val shader: BitmapShader, val alpha: Int)
    private val bandWidth = min(style.bevel * density, min(width, height) / 4) / 12f
    private val bands by lazy(LazyThreadSafetyMode.NONE) {
        val depth = min(60f * density, min(width, height) * .46f)
        Array(12) { index ->
            val rise = 1 - (index + .5f) / 12f
            val distance = depth * (1 - sqrt(1 - rise * rise))
            val source = if (style.softBevel) hazeImage else detailImage
            val strength = when (style) {
                GlassPanelStyle.MENU, GlassPanelStyle.DROPDOWN -> 58
                GlassPanelStyle.SHEET_FROSTED -> 68
                GlassPanelStyle.READER -> 76
                GlassPanelStyle.MENU_LIQUID -> 132
                GlassPanelStyle.SHEET_LIQUID -> 148
                GlassPanelStyle.READER_LIQUID -> 160
                else -> 175
            }
            Band((index + .5f) * bandWidth, scene(source, distance), (strength * rise * rise).toInt())
        }
    }

    private fun drawFallback(canvas: Canvas) {
        val a = paint.alpha
        paint.shader = haze
        canvas.drawRoundRect(0f, 0f, width, height, radius, radius, paint)
        if (style.haze < .97f) {
            paint.shader = detail
            paint.alpha = (a * (1f - style.haze)).toInt()
            canvas.drawRoundRect(0f, 0f, width, height, radius, radius, paint)
        }
        paint.shader = null
        paint.color = tint
        paint.alpha = (tint ushr 24) * a / 255
        canvas.drawRoundRect(0f, 0f, width, height, radius, radius, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = bandWidth + .5f
        for (band in bands) {
            val d = band.inset
            paint.shader = band.shader
            paint.alpha = band.alpha * a / 255
            canvas.drawRoundRect(d, d, width - d, height - d, radius - d, radius - d, paint)
        }
        // Fade the highlight inward and keep a thin contrasting contour on pale paper.
        paint.shader = rim
        stroke(canvas, 2.6f, 3.6f, a / 4)
        stroke(canvas, 1.1f, 1.4f, a)
        paint.shader = null
        paint.color = if (dark) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
        stroke(canvas, .24f, .48f, a / 4)
        paint.alpha = a
        paint.style = Paint.Style.FILL
    }

    private fun stroke(canvas: Canvas, offsetDp: Float, widthDp: Float, alpha: Int) {
        val d = offsetDp * density
        paint.strokeWidth = widthDp * density
        paint.alpha = alpha
        canvas.drawRoundRect(d, d, width - d, height - d, radius - d, radius - d, paint)
    }

    override fun getOutline(outline: Outline) {
        outline.setRoundRect(bounds, radius)
        outline.alpha = .48f
    }
    override fun setAlpha(alpha: Int) { paint.alpha = alpha; invalidateSelf() }
    override fun setColorFilter(filter: ColorFilter?) { paint.colorFilter = filter; invalidateSelf() }
    @Deprecated("Deprecated in Android")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

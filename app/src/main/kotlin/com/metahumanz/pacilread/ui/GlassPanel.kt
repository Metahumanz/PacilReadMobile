package com.metahumanz.pacilread.ui

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.ListView
import com.metahumanz.pacilread.R
import com.metahumanz.pacilread.theme.AppThemeConfig
import com.metahumanz.pacilread.theme.AppThemeTokens
import com.metahumanz.pacilread.theme.DynamicPaletteEngine
import kotlin.math.roundToInt

/** Render behind controls only. Only compact overlays use refraction. */
internal object GlassPanel {
    fun install(
        activity: Activity, panel: View, tokens: AppThemeTokens,
        style: GlassPanelStyle, underlay: View? = null,
        surfaceTint: Int? = null,
        backdropColor: Int? = null,
        isDarkOverride: Boolean? = null,
        alwaysEnable: Boolean = false,
        ultraOverride: Boolean? = null,
        opacityOverride: Int? = null,
    ) {
        remove(panel)
        if (!alwaysEnable && !tokens.glassPanelsEnabled) return
        val page = underlay ?: activity.findViewById<View>(R.id.page_container)
            ?: activity.findViewById<View>(R.id.settings_pages)
            ?: activity.findViewById<View>(android.R.id.content) ?: return
        // A live overlay shares its Activity window. Only draw the layer beneath it.
        var ancestor: View? = panel
        while (ancestor != null) {
            if (ancestor === page) return
            ancestor = ancestor.parent as? View
        }
        Binding(panel, page, tokens, style, surfaceTint, backdropColor, isDarkOverride, ultraOverride, opacityOverride).attach()
    }

    fun dropdown(activity: Activity, parent: ViewGroup, tokens: AppThemeTokens, anchor: View? = null) {
        // During width measurement Android can pass the spinner itself as the parent.
        if (parent !is ListView || parent.getTag(R.id.tag_dynamic_applied_signature) == tokens.signature) return
        parent.setTag(R.id.tag_dynamic_applied_signature, tokens.signature)
        val material = tokens.effectiveAppPopupMaterial
        if (!tokens.appModernPopupsEnabled || material == AppThemeConfig.MATERIAL_SOLID) {
            remove(parent)
            return
        }
        // Auto-complete may be over a separate sheet window.
        val sheet = anchor?.rootView?.takeIf { it.isAttachedToWindow && it !== activity.window.decorView }
        install(
            activity = activity,
            panel = parent,
            tokens = tokens,
            style = GlassPanelStyle.DROPDOWN,
            underlay = sheet,
            alwaysEnable = true,
            ultraOverride = material == AppThemeConfig.MATERIAL_LIQUID,
        )
    }

    fun remove(panel: View) {
        (panel.getTag(R.id.tag_glass_panel) as? Binding)?.remove()
    }

    // A reused popup can move without a layout or a change in dimensions.
    fun refresh(panel: View) {
        (panel.getTag(R.id.tag_glass_panel) as? Binding)?.schedule()
    }

    private class Binding(
        private val panel: View,
        private val page: View,
        private val tokens: AppThemeTokens,
        private val style: GlassPanelStyle,
        surfaceTint: Int?,
        backdropColor: Int?,
        isDarkOverride: Boolean?,
        ultraOverride: Boolean?,
        opacityOverride: Int?,
    ) : View.OnLayoutChangeListener, View.OnAttachStateChangeListener, ViewTreeObserver.OnPreDrawListener {
        private val density = panel.resources.displayMetrics.density
        private val radius = style.radius(tokens.cardRadiusDp)
        private val ultra = ultraOverride ?: (tokens.liquidGlassMode == AppThemeConfig.LIQUID_ULTRA)
        private val dark = isDarkOverride ?: tokens.isDark
        private val base = surfaceTint ?: if (style.isMenu)
            DynamicPaletteEngine.blend(tokens.appSurfaceRaised, tokens.liquidGlassBase, .12f)
        else tokens.liquidGlassBase
        private val fillBackdrop = backdropColor ?: tokens.appBackground
        private val tint = DynamicPaletteEngine.withAlpha(base,
            style.tintOpacity(dark, ultra, opacityOverride ?: tokens.glassOpacityPercent))
        private val original = panel.background
        private val clip = panel.clipToOutline
        private val blur = BackdropBlur()
        private val filter = Paint(Paint.FILTER_BITMAP_FLAG)
        private val position = IntArray(2)
        private val origin = IntArray(2)
        private var frame: Frame? = null
        private inner class Frame(val width: Int, val height: Int) {
            val capture = GlassPanelCapture(width, height, density, ultra, live = style == GlassPanelStyle.EDIT)
            val sharp = Bitmap.createBitmap(capture.detailWidth, capture.detailHeight, Bitmap.Config.ARGB_8888)
            val soft = Bitmap.createBitmap(capture.hazeWidth, capture.hazeHeight, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(sharp)
            val hazeCanvas = Canvas(soft)
            val target = Rect(0, 0, soft.width, soft.height)
            val blurRadius = (style.blur * density * soft.width / capture.widthPx).roundToInt().coerceAtLeast(1)
        }
        private var surface: GlassPanelDrawable? = null
        private var dirty = true
        fun attach() {
            panel.setTag(R.id.tag_glass_panel, this)
            panel.addOnLayoutChangeListener(this)
            panel.addOnAttachStateChangeListener(this)
            if (panel.isAttachedToWindow) onViewAttachedToWindow(panel)
        }

        override fun onViewAttachedToWindow(v: View) {
            v.viewTreeObserver.addOnPreDrawListener(this)
            schedule()
        }

        override fun onViewDetachedFromWindow(v: View) {
            v.viewTreeObserver.takeIf { it.isAlive }?.removeOnPreDrawListener(this)
        }

        fun schedule() {
            dirty = true
            if (panel.visibility == View.VISIBLE) panel.invalidate()
        }

        override fun onLayoutChange(v: View, l: Int, t: Int, r: Int, b: Int,
                                    oldL: Int, oldT: Int, oldR: Int, oldB: Int) {
            if (l != oldL || t != oldT || r != oldR || b != oldB) schedule()
        }

        override fun onPreDraw(): Boolean {
            if (!panel.isShown || panel.width <= 0 || panel.height <= 0) {
                dirty = true
                return true
            }
            if (dirty && page.isLaidOut) {
                dirty = false
                render()
            }
            surface?.follow(panel, panel.rootView)
            return true
        }

        fun remove() {
            if (panel.isAttachedToWindow) onViewDetachedFromWindow(panel)
            panel.removeOnLayoutChangeListener(this)
            panel.removeOnAttachStateChangeListener(this)
            if (panel.background === surface) panel.background = original
            panel.clipToOutline = clip
            panel.setTag(R.id.tag_glass_panel, null)
        }

        private fun render() {
            val w = panel.width
            val h = panel.height
            val buffer = frame?.takeIf { it.width == w && it.height == h } ?: Frame(w, h).also {
                frame = it
                surface = null
            }
            val capture = buffer.capture
            panel.getLocationOnScreen(position)
            page.getLocationOnScreen(origin)
            // Capture the resting frame, then offset the samples as the panel moves.
            val x = position[0] - origin[0] - panel.translationX - panel.pivotX * (1 - panel.scaleX)
            val y = position[1] - origin[1] - panel.translationY - panel.pivotY * (1 - panel.scaleY)
            val sharp = buffer.sharp
            val soft = buffer.soft
            val canvas = buffer.canvas
            canvas.drawColor(fillBackdrop)
            val save = canvas.save()
            try {
                canvas.scale(sharp.width.toFloat() / capture.widthPx, sharp.height.toFloat() / capture.heightPx)
                canvas.translate(capture.inset - x, capture.inset - y)
                page.draw(canvas)
            } catch (_: IllegalArgumentException) {
                // A hardware-only cover cannot be drawn into a software bitmap.
                panel.background = original ?: GradientDrawable().apply {
                    cornerRadius = radius * density
                    setColor(tint)
                    setStroke(1, DynamicPaletteEngine.withAlpha(
                        if (dark) 0xFFFFFFFF.toInt() else 0xFF000000.toInt(),
                        if (dark) .18f else .10f,
                    ))
                }
                surface = null
                return
            } finally {
                canvas.restoreToCount(save)
            }
            // Derive haze from the very same frame. Never blur the source of the refraction.
            buffer.hazeCanvas.drawBitmap(sharp, null, buffer.target, filter)
            blur.apply(soft, buffer.blurRadius)
            if (surface == null || panel.background !== surface) {
                surface = GlassPanelDrawable(style, radius, tint, dark, ultra, density,
                    w.toFloat(), h.toFloat(), capture, sharp, soft, panel.isHardwareAccelerated)
                panel.background = surface
                panel.clipToOutline = panel !is ShelfAddMenu
            } else {
                surface?.refreshScene()
            }
            panel.invalidate()
        }
    }
}

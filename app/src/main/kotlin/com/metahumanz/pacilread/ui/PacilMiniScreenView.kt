package com.metahumanz.pacilread.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.view.animation.DecelerateInterpolator
import com.metahumanz.pacilread.theme.AppThemeTokens
import com.metahumanz.pacilread.theme.DynamicPaletteEngine
import kotlin.math.min

/**
 * 代码级移植 FlClash `theme_preview.dart` 的 `MiniScreen` / `MiniSplitScreen` / `MiniScreenThumb`。
 *
 * 绘制 PacilRead 专属的 4 个微缩页面：
 * 0. 书架（双列封面卡片网格 + 导入卡片）
 * 1. 时长（阅读总时长卡片 + 柱状趋势）
 * 2. 书签（圆角行卡片列表）
 * 3. 设置（分组列表卡片）
 *
 * 支持三种使用形态：
 * - `MODE_INTERACTIVE`：顶部 `9:17` 可点击交互手机框（点击底栏 4 个位置播放真实滑动切页动画）；
 * - `MODE_THUMB`：列表行左侧 `44×30dp` 底部裁切缩略图（精准呈现悬浮/停靠、浅色/深色/纯黑、液态玻璃差异）；
 * - `MODE_SPLIT_THUMB`：复刻 FlClash `_DiagonalClipper` 左浅右深斜切缩略图（用于「自动」选项）。
 */
class PacilMiniScreenView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    enum class DisplayMode {
        INTERACTIVE,
        THUMB,
        SPLIT_THUMB,
    }

    private val density = context.resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val blurPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tempRect = RectF()
    private val clipPath = Path()
    private val outerClipPath = Path()
    private val splitPath = Path()
    private val linePath = Path()

    private var mode: DisplayMode = DisplayMode.INTERACTIVE
    private var tokens: AppThemeTokens? = null
    private var secondaryDarkTokens: AppThemeTokens? = null
    private var floatingBar: Boolean = true
    private var liquidGlass: Boolean = false
    private var selected: Int = 0
    private var previous: Int? = null
    private var progress: Float = 1f
    private var interactive: Boolean = false
    private var slideAnimator: ValueAnimator? = null
    private var lastBarRect = RectF()

    init {
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                val radiusDp = if (mode == DisplayMode.INTERACTIVE) 18f else 7f
                outline.setRoundRect(0, 0, view.width, view.height, radiusDp * density)
            }
        }
        clipToOutline = true
    }

    fun configureInteractive(tokens: AppThemeTokens, floatingBar: Boolean, liquidGlass: Boolean) {
        this.mode = DisplayMode.INTERACTIVE
        this.tokens = tokens
        this.secondaryDarkTokens = null
        this.floatingBar = floatingBar
        this.liquidGlass = liquidGlass
        this.interactive = true
        invalidateOutline()
        invalidate()
    }

    fun configureThumb(
        tokens: AppThemeTokens,
        floatingBar: Boolean,
        liquidGlass: Boolean,
        selectedPage: Int = 0,
    ) {
        this.mode = DisplayMode.THUMB
        this.tokens = tokens
        this.secondaryDarkTokens = null
        this.floatingBar = floatingBar
        this.liquidGlass = liquidGlass
        this.selected = selectedPage
        this.previous = null
        this.progress = 1f
        this.interactive = false
        invalidateOutline()
        invalidate()
    }

    fun configureSplitThumb(
        lightTokens: AppThemeTokens,
        darkTokens: AppThemeTokens,
        floatingBar: Boolean,
        liquidGlass: Boolean,
    ) {
        this.mode = DisplayMode.SPLIT_THUMB
        this.tokens = lightTokens
        this.secondaryDarkTokens = darkTokens
        this.floatingBar = floatingBar
        this.liquidGlass = liquidGlass
        this.selected = 0
        this.previous = null
        this.progress = 1f
        this.interactive = false
        invalidateOutline()
        invalidate()
    }

    fun selectPage(targetIndex: Int) {
        val next = ((targetIndex % DESTINATION_COUNT) + DESTINATION_COUNT) % DESTINATION_COUNT
        if (next == selected) return
        previous = selected
        selected = next
        slideAnimator?.cancel()
        slideAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 260L
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                progress = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!interactive) return super.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> return true
            MotionEvent.ACTION_UP -> {
                if (!lastBarRect.isEmpty && lastBarRect.contains(event.x, event.y)) {
                    val fraction = ((event.x - lastBarRect.left) / lastBarRect.width()).coerceIn(0f, 0.999f)
                    selectPage((fraction * DESTINATION_COUNT).toInt())
                } else {
                    selectPage(selected + 1)
                }
                performClick()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean = super.performClick()

    override fun onDetachedFromWindow() {
        slideAnimator?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val primaryTokens = tokens ?: return
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        when (mode) {
            DisplayMode.INTERACTIVE -> {
                drawFullScreen(canvas, primaryTokens, w, h)
            }
            DisplayMode.THUMB -> {
                drawBottomCroppedThumb(canvas, primaryTokens, w, h)
            }
            DisplayMode.SPLIT_THUMB -> {
                val darkTokens = secondaryDarkTokens ?: primaryTokens
                drawBottomCroppedThumb(canvas, primaryTokens, w, h)
                // 忠实复刻 FlClash _DiagonalClipper
                splitPath.reset()
                splitPath.moveTo(w * 0.70f, 0f)
                splitPath.lineTo(w, 0f)
                splitPath.lineTo(w, h)
                splitPath.lineTo(w * 0.30f, h)
                splitPath.close()
                canvas.save()
                canvas.clipPath(splitPath)
                drawBottomCroppedThumb(canvas, darkTokens, w, h)
                canvas.restore()
            }
        }

        // 外框微弱细描边，防止浅色预览在白底卡片上融化
        strokePaint.color = if (primaryTokens.isDark) 0x26FFFFFF else 0x1A000000
        strokePaint.strokeWidth = density * 0.8f
        val r = (if (mode == DisplayMode.INTERACTIVE) 18f else 7f) * density
        tempRect.set(strokePaint.strokeWidth / 2f, strokePaint.strokeWidth / 2f, w - strokePaint.strokeWidth / 2f, h - strokePaint.strokeWidth / 2f)
        canvas.drawRoundRect(tempRect, r, r, strokePaint)
    }

    private fun drawBottomCroppedThumb(canvas: Canvas, t: AppThemeTokens, viewW: Float, viewH: Float) {
        // 对标 FlClash MiniScreenThumb：96×128 画布底部裁切 66dp 区域等比缩放
        val screenW = 96f
        val screenH = 128f
        val scale = minOf(viewW / screenW, viewH / 54f)
        canvas.drawColor(t.appBackground)
        canvas.save()
        canvas.translate((viewW - screenW * scale) / 2f, viewH - screenH * scale)
        canvas.scale(scale, scale)
        drawFullScreen(canvas, t, screenW, screenH)
        canvas.restore()
    }

    private fun drawFullScreen(canvas: Canvas, t: AppThemeTokens, w: Float, h: Float) {
        val unit = w / 20f
        val margin = unit * 1.5f
        val barHeight = if (floatingBar) unit * 3.2f else unit * 3.6f
        val pageBottom = if (floatingBar) 0f else barHeight
        val barRect = if (floatingBar) {
            RectF(margin, h - margin - barHeight, w - margin, h - margin)
        } else {
            RectF(0f, h - barHeight, w, h)
        }
        if (mode == DisplayMode.INTERACTIVE) {
            lastBarRect.set(barRect)
        }

        // 页面底色与滑动切换内容
        drawPages(canvas, t, w, h, unit, margin, pageBottom, blur = null)

        // 底部导航栏（复刻 FlClash _paintGlassBar / floating / docked）
        val dockColor = if (t.isDark) t.surfaceContainerHigh else t.appSurface
        if (floatingBar && liquidGlass) {
            drawGlassBar(canvas, t, w, h, unit, margin, pageBottom, barRect)
        } else if (floatingBar) {
            val radius = barRect.height() / 2f
            paint.color = DynamicPaletteEngine.withAlpha(0xFF000000.toInt(), if (t.isDark) 0.30f else 0.10f)
            tempRect.set(barRect)
            tempRect.offset(0f, unit * 0.35f)
            canvas.drawRoundRect(tempRect, radius, radius, paint)
            paint.color = dockColor
            canvas.drawRoundRect(barRect, radius, radius, paint)
        } else {
            paint.color = dockColor
            canvas.drawRect(barRect, paint)
            strokePaint.color = t.border
            strokePaint.strokeWidth = unit * 0.12f
            canvas.drawLine(0f, barRect.top, w, barRect.top, strokePaint)
        }

        drawDestinations(canvas, t, barRect, unit)
    }

    private fun drawGlassBar(
        canvas: Canvas,
        t: AppThemeTokens,
        w: Float,
        h: Float,
        unit: Float,
        margin: Float,
        pageBottom: Float,
        barRect: RectF,
    ) {
        val radius = barRect.height() / 2f
        clipPath.reset()
        clipPath.addRoundRect(barRect, radius, radius, Path.Direction.CW)

        // 仅在外部绘制柔和阴影（EVEN_ODD 裁剪防污染玻璃内部）
        outerClipPath.reset()
        outerClipPath.fillType = Path.FillType.EVEN_ODD
        outerClipPath.addRect(0f, 0f, w, h, Path.Direction.CW)
        outerClipPath.addPath(clipPath)
        canvas.save()
        canvas.clipPath(outerClipPath)
        paint.color = DynamicPaletteEngine.withAlpha(0xFF000000.toInt(), if (t.isDark) 0.32f else 0.12f)
        tempRect.set(barRect)
        tempRect.offset(0f, unit * 0.35f)
        canvas.drawRoundRect(tempRect, radius, radius, paint)
        canvas.restore()

        // 内部模拟模糊背景穿透 + 玻璃染色 + 三段式对角镜面高光描边
        canvas.save()
        canvas.clipPath(clipPath)
        val mask = if (unit > 1f) BlurMaskFilter(unit * 0.45f, BlurMaskFilter.Blur.NORMAL) else null
        drawPages(canvas, t, w, h, unit, margin, pageBottom, blur = mask)
        paint.color = t.liquidGlassBase
        canvas.drawPath(clipPath, paint)

        val rimWidth = unit * 0.20f
        strokePaint.strokeWidth = rimWidth
        strokePaint.shader = LinearGradient(
            barRect.left, barRect.top, barRect.right, barRect.bottom,
            intArrayOf(t.liquidGlassRimTop, t.liquidGlassRimMid, t.liquidGlassRimBottom),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP,
        )
        tempRect.set(barRect)
        tempRect.inset(rimWidth / 2f, rimWidth / 2f)
        canvas.drawRoundRect(tempRect, radius - rimWidth / 2f, radius - rimWidth / 2f, strokePaint)
        strokePaint.shader = null
        canvas.restore()
    }

    private fun drawPages(
        canvas: Canvas,
        t: AppThemeTokens,
        w: Float,
        h: Float,
        unit: Float,
        margin: Float,
        pageBottom: Float,
        blur: BlurMaskFilter?,
    ) {
        val activePaint = if (blur != null) blurPaint.also { it.maskFilter = blur } else paint.also { it.maskFilter = null }
        activePaint.color = t.appBackground
        canvas.drawRect(0f, 0f, w, h, activePaint)

        canvas.save()
        canvas.clipRect(0f, 0f, w, h)
        val prev = previous
        if (prev == null || progress >= 0.999f) {
            drawPageContent(canvas, t, unit, margin, w, h, pageBottom, selected, 0f, activePaint)
        } else {
            val dir = if (prev > selected) -1f else 1f
            drawPageContent(canvas, t, unit, margin, w, h, pageBottom, prev, -dir * w * progress, activePaint)
            drawPageContent(canvas, t, unit, margin, w, h, pageBottom, selected, dir * w * (1f - progress), activePaint)
        }
        canvas.restore()
        blurPaint.maskFilter = null
    }

    private fun drawPageContent(
        canvas: Canvas,
        t: AppThemeTokens,
        unit: Float,
        margin: Float,
        w: Float,
        h: Float,
        pageBottom: Float,
        pageIdx: Int,
        offsetX: Float,
        p: Paint,
    ) {
        val left = offsetX + margin
        val top = margin
        val contentW = (w - margin * 2f) / unit
        val contentH = (h - margin - pageBottom) / unit
        if (contentW <= 0f || contentH <= 0f) return

        val cardColor = t.appSurface
        val insetColor = if (t.isDark) t.appSurfaceRaised else t.appSurfaceSecondary
        val textColor = DynamicPaletteEngine.withAlpha(t.textPrimary, 0.72f)
        val lineColor = DynamicPaletteEngine.withAlpha(t.textSecondary, 0.42f)
        val faintColor = DynamicPaletteEngine.withAlpha(t.textSecondary, 0.16f)

        // 顶部标题条
        p.color = textColor
        canvas.drawRoundRect(rect(left, top, unit, 0f, 0.6f, 6.2f, 1.2f), unit * 0.6f, unit * 0.6f, p)
        // 右上角主色小按钮
        p.color = t.primary
        canvas.drawRoundRect(rect(left, top, unit, contentW - 3.6f, 0.4f, 3.6f, 1.6f), unit * 0.8f, unit * 0.8f, p)

        val bodyTop = 2.9f
        when (pageIdx % DESTINATION_COUNT) {
            0 -> {
                // 书架：双列封面卡片网格（贴合 PacilRead 原生 bookshelf.jpg！）
                val gap = 0.8f
                val cardW = (contentW - gap) / 2f
                val cardH = 9.2f
                for (row in 0..2) {
                    val y = bodyTop + row * (cardH + gap)
                    for (col in 0..1) {
                        val x = col * (cardW + gap)
                        p.color = cardColor
                        canvas.drawRoundRect(rect(left, top, unit, x, y, cardW, cardH), unit * 1.1f, unit * 1.1f, p)
                        val isAdd = row == 0 && col == 1
                        p.color = if (isAdd) t.primaryContainer else t.primary
                        canvas.drawRoundRect(rect(left, top, unit, x + 0.6f, y + 0.6f, cardW - 1.2f, 5.6f), unit * 0.7f, unit * 0.7f, p)
                        p.color = if (isAdd) t.primary else DynamicPaletteEngine.withAlpha(0xFFFFFFFF.toInt(), 0.85f)
                        canvas.drawRoundRect(rect(left, top, unit, x + cardW * 0.32f, y + 2.7f, cardW * 0.36f, 1.2f), unit * 0.4f, unit * 0.4f, p)
                        p.color = textColor
                        canvas.drawRoundRect(rect(left, top, unit, x + 0.7f, y + 6.9f, cardW - 2.2f, 0.75f), unit * 0.35f, unit * 0.35f, p)
                        p.color = lineColor
                        canvas.drawRoundRect(rect(left, top, unit, x + 0.7f, y + 8.0f, cardW - 3.6f, 0.55f), unit * 0.28f, unit * 0.28f, p)
                    }
                }
            }
            1 -> {
                // 阅读时长：大卡 + 迷你柱图
                p.color = cardColor
                canvas.drawRoundRect(rect(left, top, unit, 0f, bodyTop, contentW, 6.2f), unit * 1.1f, unit * 1.1f, p)
                p.color = lineColor
                canvas.drawRoundRect(rect(left, top, unit, 1f, bodyTop + 1f, 4.5f, 0.7f), unit * 0.35f, unit * 0.35f, p)
                p.color = t.primary
                canvas.drawRoundRect(rect(left, top, unit, 1f, bodyTop + 2.4f, 6.5f, 1.5f), unit * 0.6f, unit * 0.6f, p)
                p.color = cardColor
                canvas.drawRoundRect(rect(left, top, unit, 0f, bodyTop + 7.0f, contentW, 7.6f), unit * 1.1f, unit * 1.1f, p)
                for (i in 0..5) {
                    val barH = listOf(2.4f, 4.2f, 3.0f, 5.1f, 3.8f, 4.6f)[i]
                    val bx = 1.4f + i * ((contentW - 2.8f) / 6f)
                    p.color = if (i == 3) t.primary else insetColor
                    canvas.drawRoundRect(rect(left, top, unit, bx, bodyTop + 13.6f - barH, 1.6f, barH), unit * 0.5f, unit * 0.5f, p)
                }
            }
            2 -> {
                // 书签：清爽圆角行列表
                for (i in 0..5) {
                    val y = bodyTop + i * 3.3f
                    p.color = cardColor
                    canvas.drawRoundRect(rect(left, top, unit, 0f, y, contentW, 2.7f), unit * 0.9f, unit * 0.9f, p)
                    p.color = t.primary
                    canvas.drawCircle(left + 1.4f * unit, top + (y + 1.35f) * unit, 0.45f * unit, p)
                    p.color = lineColor
                    canvas.drawRoundRect(rect(left, top, unit, 2.6f, y + 0.7f, 6.5f + (i % 3) * 1.8f, 0.6f), unit * 0.3f, unit * 0.3f, p)
                    p.color = faintColor
                    canvas.drawRoundRect(rect(left, top, unit, 2.6f, y + 1.65f, 8.2f, 0.45f), unit * 0.2f, unit * 0.2f, p)
                }
            }
            else -> {
                // 设置：分组卡片
                var y = bodyTop
                for (rows in intArrayOf(3, 5)) {
                    p.color = faintColor
                    canvas.drawRoundRect(rect(left, top, unit, 0.6f, y, 3.6f, 0.5f), unit * 0.25f, unit * 0.25f, p)
                    y += 1.1f
                    p.color = cardColor
                    canvas.drawRoundRect(rect(left, top, unit, 0f, y, contentW, rows * 2.5f), unit * 1.0f, unit * 1.0f, p)
                    for (r in 0 until rows) {
                        val ry = y + r * 2.5f
                        p.color = lineColor
                        canvas.drawCircle(left + 1.3f * unit, top + (ry + 1.25f) * unit, 0.42f * unit, p)
                        canvas.drawRoundRect(rect(left, top, unit, 2.5f, ry + 0.95f, 5.2f + (r % 2) * 2.4f, 0.6f), unit * 0.3f, unit * 0.3f, p)
                        if (r < rows - 1) {
                            p.color = faintColor
                            canvas.drawRect(rect(left, top, unit, 2.5f, ry + 2.45f, contentW - 3.3f, 0.08f), p)
                        }
                    }
                    y += rows * 2.5f + 1.2f
                }
            }
        }
    }

    private fun drawDestinations(canvas: Canvas, t: AppThemeTokens, barRect: RectF, unit: Float) {
        val cell = barRect.width() / DESTINATION_COUNT
        val indicatorColor = if (floatingBar && liquidGlass) {
            t.liquidGlassIndicatorFill
        } else {
            t.navActiveBg
        }
        for (i in 0 until DESTINATION_COUNT) {
            val cx = barRect.left + cell * i + cell / 2f
            val cy = barRect.centerY()
            val isSelected = i == selected
            if (isSelected) {
                if (floatingBar) {
                    tempRect.set(cx - (cell - unit * 0.5f) / 2f, barRect.top + unit * 0.3f, cx + (cell - unit * 0.5f) / 2f, barRect.bottom - unit * 0.3f)
                } else {
                    tempRect.set(cx - cell / 2f, barRect.top, cx + cell / 2f, barRect.bottom)
                }
                paint.color = indicatorColor
                val radius = if (floatingBar) tempRect.height() / 2f else unit * 0.65f
                canvas.drawRoundRect(tempRect, radius, radius, paint)
                if (!floatingBar) {
                    paint.color = t.primary
                    canvas.drawRect(tempRect.left, cy - unit * 0.65f, tempRect.left + unit * 0.22f, cy + unit * 0.65f, paint)
                }
            }
            val ink = if (isSelected) t.primary else DynamicPaletteEngine.withAlpha(t.textSecondary, 0.72f)
            paint.color = ink
            if (!floatingBar) {
                canvas.drawCircle(cx, cy, unit * 0.55f, paint)
                continue
            }
            canvas.drawCircle(cx, cy - unit * 0.4f, unit * 0.44f, paint)
            paint.color = if (isSelected) ink else DynamicPaletteEngine.withAlpha(ink, 0.55f)
            tempRect.set(cx - unit * 0.85f, cy + unit * 0.58f, cx + unit * 0.85f, cy + unit * 0.94f)
            canvas.drawRoundRect(tempRect, unit * 0.2f, unit * 0.2f, paint)
        }
        // suppress unused warning
        @Suppress("UNUSED_VARIABLE")
        val unused = min(barRect.width(), barRect.height())
    }

    private fun rect(left: Float, top: Float, unit: Float, x: Float, y: Float, w: Float, h: Float): RectF {
        tempRect.set(left + x * unit, top + y * unit, left + (x + w) * unit, top + (y + h) * unit)
        return tempRect
    }

    companion object {
        const val DESTINATION_COUNT = 4
    }
}

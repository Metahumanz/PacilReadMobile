package com.metahumanz.pacilread.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.os.SystemClock
import android.util.AttributeSet
import android.view.Choreographer
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.metahumanz.pacilread.R
import com.metahumanz.pacilread.theme.AppThemeConfig
import com.metahumanz.pacilread.theme.AppThemeTokens
import com.metahumanz.pacilread.theme.DynamicPaletteEngine
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 完整对标 `chen08209/prism_ui`（`navigation_dock.dart` + `liquid_glass.frag` + `lens_content.dart`）
 * 的首页导航栏。
 *
 * 严格解耦：
 * - 布局形态：`floatingNavBar`（`62dp` 悬浮胶囊 / `58dp` 全宽停靠实色底栏，停靠态永不穿玻璃）；
 * - 材质档位：`liquidGlassMode`（`none` / `standard` / `ultra`）。
 *
 * 核心光学与物理特性：
 * - API 33+ 优先使用移植自 `liquid_glass.frag` 的 AGSL `RuntimeShader`（斜面折射、28% 清晰 + 72% 宽雾、
 *   高饱和透光、背景亮度自适应对比度染色、法线驱动上下缘高光、浅色 0.67dp 外缘细暗线、触控光晕扩散）；
 * - 抬升水滴透镜：反向外折 + `ultra` 档红蓝色散 + 外部专属柔影（`EVEN_ODD` 裁剪）+ 透镜内子项放大 16%；
 * - 7 组阻尼弹簧（`lens` / `lift` / `swell` / `stretch` / `jelly` / `glow` / `glowSpread`）：
 *   按压膨胀、边缘橡皮筋拉伸、甩动惯性切页（100ms 投影）、加速拉伸/刹车压扁果冻形变、UIKit 规则延迟落位；
 * - API 31–32 自动降级为 `RenderEffect` 模糊 + Canvas 高光透镜；API 26–30 自动降级为宽雾采样 Bitmap + 高光透镜。
 */
class LiquidGlassNavBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : FrameLayout(context, attrs, defStyleAttr) {

    interface InteractionListener {
        fun onTabSelected(targetIndex: Int) {}
        fun onScrubPosition(position: Float)
        fun onScrubFinished(targetIndex: Int)
    }

    private val density = context.resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    // API 33+ AGSL 光学着色器（失败时自动置 null 走降级路径）
    private val agslShader: LiquidGlassAgslShader? = LiquidGlassAgslShader.tryCreate()

    // 双路背景捕获：清晰图（28% + 透镜折射采样）+ 宽雾图（72% + 5 点亮度采样）
    private var backdropSourceView: View? = null
    private var sharpBitmap: Bitmap? = null
    private var sharpCanvas: Canvas? = null
    private var hazeBitmap: Bitmap? = null
    private var hazeCanvas: Canvas? = null
    private var blurWorkPixels: IntArray = IntArray(0)
    private var blurTempPixels: IntArray = IntArray(0)
    private var behindLuma: Float = 0.92f
    private var lastBackdropCaptureMs = 0L
    private var backdropRefreshPosted = false
    private val backdropRefreshRunnable = Runnable {
        backdropRefreshPosted = false
        captureBackdropNow()
    }
    private val sourceLocation = IntArray(2)
    private val selfLocation = IntArray(2)

    // API 31-32 降级模糊视图（当 AGSL 不可用时启用）
    private val fallbackBlurImageView = ImageView(context).apply {
        scaleType = ImageView.ScaleType.FIT_XY
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        visibility = View.GONE
    }

    // 复用全部绘制对象，零 onDraw 分配
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shaderPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val lensShaderPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val outerLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val indicatorPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val indicatorStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val indicatorSheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val lensShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val barRect = RectF()
    private val lensRect = RectF()
    private val shadowRect = RectF()
    private val barClipPath = Path()
    private val lensClipPath = Path()
    private val outerClipPath = Path()

    private var tokens: AppThemeTokens? = null
    private var floatingBar = true
    private var liquidGlassMode = AppThemeConfig.LIQUID_STANDARD
    private var labelMode = AppThemeConfig.NAV_LABEL_BOTH
    private var itemCount = 4
    private var selectedIndex = 0
    private var pagerDragging = false

    // 7 组 prism_ui 阻尼弹簧
    private val lensSpring = DampedSpring(0f)
    private val liftSpring = DampedSpring(0f)
    private val swellSpring = DampedSpring(0f)
    private val stretchSpring = DampedSpring(0f)
    private val jellySpring = DampedSpring(0f, defaultRest = JELLY_REST)
    private val glowSpring = DampedSpring(0f)
    private val glowSpreadSpring = DampedSpring(0f)

    private var glowCenterX = 0f
    private var glowCenterY = 0f
    private var droppingLift = false

    // Choreographer 帧驱动（仅在任意弹簧未收敛时运行，静止零消耗）
    private var choreographerPosted = false
    private var lastFrameNanos = 0L
    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            choreographerPosted = false
            val dtSec = if (lastFrameNanos == 0L) {
                1f / 60f
            } else {
                ((frameTimeNanos - lastFrameNanos) / 1_000_000_000.0).toFloat().coerceIn(0f, 0.032f)
            }
            lastFrameNanos = frameTimeNanos

            val m1 = lensSpring.step(dtSec)
            updateJellyTarget()
            checkDropLift()
            val m2 = liftSpring.step(dtSec)
            val m3 = swellSpring.step(dtSec)
            val m4 = stretchSpring.step(dtSec)
            val m5 = jellySpring.step(dtSec)
            val m6 = glowSpring.step(dtSec)
            val m7 = glowSpreadSpring.step(dtSec)

            applySlotAppearance()
            invalidate()

            if (m1 || m2 || m3 || m4 || m5 || m6 || m7) {
                scheduleNextFrame()
            } else {
                lastFrameNanos = 0L
            }
        }
    }

    // 触摸交互状态
    private var scrubListener: InteractionListener? = null
    private var activePointerId = MotionEvent.INVALID_POINTER_ID
    private var touchDownX = 0f
    private var pressedIndex = -1
    private var dragging = false
    private var lastHapticIndex = -1
    private var velocityTracker: VelocityTracker? = null

    private var itemsRow: LinearLayout? = null
    private var slotContainers: List<View> = emptyList()
    private var slotIcons: List<ImageView> = emptyList()
    private var slotLabels: List<TextView> = emptyList()

    private var lastGradientWidth = -1
    private var lastGradientHeight = -1
    private var lastTokensSignature = ""
    private var isDrawingMagnified = false

    private val isGlassActive: Boolean
        get() = floatingBar && liquidGlassMode != AppThemeConfig.LIQUID_NONE

    private val isUltra: Boolean
        get() = isGlassActive && liquidGlassMode == AppThemeConfig.LIQUID_ULTRA

    private val useAgsl: Boolean
        get() = isGlassActive && agslShader != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    init {
        setWillNotDraw(false)
        // 关键：解除裁剪，让抬升水滴透镜、阴影和弹性膨胀自然突破底栏边界
        clipChildren = false
        clipToPadding = false
        clipToOutline = false
        addView(
            fallbackBlurImageView,
            0,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )
    }

    override fun onFinishInflate() {
        super.onFinishInflate()
        itemsRow = findViewById(R.id.liquid_nav_items_row)
    }

    fun bindBackdropSource(sourceView: View?) {
        backdropSourceView = sourceView
        requestBackdropRefresh()
    }

    fun setInteractionListener(listener: InteractionListener?) {
        scrubListener = listener
    }

    fun applyConfig(
        tokens: AppThemeTokens,
        visibleItemCount: Int,
        activeSlots: List<View>,
        activeIcons: List<ImageView>,
        activeLabels: List<TextView>,
    ) {
        this.tokens = tokens
        this.floatingBar = tokens.floatingNavBar
        this.liquidGlassMode = tokens.liquidGlassMode
        this.labelMode = tokens.liquidGlassNavLabelMode
        this.itemCount = max(1, visibleItemCount)
        this.slotContainers = activeSlots
        this.slotIcons = activeIcons
        this.slotLabels = activeLabels
        this.selectedIndex = selectedIndex.coerceIn(0, itemCount - 1)
        if (!dragging && !pagerDragging) {
            lensSpring.jumpTo(selectedIndex.toFloat())
        }

        applyModeGeometry()
        updateFallbackBlurLayer()
        applySlotAppearance()
        lastGradientHeight = -1
        invalidate()
        requestBackdropRefresh()
    }

    fun setScrollPosition(position: Float, draggingFromPager: Boolean) {
        val clamped = position.coerceIn(-0.22f, (itemCount - 1) + 0.22f)
        val wasPagerDragging = this.pagerDragging
        this.pagerDragging = draggingFromPager
        if (draggingFromPager) {
            lensSpring.jumpTo(clamped)
            selectedIndex = clamped.roundToInt().coerceIn(0, itemCount - 1)
            if (isGlassActive && !wasPagerDragging) {
                droppingLift = false
                liftSpring.springTo(0.65f, SpringSpec.LIFT)
                scheduleNextFrame()
            }
        } else {
            val targetIdx = clamped.roundToInt().coerceIn(0, itemCount - 1)
            selectedIndex = targetIdx
            if (wasPagerDragging) {
                lensSpring.springTo(targetIdx.toFloat(), SpringSpec.TRAVEL)
                if (isGlassActive) {
                    droppingLift = true
                    liftSpring.springTo(0f, SpringSpec.LIFT)
                }
                scheduleNextFrame()
            } else if (!dragging) {
                if (abs(lensSpring.target - targetIdx.toFloat()) > 1e-3f) {
                    lensSpring.springTo(targetIdx.toFloat(), SpringSpec.TRAVEL)
                    scheduleNextFrame()
                }
            }
        }
        applySlotAppearance()
        invalidate()
        if (isGlassActive) {
            requestBackdropRefresh(throttled = true)
        }
    }

    fun requestBackdropRefresh(throttled: Boolean = false) {
        if (!isGlassActive) {
            fallbackBlurImageView.visibility = View.GONE
            return
        }
        if (backdropSourceView == null || width <= 0 || height <= 0 || visibility != View.VISIBLE) return
        val now = SystemClock.uptimeMillis()
        val interval = if (isUltra) BACKDROP_ULTRA_INTERVAL_MS else BACKDROP_STANDARD_INTERVAL_MS
        if (throttled && now - lastBackdropCaptureMs < interval) {
            if (!backdropRefreshPosted) {
                backdropRefreshPosted = true
                postDelayed(backdropRefreshRunnable, interval)
            }
            return
        }
        if (!backdropRefreshPosted) {
            backdropRefreshPosted = true
            post(backdropRefreshRunnable)
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        lastGradientHeight = -1
        if (w != oldw || h != oldh) {
            recycleBackdropBitmaps()
            requestBackdropRefresh()
        }
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(backdropRefreshRunnable)
        backdropRefreshPosted = false
        if (choreographerPosted) {
            Choreographer.getInstance().removeFrameCallback(frameCallback)
            choreographerPosted = false
        }
        velocityTracker?.recycle()
        velocityTracker = null
        recycleBackdropBitmaps()
        super.onDetachedFromWindow()
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        // 悬浮态统一由本 View 接管原始指针，对齐 prism_ui：按下即刻膨胀抬升，无点击识别延迟
        if (floatingBar && itemCount >= 1) return true
        return super.onInterceptTouchEvent(event)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!floatingBar || itemCount < 1) return super.onTouchEvent(event)
        val listener = scrubListener ?: return super.onTouchEvent(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (activePointerId != MotionEvent.INVALID_POINTER_ID) return true
                activePointerId = event.getPointerId(0)
                touchDownX = event.x
                dragging = false
                droppingLift = false
                velocityTracker?.recycle()
                velocityTracker = VelocityTracker.obtain().apply { addMovement(event) }

                val idx = indexAtX(event.x)
                pressedIndex = idx
                lastHapticIndex = idx

                glowCenterX = event.x
                glowCenterY = event.y
                glowSpreadSpring.jumpTo(0f)
                glowSpring.springTo(1f, SpringSpec.GLOW_IN)
                swellSpring.springTo(1f, SpringSpec.PRESS)
                liftSpring.springTo(1f, SpringSpec.LIFT)
                lensSpring.springTo(idx.toFloat(), SpringSpec.TRAVEL)
                parent?.requestDisallowInterceptTouchEvent(true)
                scheduleNextFrame()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val pIdx = event.findPointerIndex(activePointerId)
                if (pIdx < 0) return true
                val curX = event.getX(pIdx)
                val curY = event.getY(pIdx)
                velocityTracker?.addMovement(event)
                glowCenterX = curX
                glowCenterY = curY

                if (!dragging && abs(curX - touchDownX) >= touchSlop) {
                    dragging = true
                }
                if (dragging) {
                    val overshoot = when {
                        curX < 0f -> curX
                        curX > width.toFloat() -> curX - width.toFloat()
                        else -> 0f
                    }
                    val pullLimit = min(width, height) * PULL_LIMIT_RATIO
                    stretchSpring.springTo(rubberBand(overshoot, pullLimit), SpringSpec.TRACK)

                    val rawPos = positionAtX(curX)
                    val clamped = rawPos.coerceIn(0f, (itemCount - 1).toFloat())
                    val rubberPos = when {
                        rawPos < 0f -> rubberBand(rawPos, OVERDRAG_LIMIT)
                        rawPos > (itemCount - 1).toFloat() -> (itemCount - 1) + rubberBand(rawPos - (itemCount - 1), OVERDRAG_LIMIT)
                        else -> rawPos
                    }
                    lensSpring.springTo(rubberPos, SpringSpec.FOLLOW)
                    listener.onScrubPosition(clamped)
                    val nearest = clamped.roundToInt().coerceIn(0, itemCount - 1)
                    if (nearest != lastHapticIndex) {
                        lastHapticIndex = nearest
                        pressedIndex = nearest
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                }
                scheduleNextFrame()
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val commit = event.actionMasked == MotionEvent.ACTION_UP
                val pIdx = event.findPointerIndex(activePointerId)
                val finalIdx = if (commit && dragging && pIdx >= 0) {
                    velocityTracker?.addMovement(event)
                    velocityTracker?.computeCurrentVelocity(1000)
                    val vx = velocityTracker?.getXVelocity(activePointerId) ?: 0f
                    flingTargetIndex(vx)
                } else {
                    pressedIndex.coerceIn(0, itemCount - 1)
                }

                velocityTracker?.recycle()
                velocityTracker = null
                activePointerId = MotionEvent.INVALID_POINTER_ID
                parent?.requestDisallowInterceptTouchEvent(false)

                val wasDragging = dragging
                dragging = false
                pressedIndex = -1
                droppingLift = true

                val target = if (commit) finalIdx else selectedIndex
                lensSpring.springTo(target.toFloat(), SpringSpec.TRAVEL)
                swellSpring.springTo(0f, SpringSpec.PRESS)
                stretchSpring.springTo(0f, SpringSpec.PRESS)
                glowSpring.springTo(0f, SpringSpec.GLOW_OUT)
                glowSpreadSpring.springTo(1f, SpringSpec.GLOW_OUT)
                checkDropLift()
                scheduleNextFrame()

                if (commit) {
                    selectedIndex = target
                    if (wasDragging) {
                        listener.onScrubFinished(target)
                    } else {
                        listener.onTabSelected(target)
                    }
                } else if (wasDragging) {
                    listener.onScrubFinished(selectedIndex)
                }
                return true
            }
        }
        return true
    }

    override fun dispatchDraw(canvas: Canvas) {
        val t = tokens ?: run {
            super.dispatchDraw(canvas)
            return
        }
        if (isDrawingMagnified) {
            // 正在为抬升透镜重绘放大后的子项，仅画 itemsRow 避免重复画玻璃与背景
            itemsRow?.let { row ->
                canvas.save()
                canvas.translate(row.left.toFloat(), row.top.toFloat())
                row.draw(canvas)
                canvas.restore()
            }
            return
        }

        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        ensureShaders(w, h, t)

        // 计算整条底栏按压膨胀（swell）与橡皮筋拉伸（stretch）变换
        val swellGrowth = if (floatingBar) {
            val maxGrowth = min(w * PRESS_GROWTH_RATIO, dpF(MAX_PRESS_GROWTH_DP))
            (maxGrowth / max(w, 1f)) * swellSpring.value
        } else {
            0f
        }
        val stretchPx = if (floatingBar) stretchSpring.value else 0f
        val scaleX = 1f + swellGrowth + (abs(stretchPx) / max(w, 1f)) * PULL_STRETCH_RATIO
        val scaleY = 1f + swellGrowth
        val barSave = canvas.save()
        if (floatingBar && (abs(scaleX - 1f) > 1e-4f || abs(scaleY - 1f) > 1e-4f || abs(stretchPx) > 0.1f)) {
            canvas.translate(stretchPx, 0f)
            canvas.scale(scaleX, scaleY, w * 0.5f, h * 0.5f)
        }

        when {
            !floatingBar -> drawDockedBar(canvas, w, h, t)
            !isGlassActive -> drawFloatingSolidBar(canvas, w, h, t)
            else -> drawFloatingGlassBar(canvas, w, h, t)
        }

        // 绘制子项（停靠/实色悬浮直接画，玻璃态下按压抬升时会额外绘制透镜放大层）
        super.dispatchDraw(canvas)

        // 抬升水滴透镜 + 内容放大 16%（复刻 prism_ui LensGlass & LensContent）
        if (isGlassActive && liftSpring.value > 0.01f) {
            drawLiftedLensOverlay(canvas, w, h, t, liftSpring.value.coerceIn(0f, 1f))
        }

        canvas.restoreToCount(barSave)
    }

    private fun drawDockedBar(canvas: Canvas, w: Float, h: Float, t: AppThemeTokens) {
        bodyPaint.color = t.appSurface
        canvas.drawRect(0f, 0f, w, h, bodyPaint)
        dividerPaint.color = t.border
        dividerPaint.strokeWidth = max(1f, density * 0.8f)
        canvas.drawLine(0f, 0.5f, w, 0.5f, dividerPaint)

        val innerPad = horizontalInnerPadding()
        val usableWidth = max(1f, w - innerPad * 2f)
        val cellWidth = usableWidth / itemCount
        val indWidth = min(cellWidth * 0.72f, dpF(64f))
        val indHeight = dpF(32f)
        val indCenterX = innerPad + (lensSpring.value.coerceIn(0f, (itemCount - 1).toFloat()) + 0.5f) * cellWidth
        val top = if (labelMode == AppThemeConfig.NAV_LABEL_ICONS) {
            (h - indHeight) / 2f
        } else {
            dpF(7f)
        }
        lensRect.set(indCenterX - indWidth / 2f, top, indCenterX + indWidth / 2f, top + indHeight)
        indicatorPaint.color = t.navActiveBg
        canvas.drawRoundRect(lensRect, indHeight / 2f, indHeight / 2f, indicatorPaint)
    }

    private fun drawFloatingSolidBar(canvas: Canvas, w: Float, h: Float, t: AppThemeTokens) {
        val radius = min(w, h) / 2f
        barRect.set(0f, 0f, w, h)
        // 外部柔和投影
        outerClipPath.reset()
        outerClipPath.fillType = Path.FillType.EVEN_ODD
        outerClipPath.addRect(-dpF(18f), -dpF(10f), w + dpF(18f), h + dpF(24f), Path.Direction.CW)
        outerClipPath.addRoundRect(barRect, radius, radius, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(outerClipPath)
        lensShadowPaint.color = DynamicPaletteEngine.withAlpha(0xFF000000.toInt(), if (t.isDark) 0.34f else 0.12f)
        shadowRect.set(barRect)
        shadowRect.offset(0f, dpF(5f))
        canvas.drawRoundRect(shadowRect, radius, radius, lensShadowPaint)
        canvas.restore()

        bodyPaint.color = t.surfaceContainerHigh
        canvas.drawRoundRect(barRect, radius, radius, bodyPaint)
        outerLinePaint.color = t.border
        outerLinePaint.strokeWidth = max(1f, density * 0.7f)
        canvas.drawRoundRect(barRect, radius, radius, outerLinePaint)

        computeLensRect(w, h, lift = 0f, out = lensRect)
        indicatorPaint.color = t.navActiveBg
        canvas.drawRoundRect(lensRect, lensRect.height() / 2f, lensRect.height() / 2f, indicatorPaint)
    }

    private fun drawFloatingGlassBar(canvas: Canvas, w: Float, h: Float, t: AppThemeTokens) {
        val radius = min(w, h) / 2f
        barRect.set(0f, 0f, w, h)
        val lift = liftSpring.value.coerceIn(0f, 1f)

        val glow = glowSpring.value.coerceIn(0f, 1f)
        val glowStrength = GLOW_PEAK * glow * glow
        val glowReachPx = dpF(GLOW_REACH_DP) * (1f + GLOW_GROWTH_RATIO * glowSpreadSpring.value.coerceIn(0f, 1f))

        val sharp = sharpBitmap
        val haze = hazeBitmap
        val agsl = agslShader
        val renderedWithAgsl = if (useAgsl && agsl != null && sharp != null && haze != null) {
            val tintScale = (t.liquidGlassTintStrength / 50f).coerceIn(0.45f, 1.5f)
            val barTint = if (t.isDark) t.surfaceContainerHigh else 0xFFF4F4F4.toInt()
            val runtimeShader = agsl.prepareBarShader(
                sharpBitmap = sharp,
                hazeBitmap = haze,
                viewWidth = w,
                viewHeight = h,
                density = density,
                isDark = t.isDark,
                tintColor = barTint,
                tintAlphaScale = tintScale,
                behindLuma = behindLuma,
                glowX = glowCenterX,
                glowY = glowCenterY,
                glowStrength = glowStrength,
                glowReachPx = glowReachPx,
            )
            if (runtimeShader != null) {
                shaderPaint.shader = runtimeShader
                canvas.drawRoundRect(barRect, radius, radius, shaderPaint)
                true
            } else {
                false
            }
        } else {
            false
        }

        if (!renderedWithAgsl) {
            // 降级路径（API 26–32 或 RuntimeShader 不可用）：宽雾底图 + 光学着色 + 上下缘高光
            barClipPath.reset()
            barClipPath.addRoundRect(barRect, radius, radius, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(barClipPath)
            if (haze != null && fallbackBlurImageView.visibility != View.VISIBLE) {
                canvas.drawBitmap(haze, null, barRect, null)
            }
            val glassAlpha = DynamicPaletteEngine.alpha(t.liquidGlassBase) / 255f
            val scale = if (isUltra) 0.78f else 0.86f
            bodyPaint.color = DynamicPaletteEngine.withAlpha(t.liquidGlassBase, (glassAlpha * scale).coerceIn(0.26f, 0.86f))
            canvas.drawRoundRect(barRect, radius, radius, bodyPaint)
            canvas.drawRoundRect(barRect, radius, radius, sheenPaint)

            if (glowStrength > 0.001f) {
                val glowColor = if (t.isDark) 0xFFFFFFFF.toInt() else t.primary
                glowPaint.shader = RadialGradient(
                    glowCenterX,
                    glowCenterY,
                    max(glowReachPx, dpF(28f)),
                    DynamicPaletteEngine.withAlpha(glowColor, glowStrength * 2.4f),
                    0x00FFFFFF,
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRoundRect(barRect, radius, radius, glowPaint)
            }
            canvas.restore()

            val rimStroke = max(1f, density * (if (isUltra) 1.25f else 1.0f))
            rimPaint.strokeWidth = rimStroke
            val inset = rimStroke / 2f
            shadowRect.set(inset, inset, w - inset, h - inset)
            canvas.drawRoundRect(shadowRect, radius - inset, radius - inset, rimPaint)
            if (DynamicPaletteEngine.alpha(t.liquidGlassOuterLine) > 0) {
                val lineW = max(1f, density * 0.67f)
                outerLinePaint.color = t.liquidGlassOuterLine
                outerLinePaint.strokeWidth = lineW
                shadowRect.set(lineW / 2f, lineW / 2f, w - lineW / 2f, h - lineW / 2f)
                canvas.drawRoundRect(shadowRect, radius - lineW / 2f, radius - lineW / 2f, outerLinePaint)
            }
        }

        // 静息指示器：随着透镜抬升渐隐为透明水滴玻璃
        if (lift < 0.99f) {
            computeLensRect(w, h, lift = lift, out = lensRect)
            val restAlphaFactor = 1f - lift
            val baseColor = t.liquidGlassIndicatorFill
            val fillA = (DynamicPaletteEngine.alpha(baseColor) / 255f) * restAlphaFactor
            indicatorPaint.color = DynamicPaletteEngine.withAlpha(baseColor, fillA)
            canvas.drawRoundRect(lensRect, lensRect.height() / 2f, lensRect.height() / 2f, indicatorPaint)
        }
    }

    private fun drawLiftedLensOverlay(
        canvas: Canvas,
        w: Float,
        h: Float,
        t: AppThemeTokens,
        lift: Float,
    ) {
        computeLensRect(w, h, lift = lift, out = lensRect)
        val indRadius = lensRect.height() / 2f

        // 1. 仅在透镜外部绘制柔和底影（EVEN_ODD 裁剪防污染透明玻璃内部）
        outerClipPath.reset()
        outerClipPath.fillType = Path.FillType.EVEN_ODD
        outerClipPath.addRect(-dpF(24f), -dpF(20f), w + dpF(24f), h + dpF(28f), Path.Direction.CW)
        outerClipPath.addRoundRect(lensRect, indRadius, indRadius, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(outerClipPath)
        val shadowAlpha = (if (t.isDark) 0.34f else 0.14f) * lift
        lensShadowPaint.color = DynamicPaletteEngine.withAlpha(0xFF000000.toInt(), shadowAlpha)
        shadowRect.set(lensRect)
        shadowRect.offset(0f, dpF(8f) * lift)
        canvas.drawRoundRect(shadowRect, indRadius, indRadius, lensShadowPaint)
        canvas.restore()

        // 2. 透镜内图标文字 16% 放大（对齐 prism_ui LensContent）
        val magnify = 1f + LENS_MAGNIFY_RATIO * lift
        lensClipPath.reset()
        lensClipPath.addRoundRect(lensRect, indRadius, indRadius, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(lensClipPath)
        canvas.scale(magnify, magnify, lensRect.centerX(), lensRect.centerY())
        isDrawingMagnified = true
        dispatchDraw(canvas)
        isDrawingMagnified = false
        canvas.restore()

        // 3. 透镜光学边缘层（API 33+ 使用反向外折 + ultra 红蓝色散着色器）
        val sharp = sharpBitmap
        val agsl = agslShader
        val renderedLensAgsl = if (useAgsl && agsl != null && agsl.isLensReady && sharp != null) {
            val runtimeShader = agsl.prepareLensShader(
                sharpBitmap = sharp,
                sharpOffsetX = 0f,
                sharpOffsetY = 0f,
                sharpScaleX = w / sharp.width.coerceAtLeast(1).toFloat(),
                sharpScaleY = h / sharp.height.coerceAtLeast(1).toFloat(),
                lensLeft = lensRect.left,
                lensTop = lensRect.top,
                lensWidth = lensRect.width(),
                lensHeight = lensRect.height(),
                density = density,
                isDark = t.isDark,
                ultra = isUltra,
                liftAmount = lift * 0.6f,
            )
            if (runtimeShader != null) {
                lensShaderPaint.shader = runtimeShader
                lensShaderPaint.alpha = (255f * (0.48f * lift)).roundToInt().coerceIn(0, 200)
                canvas.drawRoundRect(lensRect, indRadius, indRadius, lensShaderPaint)
                true
            } else {
                false
            }
        } else {
            false
        }

        if (!renderedLensAgsl) {
            indicatorSheenPaint.shader = LinearGradient(
                0f, lensRect.top, 0f, lensRect.bottom,
                DynamicPaletteEngine.withAlpha(0xFFFFFFFF.toInt(), (if (t.isDark) 0.24f else 0.56f) * lift),
                0x00FFFFFF,
                Shader.TileMode.CLAMP,
            )
            canvas.drawRoundRect(lensRect, indRadius, indRadius, indicatorSheenPaint)
        }

        // 透镜清晰高光细环（ultra 稍亮）
        indicatorStrokePaint.strokeWidth = max(1f, density * (if (isUltra) 1.15f else 0.9f))
        indicatorStrokePaint.color = DynamicPaletteEngine.withAlpha(
            if (t.isDark) 0xFFFFFFFF.toInt() else 0xFFFFFFFF.toInt(),
            (if (t.isDark) 0.42f else 0.72f) * lift,
        )
        canvas.drawRoundRect(lensRect, indRadius, indRadius, indicatorStrokePaint)
    }

    private fun computeLensRect(barWidth: Float, barHeight: Float, lift: Float, out: RectF) {
        val innerPad = horizontalInnerPadding()
        val usableWidth = max(1f, barWidth - innerPad * 2f)
        val cellWidth = usableWidth / itemCount
        val stretch = jellySpring.value
        val growth = dpF(LENS_GROWTH_DP) * 2f * lift
        val lensBaseWidth = cellWidth + dpF(4f)
        val w = (lensBaseWidth + growth) * (1f + stretch)
        val h = (barHeight - innerPad * 2f + growth) * (1f - stretch * JELLY_ASPECT)
        val pos = lensSpring.value.coerceIn(-OVERDRAG_LIMIT, (itemCount - 1) + OVERDRAG_LIMIT)
        val centerX = innerPad + (pos + 0.5f) * cellWidth
        out.set(
            centerX - w * 0.5f,
            (barHeight - h) * 0.5f,
            centerX + w * 0.5f,
            (barHeight + h) * 0.5f,
        )
    }

    private fun updateJellyTarget() {
        val v = lensSpring.velocity
        val braking = max(0f, -lensSpring.acceleration * if (v >= 0f) 1f else -1f)
        val target = JELLY_STRETCH * saturate(abs(v) / JELLY_SPEED) -
            JELLY_SQUASH * saturate(braking / JELLY_BRAKE)
        if (abs(target - jellySpring.target) > 1e-4f) {
            jellySpring.springTo(target, SpringSpec.JELLY)
        }
    }

    private fun checkDropLift() {
        if (!droppingLift || activePointerId != MotionEvent.INVALID_POINTER_ID) return
        if (liftSpring.value < LIFT_SNAP) return
        if (abs(lensSpring.target - lensSpring.value) > LIFT_RELEASE) return
        droppingLift = false
        liftSpring.springTo(0f, SpringSpec.LIFT)
    }

    private fun flingTargetIndex(velocityXPxPerSec: Float): Int {
        val current = pressedIndex.coerceIn(0, itemCount - 1)
        val innerPad = horizontalInnerPadding()
        val cellWidth = max(1f, (width - innerPad * 2f) / itemCount)
        val lead = (velocityXPxPerSec / cellWidth) * FLING_PROJECTION_SEC
        return (lensSpring.target + lead)
            .roundToInt()
            .coerceIn(current - 1, current + 1)
            .coerceIn(0, itemCount - 1)
    }

    private fun positionAtX(x: Float): Float {
        val innerPad = horizontalInnerPadding()
        val usableWidth = max(1f, width - innerPad * 2f)
        val cellWidth = usableWidth / itemCount
        return ((x - innerPad) / cellWidth) - 0.5f
    }

    private fun indexAtX(x: Float): Int {
        val innerPad = horizontalInnerPadding()
        val usableWidth = max(1f, width - innerPad * 2f)
        val cellWidth = usableWidth / itemCount
        return ((x - innerPad) / cellWidth).toInt().coerceIn(0, itemCount - 1)
    }

    private fun rubberBand(overshoot: Float, limit: Float): Float {
        if (limit <= 0f) return 0f
        val pull = 1f - 1f / (abs(overshoot) * 0.55f / limit + 1f)
        return limit * pull * if (overshoot >= 0f) 1f else -1f
    }

    private fun saturate(value: Float): Float =
        1f - 2f / (exp((2f * value.coerceIn(0f, 8f)).toDouble()).toFloat() + 1f)

    private fun scheduleNextFrame() {
        if (choreographerPosted) return
        choreographerPosted = true
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    private fun applyModeGeometry() {
        val t = tokens ?: return
        val params = layoutParams as? MarginLayoutParams
        if (params != null) {
            if (floatingBar) {
                params.leftMargin = dp(21)
                params.rightMargin = dp(21)
                params.bottomMargin = dp(14)
                params.height = dp(62)
            } else {
                params.leftMargin = 0
                params.rightMargin = 0
                params.bottomMargin = 0
                params.height = dp(58)
            }
            layoutParams = params
        }
        // 使用自绘 EVEN_ODD 外阴影，避免系统 outline 阴影被玻璃半透污染
        elevation = if (!floatingBar && !t.isPureBlack) dp(2).toFloat() else 0f
        val rowPad = dp(4)
        itemsRow?.setPadding(rowPad, rowPad, rowPad, rowPad)
        background = null
    }

    private fun updateFallbackBlurLayer() {
        // AGSL 启用时直接由 shader 绘制清晰+宽雾混合；仅在 API 31–32 降级启用 ImageView RenderEffect
        if (isGlassActive && !useAgsl && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            fallbackBlurImageView.visibility = View.VISIBLE
            val radius = if (isUltra) 18f else 22f
            fallbackBlurImageView.setRenderEffect(
                RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP),
            )
            fallbackBlurImageView.clipToOutline = true
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                fallbackBlurImageView.setRenderEffect(null)
            }
            fallbackBlurImageView.visibility = View.GONE
        }
    }

    private fun applySlotAppearance() {
        val t = tokens ?: return
        val showIcon = labelMode != AppThemeConfig.NAV_LABEL_TEXT
        val showLabel = labelMode != AppThemeConfig.NAV_LABEL_ICONS
        val pos = lensSpring.value
        for (index in slotContainers.indices) {
            val distance = abs(pos - index).coerceIn(0f, 1f)
            val focus = 1f - distance
            val color = DynamicPaletteEngine.blend(t.navTextIdle, t.navTextActive, focus)
            val icon = slotIcons.getOrNull(index)
            val label = slotLabels.getOrNull(index)
            slotContainers[index].background = null
            icon?.apply {
                visibility = if (showIcon) View.VISIBLE else View.GONE
                setColorFilter(color)
            }
            label?.apply {
                visibility = if (showLabel) View.VISIBLE else View.GONE
                setTextColor(color)
                textSize = if (showIcon) 10f else 13f
            }
        }
    }

    private fun ensureShaders(width: Float, height: Float, t: AppThemeTokens) {
        val hInt = height.roundToInt()
        val wInt = width.roundToInt()
        if (lastGradientHeight == hInt && lastGradientWidth == wInt && lastTokensSignature == t.signature) return
        lastGradientHeight = hInt
        lastGradientWidth = wInt
        lastTokensSignature = t.signature
        sheenPaint.shader = LinearGradient(
            0f, 0f, 0f, height * 0.56f,
            t.liquidGlassSheenTop,
            0x00FFFFFF,
            Shader.TileMode.CLAMP,
        )
        rimPaint.shader = LinearGradient(
            0f, 0f, width, height,
            intArrayOf(t.liquidGlassRimTop, t.liquidGlassRimMid, t.liquidGlassRimBottom),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP,
        )
    }

    private fun captureBackdropNow() {
        if (!isGlassActive) return
        val source = backdropSourceView ?: return
        if (source.width <= 0 || source.height <= 0 || width <= 0 || height <= 0 || visibility != View.VISIBLE) return

        val sharpDownsample = if (isUltra) SHARP_ULTRA_DOWNSAMPLE else SHARP_STANDARD_DOWNSAMPLE
        val sharpW = max(16, width / sharpDownsample)
        val sharpH = max(8, height / sharpDownsample)
        var sBmp = sharpBitmap
        var sCvs = sharpCanvas
        if (sBmp == null || sCvs == null || sBmp.width != sharpW || sBmp.height != sharpH) {
            sBmp?.recycle()
            sBmp = Bitmap.createBitmap(sharpW, sharpH, Bitmap.Config.ARGB_8888)
            sCvs = Canvas(sBmp)
            sharpBitmap = sBmp
            sharpCanvas = sCvs
        }

        val hazeW = max(16, width / HAZE_DOWNSAMPLE)
        val hazeH = max(8, height / HAZE_DOWNSAMPLE)
        var hBmp = hazeBitmap
        var hCvs = hazeCanvas
        if (hBmp == null || hCvs == null || hBmp.width != hazeW || hBmp.height != hazeH) {
            hBmp?.recycle()
            hBmp = Bitmap.createBitmap(hazeW, hazeH, Bitmap.Config.ARGB_8888)
            hCvs = Canvas(hBmp)
            hazeBitmap = hBmp
            hazeCanvas = hCvs
        }

        source.getLocationOnScreen(sourceLocation)
        getLocationOnScreen(selfLocation)
        val offsetX = (sourceLocation[0] - selfLocation[0]).toFloat()
        val offsetY = (sourceLocation[1] - selfLocation[1]).toFloat()

        try {
            sCvs.drawColor(tokens?.appBackground ?: 0xFFFFFFFF.toInt())
            val saveCount = sCvs.save()
            val invScale = 1f / sharpDownsample.toFloat()
            sCvs.scale(invScale, invScale)
            sCvs.translate(offsetX, offsetY)
            source.draw(sCvs)
            sCvs.restoreToCount(saveCount)

            // 由清晰图缩小至 1/6 并执行 2 遍快速 Box Blur 模拟 prism_ui 15.6dp 宽雾
            hCvs.drawBitmap(sBmp, null, android.graphics.Rect(0, 0, hazeW, hazeH), null)
            applyFastBoxBlur(hBmp, radius = 3)
            behindLuma = sampleFivePointLuma(hBmp)

            if (!useAgsl && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                fallbackBlurImageView.setImageBitmap(hBmp)
                fallbackBlurImageView.invalidate()
            }
            lastBackdropCaptureMs = SystemClock.uptimeMillis()
            invalidate()
        } catch (_: Throwable) {
            fallbackBlurImageView.visibility = View.GONE
        }
    }

    /**
     * 快速可分离两遍水平+垂直均值模糊，仅作用于 1/6 降采样小图（~160×28px），单次耗时 < 0.2ms。
     */
    private fun applyFastBoxBlur(bitmap: Bitmap, radius: Int) {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 3 || h < 3 || radius < 1) return
        val total = w * h
        if (blurWorkPixels.size < total) {
            blurWorkPixels = IntArray(total)
            blurTempPixels = IntArray(total)
        }
        val src = blurWorkPixels
        val tmp = blurTempPixels
        bitmap.getPixels(src, 0, w, 0, 0, w, h)
        repeat(2) {
            // 水平
            for (y in 0 until h) {
                val rowOff = y * w
                for (x in 0 until w) {
                    var r = 0
                    var g = 0
                    var b = 0
                    var count = 0
                    val x0 = max(0, x - radius)
                    val x1 = min(w - 1, x + radius)
                    for (kx in x0..x1) {
                        val c = src[rowOff + kx]
                        r += (c ushr 16) and 0xFF
                        g += (c ushr 8) and 0xFF
                        b += c and 0xFF
                        count++
                    }
                    tmp[rowOff + x] = (0xFF shl 24) or ((r / count) shl 16) or ((g / count) shl 8) or (b / count)
                }
            }
            // 垂直
            for (x in 0 until w) {
                for (y in 0 until h) {
                    var r = 0
                    var g = 0
                    var b = 0
                    var count = 0
                    val y0 = max(0, y - radius)
                    val y1 = min(h - 1, y + radius)
                    for (ky in y0..y1) {
                        val c = tmp[ky * w + x]
                        r += (c ushr 16) and 0xFF
                        g += (c ushr 8) and 0xFF
                        b += c and 0xFF
                        count++
                    }
                    src[y * w + x] = (0xFF shl 24) or ((r / count) shl 16) or ((g / count) shl 8) or (b / count)
                }
            }
        }
        bitmap.setPixels(src, 0, w, 0, 0, w, h)
    }

    /**
     * 对齐 prism_ui shader 5 点亮度均值采样（中心 + 四象限）。
     */
    private fun sampleFivePointLuma(bmp: Bitmap): Float {
        val w = bmp.width
        val h = bmp.height
        val points = arrayOf(
            (w * 0.5f).toInt() to (h * 0.5f).toInt(),
            (w * 0.2f).toInt() to (h * 0.3f).toInt(),
            (w * 0.8f).toInt() to (h * 0.3f).toInt(),
            (w * 0.2f).toInt() to (h * 0.7f).toInt(),
            (w * 0.8f).toInt() to (h * 0.7f).toInt(),
        )
        var sum = 0f
        for ((px, py) in points) {
            val c = bmp.getPixel(px.coerceIn(0, w - 1), py.coerceIn(0, h - 1))
            val r = ((c ushr 16) and 0xFF) / 255f
            val g = ((c ushr 8) and 0xFF) / 255f
            val b = (c and 0xFF) / 255f
            sum += 0.2126f * r + 0.7152f * g + 0.0722f * b
        }
        return (sum / points.size).coerceIn(0f, 1f)
    }

    private fun recycleBackdropBitmaps() {
        fallbackBlurImageView.setImageBitmap(null)
        sharpBitmap?.recycle()
        sharpBitmap = null
        sharpCanvas = null
        hazeBitmap?.recycle()
        hazeBitmap = null
        hazeCanvas = null
    }

    private fun horizontalInnerPadding(): Float = dpF(4f)
    private fun dp(value: Int): Int = (density * value).roundToInt()
    private fun dpF(value: Float): Float = density * value

    private companion object {
        const val SHARP_STANDARD_DOWNSAMPLE = 3
        const val SHARP_ULTRA_DOWNSAMPLE = 2
        const val HAZE_DOWNSAMPLE = 6
        const val BACKDROP_STANDARD_INTERVAL_MS = 40L
        const val BACKDROP_ULTRA_INTERVAL_MS = 28L

        // 直接对齐 prism_ui/lib/navigation_dock.dart 的物理常量
        const val PRESS_GROWTH_RATIO = 1f / 8f
        const val MAX_PRESS_GROWTH_DP = 16f
        const val LENS_GROWTH_DP = 8f
        const val LENS_MAGNIFY_RATIO = 0.16f
        const val LIFT_SNAP = 0.975f
        const val LIFT_RELEASE = 0.04f
        const val JELLY_SPEED = 3f
        const val JELLY_STRETCH = 0.20f
        const val JELLY_BRAKE = 25f
        const val JELLY_SQUASH = 0.15f
        const val JELLY_ASPECT = 1.4f
        const val JELLY_REST = 3e-3f
        const val GLOW_REACH_DP = 28f
        const val GLOW_GROWTH_RATIO = 3f
        const val GLOW_PEAK = 0.06f
        const val OVERDRAG_LIMIT = 0.35f
        const val PULL_LIMIT_RATIO = 7f / 32f
        const val PULL_STRETCH_RATIO = 0.5f
        const val FLING_PROJECTION_SEC = 0.10f
    }
}

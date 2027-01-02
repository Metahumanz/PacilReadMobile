package com.metahumanz.pacilread.reader.modern.dialog

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.Window
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.PathInterpolator
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.view.WindowCompat
import com.metahumanz.pacilread.R
import com.metahumanz.pacilread.reader.modern.ModernReaderActivity
import com.metahumanz.pacilread.reader.modern.ReaderRuntime
import com.metahumanz.pacilread.reader.modern.ReaderUiUtils
import com.metahumanz.pacilread.theme.AppThemeConfig
import com.metahumanz.pacilread.theme.AppThemeStylist
import com.metahumanz.pacilread.theme.DynamicPaletteEngine
import com.metahumanz.pacilread.theme.ThemeModeHelper
import com.metahumanz.pacilread.ui.GlassPanel
import com.metahumanz.pacilread.ui.GlassPanelStyle
import com.metahumanz.pacilread.ui.GlassUiHelper
import com.metahumanz.pacilread.ui.LaunchSourceTransition
import com.metahumanz.pacilread.ui.PredictiveDialogDismissController
import com.metahumanz.pacilread.ui.TransitionMotionModeHelper
import kotlin.math.max
import kotlin.math.roundToInt

class ReaderDialogSupport(
    private val activity: ModernReaderActivity,
    private val runtime: ReaderRuntime,
    private val ui: ReaderUiUtils,
) {
    private var nextDismissSource: LaunchSourceTransition.Source? = null

    fun buildSpinnerAdapter(items: Array<String>): ArrayAdapter<String> =
        ArrayAdapter(activity, R.layout.item_spinner_selected, items).apply {
            setDropDownViewResource(R.layout.item_spinner_dropdown)
        }

    fun buildDialogListAdapter(items: List<String>): ArrayAdapter<String> =
        object : ArrayAdapter<String>(activity, R.layout.item_dialog_list_row, android.R.id.text1, items) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View =
                super.getView(position, convertView, parent).also { view ->
                    view.findViewById<TextView>(android.R.id.text1).setTextColor(ui.themeColor(R.color.on_surface))
                }
        }

    fun setNextDismissSource(sourceView: View?) {
        nextDismissSource = LaunchSourceTransition.captureSource(sourceView)
    }

    fun setNextDismissSource(sourceBounds: Rect?) {
        nextDismissSource = sourceBounds?.let(LaunchSourceTransition::sourceFromBounds)
    }

    fun setNextDismissSource(source: LaunchSourceTransition.Source?) {
        nextDismissSource = source
    }

    fun showStyledDialog(dialog: AlertDialog, parentSheet: AlertDialog? = null, onClosed: () -> Unit = {}) {
        val tokens = ThemeModeHelper.resolveReaderTokens(activity)
        val useSheet = tokens.readerModernPopupsEnabled && parentSheet == null
        val restoreNavigation = activity.prepareDialogBackGesture()
        if (parentSheet == null) activity.setReaderControlsTemporarilyHidden(true)
        val sheet = parentSheet?.takeIf { it.isShowing }?.window
        // Keep the inner window centred while a back gesture reveals system bars.
        val showBars = sheet != null && Build.VERSION.SDK_INT >= 34 &&
            TransitionMotionModeHelper.isFluidMode(runtime.settingsStore)
        if (showBars) applySystemBarsVisibility(sheet, true)
        val animStyle = if (useSheet) R.style.ReaderSheetDialogAnimation else R.style.ReaderPopDialogAnimation
        val window = showDialogWithAnimation(dialog, animStyle)
        window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        window?.setBackgroundDrawableResource(android.R.color.transparent)
        window?.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window?.setDimAmount(if (tokens.isDark) 0.42f else 0.24f)
        if (useSheet && window != null) {
            val dm = activity.resources.displayMetrics
            val maxWidth = minOf(dm.widthPixels - ui.dp(16), ui.dp(560))
            val navInset = resolveBottomSystemBarInset()
            window.setGravity(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
            window.setLayout(maxWidth, ViewGroup.LayoutParams.WRAP_CONTENT)
            window.attributes = window.attributes.apply {
                y = navInset + ui.dp(8)
            }
        }
        val content = dialog.findViewById<View>(android.R.id.content)
        consumeNextDismissSource()
        val registration = installPredictiveDismiss(dialog, window, dismissSource = null, bottomSheet = useSheet)
        AppThemeStylist.applyToDialog(activity, content, forReader = true)
        val primaryButtonIds = intArrayOf(
            R.id.bookmark_button_add,
            R.id.search_button_go,
            R.id.rules_button_add,
            R.id.auto_page_button_toggle,
        )
        for (btnId in primaryButtonIds) {
            val btn = content?.findViewById<Button>(btnId) ?: continue
            AppThemeStylist.styleActionButton(activity, btn, AppThemeStylist.ROLE_PRIMARY_BUTTON, tokens)
        }
        val samePolarity = activity.isReaderMenuDarkSurface() == tokens.isDark
        val surfaceBase = if (samePolarity) activity.readerMenuPanelColor() else tokens.appSurface
        val surfaceStroke = if (samePolarity) activity.readerMenuPanelStrokeColor() else tokens.dialogStroke
        val cardRoot = findDialogCardRoot(content)
        if (useSheet && cardRoot is LinearLayout && cardRoot.orientation == LinearLayout.VERTICAL && window != null) {
            attachSheetDragHandle(cardRoot, dialog, window, tokens.isDark)
        }
        val material = tokens.effectiveReaderMaterial
        val opacity = tokens.effectiveReaderGlassOpacityPercent
        val density = activity.resources.displayMetrics.density
        val strokePx = if (tokens.borderStrengthPercent <= 2) 0 else max(1, density.roundToInt())
        if (cardRoot != null) {
            cardRoot.setTag(R.id.tag_glass_background, false)
            when (material) {
                AppThemeConfig.MATERIAL_SOLID -> {
                    GlassPanel.remove(cardRoot)
                    cardRoot.background = AppThemeStylist.createRoundedDrawable(
                        surfaceBase,
                        surfaceStroke,
                        strokePx,
                        tokens.dialogRadiusDp * density,
                    )
                }
                AppThemeConfig.MATERIAL_FROSTED, AppThemeConfig.MATERIAL_LIQUID -> {
                    val ultra = material == AppThemeConfig.MATERIAL_LIQUID
                    val style = if (ultra) GlassPanelStyle.SHEET_LIQUID else GlassPanelStyle.SHEET_FROSTED
                    val fallbackFill = DynamicPaletteEngine.withAlpha(
                        surfaceBase,
                        style.tintOpacity(tokens.isDark, ultra, opacity),
                    )
                    cardRoot.background = AppThemeStylist.createRoundedDrawable(
                        fallbackFill,
                        surfaceStroke,
                        strokePx,
                        style.radius(tokens.cardRadiusDp) * density,
                    )
                    if (parentSheet == null) {
                        GlassPanel.install(
                            activity = activity,
                            panel = cardRoot,
                            tokens = tokens,
                            style = style,
                            underlay = activity.readerBackdropView(),
                            surfaceTint = surfaceBase,
                            backdropColor = activity.readerBackdropColor(),
                            isDarkOverride = tokens.isDark,
                            alwaysEnable = true,
                            ultraOverride = ultra,
                            opacityOverride = opacity,
                        )
                    }
                }
            }
        }
        dialog.setOnDismissListener {
            cardRoot?.let(GlassPanel::remove)
            if (parentSheet == null) activity.setReaderControlsTemporarilyHidden(false)
            registration.unregister()
            restoreNavigation()
            if (showBars && parentSheet?.isShowing == true) applySystemBarsVisibility(sheet, false)
            onClosed()
        }
    }

    private fun findDialogCardRoot(content: View?): View? {
        if (content == null) return null
        val custom = content.findViewById<FrameLayout>(android.R.id.custom)
        if (custom != null && custom.childCount > 0) return custom.getChildAt(0)
        return findTaggedDialogView(content)
    }

    private fun findTaggedDialogView(view: View): View? {
        if (view.getTag(R.id.tag_dynamic_surface_role) == AppThemeStylist.ROLE_DIALOG) return view
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                findTaggedDialogView(view.getChildAt(index))?.let { return it }
            }
        }
        return null
    }

    private fun resolveBottomSystemBarInset(): Int {
        val insets = activity.window.decorView.rootWindowInsets ?: return 0
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            insets.getInsets(WindowInsets.Type.systemBars()).bottom
        } else {
            @Suppress("DEPRECATION")
            insets.systemWindowInsetBottom
        }
    }

    fun showFullscreenDialog(dialog: AlertDialog) {
        val window = showDialogWithAnimation(dialog, R.style.ReaderFullscreenDialogAnimation)
        window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        val registration = installPredictiveDismiss(dialog, window, consumeNextDismissSource())
        dialog.setOnDismissListener { registration.unregister() }
        val content = dialog.findViewById<View>(android.R.id.content)
        AppThemeStylist.applyToDialog(activity, content, forReader = true)
        GlassUiHelper.applyToHierarchy(activity, content, runtime.settingsStore.glassOpacityPercent)
    }

    @Suppress("DEPRECATION")
    fun applyTocStyleFullscreenInsets(root: View?, contentContainer: View? = root) {
        if (root == null || contentContainer == null) return
        root.setOnApplyWindowInsetsListener { view, windowInsets ->
            val leftInset: Int
            val topInset: Int
            val rightInset: Int
            val bottomInset: Int
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val systemBars = windowInsets.getInsets(WindowInsets.Type.systemBars())
                val cutout = windowInsets.getInsets(WindowInsets.Type.displayCutout())
                val landscape = view.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                leftInset = if (landscape) systemBars.left else Math.max(systemBars.left, cutout.left)
                topInset = Math.max(systemBars.top, cutout.top)
                rightInset = if (landscape) systemBars.right else Math.max(systemBars.right, cutout.right)
                bottomInset = Math.max(systemBars.bottom, cutout.bottom)
            } else {
                leftInset = windowInsets.systemWindowInsetLeft
                topInset = windowInsets.systemWindowInsetTop
                rightInset = windowInsets.systemWindowInsetRight
                bottomInset = windowInsets.systemWindowInsetBottom
            }
            contentContainer.setPadding(ui.dp(20) + leftInset, ui.dp(18) + topInset, ui.dp(16) + rightInset, ui.dp(16) + bottomInset)
            windowInsets
        }
    }

    fun bindHeader(content: View, title: String, dialog: AlertDialog) {
        content.findViewById<TextView>(R.id.reader_dialog_title).text = title
        content.findViewById<View>(R.id.reader_dialog_close).setOnClickListener { dialog.dismiss() }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachSheetDragHandle(
        cardRoot: LinearLayout,
        dialog: AlertDialog,
        window: Window,
        dark: Boolean,
    ) {
        if (cardRoot.findViewWithTag<View>("reader_sheet_drag_handle") != null) return
        val density = activity.resources.displayMetrics.density
        val handleInk = DynamicPaletteEngine.withAlpha(if (dark) Color.WHITE else Color.BLACK, 0.28f)
        val pill = View(activity).apply {
            background = GradientDrawable().apply {
                cornerRadius = 2f * density
                setColor(handleInk)
            }
        }
        val handleZone = FrameLayout(activity).apply {
            tag = "reader_sheet_drag_handle"
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            setPadding(0, ui.dp(2), 0, ui.dp(8))
            addView(pill, FrameLayout.LayoutParams(ui.dp(36), ui.dp(4), Gravity.CENTER_HORIZONTAL))
        }
        // Keep the top edge compact while reserving a comfortable touch area for dragging.
        val originalTop = cardRoot.paddingTop
        val reducedTop = (originalTop - ui.dp(8)).coerceAtLeast(ui.dp(8))
        cardRoot.setPadding(cardRoot.paddingLeft, reducedTop, cardRoot.paddingRight, cardRoot.paddingBottom)
        cardRoot.addView(
            handleZone,
            0,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
        )

        val target = window.decorView
        val slop = ViewConfiguration.get(activity).scaledTouchSlop
        val dismissDistance = 64f * density
        var downRawY = 0f
        var dragging = false
        var dismissing = false
        var velocity: VelocityTracker? = null
        handleZone.setOnTouchListener { _, event ->
            if (dismissing) return@setOnTouchListener true
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    target.animate().cancel()
                    velocity?.recycle()
                    velocity = VelocityTracker.obtain()
                    downRawY = event.rawY
                    dragging = false
                    val raw = MotionEvent.obtain(event)
                    raw.setLocation(event.rawX, event.rawY)
                    velocity?.addMovement(raw)
                    raw.recycle()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val raw = MotionEvent.obtain(event)
                    raw.setLocation(event.rawX, event.rawY)
                    velocity?.addMovement(raw)
                    raw.recycle()
                    val dy = event.rawY - downRawY
                    if (!dragging && Math.abs(dy) > slop) dragging = true
                    if (dragging) {
                        val shift = if (dy >= 0f) dy else dy * 0.12f
                        target.translationY = shift
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val raw = MotionEvent.obtain(event)
                    raw.setLocation(event.rawX, event.rawY)
                    velocity?.addMovement(raw)
                    raw.recycle()
                    velocity?.computeCurrentVelocity(1000)
                    val speedDp = (velocity?.yVelocity ?: 0f) / density
                    velocity?.recycle()
                    velocity = null
                    val dy = event.rawY - downRawY
                    if (event.actionMasked == MotionEvent.ACTION_UP &&
                        dragging &&
                        (dy > dismissDistance || speedDp > 900f)
                    ) {
                        dismissing = true
                        val drop = Math.max(target.height * 0.55f, 180f * density)
                        target.animate()
                            .translationY(drop)
                            .alpha(0f)
                            .setDuration(240L)
                            .setInterpolator(PathInterpolator(0.32f, 0.72f, 0f, 1f))
                            .withEndAction {
                                if (dialog.isShowing) {
                                    window.setWindowAnimations(0)
                                    dialog.dismiss()
                                }
                            }
                            .start()
                    } else {
                        target.animate()
                            .translationY(0f)
                            .setDuration(200L)
                            .setInterpolator(DecelerateInterpolator())
                            .start()
                    }
                    true
                }
                else -> false
            }
        }
    }

    fun showImmersiveFullscreenDialog(dialog: AlertDialog, restoreShowSystemBars: Boolean) {
        activity.cancelReaderAutoHide()
        val window = showDialogWithAnimation(dialog, R.style.ReaderFullscreenDialogAnimation)
        window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            decorView.setPadding(0, 0, 0, 0)
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            configureEdgeToEdgeWindow(this)
            applySystemBarsVisibility(this, false)
        }
        val registration = installPredictiveDismiss(dialog, window, consumeNextDismissSource()) {
            // A predictive pull reveals the bars even when the sheet is restored.
            window?.let { applySystemBarsVisibility(it, false) }
        }
        dialog.setOnDismissListener {
            registration.unregister()
            applySystemBarsVisibility(activity.window, restoreShowSystemBars)
            if (restoreShowSystemBars) activity.scheduleReaderAutoHide()
        }
    }

    private fun showDialogWithAnimation(dialog: AlertDialog, animationStyleResId: Int): Window? {
        applyWindowAnimation(dialog, animationStyleResId)
        dialog.show()
        applyWindowAnimation(dialog, animationStyleResId)
        return dialog.window
    }

    private fun applyWindowAnimation(dialog: AlertDialog, animationStyleResId: Int) {
        dialog.window?.setWindowAnimations(animationStyleResId)
    }

    private fun consumeNextDismissSource(): LaunchSourceTransition.Source? = nextDismissSource.also { nextDismissSource = null }

    private fun installPredictiveDismiss(
        dialog: AlertDialog, window: Window?, dismissSource: LaunchSourceTransition.Source?,
        bottomSheet: Boolean = false,
        onGestureCancelled: (() -> Unit)? = null,
    ): PredictiveDialogDismissController.Registration = PredictiveDialogDismissController.install(
        dialog, window, TransitionMotionModeHelper.isFluidMode(runtime.settingsStore), dismissSource,
        bottomSheet = bottomSheet,
        onGestureCancelled = onGestureCancelled,
    )

    @Suppress("DEPRECATION")
    private fun configureEdgeToEdgeWindow(window: Window) {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }
    }

    @Suppress("DEPRECATION")
    private fun applySystemBarsVisibility(window: Window, showSystemBars: Boolean) {
        val decorView = window.decorView
        var flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        if (!isDarkReaderUi()) flags = flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        // Sticky immersive mode consumes the first edge swipe before Android can
        // dispatch the dialog's predictive back callback.
        val predictiveSheet = window !== activity.window && Build.VERSION.SDK_INT >= 34 &&
            TransitionMotionModeHelper.isFluidMode(runtime.settingsStore)
        if (!showSystemBars) {
            flags = flags or View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            if (!predictiveSheet) flags = flags or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        }
        decorView.systemUiVisibility = flags
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            decorView.windowInsetsController?.apply {
                systemBarsBehavior = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && predictiveSheet)
                    WindowInsetsController.BEHAVIOR_DEFAULT else WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                val types = WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars()
                if (showSystemBars) show(types) else hide(types)
            }
        }
    }

    private fun isDarkReaderUi(): Boolean = ThemeModeHelper.MODE_DARK == ThemeModeHelper.getResolvedReaderBucket(activity)

    class SimpleSeekListener(private val callback: Runnable) : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) = callback.run()
        override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
        override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
    }
}

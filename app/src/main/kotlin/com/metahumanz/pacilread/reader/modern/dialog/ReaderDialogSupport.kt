package com.metahumanz.pacilread.reader.modern.dialog

import android.app.AlertDialog
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.ArrayAdapter
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.view.WindowCompat
import com.metahumanz.pacilread.R
import com.metahumanz.pacilread.reader.modern.ModernReaderActivity
import com.metahumanz.pacilread.reader.modern.ReaderRuntime
import com.metahumanz.pacilread.reader.modern.ReaderUiUtils
import com.metahumanz.pacilread.theme.AppThemeStylist
import com.metahumanz.pacilread.theme.ThemeModeHelper
import com.metahumanz.pacilread.ui.GlassUiHelper
import com.metahumanz.pacilread.ui.LaunchSourceTransition
import com.metahumanz.pacilread.ui.PredictiveDialogDismissController
import com.metahumanz.pacilread.ui.TransitionMotionModeHelper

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
        val restoreNavigation = activity.prepareDialogBackGesture()
        val sheet = parentSheet?.takeIf { it.isShowing }?.window
        // Keep the inner window centred while a back gesture reveals system bars.
        val showBars = sheet != null && Build.VERSION.SDK_INT >= 34 &&
            TransitionMotionModeHelper.isFluidMode(runtime.settingsStore)
        if (showBars) applySystemBarsVisibility(sheet, true)
        val window = showDialogWithAnimation(dialog, R.style.ReaderPopDialogAnimation)
        window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        window?.setBackgroundDrawableResource(android.R.color.transparent)
        val registration = installPredictiveDismiss(dialog, window, consumeNextDismissSource())
        dialog.setOnDismissListener {
            registration.unregister()
            restoreNavigation()
            if (showBars && parentSheet?.isShowing == true) applySystemBarsVisibility(sheet, false)
            onClosed()
        }
        val content = dialog.findViewById<View>(android.R.id.content)
        AppThemeStylist.applyToDialog(activity, content, forReader = true)
        GlassUiHelper.applyToHierarchy(activity, content, runtime.settingsStore.glassOpacityPercent)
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

    fun showImmersiveFullscreenDialog(dialog: AlertDialog, restoreShowSystemBars: Boolean) {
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
        onGestureCancelled: (() -> Unit)? = null,
    ): PredictiveDialogDismissController.Registration = PredictiveDialogDismissController.install(
        dialog, window, TransitionMotionModeHelper.isFluidMode(runtime.settingsStore), dismissSource,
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

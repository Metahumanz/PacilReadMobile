package com.metahumanz.pacilread

import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.content.DialogInterface
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.metahumanz.pacilread.storage.SettingsStore
import com.metahumanz.pacilread.theme.AppThemeConfig
import com.metahumanz.pacilread.theme.AppThemeStylist
import com.metahumanz.pacilread.theme.DynamicPaletteEngine
import com.metahumanz.pacilread.theme.ThemeModeHelper
import com.metahumanz.pacilread.ui.GlassPanel
import com.metahumanz.pacilread.ui.GlassPanelStyle
import com.metahumanz.pacilread.ui.GlassUiHelper
import com.metahumanz.pacilread.ui.HomeSheet
import com.metahumanz.pacilread.ui.LaunchSourceTransition
import com.metahumanz.pacilread.ui.PredictiveDialogDismissController
import com.metahumanz.pacilread.ui.TransitionMotionModeHelper

/** Single source of button labels and actions for the two presentations. */
internal class AppPrompt(private val activity: Activity, private val title: String) {
    private val actions = mutableListOf<Action>()
    private var message: CharSequence? = null
    private var body: View? = null
    private var cancelable = true
    private var onCancel: DialogInterface.OnCancelListener? = null

    class Action(val which: Int, val label: String, val click: DialogInterface.OnClickListener?)

    fun setMessage(value: CharSequence) = apply { message = value }
    fun setView(value: View) = apply { body = value }
    fun setCancelable(value: Boolean) = apply { cancelable = value }
    fun setOnCancelListener(value: DialogInterface.OnCancelListener) = apply { onCancel = value }
    fun setNegativeButton(label: String, click: DialogInterface.OnClickListener?) =
        apply { actions.add(Action(DialogInterface.BUTTON_NEGATIVE, label, click)) }
    fun setPositiveButton(label: String, click: DialogInterface.OnClickListener?) =
        apply { actions.add(Action(DialogInterface.BUTTON_POSITIVE, label, click)) }
    fun setNeutralButton(label: String, click: DialogInterface.OnClickListener?) =
        apply { actions.add(Action(DialogInterface.BUTTON_NEUTRAL, label, click)) }

    fun show(
        destructive: Boolean = false,
        platformWhenPlain: Boolean = false,
        onClosed: (DialogInterface) -> Unit = {},
    ): Dialog {
        val tokens = ThemeModeHelper.resolveAppTokens(activity)
        if (tokens.appModernPopupsEnabled) {
            val dialog = HomeSheet(activity, tokens, cancelable)
            dialog.window.setOnCancelListener(onCancel)
            dialog.window.setOnDismissListener { onClosed(it) }
            dialog.present(title, body, message, actions, destructive)
            return dialog.window
        }
        val builder = AlertDialog.Builder(activity).setTitle(title).setCancelable(cancelable)
            .setOnCancelListener(onCancel)
        body?.let { builder.setView(it) }
        message?.let { builder.setMessage(it) }
        for (action in actions) when (action.which) {
            DialogInterface.BUTTON_NEGATIVE -> builder.setNegativeButton(action.label, action.click)
            DialogInterface.BUTTON_POSITIVE -> builder.setPositiveButton(action.label, action.click)
            DialogInterface.BUTTON_NEUTRAL -> builder.setNeutralButton(action.label, action.click)
        }
        if (platformWhenPlain) return builder.setOnDismissListener { onClosed(it) }.show()
        return builder.create().also { dialog ->
            dialog.showAppDialog(activity, allowBack = cancelable) { onClosed(dialog) }
        }
    }
}

/** The original presentation, including its source-aware predictive return. */
internal fun AlertDialog.showAppDialog(
    activity: Activity,
    source: View? = null,
    fullscreen: Boolean = false,
    allowBack: Boolean = true,
    onClosed: () -> Unit = {},
) {
    val store = SettingsStore(activity)
    val fluid = allowBack && TransitionMotionModeHelper.isFluidMode(store)
    val origin = if (fullscreen && fluid) LaunchSourceTransition.captureSource(source) else null
    if (!fullscreen) window?.setWindowAnimations(R.style.AppPopDialogAnimation)
    show()
    val registration = PredictiveDialogDismissController.install(this, window, fluid, origin, cancelOnBack = true)
    val content = findViewById<View>(android.R.id.content)
    setOnDismissListener {
        GlassPanel.remove(content)
        registration.unregister()
        onClosed()
    }
    val tokens = ThemeModeHelper.resolveAppTokens(activity)
    if (!fullscreen) {
        window?.setBackgroundDrawableResource(android.R.color.transparent)
        window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        val density = activity.resources.displayMetrics.density
        val strokePx = if (tokens.borderStrengthPercent <= 2) 0 else maxOf(1, (density * 1f).toInt())
        val radiusPx = tokens.dialogRadiusDp * density
        when (val material = tokens.effectiveAppPopupMaterial) {
            AppThemeConfig.MATERIAL_SOLID -> {
                GlassPanel.remove(content)
                content.background = AppThemeStylist.createRoundedDrawable(
                    tokens.appSurface, tokens.dialogStroke, strokePx, radiusPx,
                )
            }
            AppThemeConfig.MATERIAL_LIQUID, AppThemeConfig.MATERIAL_FROSTED -> {
                val style = if (material == AppThemeConfig.MATERIAL_LIQUID) {
                    GlassPanelStyle.READER_LIQUID
                } else {
                    GlassPanelStyle.READER
                }
                val ultra = material == AppThemeConfig.MATERIAL_LIQUID
                val fallbackFill = DynamicPaletteEngine.withAlpha(
                    tokens.appSurface,
                    style.tintOpacity(tokens.isDark, ultra, tokens.glassOpacityPercent),
                )
                content.background = AppThemeStylist.createRoundedDrawable(
                    fallbackFill, tokens.dialogStroke, strokePx, style.radius(tokens.cardRadiusDp) * density,
                )
                GlassPanel.install(
                    activity = activity,
                    panel = content,
                    tokens = tokens,
                    style = style,
                    surfaceTint = tokens.appSurface,
                    isDarkOverride = tokens.isDark,
                    alwaysEnable = true,
                    ultraOverride = ultra,
                )
            }
        }
    }
    AppThemeStylist.applyToDialog(activity, content)
    if (tokens.effectiveAppPopupMaterial != AppThemeConfig.MATERIAL_SOLID) {
        GlassUiHelper.applyToHierarchy(activity, content, store.glassOpacityPercent)
    }
}

internal fun Activity.showShelfPanel(
    source: View?, title: String, body: View, confirm: String,
    reset: (() -> Unit)? = null, onConfirm: () -> Unit,
) {
    fun dp(n: Int) = (resources.displayMetrics.density * n + 0.5f).toInt()
    val tokens = ThemeModeHelper.resolveAppTokens(this)
    if (tokens.appModernPopupsEnabled) {
        val prompt = AppPrompt(this, title).setView(body)
        if (reset != null) prompt.setNeutralButton("清除") { _, _ -> reset() }
        prompt.setNegativeButton("取消", null).setPositiveButton(confirm) { _, _ -> onConfirm() }.show()
        return
    }
    val panel = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(16), dp(16), dp(14))
    }
    val dialog = AlertDialog.Builder(this).setView(panel).create()
    panel.addView(TextView(this).apply {
        setTextAppearance(R.style.AppChromeCardTitle)
        text = title
        setPadding(0, 0, 0, dp(12))
    })
    panel.addView(if (body is android.widget.ListView) body else ScrollView(this).apply {
        isFillViewport = false
        addView(body)
    }, LinearLayout.LayoutParams(-1, -2, 1f))
    val actions = LinearLayout(this).apply { setPadding(0, dp(12), 0, 0) }
    fun action(label: String, primary: Boolean = false, block: () -> Unit) {
        val button = Button(this).apply {
            text = label
            textSize = 14f
            minWidth = 0
            setPadding(0, 0, 0, 0)
            setBackgroundResource(if (primary) R.drawable.bg_app_primary_button else R.drawable.bg_app_outline_button)
            setOnClickListener { dialog.dismiss(); block() }
        }
        actions.addView(button, LinearLayout.LayoutParams(0, dp(44), 1f).apply {
            if (actions.childCount > 0) marginStart = dp(8)
        })
    }
    if (reset != null) action("清除", block = reset)
    action("取消") {}
    action(confirm, true, onConfirm)
    panel.addView(actions)
    dialog.showAppDialog(this, source)
}

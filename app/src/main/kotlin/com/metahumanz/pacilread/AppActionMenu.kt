package com.metahumanz.pacilread

import android.app.Activity
import android.app.AlertDialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.view.ViewCompat
import com.metahumanz.pacilread.theme.AppThemeConfig
import com.metahumanz.pacilread.theme.DynamicPaletteEngine
import com.metahumanz.pacilread.theme.ThemeModeHelper
import com.metahumanz.pacilread.ui.GlassPanel
import com.metahumanz.pacilread.ui.GlassPanelStyle
import com.metahumanz.pacilread.ui.HomeOverlay
import com.metahumanz.pacilread.ui.ShelfAddButton
import com.metahumanz.pacilread.ui.ShelfAddMenu

internal class MenuChoice(
    val label: String, @DrawableRes val icon: Int, val danger: Boolean = false,
    val compact: String = label, val select: () -> Unit,
)

/** Short, single-step actions expand over their invoking control. Forms use HomeSheet. */
internal fun Activity.showActionMenu(
    anchor: View?, title: String, choices: List<MenuChoice>,
    plainSource: View? = anchor, showHeading: Boolean = false,
) {
    val tokens = ThemeModeHelper.resolveAppTokens(this)
    if (!tokens.appModernPopupsEnabled) {
        AlertDialog.Builder(this).setTitle(title).setItems(choices.map { it.label }.toTypedArray()) { _, i ->
            choices[i].select()
        }.create().showAppDialog(this, plainSource)
        return
    }
    val material = tokens.effectiveAppPopupMaterial
    fun dp(value: Int) = AppUiUtils.dp(this, value)
    var surfaceRef: View? = null
    val dialog = HomeOverlay(this, tokens, menu = true, onClosed = {
        surfaceRef?.let(GlassPanel::remove)
    })
    // Pointer drags stay in the shelf window. Keyboard and touch exploration
    // retain a focusable modal window, as do menus over a visible keyboard.
    val add = if (material == AppThemeConfig.MATERIAL_SOLID) null else (anchor as? ShelfAddButton)?.takeIf {
        it.glass && dialog.fluid && it.isLaidOut && it.pressTime > 0L
    }
    val list = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val inset = dp(if (add != null) 8 else 7)
        setPadding(inset, inset, inset, inset)
        minimumWidth = dp(160)
    }
    if (showHeading) {
        list.addView(TextView(this).apply {
            text = title
            textSize = 13f
            setSingleLine()
            maxWidth = dp(205)
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(13), dp(7), dp(12), dp(7))
            setTextColor(tokens.textSecondary)
            ViewCompat.setAccessibilityHeading(this, true)
        })
    }
    choices.forEach { choice ->
        val ink = if (choice.danger) DynamicPaletteEngine.ensureContrast(tokens.danger,
            tokens.appSurfaceRaised, 4.8) else tokens.textPrimary
        list.addView(TextView(this).apply {
            text = choice.compact
            contentDescription = choice.label
            textSize = 15f
            setTextColor(ink)
            gravity = Gravity.CENTER_VERTICAL
            minHeight = dp(45)
            maxWidth = dp(290)
            setPaddingRelative(dp(12), dp(8), dp(14), dp(8))
            compoundDrawablePadding = dp(13)
            val icon = requireNotNull(AppCompatResources.getDrawable(context, choice.icon)).mutate()
            icon.setTint(ink)
            setCompoundDrawablesRelativeWithIntrinsicBounds(icon, null, null, null)
            val mask = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(Color.WHITE)
            }
            background = RippleDrawable(ColorStateList.valueOf(
                DynamicPaletteEngine.withAlpha(ink, .14f)), null, mask)
            isFocusable = true
            setOnClickListener { dialog.finish(choice.select) }
        }, LinearLayout.LayoutParams(-1, -2))
    }
    val menu = ScrollView(this).apply {
        addView(list)
        elevation = dp(13).toFloat()
        isVerticalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        ViewCompat.setAccessibilityPaneTitle(this, title)
    }
    val surface = if (add != null) ShelfAddMenu(add, menu, list, dialog::requestCancel) else menu
    surfaceRef = surface
    when (material) {
        AppThemeConfig.MATERIAL_SOLID -> {
            surface.background = GradientDrawable().apply {
                cornerRadius = GlassPanelStyle.MENU.radius(tokens.cardRadiusDp) * resources.displayMetrics.density
                setColor(tokens.appSurfaceRaised)
                setStroke(maxOf(1, dp(1)), tokens.border)
            }
            surface.clipToOutline = true
        }
        AppThemeConfig.MATERIAL_LIQUID -> GlassPanel.install(
            activity = this,
            panel = surface,
            tokens = tokens,
            style = GlassPanelStyle.MENU_LIQUID,
            alwaysEnable = true,
            ultraOverride = true,
        )
        else -> GlassPanel.install(
            activity = this,
            panel = surface,
            tokens = tokens,
            style = GlassPanelStyle.MENU,
            alwaysEnable = true,
            ultraOverride = false,
        )
    }
    dialog.present(surface, anchor, list)
}

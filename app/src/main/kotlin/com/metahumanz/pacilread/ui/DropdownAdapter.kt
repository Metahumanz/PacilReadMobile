package com.metahumanz.pacilread.ui

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.content.res.AppCompatResources
import com.metahumanz.pacilread.R
import com.metahumanz.pacilread.theme.AppThemeConfig
import com.metahumanz.pacilread.theme.AppThemeTokens
import com.metahumanz.pacilread.theme.DynamicPaletteEngine
import com.metahumanz.pacilread.theme.ThemeModeHelper
import kotlin.math.roundToInt

internal fun Spinner.bindMenu(activity: Activity, items: Array<String>) {
    adapter = DropdownAdapter(activity, this, items)
}

private fun dropdownBackground(anchor: View, tokens: AppThemeTokens) = GradientDrawable().apply {
    // The window needs a rounded outline for the system shadow, even with glass on the list.
    cornerRadius = GlassPanelStyle.DROPDOWN_RADIUS_DP * anchor.resources.displayMetrics.density
    val solid = tokens.effectiveAppPopupMaterial == AppThemeConfig.MATERIAL_SOLID
    setColor(if (solid) tokens.appSurfaceRaised else DynamicPaletteEngine.withAlpha(tokens.appSurfaceRaised, 0.7f))
    if (solid) setStroke(1, tokens.border)
}

internal fun AutoCompleteTextView.bindSuggestions(activity: Activity, items: List<String>) {
    val tokens = ThemeModeHelper.resolveAppTokens(activity)
    val modernDropdown = tokens.appModernPopupsEnabled
    val glassDropdown = modernDropdown && tokens.effectiveAppPopupMaterial != AppThemeConfig.MATERIAL_SOLID
    if (modernDropdown) setDropDownBackgroundDrawable(dropdownBackground(this, tokens))
    else setDropDownBackgroundResource(R.drawable.bg_app_dialog)
    setAdapter(object : ArrayAdapter<String>(activity, R.layout.item_app_spinner_dropdown, items) {
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val row = super.getView(position, convertView, parent) as TextView
            if (glassDropdown) {
                GlassPanel.dropdown(activity, parent, tokens, this@bindSuggestions)
                row.background = null
                row.setTextColor(tokens.textPrimary)
            } else if (modernDropdown) {
                row.setTextColor(tokens.textPrimary)
            }
            return row
        }
    })
}

/** Keep the native spinner's selection, scrolling, keyboard and back handling. */
internal class DropdownAdapter(
    private val activity: Activity,
    private val anchor: Spinner,
    items: Array<String>,
) : ArrayAdapter<String>(
    activity,
    R.layout.item_app_spinner_selected,
    items,
) {
    private val originalBackground = anchor.popupBackground
    private val start = anchor.paddingStart
    private val end = anchor.paddingEnd
    private var tokens = ThemeModeHelper.resolveAppTokens(activity)

    init {
        setDropDownViewResource(R.layout.item_app_spinner_dropdown)
        applyTheme(tokens)
    }

    fun applyTheme(palette: AppThemeTokens) {
        val changed = tokens.signature != palette.signature
        tokens = palette
        val modern = tokens.appModernPopupsEnabled
        anchor.setPopupBackgroundDrawable(if (modern) dropdownBackground(anchor, tokens) else originalBackground)
        // Spinner offsets the entire popup by its horizontal padding. The row already has an inset.
        anchor.setPaddingRelative(if (modern) 0 else start, anchor.paddingTop,
            if (modern) 0 else end, anchor.paddingBottom)
        if (changed) notifyDataSetChanged()
    }

    override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View {
        GlassPanel.dropdown(activity, parent, tokens, anchor)
        val recycled = convertView?.takeIf { it.getTag(R.id.tag_dynamic_applied_signature) == tokens.signature }
        val row = super.getDropDownView(position, recycled, parent) as TextView
        if (recycled == null) row.setTag(R.id.tag_dynamic_applied_signature, tokens.signature)
        if (recycled == null && tokens.appModernPopupsEnabled) {
            row.gravity = Gravity.CENTER_VERTICAL
            row.minHeight = (48 * row.resources.displayMetrics.density).roundToInt()
            row.setTextColor(tokens.textPrimary)
            row.background = StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_activated),
                    ColorDrawable(DynamicPaletteEngine.withAlpha(tokens.primary, 0.14f)))
            }
            val check = requireNotNull(AppCompatResources.getDrawable(activity, R.drawable.ic_filter_selected)).mutate()
            check.setTint(DynamicPaletteEngine.ensureContrast(tokens.primary, tokens.appSurfaceRaised, 3.0))
            val indicator = StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_activated), check)
                addState(intArrayOf(), ColorDrawable(Color.TRANSPARENT))
                setBounds(0, 0, check.intrinsicWidth, check.intrinsicHeight)
            }
            row.setCompoundDrawablesRelative(null, null, indicator, null)
        }
        return row
    }
}

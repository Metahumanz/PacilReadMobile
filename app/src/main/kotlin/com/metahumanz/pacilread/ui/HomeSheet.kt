package com.metahumanz.pacilread.ui

import android.app.Activity
import android.content.DialogInterface
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.ViewCompat
import com.metahumanz.pacilread.AppPrompt
import com.metahumanz.pacilread.R
import com.metahumanz.pacilread.theme.AppThemeConfig
import com.metahumanz.pacilread.theme.AppThemeStylist
import com.metahumanz.pacilread.theme.AppThemeTokens
import com.metahumanz.pacilread.theme.DynamicPaletteEngine
import kotlin.math.roundToInt

/** A raised, opaque sheet. Only menus and compact floating controls sample the background. */
internal class HomeSheet(
    private val activity: Activity,
    private val tokens: AppThemeTokens,
    private val cancelable: Boolean = true,
) {
    private val material = tokens.effectiveAppPopupMaterial
    private val density = activity.resources.displayMetrics.density
    private fun dp(value: Int) = (density * value).roundToInt()
    private val sheetColor = DynamicPaletteEngine.blend(tokens.appSurfaceRaised, tokens.textPrimary,
        if (tokens.isDark) .055f else .065f)
    private val sheet = object : LinearLayout(activity) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val width = minOf(dp(560), MeasureSpec.getSize(widthMeasureSpec))
            val height = MeasureSpec.getSize(heightMeasureSpec)
            super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec((height * .94f).roundToInt(), MeasureSpec.AT_MOST))
        }
    }.apply {
        orientation = LinearLayout.VERTICAL
        // The close control and footer buttons lift into the sheet's gutters.
        clipToPadding = false
        clipChildren = false
        background = GradientDrawable().apply {
            if (material == AppThemeConfig.MATERIAL_SOLID) {
                val top = 21 * density
                val bottom = 34 * density
                cornerRadii = floatArrayOf(top, top, top, top, bottom, bottom, bottom, bottom)
                setColor(sheetColor)
            } else {
                cornerRadius = 26 * density
                setColor(DynamicPaletteEngine.withAlpha(sheetColor,
                    if (material == AppThemeConfig.MATERIAL_LIQUID) 0.72f else 0.86f))
            }
        }
        setPadding(dp(16), 0, dp(16), dp(16))
    }
    private val overlay = HomeOverlay(activity, tokens, canClose = cancelable, onClosed = {
        GlassPanel.remove(sheet)
    })
    val window get() = overlay.dialog

    fun present(
        title: String, content: View?, message: CharSequence? = null,
        actions: List<AppPrompt.Action> = emptyList(), destructive: Boolean = false,
        fillHeight: Boolean = false,
    ) {
        ViewCompat.setAccessibilityPaneTitle(sheet, title)
        val header = FrameLayout(activity)
        if (cancelable) {
            header.addView(View(activity).apply {
                background = GradientDrawable().apply {
                    cornerRadius = 2 * density
                    setColor(DynamicPaletteEngine.withAlpha(tokens.textPrimary, .67f))
                }
            }, FrameLayout.LayoutParams(dp(27), dp(4), Gravity.CENTER_HORIZONTAL).apply { topMargin = dp(5) })
            val close = ImageButton(activity).apply {
                contentDescription = "关闭"
                setImageResource(R.drawable.ic_action_close)
                setColorFilter(tokens.textPrimary)
                setPadding(0, 0, 0, 0)
                HomeControls.pill(this, tokens)
                setOnClickListener { window.requestCancel() }
            }
            header.addView(close, FrameLayout.LayoutParams(dp(42), dp(42),
                Gravity.START or Gravity.CENTER_VERTICAL).apply { topMargin = dp(4) })
            overlay.enableDrag(header)
        }
        header.addView(TextView(activity).apply {
            text = title
            textSize = 17f
            gravity = Gravity.CENTER
            setTypeface(AppThemeStylist.resolveTypefaceFamily(tokens.uiFontStyle), Typeface.BOLD)
            setTextColor(tokens.textPrimary)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            ViewCompat.setAccessibilityHeading(this, true)
            val margin = if (cancelable) dp(48) else dp(6)
            setPadding(margin, dp(14), margin, dp(10))
            minHeight = dp(64)
        }, FrameLayout.LayoutParams(-1, -2))
        sheet.addView(header)
        val body = content ?: TextView(activity).apply {
            text = message
            textSize = 15f
            setLineSpacing(dp(3).toFloat(), 1f)
            setTextColor(tokens.textPrimary)
        }
        if (content != null) {
            AppThemeStylist.applyToDialog(activity, content)
            styleInputs(content)
        }
        val viewport = when {
            fillHeight || body is ListView || body is ScrollView -> body
            else -> ScrollView(activity).apply {
                isVerticalScrollBarEnabled = false
                addView(body, FrameLayout.LayoutParams(-1, -2))
            }
        }
        val group = FrameLayout(activity).apply {
            if (!fillHeight) {
                background = GradientDrawable().apply {
                    cornerRadius = 23 * density
                    val groupColor = when (material) {
                        AppThemeConfig.MATERIAL_LIQUID -> DynamicPaletteEngine.withAlpha(
                            tokens.appSurfaceRaised, if (tokens.isDark) 0.58f else 0.64f)
                        AppThemeConfig.MATERIAL_FROSTED -> DynamicPaletteEngine.withAlpha(
                            tokens.appSurfaceRaised, if (tokens.isDark) 0.76f else 0.80f)
                        else -> tokens.appSurfaceRaised
                    }
                    setColor(groupColor)
                }
                clipToOutline = true
                val pad = if (body is ScrollView) 0 else dp(14)
                setPadding(pad, pad, pad, pad)
            }
            addView(viewport, FrameLayout.LayoutParams(-1, if (fillHeight) -1 else -2))
        }
        // Only the content shrinks with the keyboard. The header and actions stay reachable.
        sheet.addView(group, LinearLayout.LayoutParams(-1, if (fillHeight) 0 else -2, 1f))
        if (actions.isNotEmpty()) addActions(actions, destructive)
        when (material) {
            AppThemeConfig.MATERIAL_FROSTED -> GlassPanel.install(
                activity = activity,
                panel = sheet,
                tokens = tokens,
                style = GlassPanelStyle.SHEET_FROSTED,
                surfaceTint = sheetColor,
                alwaysEnable = true,
                ultraOverride = false,
            )
            AppThemeConfig.MATERIAL_LIQUID -> GlassPanel.install(
                activity = activity,
                panel = sheet,
                tokens = tokens,
                style = GlassPanelStyle.SHEET_LIQUID,
                surfaceTint = sheetColor,
                alwaysEnable = true,
                ultraOverride = true,
            )
        }
        overlay.present(sheet)
    }

    private fun styleInputs(view: View) {
        if (view is EditText) GlassPanelControls.input(view, tokens)
        if (view is ViewGroup && view !is ListView) {
            for (i in 0 until view.childCount) styleInputs(view.getChildAt(i))
        }
    }

    private fun addActions(actions: List<AppPrompt.Action>, destructive: Boolean) {
        val row = LinearLayout(activity)
        val buttons = actions.sortedBy { it.which }.map { action ->
            val confirm = action.which == DialogInterface.BUTTON_POSITIVE
            Button(activity).apply {
                text = action.label
                textSize = 15f
                minWidth = 0
                minHeight = dp(48)
                isAllCaps = false
                setPadding(dp(8), dp(8), dp(8), dp(8))
                when {
                    confirm && destructive -> HomeControls.pill(this, tokens, tokens.danger, tokens.buttonDangerText)
                    confirm -> HomeControls.pill(this, tokens, tokens.primaryButtonFill, tokens.buttonPrimaryText)
                    else -> HomeControls.pill(this, tokens, tokens.appSurfaceRaised, tokens.textPrimary)
                }
                setOnClickListener { window.finish { action.click?.onClick(window, action.which) } }
            }
        }
        val available = minOf(dp(560), activity.window.decorView.width - dp(16)) - dp(32)
        val vertical = buttons.maxOf { it.paint.measureText(it.text.toString()) + dp(24) } * buttons.size > available
        row.orientation = if (vertical) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        val ordered = if (vertical) buttons.reversed() else buttons
        ordered.forEachIndexed { index, button ->
            val lp = if (vertical) LinearLayout.LayoutParams(-1, -2) else LinearLayout.LayoutParams(0, -2, 1f)
            if (index > 0) {
                if (vertical) lp.topMargin = dp(8) else lp.marginStart = dp(8)
            }
            row.addView(button, lp)
        }
        sheet.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
    }
}

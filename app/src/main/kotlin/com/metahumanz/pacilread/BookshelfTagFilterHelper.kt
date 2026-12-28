package com.metahumanz.pacilread

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckedTextView
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import com.metahumanz.pacilread.BookshelfFilter.TagMatchMode
import com.metahumanz.pacilread.model.BookRecord
import com.metahumanz.pacilread.theme.AppThemeStylist
import com.metahumanz.pacilread.theme.AppThemeTokens
import com.metahumanz.pacilread.theme.ThemeModeHelper
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 轻量原生风格的书架标签筛选与建议辅助工具。
 *
 * 严格遵循 PacilRead 原生 `bg_app_dialog` / `AppChromeCompactToggleButton` / `bg_app_input` 设计语言，
 * 标签圆角跟随当前主题 `tokens.buttonRadiusDp`（曜白保持 0dp 直角）。
 */
object BookshelfTagFilterHelper {

    fun chipRadiusPx(tokens: AppThemeTokens, density: Float): Float =
        if (tokens.buttonRadiusDp == 0) 0f else min(tokens.buttonRadiusDp, 6) * density

    /**
     * 原生清爽「全部标签」多选弹窗（供标签数量较多时点「全部 ▾」打开）。
     */
    fun showAllTagsDialog(
        activity: Activity,
        allBooks: List<BookRecord>,
        initialSelectedTags: Set<String>,
        initialMode: TagMatchMode,
        onApply: (Set<String>, TagMatchMode) -> Unit,
    ) {
        val tokens = ThemeModeHelper.resolveAppTokens(activity)
        val tagCounts = BookshelfFilter.collectTagCounts(allBooks)
        val allEntries = LinkedHashMap<String, Int>()
        for ((tag, count) in tagCounts) allEntries[tag] = count
        for (extra in initialSelectedTags) {
            if (!allEntries.containsKey(extra)) allEntries[extra] = 0
        }

        if (allEntries.isEmpty()) {
            val emptyDialog = AlertDialog.Builder(activity)
                .setTitle(R.string.bookshelf_tag_filter_title)
                .setMessage(R.string.bookshelf_tag_filter_empty)
                .setPositiveButton(android.R.string.ok, null)
                .create()
            emptyDialog.show()
            AppThemeStylist.applyToDialog(activity, emptyDialog.findViewById(android.R.id.content), forReader = false)
            return
        }

        val workingTags = LinkedHashSet(initialSelectedTags)
        var workingMode = initialMode
        var keyword = ""

        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(activity, 20), dp(activity, 10), dp(activity, 20), dp(activity, 4))
        }

        // 标签总数超过 12 个时才展示搜索框，保持弹窗轻简
        val searchInput = if (allEntries.size > 12) {
            EditText(activity).apply {
                hint = "筛选标签名..."
                isSingleLine = true
                textSize = 14f
                setTextColor(tokens.textPrimary)
                setHintTextColor(tokens.textMuted)
                background = AppThemeStylist.createSurfaceDrawable(activity, tokens, AppThemeStylist.ROLE_INPUT)
                setPadding(dp(activity, 12), dp(activity, 9), dp(activity, 12), dp(activity, 9))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply { bottomMargin = dp(activity, 10) }
            }.also(content::addView)
        } else null

        // 两枚原生并排按钮切换 且 / 或
        val modeRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = dp(activity, 8) }
        }
        val modeAllBtn = Button(activity).apply {
            text = "匹配全部（且）"
            textSize = 12.5f
            isAllCaps = false
            minimumWidth = 0
            minimumHeight = 0
        }
        val modeAnyBtn = Button(activity).apply {
            text = "匹配任意（或）"
            textSize = 12.5f
            isAllCaps = false
            minimumWidth = 0
            minimumHeight = 0
        }
        modeRow.addView(modeAllBtn, LinearLayout.LayoutParams(0, dp(activity, 38), 1f))
        modeRow.addView(modeAnyBtn, LinearLayout.LayoutParams(0, dp(activity, 38), 1f).apply { marginStart = dp(activity, 8) })
        content.addView(modeRow)

        val refreshModeButtons = {
            AppUiUtils.styleToggleButton(activity, modeAllBtn, workingMode == TagMatchMode.ALL)
            AppUiUtils.styleToggleButton(activity, modeAnyBtn, workingMode == TagMatchMode.ANY)
        }
        modeAllBtn.setOnClickListener {
            workingMode = TagMatchMode.ALL
            refreshModeButtons()
        }
        modeAnyBtn.setOnClickListener {
            workingMode = TagMatchMode.ANY
            refreshModeButtons()
        }
        refreshModeButtons()

        // 原生多选列表
        val visibleTags = ArrayList<String>()
        val listView = ListView(activity).apply {
            choiceMode = ListView.CHOICE_MODE_MULTIPLE
            dividerHeight = max(1, dp(activity, 1) / 2)
            overScrollMode = View.OVER_SCROLL_NEVER
            val maxHeight = (activity.resources.displayMetrics.heightPixels * 0.42f).roundToInt()
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                maxHeight.coerceAtMost(allEntries.size * dp(activity, 48) + dp(activity, 8)),
            )
        }

        val adapter = object : ArrayAdapter<String>(
            activity,
            android.R.layout.simple_list_item_multiple_choice,
            ArrayList<String>(),
        ) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = super.getView(position, convertView, parent)
                if (view is CheckedTextView) {
                    view.setTextColor(tokens.textPrimary)
                    view.textSize = 14f
                    view.gravity = Gravity.CENTER_VERTICAL
                    view.minHeight = dp(activity, 44)
                    view.checkMarkTintList = android.content.res.ColorStateList(
                        arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                        intArrayOf(tokens.primary, tokens.textMuted),
                    )
                }
                return view
            }
        }
        listView.adapter = adapter

        val refreshList = {
            val normalized = keyword.trim().lowercase(Locale.ROOT)
            visibleTags.clear()
            adapter.clear()
            for ((tag, count) in allEntries) {
                if (normalized.isEmpty() || tag.lowercase(Locale.ROOT).contains(normalized)) {
                    visibleTags.add(tag)
                    adapter.add("$tag ($count)")
                }
            }
            adapter.notifyDataSetChanged()
            for (i in visibleTags.indices) {
                listView.setItemChecked(i, visibleTags[i] in workingTags)
            }
        }

        listView.setOnItemClickListener { _, _, position, _ ->
            val tag = visibleTags.getOrNull(position) ?: return@setOnItemClickListener
            if (listView.isItemChecked(position)) {
                workingTags.add(tag)
            } else {
                workingTags.remove(tag)
            }
        }

        searchInput?.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                keyword = s?.toString().orEmpty()
                refreshList()
            }
        })

        content.addView(listView)
        refreshList()

        val dialog = AlertDialog.Builder(activity)
            .setTitle(R.string.bookshelf_tag_filter_title)
            .setView(content)
            .setNeutralButton(R.string.bookshelf_tag_filter_clear) { _, _ ->
                onApply(emptySet(), workingMode)
            }
            .setNegativeButton("取消", null)
            .setPositiveButton(R.string.bookshelf_tag_filter_apply) { _, _ ->
                onApply(HashSet(workingTags), workingMode)
            }
            .create()
        dialog.show()
        AppThemeStylist.applyToDialog(activity, dialog.findViewById(android.R.id.content), forReader = false)
    }

    /**
     * 在分类或批量打标签输入框下方附加一行可横向滚动的「已有标签快捷点选」。
     * 圆角严格跟随当前主题 `tokens.buttonRadiusDp`（曜白保持直角）。
     */
    fun appendExistingTagSuggestions(
        context: Context,
        parent: LinearLayout,
        tagCounts: List<Pair<String, Int>>,
        targetInput: EditText,
        tokens: AppThemeTokens = ThemeModeHelper.resolveAppTokens(context),
    ) {
        if (tagCounts.isEmpty()) return
        val density = context.resources.displayMetrics.density
        val radiusPx = chipRadiusPx(tokens, density)
        val strokePx = if (tokens.borderStrengthPercent <= 2) 0 else max(1, dp(context, 1))

        parent.addView(TextView(context).apply {
            text = "点击快捷添加已有标签"
            textSize = 11.5f
            setTextColor(tokens.textMuted)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(context, 10) }
        })

        val scroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(context, 6) }
        }
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        for ((index, entry) in tagCounts.take(24).withIndex()) {
            val tag = entry.first
            val chip = TextView(context).apply {
                text = tag
                textSize = 12f
                maxLines = 1
                setTextColor(tokens.buttonSecondaryText)
                background = AppThemeStylist.createRoundedDrawable(
                    fillColor = tokens.softButtonFill,
                    strokeColor = tokens.softButtonStroke,
                    strokeWidthPx = strokePx,
                    radiusPx = radiusPx,
                )
                setPadding(dp(context, 10), dp(context, 5), dp(context, 10), dp(context, 5))
                setOnClickListener {
                    val existing = targetInput.text?.toString().orEmpty()
                        .split(Regex("[,，]"))
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                    if (tag !in existing) {
                        val next = (existing + tag).joinToString(", ")
                        targetInput.setText(next)
                        targetInput.setSelection(next.length)
                    }
                }
            }
            row.addView(chip, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { if (index > 0) leftMargin = dp(context, 6) })
        }
        scroll.addView(row)
        parent.addView(scroll)
    }

    private fun dp(context: Context, value: Int): Int =
        (context.resources.displayMetrics.density * value).roundToInt()
}

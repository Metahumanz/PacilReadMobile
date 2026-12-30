package com.metahumanz.pacilread

import android.app.Activity
import android.content.Context
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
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
import com.metahumanz.pacilread.ui.GlassPanelControls
import com.metahumanz.pacilread.ui.HomeControls
import com.metahumanz.pacilread.theme.ThemeModeHelper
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

    enum class Tab(val label: String) { TAGS("标签"), SERIES("系列"), STATUS("状态") }

    fun showFilters(
        activity: Activity, source: View, books: List<BookRecord>, query: String,
        initialTab: Tab, initialTags: Set<String>, initialMode: TagMatchMode,
        initialSeries: String, initialStatus: String,
        onApply: (Set<String>, TagMatchMode, String, String) -> Unit,
    ) {
        val tokens = ThemeModeHelper.resolveAppTokens(activity)
        val tags = LinkedHashSet(initialTags)
        var mode = initialMode
        var series = initialSeries
        var status = initialStatus
        var tab = initialTab
        val counts = BookshelfFilter.collectTagCounts(books).toMap(LinkedHashMap())
        tags.forEach { counts.putIfAbsent(it, 0) }
        val seriesNames = books.mapNotNull { it.series?.trim() }.filter { it.isNotEmpty() }.toSortedSet()
        if (series.isNotEmpty()) seriesNames.add(series)
        val choices = mapOf(
            Tab.TAGS to counts.map { it.key to "${it.key}  ·  ${it.value}" },
            Tab.SERIES to listOf("" to "全部系列") + seriesNames.map { it to it },
            Tab.STATUS to listOf("" to "全部状态", BookRecord.STATUS_UNREAD to "未读",
                BookRecord.STATUS_READING to "阅读中", BookRecord.STATUS_FINISHED to "已读完"),
        )
        val header = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        val glass = tokens.glassPanelsEnabled
        fun row(labels: List<String>): List<Button> {
            val strip = LinearLayout(activity)
            if (glass) {
                GlassPanelControls.segmentTrack(strip, tokens)
                header.addView(strip, LinearLayout.LayoutParams(-1, -2).apply {
                    bottomMargin = dp(activity, 8)
                })
            } else header.addView(strip)
            return labels.mapIndexed { index, label ->
                Button(activity).apply {
                    text = label
                    textSize = 13f
                    setPadding(0, 0, 0, 0)
                    strip.addView(this, LinearLayout.LayoutParams(0, dp(activity, 42), 1f).apply {
                        if (!glass) {
                            if (index > 0) marginStart = dp(activity, 6)
                            bottomMargin = dp(activity, 8)
                        }
                    })
                }
            }
        }
        val tabs = row(Tab.values().map { it.label })
        val modes = row(listOf("同时包含", "包含任一"))
        fun setChoice(button: Button, selected: Boolean) {
            if (glass) GlassPanelControls.segment(button, tokens, selected)
            else AppUiUtils.styleToggleButton(activity, button, selected)
        }
        val search = EditText(activity).apply {
            isSingleLine = true
            textSize = 14f
            setTextColor(tokens.textPrimary)
            setHintTextColor(tokens.textMuted)
            background = AppThemeStylist.createSurfaceDrawable(activity, tokens, AppThemeStylist.ROLE_INPUT)
            setPadding(dp(activity, 12), dp(activity, 9), dp(activity, 12), dp(activity, 9))
        }
        if (glass) GlassPanelControls.input(search, tokens)
        header.addView(search)
        val summary = TextView(activity).apply {
            setTextColor(if (glass) tokens.textSecondary else tokens.textMuted)
            textSize = 13f
            setPadding(0, dp(activity, 6), 0, dp(activity, 6))
        }
        header.addView(summary)
        val list = object : ListView(activity) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                val maxHeight = (resources.displayMetrics.heightPixels * 0.52f).roundToInt()
                val available = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED) maxHeight
                    else min(maxHeight, MeasureSpec.getSize(heightMeasureSpec))
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(available, MeasureSpec.AT_MOST))
            }
        }.apply {
            itemsCanFocus = true
            addHeaderView(header, null, false)
            dividerHeight = 0
        }
        var visible = emptyList<Pair<String, String>>()
        fun selected(key: String) = when (tab) {
            Tab.TAGS -> key in tags
            Tab.SERIES -> key == series
            Tab.STATUS -> key == status
        }
        val adapter = object : android.widget.BaseAdapter() {
            override fun getCount() = visible.size
            override fun getItem(position: Int) = visible[position]
            override fun getItemId(position: Int) = position.toLong()
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val (key, name) = getItem(position)
                return (convertView as? CheckedTextView ?: CheckedTextView(activity)).apply {
                    isChecked = selected(key)
                    text = name
                    textSize = 15f
                    gravity = Gravity.CENTER_VERTICAL
                    minHeight = dp(activity, 46)
                    setTextColor(if (isChecked) tokens.primary else tokens.textPrimary)
                    setCheckMarkDrawable(if (isChecked) R.drawable.ic_filter_selected else 0)
                    checkMarkTintList = android.content.res.ColorStateList.valueOf(tokens.primary)
                }
            }
        }
        list.adapter = adapter
        fun refresh() {
            tabs.forEachIndexed { index, button ->
                val item = Tab.values()[index]
                val active = when (item) {
                    Tab.TAGS -> tags.isNotEmpty()
                    Tab.SERIES -> series.isNotEmpty()
                    Tab.STATUS -> status.isNotEmpty()
                }
                button.text = item.label + if (active) " ✓" else ""
                setChoice(button, item == tab)
            }
            (modes.first().parent as View).visibility = if (tab == Tab.TAGS && counts.size >= 2) View.VISIBLE else View.GONE
            setChoice(modes[0], mode == TagMatchMode.ALL)
            setChoice(modes[1], mode == TagMatchMode.ANY)
            val options = choices.getValue(tab)
            search.visibility = if (options.size > 10) View.VISIBLE else View.GONE
            search.hint = "搜索${tab.label}"
            visible = options.filter { it.first.isEmpty() || it.first.contains(search.text.trim(), true) }
            val count = BookshelfFilter.countMatches(books, query, tags, series, status, mode)
            summary.text = when {
                options.isEmpty() -> "暂无标签，可在书籍分类中添加"
                visible.isEmpty() -> "没有匹配的标签"
                else -> "符合条件的书籍  ·  $count 本"
            }
            adapter.notifyDataSetChanged()
        }
        tabs.forEachIndexed { index, button ->
            button.setOnClickListener {
                tab = Tab.values()[index]
                search.text.clear()
                refresh()
            }
        }
        modes[0].setOnClickListener { mode = TagMatchMode.ALL; refresh() }
        modes[1].setOnClickListener { mode = TagMatchMode.ANY; refresh() }
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) = refresh()
        })
        list.setOnItemClickListener { _, _, position, _ ->
            val key = visible.getOrNull(position - list.headerViewsCount)?.first ?: return@setOnItemClickListener
            when (tab) {
                Tab.TAGS -> if (!tags.add(key)) tags.remove(key)
                Tab.SERIES -> series = key
                Tab.STATUS -> status = key
            }
            refresh()
        }
        refresh()
        activity.showShelfPanel(source, "书架筛选", list, "应用",
            reset = { onApply(emptySet(), mode, "", "") }) {
            onApply(tags, mode, series, status)
        }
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
            text = "点按标签即可添加或移除"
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
                setPadding(dp(context, 10), dp(context, 5), dp(context, 10), dp(context, 5))
                setOnClickListener {
                    val existing = targetInput.text?.toString().orEmpty()
                        .split(Regex("[,，]"))
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                    val next = (if (tag in existing) existing - tag else existing + tag).joinToString(", ")
                    targetInput.setText(next)
                    targetInput.setSelection(next.length)
                }
            }
            row.addView(chip, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { if (index > 0) leftMargin = dp(context, 6) })
        }
        fun markSelected() {
            val selected = targetInput.text.toString().split(',', '，').map { it.trim() }.toSet()
            for (i in 0 until row.childCount) {
                val chip = row.getChildAt(i) as TextView
                chip.isSelected = chip.text.toString() in selected
                if (tokens.glassPanelsEnabled) {
                    HomeControls.pill(chip, tokens, if (chip.isSelected) tokens.primary else tokens.softButtonFill,
                        if (chip.isSelected) tokens.buttonPrimaryText else tokens.buttonSecondaryText)
                    continue
                }
                chip.setTextColor(if (chip.isSelected) tokens.buttonPrimaryText else tokens.buttonSecondaryText)
                chip.background = AppThemeStylist.createRoundedDrawable(
                    if (chip.isSelected) tokens.primary else tokens.softButtonFill,
                    tokens.softButtonStroke, strokePx, radiusPx,
                )
            }
        }
        targetInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) = markSelected()
        })
        markSelected()
        scroll.addView(row)
        parent.addView(scroll)
    }

    private fun dp(context: Context, value: Int): Int =
        (context.resources.displayMetrics.density * value).roundToInt()
}

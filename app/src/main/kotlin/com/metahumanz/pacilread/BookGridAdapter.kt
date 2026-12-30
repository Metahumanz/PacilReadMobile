package com.metahumanz.pacilread

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.metahumanz.pacilread.model.BookRecord
import com.metahumanz.pacilread.theme.AppThemeStylist
import com.metahumanz.pacilread.theme.AppThemeTokens
import com.metahumanz.pacilread.theme.DynamicPaletteEngine
import com.metahumanz.pacilread.theme.ThemeModeHelper
import com.metahumanz.pacilread.ui.BookCoverViewHelper
import java.text.DateFormat
import java.util.Date
import java.util.Locale

open class BookGridAdapter(context: Context) : BaseAdapter() {
    private val inflater = LayoutInflater.from(context)
    private val dateFormat = DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.SIMPLIFIED_CHINESE)
    private val books = ArrayList<BookRecord>()
    private val selectedBookIds = HashSet<Long>()
    private var showAddEntry = true

    fun setItems(items: List<BookRecord>) {
        books.clear()
        books.addAll(items)
        notifyDataSetChanged()
    }

    fun setShowAddEntry(showAddEntry: Boolean) {
        if (this.showAddEntry == showAddEntry) return
        this.showAddEntry = showAddEntry
        notifyDataSetChanged()
    }

    fun setSelectedBookIds(selectedIds: Set<Long>?) {
        selectedBookIds.clear()
        if (selectedIds != null) selectedBookIds.addAll(selectedIds)
        notifyDataSetChanged()
    }

    fun isAddPosition(position: Int): Boolean = showAddEntry && position == books.size

    override fun getViewTypeCount(): Int = 2
    override fun getItemViewType(position: Int): Int = if (isAddPosition(position)) TYPE_ADD else TYPE_BOOK
    override fun getCount(): Int = books.size + if (showAddEntry) 1 else 0
    override fun getItem(position: Int): BookRecord? = if (isAddPosition(position)) null else books[position]
    override fun getItemId(position: Int): Long = getItem(position)?.id ?: -1L

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        var itemView = convertView
        val tokens = ThemeModeHelper.resolveAppTokens(parent.context)
        if (getItemViewType(position) == TYPE_ADD) {
            if (itemView == null) itemView = inflater.inflate(R.layout.item_book_add, parent, false)
            AppThemeStylist.applyToHierarchyIfNeeded(parent.context, itemView, tokens)
            return itemView
        }

        val holder: BookViewHolder
        if (itemView == null) {
            itemView = inflater.inflate(R.layout.item_book_card, parent, false)
            holder = BookViewHolder(
                itemView.findViewById(R.id.text_title),
                itemView.findViewById(R.id.text_author),
                itemView.findViewById(R.id.layout_tags_container),
                itemView.findViewById(R.id.text_current_chapter),
                itemView.findViewById(R.id.text_meta),
                itemView.findViewById(R.id.text_pin),
                itemView.findViewById(R.id.text_cover_fallback),
                itemView.findViewById(R.id.text_type),
                itemView.findViewById(R.id.image_cover),
                itemView.findViewById(R.id.container_book_card),
            )
            itemView.tag = holder
        } else {
            holder = itemView.tag as BookViewHolder
        }

        val book = requireNotNull(getItem(position))
        val selected = selectedBookIds.contains(book.id)
        AppThemeStylist.applyToHierarchyIfNeeded(parent.context, itemView, tokens)
        val density = parent.context.resources.displayMetrics.density
        holder.card.background = if (selected) {
            AppThemeStylist.createRoundedDrawable(
                fillColor = DynamicPaletteEngine.blend(tokens.appSurface, tokens.primary, if (tokens.isDark) 0.16f else 0.08f),
                strokeColor = tokens.primary,
                strokeWidthPx = Math.max(2, Math.round(density * 1.8f)),
                radiusPx = tokens.cardRadiusDp * density,
            )
        } else {
            AppThemeStylist.createSurfaceDrawable(parent.context, tokens, AppThemeStylist.ROLE_CARD)
        }
        holder.card.setTag(R.id.tag_dynamic_surface_role, AppThemeStylist.ROLE_CARD)
        holder.title.text = if (book.title.isNullOrBlank()) "未命名书籍" else book.title
        holder.author.setTextColor(tokens.textSecondary)
        holder.currentChapter.setTextColor(tokens.textSecondary)
        holder.meta.setTextColor(tokens.textSecondary)
        holder.author.text = if (book.author.isNullOrBlank()) "未知作者" else book.author
        bindTagCapsules(holder.tagsContainer, book.tags.orEmpty(), tokens, maxVisible = 2)
        holder.currentChapter.text = currentChapterText(book)
        holder.meta.text = if (book.lastReadAt > 0) {
            "最近阅读 ${dateFormat.format(Date(book.lastReadAt))}"
        } else {
            "尚未阅读"
        }
        holder.pin.visibility = if (book.pinned) View.VISIBLE else View.GONE
        holder.type.text = typeLabel(book.bookType)
        BookCoverViewHelper.bindCover(holder.cover, holder.coverFallback, book.coverPath, book.title)
        return itemView
    }

    private fun currentChapterText(book: BookRecord): String {
        if (book.chapterCount <= 0) return "未生成章节"
        val title = book.currentChapterTitle
        return if (title.isNullOrBlank()) "未命名章节" else title.trim()
    }

    private fun typeLabel(bookType: String?): String = when {
        "epub".equals(bookType, ignoreCase = true) -> "EPUB"
        "pdf".equals(bookType, ignoreCase = true) -> "PDF"
        else -> "TXT"
    }

    private class BookViewHolder(
        val title: TextView,
        val author: TextView,
        val tagsContainer: LinearLayout,
        val currentChapter: TextView,
        val meta: TextView,
        val pin: TextView,
        val coverFallback: TextView,
        val type: TextView,
        val cover: ImageView,
        val card: View,
    )

    companion object {
        private const val TYPE_BOOK = 0
        private const val TYPE_ADD = 1

        /**
         * 网格卡片与列表项共用的标签胶囊渲染器（按标签与主题签名缓存复用，避免滚动闪烁）。
         */
        fun bindTagCapsules(
            container: LinearLayout,
            rawTags: List<String>,
            tokens: AppThemeTokens,
            maxVisible: Int,
        ) {
            val tags = rawTags.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            if (tags.isEmpty()) {
                container.visibility = View.GONE
                container.tag = ""
                return
            }
            container.visibility = View.VISIBLE
            val cacheKey = "${tokens.signature}|$maxVisible|${tags.joinToString("\u0001")}"
            if (container.tag == cacheKey && container.childCount > 0) return
            container.tag = cacheKey
            container.removeAllViews()

            val context = container.context
            val density = context.resources.displayMetrics.density
            val shown = tags.take(maxVisible)
            val overflow = tags.size - shown.size
            // 严格跟随当前主题圆角语言（曜白 0dp 直角，极夜微圆角，云白柔和圆角）
            val chipRadius = BookshelfTagFilterHelper.chipRadiusPx(tokens, density)
            val hPad = Math.round(density * 6f)
            val vPad = Math.round(density * 2f)
            val gap = Math.round(density * 4f)

            for ((index, tag) in shown.withIndex()) {
                val chip = TextView(context).apply {
                    text = tag
                    textSize = 10f
                    maxLines = 1
                    maxWidth = Math.round(density * 72f)
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    setTextColor(tokens.badgeText)
                    background = AppThemeStylist.createRoundedDrawable(
                        fillColor = tokens.primaryContainer,
                        strokeColor = 0,
                        strokeWidthPx = 0,
                        radiusPx = chipRadius,
                    )
                    setPadding(hPad, vPad, hPad, vPad)
                }
                val lp = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply {
                    if (index > 0) leftMargin = gap
                }
                container.addView(chip, lp)
            }
            if (overflow > 0) {
                val more = TextView(context).apply {
                    text = "+$overflow"
                    textSize = 10f
                    maxLines = 1
                    setTextColor(tokens.textSecondary)
                    background = AppThemeStylist.createRoundedDrawable(
                        fillColor = tokens.appSurfaceSecondary,
                        strokeColor = tokens.border,
                        strokeWidthPx = 1,
                        radiusPx = chipRadius,
                    )
                    setPadding(hPad, vPad, hPad, vPad)
                }
                container.addView(more, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { leftMargin = gap })
            }
        }
    }
}

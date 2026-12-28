package com.metahumanz.pacilread

import android.app.Activity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.ImageView
import android.widget.ListView
import android.widget.ScrollView
import android.widget.TextView
import com.metahumanz.pacilread.storage.SettingsStore
import com.metahumanz.pacilread.theme.ThemeModeHelper
import com.metahumanz.pacilread.ui.LiquidGlassNavBarView

class HomeBottomNavigationController(
    private val activity: Activity,
    private val settingsStore: SettingsStore,
    private val resolver: HomeNavigationResolver,
    private val callback: Callback,
) {
    interface Callback {
        fun onBottomPageSelected(page: Int)
        fun onBottomScrubPosition(position: Float) {}
        fun onBottomScrubFinished(targetIndex: Int) {}
    }

    private val bottomNavigation: View? = activity.findViewById(R.id.bottom_navigation)
    private val liquidNavBar: LiquidGlassNavBarView? = bottomNavigation as? LiquidGlassNavBarView
    private val pageContainer: View? = activity.findViewById(R.id.page_container)
    private val backupOverlay: View? = activity.findViewById(R.id.layout_backup_progress)
    private val gridBooks: GridView? = activity.findViewById(R.id.grid_books)
    private val listBooks: ListView? = activity.findViewById(R.id.list_books)
    private val statsScroll: ScrollView? = activity.findViewById(R.id.section_reading_stats)
    private val bookmarksScroll: ScrollView? = activity.findViewById(R.id.section_bookmarks)
    private val settingsScroll: ScrollView? = activity.findViewById(R.id.section_home_settings)

    private val bookshelfItem = NavItem(
        activity.findViewById(R.id.nav_home_bookshelf),
        activity.findViewById(R.id.nav_home_bookshelf_icon),
        activity.findViewById(R.id.nav_home_bookshelf_label),
        HomeNavigationController.PAGE_BOOKSHELF,
    )
    private val statsItem = NavItem(
        activity.findViewById(R.id.nav_home_stats),
        activity.findViewById(R.id.nav_home_stats_icon),
        activity.findViewById(R.id.nav_home_stats_label),
        HomeNavigationController.PAGE_STATS,
    )
    private val bookmarksItem = NavItem(
        activity.findViewById(R.id.nav_home_bookmarks),
        activity.findViewById(R.id.nav_home_bookmarks_icon),
        activity.findViewById(R.id.nav_home_bookmarks_label),
        HomeNavigationController.PAGE_BOOKMARKS,
    )
    private val settingsItem = NavItem(
        activity.findViewById(R.id.nav_home_settings),
        activity.findViewById(R.id.nav_home_settings_icon),
        activity.findViewById(R.id.nav_home_settings_label),
        HomeNavigationController.PAGE_SETTINGS,
    )

    private var activePages: List<Int> = emptyList()
    private var lastScrollPosition = 0f

    init {
        bindClicks()
        bindLiquidNavInteractions()
        bindBackdropScrollListeners()
    }

    fun update(activePages: List<Int>, currentPage: Int, effectiveMode: Int) {
        this.activePages = activePages
        val showBottom = effectiveMode == HomeNavigationResolver.MODE_BOTTOM
        bottomNavigation?.visibility = if (showBottom) View.VISIBLE else View.GONE
        setVisible(statsItem, activePages.contains(HomeNavigationController.PAGE_STATS))
        updateLabels()

        val tokens = ThemeModeHelper.resolveAppTokens(activity)
        val floatingActive = showBottom && tokens.floatingNavBar
        val liquidActive = showBottom && tokens.liquidGlassNavEnabled

        // 停靠底栏为 page_container 留出底栏高度；悬浮模式（含实色悬浮与液态玻璃）让内容真正穿透到胶囊下方
        (pageContainer?.layoutParams as? FrameLayout.LayoutParams)?.let { params ->
            val targetBottomMargin = when {
                !showBottom -> 0
                floatingActive -> 0
                else -> AppUiUtils.dp(activity, 58)
            }
            if (params.bottomMargin != targetBottomMargin) {
                params.bottomMargin = targetBottomMargin
                pageContainer.layoutParams = params
            }
        }

        // 同步调整各页面底部滚动留白，避免悬浮胶囊遮挡最后一项
        val extraBottomPadding = if (floatingActive) AppUiUtils.dp(activity, LIQUID_EXTRA_BOTTOM_PADDING_DP) else 0
        applyDynamicBottomPadding(gridBooks, extraBottomPadding)
        applyDynamicBottomPadding(listBooks, extraBottomPadding)
        applyDynamicBottomPadding(statsScroll, extraBottomPadding)
        applyDynamicBottomPadding(bookmarksScroll, extraBottomPadding)
        applyDynamicBottomPadding(settingsScroll, extraBottomPadding)

        // 同步调整备份进度浮条边距
        (backupOverlay?.layoutParams as? ViewGroup.MarginLayoutParams)?.let { params ->
            val targetMargin = AppUiUtils.dp(
                activity,
                when {
                    !showBottom -> 20
                    floatingActive -> 88
                    else -> 74
                },
            )
            if (params.bottomMargin != targetMargin) {
                params.bottomMargin = targetMargin
                backupOverlay.layoutParams = params
            }
        }

        val visibleItems = orderedVisibleItems(activePages)
        liquidNavBar?.bindBackdropSource(if (liquidActive) pageContainer else null)
        liquidNavBar?.applyConfig(
            tokens = tokens,
            visibleItemCount = visibleItems.size,
            activeSlots = visibleItems.mapNotNull { it.container },
            activeIcons = visibleItems.mapNotNull { it.icon },
            activeLabels = visibleItems.mapNotNull { it.label },
        )

        val currentIndex = activePages.indexOf(currentPage).coerceAtLeast(0).toFloat()
        lastScrollPosition = currentIndex
        updateSelection(currentPage)
        liquidNavBar?.setScrollPosition(currentIndex, false)
    }

    fun updateSelection(currentPage: Int) {
        val index = activePages.indexOf(currentPage)
        if (index >= 0) {
            lastScrollPosition = index.toFloat()
            liquidNavBar?.setScrollPosition(lastScrollPosition, false)
        }
    }

    fun updateScrollProgress(position: Float, dragging: Boolean) {
        lastScrollPosition = position
        liquidNavBar?.setScrollPosition(position, dragging)
    }

    fun requestBackdropRefresh() {
        liquidNavBar?.requestBackdropRefresh(throttled = true)
    }

    fun isTouchInBottomNavigation(event: MotionEvent?): Boolean =
        AppUiUtils.isMotionEventInsideView(bottomNavigation, event)

    private fun bindClicks() {
        bindBottomClick(bookshelfItem)
        bindBottomClick(statsItem)
        bindBottomClick(bookmarksItem)
        bindBottomClick(settingsItem)
    }

    private fun bindBottomClick(item: NavItem) {
        item.container?.setOnClickListener { callback.onBottomPageSelected(item.page) }
    }

    private fun bindLiquidNavInteractions() {
        liquidNavBar?.setInteractionListener(object : LiquidGlassNavBarView.InteractionListener {
            override fun onTabSelected(targetIndex: Int) {
                val targetPage = activePages.getOrNull(targetIndex) ?: return
                callback.onBottomPageSelected(targetPage)
            }

            override fun onScrubPosition(position: Float) {
                callback.onBottomScrubPosition(position)
            }

            override fun onScrubFinished(targetIndex: Int) {
                callback.onBottomScrubFinished(targetIndex)
            }
        })
    }

    private fun bindBackdropScrollListeners() {
        val listScrollListener = object : AbsListView.OnScrollListener {
            override fun onScrollStateChanged(view: AbsListView?, scrollState: Int) {
                liquidNavBar?.requestBackdropRefresh(throttled = true)
            }

            override fun onScroll(
                view: AbsListView?,
                firstVisibleItem: Int,
                visibleItemCount: Int,
                totalItemCount: Int,
            ) {
                liquidNavBar?.requestBackdropRefresh(throttled = true)
            }
        }
        gridBooks?.setOnScrollListener(listScrollListener)
        listBooks?.setOnScrollListener(listScrollListener)
        statsScroll?.setOnScrollChangeListener { _, _, _, _, _ ->
            liquidNavBar?.requestBackdropRefresh(throttled = true)
        }
        bookmarksScroll?.setOnScrollChangeListener { _, _, _, _, _ ->
            liquidNavBar?.requestBackdropRefresh(throttled = true)
        }
        settingsScroll?.setOnScrollChangeListener { _, _, _, _, _ ->
            liquidNavBar?.requestBackdropRefresh(throttled = true)
        }
    }

    private fun applyDynamicBottomPadding(view: View?, extraPx: Int) {
        view ?: return
        val baseBottom = view.getTag(R.id.tag_dynamic_base_bottom_padding) as? Int
            ?: view.paddingBottom.also { view.setTag(R.id.tag_dynamic_base_bottom_padding, it) }
        val targetBottom = baseBottom + extraPx
        if (view.paddingBottom != targetBottom) {
            view.setPadding(view.paddingLeft, view.paddingTop, view.paddingRight, targetBottom)
        }
        if (view is ViewGroup) {
            view.clipToPadding = false
        }
    }

    private fun orderedVisibleItems(pages: List<Int>): List<NavItem> {
        val result = ArrayList<NavItem>(pages.size)
        for (page in pages) {
            when (page) {
                HomeNavigationController.PAGE_BOOKSHELF -> result.add(bookshelfItem)
                HomeNavigationController.PAGE_STATS -> result.add(statsItem)
                HomeNavigationController.PAGE_BOOKMARKS -> result.add(bookmarksItem)
                HomeNavigationController.PAGE_SETTINGS -> result.add(settingsItem)
            }
        }
        return result
    }

    private fun updateLabels() {
        updateContent(bookshelfItem)
        updateContent(statsItem)
        updateContent(bookmarksItem)
        updateContent(settingsItem)
    }

    private fun updateContent(item: NavItem) {
        val container = item.container ?: return
        val label = resolver.labelForPage(item.page)
        container.contentDescription = label
        container.tooltipText = label
        item.label?.text = label
        item.icon?.setImageResource(resolver.iconResForPage(item.page))
    }

    private fun setVisible(item: NavItem, visible: Boolean) {
        item.container?.visibility = if (visible) View.VISIBLE else View.GONE
    }

    private class NavItem(
        val container: View?,
        val icon: ImageView?,
        val label: TextView?,
        val page: Int,
    )

    private companion object {
        const val LIQUID_EXTRA_BOTTOM_PADDING_DP = 88
    }
}

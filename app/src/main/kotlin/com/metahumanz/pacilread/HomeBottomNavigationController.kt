package com.metahumanz.pacilread

import android.app.Activity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.Button
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.metahumanz.pacilread.storage.SettingsStore
import com.metahumanz.pacilread.theme.AppThemeStylist
import com.metahumanz.pacilread.theme.DynamicPaletteEngine
import com.metahumanz.pacilread.theme.ThemeModeHelper
import com.metahumanz.pacilread.ui.GlassDockLayout
import com.metahumanz.pacilread.ui.GlassPanel
import com.metahumanz.pacilread.ui.GlassPanelControls
import com.metahumanz.pacilread.ui.GlassPanelStyle
import com.metahumanz.pacilread.ui.ShelfActionInsets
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

    private val root = activity.findViewById<FrameLayout>(R.id.main_root)
    private val homeContent = activity.findViewById<View>(R.id.home_root_content)
    private var glassVisible = false
    private var floatingVisible = false
    private val bottomNavigation: View? = activity.findViewById(R.id.bottom_navigation)
    private val liquidNavBar: LiquidGlassNavBarView? = bottomNavigation as? LiquidGlassNavBarView
    private val pageContainer: View? = activity.findViewById(R.id.page_container)
    private val backupOverlay: View? = activity.findViewById(R.id.layout_backup_progress)
    private val shelfBody = activity.findViewById<View>(R.id.bookshelf_body)
    private val shelfBottomInset = shelfBody.paddingBottom
    private val shelfItems = activity.findViewById<View>(R.id.bookshelf_items)
    private val batchBar = activity.findViewById<LinearLayout>(R.id.layout_bookshelf_batch_actions)
    private var glassBatch = false
    private val gridBooks: GridView? = activity.findViewById(R.id.grid_books)
    private val listBooks: ListView? = activity.findViewById(R.id.list_books)
    private val emptyShelf: ScrollView = activity.findViewById(R.id.layout_empty)
    private val statsScroll: ScrollView? = activity.findViewById(R.id.section_reading_stats)
    private val bookmarksScroll: ScrollView? = activity.findViewById(R.id.section_bookmarks)
    private val settingsPages: com.metahumanz.pacilread.ui.SettingsPages = activity.findViewById(R.id.settings_pages)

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
        batchBar.addOnLayoutChangeListener { _, _, t, _, b, _, oldT, _, oldB ->
            if (b - t != oldB - oldT && batchBar.visibility == View.VISIBLE) updateBottomSpace()
        }
        homeContent.setOnApplyWindowInsetsListener { _, insets ->
            // The root has already applied its safe padding. Only the scrolling
            // home layer may extend through a transparent gesture inset.
            updateBottomSpace()
            insets
        }
    }

    fun update(activePages: List<Int>, currentPage: Int, effectiveMode: Int) {
        this.activePages = activePages
        val showBottom = effectiveMode == HomeNavigationResolver.MODE_BOTTOM
        bottomNavigation?.visibility = if (showBottom) View.VISIBLE else View.GONE
        setVisible(statsItem, activePages.contains(HomeNavigationController.PAGE_STATS))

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

        glassVisible = liquidActive
        updateLabels()
        floatingVisible = floatingActive
        updateBatchBar()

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

    val isManaging get() = batchBar.visibility == View.VISIBLE

    fun previewSelectionBack(progress: Float) {
        if (!glassBatch) return
        batchBar.animate().cancel()
        batchBar.alpha = 1f - .6f * progress
        batchBar.scaleX = 1f - .1f * progress
        batchBar.scaleY = batchBar.scaleX
    }

    fun cancelSelectionBack() {
        if (glassBatch) batchBar.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(180).start()
    }

    fun updateBatchBar() {
        val tokens = ThemeModeHelper.resolveAppTokens(activity)
        val enabled = batchBar.visibility == View.VISIBLE && tokens.glassPanelsEnabled
        if (enabled || glassBatch) {
            batchBar.animate().cancel()
            batchBar.alpha = 1f
            batchBar.scaleX = 1f
            batchBar.scaleY = 1f
            if (enabled) GlassPanel.install(activity, batchBar, tokens, GlassPanelStyle.EDIT, shelfItems)
            else GlassPanel.remove(batchBar)
            val pad = if (enabled) AppUiUtils.dp(activity, 6) else 0
            batchBar.setPadding(pad * 2, pad, pad, pad)
            batchBar.elevation = if (enabled) pad.toFloat() else 0f
            for (index in 0 until batchBar.childCount) {
                val button = batchBar.getChildAt(index) as? Button ?: continue
                val danger = button.id == R.id.button_batch_delete
                if (enabled) {
                    val ink = if (danger) DynamicPaletteEngine.ensureContrast(tokens.danger, tokens.liquidGlassBase, 5.5)
                        else tokens.textPrimary
                    GlassPanelControls.action(button, ink, filled = true)
                } else {
                    GlassPanelControls.restore(button)
                    val role = if (danger) AppThemeStylist.ROLE_DANGER_BUTTON else AppThemeStylist.ROLE_OUTLINE_BUTTON
                    AppThemeStylist.styleActionButton(activity, button, role, tokens)
                }
            }
        }
        glassBatch = enabled
        updateBottomSpace()
    }

    private fun updateBottomSpace() {
        val bottomInset = root.paddingBottom
        val buttons = ViewCompat.getRootWindowInsets(root)
            ?.getInsets(WindowInsetsCompat.Type.tappableElement())?.bottom
        val layout = GlassDockLayout.resolve(
            glassVisible, activity.resources.displayMetrics.density, bottomInset,
            buttons?.let { it > 0 } ?: (bottomInset > AppUiUtils.dp(activity, 32)),
        )
        val extend = layout.extension
        val liftSpace = layout.bottomMargin
        root.clipToPadding = extend == 0
        val contentParams = homeContent.layoutParams as FrameLayout.LayoutParams
        if (contentParams.bottomMargin != -extend) {
            contentParams.bottomMargin = -extend
            homeContent.layoutParams = contentParams
        }
        liquidNavBar?.setGlassBottomSpace(liftSpace)
        // 同步调整各页面底部滚动留白，避免悬浮胶囊遮挡最后一项
        val extraBottomPadding = if (floatingVisible) AppUiUtils.dp(activity, LIQUID_EXTRA_BOTTOM_PADDING_DP) + liftSpace else 0
        // The glass samples all the way to the system inset. Keep the shelf's
        // breathing room after the final row, not across the bottom of every cover.
        val bottom = if (glassVisible) 0 else shelfBottomInset
        if (shelfBody.paddingBottom != bottom) {
            shelfBody.setPadding(shelfBody.paddingLeft, shelfBody.paddingTop, shelfBody.paddingRight, bottom)
        }
        val batchInsets = ShelfActionInsets.resolve(
            visible = batchBar.visibility == View.VISIBLE,
            glass = glassBatch,
            dockHeight = if (floatingVisible) AppUiUtils.dp(activity, 62) else 0,
            dockBottom = when {
                !floatingVisible -> 0
                glassVisible -> liftSpace
                else -> AppUiUtils.dp(activity, 14)
            },
            parentPadding = bottom,
            barHeight = batchBar.height.takeIf { it > 0 } ?: AppUiUtils.dp(activity, if (glassBatch) 52 else 40),
            gap = AppUiUtils.dp(activity, 8),
            normalScroll = extraBottomPadding + shelfBottomInset - bottom,
        )
        fun applyMargin(view: View, margin: Int) {
            val params = view.layoutParams as FrameLayout.LayoutParams
            if (params.bottomMargin != margin) {
                params.bottomMargin = margin
                view.layoutParams = params
            }
        }
        applyMargin(batchBar, batchInsets.barBottom)
        applyMargin(shelfItems, batchInsets.itemsBottom)
        applyDynamicBottomPadding(gridBooks, batchInsets.scrollBottom)
        applyDynamicBottomPadding(listBooks, batchInsets.scrollBottom)
        applyDynamicBottomPadding(emptyShelf, batchInsets.scrollBottom)
        applyDynamicBottomPadding(statsScroll, extraBottomPadding)
        applyDynamicBottomPadding(bookmarksScroll, extraBottomPadding)
        settingsPages.applyBottomInset(extraBottomPadding)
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
        liquidNavBar?.requestBackdropRefresh()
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
                liquidNavBar?.requestBackdropRefresh()
            }

            override fun onScroll(
                view: AbsListView?,
                firstVisibleItem: Int,
                visibleItemCount: Int,
                totalItemCount: Int,
            ) {
                if (glassBatch) GlassPanel.refresh(batchBar)
                liquidNavBar?.requestBackdropRefresh()
            }
        }
        gridBooks?.setOnScrollListener(listScrollListener)
        listBooks?.setOnScrollListener(listScrollListener)
        emptyShelf.setOnScrollChangeListener { _, _, _, _, _ ->
            if (glassBatch) GlassPanel.refresh(batchBar)
            liquidNavBar?.requestBackdropRefresh()
        }
        statsScroll?.setOnScrollChangeListener { _, _, _, _, _ ->
            liquidNavBar?.requestBackdropRefresh()
        }
        bookmarksScroll?.setOnScrollChangeListener { _, _, _, _, _ ->
            liquidNavBar?.requestBackdropRefresh()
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
        item.icon?.setImageResource(resolver.iconResForPage(item.page, glassVisible))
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

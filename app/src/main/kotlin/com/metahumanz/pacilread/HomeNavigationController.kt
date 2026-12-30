package com.metahumanz.pacilread

import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.BackEventCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.metahumanz.pacilread.ui.SettingsPages
import com.metahumanz.pacilread.ui.ShelfAddButton
import com.metahumanz.pacilread.ui.TransitionMotionModeHelper
import android.view.MotionEvent
import android.view.View
import com.metahumanz.pacilread.storage.SettingsStore

class HomeNavigationController(
    private val activity: ComponentActivity,
    private val settingsStore: SettingsStore,
    private val callback: Callback,
) {
    interface Callback {
        fun isReadingTimeTrackingEnabled(): Boolean
        fun finishShelfManagement()
        fun onHomePageSelected(page: Int, syncFirst: Boolean)
    }

    private val activePages = ArrayList<Int>()
    private val rootView: View? = activity.findViewById(R.id.main_root)
    private val pageContainer: View? = activity.findViewById(R.id.page_container)
    private val sectionBookshelf: View? = activity.findViewById(R.id.section_bookshelf)
    private val shelfAdd = activity.findViewById<ShelfAddButton>(R.id.button_header_action)
    private val sectionReadingStats: View? = activity.findViewById(R.id.section_reading_stats)
    private val sectionBookmarks: View? = activity.findViewById(R.id.section_bookmarks)
    private val sectionSettings: View? = activity.findViewById(R.id.section_home_settings)
    private val loadingLayout: View? = activity.findViewById(R.id.layout_loading)
    private val sidebarBookshelfButton: View? = activity.findViewById(R.id.button_home_sidebar_bookshelf)
    private val sidebarStatsButton: View? = activity.findViewById(R.id.button_home_sidebar_stats)
    private val sidebarBookmarksButton: View? = activity.findViewById(R.id.button_home_sidebar_bookmarks)
    private val sidebarSettingsButton: View? = activity.findViewById(R.id.button_home_sidebar_settings)
    private val resolver = HomeNavigationResolver(activity, settingsStore, rootView)
    private lateinit var pagerController: HomePagerController
    private val bottomNavigationController = HomeBottomNavigationController(
        activity,
        settingsStore,
        resolver,
        object : HomeBottomNavigationController.Callback {
            override fun onBottomPageSelected(page: Int) = selectHomePage(page, true, page == PAGE_STATS)
            override fun onBottomScrubPosition(position: Float) {
                pagerController.scrubToPosition(position)
            }
            override fun onBottomScrubFinished(targetIndex: Int) {
                val targetPage = activePages.getOrNull(targetIndex) ?: PAGE_BOOKSHELF
                pagerController.settleFromScrub(targetIndex, targetPage == PAGE_STATS)
            }
        },
    )
    private val sidebarController = HomeSidebarController(
        activity,
        settingsStore,
        resolver,
    ) { page, animate -> selectHomePage(page, animate, page == PAGE_STATS) }

    private val settingsPages = activity.findViewById<SettingsPages>(R.id.settings_pages)
    private val pageBack = object : OnBackPressedCallback(false) {
        private var previewDrawer = false
        private var previewSelection = false

        override fun handleOnBackStarted(backEvent: BackEventCompat) {
            val fluid = TransitionMotionModeHelper.isFluidMode(settingsStore)
            previewDrawer = fluid && sidebarController.canPreviewBack
            previewSelection = fluid && !sidebarController.isDrawerOpen && currentPage == PAGE_BOOKSHELF &&
                bottomNavigationController.isManaging
            if (sidebarController.isDrawerOpen) return
            if (currentPage == PAGE_SETTINGS && settingsPages.canGoBack()) {
                settingsPages.beginPreview()
            } else if (fluid && currentPage != PAGE_BOOKSHELF) {
                pagerController.beginBackPreview(PAGE_BOOKSHELF)
            }
        }

        override fun handleOnBackProgressed(backEvent: BackEventCompat) {
            when {
                previewDrawer -> sidebarController.previewBack(backEvent.progress)
                previewSelection -> bottomNavigationController.previewSelectionBack(backEvent.progress)
                pagerController.previewingBack -> pagerController.previewBack(backEvent.progress)
                currentPage == PAGE_SETTINGS && !sidebarController.isDrawerOpen -> settingsPages.previewBack(backEvent.progress)
            }
        }

        override fun handleOnBackCancelled() {
            when {
                previewDrawer -> sidebarController.openDrawer()
                previewSelection -> bottomNavigationController.cancelSelectionBack()
                pagerController.previewingBack -> pagerController.cancelBackPreview()
                else -> settingsPages.resetPreview()
            }
            previewDrawer = false
            previewSelection = false
        }

        override fun handleOnBackPressed() {
            previewDrawer = false
            previewSelection = false
            if (sidebarController.onBackPressed()) return
            if (currentPage == PAGE_SETTINGS && settingsPages.goBack()) return
            if (currentPage != PAGE_BOOKSHELF) selectHomePage(PAGE_BOOKSHELF, true, false)
            else if (bottomNavigationController.isManaging) callback.finishShelfManagement()
        }
    }

    private var currentPage = PAGE_BOOKSHELF
    private var effectiveMode = HomeNavigationResolver.MODE_BOTTOM

    init {
        pagerController = HomePagerController(pageContainer, object : HomePagerController.Callback {
            override fun sectionForPage(page: Int): View? = this@HomeNavigationController.sectionForPage(page)

            override fun isTouchBlocked(event: MotionEvent): Boolean =
                loadingLayout == null || loadingLayout.visibility == View.VISIBLE ||
                    (currentPage == PAGE_SETTINGS && settingsPages.canGoBack()) ||
                    bottomNavigationController.isTouchInBottomNavigation(event)

            override fun onPageChanged(page: Int, syncFirst: Boolean) {
                currentPage = page
                callback.onHomePageSelected(page, syncFirst || page == PAGE_STATS)
                bottomNavigationController.requestBackdropRefresh()
            }

            override fun onSelectionChanged() {
                currentPage = this@HomeNavigationController.pagerController.currentPage
                updateNavigationSelection()
            }

            override fun onAnimationFrame() = bottomNavigationController.requestBackdropRefresh()

            override fun onScrollProgress(position: Float, dragging: Boolean) {
                bottomNavigationController.updateScrollProgress(position, dragging)
            }
        })
        activity.onBackPressedDispatcher.addCallback(activity, pageBack)
        sidebarController.onVisibilityChanged = ::updateBackHandling
        bindSidebarMenuButtons()
        setup()
    }

    fun getCurrentPage(): Int = currentPage

    fun updateBatchBar() {
        bottomNavigationController.updateBatchBar()
        updateBackHandling()
    }

    fun restoreHomePage(page: Int) = selectHomePage(page, false, false)

    fun refreshFromSettings() {
        activePages.clear()
        activePages.addAll(resolver.activePages(callback.isReadingTimeTrackingEnabled()))
        val previousMode = effectiveMode
        effectiveMode = resolver.resolveEffectiveMode()
        if (!activePages.contains(currentPage)) currentPage = PAGE_BOOKSHELF
        pagerController.setActivePages(activePages)
        pagerController.setCurrentPage(currentPage)
        sidebarController.setActivePages(activePages)
        bottomNavigationController.update(activePages, currentPage, effectiveMode)
        sidebarController.updateShell(effectiveMode, previousMode != effectiveMode)
        sidebarController.rebuild()
        updateSidebarMenuButtons()
        pagerController.showImmediate(currentPage)
        currentPage = pagerController.currentPage
        bottomNavigationController.requestBackdropRefresh()
    }

    private fun updateBackHandling() {
        // Only an unobstructed shelf should hand the gesture to Android's home transition.
        pageBack.isEnabled = currentPage != PAGE_BOOKSHELF || sidebarController.isDrawerOpen ||
            bottomNavigationController.isManaging
    }

    private var skipPageGesture = false

    private fun startsOnBackEdge(x: Float): Boolean {
        val window = activity.window.decorView
        val edges = ViewCompat.getRootWindowInsets(window)?.getInsets(WindowInsetsCompat.Type.systemGestures())
            ?: return false
        return x < edges.left || x >= window.width - edges.right
    }

    // The activity sees events before ViewGroup interception. Decide once, even if
    // the finger later leaves the slider or reaches the end of a horizontal list.
    private fun hitsHorizontalControl(view: View, x: Int, y: Int, bounds: android.graphics.Rect): Boolean {
        if (!view.isShown || !view.getGlobalVisibleRect(bounds) || !bounds.contains(x, y)) return false
        if (view is ShelfAddButton && view.glass) return true
        if (view is android.widget.AbsSeekBar || view is android.widget.HorizontalScrollView ||
            view is com.google.android.material.slider.Slider) return true
        if (view is android.view.ViewGroup) {
            for (i in view.childCount - 1 downTo 0) {
                if (hitsHorizontalControl(view.getChildAt(i), x, y, bounds)) return true
            }
        }
        return false
    }

    fun handleTouchEvent(event: MotionEvent): Boolean {
        if (shelfAdd?.menu != null) return false
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            // The system can send several MOVE events before it takes over a back swipe.
            // Do not drag the page or the drawer underneath the predictive preview.
            skipPageGesture = startsOnBackEdge(event.x) ||
                (!sidebarController.isDrawerOpen && !bottomNavigationController.isTouchInBottomNavigation(event) &&
                    sectionForPage(currentPage)?.let {
                        hitsHorizontalControl(it, event.x.toInt(), event.y.toInt(), android.graphics.Rect())
                    } == true)
        }
        if (skipPageGesture) return false
        if (sidebarController.handleTouchEvent(event)) return true
        return effectiveMode == HomeNavigationResolver.MODE_BOTTOM && pagerController.handleTouchEvent(event)
    }

    fun consumePendingChildTouchCancel(): Boolean = sidebarController.consumePendingChildTouchCancel()

    private fun setup() {
        rootView?.addOnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
            if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) refreshFromSettings()
        }
        refreshFromSettings()
    }

    private fun bindSidebarMenuButtons() {
        bindSidebarMenuButton(sidebarBookshelfButton)
        bindSidebarMenuButton(sidebarStatsButton)
        bindSidebarMenuButton(sidebarBookmarksButton)
        bindSidebarMenuButton(sidebarSettingsButton)
    }

    private fun bindSidebarMenuButton(button: View?) {
        button?.setOnClickListener { sidebarController.openDrawer() }
    }

    private fun updateSidebarMenuButtons() {
        val visibility = if (effectiveMode == HomeNavigationResolver.MODE_SLIDE_SIDEBAR) View.VISIBLE else View.GONE
        setVisibility(sidebarBookshelfButton, visibility)
        setVisibility(sidebarStatsButton, visibility)
        setVisibility(sidebarBookmarksButton, visibility)
        setVisibility(sidebarSettingsButton, visibility)
    }

    private fun setVisibility(view: View?, visibility: Int) {
        view?.visibility = visibility
    }

    private fun selectHomePage(page: Int, animate: Boolean, syncFirst: Boolean) {
        if (!activePages.contains(page)) return
        if (sidebarController.isDrawerOpen) sidebarController.closeDrawer()
        pagerController.selectPage(page, animate, syncFirst)
        currentPage = pagerController.currentPage
        updateNavigationSelection()
    }

    private fun updateNavigationSelection() {
        updateBackHandling()
        bottomNavigationController.updateSelection(currentPage)
        sidebarController.updateSelection(currentPage)
    }

    private fun sectionForPage(page: Int): View? = when (page) {
        PAGE_STATS -> sectionReadingStats
        PAGE_BOOKMARKS -> sectionBookmarks
        PAGE_SETTINGS -> sectionSettings
        PAGE_BOOKSHELF -> sectionBookshelf
        else -> null
    }

    companion object {
        const val PAGE_BOOKSHELF = 0
        const val PAGE_STATS = 1
        const val PAGE_BOOKMARKS = 2
        const val PAGE_SETTINGS = 3
    }
}

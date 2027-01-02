package com.metahumanz.pacilread

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.PopupWindow
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.documentfile.provider.DocumentFile
import com.metahumanz.pacilread.BookshelfFilter.TagMatchMode
import com.metahumanz.pacilread.export.BookExportNaming
import com.metahumanz.pacilread.importer.BookImportService
import com.metahumanz.pacilread.model.BookRecord
import com.metahumanz.pacilread.reader.search.BookSearchIndex
import com.metahumanz.pacilread.storage.JsonDatabase
import com.metahumanz.pacilread.storage.SettingsStore
import com.metahumanz.pacilread.sync.WebDavClient
import com.metahumanz.pacilread.sync.WebDavProgressSyncCoordinator
import com.metahumanz.pacilread.theme.AppThemeStylist
import com.metahumanz.pacilread.theme.ThemeModeHelper
import com.metahumanz.pacilread.theme.ThemedActivity
import com.metahumanz.pacilread.ui.GlassPanel
import com.metahumanz.pacilread.ui.GlassPanelControls
import com.metahumanz.pacilread.ui.HomeControls
import com.metahumanz.pacilread.ui.ShelfEmptyState
import com.metahumanz.pacilread.ui.TransitionMotionModeHelper
import com.metahumanz.pacilread.ui.bindSuggestions
import com.metahumanz.pacilread.ui.LaunchSourceTransition
import com.metahumanz.pacilread.util.CoverImageStore
import com.metahumanz.pacilread.util.FileAssetHelper
import java.io.File
import java.io.FileInputStream
import java.io.OutputStream
import java.util.Locale
import com.metahumanz.pacilread.BookshelfTagFilterHelper.Tab
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

class BookshelfActivity : ThemedActivity() {
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()
    private val progressPrefetchExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val allBooks: MutableList<BookRecord> = ArrayList()
    private val selectedBookIds: MutableSet<Long> = HashSet()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val pickBooksDirectory = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
        if (treeUri != null) {
            folderImportController?.startDirectoryImport(treeUri)
        }
    }

    private lateinit var databaseHelper: JsonDatabase
    private lateinit var settingsStore: SettingsStore
    private lateinit var progressSyncCoordinator: WebDavProgressSyncCoordinator
    private lateinit var importService: BookImportService
    private var folderImportController: BookshelfFolderImportController? = null
    private lateinit var listAdapter: BookListAdapter
    private lateinit var gridAdapter: BookGridAdapter
    private var homeNavigationController: HomeNavigationController? = null
    private var homeStatsPanelController: HomeStatsPanelController? = null
    private var homeBookmarksPanelController: HomeBookmarksPanelController? = null
    private var homeSettingsController: SettingsScreenController? = null
    private lateinit var listFooterView: View

    private lateinit var emptyLayout: ScrollView
    private lateinit var loadingLayout: LinearLayout
    private lateinit var searchInput: EditText
    private lateinit var gridBooks: GridView
    private lateinit var listBooks: ListView
    private lateinit var sectionTitle: TextView
    private lateinit var loadingText: TextView
    private var loadingSpinner: ProgressBar? = null
    private var loadingProgressBar: ProgressBar? = null
    private var loadingDetailText: TextView? = null
    private var loadingCancelButton: Button? = null
    private var tagStripRow: View? = null
    private var tagStripLayout: LinearLayout? = null
    private var tagMatchModeButton: Button? = null
    private var tagFilterMoreButton: Button? = null
    private var lastTagStripSignature: String = ""
    private lateinit var statsText: TextView
    private lateinit var emptyTitle: TextView
    private lateinit var emptyHint: TextView
    private lateinit var headerActionButton: Button
    private lateinit var headerManageButton: Button
    private lateinit var buttonModeCard: Button
    private lateinit var buttonModeList: Button
    private lateinit var emptyActionButton: Button
    private var containerSearch: View? = null
    private var iconSearch: View? = null
    private lateinit var bookshelfBatchActionsLayout: View
    private lateinit var filterSeriesButton: Button
    private lateinit var filterStatusButton: Button
    private lateinit var filterClearButton: Button
    private lateinit var batchClassifyButton: Button
    private lateinit var batchExportButton: Button
    private lateinit var batchDeleteButton: Button
    private lateinit var selectionCountText: TextView
    private var pendingCoverBookId = -1L
    private var booksLoaded = false
    private var booksLoading = false
    private var autoOpenConsumed = false
    @Volatile private var bookshelfDestroyed = false
    private var clearProgressPrefetchStatusRunnable: Runnable? = null
    private var progressPrefetchRunning = false
    private var progressPrefetchCurrent = 0
    private var progressPrefetchTotal = 0
    private var progressPrefetchFailed = false
    private var bookActionsPopup: PopupWindow? = null
    private var bookshelfManagementMode = false
    private var selectedTagFilters: Set<String> = emptySet()
    private var tagMatchMode = TagMatchMode.ALL
    private var selectedSeriesFilter = ""
    private var selectedStatusFilter = ""
    private var pendingExportBooks: MutableList<BookRecord> = ArrayList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_bookshelf)

        databaseHelper = JsonDatabase.getInstance(this)
        settingsStore = SettingsStore(this)
        progressSyncCoordinator = WebDavProgressSyncCoordinator(
            databaseHelper,
            settingsStore,
            WebDavClient(settingsStore),
        )
        importService = BookImportService(this)
        folderImportController = BookshelfFolderImportController(
            activity = this,
            databaseHelper = databaseHelper,
            importService = importService,
            executor = executor,
            host = object : BookshelfFolderImportController.Host {
                override fun isActive(): Boolean = isBookshelfActive()
                override fun runOnUi(action: Runnable) = runOnBookshelfUiThread(action)
                override fun currentBooksSnapshot(): List<BookRecord> = ArrayList(allBooks)
                override fun showProgress(
                    message: String,
                    detail: String?,
                    current: Int,
                    total: Int,
                    onCancel: (() -> Unit)?,
                ) = showDetailedLoading(message, detail, current, total, onCancel)
                override fun hideProgress() = hideLoading()
                override fun refreshBooks() = this@BookshelfActivity.refreshBooks()
                override fun showToast(message: String) = this@BookshelfActivity.showToast(message)
            },
        )

        if (savedInstanceState != null) {
            selectedSeriesFilter = savedInstanceState.getString("filter_series").orEmpty()
            selectedStatusFilter = savedInstanceState.getString("filter_status").orEmpty()
            selectedTagFilters = savedInstanceState.getStringArrayList(STATE_TAG_FILTERS).orEmpty().toSet()
            tagMatchMode = if (savedInstanceState.getBoolean(STATE_TAG_MATCH_ANY)) TagMatchMode.ANY else TagMatchMode.ALL
        }
        bindViews()
        updateFilterButtonLabels()
        setupAdapters()
        setupInteractions()
        setupHomeControllers()
        if (savedInstanceState != null && homeNavigationController != null) {
            homeNavigationController?.restoreHomePage(
                savedInstanceState.getInt(STATE_HOME_PAGE, HomeNavigationController.PAGE_BOOKSHELF),
            )
        }
        val autoOpenBookId = intent.getLongExtra(EXTRA_AUTO_OPEN_BOOK_ID, -1L)
        if (savedInstanceState == null && autoOpenBookId > 0) {
            performAutoOpenFastPath(autoOpenBookId)
        } else {
            showBookshelfLoadingState()
            if (savedInstanceState == null && settingsStore.isAutoOpenLastBook) {
                maybeAutoOpenLastBook()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        updateAddEntryVisibility()
        updateFilterButtonLabels()
        homeNavigationController?.refreshFromSettings()
        if (!autoOpenConsumed) {
            refreshBooks()
        }
        refreshCurrentHomePage(true)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        homeNavigationController?.let { outState.putInt(STATE_HOME_PAGE, it.getCurrentPage()) }
        outState.putString("filter_series", selectedSeriesFilter)
        outState.putString("filter_status", selectedStatusFilter)
        outState.putStringArrayList(STATE_TAG_FILTERS, ArrayList(selectedTagFilters))
        outState.putBoolean(STATE_TAG_MATCH_ANY, tagMatchMode == TagMatchMode.ANY)
        super.onSaveInstanceState(outState)
    }

    override fun onPause() {
        dismissBookActionsPopup()
        homeSettingsController?.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        bookshelfDestroyed = true
        folderImportController?.release()
        folderImportController = null
        clearProgressPrefetchStatusRunnable?.let { runnable ->
            mainHandler.removeCallbacks(runnable)
            clearProgressPrefetchStatusRunnable = null
        }
        homeSettingsController?.onDestroy()
        super.onDestroy()
        executor.shutdownNow()
        progressPrefetchExecutor.shutdownNow()
    }

    private fun isBookshelfActive(): Boolean = !bookshelfDestroyed && !isFinishing && !isDestroyed

    private fun runOnBookshelfUiThread(action: Runnable?) {
        if (action == null || !isBookshelfActive()) {
            return
        }
        runOnUiThread {
            if (!isBookshelfActive()) {
                return@runOnUiThread
            }
            try {
                action.run()
            } catch (error: RuntimeException) {
                Log.w(TAG, "Bookshelf UI task failed after lifecycle change", error)
            }
        }
    }

    private fun safeExecute(action: Runnable?, label: String?): Boolean = safeExecute(executor, action, label)

    private fun safeExecuteProgressPrefetch(action: Runnable?, label: String?): Boolean =
        safeExecute(progressPrefetchExecutor, action, label)

    private fun safeExecute(targetExecutor: ExecutorService?, action: Runnable?, label: String?): Boolean {
        if (action == null || targetExecutor == null || bookshelfDestroyed || targetExecutor.isShutdown) {
            return false
        }
        return try {
            targetExecutor.execute {
                try {
                    if (!bookshelfDestroyed) {
                        action.run()
                    }
                } catch (error: RuntimeException) {
                    Log.w(TAG, "Bookshelf background task failed: " + safeTaskLabel(label), error)
                }
            }
            true
        } catch (error: RejectedExecutionException) {
            Log.d(TAG, "Bookshelf background task rejected after shutdown: " + safeTaskLabel(label), error)
            false
        }
    }

    private fun safeTaskLabel(label: String?): String = if (label.isNullOrBlank()) "unnamed" else label

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        val navigationController = homeNavigationController
        if (navigationController != null && navigationController.handleTouchEvent(event)) {
            if (navigationController.consumePendingChildTouchCancel()) {
                val cancelEvent = MotionEvent.obtain(event)
                cancelEvent.action = MotionEvent.ACTION_CANCEL
                super.dispatchTouchEvent(cancelEvent)
                cancelEvent.recycle()
            }
            return true
        }
        return super.dispatchTouchEvent(event)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (homeStatsPanelController?.onActivityResult(requestCode, resultCode, data) == true) {
            return
        }
        if (resultCode != RESULT_OK || data == null) {
            return
        }
        if (requestCode == SettingsScreenController.REQUEST_PICK_BOOK) {
            val pickedUri = data.data
            if (homeSettingsController != null && pickedUri != null) {
                homeSettingsController?.onBookPicked(pickedUri)
            }
            return
        }
        if (requestCode == REQUEST_PICK_BOOK) {
            val uris: MutableList<Uri> = ArrayList()
            val clipData = data.clipData
            if (clipData != null) {
                val count = clipData.itemCount
                for (i in 0 until count) {
                    uris.add(clipData.getItemAt(i).uri)
                }
            } else {
                data.data?.let { uris.add(it) }
            }
            if (uris.isNotEmpty()) {
                folderImportController?.startFileUrisImport(uris)
            }
        } else if (requestCode == REQUEST_EXPORT_BOOKS_DIRECTORY && data.data != null) {
            exportPendingBooks(data.data!!)
        } else if (requestCode == REQUEST_PICK_COVER && pendingCoverBookId > 0) {
            attachCover(pendingCoverBookId, data.data)
        }
    }

    private fun bindViews() {
        sectionTitle = findViewById(R.id.text_section_title)
        emptyLayout = findViewById(R.id.layout_empty)
        loadingLayout = findViewById(R.id.layout_loading)
        searchInput = findViewById(R.id.input_search)
        val fullHint = searchInput.hint.toString()
        searchInput.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            val available = searchInput.width - searchInput.compoundPaddingLeft - searchInput.compoundPaddingRight
            val next = when {
                searchInput.paint.measureText(fullHint) <= available -> fullHint
                searchInput.paint.measureText("搜索书架") <= available -> "搜索书架"
                else -> "搜索"
            }
            if (searchInput.hint != next) searchInput.hint = next
        }
        gridBooks = findViewById(R.id.grid_books)
        listBooks = findViewById(R.id.list_books)
        loadingText = findViewById(R.id.text_loading)
        loadingSpinner = findViewById(R.id.progress_loading_spinner)
        loadingProgressBar = findViewById(R.id.progress_loading_bar)
        loadingDetailText = findViewById(R.id.text_loading_detail)
        loadingCancelButton = findViewById(R.id.button_loading_cancel)
        tagStripRow = findViewById(R.id.layout_bookshelf_tag_strip_row)
        tagStripLayout = findViewById(R.id.layout_bookshelf_tag_strip)
        tagMatchModeButton = findViewById(R.id.button_tag_match_mode)
        tagFilterMoreButton = findViewById(R.id.button_tag_filter_more)
        statsText = findViewById(R.id.text_stats)
        emptyTitle = findViewById(R.id.text_empty_title)
        emptyHint = findViewById(R.id.text_empty_hint)
        headerActionButton = findViewById(R.id.button_header_action)
        headerManageButton = findViewById(R.id.button_header_manage)
        buttonModeCard = findViewById(R.id.button_mode_card)
        buttonModeList = findViewById(R.id.button_mode_list)
        emptyActionButton = findViewById(R.id.button_empty_action)
        containerSearch = findViewById(R.id.container_search)
        iconSearch = findViewById(R.id.icon_search)
        bookshelfBatchActionsLayout = findViewById(R.id.layout_bookshelf_batch_actions)
        filterSeriesButton = findViewById(R.id.button_filter_series)
        filterStatusButton = findViewById(R.id.button_filter_status)
        filterClearButton = findViewById(R.id.button_filter_clear)
        batchClassifyButton = findViewById(R.id.button_batch_classify)
        batchExportButton = findViewById(R.id.button_batch_export)
        batchDeleteButton = findViewById(R.id.button_batch_delete)
        selectionCountText = findViewById(R.id.text_bookshelf_selection_count)
    }

    private fun setupAdapters() {
        listFooterView = layoutInflater.inflate(R.layout.item_book_footer, listBooks, false)
        listFooterView.findViewById<View>(R.id.button_footer_add_book).setOnClickListener { showImportOptions(it) }
        listBooks.addFooterView(listFooterView, null, true)
        listAdapter = BookListAdapter(this)
        gridAdapter = BookGridAdapter(this)
        listBooks.adapter = listAdapter
        gridBooks.adapter = gridAdapter
        updateAddEntryVisibility()
    }

    private fun setupInteractions() {
        headerActionButton.setOnClickListener { showImportOptions(it) }
        headerManageButton.setOnClickListener { setBookshelfManagementMode(!bookshelfManagementMode) }

        buttonModeCard.setOnClickListener { setBookshelfMode(VIEW_MODE_CARD) }
        buttonModeList.setOnClickListener { setBookshelfMode("list") }

        emptyActionButton.setOnClickListener {
            when (ShelfEmptyState.resolve(currentQuery(), hasActiveBookshelfFilters())) {
                ShelfEmptyState.EMPTY -> showImportOptions(it)
                ShelfEmptyState.SEARCH -> searchInput.setText("")
                ShelfEmptyState.FILTER -> clearBookshelfFilters()
                ShelfEmptyState.BOTH -> {
                    searchInput.setText("")
                    clearBookshelfFilters()
                }
            }
        }

        gridBooks.setOnItemClickListener { _, view, position, _ ->
            if (gridAdapter.isAddPosition(position)) {
                if (!bookshelfManagementMode) showImportOptions(view)
                return@setOnItemClickListener
            }
            val book = gridAdapter.getItem(position)
            if (book != null) {
                if (bookshelfManagementMode) toggleBookSelection(book.id) else openBook(book.id, view)
            }
        }
        gridBooks.setOnItemLongClickListener { _, view, position, _ ->
            if (gridAdapter.isAddPosition(position)) {
                showImportOptions(view)
                return@setOnItemLongClickListener true
            }
            val book = gridAdapter.getItem(position)
            if (book != null) {
                if (bookshelfManagementMode) toggleBookSelection(book.id) else showBookActions(book, view)
                return@setOnItemLongClickListener true
            }
            false
        }

        listBooks.setOnItemClickListener { _, view, position, _ ->
            if (position >= listAdapter.count) {
                showImportOptions(view)
                return@setOnItemClickListener
            }
            val book = listAdapter.getItem(position)
            if (bookshelfManagementMode) toggleBookSelection(book.id) else openBook(book.id, view)
        }
        listBooks.setOnItemLongClickListener { _, view, position, _ ->
            if (position >= listAdapter.count) {
                return@setOnItemLongClickListener true
            }
            val book = listAdapter.getItem(position)
            if (bookshelfManagementMode) toggleBookSelection(book.id) else showBookActions(book, view)
            true
        }

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit

            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                applyFilter(s?.toString() ?: "")
            }

            override fun afterTextChanged(s: Editable?) = Unit
        })

        val focusSearch = View.OnClickListener {
            searchInput.requestFocus()
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
            imm?.showSoftInput(searchInput, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
        }
        containerSearch?.setOnClickListener(focusSearch)
        iconSearch?.setOnClickListener(focusSearch)

        searchInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH ||
                actionId == android.view.inputmethod.EditorInfo.IME_ACTION_DONE
            ) {
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
                imm?.hideSoftInputFromWindow(searchInput.windowToken, 0)
                searchInput.clearFocus()
                return@setOnEditorActionListener true
            }
            false
        }

        tagMatchModeButton?.setOnClickListener {
            val nextMode = if (tagMatchMode == TagMatchMode.ALL) TagMatchMode.ANY else TagMatchMode.ALL
            applyTagFilter(selectedTagFilters, nextMode)
        }
        findViewById<Button>(R.id.button_shelf_filter).setOnClickListener {
            val tab = when {
                selectedTagFilters.isNotEmpty() -> Tab.TAGS
                selectedSeriesFilter.isNotEmpty() -> Tab.SERIES
                selectedStatusFilter.isNotEmpty() -> Tab.STATUS
                allBooks.any { !it.tags.isNullOrEmpty() } -> Tab.TAGS
                else -> Tab.STATUS
            }
            showFilters(it, tab)
        }
        tagFilterMoreButton?.setOnClickListener { showFilters(it, Tab.TAGS) }
        filterSeriesButton.setOnClickListener { showFilters(it, Tab.SERIES) }
        filterStatusButton.setOnClickListener { showFilters(it, Tab.STATUS) }
        filterClearButton.setOnClickListener { clearBookshelfFilters() }
        batchClassifyButton.setOnClickListener { showBatchClassificationActions() }
        batchExportButton.setOnClickListener { startBatchExport() }
        batchDeleteButton.setOnClickListener { confirmBatchDelete() }
    }

    private fun setupHomeControllers() {
        homeStatsPanelController = HomeStatsPanelController(this, databaseHelper, settingsStore, executor)
        homeBookmarksPanelController = HomeBookmarksPanelController(this, databaseHelper, executor)
        homeSettingsController = SettingsScreenController(this, object : SettingsScreenController.Host {
            override fun openBookPicker(intent: Intent, requestCode: Int) {
                startActivityForResult(intent, requestCode)
            }

            override fun openReader(bookId: Long) {
                refreshBooks()
                val intent = Intent(this@BookshelfActivity, ReaderActivity::class.java)
                intent.putExtra("book_id", bookId)
                startActivity(intent)
            }

            override fun onSettingsSaved() {
                handleEmbeddedSettingsSaved()
            }

            override fun onLibraryDataRestored() {
                refreshBooks()
                refreshCurrentHomePage(false)
            }

            override fun onThemeChanged() {
                onThemeChanged(false)
            }

            override fun onThemeChanged(requiresRecreate: Boolean) {
                if (requiresRecreate) {
                    recreate()
                    return
                }
                ThemeModeHelper.invalidateCache()
                applyDynamicThemeToWindow()
                homeNavigationController?.refreshFromSettings()
                lastTagStripSignature = ""
                updateFilterButtonLabels()
                if (emptyLayout.visibility == View.VISIBLE) updateEmptyState(currentQuery())
                if (::gridAdapter.isInitialized) gridAdapter.notifyDataSetChanged()
                if (::listAdapter.isInitialized) listAdapter.notifyDataSetChanged()
            }
        })
        homeNavigationController = HomeNavigationController(this, settingsStore, object : HomeNavigationController.Callback {
            override fun isReadingTimeTrackingEnabled(): Boolean = settingsStore.isReadingTimeTrackingEnabled
            override fun finishShelfManagement() = setBookshelfManagementMode(false)

            override fun onHomePageSelected(page: Int, syncFirst: Boolean) {
                refreshCurrentHomePage(syncFirst)
            }
        })
    }

    private fun handleEmbeddedSettingsSaved() {
        updateAddEntryVisibility()
        updateFilterButtonLabels()
        homeNavigationController?.refreshFromSettings()
        val navigationController = homeNavigationController
        if (navigationController == null || navigationController.getCurrentPage() != HomeNavigationController.PAGE_SETTINGS) {
            refreshCurrentHomePage(false)
        }
    }

    private fun refreshCurrentHomePage(syncFirst: Boolean) {
        val navigationController = homeNavigationController ?: return
        val currentPage = navigationController.getCurrentPage()
        homeStatsPanelController?.refreshIfVisible(currentPage, syncFirst)
        homeBookmarksPanelController?.refreshIfVisible(currentPage)
        if (currentPage == HomeNavigationController.PAGE_SETTINGS) {
            homeSettingsController?.bindCurrentValues()
            homeSettingsController?.refreshReadingStatsSummary(syncFirst)
        }
    }

    private fun setBookshelfMode(mode: String) {
        settingsStore.bookshelfViewMode = mode
        applyBookshelfMode()
    }

    private fun applyBookshelfMode() {
        val usingCardMode = isCardMode()
        AppUiUtils.styleSelectionButton(this, buttonModeCard, usingCardMode)
        AppUiUtils.styleSelectionButton(this, buttonModeList, !usingCardMode)
        if (!booksLoaded) {
            gridBooks.visibility = View.GONE
            listBooks.visibility = View.GONE
            return
        }
        if (shouldShowBookshelfEmptyState()) {
            return
        }
        gridBooks.visibility = if (usingCardMode) View.VISIBLE else View.GONE
        listBooks.visibility = if (usingCardMode) View.GONE else View.VISIBLE
    }

    private fun refreshBooks() {
        refreshBooks(true)
    }

    private fun refreshBooks(prefetchAfterLoad: Boolean) {
        booksLoading = true
        if (!booksLoaded) {
            showBookshelfLoadingState()
        }
        safeExecute({
            try {
                val books = databaseHelper.getBooks()
                val healthy = databaseHelper.isDatabaseHealthyForStartup
                runOnBookshelfUiThread {
                    booksLoading = false
                    if (!booksLoaded && !healthy) showToast("书库索引不完整，已保留原文件，请先恢复备份")
                    booksLoaded = true
                    allBooks.clear()
                    allBooks.addAll(books)
                    applyFilter(currentQuery())
                    if (prefetchAfterLoad && healthy) {
                        scheduleBookshelfProgressPrefetch(books)
                    }
                }
            } catch (error: Exception) {
                runOnBookshelfUiThread {
                    booksLoading = false
                    booksLoaded = true
                    applyFilter(currentQuery())
                    showToast("加载书架失败: " + readableError(error))
                }
            }
        }, "refresh books")
    }

    private fun scheduleBookshelfProgressPrefetch(books: List<BookRecord>?) {
        if (books == null || books.isEmpty() || !settingsStore.isWebDavEnabled) {
            return
        }
        val configuredLimit = settingsStore.webDavBookshelfProgressPrefetchLimit
        if (configuredLimit <= 0) {
            return
        }
        val limit = Math.min(configuredLimit, books.size)
        val candidates: MutableList<BookRecord> = ArrayList()
        for (i in 0 until limit) {
            candidates.add(snapshotBookForProgressPrefetch(books[i]))
        }
        safeExecuteProgressPrefetch({
            var changed = false
            var failed = false
            runOnBookshelfUiThread { startBookshelfProgressPrefetch(candidates.size) }
            for (i in candidates.indices) {
                if (Thread.currentThread().isInterrupted || bookshelfDestroyed) {
                    return@safeExecuteProgressPrefetch
                }
                val current = i + 1
                val book = candidates[i]
                runOnBookshelfUiThread { updateBookshelfProgressPrefetchCurrent(current) }
                try {
                    val result = progressSyncCoordinator.syncBookProgressIfNeeded(book)
                    changed = changed || result.remoteApplied
                    if (result.remoteApplied) {
                        val latestBook = databaseHelper.getBook(book.id)
                        if (latestBook != null) {
                            runOnBookshelfUiThread { applyRemoteProgressToBookItem(latestBook) }
                        }
                    }
                } catch (error: Exception) {
                    failed = true
                    Log.d(TAG, "WebDAV progress prefetch skipped for book " + book.id, error)
                }
            }
            if (!Thread.currentThread().isInterrupted) {
                val refreshCards = changed
                val showFailureHint = failed
                runOnBookshelfUiThread {
                    finishBookshelfProgressPrefetch(showFailureHint)
                    if (refreshCards) {
                        refreshBooks(false)
                    }
                }
            }
        }, "prefetch bookshelf WebDAV progress")
    }

    private fun startBookshelfProgressPrefetch(total: Int) {
        clearProgressPrefetchStatusRunnable?.let { mainHandler.removeCallbacks(it) }
        clearProgressPrefetchStatusRunnable = null
        progressPrefetchRunning = true
        progressPrefetchCurrent = 0
        progressPrefetchTotal = total
        progressPrefetchFailed = false
        updateBookshelfStatsText()
    }

    private fun updateBookshelfProgressPrefetchCurrent(current: Int) {
        progressPrefetchCurrent = current
        updateBookshelfStatsText()
    }

    private fun finishBookshelfProgressPrefetch(failed: Boolean) {
        progressPrefetchRunning = false
        progressPrefetchFailed = failed
        updateBookshelfStatsText()
        if (!failed) {
            return
        }
        clearProgressPrefetchStatusRunnable?.let { mainHandler.removeCallbacks(it) }
        clearProgressPrefetchStatusRunnable = Runnable {
            clearProgressPrefetchStatusRunnable = null
            progressPrefetchFailed = false
            updateBookshelfStatsText()
        }
        mainHandler.postDelayed(
            clearProgressPrefetchStatusRunnable!!,
            PROGRESS_PREFETCH_FAILURE_HINT_MS,
        )
    }

    private fun snapshotBookForProgressPrefetch(source: BookRecord): BookRecord {
        val snapshot = BookRecord()
        snapshot.id = source.id
        snapshot.title = source.title
        snapshot.author = source.author
        snapshot.localPath = source.localPath
        snapshot.coverPath = source.coverPath
        snapshot.bookType = source.bookType
        snapshot.readingStatsKey = source.readingStatsKey
        snapshot.progressIndex = source.progressIndex
        snapshot.progressOffset = source.progressOffset
        snapshot.lastReadAt = source.lastReadAt
        snapshot.pinned = source.pinned
        snapshot.currentChapterTitle = source.currentChapterTitle
        snapshot.chapterCount = source.chapterCount
        snapshot.createdAt = source.createdAt
        snapshot.updatedAt = source.updatedAt
        snapshot.copyExtendedFieldsFrom(source)
        return snapshot
    }

    private fun applyRemoteProgressToBookItem(updatedBook: BookRecord?) {
        if (updatedBook == null || updatedBook.id <= 0) {
            return
        }
        var replaced = false
        for (i in allBooks.indices) {
            val book = allBooks[i]
            if (book.id == updatedBook.id) {
                allBooks[i] = updatedBook
                replaced = true
                break
            }
        }
        if (!replaced) {
            return
        }
        applyFilter(currentQuery())
    }

    private fun applyFilter(query: String?) {
        val normalized = normalizeQuery(query)
        val filtered: MutableList<BookRecord> = ArrayList()
        for (book in allBooks) {
            if (BookshelfFilter.matches(book, normalized, selectedTagFilters, selectedSeriesFilter, selectedStatusFilter, tagMatchMode)) {
                filtered.add(book)
            }
        }
        listAdapter.setItems(filtered)
        gridAdapter.setItems(filtered)
        val existingIds: MutableSet<Long> = HashSet()
        for (book in allBooks) existingIds.add(book.id)
        val iterator = selectedBookIds.iterator()
        while (iterator.hasNext()) {
            if (!existingIds.contains(iterator.next())) {
                iterator.remove()
            }
        }
        updateSelectionViews()
        updateAddEntryVisibility()
        renderBookshelfTagStrip()
        updateBookshelfStatsText()
        updateEmptyState(query ?: "")
    }

    private fun updateAddEntryVisibility() {
        if (!::settingsStore.isInitialized) {
            return
        }
        val visible = settingsStore.isBookshelfAddEntryVisible && !bookshelfManagementMode
        if (::gridAdapter.isInitialized) {
            gridAdapter.setShowAddEntry(visible)
        }
        if (::listFooterView.isInitialized) {
            listFooterView.visibility = if (visible) View.VISIBLE else View.GONE
            listFooterView.isEnabled = visible
        }
    }

    private fun updateEmptyState(query: String?) {
        val showEmpty = shouldShowBookshelfEmptyState()
        emptyLayout.visibility = if (showEmpty) View.VISIBLE else View.GONE
        if (!booksLoaded) {
            emptyLayout.visibility = View.GONE
            gridBooks.visibility = View.GONE
            listBooks.visibility = View.GONE
            return
        }
        if (showEmpty) {
            gridBooks.visibility = View.GONE
            listBooks.visibility = View.GONE
            val state = ShelfEmptyState.resolve(query, hasActiveBookshelfFilters())
            val tokens = ThemeModeHelper.resolveAppTokens(this)
            val classicAdd = state == ShelfEmptyState.EMPTY && !tokens.glassPanelsEnabled
            findViewById<View>(R.id.empty_shelf_plus).visibility = if (classicAdd) View.VISIBLE else View.GONE
            findViewById<ImageView>(R.id.empty_shelf_icon).apply {
                visibility = if (classicAdd) View.GONE else View.VISIBLE
                setImageResource(state.icon)
                setColorFilter(tokens.primary)
            }
            emptyTitle.setText(if (state == ShelfEmptyState.EMPTY) R.string.empty_bookshelf else R.string.shelf_no_results)
            emptyHint.setText(state.hint)
            emptyActionButton.setText(state.action)
            return
        }
        emptyLayout.visibility = View.GONE
        applyBookshelfMode()
    }

    private fun shouldShowBookshelfEmptyState(): Boolean = booksLoaded && listAdapter.count == 0

    private fun updateBookshelfStatsText() {
        if (progressPrefetchFailed) {
            statsText.text = "云端进度同步失败，已展示本地进度"
            return
        }
        if (progressPrefetchRunning) {
            statsText.text = String.format(
                Locale.SIMPLIFIED_CHINESE,
                "正在同步云端阅读进度 %d/%d...",
                progressPrefetchCurrent,
                progressPrefetchTotal,
            )
            return
        }
        if (booksLoading) {
            statsText.text = if (booksLoaded) "正在刷新书架..." else "正在加载书架..."
            return
        }
        val visibleBookCount = if (::listAdapter.isInitialized) listAdapter.count else allBooks.size
        if (hasActiveBookshelfFilters() || currentQuery().isNotBlank()) {
            statsText.text = String.format(
                Locale.SIMPLIFIED_CHINESE,
                "筛选结果 %d 本，共 %d 本",
                visibleBookCount,
                allBooks.size,
            )
        } else {
            statsText.text = String.format(Locale.SIMPLIFIED_CHINESE, "共 %d 本书籍", visibleBookCount)
        }
    }

    private fun setBookshelfManagementMode(enabled: Boolean) {
        bookshelfManagementMode = enabled
        if (!enabled) selectedBookIds.clear()
        HomeControls.setShelfManagement(
            headerManageButton, headerActionButton, enabled, TransitionMotionModeHelper.isFluidMode(settingsStore),
        )
        bookshelfBatchActionsLayout.visibility = if (enabled) View.VISIBLE else View.GONE
        homeNavigationController?.updateBatchBar()
        sectionTitle.text = if (enabled) "已选择 " + selectedBookIds.size + " 本" else "书架"
        updateAddEntryVisibility()
        updateSelectionViews()
    }

    private fun toggleBookSelection(bookId: Long) {
        if (!selectedBookIds.add(bookId)) selectedBookIds.remove(bookId)
        updateSelectionViews()
    }

    private fun updateSelectionViews() {
        if (::listAdapter.isInitialized) listAdapter.setSelectedBookIds(selectedBookIds)
        if (::gridAdapter.isInitialized) gridAdapter.setSelectedBookIds(selectedBookIds)
        if (::selectionCountText.isInitialized) selectionCountText.text = "已选 " + selectedBookIds.size + " 本"
        if (bookshelfManagementMode && ::sectionTitle.isInitialized) {
            sectionTitle.text = "已选择 " + selectedBookIds.size + " 本"
        }
        val hasSelection = selectedBookIds.isNotEmpty()
        if (::batchClassifyButton.isInitialized) batchClassifyButton.isEnabled = hasSelection
        if (::batchExportButton.isInitialized) batchExportButton.isEnabled = hasSelection
        if (::batchDeleteButton.isInitialized) batchDeleteButton.isEnabled = hasSelection
        if (bookshelfManagementMode) GlassPanel.refresh(bookshelfBatchActionsLayout)
    }

    private fun hasActiveBookshelfFilters(): Boolean =
        selectedTagFilters.isNotEmpty() || selectedSeriesFilter.isNotEmpty() || selectedStatusFilter.isNotEmpty()

    private fun clearBookshelfFilters() {
        selectedTagFilters = emptySet()
        selectedSeriesFilter = ""
        selectedStatusFilter = ""
        updateFilterButtonLabels()
        applyFilter(currentQuery())
    }

    private fun updateFilterButtonLabels() {
        statsText.setTextColor(ThemeModeHelper.resolveAppTokens(this).textSecondary)
        val active = hasActiveBookshelfFilters()
        val filter = findViewById<Button>(R.id.button_shelf_filter)
        val count = selectedTagFilters.size + listOf(selectedSeriesFilter, selectedStatusFilter).count { it.isNotEmpty() }
        filter.setTag(R.id.tag_shelf_filter_count, count)
        filter.setOnLongClickListener {
            if (!hasActiveBookshelfFilters()) false else {
                clearBookshelfFilters()
                true
            }
        }
        AppUiUtils.styleToggleButton(this, filter, active)
        val showSeries = settingsStore.showShelfSeries
        val showStatus = settingsStore.showShelfStatus
        filterSeriesButton.visibility = if (showSeries) View.VISIBLE else View.GONE
        filterStatusButton.visibility = if (showStatus) View.VISIBLE else View.GONE
        findViewById<View>(R.id.shelf_filter_shortcuts).visibility =
            if (showSeries || showStatus) View.VISIBLE else View.GONE
        filterSeriesButton.text = if (selectedSeriesFilter.isEmpty()) "系列 ▾" else "系列·" + selectedSeriesFilter
        filterStatusButton.text = if (selectedStatusFilter.isEmpty()) "状态 ▾" else statusLabel(selectedStatusFilter)
        AppUiUtils.styleToggleButton(this, filterSeriesButton, selectedSeriesFilter.isNotEmpty())
        AppUiUtils.styleToggleButton(this, filterStatusButton, selectedStatusFilter.isNotEmpty())
        filterClearButton.visibility = if (hasActiveBookshelfFilters()) View.VISIBLE else View.GONE
        renderBookshelfTagStrip()
    }

    private fun renderBookshelfTagStrip() {
        val stripRow = tagStripRow ?: return
        val host = tagStripLayout ?: return
        val modeBtn = tagMatchModeButton
        val moreBtn = tagFilterMoreButton

        if (!settingsStore.showShelfTags) {
            stripRow.visibility = View.GONE
            return
        }
        val tagCounts = BookshelfFilter.collectTagCounts(allBooks)
        if (tagCounts.isEmpty() && selectedTagFilters.isEmpty()) {
            stripRow.visibility = View.GONE
            lastTagStripSignature = ""
            return
        }
        stripRow.visibility = View.VISIBLE

        val tokens = ThemeModeHelper.resolveAppTokens(this)
        val visibleTags = BookshelfFilter.quickTags(tagCounts, selectedTagFilters)
        val sig = buildString {
            append(tokens.signature).append('|')
            append(tagMatchMode.name).append('|')
            append(selectedTagFilters.joinToString(",")).append('|')
            append(visibleTags.joinToString(",")).append('|')
            append(tagCounts.size)
        }
        if (sig == lastTagStripSignature && host.childCount > 0) return
        lastTagStripSignature = sig

        // 选中 >= 2 个标签时右侧紧贴切换「且 / 或」按钮
        modeBtn?.apply {
            visibility = if (selectedTagFilters.size >= 2) View.VISIBLE else View.GONE
            text = if (tagMatchMode == TagMatchMode.ALL) "且" else "或"
            AppThemeStylist.styleActionButton(
                this@BookshelfActivity,
                this,
                AppThemeStylist.ROLE_PRIMARY_BUTTON,
                tokens,
            )
        }

        // 标签总数超过 8 个时末尾显示原生「全部 ▾」按钮，点击弹轻量多选列表
        moreBtn?.apply {
            visibility = if (tagCounts.size > 8) View.VISIBLE else View.GONE
            text = if (selectedTagFilters.isNotEmpty() && tagCounts.size > 8) {
                "全部(${selectedTagFilters.size}) ▾"
            } else {
                "全部 ▾"
            }
            AppThemeStylist.styleActionButton(
                this@BookshelfActivity,
                this,
                AppThemeStylist.ROLE_OUTLINE_BUTTON,
                tokens,
            )
        }

        host.removeAllViews()
        for ((index, tag) in visibleTags.withIndex()) {
            val selected = tag in selectedTagFilters
            val chipBtn = Button(this).apply {
                text = tag
                textSize = 12f
                isAllCaps = false
                maxLines = 1
                minimumWidth = 0
                // Leave room for the match-mode switch on compact shelves.
                if (resources.configuration.screenWidthDp < 360) minWidth = dp(60)
                minimumHeight = 0
                setPadding(dp(11), 0, dp(11), 0)
                setOnClickListener {
                    val next = if (selected) selectedTagFilters - tag else selectedTagFilters + tag
                    applyTagFilter(next, tagMatchMode)
                }
            }
            AppThemeStylist.styleActionButton(
                this,
                chipBtn,
                if (selected) AppThemeStylist.ROLE_PRIMARY_BUTTON else AppThemeStylist.ROLE_SOFT_BUTTON,
                tokens,
            )
            host.addView(chipBtn, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                dp(32),
            ).apply { if (index > 0) leftMargin = dp(6) })
        }
    }

    private fun showFilters(source: View, tab: Tab) {
        BookshelfTagFilterHelper.showFilters(
            this, source, allBooks, currentQuery(), tab, selectedTagFilters, tagMatchMode,
            selectedSeriesFilter, selectedStatusFilter,
        ) { tags, mode, series, status ->
            selectedSeriesFilter = series
            selectedStatusFilter = status
            applyTagFilter(tags, mode)
        }
    }

    private fun applyTagFilter(tags: Set<String>, mode: TagMatchMode) {
        selectedTagFilters = tags
        tagMatchMode = mode
        updateFilterButtonLabels()
        applyFilter(currentQuery())
    }

    private fun statusLabel(status: String?): String {
        if (BookRecord.STATUS_FINISHED == status) return "已读完"
        if (BookRecord.STATUS_READING == status) return "阅读中"
        return "未读"
    }

    private fun showImportOptions(anchor: View) {
        showActionMenu(anchor, "添加书籍", listOf(
            MenuChoice("选择文件（可多选）", R.drawable.ic_action_file, compact = "选择文件") { openBookFilePicker() },
            MenuChoice("导入文件夹（含子文件夹）", R.drawable.ic_action_folder, compact = "导入文件夹") {
                pickBooksDirectory.launch(null)
            },
        ), plainSource = headerActionButton)
    }

    private fun openBookFilePicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
        intent.addCategory(Intent.CATEGORY_OPENABLE)
        intent.type = "*/*"
        intent.putExtra(
            Intent.EXTRA_MIME_TYPES,
            arrayOf("text/plain", "application/epub+zip", "application/pdf", "application/octet-stream"),
        )
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        startActivityForResult(intent, REQUEST_PICK_BOOK)
    }

    private fun openCoverPicker(bookId: Long) {
        pendingCoverBookId = bookId
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
        intent.addCategory(Intent.CATEGORY_OPENABLE)
        intent.type = "image/*"
        startActivityForResult(intent, REQUEST_PICK_COVER)
    }

    private fun openBook(bookId: Long) {
        openBook(bookId, null)
    }

    private fun openBook(bookId: Long, sourceView: View?) {
        if (!isBookshelfActive()) {
            return
        }
        launchReader(bookId, sourceView)
    }

    private fun launchReader(bookId: Long, sourceView: View?) {
        val intent = Intent(this, ReaderActivity::class.java)
        intent.putExtra("book_id", bookId)
        if (TransitionMotionModeHelper.isFluidMode(settingsStore)) {
            LaunchSourceTransition.attachBoundsOnly(intent, sourceView)
        }
        startActivity(intent)
    }

    private fun showBookActions(book: BookRecord, sourceView: View?) {
        dismissBookActionsPopup()
        val choices = buildList {
            add(MenuChoice("打开", R.drawable.ic_action_open) { openBook(book.id, sourceView) })
            add(MenuChoice(if (book.pinned) "取消置顶" else "置顶到顶部",
                if (book.pinned) R.drawable.ic_action_unpin else R.drawable.ic_action_pin) {
                safeExecute({
                    databaseHelper.setPinned(book.id, !book.pinned)
                    runOnBookshelfUiThread { refreshBooks() }
                }, "toggle book pin")
            })
            add(MenuChoice("分类与阅读状态", R.drawable.ic_action_tag) {
                showBookClassificationDialog(book, sourceView)
            })
            add(MenuChoice("设置自定义封面", R.drawable.ic_action_cover) { openCoverPicker(book.id) })
            if (!book.coverPath.isNullOrBlank()) {
                add(MenuChoice("移除封面", R.drawable.ic_action_remove) { removeCover(book) })
            }
            add(MenuChoice("删除", R.drawable.ic_action_delete, danger = true) { confirmDelete(book) })
        }
        if (ThemeModeHelper.resolveAppTokens(this).appModernPopupsEnabled) {
            showActionMenu(sourceView, book.title?.ifBlank { null } ?: "未命名书籍",
                choices, showHeading = true)
            return
        }
        val panel = LinearLayout(this)
        panel.orientation = LinearLayout.VERTICAL
        panel.setBackgroundResource(R.drawable.bg_app_dialog)
        panel.setPadding(dp(12), dp(12), dp(12), dp(12))
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) {
            panel.elevation = dp(10).toFloat()
        }

        val title = TextView(this)
        title.text = if (book.title.isNullOrBlank()) "未命名书籍" else book.title
        title.setTextColor(ThemeModeHelper.resolveColor(this, R.color.app_text_primary))
        title.textSize = 15f
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD)
        title.isSingleLine = true
        title.ellipsize = TextUtils.TruncateAt.END
        panel.addView(
            title,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ),
        )

        val divider = View(this)
        divider.setBackgroundColor(ThemeModeHelper.resolveColor(this, R.color.app_border))
        val dividerParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            Math.max(1, dp(1)),
        )
        dividerParams.topMargin = dp(10)
        dividerParams.bottomMargin = dp(6)
        panel.addView(divider, dividerParams)

        choices.forEach { item ->
            panel.addView(createBookActionRow(item.label, item.danger) {
                dismissBookActionsPopup()
                item.select()
            })
        }
        val width = Math.min(dp(300), Math.max(dp(232), resources.displayMetrics.widthPixels - dp(32)))
        val popup = PopupWindow(panel, width, ViewGroup.LayoutParams.WRAP_CONTENT, true)
        bookActionsPopup = popup
        popup.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
        popup.isOutsideTouchable = true
        popup.elevation = dp(10).toFloat()
        if (sourceView != null) popup.showAsDropDown(sourceView, 0, -sourceView.height, Gravity.END)
        else popup.showAtLocation(findViewById(R.id.main_root), Gravity.CENTER, 0, 0)
        popup.setOnDismissListener { if (bookActionsPopup === popup) bookActionsPopup = null }
    }

    private fun createBookActionRow(text: String, danger: Boolean, action: Runnable): TextView {
        val row = TextView(this)
        row.text = text
        row.gravity = Gravity.CENTER_VERTICAL
        row.minHeight = dp(44)
        row.setPadding(dp(12), dp(9), dp(12), dp(9))
        row.textSize = 14f
        row.setTextColor(
            ThemeModeHelper.resolveColor(
                this,
                if (danger) R.color.app_danger else R.color.app_text_primary,
            ),
        )
        row.setBackgroundResource(R.drawable.bg_app_soft_button)
        val params = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        )
        params.topMargin = dp(6)
        row.layoutParams = params
        row.setOnClickListener { action.run() }
        return row
    }

    private fun showBookClassificationDialog(book: BookRecord, source: View?) {
        val content = LinearLayout(this)
        content.orientation = LinearLayout.VERTICAL
        content.addView(TextView(this).apply {
            text = book.title
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTextAppearance(R.style.AppChromeCaption)
            setTextColor(ThemeModeHelper.resolveAppTokens(context).textSecondary)
            setPadding(0, 0, 0, dp(10))
        })
        val tagsInput = classificationInput("标签，用逗号分隔")
        tagsInput.setText(book.tags?.joinToString(", ") ?: "")
        content.addView(tagsInput)
        BookshelfTagFilterHelper.appendExistingTagSuggestions(
            this,
            content,
            BookshelfFilter.collectTagCounts(allBooks),
            tagsInput,
        )

        val seriesInput = newSeriesInput()
        seriesInput.setText(book.series ?: "")
        val seriesParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        )
        seriesParams.topMargin = dp(10)
        content.addView(seriesInput, seriesParams)

        val statusTitle = TextView(this)
        statusTitle.text = "阅读状态"
        statusTitle.setTextColor(ThemeModeHelper.resolveColor(this, R.color.app_text_primary))
        val titleParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        )
        titleParams.topMargin = dp(14)
        content.addView(statusTitle, titleParams)

        val statusRow = LinearLayout(this)
        statusRow.orientation = LinearLayout.HORIZONTAL
        val statusHolder = arrayOf(BookRecord.normalizeReadingStatus(book.readingStatus, false))
        val unread = classificationStatusButton("未读")
        val reading = classificationStatusButton("阅读中")
        val finished = classificationStatusButton("已读完")
        statusRow.addView(unread, weightedButtonParams(0))
        statusRow.addView(reading, weightedButtonParams(dp(6)))
        statusRow.addView(finished, weightedButtonParams(dp(6)))
        val tokens = ThemeModeHelper.resolveAppTokens(this)
        if (tokens.glassPanelsEnabled) GlassPanelControls.segmentTrack(statusRow, tokens)
        val refreshStatus = Runnable {
            fun bind(button: Button, status: String) {
                val selected = status == statusHolder[0]
                if (tokens.glassPanelsEnabled) GlassPanelControls.segment(button, tokens, selected)
                else AppUiUtils.styleSelectionButton(this, button, selected)
            }
            bind(unread, BookRecord.STATUS_UNREAD)
            bind(reading, BookRecord.STATUS_READING)
            bind(finished, BookRecord.STATUS_FINISHED)
        }
        unread.setOnClickListener {
            statusHolder[0] = BookRecord.STATUS_UNREAD
            refreshStatus.run()
        }
        reading.setOnClickListener {
            statusHolder[0] = BookRecord.STATUS_READING
            refreshStatus.run()
        }
        finished.setOnClickListener {
            statusHolder[0] = BookRecord.STATUS_FINISHED
            refreshStatus.run()
        }
        refreshStatus.run()
        val rowParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        )
        rowParams.topMargin = dp(8)
        content.addView(statusRow, rowParams)

        showShelfPanel(source, "分类与阅读状态", content, "保存") {
            safeExecute({
                databaseHelper.updateBookClassification(
                    book.id,
                    parseTags(tagsInput.text?.toString() ?: ""),
                    seriesInput.text?.toString() ?: "",
                    statusHolder[0],
                )
                runOnBookshelfUiThread { refreshBooks() }
            }, "update book classification")
        }
    }

    private fun showBatchClassificationActions() {
        if (selectedBookIds.isEmpty()) return
        showActionMenu(batchClassifyButton, "批量分类", listOf(
            MenuChoice("添加标签", R.drawable.ic_action_tag) { showBatchTagInput(true) },
            MenuChoice("移除标签", R.drawable.ic_action_remove) { showBatchTagInput(false) },
            MenuChoice("设置系列", R.drawable.ic_action_series) { showBatchSeriesInput() },
            MenuChoice("清除系列", R.drawable.ic_action_remove, danger = true) { applyBatchSeries("") },
            MenuChoice("设置阅读状态", R.drawable.ic_action_status) { showBatchStatusDialog() },
        ))
    }

    private fun showBatchTagInput(add: Boolean) {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val input = classificationInput("标签，用逗号分隔")
        container.addView(input)
        BookshelfTagFilterHelper.appendExistingTagSuggestions(
            this,
            container,
            BookshelfFilter.collectTagCounts(allBooks),
            input,
        )
        showShelfPanel(batchClassifyButton, if (add) "添加标签" else "移除标签", container, "确定") {
            val tags = parseTags(input.text?.toString() ?: "")
            val ids: Set<Long> = HashSet(selectedBookIds)
            safeExecute({
                if (add) databaseHelper.addTagsToBooks(ids, tags) else databaseHelper.removeTagsFromBooks(ids, tags)
                runOnBookshelfUiThread { refreshBooks() }
            }, if (add) "batch add tags" else "batch remove tags")
        }
    }

    private fun showBatchSeriesInput() {
        val input = newSeriesInput()
        showShelfPanel(batchClassifyButton, "设置系列", input, "确定") {
            applyBatchSeries(input.text.toString().trim())
        }
    }

    private fun applyBatchSeries(series: String) {
        val ids: Set<Long> = HashSet(selectedBookIds)
        safeExecute({
            databaseHelper.setSeriesForBooks(ids, series)
            runOnBookshelfUiThread { refreshBooks() }
        }, "batch set series")
    }

    private fun showBatchStatusDialog() {
        val ids: Set<Long> = HashSet(selectedBookIds)
        fun changeStatus(status: String) {
            safeExecute({
                databaseHelper.setReadingStatusForBooks(ids, status)
                runOnBookshelfUiThread { refreshBooks() }
            }, "batch set reading status")
        }
        showActionMenu(batchClassifyButton, "设置阅读状态", listOf(
            MenuChoice("未读", R.drawable.ic_action_open) { changeStatus(BookRecord.STATUS_UNREAD) },
            MenuChoice("阅读中", R.drawable.ic_action_status) { changeStatus(BookRecord.STATUS_READING) },
            MenuChoice("已读完", R.drawable.ic_action_read) { changeStatus(BookRecord.STATUS_FINISHED) },
        ))
    }

    private fun newSeriesInput(): EditText {
        val names = allBooks.mapNotNull { it.series?.trim() }.filter { it.isNotEmpty() }.distinct().sorted()
        return android.widget.AutoCompleteTextView(this).apply {
            styleClassificationInput(this, "系列名称，可留空")
            threshold = 1
            bindSuggestions(this@BookshelfActivity, names)
            setOnClickListener { if (text.isEmpty() && names.isNotEmpty()) showDropDown() }
        }
    }

    private fun classificationInput(hint: String): EditText =
        EditText(this).also { styleClassificationInput(it, hint) }

    private fun styleClassificationInput(input: EditText, hint: String) {
        input.hint = hint
        input.isSingleLine = true
        input.setBackgroundResource(R.drawable.bg_app_input)
        input.setPadding(dp(12), dp(10), dp(12), dp(10))
    }

    private fun classificationStatusButton(text: String): Button {
        val button = Button(this)
        button.text = text
        button.isAllCaps = false
        button.minWidth = 0
        button.minHeight = dp(40)
        return button
    }

    private fun weightedButtonParams(startMargin: Int): LinearLayout.LayoutParams {
        val params = LinearLayout.LayoutParams(0, dp(40), 1f)
        params.marginStart = startMargin
        return params
    }

    private fun parseTags(value: String?): List<String> {
        val result: MutableList<String> = ArrayList()
        if (value == null) return result
        for (part in value.split(Regex("[,，]"))) {
            val tag = part.trim()
            if (tag.isNotEmpty() && !result.contains(tag)) result.add(tag)
        }
        return result
    }

    private fun dp(value: Int): Int = Math.round(resources.displayMetrics.density * value)

    private fun dismissBookActionsPopup() {
        val popup = bookActionsPopup
        if (popup != null && popup.isShowing) {
            popup.dismiss()
        }
        bookActionsPopup = null
    }

    private fun attachCover(bookId: Long, uri: Uri?) {
        if (uri == null) return
        showLoading("正在保存封面...")
        safeExecute({
            try {
                val currentBook = databaseHelper.getBook(bookId)
                val coverFile = CoverImageStore.saveCompressedCover(this, uri, "cover_" + bookId)
                if (currentBook != null && !currentBook.coverPath.isNullOrBlank()) {
                    FileAssetHelper.deleteIfExists(currentBook.coverPath)
                }
                databaseHelper.setCoverPath(bookId, coverFile.absolutePath)
                runOnBookshelfUiThread {
                    pendingCoverBookId = -1L
                    hideLoading()
                    refreshBooks()
                    showToast("封面已更新")
                }
            } catch (error: Exception) {
                runOnBookshelfUiThread {
                    pendingCoverBookId = -1L
                    hideLoading()
                    showToast("保存封面失败: " + error.message)
                }
            }
        }, "attach book cover")
    }

    private fun removeCover(book: BookRecord) {
        safeExecute({
            FileAssetHelper.deleteIfExists(book.coverPath)
            databaseHelper.setCoverPath(book.id, null)
            runOnBookshelfUiThread {
                refreshBooks()
                showToast("已移除封面")
            }
        }, "remove book cover")
    }

    private fun confirmDelete(book: BookRecord) {
        AppPrompt(this, "删除书籍")
            .setMessage("确定要删除《" + book.title + "》吗？")
            .setNegativeButton("取消", null)
            .setPositiveButton("删除") { _, _ ->
                safeExecute({
                    if (!databaseHelper.deleteBook(book.id)) {
                        runOnBookshelfUiThread { showToast("书库写入失败，未删除书籍。请检查存储空间。") }
                        return@safeExecute
                    }
                    BookSearchIndex.delete(this, book.id)
                    runOnBookshelfUiThread {
                        refreshBooks()
                        showToast("已删除")
                    }
                }, "delete book")
            }
            .show(destructive = true)
    }

    private fun selectedBooksSnapshot(): List<BookRecord> {
        val result: MutableList<BookRecord> = ArrayList()
        for (book in allBooks) {
            if (selectedBookIds.contains(book.id)) result.add(book)
        }
        return result
    }

    private fun confirmBatchDelete() {
        val selected = selectedBooksSnapshot()
        if (selected.isEmpty()) return
        AppPrompt(this, "删除 " + selected.size + " 本书籍")
            .setMessage("将删除所选书籍、章节、书签和本地文件，此操作不可撤销。")
            .setNegativeButton("取消", null)
            .setPositiveButton("删除") { _, _ ->
                val ids: Set<Long> = HashSet(selectedBookIds)
                showLoading("正在删除 " + ids.size + " 本书籍...")
                safeExecute({
                    if (!databaseHelper.deleteBooks(ids)) {
                        runOnBookshelfUiThread {
                            hideLoading()
                            showToast("书库写入失败，未删除书籍。请检查存储空间。")
                        }
                        return@safeExecute
                    }
                    for (id in ids) BookSearchIndex.delete(this, id)
                    runOnBookshelfUiThread {
                        selectedBookIds.clear()
                        setBookshelfManagementMode(false)
                        hideLoading()
                        refreshBooks()
                        showToast("已删除 " + ids.size + " 本书籍")
                    }
                }, "batch delete books")
            }
            .show(destructive = true)
    }

    private fun startBatchExport() {
        pendingExportBooks = ArrayList(selectedBooksSnapshot())
        if (pendingExportBooks.isEmpty()) return
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        startActivityForResult(intent, REQUEST_EXPORT_BOOKS_DIRECTORY)
    }

    private fun exportPendingBooks(directoryUri: Uri) {
        val books: List<BookRecord> = ArrayList(pendingExportBooks)
        pendingExportBooks.clear()
        if (books.isEmpty()) return
        showLoading("正在导出 " + books.size + " 本书籍...")
        safeExecute({
            var success = 0
            var failed = 0
            val directory = DocumentFile.fromTreeUri(this, directoryUri)
            if (directory == null || !directory.canWrite()) {
                runOnBookshelfUiThread {
                    hideLoading()
                    showToast("无法写入所选目录")
                }
                return@safeExecute
            }
            val usedNames: MutableSet<String> = HashSet()
            for (child in directory.listFiles()) {
                child.name?.let { usedNames.add(it) }
            }
            val resolver: ContentResolver = contentResolver
            for (book in books) {
                val source = book.localPath?.let { File(it) }
                if (source == null || !source.isFile) {
                    failed++
                    continue
                }
                val fileName = BookExportNaming.uniqueFileName(book, usedNames)
                val target = directory.createFile(mimeTypeForBook(book), fileName)
                if (target == null) {
                    failed++
                    continue
                }
                try {
                    FileInputStream(source).use { input ->
                        val output: OutputStream = resolver.openOutputStream(target.uri, "w")
                            ?: throw java.io.IOException("无法创建导出文件")
                        output.use { out ->
                            val buffer = ByteArray(16 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                out.write(buffer, 0, read)
                            }
                        }
                    }
                    success++
                } catch (error: Exception) {
                    failed++
                    target.delete()
                    Log.w(TAG, "Export book failed: " + book.id, error)
                }
            }
            val finalSuccess = success
            val finalFailed = failed
            runOnBookshelfUiThread {
                hideLoading()
                if (finalFailed == 0) showToast("已导出 " + finalSuccess + " 本书籍")
                else showToast("导出完成：成功 " + finalSuccess + "，失败 " + finalFailed)
            }
        }, "batch export books")
    }

    private fun mimeTypeForBook(book: BookRecord?): String {
        if (book != null && "epub".equals(book.bookType, ignoreCase = true)) return "application/epub+zip"
        if (book != null && "pdf".equals(book.bookType, ignoreCase = true)) return "application/pdf"
        return "text/plain"
    }

    private fun maybeAutoOpenLastBook() {
        safeExecute({
            try {
                val bookId = databaseHelper.getMostRecentBookId()
                if (bookId > 0) {
                    runOnBookshelfUiThread { openBook(bookId) }
                }
            } catch (_: Exception) {
            }
        }, "auto open last book")
    }

    private fun performAutoOpenFastPath(bookId: Long) {
        autoOpenConsumed = true
        safeExecute({
            try {
                val book = databaseHelper.getBook(bookId)
                if (book == null) {
                    runOnBookshelfUiThread {
                        autoOpenConsumed = false
                        showBookshelfLoadingState()
                        refreshBooks()
                    }
                    return@safeExecute
                }
                runOnBookshelfUiThread {
                    val single: MutableList<BookRecord> = ArrayList()
                    single.add(book)
                    listAdapter.setItems(single)
                    gridAdapter.setItems(single)
                    updateAddEntryVisibility()
                    updateBookshelfStatsText()
                    booksLoaded = true
                    booksLoading = false
                    applyBookshelfMode()

                    val container: View = if (isCardMode()) gridBooks else listBooks
                    container.post {
                        if (!isBookshelfActive()) {
                            return@post
                        }
                        var sourceView: View? = null
                        if (isCardMode() && gridBooks.childCount > 0) {
                            sourceView = gridBooks.getChildAt(0)
                        } else if (!isCardMode() && listBooks.childCount > 0) {
                            sourceView = listBooks.getChildAt(0)
                        }
                        openBook(book.id, sourceView)
                        autoOpenConsumed = false

                        safeExecute({
                            try {
                                val books = databaseHelper.getBooks()
                                runOnBookshelfUiThread {
                                    booksLoading = false
                                    booksLoaded = true
                                    allBooks.clear()
                                    allBooks.addAll(books)
                                    applyFilter(currentQuery())
                                    scrollToBook(bookId)
                                }
                            } catch (_: Exception) {
                                runOnBookshelfUiThread {
                                    booksLoading = false
                                    applyFilter(currentQuery())
                                }
                            }
                        }, "load full bookshelf behind reader")
                    }
                }
            } catch (_: Exception) {
                runOnBookshelfUiThread {
                    autoOpenConsumed = false
                    showBookshelfLoadingState()
                    refreshBooks()
                }
            }
        }, "auto open fast path")
    }

    private fun scrollToBook(bookId: Long) {
        if (isCardMode()) {
            for (i in 0 until gridAdapter.count) {
                val item = gridAdapter.getItem(i)
                if (item != null && item.id == bookId) {
                    gridBooks.setSelection(i)
                    return
                }
            }
        } else {
            for (i in 0 until listAdapter.count) {
                val item = listAdapter.getItem(i)
                if (item.id == bookId) {
                    listBooks.setSelection(i)
                    return
                }
            }
        }
    }

    private fun showBookshelfLoadingState() {
        if (!booksLoaded) {
            emptyLayout.visibility = View.GONE
            gridBooks.visibility = View.GONE
            listBooks.visibility = View.GONE
            applyBookshelfMode()
        }
        updateBookshelfStatsText()
    }

    private fun showLoading(message: String) {
        showDetailedLoading(message, detail = null, current = 0, total = 0, onCancel = null)
    }

    private fun showDetailedLoading(
        message: String,
        detail: String?,
        current: Int,
        total: Int,
        onCancel: (() -> Unit)?,
    ) {
        loadingText.text = message
        val showBar = total > 0
        loadingProgressBar?.apply {
            visibility = if (showBar) View.VISIBLE else View.GONE
            if (showBar) {
                max = total
                progress = current.coerceIn(0, total)
            }
        }
        loadingSpinner?.visibility = if (showBar) View.GONE else View.VISIBLE
        loadingDetailText?.apply {
            val text = detail?.trim().orEmpty()
            visibility = if (text.isNotEmpty()) View.VISIBLE else View.GONE
            this.text = text
        }
        loadingCancelButton?.apply {
            visibility = if (onCancel != null) View.VISIBLE else View.GONE
            isEnabled = true
            text = "取消"
            setOnClickListener(
                if (onCancel != null) {
                    View.OnClickListener {
                        isEnabled = false
                        text = "正在取消..."
                        onCancel()
                    }
                } else null,
            )
        }
        loadingLayout.visibility = View.VISIBLE
    }

    private fun hideLoading() {
        loadingProgressBar?.visibility = View.GONE
        loadingSpinner?.visibility = View.VISIBLE
        loadingDetailText?.visibility = View.GONE
        loadingCancelButton?.visibility = View.GONE
        loadingCancelButton?.setOnClickListener(null)
        loadingLayout.visibility = View.GONE
    }

    private fun showToast(message: String) {
        AppUiUtils.showToast(this, message)
    }

    private fun isCardMode(): Boolean = VIEW_MODE_CARD == settingsStore.bookshelfViewMode

    private fun currentQuery(): String = searchInput.text?.toString() ?: ""

    private fun normalizeQuery(query: String?): String = query?.trim()?.lowercase(Locale.ROOT) ?: ""

    private fun readableError(error: Throwable?): String {
        val message = error?.message
        if (message.isNullOrBlank()) {
            return "未知错误"
        }
        return message
    }

    companion object {
        private const val TAG = "BookshelfActivity"
        private const val REQUEST_PICK_BOOK = 1001
        private const val REQUEST_PICK_COVER = 1002
        private const val REQUEST_EXPORT_BOOKS_DIRECTORY = 1003
        private const val VIEW_MODE_CARD = "card"
        private const val STATE_HOME_PAGE = "state_home_page"
        private const val STATE_TAG_FILTERS = "state_tag_filters"
        private const val STATE_TAG_MATCH_ANY = "state_tag_match_any"
        private const val PROGRESS_PREFETCH_FAILURE_HINT_MS = 3000L
        const val EXTRA_AUTO_OPEN_BOOK_ID = "com.metahumanz.pacilread.EXTRA_AUTO_OPEN_BOOK_ID"
    }
}

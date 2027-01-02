package com.metahumanz.pacilread

import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import com.metahumanz.pacilread.ui.HomeSheet
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.TextView
import com.metahumanz.pacilread.importer.BookDuplicateDetector
import com.metahumanz.pacilread.importer.BookFileNameParser
import com.metahumanz.pacilread.importer.BookImportService
import com.metahumanz.pacilread.importer.EmptyBookException
import com.metahumanz.pacilread.model.BookRecord
import com.metahumanz.pacilread.reader.search.BookSearchIndex
import com.metahumanz.pacilread.storage.JsonDatabase
import com.metahumanz.pacilread.theme.AppThemeStylist
import com.metahumanz.pacilread.theme.ThemeModeHelper
import com.metahumanz.pacilread.ui.GlassPanelControls
import java.io.IOException
import java.io.InterruptedIOException
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 文件夹批量导入与多文件导入统一控制器。
 *
 * 两级清爽流程（无居中雷霆大弹窗）：
 * 1. 扫描完成弹原生极简 `AlertDialog`：仅摘要文字 + 按子文件夹打标签勾选框 + 「查看或筛选清单」入口；
 *    直接点「跳过重复导入」或「发现重复询问」即可零负担开导；
 * 2. 需要逐本挑选、搜索、批量打标签时，再进入仿 `dialog_toc.xml` 的全屏清单页；
 * 3. 每批书目和章节一起持久化，取消时再保存已经解析完成的部分。
 */
internal class BookshelfFolderImportController(
    private val activity: Activity,
    private val databaseHelper: JsonDatabase,
    private val importService: BookImportService,
    private val executor: ExecutorService,
    private val host: Host,
) {
    interface Host {
        fun isActive(): Boolean
        fun runOnUi(action: Runnable)
        fun currentBooksSnapshot(): List<BookRecord>
        fun showProgress(message: String, detail: String?, current: Int, total: Int, onCancel: (() -> Unit)?)
        fun hideProgress()
        fun refreshBooks()
        fun showToast(message: String)
    }

    private enum class DuplicatePolicy { SKIP, ASK, IMPORT_ALL }

    private data class ImportCandidate(
        val key: String,
        val file: BookImportService.DiscoveredBookFile,
        val prepared: BookImportService.PreparedImport,
        val tags: List<String>,
    )

    private data class FailureDetail(val displayName: String, val reason: String)

    private val cancelFlag = AtomicBoolean(false)
    private val queuedCandidates = AtomicReference<List<ImportCandidate>?>(null)
    private var activeDialog: Dialog? = null

    fun release() {
        cancelFlag.set(true)
        activeDialog?.dismiss()
        activeDialog = null
        queuedCandidates.getAndSet(null)?.let(::cleanupCandidates)
    }

    fun startDirectoryImport(treeUri: Uri) {
        cancelFlag.set(false)
        host.showProgress(
            message = "正在扫描文件夹...",
            detail = "准备读取目录结构",
            current = 0,
            total = 0,
            onCancel = { cancelFlag.set(true) },
        )
        executor.execute {
            val result = try {
                importService.scanBooksInDirectory(
                    treeUri = treeUri,
                    isCancelled = { cancelFlag.get() },
                    onProgress = { foundCount, currentDir ->
                        val dirLabel = if (currentDir.isEmpty()) "根目录" else currentDir
                        host.runOnUi(Runnable {
                            if (!cancelFlag.get()) {
                                host.showProgress(
                                    message = "正在扫描文件夹 · 已发现 $foundCount 本",
                                    detail = dirLabel,
                                    current = 0,
                                    total = 0,
                                    onCancel = { cancelFlag.set(true) },
                                )
                            }
                        })
                    },
                )
            } catch (_: InterruptedIOException) {
                host.runOnUi(Runnable {
                    host.hideProgress()
                    host.showToast("已取消扫描")
                })
                return@execute
            } catch (error: Exception) {
                Log.w(TAG, "扫描文件夹失败", error)
                host.runOnUi(Runnable {
                    host.hideProgress()
                    host.showToast("无法扫描文件夹：${error.message ?: error.javaClass.simpleName}")
                })
                return@execute
            }

            host.runOnUi(Runnable {
                host.hideProgress()
                if (!host.isActive()) return@Runnable
                if (result.files.isEmpty()) {
                    val skippedHint = if (result.skippedDirectories > 0) "（跳过 ${result.skippedDirectories} 个无权限目录）" else ""
                    host.showToast("没有找到可导入的 TXT、EPUB 或 PDF 文件$skippedHint")
                    return@Runnable
                }
                showCompactConfirmDialog(result)
            })
        }
    }

    fun startFileUrisImport(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val files = uris.map { uri ->
            BookImportService.DiscoveredBookFile(
                uri = uri,
                displayName = "",
                extension = "",
                relativeDir = "",
                folderTags = emptyList(),
                sizeBytes = 0L,
            )
        }
        startPreparedPipeline(files, autoFolderTags = false, extraTags = emptyList(), policy = DuplicatePolicy.ASK)
    }

    /**
     * 第一级：原生极简确认框（最多 3 个控件 + 原生三按钮）。
     */
    private fun showCompactConfirmDialog(scanResult: BookImportService.DirectoryScanResult) {
        val tokens = ThemeModeHelper.resolveAppTokens(activity)
        val files = scanResult.files
        val uniqueFolderTags = files.flatMap { it.folderTags }.distinct()

        val txtCount = files.count { it.extension == ".txt" }
        val epubCount = files.count { it.extension == ".epub" }
        val pdfCount = files.count { it.extension == ".pdf" }
        val summaryParts = ArrayList<String>()
        if (txtCount > 0) summaryParts.add("TXT $txtCount")
        if (epubCount > 0) summaryParts.add("EPUB $epubCount")
        if (pdfCount > 0) summaryParts.add("PDF $pdfCount")
        val skipHint = if (scanResult.skippedDirectories > 0) "（跳过 ${scanResult.skippedDirectories} 个不可读目录）" else ""

        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(6))
        }

        // 控件 1：摘要文本
        content.addView(TextView(activity).apply {
            text = "发现 ${files.size} 本书籍（${summaryParts.joinToString(" · ")}）$skipHint"
            textSize = 14f
            setTextColor(tokens.textPrimary)
        })

        // 控件 2：按子文件夹名自动打标签勾选框（仅有子目录时显示）
        val autoTagCheck = if (uniqueFolderTags.isNotEmpty()) {
            val preview = uniqueFolderTags.take(3).joinToString(" · ")
            val suffix = if (uniqueFolderTags.size > 3) "…" else ""
            CheckBox(activity).apply {
                text = "按子文件夹名自动添加标签（$preview$suffix）"
                textSize = 13f
                isChecked = true
                setTextColor(tokens.textPrimary)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = dp(10) }
            }.also(content::addView)
        } else null

        // 控件 3：原生描边按钮，按需进入全屏清单页
        val openListBtn = Button(activity).apply {
            text = "查看或筛选清单 (${files.size} 本) ›"
            textSize = 13f
            isAllCaps = false
            minimumWidth = 0
            minimumHeight = 0
        }
        AppThemeStylist.styleActionButton(activity, openListBtn, AppThemeStylist.ROLE_OUTLINE_BUTTON, tokens)
        content.addView(openListBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(42),
        ).apply { topMargin = dp(12) })

        val dialog = AppPrompt(activity, "批量导入")
            .setView(content)
            .setNegativeButton("取消", null)
            .setNeutralButton("发现重复询问") { _, _ ->
                startPreparedPipeline(
                    files = files,
                    autoFolderTags = autoTagCheck?.isChecked == true,
                    extraTags = emptyList(),
                    policy = DuplicatePolicy.ASK,
                )
            }
            .setPositiveButton("跳过重复导入") { _, _ ->
                startPreparedPipeline(
                    files = files,
                    autoFolderTags = autoTagCheck?.isChecked == true,
                    extraTags = emptyList(),
                    policy = DuplicatePolicy.SKIP,
                )
            }
            .show { if (activeDialog === it) activeDialog = null }

        openListBtn.setOnClickListener {
            val initialAutoTag = autoTagCheck?.isChecked ?: false
            if (dialog is com.metahumanz.pacilread.ui.HomeOverlay.PanelDialog) {
                dialog.finish { showFullscreenImportList(scanResult, initialAutoTag) }
            } else {
                dialog.dismiss()
                showFullscreenImportList(scanResult, initialAutoTag)
            }
        }
        activeDialog = dialog
    }

    /**
     * 第二级：按需进入的 PacilRead 全屏清单页（仿 `dialog_toc.xml` / `activity_settings.xml`）。
     */
    private fun showFullscreenImportList(
        scanResult: BookImportService.DirectoryScanResult,
        initialAutoTag: Boolean,
    ) {
        val tokens = ThemeModeHelper.resolveAppTokens(activity)
        val files = scanResult.files
        val checkedFlags = BooleanArray(files.size) { true }
        var searchKeyword = ""
        var duplicatePolicy = DuplicatePolicy.SKIP
        val uniqueFolderTags = files.flatMap { it.folderTags }.distinct()

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = AppThemeStylist.createBackdropDrawable(tokens)
        }

        // 顶部 56dp 标题栏
        val topBar = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(8), dp(8), dp(6))
        }
        val titleCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(activity).apply {
            text = "选择导入书籍"
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
            setTextColor(tokens.textPrimary)
        })
        val headerStats = TextView(activity).apply {
            textSize = 12f
            setTextColor(tokens.textSecondary)
        }
        titleCol.addView(headerStats)
        topBar.addView(titleCol)

        val closeBtn = TextView(activity).apply {
            text = "×"
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(tokens.textPrimary)
            contentDescription = "关闭"
        }
        topBar.addView(closeBtn, LinearLayout.LayoutParams(dp(48), dp(48)))
        root.addView(topBar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // 搜索 + 全选/反选行
        val toolbar = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(4), dp(16), dp(8))
        }
        val searchBox = EditText(activity).apply {
            hint = "筛选文件名或子目录..."
            isSingleLine = true
            textSize = 13.5f
            setTextColor(tokens.textPrimary)
            setHintTextColor(tokens.textMuted)
            background = AppThemeStylist.createSurfaceDrawable(activity, tokens, AppThemeStylist.ROLE_INPUT)
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        val selectAllBtn = Button(activity).apply {
            text = "全不选"
            textSize = 12f
            isAllCaps = false
            minimumWidth = 0
            minimumHeight = 0
            setPadding(dp(10), 0, dp(10), 0)
        }
        val invertBtn = Button(activity).apply {
            text = "反选"
            textSize = 12f
            isAllCaps = false
            minimumWidth = 0
            minimumHeight = 0
            setPadding(dp(10), 0, dp(10), 0)
        }
        AppThemeStylist.styleActionButton(activity, selectAllBtn, AppThemeStylist.ROLE_OUTLINE_BUTTON, tokens)
        AppThemeStylist.styleActionButton(activity, invertBtn, AppThemeStylist.ROLE_SOFT_BUTTON, tokens)
        toolbar.addView(searchBox, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        toolbar.addView(selectAllBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36)).apply { marginStart = dp(8) })
        toolbar.addView(invertBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36)).apply { marginStart = dp(6) })
        root.addView(toolbar)

        // 紧凑配置单卡（bg_app_card）
        val configCard = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = AppThemeStylist.createSurfaceDrawable(activity, tokens, AppThemeStylist.ROLE_CARD)
            setPadding(dp(14), dp(10), dp(14), dp(12))
        }
        val autoTagCheck = CheckBox(activity).apply {
            val preview = uniqueFolderTags.take(4).joinToString(" · ")
            text = if (uniqueFolderTags.isNotEmpty()) {
                "按子文件夹名自动打标签（$preview${if (uniqueFolderTags.size > 4) "…" else ""}）"
            } else {
                "当前目录无子文件夹层级"
            }
            textSize = 12.5f
            isEnabled = uniqueFolderTags.isNotEmpty()
            isChecked = uniqueFolderTags.isNotEmpty() && initialAutoTag
            setTextColor(tokens.textPrimary)
        }
        configCard.addView(autoTagCheck)

        val extraTagsInput = EditText(activity).apply {
            hint = "统一附加标签（可选，逗号分隔）"
            isSingleLine = true
            textSize = 13f
            setTextColor(tokens.textPrimary)
            setHintTextColor(tokens.textMuted)
            background = AppThemeStylist.createSurfaceDrawable(activity, tokens, AppThemeStylist.ROLE_INPUT)
            setPadding(dp(10), dp(7), dp(10), dp(7))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(6) }
        }
        configCard.addView(extraTagsInput)
        BookshelfTagFilterHelper.appendExistingTagSuggestions(
            activity,
            configCard,
            BookshelfFilter.collectTagCounts(host.currentBooksSnapshot()),
            extraTagsInput,
            tokens,
        )

        val policyRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(10) }
        }
        val policyButtons = listOf(
            DuplicatePolicy.SKIP to Button(activity).apply { text = "跳过重复"; textSize = 12f; isAllCaps = false; minimumWidth = 0; minimumHeight = 0 },
            DuplicatePolicy.ASK to Button(activity).apply { text = "发现询问"; textSize = 12f; isAllCaps = false; minimumWidth = 0; minimumHeight = 0 },
            DuplicatePolicy.IMPORT_ALL to Button(activity).apply { text = "全部导入"; textSize = 12f; isAllCaps = false; minimumWidth = 0; minimumHeight = 0 },
        )
        if (tokens.glassPanelsEnabled) GlassPanelControls.segmentTrack(policyRow, tokens)
        val refreshPolicyButtons = {
            for ((policy, btn) in policyButtons) {
                if (tokens.glassPanelsEnabled) GlassPanelControls.segment(btn, tokens, policy == duplicatePolicy)
                else AppThemeStylist.styleActionButton(
                    activity,
                    btn,
                    if (policy == duplicatePolicy) AppThemeStylist.ROLE_PRIMARY_BUTTON else AppThemeStylist.ROLE_OUTLINE_BUTTON,
                    tokens,
                )
            }
        }
        for ((idx, pair) in policyButtons.withIndex()) {
            val (policy, btn) = pair
            if (tokens.glassPanelsEnabled) btn.setPadding(0, 0, 0, 0)
            btn.setOnClickListener {
                duplicatePolicy = policy
                refreshPolicyButtons()
            }
            policyRow.addView(btn, LinearLayout.LayoutParams(0, dp(34), 1f).apply {
                if (idx > 0 && !tokens.glassPanelsEnabled) leftMargin = dp(6)
            })
        }
        refreshPolicyButtons()
        configCard.addView(policyRow)
        // On a sheet the options scroll with the list. A short keyboard viewport
        // must leave results reachable without dismissing the keyboard first.
        val options = if (tokens.glassPanelsEnabled) LinearLayout(activity) else root
        options.addView(configCard, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply {
            leftMargin = dp(16)
            rightMargin = dp(16)
            bottomMargin = dp(6)
        })

        // 占满剩余高度的高性能 ListView + ViewHolder
        val visibleIndices = ArrayList<Int>(files.size).apply { for (i in files.indices) add(i) }
        val startBtn = Button(activity).apply {
            isAllCaps = false
            textSize = 14f
            minimumWidth = 0
            minimumHeight = 0
        }
        AppThemeStylist.styleActionButton(activity, startBtn, AppThemeStylist.ROLE_PRIMARY_BUTTON, tokens)

        val updateCounts = {
            val selectedCount = checkedFlags.count { it }
            headerStats.text = "已选 $selectedCount / ${files.size} 本"
            startBtn.text = "开始导入 ($selectedCount)"
            startBtn.isEnabled = selectedCount > 0
            startBtn.alpha = if (selectedCount > 0) 1f else 0.45f
            val allVisibleChecked = visibleIndices.isNotEmpty() && visibleIndices.all { checkedFlags[it] }
            selectAllBtn.text = if (allVisibleChecked) "全不选" else "全选"
        }

        val chipRadius = BookshelfTagFilterHelper.chipRadiusPx(tokens, activity.resources.displayMetrics.density)
        val adapter = object : BaseAdapter() {
            override fun getCount(): Int = visibleIndices.size
            override fun getItem(position: Int): BookImportService.DiscoveredBookFile = files[visibleIndices[position]]
            override fun getItemId(position: Int): Long = visibleIndices[position].toLong()

            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val holder: PreviewHolder
                val view: View
                if (convertView == null) {
                    val row = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(16), dp(10), dp(16), dp(10))
                    }
                    val check = CheckBox(activity).apply {
                        isFocusable = false
                        isClickable = false
                    }
                    val textCol = LinearLayout(activity).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(8) }
                    }
                    val title = TextView(activity).apply {
                        textSize = 14f
                        maxLines = 1
                        ellipsize = android.text.TextUtils.TruncateAt.END
                        setTextColor(tokens.textPrimary)
                    }
                    val meta = TextView(activity).apply {
                        textSize = 11.5f
                        maxLines = 1
                        ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
                        setTextColor(tokens.textSecondary)
                    }
                    textCol.addView(title)
                    textCol.addView(meta)
                    val extBadge = TextView(activity).apply {
                        textSize = 10.5f
                        setTextColor(tokens.onPrimaryContainer)
                        background = AppThemeStylist.createRoundedDrawable(tokens.primaryContainer, 0, 0, chipRadius)
                        setPadding(dp(7), dp(2), dp(7), dp(2))
                    }
                    row.addView(check)
                    row.addView(textCol)
                    row.addView(extBadge, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        marginStart = dp(8)
                    })
                    holder = PreviewHolder(check, title, meta, extBadge)
                    row.tag = holder
                    view = row
                } else {
                    view = convertView
                    holder = convertView.tag as PreviewHolder
                }

                val realIdx = visibleIndices[position]
                val item = files[realIdx]
                holder.check.isChecked = checkedFlags[realIdx]
                holder.title.text = BookFileNameParser.parse(item.displayName).title.ifBlank { item.displayName }
                val dirLabel = item.relativeDir.ifBlank { "根目录" }
                val sizeLabel = if (item.sizeBytes > 0) " · ${formatSize(item.sizeBytes)}" else ""
                holder.meta.text = "$dirLabel$sizeLabel"
                holder.extBadge.text = item.extension.removePrefix(".").uppercase(Locale.ROOT)
                return view
            }
        }

        val listView = ListView(activity).apply {
            if (tokens.glassPanelsEnabled) {
                itemsCanFocus = true
                addHeaderView(options, null, false)
                GlassPanelControls.input(extraTagsInput, tokens)
                addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
                    if (bottom - top < oldBottom - oldTop && searchBox.hasFocus()) {
                        post {
                            if (searchBox.hasFocus() && adapter.count > 0) {
                                setSelectionFromTop(headerViewsCount, 0)
                            }
                        }
                    }
                }
            }
            this.adapter = adapter
            dividerHeight = max(1, dp(1) / 2)
            overScrollMode = View.OVER_SCROLL_NEVER
            setOnItemClickListener { _, _, position, _ ->
                val realIdx = visibleIndices.getOrNull(position - headerViewsCount) ?: return@setOnItemClickListener
                checkedFlags[realIdx] = !checkedFlags[realIdx]
                adapter.notifyDataSetChanged()
                updateCounts()
            }
        }
        root.addView(listView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        val rebuildFilter = {
            val kw = searchKeyword.trim().lowercase(Locale.ROOT)
            visibleIndices.clear()
            for (i in files.indices) {
                val item = files[i]
                if (kw.isEmpty() ||
                    item.displayName.lowercase(Locale.ROOT).contains(kw) ||
                    item.relativeDir.lowercase(Locale.ROOT).contains(kw)
                ) {
                    visibleIndices.add(i)
                }
            }
            adapter.notifyDataSetChanged()
            updateCounts()
        }

        selectAllBtn.setOnClickListener {
            val allVisibleChecked = visibleIndices.isNotEmpty() && visibleIndices.all { checkedFlags[it] }
            for (idx in visibleIndices) checkedFlags[idx] = !allVisibleChecked
            adapter.notifyDataSetChanged()
            updateCounts()
        }
        invertBtn.setOnClickListener {
            for (idx in visibleIndices) checkedFlags[idx] = !checkedFlags[idx]
            adapter.notifyDataSetChanged()
            updateCounts()
        }
        searchBox.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                searchKeyword = s?.toString().orEmpty()
                rebuildFilter()
            }
        })

        // 底部固定操作栏
        val bottomBar = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            if (!tokens.appModernPopupsEnabled) background = ColorDrawable(tokens.appSurface)
            setPadding(dp(16), dp(10), dp(16), dp(14))
        }
        val cancelBtn = Button(activity).apply {
            text = "取消"
            isAllCaps = false
            textSize = 14f
            minimumWidth = 0
            minimumHeight = 0
        }
        AppThemeStylist.styleActionButton(activity, cancelBtn, AppThemeStylist.ROLE_OUTLINE_BUTTON, tokens)
        bottomBar.addView(cancelBtn, LinearLayout.LayoutParams(0, dp(44), 1f))
        bottomBar.addView(startBtn, LinearLayout.LayoutParams(0, dp(44), 1.5f).apply { marginStart = dp(10) })
        root.addView(bottomBar)

        // 处理全屏系统栏安全内边距
        if (!tokens.appModernPopupsEnabled) root.setOnApplyWindowInsetsListener { view, insets ->
            val topInset: Int
            val bottomInset: Int
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val sys = insets.getInsets(WindowInsets.Type.systemBars())
                topInset = sys.top
                bottomInset = sys.bottom
            } else {
                @Suppress("DEPRECATION")
                topInset = insets.systemWindowInsetTop
                @Suppress("DEPRECATION")
                bottomInset = insets.systemWindowInsetBottom
            }
            topBar.setPadding(dp(20), dp(8) + topInset, dp(8), dp(6))
            bottomBar.setPadding(dp(16), dp(10), dp(16), dp(14) + bottomInset)
            view.onApplyWindowInsets(insets)
        }

        updateCounts()

        if (tokens.appModernPopupsEnabled) {
            val sheet = HomeSheet(activity, tokens)
            root.background = null
            titleCol.getChildAt(0).visibility = View.GONE
            closeBtn.visibility = View.GONE
            headerStats.gravity = Gravity.CENTER
            bottomBar.setPadding(0, dp(10), 0, 0)
            topBar.setPadding(0, 0, 0, dp(8))
            cancelBtn.setOnClickListener { sheet.window.requestCancel() }
            startBtn.setOnClickListener {
                val chosen = files.filterIndexed { index, _ -> checkedFlags[index] }
                val extraTags = parseTagInput(extraTagsInput.text?.toString())
                val useFolderTags = autoTagCheck.isEnabled && autoTagCheck.isChecked
                sheet.window.finish {
                    if (chosen.isNotEmpty()) startPreparedPipeline(chosen, useFolderTags, extraTags, duplicatePolicy)
                }
            }
            activeDialog = sheet.window
            sheet.window.setOnDismissListener { if (activeDialog === it) activeDialog = null }
            sheet.present("选择导入书籍", root, fillHeight = true)
            return
        }
        val dialog = AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Light_NoActionBar_Fullscreen)
            .setView(root)
            .create()
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(tokens.appBackground))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setWindowAnimations(R.style.ReaderFullscreenDialogAnimation)
        }
        closeBtn.setOnClickListener { dialog.dismiss() }
        cancelBtn.setOnClickListener { dialog.dismiss() }
        startBtn.setOnClickListener {
            val chosen = files.filterIndexed { index, _ -> checkedFlags[index] }
            val extraTags = parseTagInput(extraTagsInput.text?.toString())
            val useFolderTags = autoTagCheck.isEnabled && autoTagCheck.isChecked
            dialog.dismiss()
            if (chosen.isNotEmpty()) {
                startPreparedPipeline(chosen, useFolderTags, extraTags, duplicatePolicy)
            }
        }
        activeDialog = dialog
        dialog.showAppDialog(activity, fullscreen = true) { if (activeDialog == dialog) activeDialog = null }
    }

    private fun startPreparedPipeline(
        files: List<BookImportService.DiscoveredBookFile>,
        autoFolderTags: Boolean,
        extraTags: List<String>,
        policy: DuplicatePolicy,
    ) {
        cancelFlag.set(false)
        host.showProgress(
            message = "正在检查书籍 1/${files.size}...",
            detail = files.firstOrNull()?.displayName.orEmpty(),
            current = 0,
            total = files.size,
            onCancel = { cancelFlag.set(true) },
        )
        executor.execute {
            val candidates = ArrayList<ImportCandidate>(files.size)
            val failures = ArrayList<FailureDetail>()
            var cancelled = false
            for ((index, file) in files.withIndex()) {
                if (cancelFlag.get() || Thread.currentThread().isInterrupted || !host.isActive()) {
                    cancelled = true
                    break
                }
                host.runOnUi(Runnable {
                    host.showProgress(
                        message = "正在检查书籍 ${index + 1}/${files.size}",
                        detail = file.displayName.ifBlank { file.uri.lastPathSegment.orEmpty() },
                        current = index + 1,
                        total = files.size,
                        onCancel = { cancelFlag.set(true) },
                    )
                })
                try {
                    val prepared = importService.prepareFromUri(
                        uri = file.uri,
                        knownDisplayName = file.displayName.ifBlank { null },
                        isCancelled = { cancelFlag.get() },
                    )
                    val mergedTags = LinkedHashSet<String>()
                    if (autoFolderTags) mergedTags.addAll(file.folderTags)
                    mergedTags.addAll(extraTags)
                    candidates.add(ImportCandidate("incoming-$index", file, prepared, mergedTags.toList()))
                } catch (_: InterruptedIOException) {
                    cancelled = true
                    break
                } catch (error: Exception) {
                    failures.add(
                        FailureDetail(
                            displayName = file.displayName.ifBlank { file.uri.lastPathSegment ?: "未知文件" },
                            reason = if (error is SecurityException) "没有读取权限，请重新选择文件" else "无法读取或暂存文件，请检查文件和可用空间",
                        ),
                    )
                    Log.w(TAG, "导入预检失败: ${file.uri}", error)
                }
            }

            if (cancelled) {
                cleanupCandidates(candidates)
                host.runOnUi(Runnable {
                    host.hideProgress()
                    host.showToast("已取消导入")
                })
                return@execute
            }

            val existing = try {
                databaseHelper.backfillMissingContentHashes()
            } catch (error: Exception) {
                cleanupCandidates(candidates)
                host.runOnUi(Runnable {
                    host.hideProgress()
                    host.showToast("读取去重数据失败：${error.message ?: error.javaClass.simpleName}")
                })
                return@execute
            }

            val existingCandidates = existing.map {
                BookDuplicateDetector.Candidate("existing-${it.id}", it.title, it.author, it.contentSha256)
            }
            val incomingCandidates = candidates.map {
                BookDuplicateDetector.Candidate(it.key, it.prepared.title, it.prepared.author, it.prepared.contentSha256)
            }
            val duplicates = BookDuplicateDetector.detect(existingCandidates, incomingCandidates)

            // Host callbacks can be dropped on rotation. Keep ownership through the duplicate prompt
            // until the worker takes it, so release() can always dispose of unclaimed files.
            queuedCandidates.set(candidates)
            if (!host.isActive() || Thread.currentThread().isInterrupted) {
                discardQueued(candidates)
                return@execute
            }
            host.runOnUi(Runnable {
                host.hideProgress()
                if (!host.isActive() || cancelFlag.get()) {
                    discardQueued(candidates)
                    if (host.isActive()) host.showToast("已取消导入")
                    return@Runnable
                }
                if (candidates.isEmpty()) {
                    queuedCandidates.compareAndSet(candidates, null)
                    showImportResult(success = 0, skipped = 0, cancelled = false, failures = failures)
                    return@Runnable
                }
                if (duplicates.isEmpty() || policy == DuplicatePolicy.IMPORT_ALL) {
                    commitImportCandidates(candidates, emptySet(), failures)
                    return@Runnable
                }
                if (policy == DuplicatePolicy.SKIP) {
                    commitImportCandidates(candidates, duplicates.keys, failures)
                    return@Runnable
                }
                showDuplicateConfirmDialog(candidates, duplicates, failures)
            })
        }
    }

    private fun showDuplicateConfirmDialog(
        candidates: List<ImportCandidate>,
        duplicates: Map<String, BookDuplicateDetector.MatchType>,
        failures: List<FailureDetail>,
    ) {
        val tokens = ThemeModeHelper.resolveAppTokens(activity)
        val exactCount = duplicates.values.count { it == BookDuplicateDetector.MatchType.EXACT_CONTENT }
        val sameMetaCount = duplicates.size - exactCount
        val detailText = buildString {
            append("完全相同内容 ").append(exactCount).append(" 本，书名作者相同 ").append(sameMetaCount).append(" 本。\n\n")
            for (item in candidates) {
                val type = duplicates[item.key] ?: continue
                val badge = if (type == BookDuplicateDetector.MatchType.EXACT_CONTENT) "同内容" else "同名作者"
                append("• [").append(badge).append("] ").append(item.prepared.displayName).append('\n')
            }
        }.trim()

        val textView = TextView(activity).apply {
            text = detailText
            textSize = 13f
            setTextColor(tokens.textSecondary)
            setPadding(dp(20), dp(10), dp(20), dp(10))
        }
        val scroll = ScrollView(activity).apply {
            addView(textView)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (activity.resources.displayMetrics.heightPixels * 0.34f).roundToInt(),
            )
        }
        val dialog = AppPrompt(activity, "发现 ${duplicates.size} 本重复书籍")
            .setView(scroll)
            .setNegativeButton("跳过重复") { _, _ ->
                commitImportCandidates(candidates, duplicates.keys, failures)
            }
            .setPositiveButton("仍然全部导入") { _, _ ->
                commitImportCandidates(candidates, emptySet(), failures)
            }
            .setOnCancelListener { discardQueued(candidates) }
            .show { if (activeDialog === it) activeDialog = null }
        activeDialog = dialog
    }

    private fun commitImportCandidates(
        candidates: List<ImportCandidate>,
        skipKeys: Set<String>,
        previousFailures: List<FailureDetail>,
    ) {
        if (!host.isActive() || queuedCandidates.get() !== candidates) return
        val count = candidates.size - skipKeys.size
        cancelFlag.set(false)
        host.showProgress(
            message = if (count > 0) "正在导入 1/$count" else "正在跳过重复书籍",
            detail = candidates.firstOrNull { it.key !in skipKeys }?.prepared?.displayName,
            current = 0,
            total = count,
            onCancel = { cancelFlag.set(true) },
        )
        executor.execute {
            if (!queuedCandidates.compareAndSet(candidates, null)) return@execute
            val books = if (skipKeys.isEmpty()) candidates else candidates.filter { item ->
                val skip = item.key in skipKeys
                if (skip) item.prepared.deleteLocalCopy()
                !skip
            }
            var success = 0
            var cancelled = false
            val failures = ArrayList(previousFailures)
            val warmupBookIds = ArrayList<Long>()
            val pending = ArrayList<Pair<ImportCandidate, Long>>(SAVE_INTERVAL)
            // Keep only the original URIs and final tag choices for retry, never the staged copies.
            val retry = ArrayList<BookImportService.DiscoveredBookFile>()
            var unprocessed = 0
            fun retryLater(item: ImportCandidate) {
                item.prepared.deleteLocalCopy()
                retry.add(item.file.copy(folderTags = item.tags))
            }
            databaseHelper.ImportBatch().use { batch ->
                fun persist(): Boolean {
                    if (pending.isEmpty()) return true
                    try {
                        batch.commit()
                    } catch (error: Exception) {
                        Log.e(TAG, "保存导入批次失败", error)
                        for ((item, _) in pending) retryLater(item)
                        return false
                    }
                    success += pending.size
                    if (books.size <= MAX_INDEX_WARMUP_BOOKS) warmupBookIds.addAll(pending.map { it.second })
                    pending.clear()
                    return true
                }
                for ((index, item) in books.withIndex()) {
                    if (cancelFlag.get() || Thread.currentThread().isInterrupted || !host.isActive()) {
                        cancelled = true
                        cleanupCandidates(books.subList(index, books.size))
                        break
                    }
                    host.runOnUi(Runnable {
                        host.showProgress(
                            message = "正在导入 ${index + 1}/${books.size}",
                            detail = item.prepared.title.ifBlank { item.prepared.displayName },
                            current = index + 1,
                            total = books.size,
                            onCancel = { cancelFlag.set(true) },
                        )
                    })
                    val parsed = try {
                        importService.parsePrepared(item.prepared, false)
                    } catch (error: Exception) {
                        item.prepared.deleteLocalCopy()
                        val reason = when {
                            error is EmptyBookException -> "文件没有可读取的正文"
                            item.prepared.extension == ".epub" -> "无法读取 EPUB，请检查文件是否完整、是否有可读章节"
                            item.prepared.extension == ".pdf" -> "无法读取 PDF，请检查文件是否完整或需要密码"
                            else -> "未能读取正文，请检查文件内容和编码"
                        }
                        failures.add(FailureDetail(item.prepared.displayName, reason))
                        Log.w(TAG, "解析书籍失败: ${item.prepared.displayName}", error)
                        continue
                    }
                    val storageFailed = try {
                        pending.add(item to batch.add(parsed, item.tags))
                        pending.size >= SAVE_INTERVAL && !persist()
                    } catch (error: IOException) {
                        Log.e(TAG, "保存章节失败", error)
                        persist()
                        retryLater(item)
                        true
                    } catch (error: Exception) {
                        item.prepared.deleteLocalCopy()
                        failures.add(FailureDetail(item.prepared.displayName, "无法保存这本书"))
                        Log.w(TAG, "导入书籍失败: ${item.prepared.displayName}", error)
                        false
                    }
                    if (storageFailed) {
                        val remaining = books.subList(index + 1, books.size)
                        unprocessed = remaining.size
                        remaining.forEach(::retryLater)
                        return@use
                    }
                }
                // A cancellation still commits the books that completed parsing before it.
                persist()
            }

            host.runOnUi(Runnable {
                host.hideProgress()
                host.refreshBooks()
                showImportResult(success, skipKeys.size, cancelled, failures, retry, unprocessed)
                for (bookId in warmupBookIds) {
                    executor.execute {
                        try {
                            if (host.isActive()) BookSearchIndex(activity, databaseHelper).build(bookId) { !host.isActive() }
                        } catch (_: Exception) {
                        }
                    }
                }
            })
        }
    }

    private fun showImportResult(
        success: Int,
        skipped: Int,
        cancelled: Boolean,
        failures: List<FailureDetail>,
        retry: List<BookImportService.DiscoveredBookFile> = emptyList(),
        unprocessed: Int = 0,
    ) {
        val parts = ArrayList<String>()
        if (success > 0 || retry.isNotEmpty()) parts.add("已保存 $success 本")
        if (skipped > 0) parts.add("跳过重复 $skipped 本")
        if (failures.isNotEmpty()) parts.add("失败 ${failures.size} 本")
        if (retry.isNotEmpty()) parts.add("${retry.size - unprocessed} 本未保存")
        if (unprocessed > 0) parts.add("${unprocessed} 本尚未处理")
        if (cancelled) parts.add("已中止剩余任务")
        val summary = if (parts.isEmpty()) "没有可导入的书籍" else parts.joinToString("，")

        if (failures.isEmpty() && retry.isEmpty()) {
            host.showToast(summary)
            return
        }
        val detail = buildString {
            append(summary).append("。")
            if (retry.isNotEmpty()) {
                append("\n\n写入书库失败，请检查设备存储空间后重试。已保存的书不会重复导入。")
            }
            if (failures.isNotEmpty()) append("\n\n以下文件无法导入，请单独检查。\n")
            for (f in failures.take(20)) {
                append("• ").append(f.displayName).append("：").append(f.reason).append('\n')
            }
            if (failures.size > 20) append("另有 ").append(failures.size - 20).append(" 本未展开")
        }.trim()
        val prompt = AppPrompt(activity, if (retry.isEmpty()) "导入结果" else "导入未完成").setMessage(detail)
        if (retry.isEmpty()) {
            prompt.setPositiveButton("知道了", null)
        } else {
            prompt.setNegativeButton("稍后", null)
            prompt.setPositiveButton("重试 ${retry.size} 本") { _, _ ->
                startPreparedPipeline(retry, autoFolderTags = true, extraTags = emptyList(), policy = DuplicatePolicy.ASK)
            }
        }
        activeDialog = prompt.show { if (activeDialog === it) activeDialog = null }
    }

    private fun discardQueued(items: List<ImportCandidate>) {
        if (queuedCandidates.compareAndSet(items, null)) cleanupCandidates(items)
    }

    private fun cleanupCandidates(items: List<ImportCandidate>) {
        for (item in items) item.prepared.deleteLocalCopy()
    }

    private fun parseTagInput(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(Regex("[,，]")).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }

    private fun formatSize(bytes: Long): String = when {
        bytes >= 1024 * 1024 -> String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0))
        bytes >= 1024 -> String.format(Locale.ROOT, "%d KB", max(1L, bytes / 1024L))
        else -> "$bytes B"
    }

    private fun dp(value: Int): Int = (activity.resources.displayMetrics.density * value).roundToInt()

    private class PreviewHolder(
        val check: CheckBox,
        val title: TextView,
        val meta: TextView,
        val extBadge: TextView,
    )

    private companion object {
        const val TAG = "FolderImportCtrl"
        const val SAVE_INTERVAL = 25
        const val MAX_INDEX_WARMUP_BOOKS = 20
    }
}

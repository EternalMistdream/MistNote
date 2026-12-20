package com.mistdream.mistnote.ui.home

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.mistdream.mistnote.data.ExportHelper
import com.mistdream.mistnote.data.MistNoteRepository
import com.mistdream.mistnote.data.NoteDocument
import com.mistdream.mistnote.data.NoteMeta
import com.mistdream.mistnote.data.NoteSortOrder
import com.mistdream.mistnote.data.NoteSyncUiState
import com.mistdream.mistnote.data.NoteTag
import com.mistdream.mistnote.data.Notebook
import com.mistdream.mistnote.data.SyncStatusKind
import com.mistdream.mistnote.data.WebDavConfig
import com.mistdream.mistnote.data.WebDavGlobalSettings
import com.mistdream.mistnote.data.webdav.PendingImportCandidate
import com.mistdream.mistnote.data.webdav.SimpleConflictChoice
import com.mistdream.mistnote.data.webdav.WebDavSyncManager
import com.mistdream.mistnote.ui.components.CloudMissingActionDialog
import com.mistdream.mistnote.ui.components.DuplicateImportAction
import com.mistdream.mistnote.ui.components.DuplicateImportConflictDialog
import com.mistdream.mistnote.ui.components.FloatingToastEvent
import com.mistdream.mistnote.ui.components.ManualSyncTargetDialog
import com.mistdream.mistnote.ui.components.NotebookSyncSettingsDialog
import com.mistdream.mistnote.ui.components.PhysicsBottomDrawer
import com.mistdream.mistnote.ui.components.SimpleConflictResolutionDialog
import com.mistdream.mistnote.ui.components.SyncHistoryDrawer
import com.mistdream.mistnote.ui.components.SyncStatusBadge
import com.mistdream.mistnote.ui.components.TopFloatingPillToast
import com.mistdream.mistnote.ui.components.WebDavImportBrowserDialog
import com.mistdream.mistnote.ui.editor.NoteTagPickerDrawer
import com.mistdream.mistnote.ui.icons.MistIcons
import com.mistdream.mistnote.ui.theme.MistMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun NotebookShelfScreen(
    notebooks: List<Notebook>,
    notes: List<NoteMeta>,
    globalTags: List<NoteTag>,
    recentTagIds: List<String>,
    selectedNotebookId: String?,
    noteSortOrder: NoteSortOrder,
    webDavConfigs: List<WebDavConfig>,
    webDavSettings: WebDavGlobalSettings,
    hasGlobalBackground: Boolean,
    repository: MistNoteRepository,
    syncManager: WebDavSyncManager,
    onSelectNotebook: (String?) -> Unit,
    onUpdateNoteSortOrder: (NoteSortOrder) -> Unit,
    onCreateNote: (targetNotebookId: String) -> Unit,
    onOpenNote: (NoteMeta) -> Unit,
    onSaveNotebook: (Notebook) -> Unit,
    onReorderNotebooks: (List<String>) -> Unit,
    onDeleteNotebook: (Notebook) -> Unit,
    onUpdateNotebookWebDavConfig: (notebookId: String, configId: String?) -> Unit,
    onOpenConflictMerge: (noteId: String) -> Unit,
    onRequestCropNotebookCover: (sourceUri: Uri, onCroppedReady: (String) -> Unit) -> Unit,
    onTogglePinNote: (NoteMeta) -> Unit,
    onUpdateNoteTags: (noteId: String, orderedTagIds: List<String>) -> Unit,
    onCreateGlobalTag: (name: String, colorArgb: Long) -> NoteTag?,
    onRecordTagUsed: (tagId: String) -> Unit,
    onMoveNote: (NoteMeta, String) -> Unit,
    onDeleteNote: (NoteMeta) -> Unit,
    onCreateImportedNote: (title: String, bodyMarkdown: String, targetNotebookId: String) -> NoteDocument,
    onImportNotebookBundle: (MistNoteRepository.ImportedNotebookBundle) -> Notebook,
    onOverwriteNoteFromImport: (noteId: String, title: String, bodyMarkdown: String) -> NoteDocument?,
    onOpenSettings: () -> Unit,
    onOpenWebDavSettings: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val shelfRowState = rememberLazyListState()
    val syncStatesMap by syncManager.syncStates.collectAsState()
    var lastFlingTapTimeMs by remember { mutableLongStateOf(0L) }
    var isShelfHorizontalGesture by remember { mutableStateOf(false) }

    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchBodyMatchIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedTagFilterId by remember { mutableStateOf<String?>(null) }
    var showFullShelfGrid by remember { mutableStateOf(false) }
    var showShelfMenu by remember { mutableStateOf(false) }
    var showImportMenu by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showWebDavImportDialog by remember { mutableStateOf(false) }
    var showReorderDrawer by remember { mutableStateOf(false) }
    var editingNotebook by remember { mutableStateOf<Notebook?>(null) }
    var deletingNotebookTarget by remember { mutableStateOf<Notebook?>(null) }
    var deletingNoteTarget by remember { mutableStateOf<NoteMeta?>(null) }
    var syncSettingNotebook by remember { mutableStateOf<Notebook?>(null) }
    var manualUploadPromptNote by remember { mutableStateOf<NoteMeta?>(null) }
    var cloudMissingActionNote by remember { mutableStateOf<NoteMeta?>(null) }
    var simpleConflictNote by remember { mutableStateOf<NoteMeta?>(null) }
    var historyDrawerNote by remember { mutableStateOf<NoteMeta?>(null) }
    var pendingDuplicateImport by remember { mutableStateOf<PendingImportCandidate?>(null) }
    var isPullRefreshing by remember { mutableStateOf(false) }
    var creatingNotebook by remember { mutableStateOf(false) }
    var pendingScrollNotebookId by remember { mutableStateOf<String?>(null) }
    var movingNoteTarget by remember { mutableStateOf<NoteMeta?>(null) }
    var sharingNoteTarget by remember { mutableStateOf<NoteMeta?>(null) }
    var pendingLocalExportNote by remember { mutableStateOf<NoteMeta?>(null) }
    var tagEditingNoteId by remember { mutableStateOf<String?>(null) }
    var toastEvent by remember { mutableStateOf<FloatingToastEvent?>(null) }
    var toastSeq by remember { mutableLongStateOf(0L) }

    fun showShelfToast(msg: String) {
        toastEvent = FloatingToastEvent(++toastSeq, msg)
    }

    // Async full-body search when Search Overlay is open
    LaunchedEffect(showSearch, searchQuery, notes) {
        val q = searchQuery.trim()
        if (!showSearch || q.isEmpty()) {
            searchBodyMatchIds = emptySet()
            return@LaunchedEffect
        }
        searchBodyMatchIds = withContext(Dispatchers.IO) {
            notes.mapNotNull { n ->
                if (n.title.contains(q, ignoreCase = true) || n.preview.contains(q, ignoreCase = true)) {
                    n.id
                } else {
                    val body = repository.readNoteMarkdown(n)
                    if (body.contains(q, ignoreCase = true)) n.id else null
                }
            }.toSet()
        }
    }

    val targetNbIdForNew = selectedNotebookId ?: notebooks.firstOrNull()?.id ?: "nb_default"
    val targetNbNameForImport = notebooks.find { it.id == targetNbIdForNew }?.name ?: "默认分册"

    fun handleImportCandidate(
        title: String,
        bodyMarkdown: String,
        targetNotebookId: String,
        sourceLabel: String
    ) {
        val cleanTitle = title.trim().ifBlank { "导入笔记" }
        val duplicate = notes.firstOrNull {
            it.notebookId == targetNotebookId && it.title.trim().equals(cleanTitle, ignoreCase = false)
        }
        if (duplicate != null) {
            pendingDuplicateImport = PendingImportCandidate(
                title = cleanTitle,
                bodyMarkdown = bodyMarkdown,
                targetNotebookId = targetNotebookId,
                existingNote = duplicate,
                sourceLabel = sourceLabel
            )
        } else {
            val doc = onCreateImportedNote(cleanTitle, bodyMarkdown, targetNotebookId)
            onOpenNote(doc.meta)
        }
    }

    val importMdLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                when (val parsed = repository.parseImportFromUri(uri)) {
                    null -> showShelfToast("无法解析所选文件")
                    is MistNoteRepository.ParsedImportResult.SingleNote -> {
                        handleImportCandidate(parsed.title, parsed.bodyMarkdown, targetNbIdForNew, "本地导入")
                    }
                    is MistNoteRepository.ParsedImportResult.NotebookBundle -> {
                        val importedNb = onImportNotebookBundle(parsed.bundle)
                        onSelectNotebook(importedNb.id)
                        showShelfToast("已导入分册「${importedNb.name}」（含封面与 ${parsed.bundle.notes.size} 篇笔记）")
                    }
                }
            }
        }
    }

    val shelfExportMdLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        val note = pendingLocalExportNote
        pendingLocalExportNote = null
        if (uri != null && note != null) {
            scope.launch {
                val md = withContext(Dispatchers.IO) { repository.readNoteMarkdown(note) }
                val ok = ExportHelper.writeMarkdownToUri(context, uri, note.title, md)
                showShelfToast(if (ok) "已导出 .md 文件" else "导出 .md 失败")
            }
        }
    }

    val shelfExportZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        val note = pendingLocalExportNote
        pendingLocalExportNote = null
        if (uri != null && note != null) {
            scope.launch {
                val md = withContext(Dispatchers.IO) { repository.readNoteMarkdown(note) }
                val ok = ExportHelper.writeMarkdownZipToUri(context, uri, note.title, md)
                showShelfToast(if (ok) "已导出笔记压缩包" else "导出压缩包失败")
            }
        }
    }

    val shelfExportHtmlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/html")
    ) { uri ->
        val note = pendingLocalExportNote
        pendingLocalExportNote = null
        if (uri != null && note != null) {
            scope.launch {
                val md = withContext(Dispatchers.IO) { repository.readNoteMarkdown(note) }
                val ok = ExportHelper.writeHtmlToUri(context, uri, note.title, md)
                showShelfToast(if (ok) "已导出 HTML 网页" else "导出 HTML 失败")
            }
        }
    }

    val shelfExportPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val note = pendingLocalExportNote
        pendingLocalExportNote = null
        if (uri != null && note != null) {
            scope.launch {
                showShelfToast("正在生成 PDF…")
                val md = withContext(Dispatchers.IO) { repository.readNoteMarkdown(note) }
                val ok = ExportHelper.writePdfToUri(context, uri, note.title, md)
                showShelfToast(if (ok) "已导出 PDF 文档" else "导出 PDF 失败")
            }
        }
    }

    val sortedNotebooks = remember(notebooks) {
        notebooks.sortedWith(
            compareBy<Notebook> { it.sortOrder }
                .thenByDescending { it.isPinned }
                .thenByDescending { it.updatedAt }
        )
    }

    LaunchedEffect(sortedNotebooks, pendingScrollNotebookId, showFullShelfGrid) {
        val targetId = pendingScrollNotebookId ?: return@LaunchedEffect
        val idx = sortedNotebooks.indexOfFirst { it.id == targetId }
        if (idx >= 0) {
            pendingScrollNotebookId = null
            if (!showFullShelfGrid) {
                shelfRowState.animateScrollToItem(idx)
            }
        }
    }

    val tagMap = remember(globalTags) { globalTags.associateBy { it.id } }

    fun List<NoteMeta>.applySort(order: NoteSortOrder): List<NoteMeta> = when (order) {
        NoteSortOrder.LAST_OPENED_DESC -> sortedWith(
            compareByDescending<NoteMeta> { it.cloudMissingOnLastSync }
                .thenByDescending { it.hasSyncConflict }
                .thenByDescending { it.isPinned }
                .thenByDescending { it.lastOpenedAt }
        )
        NoteSortOrder.UPDATED_DESC -> sortedWith(
            compareByDescending<NoteMeta> { it.cloudMissingOnLastSync }
                .thenByDescending { it.hasSyncConflict }
                .thenByDescending { it.isPinned }
                .thenByDescending { it.updatedAt }
        )
        NoteSortOrder.CREATED_DESC -> sortedWith(
            compareByDescending<NoteMeta> { it.cloudMissingOnLastSync }
                .thenByDescending { it.hasSyncConflict }
                .thenByDescending { it.isPinned }
                .thenByDescending { it.createdAt }
        )
        NoteSortOrder.TITLE_ASC -> sortedWith(
            compareByDescending<NoteMeta> { it.cloudMissingOnLastSync }
                .thenByDescending { it.hasSyncConflict }
                .thenByDescending { it.isPinned }
                .thenBy { it.title.lowercase() }
        )
        NoteSortOrder.WORD_COUNT_DESC -> sortedWith(
            compareByDescending<NoteMeta> { it.cloudMissingOnLastSync }
                .thenByDescending { it.hasSyncConflict }
                .thenByDescending { it.isPinned }
                .thenByDescending { it.wordCount }
        )
    }

    val filteredNotes = remember(notes, selectedNotebookId, selectedTagFilterId, noteSortOrder) {
        notes
            .filter { n ->
                val nbMatch = selectedNotebookId == null || n.notebookId == selectedNotebookId
                val tagMatch = selectedTagFilterId == null || selectedTagFilterId in n.tagIds
                nbMatch && tagMatch
            }
            .applySort(noteSortOrder)
    }

    val searchOverlayResults = remember(notes, searchQuery, searchBodyMatchIds, noteSortOrder) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            emptyList()
        } else {
            notes.filter { n ->
                n.title.contains(q, ignoreCase = true) ||
                    n.preview.contains(q, ignoreCase = true) ||
                    n.id in searchBodyMatchIds
            }.applySort(noteSortOrder)
        }
    }

    fun openConflictResolution(note: NoteMeta) {
        if (webDavSettings.advancedBlockMergeEnabled) {
            onOpenConflictMerge(note.id)
        } else {
            simpleConflictNote = note
        }
    }

    fun triggerManualNoteSync(note: NoteMeta) {
        if (note.cloudMissingOnLastSync) {
            cloudMissingActionNote = note
            return
        }
        if (note.hasSyncConflict) {
            openConflictResolution(note)
            return
        }
        val cfg = WebDavSyncManager.resolveNoteConfig(note, notebooks, webDavConfigs)
        if (cfg == null) {
            manualUploadPromptNote = note
        } else {
            scope.launch {
                val result = syncManager.syncNoteInRepo(note.id, isManual = true)
                showShelfToast(result.message)
            }
        }
    }

    fun triggerManualNotebookSync(nb: Notebook) {
        scope.launch {
            val cfg = WebDavSyncManager.resolveNotebookConfig(nb.id, notebooks, webDavConfigs)
            if (cfg == null) {
                showShelfToast("请先为该分册配置 WebDAV 同步账号")
                syncSettingNotebook = nb
                return@launch
            }
            val nbNotes = notes.filter { it.notebookId == nb.id }
            val hasMissing = nbNotes.any { it.cloudMissingOnLastSync }
            showShelfToast("正在同步分册「${nb.name}」…")
            val summary = syncManager.syncNotebookRepo(
                notebookId = nb.id,
                isManual = true,
                forceRebuildIfMissingDir = hasMissing
            )
            showShelfToast(summary.toUserSummary("分册「${nb.name}」暂无笔记"))
        }
    }

    val activeNotebook = notebooks.find { it.id == selectedNotebookId }

    val scrollScrimProgress by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) {
                1f
            } else {
                (listState.firstVisibleItemScrollOffset / 96f).coerceIn(0f, 1f)
            }
        }
    }
    val restingMaskAlpha = if (hasGlobalBackground) 0.24f else 0f
    val animatedTopMaskAlpha by animateFloatAsState(
        targetValue = restingMaskAlpha + (0.95f - restingMaskAlpha) * scrollScrimProgress,
        animationSpec = MistMotion.snappySpring(),
        label = "shelfTopMaskAlpha"
    )

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = if (hasGlobalBackground) Color.Transparent else MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = "MistNote",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = activeNotebook?.let { "当前分册：${it.name}" } ?: "全部笔记 · ${notebooks.size} 册 / ${notes.size} 篇",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = { showFullShelfGrid = !showFullShelfGrid }) {
                            Icon(MistIcons.Book, contentDescription = "切换书柜网格视图")
                        }
                        IconButton(onClick = {
                            showSearch = true
                        }) {
                            Icon(MistIcons.Search, contentDescription = "搜索笔记")
                        }
                        Box {
                            IconButton(onClick = { showImportMenu = true }) {
                                Icon(MistIcons.ImportFile, contentDescription = "导入笔记")
                            }
                            DropdownMenu(
                                expanded = showImportMenu,
                                onDismissRequest = { showImportMenu = false },
                                shape = RoundedCornerShape(18.dp),
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                DropdownMenuItem(
                                    text = { Text("从本地文件导入 (.md / .zip)") },
                                    leadingIcon = { Icon(MistIcons.ImportFile, null, modifier = Modifier.size(18.dp)) },
                                    onClick = {
                                        showImportMenu = false
                                        importMdLauncher.launch(
                                            arrayOf(
                                                "application/zip",
                                                "application/x-zip-compressed",
                                                "text/markdown",
                                                "text/plain",
                                                "text/*",
                                                "application/octet-stream"
                                            )
                                        )
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("从 WebDAV 下载 / 导入") },
                                    leadingIcon = { Icon(MistIcons.CloudDownload, null, modifier = Modifier.size(18.dp)) },
                                    onClick = {
                                        showImportMenu = false
                                        showWebDavImportDialog = true
                                    }
                                )
                            }
                        }
                        IconButton(onClick = onOpenSettings) {
                            Icon(MistIcons.Settings, contentDescription = "设置中心")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent
                    )
                )
            },
            floatingActionButton = {
                ExtendedFloatingActionButton(
                    onClick = { onCreateNote(targetNbIdForNew) },
                    icon = { Icon(MistIcons.Add, contentDescription = null) },
                    text = { Text("新建笔记") },
                    shape = CircleShape,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            }
        ) { innerPadding ->
            val pullRefreshState = rememberPullToRefreshState()
            PullToRefreshBox(
                isRefreshing = isPullRefreshing,
                onRefresh = {
                    if (!isPullRefreshing) {
                        isPullRefreshing = true
                        scope.launch {
                            val summary = syncManager.syncAllConfiguredNotebooks(isManual = true)
                            isPullRefreshing = false
                            showShelfToast(summary.toUserSummary())
                        }
                    }
                },
                state = pullRefreshState,
                indicator = {
                    PullToRefreshDefaults.Indicator(
                        state = pullRefreshState,
                        isRefreshing = isPullRefreshing,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = innerPadding.calculateTopPadding())
                    )
                },
                modifier = Modifier.fillMaxSize()
            ) {
                LazyColumn(
                    state = listState,
                    userScrollEnabled = !isShelfHorizontalGesture,
                    contentPadding = PaddingValues(
                        top = innerPadding.calculateTopPadding(),
                        bottom = innerPadding.calculateBottomPadding() + 92.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                // Bookshelf Section
                item(key = "bookshelf_carousel") {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 20.dp, end = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (showFullShelfGrid) "全屏分册书柜" else "我的分册书架",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Box {
                                IconButton(onClick = { showShelfMenu = true }) {
                                    Icon(MistIcons.MoreVert, contentDescription = "分册书架选项")
                                }
                                DropdownMenu(
                                    expanded = showShelfMenu,
                                    onDismissRequest = { showShelfMenu = false },
                                    shape = RoundedCornerShape(16.dp),
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("新建分册") },
                                        leadingIcon = { Icon(MistIcons.Add, null, modifier = Modifier.size(18.dp)) },
                                        onClick = {
                                            showShelfMenu = false
                                            creatingNotebook = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (showFullShelfGrid) "切换为横滑书架" else "展开书柜") },
                                        leadingIcon = { Icon(MistIcons.Book, null, modifier = Modifier.size(18.dp)) },
                                        onClick = {
                                            showShelfMenu = false
                                            showFullShelfGrid = !showFullShelfGrid
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("调整分册摆放顺序") },
                                        leadingIcon = { Icon(MistIcons.SwapVert, null, modifier = Modifier.size(18.dp)) },
                                        onClick = {
                                            showShelfMenu = false
                                            showReorderDrawer = true
                                        }
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(6.dp))

                        AnimatedContent(
                            targetState = showFullShelfGrid,
                            transitionSpec = {
                                (expandVertically(MistMotion.smoothSpring()) + fadeIn(tween(220))) togetherWith
                                    (shrinkVertically(MistMotion.gentleNoBounceSpring()) + fadeOut(tween(160))) using
                                    SizeTransform(clip = false) { _, _ -> MistMotion.smoothSpring() }
                            },
                            label = "shelfGridCarouselTransition"
                        ) { isGrid ->
                            if (isGrid) {
                                val rows = sortedNotebooks.chunked(3)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    rows.forEach { rowItems ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            rowItems.forEach { nb ->
                                                val count = notes.count { it.notebookId == nb.id }
                                                var nbMenuExpanded by remember(nb.id) { mutableStateOf(false) }
                                                Box(modifier = Modifier.weight(1f)) {
                                                    BookCoverCard(
                                                        notebook = nb,
                                                        noteCount = count,
                                                        selected = selectedNotebookId == nb.id,
                                                        onClick = {
                                                            onSelectNotebook(nb.id)
                                                            showFullShelfGrid = false
                                                        },
                                                        onLongClick = {
                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            nbMenuExpanded = true
                                                        },
                                                        modifier = Modifier.fillMaxWidth()
                                                    )
                                                    NotebookLongPressMenu(
                                                        expanded = nbMenuExpanded,
                                                        canDelete = notebooks.size > 1,
                                                        onDismiss = { nbMenuExpanded = false },
                                                        onDeleteNotebook = {
                                                            nbMenuExpanded = false
                                                            deletingNotebookTarget = nb
                                                        },
                                                        onEditCoverAndInfo = {
                                                            nbMenuExpanded = false
                                                            editingNotebook = nb
                                                        },
                                                        onSyncSettings = {
                                                            nbMenuExpanded = false
                                                            syncSettingNotebook = nb
                                                        },
                                                        onSyncNow = {
                                                            nbMenuExpanded = false
                                                            triggerManualNotebookSync(nb)
                                                        },
                                                        onExportNotebookZip = {
                                                            nbMenuExpanded = false
                                                            val nbNotes = notes.filter { it.notebookId == nb.id }
                                                                .map { it to repository.readNoteMarkdown(it) }
                                                            ExportHelper.shareNotebookZip(context, nb, nbNotes, globalTags)
                                                        }
                                                    )
                                                }
                                            }
                                            repeat(3 - rowItems.size) {
                                                Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            } else {
                            val baseViewConfig = LocalViewConfiguration.current
                            val shelfViewConfig = remember(baseViewConfig) {
                                object : ViewConfiguration by baseViewConfig {
                                    override val touchSlop: Float
                                        get() = (baseViewConfig.touchSlop * 0.65f).coerceAtLeast(10f)
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    // Horizontal-first gesture fence (runs on Main AFTER child LazyRow and BEFORE parent LazyColumn):
                                    // - Lowers horizontal engagement threshold while keeping clear vertical drags smooth.
                                    // - Locks out parent LazyColumn via both change.consume() and userScrollEnabled so
                                    //   diagonal thumb swipes or initial touch wobbles never steal the bookshelf scroll.
                                    .pointerInput(Unit) {
                                        awaitEachGesture {
                                            try {
                                                val down = awaitFirstDown(
                                                    requireUnconsumed = false,
                                                    pass = PointerEventPass.Main
                                                )
                                                var totalDx = 0f
                                                var totalDy = 0f
                                                var lockedHorizontal = false
                                                var lockedVertical = false
                                                val slop = baseViewConfig.touchSlop
                                                while (true) {
                                                    val event = awaitPointerEvent(PointerEventPass.Main)
                                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                    if (!change.pressed) break
                                                    if (change.isConsumed) {
                                                        lockedHorizontal = true
                                                        isShelfHorizontalGesture = true
                                                        continue
                                                    }
                                                    val delta = change.position - change.previousPosition
                                                    totalDx += delta.x
                                                    totalDy += delta.y
                                                    if (!lockedHorizontal && !lockedVertical) {
                                                        val absX = abs(totalDx)
                                                        val absY = abs(totalDy)
                                                        if (absX > slop * 0.35f && absX >= absY * 0.65f) {
                                                            lockedHorizontal = true
                                                            isShelfHorizontalGesture = true
                                                        } else if (absY > slop * 1.15f && absY > absX * 1.45f) {
                                                            lockedVertical = true
                                                        }
                                                    }
                                                    if (lockedHorizontal) {
                                                        change.consume()
                                                    }
                                                }
                                            } finally {
                                                isShelfHorizontalGesture = false
                                            }
                                        }
                                    }
                            ) {
                                CompositionLocalProvider(LocalViewConfiguration provides shelfViewConfig) {
                                    LazyRow(
                                        state = shelfRowState,
                                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        items(sortedNotebooks, key = { it.id }) { nb ->
                                            val count = notes.count { it.notebookId == nb.id }
                                            val isSelected = selectedNotebookId == nb.id
                                            var nbMenuExpanded by remember(nb.id) { mutableStateOf(false) }
                                            val latestToggleSelect by rememberUpdatedState {
                                                onSelectNotebook(if (isSelected) null else nb.id)
                                            }
                                            Box(
                                                modifier = Modifier.animateItem(
                                                    fadeInSpec = MistMotion.smoothSpring(),
                                                    placementSpec = MistMotion.smoothSpring()
                                                )
                                            ) {
                                                BookCoverCard(
                                                    notebook = nb,
                                                    noteCount = count,
                                                    selected = isSelected,
                                                    onClick = {
                                                        val now = android.os.SystemClock.uptimeMillis()
                                                        if (now - lastFlingTapTimeMs > 260L) {
                                                            latestToggleSelect()
                                                        }
                                                    },
                                                    onLongClick = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        nbMenuExpanded = true
                                                    },
                                                    modifier = Modifier
                                                        .width(126.dp)
                                                        .shelfFlingTapInterceptor(
                                                            shelfRowState = shelfRowState,
                                                            itemKey = nb.id,
                                                            onFlingTap = {
                                                                lastFlingTapTimeMs = android.os.SystemClock.uptimeMillis()
                                                                scope.launch {
                                                                    shelfRowState.stopScroll(MutatePriority.PreventUserInput)
                                                                }
                                                                latestToggleSelect()
                                                            }
                                                        )
                                                )
                                                NotebookLongPressMenu(
                                                    expanded = nbMenuExpanded,
                                                    canDelete = notebooks.size > 1,
                                                    onDismiss = { nbMenuExpanded = false },
                                                    onDeleteNotebook = {
                                                        nbMenuExpanded = false
                                                        deletingNotebookTarget = nb
                                                    },
                                                    onEditCoverAndInfo = {
                                                        nbMenuExpanded = false
                                                        editingNotebook = nb
                                                    },
                                                    onSyncSettings = {
                                                        nbMenuExpanded = false
                                                        syncSettingNotebook = nb
                                                    },
                                                    onSyncNow = {
                                                        nbMenuExpanded = false
                                                        triggerManualNotebookSync(nb)
                                                    },
                                                    onExportNotebookZip = {
                                                        nbMenuExpanded = false
                                                        val nbNotes = notes.filter { it.notebookId == nb.id }
                                                            .map { it to repository.readNoteMarkdown(it) }
                                                        ExportHelper.shareNotebookZip(context, nb, nbNotes, globalTags)
                                                    }
                                                )
                                            }
                                        }

                                        item(key = "add_notebook_card") {
                                            val latestCreateNb by rememberUpdatedState { creatingNotebook = true }
                                            Surface(
                                                onClick = {
                                                    val now = android.os.SystemClock.uptimeMillis()
                                                    if (now - lastFlingTapTimeMs > 260L) {
                                                        latestCreateNb()
                                                    }
                                                },
                                                shape = RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 18.dp, bottomEnd = 18.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.90f),
                                                border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.outlineVariant),
                                                modifier = Modifier
                                                    .width(114.dp)
                                                    .aspectRatio(0.74f)
                                                    .shelfFlingTapInterceptor(
                                                        shelfRowState = shelfRowState,
                                                        itemKey = "add_notebook_card",
                                                        onFlingTap = {
                                                            lastFlingTapTimeMs = android.os.SystemClock.uptimeMillis()
                                                            scope.launch {
                                                                shelfRowState.stopScroll(MutatePriority.PreventUserInput)
                                                            }
                                                            latestCreateNb()
                                                        }
                                                    )
                                            ) {
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.Center,
                                                    modifier = Modifier.padding(12.dp)
                                                ) {
                                                    Icon(
                                                        MistIcons.Add,
                                                        contentDescription = "新建分册",
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(26.dp)
                                                    )
                                                    Spacer(Modifier.height(8.dp))
                                                    Text(
                                                        text = "新建分册",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        }
                    }
                }

                // Notebook & Global Tag Filter Strip + Custom Note Sort Control
                item(key = "notebook_and_tag_filter_banner") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = selectedNotebookId == null && selectedTagFilterId == null,
                                onClick = {
                                    onSelectNotebook(null)
                                    selectedTagFilterId = null
                                },
                                label = { Text("全部 (${notes.size})") }
                            )
                            globalTags.forEach { tag ->
                                val isSel = selectedTagFilterId == tag.id
                                FilterChip(
                                    selected = isSel,
                                    onClick = { selectedTagFilterId = if (isSel) null else tag.id },
                                    leadingIcon = {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(Color(tag.colorArgb))
                                        )
                                    },
                                    label = { Text(tag.name) }
                                )
                            }
                        }

                        // Note list sub-header with Sort Rule Selector
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "笔记列表 (${filteredNotes.size})",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            Box {
                                Surface(
                                    onClick = { showSortMenu = true },
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            MistIcons.Sort,
                                            contentDescription = "排序规则",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "${noteSortOrder.label} ▾",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                                DropdownMenu(
                                    expanded = showSortMenu,
                                    onDismissRequest = { showSortMenu = false },
                                    shape = RoundedCornerShape(18.dp),
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                ) {
                                    NoteSortOrder.entries.forEach { order ->
                                        val selected = order == noteSortOrder
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = order.label,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                                )
                                            },
                                            trailingIcon = if (selected) {
                                                {
                                                    Icon(
                                                        MistIcons.Check,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            } else null,
                                            onClick = {
                                                showSortMenu = false
                                                onUpdateNoteSortOrder(order)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Empty State
                if (filteredNotes.isEmpty()) {
                    item(key = "empty_notes_hint") {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.90f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 16.dp)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(vertical = 36.dp, horizontal = 20.dp)
                            ) {
                                Text(
                                    text = if (searchQuery.isNotBlank() || selectedTagFilterId != null) "未找到匹配的笔记" else "此分册还没有笔记",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "点击右下角「新建笔记」开启沉浸创作",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Note Cards List
                items(
                    items = filteredNotes,
                    key = { it.id }
                ) { note ->
                    val nbName = notebooks.find { it.id == note.notebookId }?.name ?: "默认分册"
                    val orderedNoteTags = note.tagIds.mapNotNull { tagMap[it] }
                    val noteSyncUi = remember(note, notebooks, webDavConfigs, syncStatesMap) {
                        syncManager.getDisplayStatusForNote(note, notebooks, webDavConfigs)
                    }
                    NoteListCard(
                        note = note,
                        notebookName = nbName,
                        orderedTags = orderedNoteTags,
                        noteSortOrder = noteSortOrder,
                        syncUiState = noteSyncUi,
                        onClick = { onOpenNote(note) },
                        onManageTags = { tagEditingNoteId = note.id },
                        onTogglePin = { onTogglePinNote(note) },
                        onMove = { movingNoteTarget = note },
                        onShowSyncHistory = { historyDrawerNote = note },
                        onSyncNow = { triggerManualNoteSync(note) },
                        onClickSyncStatus = {
                            when {
                                note.cloudMissingOnLastSync -> cloudMissingActionNote = note
                                note.hasSyncConflict -> openConflictResolution(note)
                                else -> {
                                    val msg = noteSyncUi.message
                                    if (!msg.isNullOrBlank()) showShelfToast(msg)
                                }
                            }
                        },
                        onShare = {
                            sharingNoteTarget = note
                        },
                        onDelete = { deletingNoteTarget = note },
                        modifier = Modifier
                            .padding(horizontal = 20.dp)
                            .animateItem(
                                fadeInSpec = MistMotion.smoothSpring(),
                                placementSpec = MistMotion.smoothSpring()
                            )
                    )
                }
            }

                // Feathered MD-tinted top mask behind TopAppBar for crisp control visibility on scroll
                if (animatedTopMaskAlpha > 0.01f) {
                    val maskColor = lerp(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surfaceContainer,
                        0.75f
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(innerPadding.calculateTopPadding() + 26.dp)
                            .background(
                                Brush.verticalGradient(
                                    0.00f to maskColor.copy(alpha = animatedTopMaskAlpha),
                                    0.70f to maskColor.copy(alpha = animatedTopMaskAlpha * 0.94f),
                                    0.88f to maskColor.copy(alpha = animatedTopMaskAlpha * 0.45f),
                                    1.00f to Color.Transparent
                                )
                            )
                    )
                }
            }
        }

        // Create Notebook Physics Drawer
        NotebookCustomizerSheet(
            visible = creatingNotebook,
            initialNotebook = null,
            canDelete = false,
            onRequestCropCoverImage = onRequestCropNotebookCover,
            onDismiss = { creatingNotebook = false },
            onSave = { created ->
                creatingNotebook = false
                pendingScrollNotebookId = created.id
                onSaveNotebook(created)
                onSelectNotebook(created.id)
            }
        )

        // Edit Notebook Physics Drawer
        NotebookCustomizerSheet(
            visible = editingNotebook != null,
            initialNotebook = editingNotebook,
            canDelete = notebooks.size > 1,
            onRequestCropCoverImage = onRequestCropNotebookCover,
            onDismiss = { editingNotebook = null },
            onSave = { updated ->
                editingNotebook = null
                onSaveNotebook(updated)
            },
            onDelete = {
                val target = editingNotebook
                editingNotebook = null
                if (target != null) deletingNotebookTarget = target
            }
        )

        // Reorder Notebooks Physics Drawer
        NotebookReorderDrawer(
            visible = showReorderDrawer,
            notebooks = sortedNotebooks,
            notes = notes,
            onReorder = onReorderNotebooks,
            onDismiss = { showReorderDrawer = false }
        )

        // Note Tag Add/Remove/Reorder Drawer (Long-press note card in shelf)
        val tagTargetNote = notes.find { it.id == tagEditingNoteId }
        NoteTagPickerDrawer(
            visible = tagTargetNote != null,
            noteTitle = tagTargetNote?.title?.ifBlank { "未命名笔记" },
            boundTagIds = tagTargetNote?.tagIds.orEmpty(),
            globalTags = globalTags,
            recentTagIds = recentTagIds,
            onToggleBindTag = { tagId ->
                val target = tagTargetNote ?: return@NoteTagPickerDrawer
                val current = target.tagIds
                val next = if (tagId in current) {
                    current.filterNot { it == tagId }
                } else {
                    onRecordTagUsed(tagId)
                    current + tagId
                }
                onUpdateNoteTags(target.id, next)
            },
            onCreateAndBindTag = { name, colorArgb ->
                val target = tagTargetNote ?: return@NoteTagPickerDrawer
                val created = onCreateGlobalTag(name, colorArgb)
                if (created != null) {
                    if (created.id !in target.tagIds) {
                        onUpdateNoteTags(target.id, target.tagIds + created.id)
                    } else {
                        onRecordTagUsed(created.id)
                    }
                }
            },
            onMoveTagLeft = { tid ->
                val target = tagTargetNote ?: return@NoteTagPickerDrawer
                val list = target.tagIds.toMutableList()
                val idx = list.indexOf(tid)
                if (idx > 0) {
                    val item = list.removeAt(idx)
                    list.add(idx - 1, item)
                    onUpdateNoteTags(target.id, list)
                }
            },
            onMoveTagRight = { tid ->
                val target = tagTargetNote ?: return@NoteTagPickerDrawer
                val list = target.tagIds.toMutableList()
                val idx = list.indexOf(tid)
                if (idx >= 0 && idx < list.lastIndex) {
                    val item = list.removeAt(idx)
                    list.add(idx + 1, item)
                    onUpdateNoteTags(target.id, list)
                }
            },
            onDismiss = { tagEditingNoteId = null }
        )
        // Floating Search Overlay with Dark Scrim
        ShelfSearchOverlay(
            visible = showSearch,
            query = searchQuery,
            results = searchOverlayResults,
            notebooks = notebooks,
            onQueryChange = { searchQuery = it },
            onSelectNote = { note ->
                showSearch = false
                searchQuery = ""
                onOpenNote(note)
            },
            onDismiss = {
                showSearch = false
                searchQuery = ""
            }
        )

        // Sync History Drawer (Most recent 10 snapshots)
        SyncHistoryDrawer(
            note = historyDrawerNote,
            syncManager = syncManager,
            onRestored = { restoredDoc ->
                showShelfToast("已恢复到所选历史快照")
                onOpenNote(restoredDoc.meta)
            },
            onDismiss = { historyDrawerNote = null }
        )

        // Shelf MD3 Floating Pill Toast
        TopFloatingPillToast(
            event = toastEvent,
            onExpired = { toastEvent = null },
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }

    // Notebook WebDAV Sync Settings Dialog
    syncSettingNotebook?.let { targetNb ->
        val liveNb = notebooks.find { it.id == targetNb.id } ?: targetNb
        val isLegacyNested = remember(liveNb.id, liveNb.webDavConfigId, notes) {
            syncManager.isNotebookUsingLegacyNestedLayout(liveNb.id)
        }
        NotebookSyncSettingsDialog(
            notebook = liveNb,
            configs = webDavConfigs,
            isLegacyNestedLayout = isLegacyNested,
            onMigrateToFlatLayout = {
                scope.launch {
                    showShelfToast("正在升级「${liveNb.name}」为平铺目录…")
                    val res = syncManager.migrateNotebookToFlatLayout(liveNb.id)
                    showShelfToast(res.message)
                }
            },
            onSelectConfig = { cfgId ->
                onUpdateNotebookWebDavConfig(liveNb.id, cfgId)
                showShelfToast(if (cfgId == null) "已关闭分册同步" else "已更新分册同步设置")
            },
            onOpenWebDavSettings = onOpenWebDavSettings,
            onDismiss = { syncSettingNotebook = null }
        )
    }

    // Manual Sync Target Picker Dialog (for notes in an unbound notebook)
    manualUploadPromptNote?.let { targetNote ->
        val nbName = notebooks.find { it.id == targetNote.notebookId }?.name ?: "默认分册"
        ManualSyncTargetDialog(
            noteTitle = targetNote.title,
            notebookName = nbName,
            configs = webDavConfigs,
            onConfirmUpload = { cfgId, bindNotebook ->
                scope.launch {
                    showShelfToast("正在上传「${targetNote.title.ifBlank { "未命名笔记" }}」…")
                    val res = syncManager.uploadOneOffManual(
                        noteId = targetNote.id,
                        configId = cfgId,
                        bindNotebook = bindNotebook
                    )
                    showShelfToast(res.message)
                }
            },
            onOpenWebDavSettings = onOpenWebDavSettings,
            onDismiss = { manualUploadPromptNote = null }
        )
    }

    // S8: Cloud Missing Action Dialog (Re-upload restore / Confirm delete local)
    cloudMissingActionNote?.let { missingNote ->
        CloudMissingActionDialog(
            note = missingNote,
            onReuploadRestore = {
                scope.launch {
                    showShelfToast("正在重新上传恢复「${missingNote.title}」…")
                    val res = syncManager.restoreMissingNoteToCloud(missingNote.id)
                    showShelfToast(res.message)
                }
            },
            onConfirmDeleteLocal = {
                onDeleteNote(missingNote)
                showShelfToast("已删除本地笔记「${missingNote.title}」")
            },
            onDismiss = { cloudMissingActionNote = null }
        )
    }

    // S6: Simple 3-choice Conflict Resolution Dialog
    simpleConflictNote?.let { conflictNote ->
        SimpleConflictResolutionDialog(
            note = conflictNote,
            onResolve = { choice ->
                scope.launch {
                    showShelfToast("正在处理冲突并同步…")
                    val res = syncManager.resolveConflictSimple(conflictNote.id, choice)
                    showShelfToast(res.message)
                }
            },
            onDismiss = { simpleConflictNote = null }
        )
    }

    // S12: Duplicate Title Import 3-choice Dialog
    pendingDuplicateImport?.let { candidate ->
        val nbName = notebooks.find { it.id == candidate.targetNotebookId }?.name ?: "默认分册"
        DuplicateImportConflictDialog(
            incomingTitle = candidate.title,
            notebookName = nbName,
            onAction = { action ->
                when (action) {
                    DuplicateImportAction.IMPORT_AS_NEW -> {
                        val doc = onCreateImportedNote(candidate.title, candidate.bodyMarkdown, candidate.targetNotebookId)
                        showShelfToast("已作为独立新笔记导入")
                        onOpenNote(doc.meta)
                    }
                    DuplicateImportAction.VCS_MERGE_WITH_EXISTING -> {
                        val ok = syncManager.prepareDuplicateImportMerge(
                            existingNoteId = candidate.existingNote.id,
                            incomingTitle = candidate.title,
                            incomingBodyMarkdown = candidate.bodyMarkdown
                        )
                        if (ok) {
                            if (webDavSettings.advancedBlockMergeEnabled) {
                                onOpenConflictMerge(candidate.existingNote.id)
                            } else {
                                simpleConflictNote = candidate.existingNote.copy(hasSyncConflict = true)
                            }
                        }
                    }
                    DuplicateImportAction.BACKUP_AND_OVERWRITE -> {
                        syncManager.backupSnapshotBeforeImportOverwrite(candidate.existingNote.id)
                        val overwritten = onOverwriteNoteFromImport(
                            candidate.existingNote.id,
                            candidate.title,
                            candidate.bodyMarkdown
                        )
                        if (overwritten != null) {
                            showShelfToast("已备份原版至历史快照并覆盖")
                            onOpenNote(overwritten.meta)
                        }
                    }
                }
            },
            onDismiss = { pendingDuplicateImport = null }
        )
    }

    // WebDAV Remote Browser & Download/Import Dialog
    if (showWebDavImportDialog) {
        WebDavImportBrowserDialog(
            configs = webDavConfigs,
            targetNotebookName = targetNbNameForImport,
            syncManager = syncManager,
            onDownloadedCandidate = { title, body ->
                handleImportCandidate(title, body, targetNbIdForNew, "WebDAV 导入")
            },
            onImportedNotebook = { importedNb ->
                onSelectNotebook(importedNb.id)
                showShelfToast("已导入分册「${importedNb.name}」")
            },
            onOpenWebDavSettings = onOpenWebDavSettings,
            onDismiss = { showWebDavImportDialog = false }
        )
    }

    // Confirm Delete Notebook Dialog
    deletingNotebookTarget?.let { targetNb ->
        val childCount = notes.count { it.notebookId == targetNb.id }
        AlertDialog(
            onDismissRequest = { deletingNotebookTarget = null },
            title = { Text("删除分册「${targetNb.name}」？") },
            text = {
                Text(
                    if (childCount > 0) {
                        "该分册下包含 $childCount 篇笔记，删除分册后这些笔记会自动迁移至其他分册（笔记内容不会丢失）。确定要删除此分册吗？"
                    } else {
                        "确定要删除此分册吗？此操作无法撤销。"
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val nb = targetNb
                    deletingNotebookTarget = null
                    onDeleteNotebook(nb)
                    showShelfToast("已删除分册「${nb.name}」")
                }) {
                    Text("确认删除", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingNotebookTarget = null }) { Text("取消") }
            }
        )
    }

    // Confirm Delete Note Dialog
    deletingNoteTarget?.let { targetNote ->
        val isSyncedNote = WebDavSyncManager.resolveNoteConfig(targetNote, notebooks, webDavConfigs) != null
        AlertDialog(
            onDismissRequest = { deletingNoteTarget = null },
            title = { Text("删除笔记「${targetNote.title.ifBlank { "未命名笔记" }}」？") },
            text = {
                Text(
                    if (isSyncedNote) {
                        "删除后，云端对应的文件也会一并删除，此操作无法恢复。若只想删除本地文件，请先关闭该分册的同步设置。"
                    } else {
                        "删除后此操作无法恢复，确定要删除这篇笔记吗？"
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val note = targetNote
                    deletingNoteTarget = null
                    onDeleteNote(note)
                    showShelfToast("已删除笔记")
                }) {
                    Text("确认删除", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingNoteTarget = null }) { Text("取消") }
            }
        )
    }

    // Share / Export Format Picker Drawer (Markdown / HTML / PDF)
    PhysicsBottomDrawer(
        visible = sharingNoteTarget != null,
        onDismissRequest = { sharingNoteTarget = null }
    ) { requestClose ->
        val target = sharingNoteTarget
        if (target != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(MistIcons.Share, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("分享 / 导出笔记", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }

                // Markdown (.md / .zip)
                Surface(
                    onClick = {
                        requestClose()
                        scope.launch {
                            val md = withContext(Dispatchers.IO) { repository.readNoteMarkdown(target) }
                            val res = ExportHelper.shareNoteAsync(context, target.title, md)
                            if (res.isFailure) showShelfToast("分享 Markdown 失败：${res.exceptionOrNull()?.localizedMessage ?: "未知错误"}")
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Markdown（.md / .zip）", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                            Text("含本地图片时自动打包为压缩包", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = {
                            requestClose()
                            scope.launch {
                                val md = withContext(Dispatchers.IO) { repository.readNoteMarkdown(target) }
                                val bundle = withContext(Dispatchers.IO) { ExportHelper.prepareBundleExport(target.title, md) }
                                pendingLocalExportNote = target
                                if (bundle.resources.isNotEmpty()) {
                                    shelfExportZipLauncher.launch("${bundle.safeTitle}.zip")
                                } else {
                                    shelfExportMdLauncher.launch("${bundle.safeTitle}.md")
                                }
                            }
                        }) {
                            Text("另存")
                        }
                    }
                }

                // HTML (.html)
                Surface(
                    onClick = {
                        requestClose()
                        scope.launch {
                            val md = withContext(Dispatchers.IO) { repository.readNoteMarkdown(target) }
                            val res = ExportHelper.shareHtmlNote(context, target.title, md)
                            if (res.isFailure) showShelfToast("分享 HTML 失败：${res.exceptionOrNull()?.localizedMessage ?: "未知错误"}")
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("HTML 网页（.html）", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                            Text("生成排版精美且内嵌图片的单文件网页", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = {
                            requestClose()
                            val safeName = ExportHelper.sanitizeFileName(target.title)
                            pendingLocalExportNote = target
                            shelfExportHtmlLauncher.launch("$safeName.html")
                        }) {
                            Text("另存")
                        }
                    }
                }

                // PDF (.pdf direct generation & share / local save)
                Surface(
                    onClick = {
                        requestClose()
                        scope.launch {
                            showShelfToast("正在生成 PDF…")
                            val md = withContext(Dispatchers.IO) { repository.readNoteMarkdown(target) }
                            val res = ExportHelper.sharePdfNote(context, target.title, md)
                            if (res.isFailure) showShelfToast("导出 PDF 失败：${res.exceptionOrNull()?.localizedMessage ?: "未知错误"}")
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("PDF 文档（.pdf）", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                            Text("直接生成 A4 排版 PDF 文件并分享", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = {
                            requestClose()
                            val safeName = ExportHelper.sanitizeFileName(target.title)
                            pendingLocalExportNote = target
                            shelfExportPdfLauncher.launch("$safeName.pdf")
                        }) {
                            Text("另存")
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
            }
        }
    }

    // Move Note Dialog
    movingNoteTarget?.let { targetNote ->
        AlertDialog(
            onDismissRequest = { movingNoteTarget = null },
            title = { Text("移动笔记至分册") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    notebooks.forEach { nb ->
                        val isCurrent = nb.id == targetNote.notebookId
                        Surface(
                            onClick = {
                                movingNoteTarget = null
                                if (!isCurrent) onMoveNote(targetNote, nb.id)
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(MistIcons.Book, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(nb.name, fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { movingNoteTarget = null }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun NotebookLongPressMenu(
    expanded: Boolean,
    canDelete: Boolean,
    onDismiss: () -> Unit,
    onDeleteNotebook: () -> Unit,
    onEditCoverAndInfo: () -> Unit,
    onSyncSettings: () -> Unit,
    onSyncNow: () -> Unit,
    onExportNotebookZip: () -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 8.dp
    ) {
        DropdownMenuItem(
            enabled = canDelete,
            text = {
                Text(
                    text = if (canDelete) "删除分册" else "删除分册（至少保留一册）",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (canDelete) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.error.copy(alpha = 0.4f),
                    modifier = Modifier.padding(vertical = 4.dp, horizontal = 4.dp)
                )
            },
            leadingIcon = {
                Icon(
                    MistIcons.Delete,
                    contentDescription = null,
                    tint = if (canDelete) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.error.copy(alpha = 0.4f),
                    modifier = Modifier.size(19.dp)
                )
            },
            onClick = onDeleteNotebook
        )
        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
        DropdownMenuItem(
            text = {
                Text(
                    text = "修改名称与封面",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(vertical = 4.dp, horizontal = 4.dp)
                )
            },
            leadingIcon = { Icon(MistIcons.Edit, null, modifier = Modifier.size(19.dp)) },
            onClick = onEditCoverAndInfo
        )
        DropdownMenuItem(
            text = {
                Text(
                    text = "同步设置",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(vertical = 4.dp, horizontal = 4.dp)
                )
            },
            leadingIcon = { Icon(MistIcons.Cloud, null, modifier = Modifier.size(19.dp)) },
            onClick = onSyncSettings
        )
        DropdownMenuItem(
            text = {
                Text(
                    text = "立即同步此分册",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(vertical = 4.dp, horizontal = 4.dp)
                )
            },
            leadingIcon = { Icon(MistIcons.CloudUpload, null, modifier = Modifier.size(19.dp)) },
            onClick = onSyncNow
        )
        DropdownMenuItem(
            text = {
                Text(
                    text = "导出分册 (.zip)",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(vertical = 4.dp, horizontal = 4.dp)
                )
            },
            leadingIcon = { Icon(MistIcons.Share, null, modifier = Modifier.size(19.dp)) },
            onClick = onExportNotebookZip
        )
    }
}

@Composable
private fun ShelfSearchOverlay(
    visible: Boolean,
    query: String,
    results: List<NoteMeta>,
    notebooks: List<Notebook>,
    onQueryChange: (String) -> Unit,
    onSelectNote: (NoteMeta) -> Unit,
    onDismiss: () -> Unit
) {
    if (visible) {
        BackHandler { onDismiss() }
    }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(visible) {
        if (visible) {
            try {
                focusRequester.requestFocus()
            } catch (_: Exception) {
            }
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(150)),
        modifier = Modifier
            .fillMaxSize()
            .zIndex(55f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.48f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        ) {
            AnimatedVisibility(
                visible = visible,
                enter = slideInVertically(initialOffsetY = { -it / 2 }, animationSpec = MistMotion.smoothSpring()) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { -it / 2 }, animationSpec = MistMotion.gentleNoBounceSpring()) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shadowElevation = 12.dp,
                    tonalElevation = 4.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = onQueryChange,
                            placeholder = { Text("搜索笔记标题或正文内容…") },
                            leadingIcon = { Icon(MistIcons.Search, null, modifier = Modifier.size(19.dp)) },
                            trailingIcon = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (query.isNotEmpty()) {
                                        IconButton(onClick = { onQueryChange("") }) {
                                            Icon(MistIcons.Close, contentDescription = "清空", modifier = Modifier.size(17.dp))
                                        }
                                    } else {
                                        TextButton(onClick = onDismiss) { Text("取消") }
                                    }
                                }
                            },
                            singleLine = true,
                            shape = CircleShape,
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                        )

                        if (query.isNotBlank()) {
                            Spacer(Modifier.height(10.dp))
                            if (results.isEmpty()) {
                                Text(
                                    text = "未找到包含「$query」的笔记",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 14.dp)
                                )
                            } else {
                                Text(
                                    text = "找到 ${results.size} 篇匹配笔记",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                                )
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 360.dp)
                                        .verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    results.forEach { n ->
                                        val nbName = notebooks.find { it.id == n.notebookId }?.name ?: "默认分册"
                                        Surface(
                                            onClick = { onSelectNote(n) },
                                            shape = RoundedCornerShape(14.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainer,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text(
                                                        text = n.title.ifBlank { "未命名笔记" },
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Spacer(Modifier.width(8.dp))
                                                    Text(
                                                        text = nbName,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                                if (n.preview.isNotBlank()) {
                                                    Spacer(Modifier.height(3.dp))
                                                    Text(
                                                        text = n.preview,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NoteListCard(
    note: NoteMeta,
    notebookName: String,
    orderedTags: List<NoteTag>,
    noteSortOrder: NoteSortOrder,
    syncUiState: NoteSyncUiState,
    onClick: () -> Unit,
    onManageTags: () -> Unit,
    onTogglePin: () -> Unit,
    onMove: () -> Unit,
    onShowSyncHistory: () -> Unit,
    onSyncNow: () -> Unit,
    onClickSyncStatus: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    var topRightMenuExpanded by remember { mutableStateOf(false) }
    var longPressMenuExpanded by remember { mutableStateOf(false) }
    var longPressMenuOffset by remember { mutableStateOf(DpOffset.Zero) }
    var cardHeightPx by remember { mutableIntStateOf(0) }

    val displayTimestamp = remember(note.updatedAt, note.lastOpenedAt, note.createdAt, noteSortOrder) {
        when (noteSortOrder) {
            NoteSortOrder.LAST_OPENED_DESC -> note.lastOpenedAt
            NoteSortOrder.CREATED_DESC -> note.createdAt
            else -> note.updatedAt
        }
    }
    val dateStr = remember(displayTimestamp) {
        SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()).format(Date(displayTimestamp))
    }

    @Composable
    fun NoteCardDropdownItems(onClose: () -> Unit) {
        DropdownMenuItem(
            text = { Text("管理笔记标签") },
            onClick = { onClose(); onManageTags() }
        )
        DropdownMenuItem(
            text = { Text(if (note.isPinned) "取消置顶" else "置顶笔记") },
            onClick = { onClose(); onTogglePin() }
        )
        DropdownMenuItem(
            text = { Text("移动到其他分册") },
            onClick = { onClose(); onMove() }
        )
        DropdownMenuItem(
            text = { Text("同步历史快照") },
            onClick = { onClose(); onShowSyncHistory() }
        )
        DropdownMenuItem(
            text = { Text("立即同步") },
            onClick = { onClose(); onSyncNow() }
        )
        DropdownMenuItem(
            text = { Text("分享笔记") },
            onClick = { onClose(); onShare() }
        )
        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
        DropdownMenuItem(
            text = { Text("删除笔记", color = MaterialTheme.colorScheme.error) },
            onClick = { onClose(); onDelete() }
        )
    }

    Box(modifier = modifier.fillMaxWidth()) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.90f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f)),
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(note.id) {
                    detectTapGestures(
                        onTap = { onClick() },
                        onLongPress = { offset ->
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            cardHeightPx = size.height
                            with(density) {
                                // DropdownMenu defaults to anchor bottom-left; subtract card height so y aligns with finger!
                                val xDp = offset.x.toDp().coerceAtLeast(8.dp)
                                val yDp = (offset.y - size.height).toDp()
                                longPressMenuOffset = DpOffset(x = xDp, y = yDp)
                            }
                            longPressMenuExpanded = true
                        }
                    )
                }
        ) {
            Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (note.cloudMissingOnLastSync) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .clickable(onClick = onClickSyncStatus)
                        ) {
                            Text(
                                text = "未同步",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onError,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    } else if (note.hasSyncConflict) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFFE65100),
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .clickable(onClick = onClickSyncStatus)
                        ) {
                            Text(
                                text = "存在冲突",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (note.isPinned) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.padding(end = 6.dp)
                        ) {
                            Text(
                                text = "置顶",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = note.title.ifBlank { "未命名笔记" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Box {
                        IconButton(onClick = { topRightMenuExpanded = true }, modifier = Modifier.size(28.dp)) {
                            Icon(MistIcons.MoreVert, contentDescription = "笔记操作", modifier = Modifier.size(18.dp))
                        }
                        DropdownMenu(
                            expanded = topRightMenuExpanded,
                            onDismissRequest = { topRightMenuExpanded = false },
                            shape = RoundedCornerShape(18.dp),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            NoteCardDropdownItems(onClose = { topRightMenuExpanded = false })
                        }
                    }
                }

                if (note.preview.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = note.preview,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (orderedTags.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        orderedTags.forEach { tag ->
                            val c = Color(tag.colorArgb)
                            Surface(
                                shape = CircleShape,
                                color = c.copy(alpha = 0.14f),
                                border = BorderStroke(0.8.dp, c.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = "#${tag.name}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f)
                    ) {
                        Text(
                            text = notebookName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }

                    if (note.hasMath) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
                        ) {
                            Text(
                                text = "∑ 公式",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Serif,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Text(
                        text = "${note.wordCount} 字",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(Modifier.weight(1f))

                    if (syncUiState.status != SyncStatusKind.NONE) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(onClick = onClickSyncStatus)
                                .padding(2.dp)
                        ) {
                            SyncStatusBadge(syncState = syncUiState)
                        }
                    }

                    Text(
                        text = dateStr,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                    )
                }
            }
        }

        // Long-press context menu positioned at the user's touch coordinates
        DropdownMenu(
            expanded = longPressMenuExpanded,
            onDismissRequest = { longPressMenuExpanded = false },
            offset = longPressMenuOffset,
            shape = RoundedCornerShape(18.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            NoteCardDropdownItems(onClose = { longPressMenuExpanded = false })
        }
    }
}

private fun Modifier.shelfFlingTapInterceptor(
    shelfRowState: LazyListState,
    itemKey: Any,
    onFlingTap: () -> Unit
): Modifier = pointerInput(shelfRowState, itemKey) {
    awaitEachGesture {
        val down = awaitFirstDown(
            requireUnconsumed = false,
            pass = PointerEventPass.Initial
        )
        if (!shelfRowState.isScrollInProgress) return@awaitEachGesture
        val downPos = down.position
        val downTime = down.uptimeMillis
        val slop = viewConfiguration.touchSlop
        var maxDist = 0f
        while (true) {
            val ev = awaitPointerEvent(PointerEventPass.Initial)
            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
            val d = (ch.position - downPos).getDistance()
            if (d > maxDist) maxDist = d
            if (maxDist >= slop) break
            if (!ch.pressed) {
                if (ch.uptimeMillis - downTime <= 260L) {
                    ch.consume()
                    onFlingTap()
                }
                break
            }
        }
    }
}

@Composable
private fun NotebookReorderDrawer(
    visible: Boolean,
    notebooks: List<Notebook>,
    notes: List<NoteMeta>,
    onReorder: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var itemHeightPx by remember { mutableIntStateOf(140) }

    PhysicsBottomDrawer(
        visible = visible,
        onDismissRequest = onDismiss,
        dragDistanceThreshold = 156.dp,
        velocityThresholdDpPerSec = 1650.dp
    ) { requestAnimatedClose ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("调整分册摆放顺序", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        text = "长按卡片上下拖拽，或点击右侧箭头调整书架顺序",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = requestAnimatedClose) { Text("完成") }
            }

            Spacer(Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                notebooks.forEachIndexed { idx, nb ->
                    val isDragging = draggingId == nb.id
                    val noteCount = notes.count { it.notebookId == nb.id }
                    val accent = Color(nb.themeColor)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isDragging) {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        },
                        border = BorderStroke(
                            width = if (isDragging) 1.5.dp else 1.dp,
                            color = if (isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)
                        ),
                        shadowElevation = if (isDragging) 8.dp else 0.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(if (isDragging) 10f else 0f)
                            .offset { IntOffset(0, if (isDragging) dragOffsetY.roundToInt() else 0) }
                            .pointerInput(notebooks, nb.id) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        draggingId = nb.id
                                        dragOffsetY = 0f
                                        if (size.height > 40) itemHeightPx = size.height
                                    },
                                    onDragEnd = {
                                        draggingId = null
                                        dragOffsetY = 0f
                                    },
                                    onDragCancel = {
                                        draggingId = null
                                        dragOffsetY = 0f
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        dragOffsetY += dragAmount.y
                                        val stepPx = (itemHeightPx * 0.72f).coerceAtLeast(64f)
                                        val ids = notebooks.map { it.id }
                                        val curIdx = ids.indexOf(nb.id)
                                        if (curIdx >= 0) {
                                            if (dragOffsetY > stepPx && curIdx < ids.lastIndex) {
                                                val mutable = ids.toMutableList()
                                                val moved = mutable.removeAt(curIdx)
                                                mutable.add(curIdx + 1, moved)
                                                onReorder(mutable)
                                                dragOffsetY -= stepPx
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            } else if (dragOffsetY < -stepPx && curIdx > 0) {
                                                val mutable = ids.toMutableList()
                                                val moved = mutable.removeAt(curIdx)
                                                mutable.add(curIdx - 1, moved)
                                                onReorder(mutable)
                                                dragOffsetY += stepPx
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        }
                                    }
                                )
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(6.dp)
                                    .height(34.dp)
                                    .clip(CircleShape)
                                    .background(accent)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = nb.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (nb.isPinned) {
                                        Spacer(Modifier.width(6.dp))
                                        Text("★", color = Color(0xFFFFB300), fontSize = 12.sp)
                                    }
                                }
                                Text(
                                    text = "第 ${idx + 1} 位 · $noteCount 篇笔记",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                enabled = idx > 0,
                                onClick = {
                                    val mutable = notebooks.map { it.id }.toMutableList()
                                    val moved = mutable.removeAt(idx)
                                    mutable.add(idx - 1, moved)
                                    onReorder(mutable)
                                }
                            ) {
                                Icon(MistIcons.ArrowUp, contentDescription = "上移", modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                enabled = idx < notebooks.lastIndex,
                                onClick = {
                                    val mutable = notebooks.map { it.id }.toMutableList()
                                    val moved = mutable.removeAt(idx)
                                    mutable.add(idx + 1, moved)
                                    onReorder(mutable)
                                }
                            ) {
                                Icon(MistIcons.ArrowDown, contentDescription = "下移", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

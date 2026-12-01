package com.mistdream.mistnote.ui.home

import android.net.Uri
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
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.mistdream.mistnote.data.ExportHelper
import com.mistdream.mistnote.data.MistNoteRepository
import com.mistdream.mistnote.data.NoteMeta
import com.mistdream.mistnote.data.NoteTag
import com.mistdream.mistnote.data.Notebook
import com.mistdream.mistnote.ui.components.PhysicsBottomDrawer
import com.mistdream.mistnote.ui.editor.NoteTagPickerDrawer
import com.mistdream.mistnote.ui.icons.MistIcons
import com.mistdream.mistnote.ui.theme.MistMotion
import kotlinx.coroutines.launch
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
    hasGlobalBackground: Boolean,
    repository: MistNoteRepository,
    onShelfScrollOrSheetActive: (Boolean) -> Unit,
    onSelectNotebook: (String?) -> Unit,
    onCreateNote: (targetNotebookId: String) -> Unit,
    onOpenNote: (NoteMeta) -> Unit,
    onSaveNotebook: (Notebook) -> Unit,
    onReorderNotebooks: (List<String>) -> Unit,
    onDeleteNotebook: (Notebook) -> Unit,
    onRequestCropNotebookCover: (sourceUri: Uri, onCroppedReady: (String) -> Unit) -> Unit,
    onTogglePinNote: (NoteMeta) -> Unit,
    onUpdateNoteTags: (noteId: String, orderedTagIds: List<String>) -> Unit,
    onCreateGlobalTag: (name: String, colorArgb: Long) -> NoteTag?,
    onRecordTagUsed: (tagId: String) -> Unit,
    onMoveNote: (NoteMeta, String) -> Unit,
    onDeleteNote: (NoteMeta) -> Unit,
    onImportMdUri: (Uri, String) -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val shelfRowState = rememberLazyListState()
    var lastFlingTapTimeMs by remember { mutableLongStateOf(0L) }
    var isShelfHorizontalGesture by remember { mutableStateOf(false) }

    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedTagFilterId by remember { mutableStateOf<String?>(null) }
    var showFullShelfGrid by remember { mutableStateOf(false) }
    var showShelfMenu by remember { mutableStateOf(false) }
    var showReorderDrawer by remember { mutableStateOf(false) }
    var editingNotebook by remember { mutableStateOf<Notebook?>(null) }
    var creatingNotebook by remember { mutableStateOf(false) }
    var pendingScrollNotebookId by remember { mutableStateOf<String?>(null) }
    var movingNoteTarget by remember { mutableStateOf<NoteMeta?>(null) }
    var tagEditingNoteId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(
        listState.isScrollInProgress,
        shelfRowState.isScrollInProgress,
        editingNotebook != null,
        creatingNotebook,
        showReorderDrawer,
        tagEditingNoteId != null
    ) {
        onShelfScrollOrSheetActive(
            listState.isScrollInProgress || shelfRowState.isScrollInProgress ||
                editingNotebook != null || creatingNotebook || showReorderDrawer || tagEditingNoteId != null
        )
    }

    val targetNbIdForNew = selectedNotebookId ?: notebooks.firstOrNull()?.id ?: "nb_default"

    val importMdLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportMdUri(uri, targetNbIdForNew)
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

    val filteredNotes = remember(notes, selectedNotebookId, selectedTagFilterId, searchQuery) {
        notes
            .filter { n ->
                val nbMatch = selectedNotebookId == null || n.notebookId == selectedNotebookId
                val tagMatch = selectedTagFilterId == null || selectedTagFilterId in n.tagIds
                val qMatch = searchQuery.isBlank() ||
                    n.title.contains(searchQuery, ignoreCase = true) ||
                    n.preview.contains(searchQuery, ignoreCase = true)
                nbMatch && tagMatch && qMatch
            }
            .sortedWith(compareByDescending<NoteMeta> { it.isPinned }.thenByDescending { it.updatedAt })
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
                            showSearch = !showSearch
                            if (!showSearch) searchQuery = ""
                        }) {
                            Icon(MistIcons.Search, contentDescription = "搜索笔记")
                        }
                        IconButton(onClick = {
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
                        }) {
                            Icon(MistIcons.ImportFile, contentDescription = "导入 .md 或 .zip 笔记")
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
            Box(modifier = Modifier.fillMaxSize()) {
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
                // Animated Search Bar
                item(key = "search_bar_section") {
                    AnimatedVisibility(
                        visible = showSearch,
                        enter = expandVertically(MistMotion.smoothSpring()) + fadeIn(),
                        exit = shrinkVertically(MistMotion.gentleNoBounceSpring()) + fadeOut()
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("搜索笔记标题或正文内容…") },
                            leadingIcon = { Icon(MistIcons.Search, null, modifier = Modifier.size(19.dp)) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(MistIcons.Close, null, modifier = Modifier.size(17.dp))
                                    }
                                }
                            },
                            singleLine = true,
                            shape = CircleShape,
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.86f),
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 4.dp)
                        )
                    }
                }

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
                                                BookCoverCard(
                                                    notebook = nb,
                                                    noteCount = count,
                                                    selected = selectedNotebookId == nb.id,
                                                    onClick = {
                                                        onSelectNotebook(nb.id)
                                                        showFullShelfGrid = false
                                                    },
                                                    onLongClick = { editingNotebook = nb },
                                                    modifier = Modifier.weight(1f)
                                                )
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
                                            val latestToggleSelect by rememberUpdatedState {
                                                onSelectNotebook(if (isSelected) null else nb.id)
                                            }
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
                                                onLongClick = { editingNotebook = nb },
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
                                                    .animateItem(
                                                        fadeInSpec = MistMotion.smoothSpring(),
                                                        placementSpec = MistMotion.smoothSpring()
                                                    )
                                            )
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

                // Notebook & Global Tag Filter Strip
                item(key = "notebook_and_tag_filter_banner") {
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
                    NoteListCard(
                        note = note,
                        notebookName = nbName,
                        orderedTags = orderedNoteTags,
                        onClick = { onOpenNote(note) },
                        onLongClickManageTags = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            tagEditingNoteId = note.id
                        },
                        onTogglePin = { onTogglePinNote(note) },
                        onMove = { movingNoteTarget = note },
                        onShare = {
                            val md = repository.readNoteMarkdown(note)
                            ExportHelper.shareNote(context, note.title, md)
                        },
                        onDelete = { onDeleteNote(note) },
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
                if (target != null) onDeleteNotebook(target)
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NoteListCard(
    note: NoteMeta,
    notebookName: String,
    orderedTags: List<NoteTag>,
    onClick: () -> Unit,
    onLongClickManageTags: () -> Unit,
    onTogglePin: () -> Unit,
    onMove: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val dateStr = remember(note.updatedAt) {
        SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()).format(Date(note.updatedAt))
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.90f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f)),
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClickManageTags
            )
    ) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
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
                    IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(28.dp)) {
                        Icon(MistIcons.MoreVert, contentDescription = "笔记操作", modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        shape = RoundedCornerShape(16.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        DropdownMenuItem(
                            text = { Text("管理笔记标签") },
                            onClick = { menuExpanded = false; onLongClickManageTags() }
                        )
                        DropdownMenuItem(
                            text = { Text(if (note.isPinned) "取消置顶" else "置顶笔记") },
                            onClick = { menuExpanded = false; onTogglePin() }
                        )
                        DropdownMenuItem(
                            text = { Text("移动到其他分册") },
                            onClick = { menuExpanded = false; onMove() }
                        )
                        DropdownMenuItem(
                            text = { Text("分享笔记") },
                            onClick = { menuExpanded = false; onShare() }
                        )
                        DropdownMenuItem(
                            text = { Text("删除笔记", color = MaterialTheme.colorScheme.error) },
                            onClick = { menuExpanded = false; onDelete() }
                        )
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

                Text(
                    text = dateStr,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                )
            }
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

package com.mistdream.mistnote.ui.editor

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.view.inputmethod.InputMethodManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.mistdream.mistnote.data.DocumentTreeIndexCache
import com.mistdream.mistnote.data.ExportHelper
import com.mistdream.mistnote.data.ExternalMarkdownHelper
import com.mistdream.mistnote.data.ExternalMarkdownSession
import com.mistdream.mistnote.data.ExternalSaveResult
import com.mistdream.mistnote.data.ImageResolutionContext
import com.mistdream.mistnote.data.RelativeImageResolver
import com.mistdream.mistnote.data.ResolvedImageSource
import com.mistdream.mistnote.data.MistNoteRepository
import com.mistdream.mistnote.data.NoteDocument
import com.mistdream.mistnote.data.NoteMeta
import com.mistdream.mistnote.data.NoteSnapshot
import com.mistdream.mistnote.data.NoteSyncUiState
import com.mistdream.mistnote.data.NoteTag
import com.mistdream.mistnote.data.NoteViewMode
import com.mistdream.mistnote.data.Notebook
import com.mistdream.mistnote.data.SyncStatusKind
import com.mistdream.mistnote.data.WebDavConfig
import com.mistdream.mistnote.data.WebDavGlobalSettings
import com.mistdream.mistnote.data.webdav.WebDavSyncManager
import com.mistdream.mistnote.markdown.AlertKind
import com.mistdream.mistnote.markdown.BlockEnterController
import com.mistdream.mistnote.markdown.CodeSyntaxHighlighter
import com.mistdream.mistnote.markdown.CrossBlockSelection
import com.mistdream.mistnote.markdown.CrossBlockSelectionHelper
import com.mistdream.mistnote.markdown.VisibleListItemBounds
import com.mistdream.mistnote.markdown.EditorBlock
import com.mistdream.mistnote.markdown.ListKind
import com.mistdream.mistnote.markdown.LivePasteController
import com.mistdream.mistnote.markdown.MarkdownCodec
import com.mistdream.mistnote.markdown.NoteSearchEngine
import com.mistdream.mistnote.markdown.NoteSearchOptions
import com.mistdream.mistnote.markdown.OutlineBuilder
import com.mistdream.mistnote.markdown.RenderedInlineMarkdownCellText
import com.mistdream.mistnote.markdown.RenderedInlineMarkdownText
import com.mistdream.mistnote.markdown.TableAlign
import com.mistdream.mistnote.markdown.TyporaLiveVisualTransformation
import com.mistdream.mistnote.markdown.editableTextOrNull
import com.mistdream.mistnote.markdown.findInlineMathAtCursor
import com.mistdream.mistnote.markdown.luminanceApprox
import com.mistdream.mistnote.markdown.withId
import com.mistdream.mistnote.markdown.withUpdatedText
import androidx.compose.ui.unit.IntOffset
import com.mistdream.mistnote.math.DesmosMathBottomSheet
import com.mistdream.mistnote.math.LatexCodec
import com.mistdream.mistnote.math.MathFormulaCanvas
import com.mistdream.mistnote.ui.components.CloudMissingActionDialog
import com.mistdream.mistnote.ui.components.FloatingToastEvent
import com.mistdream.mistnote.ui.components.ManualSyncTargetDialog
import com.mistdream.mistnote.ui.components.PhysicsBottomDrawer
import com.mistdream.mistnote.ui.components.SimpleConflictResolutionDialog
import com.mistdream.mistnote.ui.components.SyncHistoryDrawer
import com.mistdream.mistnote.ui.components.SyncStatusBadge
import com.mistdream.mistnote.ui.components.TopFloatingPillToast
import com.mistdream.mistnote.ui.components.rememberLiveImagePickerLauncher
import com.mistdream.mistnote.ui.icons.MistIcons
import com.mistdream.mistnote.ui.theme.MistMotion
import com.mistdream.mistnote.ui.theme.horizontalEdgeFade
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private data class DocHistoryEntry(
    val title: String,
    val markdown: String
)

private class ActiveFieldValueHolder {
    var value: TextFieldValue = TextFieldValue("")
}

private const val TITLE_CURSOR_BLOCK_ID = "__doc_title_cursor__"

internal fun computeCursorSafeScrollDelta(
    cursorTopInWindow: Float,
    cursorBottomInWindow: Float,
    safeTopInWindow: Float,
    safeBottomInWindow: Float,
    nudgeExtraPx: Float
): Float {
    if (cursorTopInWindow.isNaN() || cursorBottomInWindow.isNaN()) return 0f
    if (safeBottomInWindow <= safeTopInWindow) return 0f
    val delta = when {
        cursorTopInWindow < safeTopInWindow -> cursorTopInWindow - safeTopInWindow - nudgeExtraPx
        cursorBottomInWindow > safeBottomInWindow -> cursorBottomInWindow - safeBottomInWindow + nudgeExtraPx
        else -> 0f
    }
    return if (abs(delta) > 4f) delta else 0f
}

private class CursorWindowTracker {
    var blockId: String? = null
    var topInWindow: Float = Float.NaN
    var bottomInWindow: Float = Float.NaN

    fun update(id: String, top: Float, bottom: Float) {
        blockId = id
        topInWindow = top
        bottomInWindow = bottom
    }

    fun isValidFor(id: String?): Boolean =
        id != null && blockId == id && !topInWindow.isNaN() && !bottomInWindow.isNaN()
}

@Stable
private class EditorBlockCallbacks(
    val onEnterEditFromReadOnly: (blockId: String) -> Unit,
    val onConsumePendingFocus: (blockId: String) -> Unit,
    val onFocusBlockAt: (blockId: String, cursorIndex: Int) -> Unit,
    val onTryPaste: (blockId: String, previousText: String, newText: String) -> Boolean,
    val onEnterPressed: (blockId: String, nlIdx: Int, before: String, after: String) -> Unit,
    val onTextFieldValueChanged: (blockId: String, tfv: TextFieldValue) -> Unit,
    val onBackspaceAtStart: (blockId: String) -> Unit,
    val onUpdateBlockDirect: (blockId: String, updated: EditorBlock) -> Unit,
    val onToggleTaskChecked: (blockId: String, checked: Boolean) -> Unit,
    val onDeleteBlock: (blockId: String) -> Unit,
    val onOpenDisplayMathEditor: (blockId: String, currentLatex: String) -> Unit,
    val onOpenInlineMathEditor: (blockId: String, range: IntRange, latex: String) -> Unit,
    val onSelectTable: (blockId: String) -> Unit,
    val onSelectCodeBlock: (blockId: String) -> Unit,
    val onJumpToHeading: (targetBlockId: String) -> Unit,
    val onPreviewImage: (path: String) -> Unit,
    val onPreviewMermaid: (code: String) -> Unit,
    val onCopyCode: (code: String) -> Unit,
    val onReportCursorBounds: (blockId: String, topY: Float, bottomY: Float, shouldNudge: Boolean) -> Unit
)

private sealed interface MathEditRequest {
    data class NewFormula(val preferBlock: Boolean) : MathEditRequest
    data class EditDisplayBlock(val blockId: String, val currentLatex: String) : MathEditRequest
    data class EditInlineSpan(val blockId: String, val range: IntRange, val currentLatex: String) : MathEditRequest
}

/**
 * Refactored Note Detail Page with Strict Read-Only ↔ Edit Mode State Machine:
 * 1. Opens in READ_ONLY mode by default: hides keyboard, cursor, floating island, and edit buttons;
 *    shows ONLY a semi-transparent floating Back button in the Top-Right corner.
 * 2. Switches to EDIT mode ONLY via intentional Double-Tap inside the note body content region.
 * 3. Prohibits exiting the note directly from EDIT mode:
 *    - Clicking "完成" saves draft -> baseline and returns to READ_ONLY mode.
 *    - System Back in EDIT mode intercepts exit: if clean, returns to READ_ONLY; if dirty, prompts
 *      MD3 dialog ("保存并退出编辑" / "放弃更改" / "取消").
 */
@Composable
fun TyporaEditorScreen(
    noteMeta: NoteMeta,
    initialMarkdown: String,
    notebooks: List<Notebook>,
    globalTags: List<NoteTag>,
    recentTagIds: List<String>,
    webDavConfigs: List<WebDavConfig>,
    webDavSettings: WebDavGlobalSettings,
    hasGlobalBackground: Boolean,
    autoContinueListOnEnter: Boolean,
    repository: MistNoteRepository,
    syncManager: WebDavSyncManager,
    onRequestCropInlineImage: (sourceUri: Uri, onCroppedPathReady: (String) -> Unit, onCleanup: (() -> Unit)?) -> Unit,
    onCreateGlobalTag: (name: String, colorArgb: Long) -> NoteTag?,
    onRecordTagUsed: (tagId: String) -> Unit,
    onOpenConflictMerge: (noteId: String) -> Unit,
    onOpenWebDavSettings: () -> Unit,
    onCommitSaveSnapshot: (NoteSnapshot) -> Unit,
    onDeleteNote: () -> Unit,
    onExitReadModeToShelf: () -> Unit,
    externalSession: ExternalMarkdownSession? = null,
    onExternalSessionUpdated: ((ExternalMarkdownSession) -> Unit)? = null,
    onImportExternalToShelf: ((title: String, bodyMarkdown: String, targetNotebookId: String) -> NoteDocument)? = null,
    onOpenShelfFromExternal: (() -> Unit)? = null,
    onExitExternalToCaller: (() -> Unit)? = null,
    authorizedImageTreeUris: List<String> = emptyList(),
    onAddAuthorizedImageTreeUri: ((String) -> Unit)? = null
) {
    val isExternalMode = externalSession != null
    var activeExternalSession by remember(externalSession?.sessionId) {
        mutableStateOf(externalSession)
    }
    var imageReloadNonce by remember { mutableIntStateOf(0) }
    LaunchedEffect(externalSession?.uri, externalSession?.isWritable, externalSession?.displayName) {
        if (externalSession != null && activeExternalSession?.sessionId == externalSession.sessionId) {
            activeExternalSession = externalSession
        }
    }
    val imageResolutionContext = remember(activeExternalSession?.uri, authorizedImageTreeUris, imageReloadNonce) {
        val extUri = activeExternalSession?.uri
        if (extUri != null) {
            RelativeImageResolver.buildContextForExternalUri(extUri, authorizedImageTreeUris)
        } else {
            ImageResolutionContext(
                allAuthorizedTreeUris = authorizedImageTreeUris.mapNotNull {
                    try { Uri.parse(it) } catch (_: Exception) { null }
                }
            )
        }
    }
    val context = LocalContext.current
    val hostView = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val haptic = LocalHapticFeedback.current
    val listState = rememberLazyListState()

    fun dismissSoftKeyboardForOverlay() {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        context.getSystemService(InputMethodManager::class.java)
            ?.hideSoftInputFromWindow(hostView.windowToken, 0)
    }

    var topToastEvent by remember { mutableStateOf<FloatingToastEvent?>(null) }
    var toastSeq by remember { mutableLongStateOf(0L) }
    fun showInsertToast(message: String) {
        topToastEvent = FloatingToastEvent(++toastSeq, message)
    }

    // --- Core Read-Only vs Edit Mode State Machine ---
    var viewMode by remember(noteMeta.id) { mutableStateOf(NoteViewMode.READ_ONLY) }
    var previousViewMode by remember(noteMeta.id) { mutableStateOf(NoteViewMode.READ_ONLY) }
    val isEditMode = viewMode == NoteViewMode.EDIT

    // Anchors for centering the edited cursor line when returning to Read-Only mode
    var lastEditedBlockId by remember(noteMeta.id) { mutableStateOf<String?>(null) }
    var lastEditedBlockIndex by remember(noteMeta.id) { mutableIntStateOf(-1) }
    var lastEditedCursorFraction by remember(noteMeta.id) { mutableFloatStateOf(0.5f) }
    var lastMathEditedBlockId by remember(noteMeta.id) { mutableStateOf<String?>(null) }

    var baselineSnapshot by remember(noteMeta.id) {
        mutableStateOf(
            NoteSnapshot(
                title = noteMeta.title,
                markdownBody = initialMarkdown,
                notebookId = noteMeta.notebookId,
                tagIds = noteMeta.tagIds
            )
        )
    }

    var title by remember(noteMeta.id) { mutableStateOf(noteMeta.title) }
    var currentNotebookId by remember(noteMeta.id) { mutableStateOf(noteMeta.notebookId) }
    val currentTagIds = remember(noteMeta.id) {
        mutableStateListOf<String>().apply { addAll(noteMeta.tagIds) }
    }
    val blocks = remember(noteMeta.id) {
        mutableStateListOf<EditorBlock>().apply { addAll(MarkdownCodec.parse(initialMarkdown)) }
    }

    var isSourceMode by remember { mutableStateOf(false) }
    var sourceFieldValue by remember(noteMeta.id) { mutableStateOf(TextFieldValue(initialMarkdown)) }
    val sourceScrollState = rememberScrollState()
    var sourceTextLayout by remember(noteMeta.id) { mutableStateOf<TextLayoutResult?>(null) }
    var sourceFieldCoords by remember(noteMeta.id) { mutableStateOf<LayoutCoordinates?>(null) }
    var sourceViewportTopY by remember { mutableFloatStateOf(0f) }
    var liveSelectionLength by remember { mutableIntStateOf(0) }

    val syncStatesMap by syncManager.syncStates.collectAsState()
    val noteSyncUi = remember(noteMeta, notebooks, webDavConfigs, syncStatesMap, isExternalMode) {
        if (isExternalMode) {
            NoteSyncUiState(SyncStatusKind.NONE)
        } else {
            syncManager.getDisplayStatusForNote(noteMeta, notebooks, webDavConfigs)
        }
    }

    // Focus & Cursor Tracking (non-State holder for live TextFieldValue so typing/cursor moves
    // NEVER trigger full-screen TyporaEditorScreen recompositions!)
    var focusedBlockId by remember { mutableStateOf<String?>(null) }
    val activeFieldHolder = remember { ActiveFieldValueHolder() }
    val cursorTracker = remember(noteMeta.id) { CursorWindowTracker() }
    val cursorNudgeSignal = remember(noteMeta.id) {
        MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    }
    var pendingFocusBlockId by remember { mutableStateOf<String?>(null) }
    var pendingCursorPosition by remember { mutableStateOf<Int?>(null) }
    var focusRequestNonce by remember { mutableLongStateOf(0L) }
    var activeTableBlockId by remember { mutableStateOf<String?>(null) }
    var activeCodeBlockId by remember { mutableStateOf<String?>(null) }
    var pendingCenterCursorOnEnterEdit by remember(noteMeta.id) { mutableStateOf(false) }
    var topIslandBottomY by remember { mutableFloatStateOf(0f) }
    var bottomIslandTopY by remember { mutableFloatStateOf(0f) }
    var lazyColumnTopY by remember { mutableFloatStateOf(0f) }
    var rootBoxTopY by remember { mutableFloatStateOf(0f) }
    var isTitleFocused by remember(noteMeta.id) { mutableStateOf(false) }
    val titleFocusRequester = remember { FocusRequester() }
    var titleTextLayout by remember(noteMeta.id) { mutableStateOf<TextLayoutResult?>(null) }
    var titleFieldCoords by remember(noteMeta.id) { mutableStateOf<LayoutCoordinates?>(null) }
    var titleTopInWindow by remember { mutableFloatStateOf(0f) }
    var titleBottomInWindow by remember { mutableFloatStateOf(0f) }
    var lazyContainerCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var titleBoxCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var titleFieldValue by remember(noteMeta.id) {
        mutableStateOf(TextFieldValue(noteMeta.title, TextRange(noteMeta.title.length)))
    }
    if (titleFieldValue.text != title && titleFieldValue.composition == null) {
        val safeCursor = titleFieldValue.selection.end.coerceIn(0, title.length)
        titleFieldValue = TextFieldValue(title, TextRange(safeCursor))
    }

    fun requestBlockFocus(blockId: String, cursorPos: Int) {
        isTitleFocused = false
        activeTableBlockId = null
        activeCodeBlockId = null
        val txt = blocks.find { it.id == blockId }?.editableTextOrNull().orEmpty()
        val safeCursor = cursorPos.coerceIn(0, txt.length)
        activeFieldHolder.value = TextFieldValue(txt, TextRange(safeCursor))
        liveSelectionLength = 0
        focusedBlockId = blockId
        pendingFocusBlockId = blockId
        pendingCursorPosition = safeCursor
        focusRequestNonce++
    }

    // Sub-islands & Drawers
    var showHeadingBar by remember { mutableStateOf(false) }
    var showFormatBar by remember { mutableStateOf(false) }
    var showInsertSheet by remember { mutableStateOf(false) }
    var showTagPickerDrawer by remember { mutableStateOf(false) }
    var showTopMoreMenu by remember { mutableStateOf(false) }
    var showReadExternalMenu by remember { mutableStateOf(false) }
    var showReadOnlyExternalSaveDialog by remember { mutableStateOf(false) }
    var showExternalImportNotebookDialog by remember { mutableStateOf(false) }
    var showOutlineSheet by remember { mutableStateOf(false) }
    var showNotebookSwitchDialog by remember { mutableStateOf(false) }
    var showTableWizardDialog by remember { mutableStateOf(false) }
    var showLinkDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showUnsavedExitDialog by remember { mutableStateOf(false) }
    var showFindReplaceBar by remember { mutableStateOf(false) }
    var showWordStatsDialog by remember { mutableStateOf(false) }
    var showSyncHistoryDrawer by remember { mutableStateOf(false) }
    var showCloudMissingDialog by remember { mutableStateOf(false) }
    var showSimpleConflictDialog by remember { mutableStateOf(false) }
    var showManualSyncTargetDialog by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var searchCaseSensitive by remember { mutableStateOf(false) }
    var searchUseRegex by remember { mutableStateOf(false) }
    var activeSearchMatchIdx by remember { mutableIntStateOf(0) }
    var mathEditRequest by remember { mutableStateOf<MathEditRequest?>(null) }
    var previewImagePath by remember { mutableStateOf<String?>(null) }
    var previewMermaidCode by remember { mutableStateOf<String?>(null) }
    var crossBlockSelection by remember(noteMeta.id) { mutableStateOf<CrossBlockSelection?>(null) }
    var crossDragBaseIndices by remember(noteMeta.id) { mutableStateOf<Set<Int>>(emptySet()) }
    var crossDragAutoScrollSpeed by remember { mutableFloatStateOf(0f) }
    var crossDragLatestListY by remember { mutableFloatStateOf(Float.NaN) }
    var isCrossDraggingReorder by remember(noteMeta.id) { mutableStateOf(false) }
    var crossReorderTargetSlot by remember(noteMeta.id) { mutableStateOf<Int?>(null) }
    var crossReorderPointerY by remember(noteMeta.id) { mutableFloatStateOf(Float.NaN) }
    var lazyListHeightPx by remember { mutableFloatStateOf(0f) }

    val imeInsets = WindowInsets.ime
    val isListDragged by listState.interactionSource.collectIsDraggedAsState()
    val isSourceDragged by sourceScrollState.interactionSource.collectIsDraggedAsState()

    fun enterCrossBlockSelectionFromCurrentContext() {
        if (!isEditMode || isSourceMode) return
        val initialSet: Set<Int> = when {
            !isExternalMode && isTitleFocused && title.isNotBlank() -> setOf(CrossBlockSelectionHelper.TITLE_INDEX)
            focusedBlockId != null -> blocks.indexOfFirst { it.id == focusedBlockId }.takeIf { it >= 0 }?.let { setOf(it) } ?: emptySet()
            activeTableBlockId != null -> blocks.indexOfFirst { it.id == activeTableBlockId }.takeIf { it >= 0 }?.let { setOf(it) } ?: emptySet()
            activeCodeBlockId != null -> blocks.indexOfFirst { it.id == activeCodeBlockId }.takeIf { it >= 0 }?.let { setOf(it) } ?: emptySet()
            else -> emptySet()
        }
        dismissSoftKeyboardForOverlay()
        focusedBlockId = null
        isTitleFocused = false
        activeTableBlockId = null
        activeCodeBlockId = null
        liveSelectionLength = 0
        crossBlockSelection = CrossBlockSelection(selectedIndices = initialSet)
    }

    // Enforce pure Read-Only cleanup & smooth cursor centering both on entering EDIT mode and returning to READ_ONLY mode
    LaunchedEffect(viewMode) {
        val wasEdit = previousViewMode == NoteViewMode.EDIT
        previousViewMode = viewMode
        if (viewMode == NoteViewMode.READ_ONLY) {
            pendingCenterCursorOnEnterEdit = false
            val anchorBlockId = lastEditedBlockId
            val anchorFallbackIdx = lastEditedBlockIndex
            val anchorCursorFrac = lastEditedCursorFraction
            focusedBlockId = null
            isTitleFocused = false
            lastMathEditedBlockId = null
            pendingFocusBlockId = null
            pendingCursorPosition = null
            activeTableBlockId = null
            activeCodeBlockId = null
            crossBlockSelection = null
            crossDragBaseIndices = emptySet()
            crossDragAutoScrollSpeed = 0f
            isCrossDraggingReorder = false
            crossReorderTargetSlot = null
            crossReorderPointerY = Float.NaN
            showHeadingBar = false
            showFormatBar = false
            liveSelectionLength = 0
            isSourceMode = false
            dismissSoftKeyboardForOverlay()

            if (wasEdit) {
                withTimeoutOrNull(360L) {
                    snapshotFlow { imeInsets.getBottom(density) }.first { it == 0 }
                }
                withFrameNanos { }

                val blkIdx = anchorBlockId?.let { id -> blocks.indexOfFirst { it.id == id } }
                    ?.takeIf { it >= 0 }
                    ?: anchorFallbackIdx.takeIf { it in blocks.indices }
                    ?: -1
                if (blkIdx >= 0) {
                    val targetItemIndex = blkIdx + 1 // +1 for header_meta_and_title item
                    if (listState.layoutInfo.visibleItemsInfo.none { it.index == targetItemIndex }) {
                        listState.scrollToItem(targetItemIndex)
                        withFrameNanos { }
                    }
                    val layoutInfo = listState.layoutInfo
                    val itemInfo = layoutInfo.visibleItemsInfo.find { it.index == targetItemIndex }
                    if (itemInfo != null) {
                        val cursorYInItem = (itemInfo.size * anchorCursorFrac).roundToInt()
                        val itemCursorY = itemInfo.offset + cursorYInItem
                        val viewportCenterY = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
                        val delta = (itemCursorY - viewportCenterY).toFloat()
                        if (abs(delta) > 4f) {
                            listState.animateScrollBy(delta, animationSpec = MistMotion.smoothSpring())
                        }
                    }
                }
            }
        } else if (pendingCenterCursorOnEnterEdit) {
            try {
                // Wait for IME to open and stabilize so bottom control island reaches its resting Y position
                withTimeoutOrNull(360L) {
                    snapshotFlow { imeInsets.getBottom(density) }.first { it > 0 }
                }
                var prevIme = -1
                var stableCount = 0
                val settleStart = android.os.SystemClock.uptimeMillis()
                while (android.os.SystemClock.uptimeMillis() - settleStart < 280L && stableCount < 2) {
                    withFrameNanos { }
                    val curIme = imeInsets.getBottom(density)
                    if (curIme == prevIme && bottomIslandTopY > 0f) {
                        stableCount++
                    } else {
                        stableCount = 0
                        prevIme = curIme
                    }
                    delay(24L)
                }
                withFrameNanos { }

                val targetId = focusedBlockId ?: activeTableBlockId ?: activeCodeBlockId
                val blkIdx = targetId?.let { id -> blocks.indexOfFirst { it.id == id } } ?: -1
                if (blkIdx >= 0) {
                    val targetItemIndex = blkIdx + 1
                    if (listState.layoutInfo.visibleItemsInfo.none { it.index == targetItemIndex }) {
                        listState.scrollToItem(targetItemIndex)
                        withFrameNanos { }
                        withFrameNanos { }
                    }
                    val safeTop = if (topIslandBottomY > 0f) {
                        topIslandBottomY
                    } else {
                        with(density) { 100.dp.toPx() }
                    }
                    val safeBottom = if (bottomIslandTopY > 0f) {
                        bottomIslandTopY
                    } else {
                        (hostView.height - imeInsets.getBottom(density) - with(density) { 80.dp.toPx() }).toFloat()
                    }
                    val targetCenterY = (safeTop + safeBottom) * 0.5f

                    val cursorCenterY: Float? = if (cursorTracker.isValidFor(targetId)) {
                        (cursorTracker.topInWindow + cursorTracker.bottomInWindow) * 0.5f
                    } else {
                        val itemInfo = listState.layoutInfo.visibleItemsInfo.find { it.index == targetItemIndex }
                        if (itemInfo != null && lazyColumnTopY > 0f) {
                            lazyColumnTopY + itemInfo.offset + itemInfo.size * 0.5f
                        } else {
                            null
                        }
                    }

                    if (cursorCenterY != null) {
                        val delta = cursorCenterY - targetCenterY
                        if (abs(delta) > 4f) {
                            listState.animateScrollBy(delta, animationSpec = MistMotion.smoothSpring())
                        }
                    }
                }
            } finally {
                pendingCenterCursorOnEnterEdit = false
            }
        }
    }

    // Automatically keep the Source Mode cursor strictly between Top and Bottom Floating Control Islands
    suspend fun ensureSourceCursorSafeInViewport() {
        if (!isEditMode || !isSourceMode) return
        if (mathEditRequest != null || showInsertSheet || showTagPickerDrawer || showOutlineSheet) return
        val layout = sourceTextLayout ?: return
        val coords = sourceFieldCoords?.takeIf { it.isAttached } ?: return
        val maxIdx = layout.layoutInput.text.length
        val safeOffset = sourceFieldValue.selection.end.coerceIn(0, maxIdx)
        val cursorRect = layout.getCursorRect(safeOffset)
        val curTop = coords.localToWindow(Offset(0f, cursorRect.top)).y
        val curBot = coords.localToWindow(Offset(0f, cursorRect.bottom)).y

        val safeTopMargin = with(density) { 18.dp.toPx() }
        val safeBottomMargin = with(density) { 44.dp.toPx() }
        val topIslandEdge = if (topIslandBottomY > 0f) topIslandBottomY else with(density) { 104.dp.toPx() }
        val safeTop = maxOf(topIslandEdge, sourceViewportTopY) + safeTopMargin
        val safeBottom = (if (bottomIslandTopY > 0f) {
            bottomIslandTopY
        } else {
            (hostView.height - imeInsets.getBottom(density) - with(density) { 82.dp.toPx() }).toFloat()
        }) - safeBottomMargin

        val delta = computeCursorSafeScrollDelta(
            cursorTopInWindow = curTop,
            cursorBottomInWindow = curBot,
            safeTopInWindow = safeTop,
            safeBottomInWindow = safeBottom,
            nudgeExtraPx = with(density) { 8.dp.toPx() }
        )
        if (delta != 0f) {
            sourceScrollState.animateScrollBy(delta, animationSpec = MistMotion.smoothSpring())
        }
    }

    // Automatically keep the active cursor & its teardrop handle strictly between Top and Bottom Floating Control Islands
    suspend fun ensureFocusedCursorSafeInViewport(forceBringIntoView: Boolean = false) {
        if (!isEditMode || pendingCenterCursorOnEnterEdit) return
        if (mathEditRequest != null || showInsertSheet || showTagPickerDrawer || showOutlineSheet) return
        if (isSourceMode) {
            ensureSourceCursorSafeInViewport()
            return
        }
        val curId = focusedBlockId
            ?: activeTableBlockId
            ?: activeCodeBlockId
            ?: if (isTitleFocused) TITLE_CURSOR_BLOCK_ID else null
            ?: return
        val targetItemIndex = if (curId == TITLE_CURSOR_BLOCK_ID) {
            0
        } else {
            val blkIdx = blocks.indexOfFirst { it.id == curId }
            if (blkIdx < 0) return
            blkIdx + 1
        }

        // 1. If the focused/inserted block was scrolled completely off-screen, bring it back into viewport first!
        val isVisible = listState.layoutInfo.visibleItemsInfo.any { it.index == targetItemIndex }
        if (!isVisible && forceBringIntoView) {
            listState.scrollToItem(targetItemIndex)
            withFrameNanos { }
            withFrameNanos { }
        }

        val safeTopMargin = with(density) { 18.dp.toPx() }
        // Reserve extra clearance below cursor for the ~30dp Android teardrop handle so it NEVER pokes behind bottom island!
        val safeBottomMargin = with(density) { 44.dp.toPx() }
        val safeTop = (if (topIslandBottomY > 0f) topIslandBottomY else with(density) { 104.dp.toPx() }) + safeTopMargin
        val safeBottom = (if (bottomIslandTopY > 0f) {
            bottomIslandTopY
        } else {
            (hostView.height - imeInsets.getBottom(density) - with(density) { 82.dp.toPx() }).toFloat()
        }) - safeBottomMargin
        if (safeBottom <= safeTop) return

        if (cursorTracker.isValidFor(curId)) {
            val delta = computeCursorSafeScrollDelta(
                cursorTopInWindow = cursorTracker.topInWindow,
                cursorBottomInWindow = cursorTracker.bottomInWindow,
                safeTopInWindow = safeTop,
                safeBottomInWindow = safeBottom,
                nudgeExtraPx = with(density) { 8.dp.toPx() }
            )
            if (delta != 0f) {
                listState.animateScrollBy(delta, animationSpec = MistMotion.smoothSpring())
            }
        } else if (forceBringIntoView) {
            val itemInfo = listState.layoutInfo.visibleItemsInfo.find { it.index == targetItemIndex }
            if (itemInfo != null && lazyColumnTopY > 0f) {
                val itemCenterY = lazyColumnTopY + itemInfo.offset + itemInfo.size * 0.5f
                val targetCenterY = (safeTop + safeBottom) * 0.5f
                val delta = itemCenterY - targetCenterY
                if (abs(delta) > 4f) {
                    listState.animateScrollBy(delta, animationSpec = MistMotion.smoothSpring())
                }
            }
        }
    }

    LaunchedEffect(isEditMode) {
        if (!isEditMode) return@LaunchedEffect
        cursorNudgeSignal.collectLatest {
            delay(64L)
            withFrameNanos { }
            if (isSourceMode) {
                if (!isSourceDragged) {
                    ensureSourceCursorSafeInViewport()
                }
            } else {
                if (!isListDragged) {
                    ensureFocusedCursorSafeInViewport(forceBringIntoView = false)
                }
            }
        }
    }

    // Keep Source Mode cursor strictly between top & bottom control islands on enter, navigation, search jump, or layout reflow
    LaunchedEffect(isEditMode, isSourceMode, sourceFieldValue.text, sourceFieldValue.selection.end, sourceTextLayout) {
        if (isEditMode && isSourceMode) {
            cursorNudgeSignal.tryEmit(Unit)
        }
    }

    // Bring off-screen focused/newly-inserted blocks (including tables & code blocks) into view reliably
    LaunchedEffect(isEditMode, isSourceMode, focusedBlockId, activeTableBlockId, activeCodeBlockId, focusRequestNonce) {
        if (!isEditMode || isSourceMode || pendingCenterCursorOnEnterEdit) return@LaunchedEffect
        if (focusedBlockId == null && activeTableBlockId == null && activeCodeBlockId == null) return@LaunchedEffect
        withFrameNanos { }
        delay(64L)
        ensureFocusedCursorSafeInViewport(forceBringIntoView = true)
    }

    // Wait for IME reopen animation to settle when user dismissed keyboard and tapped near top/bottom of screen!
    LaunchedEffect(isEditMode) {
        if (!isEditMode) return@LaunchedEffect
        var prevImeBottom = imeInsets.getBottom(density)
        snapshotFlow { imeInsets.getBottom(density) }.collectLatest { curIme ->
            val imeChanged = curIme != prevImeBottom
            prevImeBottom = curIme
            if (imeChanged && curIme > 0 && !pendingCenterCursorOnEnterEdit) {
                // Wait briefly for IME + bottom island animation to settle completely
                delay(180L)
                withFrameNanos { }
                ensureFocusedCursorSafeInViewport(forceBringIntoView = true)
            }
        }
    }

    // Re-check cursor visibility when control island bounds shift (e.g. heading/format sub-island toggles)
    LaunchedEffect(isEditMode, topIslandBottomY, bottomIslandTopY) {
        if (isEditMode && !pendingCenterCursorOnEnterEdit) {
            cursorNudgeSignal.tryEmit(Unit)
        }
    }

    // Automatically dismiss IME & floating keyboard window when bottom formula/insert/tag/outline drawers open
    LaunchedEffect(mathEditRequest != null, showInsertSheet, showTagPickerDrawer, showOutlineSheet) {
        if (mathEditRequest != null || showInsertSheet || showTagPickerDrawer || showOutlineSheet) {
            dismissSoftKeyboardForOverlay()
        }
    }

    // Undo / Redo Stacks (for active edit session)
    val undoStack = remember { mutableStateListOf<DocHistoryEntry>() }
    val redoStack = remember { mutableStateListOf<DocHistoryEntry>() }

    fun currentSerializedMarkdown(): String =
        if (isSourceMode) sourceFieldValue.text else MarkdownCodec.serialize(blocks)

    fun buildCurrentDraftSnapshot(): NoteSnapshot = NoteSnapshot(
        title = title,
        markdownBody = currentSerializedMarkdown(),
        notebookId = currentNotebookId,
        tagIds = currentTagIds.toList()
    )

    fun pushUndoSnapshot() {
        val snap = DocHistoryEntry(title, currentSerializedMarkdown())
        if (undoStack.lastOrNull() != snap) {
            undoStack.add(snap)
            if (undoStack.size > 50) undoStack.removeAt(0)
            redoStack.clear()
        }
    }

    fun replaceBlocksFromMarkdown(markdown: String) {
        val previous = blocks.toList()
        val parsed = MarkdownCodec.parse(markdown)
        val stabilized = parsed.mapIndexed { index, newBlock ->
            val oldBlock = previous.getOrNull(index)
            if (oldBlock != null && oldBlock::class == newBlock::class) {
                newBlock.withId(oldBlock.id)
            } else {
                newBlock
            }
        }
        blocks.clear()
        blocks.addAll(stabilized)
    }

    fun captureCursorAnchorBeforeExit() {
        val activeFocusId = focusedBlockId ?: activeTableBlockId ?: activeCodeBlockId
        val anchorId = activeFocusId ?: lastMathEditedBlockId
        lastEditedBlockId = anchorId
        lastEditedBlockIndex = anchorId?.let { id -> blocks.indexOfFirst { it.id == id } } ?: -1
        val txt = anchorId?.let { id -> blocks.find { it.id == id }?.editableTextOrNull() }.orEmpty()
        val sel = if (focusedBlockId != null) {
            activeFieldHolder.value.selection.end.coerceIn(0, txt.length)
        } else {
            txt.length / 2
        }
        lastEditedCursorFraction = if (focusedBlockId == null || txt.isEmpty()) 0.5f else (sel.toFloat() / txt.length.toFloat()).coerceIn(0f, 1f)
    }

    fun commitDraftAndExitToReadMode() {
        crossBlockSelection = null
        captureCursorAnchorBeforeExit()
        if (isSourceMode) {
            replaceBlocksFromMarkdown(sourceFieldValue.text)
            isSourceMode = false
        }
        val committed = buildCurrentDraftSnapshot()
        if (isExternalMode) {
            val session = activeExternalSession ?: return
            if (!session.isWritable) {
                if (committed != baselineSnapshot) {
                    showReadOnlyExternalSaveDialog = true
                } else {
                    viewMode = NoteViewMode.READ_ONLY
                }
                return
            }
            scope.launch {
                when (val saveRes = ExternalMarkdownHelper.saveInPlace(context, session.uri, committed.markdownBody)) {
                    ExternalSaveResult.Success -> {
                        baselineSnapshot = committed
                        undoStack.clear()
                        redoStack.clear()
                        liveSelectionLength = 0
                        viewMode = NoteViewMode.READ_ONLY
                        showInsertToast("已保存到原文件")
                    }
                    is ExternalSaveResult.ReadOnlyFallback -> {
                        val downgraded = session.copy(isWritable = false, readOnlyReason = saveRes.message)
                        activeExternalSession = downgraded
                        onExternalSessionUpdated?.invoke(downgraded)
                        showReadOnlyExternalSaveDialog = true
                    }
                    is ExternalSaveResult.Error -> {
                        showInsertToast(saveRes.message)
                    }
                }
            }
            return
        }
        onCommitSaveSnapshot(committed)
        baselineSnapshot = committed
        undoStack.clear()
        redoStack.clear()
        liveSelectionLength = 0
        viewMode = NoteViewMode.READ_ONLY
        syncManager.triggerAutoSyncImmediately(noteMeta.id)
    }

    fun discardDraftAndExitToReadMode() {
        crossBlockSelection = null
        captureCursorAnchorBeforeExit()
        title = baselineSnapshot.title
        currentNotebookId = baselineSnapshot.notebookId
        currentTagIds.clear()
        currentTagIds.addAll(baselineSnapshot.tagIds)
        sourceFieldValue = TextFieldValue(baselineSnapshot.markdownBody)
        replaceBlocksFromMarkdown(baselineSnapshot.markdownBody)
        isSourceMode = false
        undoStack.clear()
        redoStack.clear()
        liveSelectionLength = 0
        viewMode = NoteViewMode.READ_ONLY
    }

    fun enterEditModeAtBlock(targetBlockId: String?) {
        if (viewMode == NoteViewMode.EDIT) return
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        pendingCenterCursorOnEnterEdit = true
        viewMode = NoteViewMode.EDIT
        val directTarget = targetBlockId?.let { id -> blocks.find { it.id == id } }
        when (directTarget) {
            is EditorBlock.Table -> {
                focusedBlockId = null
                activeCodeBlockId = null
                isTitleFocused = false
                activeTableBlockId = directTarget.id
                return
            }
            is EditorBlock.CodeFence -> {
                focusedBlockId = null
                activeTableBlockId = null
                isTitleFocused = false
                activeCodeBlockId = directTarget.id
                return
            }
            else -> Unit
        }
        val exact = directTarget?.takeIf { it.editableTextOrNull() != null }
        val resolvedTarget = exact ?: run {
            val anchorIdx = targetBlockId?.let { id -> blocks.indexOfFirst { it.id == id } } ?: -1
            if (anchorIdx in blocks.indices) {
                (anchorIdx until blocks.size).firstNotNullOfOrNull { idx -> blocks[idx].takeIf { it.editableTextOrNull() != null } }
                    ?: (anchorIdx downTo 0).firstNotNullOfOrNull { idx -> blocks[idx].takeIf { it.editableTextOrNull() != null } }
            } else {
                blocks.firstOrNull { it.editableTextOrNull() != null }
            }
        }
        if (resolvedTarget != null) {
            val txt = resolvedTarget.editableTextOrNull().orEmpty()
            requestBlockFocus(resolvedTarget.id, txt.length)
        }
    }

    // --- System Back Interception Rules ---
    // Rule A: In READ_ONLY mode, system back exits note to shelf (or caller app in external mode).
    BackHandler(enabled = viewMode == NoteViewMode.READ_ONLY) {
        if (isExternalMode) {
            onExitExternalToCaller?.invoke() ?: onExitReadModeToShelf()
        } else {
            onExitReadModeToShelf()
        }
    }

    // Rule B: In EDIT mode, NEVER exit note directly! Switch to READ_ONLY or ask to save if dirty.
    BackHandler(enabled = viewMode == NoteViewMode.EDIT) {
        when {
            crossBlockSelection != null -> {
                crossBlockSelection = null
            }
            showHeadingBar || showFormatBar -> {
                showHeadingBar = false
                showFormatBar = false
            }
            else -> {
                val draft = buildCurrentDraftSnapshot()
                if (draft != baselineSnapshot) {
                    if (isExternalMode && activeExternalSession?.isWritable == false) {
                        showReadOnlyExternalSaveDialog = true
                    } else {
                        showUnsavedExitDialog = true
                    }
                } else {
                    captureCursorAnchorBeforeExit()
                    viewMode = NoteViewMode.READ_ONLY
                }
            }
        }
    }

    // --- Media Launchers (ALL routed through UniversalImageCropperOverlay!) ---
    fun insertBlockAfterFocused(newBlock: EditorBlock, focusNextParagraph: Boolean = false) {
        pushUndoSnapshot()
        val anchorId = focusedBlockId ?: activeTableBlockId ?: activeCodeBlockId
        val idx = blocks.indexOfFirst { it.id == anchorId }.let { if (it >= 0) it else blocks.lastIndex }
        val insertPos = (idx + 1).coerceAtLeast(0)
        blocks.add(insertPos, newBlock)
        if (focusNextParagraph) {
            val trail = EditorBlock.Paragraph()
            blocks.add(insertPos + 1, trail)
            requestBlockFocus(trail.id, 0)
        }
    }

    val launchPhotoPicker = rememberLiveImagePickerLauncher { uri ->
        onRequestCropInlineImage(uri, { savedPath ->
            insertBlockAfterFocused(EditorBlock.Image(alt = "图片", uriOrPath = savedPath), focusNextParagraph = true)
            showInsertToast("已插入图片")
        }, null)
    }

    var pendingCameraTempUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraTempFile by remember { mutableStateOf<File?>(null) }
    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val camUri = pendingCameraTempUri
        val camFile = pendingCameraTempFile
        pendingCameraTempUri = null
        pendingCameraTempFile = null
        if (success && camUri != null) {
            onRequestCropInlineImage(
                camUri,
                { croppedPath ->
                    insertBlockAfterFocused(EditorBlock.Image(alt = "拍摄图片", uriOrPath = croppedPath), focusNextParagraph = true)
                    showInsertToast("已插入拍摄图片")
                },
                {
                    repository.cleanupCameraTempFile(camFile)
                }
            )
        } else {
            // Immediately remove cancelled/failed camera raw cache file
            repository.cleanupCameraTempFile(camFile)
        }
    }

    fun launchCameraWithTempUri() {
        val tempFile = repository.createCameraTempFile()
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", tempFile)
        pendingCameraTempFile = tempFile
        pendingCameraTempUri = uri
        takePictureLauncher.launch(uri)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCameraWithTempUri()
        } else {
            showInsertToast("未授予相机权限")
        }
    }

    val exportMdLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = ExportHelper.writeMarkdownToUri(
                    context = context,
                    uri = uri,
                    title = title,
                    markdownBody = currentSerializedMarkdown(),
                    includeTitleHeading = !isExternalMode
                )
                showInsertToast(if (ok) "已导出 .md 文件" else "导出失败")
            }
        }
    }

    val saveAsExternalMdLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        val curSession = activeExternalSession ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            scope.launch {
                val md = currentSerializedMarkdown()
                val ok = ExternalMarkdownHelper.saveAsNewDocument(context, uri, md)
                if (ok) {
                    val newName = ExternalMarkdownHelper.extractDisplayName(
                        queriedName = ExternalMarkdownHelper.queryDisplayName(context, uri),
                        uriLastSegment = uri.lastPathSegment
                    )
                    val updatedSession = curSession.copy(
                        uri = uri,
                        displayName = newName,
                        content = md,
                        isWritable = true,
                        readOnlyReason = null
                    )
                    activeExternalSession = updatedSession
                    onExternalSessionUpdated?.invoke(updatedSession)
                    val nextBaseline = buildCurrentDraftSnapshot().copy(markdownBody = md)
                    baselineSnapshot = nextBaseline
                    undoStack.clear()
                    redoStack.clear()
                    liveSelectionLength = 0
                    if (viewMode == NoteViewMode.EDIT) {
                        viewMode = NoteViewMode.READ_ONLY
                    }
                    showInsertToast("已另存为「$newName」")
                } else {
                    showInsertToast("另存为失败，请重试")
                }
            }
        }
    }

    val exportZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = ExportHelper.writeMarkdownZipToUri(
                    context = context,
                    uri = uri,
                    title = title,
                    markdownBody = currentSerializedMarkdown(),
                    includeTitleHeading = !isExternalMode
                )
                showInsertToast(if (ok) "已导出笔记压缩包" else "导出失败")
            }
        }
    }

    val exportHtmlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/html")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = ExportHelper.writeHtmlToUri(
                    context = context,
                    uri = uri,
                    title = title,
                    markdownBody = currentSerializedMarkdown(),
                    includeTitleHeading = !isExternalMode,
                    imageResolutionContext = imageResolutionContext
                )
                showInsertToast(if (ok) "已导出 HTML 文档" else "导出失败")
            }
        }
    }

    val authorizeImageTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
            }
            DocumentTreeIndexCache.invalidate(treeUri)
            onAddAuthorizedImageTreeUri?.invoke(treeUri.toString())
            imageReloadNonce++
            showInsertToast("已授权图片目录：${RelativeImageResolver.formatTreeUriDisplayName(treeUri.toString())}")
        }
    }

    fun applyInlineWrap(prefix: String, suffix: String, placeholderWord: String) {
        if (!isEditMode || isSourceMode) return
        val targetIdx = blocks.indexOfFirst { it.id == focusedBlockId }.takeIf { it >= 0 }
            ?: blocks.indexOfLast { it.editableTextOrNull() != null }.takeIf { it >= 0 }
            ?: return

        pushUndoSnapshot()
        val blk = blocks[targetIdx]
        val raw = if (blk.id == focusedBlockId) activeFieldHolder.value.text else blk.editableTextOrNull().orEmpty()
        val sel = if (blk.id == focusedBlockId) activeFieldHolder.value.selection else TextRange(raw.length)
        val minSel = minOf(sel.start, sel.end).coerceIn(0, raw.length)
        val maxSel = maxOf(sel.start, sel.end).coerceIn(0, raw.length)

        val selectedSub = if (minSel < maxSel) raw.substring(minSel, maxSel) else placeholderWord
        val updatedText = raw.substring(0, minSel) + prefix + selectedSub + suffix + raw.substring(maxSel)
        val newCursor = minSel + prefix.length + selectedSub.length

        blocks[targetIdx] = blk.withUpdatedText(updatedText)
        focusedBlockId = blk.id
        activeFieldHolder.value = TextFieldValue(updatedText, TextRange(minSel + prefix.length, newCursor))
        pendingFocusBlockId = blk.id
        pendingCursorPosition = newCursor
        focusRequestNonce++
    }

    fun convertFocusedBlockStructural(converter: (String) -> EditorBlock) {
        if (!isEditMode || isSourceMode) return
        pushUndoSnapshot()
        val idx = blocks.indexOfFirst { it.id == focusedBlockId }.takeIf { it >= 0 } ?: blocks.lastIndex
        val current = blocks.getOrNull(idx)
        val existingText = current?.editableTextOrNull()
        if (current != null && existingText != null) {
            val converted = converter(existingText)
            blocks[idx] = converted
            requestBlockFocus(converted.id, existingText.length)
        } else {
            val created = converter("")
            insertBlockAfterFocused(created)
            requestBlockFocus(created.id, 0)
        }
    }

    val currentNotebook = notebooks.find { it.id == currentNotebookId } ?: notebooks.firstOrNull()

    // Sync external updates (from background pull, conflict merge, or history snapshot restore) when in Read-Only mode
    LaunchedEffect(noteMeta.id, noteMeta.updatedAt, noteMeta.title, isEditMode, isExternalMode) {
        if (isExternalMode) return@LaunchedEffect
        if (!isEditMode) {
            val diskMd = withContext(Dispatchers.IO) { repository.readNoteMarkdown(noteMeta) }
            if (diskMd != currentSerializedMarkdown() || noteMeta.title != title || noteMeta.notebookId != currentNotebookId || noteMeta.tagIds != currentTagIds.toList()) {
                title = noteMeta.title
                currentNotebookId = noteMeta.notebookId
                currentTagIds.clear()
                currentTagIds.addAll(noteMeta.tagIds)
                sourceFieldValue = TextFieldValue(diskMd)
                replaceBlocksFromMarkdown(diskMd)
                baselineSnapshot = NoteSnapshot(
                    title = noteMeta.title,
                    markdownBody = diskMd,
                    notebookId = noteMeta.notebookId,
                    tagIds = noteMeta.tagIds
                )
            }
        }
    }

    // Debounced word count via snapshotFlow: avoids synchronous full-document Markdown serialization
    // on every keystroke or focus change! (Drafts are NEVER auto-uploaded before clicking "完成".)
    var liveWordCount by remember(noteMeta.id) {
        mutableIntStateOf(MistNoteRepository.computeWordCount(if (isExternalMode) "" else noteMeta.title, initialMarkdown))
    }
    LaunchedEffect(noteMeta.id) {
        snapshotFlow {
            Triple(if (isExternalMode) "" else title, isSourceMode, if (isSourceMode) sourceFieldValue.text else blocks.toList())
        }.collectLatest { (t, srcMode, content) ->
            delay(220L)
            val md = if (srcMode) content as String else MarkdownCodec.serialize(blocks)
            liveWordCount = MistNoteRepository.computeWordCount(t, md)
        }
    }

    // Live Search Evaluation (supports Read & Edit modes, Live & Source modes, Case-Sensitivity & Regex!)
    val searchOptions = remember(searchCaseSensitive, searchUseRegex) {
        NoteSearchOptions(caseSensitive = searchCaseSensitive, useRegex = searchUseRegex)
    }
    val searchEvaluation = remember(showFindReplaceBar, findQuery, searchOptions, isSourceMode, sourceFieldValue.text, blocks.toList()) {
        if (!showFindReplaceBar || findQuery.isEmpty()) {
            NoteSearchEngine.searchPlainText("", "", searchOptions)
        } else if (isSourceMode && isEditMode) {
            NoteSearchEngine.searchPlainText(sourceFieldValue.text, findQuery, searchOptions)
        } else {
            NoteSearchEngine.searchBlocks(blocks.toList(), findQuery, searchOptions)
        }
    }
    val activeSearchMatch = remember(searchEvaluation.matches, activeSearchMatchIdx) {
        if (searchEvaluation.matches.isEmpty()) {
            null
        } else {
            searchEvaluation.matches[activeSearchMatchIdx.coerceIn(0, searchEvaluation.matches.lastIndex)]
        }
    }

    fun jumpToSearchMatch(index: Int) {
        val matches = searchEvaluation.matches
        if (matches.isEmpty()) return
        val wrapped = ((index % matches.size) + matches.size) % matches.size
        activeSearchMatchIdx = wrapped
        val match = matches[wrapped]
        if (isSourceMode && isEditMode) {
            val safeStart = match.start.coerceIn(0, sourceFieldValue.text.length)
            val safeEnd = match.endExclusive.coerceIn(safeStart, sourceFieldValue.text.length)
            sourceFieldValue = sourceFieldValue.copy(selection = TextRange(safeStart, safeEnd))
        } else {
            scope.launch {
                listState.animateScrollToItem((match.blockIndex + 1).coerceAtLeast(0))
            }
        }
    }

    LaunchedEffect(showFindReplaceBar, findQuery, searchOptions, searchEvaluation.matches.size) {
        if (showFindReplaceBar && searchEvaluation.matches.isNotEmpty()) {
            val clamped = activeSearchMatchIdx.coerceIn(0, searchEvaluation.matches.lastIndex)
            activeSearchMatchIdx = clamped
            val match = searchEvaluation.matches[clamped]
            if (!isSourceMode || !isEditMode) {
                listState.animateScrollToItem((match.blockIndex + 1).coerceAtLeast(0))
            }
        } else {
            activeSearchMatchIdx = 0
        }
    }

    fun openConflictResolution() {
        if (webDavSettings.advancedBlockMergeEnabled) {
            onOpenConflictMerge(noteMeta.id)
        } else {
            showSimpleConflictDialog = true
        }
    }

    fun triggerManualSync() {
        if (isExternalMode) return
        if (noteMeta.cloudMissingOnLastSync) {
            showCloudMissingDialog = true
            return
        }
        if (noteMeta.hasSyncConflict) {
            openConflictResolution()
            return
        }
        if (isEditMode) {
            if (isSourceMode) {
                replaceBlocksFromMarkdown(sourceFieldValue.text)
                isSourceMode = false
            }
            val committed = buildCurrentDraftSnapshot()
            if (committed != baselineSnapshot) {
                onCommitSaveSnapshot(committed)
                baselineSnapshot = committed
            }
        }
        val liveMeta = noteMeta.copy(notebookId = currentNotebookId)
        val cfg = WebDavSyncManager.resolveNoteConfig(liveMeta, notebooks, webDavConfigs)
        if (cfg == null) {
            showManualSyncTargetDialog = true
        } else {
            scope.launch {
                showInsertToast("正在同步至 ${cfg.name}…")
                val res = syncManager.syncNoteInRepo(noteMeta.id, isManual = true)
                showInsertToast(res.message)
            }
        }
    }

    fun deleteActiveSelectedText() {
        if (!isEditMode) return
        if (isSourceMode) {
            val sel = sourceFieldValue.selection
            if (sel.collapsed) return
            val txt = sourceFieldValue.text
            val minSel = minOf(sel.start, sel.end).coerceIn(0, txt.length)
            val maxSel = maxOf(sel.start, sel.end).coerceIn(minSel, txt.length)
            if (maxSel <= minSel) return
            pushUndoSnapshot()
            val updated = txt.substring(0, minSel) + txt.substring(maxSel)
            sourceFieldValue = TextFieldValue(updated, TextRange(minSel))
            showInsertToast("已删除所选 ${maxSel - minSel} 字")
        } else if (isTitleFocused) {
            val sel = titleFieldValue.selection
            if (sel.collapsed) return
            val txt = titleFieldValue.text
            val minSel = minOf(sel.start, sel.end).coerceIn(0, txt.length)
            val maxSel = maxOf(sel.start, sel.end).coerceIn(minSel, txt.length)
            if (maxSel <= minSel) return
            pushUndoSnapshot()
            val updated = txt.substring(0, minSel) + txt.substring(maxSel)
            title = updated
            titleFieldValue = TextFieldValue(updated, TextRange(minSel))
            liveSelectionLength = 0
            showInsertToast("已删除所选 ${maxSel - minSel} 字")
        } else {
            val targetId = focusedBlockId ?: return
            val idx = blocks.indexOfFirst { it.id == targetId }
            if (idx < 0) return
            val tfv = activeFieldHolder.value
            val sel = tfv.selection
            if (sel.collapsed) return
            val txt = tfv.text
            val minSel = minOf(sel.start, sel.end).coerceIn(0, txt.length)
            val maxSel = maxOf(sel.start, sel.end).coerceIn(minSel, txt.length)
            if (maxSel <= minSel) return
            pushUndoSnapshot()
            val updated = txt.substring(0, minSel) + txt.substring(maxSel)
            blocks[idx] = blocks[idx].withUpdatedText(updated)
            requestBlockFocus(targetId, minSel)
            liveSelectionLength = 0
            showInsertToast("已删除所选 ${maxSel - minSel} 字")
        }
    }

    val formattedDate = remember(noteMeta.updatedAt) {
        SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault()).format(Date(noteMeta.updatedAt))
    }

    // Derived lightweight snapshots so unfocused blocks NEVER subscribe to the entire SnapshotStateList
    val outlineItems by remember {
        derivedStateOf { OutlineBuilder.buildDocumentOutline(if (isExternalMode) "" else title, blocks) }
    }
    val tocHeadings by remember {
        derivedStateOf {
            outlineItems.map { EditorBlock.Heading(id = it.id, level = it.level, text = it.title) }
        }
    }
    val isSingleBlock by remember { derivedStateOf { blocks.size == 1 } }
    val focusedBlockObj by remember { derivedStateOf { blocks.find { it.id == focusedBlockId } } }
    val activeHeadingLv = (focusedBlockObj as? EditorBlock.Heading)?.level
    val isBulletFocused = (focusedBlockObj as? EditorBlock.ListItem)?.kind == ListKind.BULLET
    val isTaskFocused = (focusedBlockObj as? EditorBlock.ListItem)?.kind == ListKind.TASK
    val isQuoteFocused = focusedBlockObj is EditorBlock.Quote

    // Remembered @Stable callback dispatcher so every LazyColumn item keeps stable references across focus switches!
    val blockCallbacks = remember(noteMeta.id, autoContinueListOnEnter) {
        EditorBlockCallbacks(
            onEnterEditFromReadOnly = { blockId -> enterEditModeAtBlock(blockId) },
            onConsumePendingFocus = { blockId ->
                if (pendingFocusBlockId == blockId) {
                    pendingFocusBlockId = null
                    pendingCursorPosition = null
                }
            },
            onFocusBlockAt = { blockId, cursorIndex ->
                if (viewMode == NoteViewMode.EDIT) {
                    activeTableBlockId = null
                    activeCodeBlockId = null
                    requestBlockFocus(blockId, cursorIndex)
                }
            },
            onTryPaste = { blockId, previousText, newText ->
                val liveIdx = blocks.indexOfFirst { it.id == blockId }
                if (liveIdx < 0 || focusedBlockId != blockId) {
                    false
                } else {
                    val pasteRes = LivePasteController.tryApplyPaste(
                        currentBlocks = blocks,
                        index = liveIdx,
                        previousText = previousText,
                        newText = newText
                    )
                    if (pasteRes != null) {
                        pushUndoSnapshot()
                        blocks.clear()
                        blocks.addAll(pasteRes.blocks)
                        requestBlockFocus(pasteRes.focusBlockId, pasteRes.cursorIndex)
                        true
                    } else {
                        false
                    }
                }
            },
            onEnterPressed = { blockId, nlIdx, before, after ->
                val liveIdx = blocks.indexOfFirst { it.id == blockId }
                if (liveIdx < 0 || focusedBlockId != blockId) return@EditorBlockCallbacks
                pushUndoSnapshot()
                val res = BlockEnterController.applyEnter(
                    currentBlocks = blocks,
                    index = liveIdx,
                    nlIdx = nlIdx,
                    before = before,
                    after = after,
                    autoContinueListOnEnter = autoContinueListOnEnter
                )
                blocks.clear()
                blocks.addAll(res.blocks)
                requestBlockFocus(res.focusBlockId, res.cursorIndex)
            },
            onTextFieldValueChanged = { blockId, tfv ->
                lastMathEditedBlockId = null
                activeFieldHolder.value = tfv
                liveSelectionLength = abs(tfv.selection.end - tfv.selection.start)
                val liveIdx = blocks.indexOfFirst { it.id == blockId }
                if (liveIdx >= 0) {
                    handleLiveBlockTextUpdate(
                        index = liveIdx,
                        block = blocks[liveIdx],
                        tfv = tfv,
                        blocks = blocks,
                        pushUndo = ::pushUndoSnapshot,
                        onFocusTarget = ::requestBlockFocus,
                        onTriggerDisplayMath = { mathBlockId ->
                            mathEditRequest = MathEditRequest.EditDisplayBlock(mathBlockId, "")
                        }
                    )
                }
            },
            onBackspaceAtStart = { blockId ->
                val liveIdx = blocks.indexOfFirst { it.id == blockId }
                if (liveIdx >= 0) {
                    handleBackspaceAtStart(
                        index = liveIdx,
                        block = blocks[liveIdx],
                        blocks = blocks,
                        pushUndo = ::pushUndoSnapshot,
                        onFocusTarget = ::requestBlockFocus
                    )
                }
            },
            onUpdateBlockDirect = { blockId, updated ->
                if (viewMode == NoteViewMode.EDIT) {
                    pushUndoSnapshot()
                    val liveIdx = blocks.indexOfFirst { it.id == blockId }
                    if (liveIdx in blocks.indices) blocks[liveIdx] = updated
                }
            },
            onToggleTaskChecked = { blockId, checked ->
                val liveIdx = blocks.indexOfFirst { it.id == blockId }
                val li = blocks.getOrNull(liveIdx) as? EditorBlock.ListItem
                if (li != null && li.kind == ListKind.TASK) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (viewMode == NoteViewMode.EDIT) {
                        pushUndoSnapshot()
                        blocks[liveIdx] = li.copy(checked = checked)
                    } else {
                        if (isExternalMode) {
                            val session = activeExternalSession
                            if (session == null || !session.isWritable) {
                                showInsertToast("只读文件无法直接保存勾选，可进入编辑后另存为或导入书架")
                            } else {
                                val prev = li
                                blocks[liveIdx] = li.copy(checked = checked)
                                val committed = buildCurrentDraftSnapshot()
                                scope.launch {
                                    when (val res = ExternalMarkdownHelper.saveInPlace(context, session.uri, committed.markdownBody)) {
                                        ExternalSaveResult.Success -> {
                                            baselineSnapshot = committed
                                        }
                                        is ExternalSaveResult.ReadOnlyFallback -> {
                                            val stillIdx = blocks.indexOfFirst { it.id == blockId }
                                            if (stillIdx in blocks.indices) blocks[stillIdx] = prev
                                            val downgraded = session.copy(isWritable = false, readOnlyReason = res.message)
                                            activeExternalSession = downgraded
                                            onExternalSessionUpdated?.invoke(downgraded)
                                            showInsertToast("来源文件为只读，无法直接修改")
                                        }
                                        is ExternalSaveResult.Error -> {
                                            val stillIdx = blocks.indexOfFirst { it.id == blockId }
                                            if (stillIdx in blocks.indices) blocks[stillIdx] = prev
                                            showInsertToast(res.message)
                                        }
                                    }
                                }
                            }
                        } else {
                            blocks[liveIdx] = li.copy(checked = checked)
                            val committed = buildCurrentDraftSnapshot()
                            onCommitSaveSnapshot(committed)
                            baselineSnapshot = committed
                            syncManager.scheduleDebouncedAutoSync(noteMeta.id)
                        }
                    }
                }
            },
            onDeleteBlock = { blockId ->
                if (viewMode == NoteViewMode.EDIT) {
                    pushUndoSnapshot()
                    val liveIdx = blocks.indexOfFirst { it.id == blockId }
                    if (blocks.size > 1 && liveIdx in blocks.indices) {
                        blocks.removeAt(liveIdx)
                    } else if (liveIdx in blocks.indices) {
                        blocks[liveIdx] = EditorBlock.Paragraph()
                    }
                }
            },
            onOpenDisplayMathEditor = { blockId, currentLatex ->
                if (viewMode == NoteViewMode.EDIT) {
                    lastMathEditedBlockId = blockId
                    mathEditRequest = MathEditRequest.EditDisplayBlock(blockId, currentLatex)
                }
            },
            onOpenInlineMathEditor = { blockId, range, latex ->
                if (viewMode == NoteViewMode.EDIT) {
                    lastMathEditedBlockId = blockId
                    mathEditRequest = MathEditRequest.EditInlineSpan(blockId, range, latex)
                }
            },
            onSelectTable = { blockId ->
                if (viewMode == NoteViewMode.EDIT) {
                    focusedBlockId = null
                    activeCodeBlockId = null
                    isTitleFocused = false
                    liveSelectionLength = 0
                    activeTableBlockId = blockId
                }
            },
            onSelectCodeBlock = { blockId ->
                if (viewMode == NoteViewMode.EDIT) {
                    focusedBlockId = null
                    activeTableBlockId = null
                    isTitleFocused = false
                    liveSelectionLength = 0
                    activeCodeBlockId = blockId
                }
            },
            onJumpToHeading = { targetBlockId ->
                if (targetBlockId == OutlineBuilder.DOC_TITLE_OUTLINE_ID) {
                    scope.launch { listState.animateScrollToItem(0) }
                } else {
                    val targetIdx = blocks.indexOfFirst { it.id == targetBlockId }
                    if (targetIdx >= 0) {
                        scope.launch { listState.animateScrollToItem(targetIdx + 1) }
                    }
                }
            },
            onPreviewImage = { path -> previewImagePath = path },
            onPreviewMermaid = { code ->
                dismissSoftKeyboardForOverlay()
                previewMermaidCode = code
            },
            onCopyCode = { code ->
                context.getSystemService(ClipboardManager::class.java)
                    ?.setPrimaryClip(ClipData.newPlainText("Code", code))
                showInsertToast("代码已复制")
            },
            onReportCursorBounds = { blockId, topY, bottomY, shouldNudge ->
                cursorTracker.update(blockId, topY, bottomY)
                if (shouldNudge) {
                    cursorNudgeSignal.tryEmit(Unit)
                }
            }
        )
    }

    // Smooth synchronized contentPadding transition between EDIT and READ_ONLY modes
    val animatedContentTopPadding by animateDpAsState(
        targetValue = if (isEditMode) 74.dp else 66.dp,
        animationSpec = MistMotion.smoothSpring(),
        label = "editorContentTopPadding"
    )
    val animatedContentBottomPadding by animateDpAsState(
        targetValue = if (isEditMode) 230.dp else 72.dp,
        animationSpec = MistMotion.smoothSpring(),
        label = "editorContentBottomPadding"
    )
    val editorScrollScrimProgress by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) {
                1f
            } else {
                (listState.firstVisibleItemScrollOffset / 96f).coerceIn(0f, 1f)
            }
        }
    }
    val animatedEditorTopMaskAlpha by animateFloatAsState(
        targetValue = if (isSourceMode && isEditMode) 0.90f else editorScrollScrimProgress * 0.88f,
        animationSpec = MistMotion.snappySpring(),
        label = "editorTopMaskAlpha"
    )

    Scaffold(
        containerColor = if (hasGlobalBackground) Color.Transparent else MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) { innerPadding ->
        val statusBarTop = innerPadding.calculateTopPadding()
        val navBarBottom = innerPadding.calculateBottomPadding()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) {
                        rootBoxTopY = coords.boundsInWindow().top
                    }
                }
        ) {
            if (animatedEditorTopMaskAlpha > 0.01f) {
                val maskColor = lerp(
                    MaterialTheme.colorScheme.background,
                    MaterialTheme.colorScheme.surfaceContainer,
                    0.75f
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .zIndex(15f)
                        .fillMaxWidth()
                        .height(statusBarTop + 86.dp)
                        .background(
                            Brush.verticalGradient(
                                0.00f to maskColor.copy(alpha = animatedEditorTopMaskAlpha),
                                0.58f to maskColor.copy(alpha = animatedEditorTopMaskAlpha * 0.82f),
                                0.82f to maskColor.copy(alpha = animatedEditorTopMaskAlpha * 0.36f),
                                1.00f to Color.Transparent
                            )
                        )
                )
            }
            AnimatedContent(
                targetState = isSourceMode && isEditMode,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "editorModeSwitch"
            ) { sourceActive ->
                if (sourceActive) {
                    val isDark = MaterialTheme.colorScheme.background.luminanceApprox() < 0.35f
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .padding(top = 74.dp, start = 20.dp, end = 20.dp)
                            .imePadding()
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.padding(bottom = 10.dp)
                        ) {
                            Text(
                                text = "Markdown 源码模式 · 点击右上角「完成」保存并回到阅读视图",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .onGloballyPositioned { coords ->
                                    if (coords.isAttached) {
                                        sourceViewportTopY = coords.boundsInWindow().top
                                    }
                                }
                                .verticalScroll(sourceScrollState)
                                .padding(top = 6.dp, bottom = 240.dp)
                        ) {
                            BasicTextField(
                                value = sourceFieldValue,
                                onValueChange = { sourceFieldValue = it },
                                textStyle = TextStyle(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 15.sp,
                                    lineHeight = 23.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                visualTransformation = remember(isDark) { CodeSyntaxHighlighter.visualTransformation(isDark) },
                                onTextLayout = { layout ->
                                    sourceTextLayout = layout
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 360.dp)
                                    .onGloballyPositioned { coords ->
                                        sourceFieldCoords = if (coords.isAttached) coords else null
                                    }
                            )
                        }
                    }
                } else {
                    fun resolveCrossTarget(yInBox: Float, clampToNearest: Boolean): Int? {
                        val layoutInfo = listState.layoutInfo
                        val visible = layoutInfo.visibleItemsInfo.map { item ->
                            VisibleListItemBounds(index = item.index, offsetPx = item.offset, sizePx = item.size)
                        }
                        val liveContainer = lazyContainerCoords?.takeIf { it.isAttached }
                        val pointerYInWindow = liveContainer?.localToWindow(Offset(0f, yInBox))?.y ?: (lazyColumnTopY + yInBox)
                        val liveTitleBounds = titleBoxCoords?.takeIf { it.isAttached }?.boundsInWindow()
                        val liveTitleTop = liveTitleBounds?.top ?: titleTopInWindow
                        val liveTitleBottom = liveTitleBounds?.bottom ?: titleBottomInWindow
                        return CrossBlockSelectionHelper.resolveBlockSelectionTargetAtY(
                            pointerYInContainer = yInBox,
                            pointerYInWindow = pointerYInWindow,
                            beforeContentPaddingPx = layoutInfo.beforeContentPadding,
                            visibleItems = visible,
                            bodyBlockCount = blocks.size,
                            hasTitle = !isExternalMode && title.isNotBlank(),
                            titleTopInWindow = liveTitleTop,
                            titleBottomInWindow = liveTitleBottom,
                            clampToNearest = clampToNearest
                        )
                    }

                    fun resolveCrossReorderSlot(yInBox: Float): Int? {
                        val layoutInfo = listState.layoutInfo
                        val visible = layoutInfo.visibleItemsInfo.map { item ->
                            VisibleListItemBounds(index = item.index, offsetPx = item.offset, sizePx = item.size)
                        }
                        return CrossBlockSelectionHelper.resolveDragInsertSlotAtY(
                            pointerYInContainer = yInBox,
                            beforeContentPaddingPx = layoutInfo.beforeContentPadding,
                            visibleItems = visible,
                            bodyBlockCount = blocks.size
                        )
                    }

                    LaunchedEffect(crossDragAutoScrollSpeed != 0f) {
                        if (crossDragAutoScrollSpeed == 0f) return@LaunchedEffect
                        while (crossDragAutoScrollSpeed != 0f && crossBlockSelection != null) {
                            withFrameNanos { }
                            val speed = crossDragAutoScrollSpeed
                            if (speed != 0f) {
                                listState.scrollBy(speed)
                                val y = crossDragLatestListY
                                if (!y.isNaN()) {
                                    if (isCrossDraggingReorder) {
                                        val nextSlot = resolveCrossReorderSlot(y)
                                        if (nextSlot != null && nextSlot != crossReorderTargetSlot) {
                                            crossReorderTargetSlot = nextSlot
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    } else {
                                        val hit = resolveCrossTarget(y, clampToNearest = true)
                                        val cur = crossBlockSelection
                                        val anchor = cur?.dragAnchorIndex
                                        if (hit != null && cur != null && anchor != null && hit != cur.dragFocusIndex) {
                                            crossBlockSelection = CrossBlockSelectionHelper.withDragSweep(crossDragBaseIndices, anchor, hit)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    val isCrossSelectActive = isEditMode && !isSourceMode && crossBlockSelection != null
                    val currentCrossSelectionState = rememberUpdatedState(crossBlockSelection)

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .imePadding()
                            .onGloballyPositioned { coords ->
                                lazyContainerCoords = if (coords.isAttached) coords else null
                                if (coords.isAttached) {
                                    lazyColumnTopY = coords.boundsInWindow().top
                                    lazyListHeightPx = coords.size.height.toFloat()
                                }
                            }
                            .pointerInput(isCrossSelectActive) {
                                // Zero pointer interception in normal edit mode:
                                // Only listen for hold-and-drag multi-block sweep AFTER explicit cross-block mode is active!
                                if (!isCrossSelectActive) return@pointerInput
                                val edgeThresholdPx = with(density) { 64.dp.toPx() }
                                val maxScrollSpeedPx = with(density) { 10.dp.toPx() }
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                    val hitIdx = resolveCrossTarget(down.position.y, clampToNearest = false) ?: return@awaitEachGesture
                                    val touchSlop = viewConfiguration.touchSlop
                                    val downPos = down.position
                                    val cancelledBeforeLongPress = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                        while (true) {
                                            val ev = awaitPointerEvent(PointerEventPass.Initial)
                                            val change = ev.changes.firstOrNull { it.id == down.id } ?: ev.changes.firstOrNull()
                                            if (change == null || !change.pressed) {
                                                return@withTimeoutOrNull true
                                            }
                                            if ((change.position - downPos).getDistance() > touchSlop) {
                                                return@withTimeoutOrNull true
                                            }
                                        }
                                        @Suppress("UNREACHABLE_CODE")
                                        false
                                    }
                                    if (cancelledBeforeLongPress == true) {
                                        return@awaitEachGesture
                                    }

                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    val base = currentCrossSelectionState.value?.selectedIndices ?: emptySet()
                                    val isDragReorder = hitIdx >= 0 && hitIdx in base

                                    if (isDragReorder) {
                                        isCrossDraggingReorder = true
                                        crossDragLatestListY = down.position.y
                                        crossReorderPointerY = down.position.y
                                        crossReorderTargetSlot = resolveCrossReorderSlot(down.position.y)
                                        var completedNormally = false
                                        try {
                                            while (true) {
                                                val ev = awaitPointerEvent(PointerEventPass.Initial)
                                                ev.changes.forEach { it.consume() }
                                                val change = ev.changes.firstOrNull { it.id == down.id } ?: ev.changes.firstOrNull()
                                                if (change == null || !change.pressed) {
                                                    completedNormally = true
                                                    break
                                                }

                                                val posY = change.position.y
                                                crossDragLatestListY = posY
                                                crossReorderPointerY = posY
                                                val nextSlot = resolveCrossReorderSlot(posY)
                                                if (nextSlot != null && nextSlot != crossReorderTargetSlot) {
                                                    crossReorderTargetSlot = nextSlot
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }

                                                val topScrollZoneEnd = maxOf(
                                                    edgeThresholdPx,
                                                    listState.layoutInfo.beforeContentPadding.toFloat()
                                                )
                                                val bottomScrollZoneStart = (lazyListHeightPx - edgeThresholdPx).coerceAtMost(
                                                    if (bottomIslandTopY > lazyColumnTopY) bottomIslandTopY - lazyColumnTopY else lazyListHeightPx
                                                )
                                                crossDragAutoScrollSpeed = when {
                                                    posY < topScrollZoneEnd && lazyListHeightPx > 0f && topScrollZoneEnd > 0f -> {
                                                        val ratio = ((topScrollZoneEnd - posY) / topScrollZoneEnd).coerceIn(0.15f, 1f)
                                                        -maxScrollSpeedPx * ratio
                                                    }
                                                    lazyListHeightPx > 0f && posY > bottomScrollZoneStart && (lazyListHeightPx - bottomScrollZoneStart) > 0f -> {
                                                        val denom = (lazyListHeightPx - bottomScrollZoneStart).coerceAtLeast(1f)
                                                        val ratio = ((posY - bottomScrollZoneStart) / denom).coerceIn(0.15f, 1f)
                                                        maxScrollSpeedPx * ratio
                                                    }
                                                    else -> 0f
                                                }
                                            }
                                        } finally {
                                            if (completedNormally) {
                                                val sel = currentCrossSelectionState.value
                                                val slot = crossReorderTargetSlot
                                                if (sel != null && slot != null) {
                                                    val res = CrossBlockSelectionHelper.moveSelectedBlocks(
                                                        blocks = blocks.toList(),
                                                        selection = sel,
                                                        targetSlot = slot
                                                    )
                                                    if (res.moved) {
                                                        pushUndoSnapshot()
                                                        blocks.clear()
                                                        blocks.addAll(res.blocks)
                                                        crossBlockSelection = res.newSelection
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    }
                                                }
                                            }
                                            isCrossDraggingReorder = false
                                            crossReorderTargetSlot = null
                                            crossReorderPointerY = Float.NaN
                                            crossDragAutoScrollSpeed = 0f
                                            crossDragLatestListY = Float.NaN
                                        }
                                    } else {
                                        crossDragBaseIndices = base
                                        crossBlockSelection = CrossBlockSelectionHelper.withDragSweep(base, hitIdx, hitIdx)
                                        crossDragLatestListY = down.position.y

                                        try {
                                            while (true) {
                                                val ev = awaitPointerEvent(PointerEventPass.Initial)
                                                ev.changes.forEach { it.consume() }
                                                val change = ev.changes.firstOrNull { it.id == down.id } ?: ev.changes.firstOrNull()
                                                if (change == null || !change.pressed) break

                                                val posY = change.position.y
                                                crossDragLatestListY = posY
                                                val nextHit = resolveCrossTarget(posY, clampToNearest = true)
                                                val curSel = crossBlockSelection
                                                val anchor = curSel?.dragAnchorIndex
                                                if (nextHit != null && curSel != null && anchor != null && nextHit != curSel.dragFocusIndex) {
                                                    crossBlockSelection = CrossBlockSelectionHelper.withDragSweep(crossDragBaseIndices, anchor, nextHit)
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }

                                                val topScrollZoneEnd = maxOf(
                                                    edgeThresholdPx,
                                                    listState.layoutInfo.beforeContentPadding.toFloat()
                                                )
                                                val bottomScrollZoneStart = (lazyListHeightPx - edgeThresholdPx).coerceAtMost(
                                                    if (bottomIslandTopY > lazyColumnTopY) bottomIslandTopY - lazyColumnTopY else lazyListHeightPx
                                                )
                                                crossDragAutoScrollSpeed = when {
                                                    posY < topScrollZoneEnd && lazyListHeightPx > 0f && topScrollZoneEnd > 0f -> {
                                                        val ratio = ((topScrollZoneEnd - posY) / topScrollZoneEnd).coerceIn(0.15f, 1f)
                                                        -maxScrollSpeedPx * ratio
                                                    }
                                                    lazyListHeightPx > 0f && posY > bottomScrollZoneStart && (lazyListHeightPx - bottomScrollZoneStart) > 0f -> {
                                                        val denom = (lazyListHeightPx - bottomScrollZoneStart).coerceAtLeast(1f)
                                                        val ratio = ((posY - bottomScrollZoneStart) / denom).coerceIn(0.15f, 1f)
                                                        maxScrollSpeedPx * ratio
                                                    }
                                                    else -> 0f
                                                }
                                            }
                                        } finally {
                                            crossDragAutoScrollSpeed = 0f
                                            crossDragLatestListY = Float.NaN
                                            crossDragBaseIndices = emptySet()
                                            crossBlockSelection = crossBlockSelection?.copy(dragAnchorIndex = null, dragFocusIndex = null)
                                        }
                                    }
                                }
                            }
                    ) {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(
                            start = 22.dp,
                            end = 22.dp,
                            top = statusBarTop + animatedContentTopPadding,
                            bottom = navBarBottom + animatedContentBottomPadding
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        // Header Metadata + Multi-Tags + Note Title (or lightweight External File Header)
                        item(key = "header_meta_and_title") {
                            if (isExternalMode) {
                                val extSession = activeExternalSession
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.85f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                        ) {
                                            Text(
                                                text = extSession?.displayName ?: "外部文档.md",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Surface(
                                                shape = CircleShape,
                                                color = if (extSession?.isWritable == true) {
                                                    MaterialTheme.colorScheme.primaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.secondaryContainer
                                                }
                                            ) {
                                                Text(
                                                    text = if (extSession?.isWritable == true) "可原位保存" else "只读",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Medium,
                                                    color = if (extSession?.isWritable == true) {
                                                        MaterialTheme.colorScheme.onPrimaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.onSecondaryContainer
                                                    },
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                            Text(
                                                text = "$liveWordCount 字",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = if (isEditMode) Modifier.clickable { showWordStatsDialog = true } else Modifier
                                            )
                                        }
                                    }
                                    if (extSession != null && !extSession.isWritable) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = extSession.readOnlyReason ?: "只读来源文件：编辑后可「另存为 .md」或「导入到书架」",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                    val needsImageTreeGuide = extSession != null &&
                                        imageResolutionContext.mdFileDir == null &&
                                        imageResolutionContext.matchedTreeUri == null &&
                                        blocks.any { blk ->
                                            blk is EditorBlock.Image &&
                                                !RelativeImageResolver.isRemoteOrSpecialUri(blk.uriOrPath) &&
                                                !blk.uriOrPath.lowercase().startsWith("content://") &&
                                                !blk.uriOrPath.lowercase().startsWith("file://") &&
                                                !blk.uriOrPath.startsWith("/")
                                        }
                                    if (needsImageTreeGuide && onAddAuthorizedImageTreeUri != null) {
                                        Surface(
                                            onClick = { authorizeImageTreeLauncher.launch(null) },
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                            ) {
                                                Icon(
                                                    imageVector = MistIcons.ImageGallery,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = "检测到相对路径图片，点此授权图片所在目录",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Medium,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(bottom = 8.dp)
                                ) {
                                    Text(
                                        text = formattedDate,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "  |  ",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.outlineVariant
                                    )
                                    Surface(
                                        onClick = { if (isEditMode) showNotebookSwitchDialog = true },
                                        enabled = isEditMode,
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f)
                                    ) {
                                        Text(
                                            text = currentNotebook?.name ?: "默认分册",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                    Text(
                                        text = "  ·  $liveWordCount 字",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = if (isEditMode) Modifier.clickable { showWordStatsDialog = true } else Modifier
                                    )
                                    if (noteMeta.cloudMissingOnLastSync) {
                                        Spacer(Modifier.width(8.dp))
                                        Surface(
                                            onClick = { showCloudMissingDialog = true },
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.error
                                        ) {
                                            Text(
                                                text = "未同步",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onError,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    } else if (noteMeta.hasSyncConflict) {
                                        Spacer(Modifier.width(8.dp))
                                        Surface(
                                            onClick = { openConflictResolution() },
                                            shape = CircleShape,
                                            color = Color(0xFFE65100)
                                        ) {
                                            Text(
                                                text = "存在冲突",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    } else if (noteSyncUi.status != SyncStatusKind.NONE) {
                                        Spacer(Modifier.width(8.dp))
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable {
                                                    val msg = noteSyncUi.message
                                                    if (!msg.isNullOrBlank()) showInsertToast(msg)
                                                }
                                                .padding(2.dp)
                                        ) {
                                            SyncStatusBadge(syncState = noteSyncUi)
                                        }
                                    }
                                }

                                // Multi-Tag Bar with Drag-and-Drop Reordering
                                NoteTagReorderBar(
                                    boundTagIds = currentTagIds,
                                    globalTags = globalTags,
                                    isEditMode = isEditMode,
                                    onUpdateOrderedTagIds = { reordered ->
                                        currentTagIds.clear()
                                        currentTagIds.addAll(reordered)
                                    },
                                    onOpenTagPicker = { showTagPickerDrawer = true },
                                    modifier = Modifier.padding(bottom = 10.dp)
                                )

                                // Title: Pure Text in Read-Only (double-tap or long-press enters Edit mode!) and in unfocused Edit mode (tap to focus, long-press to cross-select)
                                val isTitleInCrossSelection = isEditMode && !isSourceMode && crossBlockSelection?.includesTitle == true
                                val titleCrossSelAlpha by animateFloatAsState(
                                    targetValue = if (isTitleInCrossSelection) 1f else 0f,
                                    animationSpec = MistMotion.snappySpring(),
                                    label = "TitleCrossSelAlpha"
                                )
                                val titleSelBgColor = MaterialTheme.colorScheme.primaryContainer
                                val titleSelBorderColor = MaterialTheme.colorScheme.primary

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onGloballyPositioned { coords ->
                                            titleBoxCoords = if (coords.isAttached) coords else null
                                            if (coords.isAttached) {
                                                val b = coords.boundsInWindow()
                                                titleTopInWindow = b.top
                                                titleBottomInWindow = b.bottom
                                            }
                                        }
                                        .padding(bottom = 8.dp)
                                        .drawBehind {
                                            if (titleCrossSelAlpha > 0.01f) {
                                                val expandX = 8.dp.toPx()
                                                val expandY = 4.dp.toPx()
                                                val radius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                                                drawRoundRect(
                                                    color = titleSelBgColor.copy(alpha = 0.40f * titleCrossSelAlpha),
                                                    topLeft = Offset(-expandX, -expandY),
                                                    size = Size(size.width + expandX * 2f, size.height + expandY * 2f),
                                                    cornerRadius = radius
                                                )
                                                drawRoundRect(
                                                    color = titleSelBorderColor.copy(alpha = 0.72f * titleCrossSelAlpha),
                                                    topLeft = Offset(-expandX, -expandY),
                                                    size = Size(size.width + expandX * 2f, size.height + expandY * 2f),
                                                    cornerRadius = radius,
                                                    style = Stroke(width = 1.2.dp.toPx())
                                                )
                                            }
                                        }
                                ) {
                                    if (!isEditMode) {
                                        Text(
                                            text = title.ifBlank { "未命名笔记" },
                                            style = MaterialTheme.typography.headlineMedium.copy(
                                                color = if (title.isBlank()) {
                                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                },
                                                fontWeight = FontWeight.Bold
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .pointerInput(Unit) {
                                                    detectTapGestures(
                                                        onDoubleTap = { enterEditModeAtBlock(null) },
                                                        onLongPress = { enterEditModeAtBlock(null) }
                                                    )
                                                }
                                        )
                                    } else {
                                        fun pushTitleCursorBounds(shouldNudge: Boolean) {
                                            if (!isTitleFocused) return
                                            val layout = titleTextLayout ?: return
                                            val coords = titleFieldCoords?.takeIf { it.isAttached } ?: return
                                            val maxIdx = layout.layoutInput.text.length
                                            val safeOffset = titleFieldValue.selection.end.coerceIn(0, maxIdx)
                                            val cursorRect = layout.getCursorRect(safeOffset)
                                            val topY = coords.localToWindow(Offset(0f, cursorRect.top)).y
                                            val botY = coords.localToWindow(Offset(0f, cursorRect.bottom)).y
                                            cursorTracker.update(TITLE_CURSOR_BLOCK_ID, topY, botY)
                                            if (shouldNudge) {
                                                cursorNudgeSignal.tryEmit(Unit)
                                            }
                                        }
                                        LaunchedEffect(isTitleFocused, titleFieldValue.text, titleFieldValue.selection.end, titleTextLayout) {
                                            if (isTitleFocused) {
                                                pushTitleCursorBounds(shouldNudge = true)
                                            }
                                        }
                                        BasicTextField(
                                            value = titleFieldValue,
                                            onValueChange = { newVal ->
                                                if (newVal.text.contains('\n')) {
                                                    val cleaned = newVal.text.replace("\n", "")
                                                    title = cleaned
                                                    titleFieldValue = TextFieldValue(cleaned, TextRange(cleaned.length))
                                                    isTitleFocused = false
                                                    liveSelectionLength = 0
                                                    val firstEditable = blocks.firstOrNull { it.editableTextOrNull() != null }
                                                    if (firstEditable != null) {
                                                        requestBlockFocus(firstEditable.id, 0)
                                                    }
                                                } else {
                                                    titleFieldValue = newVal
                                                    title = newVal.text
                                                    liveSelectionLength = abs(newVal.selection.end - newVal.selection.start)
                                                }
                                            },
                                            textStyle = MaterialTheme.typography.headlineMedium.copy(
                                                color = MaterialTheme.colorScheme.onSurface,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                            onTextLayout = { result ->
                                                titleTextLayout = result
                                                pushTitleCursorBounds(shouldNudge = false)
                                            },
                                            decorationBox = { inner ->
                                                Box {
                                                    if (title.isEmpty()) {
                                                        Text(
                                                            text = "标题",
                                                            style = MaterialTheme.typography.headlineMedium.copy(
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.40f),
                                                                fontWeight = FontWeight.Bold
                                                            )
                                                        )
                                                    }
                                                    inner()
                                                }
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .focusRequester(titleFocusRequester)
                                                .onGloballyPositioned { coords ->
                                                    titleFieldCoords = if (coords.isAttached) coords else null
                                                    pushTitleCursorBounds(shouldNudge = false)
                                                }
                                                .onFocusChanged { st ->
                                                    isTitleFocused = st.isFocused
                                                    if (st.isFocused) {
                                                        focusedBlockId = null
                                                        activeTableBlockId = null
                                                        activeCodeBlockId = null
                                                        liveSelectionLength = abs(titleFieldValue.selection.end - titleFieldValue.selection.start)
                                                        pushTitleCursorBounds(shouldNudge = true)
                                                    } else {
                                                        liveSelectionLength = 0
                                                    }
                                                }
                                        )
                                    }

                                    if (isEditMode && !isSourceMode && crossBlockSelection != null && title.isNotBlank()) {
                                        Box(
                                            modifier = Modifier
                                                .matchParentSize()
                                                .clickable(
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = null
                                                ) {
                                                    crossBlockSelection?.let { sel ->
                                                        crossBlockSelection = CrossBlockSelectionHelper.adjustSelectionOnTap(
                                                            current = sel,
                                                            tappedIndex = CrossBlockSelectionHelper.TITLE_INDEX,
                                                            blockCount = blocks.size,
                                                            minSelectableIndex = CrossBlockSelectionHelper.TITLE_INDEX
                                                        )
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    }
                                                }
                                        )
                                    }
                                }
                            }
                            }
                        }

                        // Document Blocks (strictly isolated per-row inputs so switching focus from line i -> j
                        // ONLY recomposes rows i and j while every other row skips recomposition!)
                        itemsIndexed(
                            items = blocks,
                            key = { _, blk -> blk.id }
                        ) { blkIdx, block ->
                            val isRowFocused = isEditMode && focusedBlockId == block.id
                            val isRowPendingFocus = isEditMode && pendingFocusBlockId == block.id
                            val rowPendingCursor = if (isRowPendingFocus) pendingCursorPosition else null
                            val rowFocusNonce = if (isRowFocused || isRowPendingFocus) focusRequestNonce else 0L
                            val rowIsActiveTable = isEditMode && activeTableBlockId == block.id
                            val rowTocHeadings = if (block is EditorBlock.Toc) tocHeadings else emptyList()
                            val rowIsSingleBlock = if (block is EditorBlock.Paragraph) isSingleBlock else false
                            val isActiveSearchHit = showFindReplaceBar && activeSearchMatch?.blockId == block.id
                            val isInCrossSelection = isEditMode && !isSourceMode && crossBlockSelection?.let { blkIdx in it } == true
                            val isBeingDragReordered = isCrossDraggingReorder && isInCrossSelection
                            val crossSelProgress by animateFloatAsState(
                                targetValue = if (isInCrossSelection) 1f else 0f,
                                animationSpec = MistMotion.snappySpring(),
                                label = "BlockCrossSelAlpha"
                            )
                            val dragLiftScale by animateFloatAsState(
                                targetValue = if (isBeingDragReordered) 0.985f else 1f,
                                animationSpec = MistMotion.snappySpring(),
                                label = "BlockDragLiftScale"
                            )
                            val dragLiftAlpha by animateFloatAsState(
                                targetValue = if (isBeingDragReordered) 0.72f else 1f,
                                animationSpec = MistMotion.snappySpring(),
                                label = "BlockDragLiftAlpha"
                            )
                            val crossSelBgColor = MaterialTheme.colorScheme.primaryContainer
                            val crossSelBorderColor = MaterialTheme.colorScheme.primary

                            Box(
                                modifier = Modifier
                                    .animateItem(
                                        fadeInSpec = null,
                                        fadeOutSpec = null,
                                        placementSpec = MistMotion.smoothSpring()
                                    )
                                    .graphicsLayer {
                                        scaleX = dragLiftScale
                                        scaleY = dragLiftScale
                                        alpha = dragLiftAlpha
                                    }
                                    .drawBehind {
                                        if (crossSelProgress > 0.01f) {
                                            val expandX = 8.dp.toPx()
                                            val expandY = 4.dp.toPx()
                                            val radius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                                            drawRoundRect(
                                                color = crossSelBgColor.copy(alpha = (if (isBeingDragReordered) 0.52f else 0.40f) * crossSelProgress),
                                                topLeft = Offset(-expandX, -expandY),
                                                size = Size(size.width + expandX * 2f, size.height + expandY * 2f),
                                                cornerRadius = radius
                                            )
                                            drawRoundRect(
                                                color = crossSelBorderColor.copy(alpha = (if (isBeingDragReordered) 0.92f else 0.72f) * crossSelProgress),
                                                topLeft = Offset(-expandX, -expandY),
                                                size = Size(size.width + expandX * 2f, size.height + expandY * 2f),
                                                cornerRadius = radius,
                                                style = Stroke(width = (if (isBeingDragReordered) 2.dp else 1.2.dp).toPx())
                                            )
                                        }
                                    }
                                    .then(
                                        if (isActiveSearchHit && !isInCrossSelection) {
                                            Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f))
                                                .border(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                                                .padding(horizontal = 6.dp, vertical = 3.dp)
                                        } else {
                                            Modifier
                                        }
                                    )
                            ) {
                                RenderTyporaBlockItem(
                                    block = block,
                                    isSingleBlock = rowIsSingleBlock,
                                    tocHeadings = rowTocHeadings,
                                    isEditMode = isEditMode,
                                    isFocused = isRowFocused,
                                    pendingFocus = isRowPendingFocus,
                                    pendingCursorPos = rowPendingCursor,
                                    focusRequestNonce = rowFocusNonce,
                                    isActiveTable = rowIsActiveTable,
                                    callbacks = blockCallbacks,
                                    imageResolutionContext = imageResolutionContext,
                                    imageReloadNonce = imageReloadNonce,
                                    onRequestAuthorizeImageDir = if (onAddAuthorizedImageTreeUri != null) {
                                        { authorizeImageTreeLauncher.launch(null) }
                                    } else {
                                        null
                                    }
                                )
                                if (isEditMode && !isSourceMode && crossBlockSelection != null) {
                                    val minSelIdx = if (!isExternalMode && title.isNotBlank()) CrossBlockSelectionHelper.TITLE_INDEX else 0
                                    Box(
                                        modifier = Modifier
                                            .matchParentSize()
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null
                                            ) {
                                                crossBlockSelection?.let { sel ->
                                                    crossBlockSelection = CrossBlockSelectionHelper.adjustSelectionOnTap(
                                                        current = sel,
                                                        tappedIndex = blkIdx,
                                                        blockCount = blocks.size,
                                                        minSelectableIndex = minSelIdx
                                                    )
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                            }
                                    )
                                }
                            }
                        }

                        // Intentional Content Zone below blocks:
                        // - In READ_ONLY mode: Double-Tap or Long-Press enters Edit Mode!
                        // - In EDIT mode: Single-Tap focuses/appends trailing paragraph!
                        item(key = "trailing_intent_zone") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp)
                                    .pointerInput(isEditMode) {
                                        detectTapGestures(
                                            onDoubleTap = if (!isEditMode) {
                                                { enterEditModeAtBlock(blocks.lastOrNull()?.id) }
                                            } else null,
                                            onLongPress = if (!isEditMode) {
                                                { enterEditModeAtBlock(blocks.lastOrNull()?.id) }
                                            } else null,
                                            onTap = {
                                                if (isEditMode) {
                                                    val last = blocks.lastOrNull()
                                                    if (last is EditorBlock.Paragraph) {
                                                        requestBlockFocus(last.id, last.text.length)
                                                    } else {
                                                        val fresh = EditorBlock.Paragraph()
                                                        blocks.add(fresh)
                                                        requestBlockFocus(fresh.id, 0)
                                                    }
                                                }
                                            }
                                        )
                                    },
                                contentAlignment = Alignment.TopCenter
                            ) {
                                if (!isEditMode) {
                                    Text(
                                        text = "双击或长按正文任意区域进入编辑模式",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f),
                                        modifier = Modifier.padding(top = 18.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Drag-to-reorder insertion indicator line & floating count badge
                    val activeReorderSlot = crossReorderTargetSlot
                    if (isCrossSelectActive && isCrossDraggingReorder && activeReorderSlot != null) {
                        val indicatorColor = MaterialTheme.colorScheme.primary
                        val layoutInfo = listState.layoutInfo
                        val halfGapPx = with(density) { 5.dp.toPx() }
                        val beforePad = layoutInfo.beforeContentPadding.toFloat()
                        val prevItem = layoutInfo.visibleItemsInfo.find { it.index == activeReorderSlot }
                        val nextItem = layoutInfo.visibleItemsInfo.find { it.index == activeReorderSlot + 1 }
                        val indicatorY = when {
                            prevItem != null && nextItem != null && prevItem.index >= 1 ->
                                beforePad + ((prevItem.offset + prevItem.size) + nextItem.offset) * 0.5f
                            nextItem != null ->
                                beforePad + nextItem.offset - halfGapPx
                            prevItem != null ->
                                beforePad + prevItem.offset + prevItem.size + halfGapPx
                            else -> null
                        }
                        if (indicatorY != null) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val startX = 20.dp.toPx()
                                val endX = size.width - 20.dp.toPx()
                                val dotRadius = 5.dp.toPx()
                                val strokePx = 3.dp.toPx()
                                drawLine(
                                    color = indicatorColor,
                                    start = Offset(startX, indicatorY),
                                    end = Offset(endX, indicatorY),
                                    strokeWidth = strokePx,
                                    cap = StrokeCap.Round
                                )
                                drawCircle(
                                    color = indicatorColor,
                                    radius = dotRadius,
                                    center = Offset(startX, indicatorY)
                                )
                                drawCircle(
                                    color = indicatorColor,
                                    radius = dotRadius,
                                    center = Offset(endX, indicatorY)
                                )
                            }
                        }

                        val movingCount = crossBlockSelection?.selectedBodyIndices(blocks.size)?.size ?: 0
                        if (movingCount > 0 && !crossReorderPointerY.isNaN()) {
                            val badgeYOffsetPx = (crossReorderPointerY - with(density) { 54.dp.toPx() })
                                .coerceIn(with(density) { 12.dp.toPx() }, (lazyListHeightPx - with(density) { 56.dp.toPx() }).coerceAtLeast(with(density) { 12.dp.toPx() }))
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                shadowElevation = 8.dp,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset { IntOffset(x = (-with(density) { 24.dp.toPx() }).roundToInt(), y = badgeYOffsetPx.roundToInt()) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = MistIcons.SwapVert,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = if (movingCount > 1) "移动 $movingCount 段" else "拖动排序",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                    }
                }
            }

            // MD3 Tinted Circular Floating Back Button in Top-Left (hovering over the article)
            AnimatedVisibility(
                visible = !isEditMode,
                enter = fadeIn(tween(200, easing = MistMotion.EmphasizedDecelerate)) +
                    scaleIn(initialScale = 0.82f, animationSpec = MistMotion.smoothSpring()),
                exit = fadeOut(animationSpec = tween(150)) +
                    scaleOut(targetScale = 0.82f, animationSpec = MistMotion.gentleNoBounceSpring()),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .zIndex(20f)
                    .statusBarsPadding()
                    .padding(top = 10.dp, start = 16.dp)
            ) {
                Surface(
                    onClick = {
                        if (isExternalMode) {
                            onExitExternalToCaller?.invoke() ?: onExitReadModeToShelf()
                        } else {
                            onExitReadModeToShelf()
                        }
                    },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                    shadowElevation = 6.dp,
                    tonalElevation = 3.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f)),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = MistIcons.ArrowBack,
                            contentDescription = if (isExternalMode) "返回来源应用" else "返回书架",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // Mirror-Symmetric Circular Floating Controls in Top-Right (Read-Only Mode):
            // [WebDAV Manual Sync]  [In-Note Search]  [Outline TOC] — identical 44.dp circular style with 10.dp spacing
            AnimatedVisibility(
                visible = !isEditMode,
                enter = fadeIn(tween(200, easing = MistMotion.EmphasizedDecelerate)) +
                    scaleIn(initialScale = 0.82f, animationSpec = MistMotion.smoothSpring()),
                exit = fadeOut(animationSpec = tween(150)) +
                    scaleOut(targetScale = 0.82f, animationSpec = MistMotion.gentleNoBounceSpring()),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .zIndex(20f)
                    .statusBarsPadding()
                    .padding(top = 10.dp, end = 16.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 1. WebDAV Manual Sync Button (normal mode) or External File Menu (external mode)
                    if (isExternalMode) {
                        Box {
                            Surface(
                                onClick = { showReadExternalMenu = true },
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                                shadowElevation = 6.dp,
                                tonalElevation = 3.dp,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f)),
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = MistIcons.MoreVert,
                                        contentDescription = "外部文件菜单",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = showReadExternalMenu,
                                onDismissRequest = { showReadExternalMenu = false },
                                shape = RoundedCornerShape(18.dp),
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                DropdownMenuItem(
                                    text = { Text("另存为 .md") },
                                    onClick = {
                                        showReadExternalMenu = false
                                        val suggested = activeExternalSession?.displayName?.ifBlank { "外部文档.md" } ?: "外部文档.md"
                                        saveAsExternalMdLauncher.launch(suggested)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("导入到书架…") },
                                    leadingIcon = { Icon(MistIcons.ImportFile, null, modifier = Modifier.size(20.dp)) },
                                    onClick = {
                                        showReadExternalMenu = false
                                        showExternalImportNotebookDialog = true
                                    }
                                )
                                if (onAddAuthorizedImageTreeUri != null) {
                                    DropdownMenuItem(
                                        text = { Text("授权图片所在目录…") },
                                        leadingIcon = { Icon(MistIcons.ImageGallery, null, modifier = Modifier.size(20.dp)) },
                                        onClick = {
                                            showReadExternalMenu = false
                                            authorizeImageTreeLauncher.launch(null)
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("导出为 .html 网页") },
                                    onClick = {
                                        showReadExternalMenu = false
                                        val safeName = ExportHelper.sanitizeFileName(
                                            ExternalMarkdownHelper.stripMarkdownExtension(activeExternalSession?.displayName ?: title)
                                        )
                                        exportHtmlLauncher.launch("$safeName.html")
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("打印 / 导出 PDF") },
                                    onClick = {
                                        showReadExternalMenu = false
                                        ExportHelper.printNoteAsPdf(
                                            context = context,
                                            title = ExternalMarkdownHelper.stripMarkdownExtension(activeExternalSession?.displayName ?: title),
                                            markdownBody = currentSerializedMarkdown(),
                                            includeTitleHeading = false,
                                            imageResolutionContext = imageResolutionContext
                                        )
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("系统分享笔记") },
                                    leadingIcon = { Icon(MistIcons.Share, null, modifier = Modifier.size(20.dp)) },
                                    onClick = {
                                        showReadExternalMenu = false
                                        ExportHelper.shareNote(
                                            context = context,
                                            title = ExternalMarkdownHelper.stripMarkdownExtension(activeExternalSession?.displayName ?: title),
                                            markdownBody = currentSerializedMarkdown(),
                                            includeTitleHeading = false
                                        )
                                    }
                                )
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                DropdownMenuItem(
                                    text = { Text("进入 MistNote 主书架") },
                                    leadingIcon = { Icon(MistIcons.Book, null, modifier = Modifier.size(20.dp)) },
                                    onClick = {
                                        showReadExternalMenu = false
                                        onOpenShelfFromExternal?.invoke() ?: onExitReadModeToShelf()
                                    }
                                )
                            }
                        }
                    } else {
                        Surface(
                            onClick = { triggerManualSync() },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                            shadowElevation = 6.dp,
                            tonalElevation = 3.dp,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f)),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (noteSyncUi.status == SyncStatusKind.SYNCING) {
                                    SyncStatusBadge(syncState = noteSyncUi)
                                } else {
                                    Icon(
                                        imageVector = when (noteSyncUi.status) {
                                            SyncStatusKind.SYNCED -> MistIcons.CloudDone
                                            SyncStatusKind.CONFLICT, SyncStatusKind.FAILED -> MistIcons.CloudError
                                            else -> MistIcons.CloudUpload
                                        },
                                        contentDescription = "手动同步 WebDAV",
                                        tint = when (noteSyncUi.status) {
                                            SyncStatusKind.SYNCED -> MaterialTheme.colorScheme.primary
                                            SyncStatusKind.CONFLICT -> Color(0xFFE65100)
                                            SyncStatusKind.FAILED -> MaterialTheme.colorScheme.error
                                            else -> MaterialTheme.colorScheme.onSurface
                                        },
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }
                        }
                    }

                    // 2. Search Button (immediately to the left of Outline with 10.dp gap)
                    Surface(
                        onClick = { showFindReplaceBar = true },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                        shadowElevation = 6.dp,
                        tonalElevation = 3.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f)),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = MistIcons.Search,
                                contentDescription = "页内搜索",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    // 3. Outline TOC Button
                    Surface(
                        onClick = { showOutlineSheet = true },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                        shadowElevation = 6.dp,
                        tonalElevation = 3.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f)),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = MistIcons.OutlineToc,
                                contentDescription = "预览大纲目录",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }
            }

            // Top Floating Control Island ("顶部悬浮控件岛") hovering over the article in EDIT mode
            AnimatedVisibility(
                visible = isEditMode,
                enter = slideInVertically(
                    initialOffsetY = { -it },
                    animationSpec = MistMotion.smoothSpring()
                ) + fadeIn(tween(220, easing = MistMotion.EmphasizedDecelerate)) +
                    scaleIn(initialScale = 0.94f, animationSpec = MistMotion.smoothSpring()),
                exit = slideOutVertically(
                    targetOffsetY = { -it },
                    animationSpec = MistMotion.gentleNoBounceSpring()
                ) + fadeOut(tween(170)) +
                    scaleOut(targetScale = 0.94f, animationSpec = MistMotion.gentleNoBounceSpring()),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(20f)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.95f),
                    shadowElevation = 8.dp,
                    tonalElevation = 3.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f)),
                    modifier = Modifier.onGloballyPositioned { coords ->
                        if (coords.isAttached) {
                            topIslandBottomY = coords.boundsInWindow().bottom
                        }
                    }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "编辑中",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }

                        Spacer(Modifier.weight(1f))

                        CircularTopBtn(
                            icon = MistIcons.Undo,
                            desc = "撤销",
                            enabled = undoStack.isNotEmpty()
                        ) {
                            if (undoStack.isNotEmpty()) {
                                val currentSnap = DocHistoryEntry(title, currentSerializedMarkdown())
                                redoStack.add(currentSnap)
                                val prev = undoStack.removeAt(undoStack.lastIndex)
                                title = prev.title
                                if (isSourceMode) {
                                    sourceFieldValue = TextFieldValue(prev.markdown, TextRange(prev.markdown.length))
                                } else {
                                    replaceBlocksFromMarkdown(prev.markdown)
                                }
                                focusedBlockId = null
                                isTitleFocused = false
                                activeTableBlockId = null
                                activeCodeBlockId = null
                                crossBlockSelection = null
                                liveSelectionLength = 0
                            }
                        }

                        Spacer(Modifier.width(6.dp))

                        CircularTopBtn(
                            icon = MistIcons.Redo,
                            desc = "重做",
                            enabled = redoStack.isNotEmpty()
                        ) {
                            if (redoStack.isNotEmpty()) {
                                val currentSnap = DocHistoryEntry(title, currentSerializedMarkdown())
                                undoStack.add(currentSnap)
                                val nxt = redoStack.removeAt(redoStack.lastIndex)
                                title = nxt.title
                                if (isSourceMode) {
                                    sourceFieldValue = TextFieldValue(nxt.markdown, TextRange(nxt.markdown.length))
                                } else {
                                    replaceBlocksFromMarkdown(nxt.markdown)
                                }
                                focusedBlockId = null
                                isTitleFocused = false
                                activeTableBlockId = null
                                activeCodeBlockId = null
                                crossBlockSelection = null
                                liveSelectionLength = 0
                            }
                        }

                        Spacer(Modifier.width(6.dp))

                        Box {
                            CircularTopBtn(icon = MistIcons.MoreVert, desc = "更多菜单") {
                                showTopMoreMenu = true
                            }

                            DropdownMenu(
                                expanded = showTopMoreMenu,
                                onDismissRequest = { showTopMoreMenu = false },
                                shape = RoundedCornerShape(18.dp),
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                DropdownMenuItem(
                                    text = { Text("大纲目录 (TOC)") },
                                    leadingIcon = { Icon(MistIcons.OutlineToc, null, modifier = Modifier.size(20.dp)) },
                                    onClick = {
                                        showTopMoreMenu = false
                                        dismissSoftKeyboardForOverlay()
                                        showOutlineSheet = true
                                    }
                                )
                                if (!isExternalMode) {
                                    DropdownMenuItem(
                                        text = { Text("绑定与排序标签") },
                                        leadingIcon = { Icon(MistIcons.Tag, null, modifier = Modifier.size(20.dp)) },
                                        onClick = {
                                            showTopMoreMenu = false
                                            dismissSoftKeyboardForOverlay()
                                            showTagPickerDrawer = true
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("页内查找与替换") },
                                    leadingIcon = { Icon(MistIcons.Search, null, modifier = Modifier.size(20.dp)) },
                                    onClick = {
                                        showTopMoreMenu = false
                                        showFindReplaceBar = true
                                    }
                                )
                                if (!isSourceMode) {
                                    DropdownMenuItem(
                                        text = { Text(if (crossBlockSelection != null) "退出跨段多选" else "跨段多选段落") },
                                        leadingIcon = { Icon(MistIcons.CheckCircle, null, modifier = Modifier.size(20.dp)) },
                                        onClick = {
                                            showTopMoreMenu = false
                                            if (crossBlockSelection != null) {
                                                crossBlockSelection = null
                                            } else {
                                                enterCrossBlockSelectionFromCurrentContext()
                                            }
                                        }
                                    )
                                }
                                if (!isExternalMode) {
                                    DropdownMenuItem(
                                        text = { Text("立即同步 (WebDAV)") },
                                        leadingIcon = { Icon(MistIcons.CloudUpload, null, modifier = Modifier.size(20.dp)) },
                                        onClick = {
                                            showTopMoreMenu = false
                                            triggerManualSync()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("同步历史快照") },
                                        leadingIcon = { Icon(MistIcons.History, null, modifier = Modifier.size(20.dp)) },
                                        onClick = {
                                            showTopMoreMenu = false
                                            dismissSoftKeyboardForOverlay()
                                            showSyncHistoryDrawer = true
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("字数与阅读统计") },
                                    onClick = {
                                        showTopMoreMenu = false
                                        showWordStatsDialog = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isSourceMode) "切换为实时预览" else "切换为 Markdown 源码") },
                                    leadingIcon = { Icon(MistIcons.CodeBrackets, null, modifier = Modifier.size(20.dp)) },
                                    onClick = {
                                        showTopMoreMenu = false
                                        if (isSourceMode) {
                                            replaceBlocksFromMarkdown(sourceFieldValue.text)
                                            isSourceMode = false
                                            liveSelectionLength = 0
                                        } else {
                                            val serialized = MarkdownCodec.serialize(blocks)
                                            sourceFieldValue = TextFieldValue(serialized, TextRange(serialized.length))
                                            focusedBlockId = null
                                            isTitleFocused = false
                                            activeTableBlockId = null
                                            activeCodeBlockId = null
                                            crossBlockSelection = null
                                            liveSelectionLength = 0
                                            isSourceMode = true
                                        }
                                    }
                                )
                                if (isExternalMode) {
                                    DropdownMenuItem(
                                        text = { Text("另存为 .md") },
                                        onClick = {
                                            showTopMoreMenu = false
                                            val suggested = activeExternalSession?.displayName?.ifBlank { "外部文档.md" } ?: "外部文档.md"
                                            saveAsExternalMdLauncher.launch(suggested)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("导入到书架…") },
                                        leadingIcon = { Icon(MistIcons.ImportFile, null, modifier = Modifier.size(20.dp)) },
                                        onClick = {
                                            showTopMoreMenu = false
                                            showExternalImportNotebookDialog = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("进入 MistNote 主书架") },
                                        leadingIcon = { Icon(MistIcons.Book, null, modifier = Modifier.size(20.dp)) },
                                        onClick = {
                                            showTopMoreMenu = false
                                            onOpenShelfFromExternal?.invoke() ?: onExitReadModeToShelf()
                                        }
                                    )
                                } else {
                                    DropdownMenuItem(
                                        text = { Text("移动到其他分册…") },
                                        leadingIcon = { Icon(MistIcons.Book, null, modifier = Modifier.size(20.dp)) },
                                        onClick = {
                                            showTopMoreMenu = false
                                            showNotebookSwitchDialog = true
                                        }
                                    )
                                }
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                DropdownMenuItem(
                                    text = { Text("导出笔记 (.md / 压缩包)") },
                                    onClick = {
                                        showTopMoreMenu = false
                                        val md = currentSerializedMarkdown()
                                        val exportTitle = if (isExternalMode) {
                                            ExternalMarkdownHelper.stripMarkdownExtension(activeExternalSession?.displayName ?: title)
                                        } else {
                                            title
                                        }
                                        val bundle = ExportHelper.prepareBundleExport(exportTitle, md, includeTitleHeading = !isExternalMode)
                                        if (bundle.resources.isNotEmpty()) {
                                            exportZipLauncher.launch("${bundle.safeTitle}.zip")
                                        } else {
                                            exportMdLauncher.launch("${bundle.safeTitle}.md")
                                        }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("导出为 .html 网页") },
                                    onClick = {
                                        showTopMoreMenu = false
                                        val exportTitle = if (isExternalMode) {
                                            ExternalMarkdownHelper.stripMarkdownExtension(activeExternalSession?.displayName ?: title)
                                        } else {
                                            title
                                        }
                                        val safeName = ExportHelper.sanitizeFileName(exportTitle)
                                        exportHtmlLauncher.launch("$safeName.html")
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("打印 / 导出 PDF") },
                                    onClick = {
                                        showTopMoreMenu = false
                                        val exportTitle = if (isExternalMode) {
                                            ExternalMarkdownHelper.stripMarkdownExtension(activeExternalSession?.displayName ?: title)
                                        } else {
                                            title
                                        }
                                        ExportHelper.printNoteAsPdf(
                                            context = context,
                                            title = exportTitle,
                                            markdownBody = currentSerializedMarkdown(),
                                            includeTitleHeading = !isExternalMode,
                                            imageResolutionContext = imageResolutionContext
                                        )
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("系统分享笔记") },
                                    leadingIcon = { Icon(MistIcons.Share, null, modifier = Modifier.size(20.dp)) },
                                    onClick = {
                                        showTopMoreMenu = false
                                        val exportTitle = if (isExternalMode) {
                                            ExternalMarkdownHelper.stripMarkdownExtension(activeExternalSession?.displayName ?: title)
                                        } else {
                                            onCommitSaveSnapshot(buildCurrentDraftSnapshot())
                                            title
                                        }
                                        ExportHelper.shareNote(
                                            context = context,
                                            title = exportTitle,
                                            markdownBody = currentSerializedMarkdown(),
                                            includeTitleHeading = !isExternalMode
                                        )
                                    }
                                )
                                if (!isExternalMode) {
                                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                    DropdownMenuItem(
                                        text = { Text("删除笔记", color = MaterialTheme.colorScheme.error) },
                                        leadingIcon = { Icon(MistIcons.Delete, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp)) },
                                        onClick = {
                                            showTopMoreMenu = false
                                            showDeleteConfirm = true
                                        }
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.width(6.dp))

                        // "完成" Pill Button -> Saves changes and returns to pure Read-Only mode!
                        Surface(
                            onClick = ::commitDraftAndExitToReadMode,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            shadowElevation = 2.dp
                        ) {
                            Text(
                                text = "完成",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            // MD3 Themed Floating Pill Toast — centered right between Top & Bottom Control Islands in Edit Mode!
            TopFloatingPillToast(
                event = topToastEvent,
                onExpired = { topToastEvent = null },
                topBoundaryWindowY = if (isEditMode) topIslandBottomY else 0f,
                bottomBoundaryWindowY = if (isEditMode) bottomIslandTopY else 0f,
                containerTopWindowY = rootBoxTopY,
                modifier = Modifier.align(Alignment.TopCenter)
            )

            // Unified Floating Search & Replace Popup (Available in BOTH Read Mode and Edit Mode!)
            EditorSearchPopup(
                visible = showFindReplaceBar,
                isEditMode = isEditMode,
                query = findQuery,
                replaceText = replaceQuery,
                caseSensitive = searchCaseSensitive,
                useRegex = searchUseRegex,
                matchCount = searchEvaluation.matches.size,
                activeMatchIndex = activeSearchMatchIdx,
                regexError = searchEvaluation.regexError,
                onQueryChange = { findQuery = it },
                onReplaceTextChange = { replaceQuery = it },
                onToggleCaseSensitive = { searchCaseSensitive = !searchCaseSensitive },
                onToggleUseRegex = { searchUseRegex = !searchUseRegex },
                onPrevMatch = { jumpToSearchMatch(activeSearchMatchIdx - 1) },
                onNextMatch = { jumpToSearchMatch(activeSearchMatchIdx + 1) },
                onReplaceCurrent = {
                    val match = activeSearchMatch ?: return@EditorSearchPopup
                    pushUndoSnapshot()
                    if (isSourceMode) {
                        val updated = NoteSearchEngine.replaceRangeInText(
                            sourceFieldValue.text,
                            match.start,
                            match.endExclusive,
                            replaceQuery
                        )
                        val newPos = (match.start + replaceQuery.length).coerceIn(0, updated.length)
                        sourceFieldValue = TextFieldValue(updated, TextRange(newPos))
                    } else if (match.blockIndex in blocks.indices) {
                        val txt = blocks[match.blockIndex].editableTextOrNull()
                        if (txt != null) {
                            val updated = NoteSearchEngine.replaceRangeInText(
                                txt,
                                match.start,
                                match.endExclusive,
                                replaceQuery
                            )
                            blocks[match.blockIndex] = blocks[match.blockIndex].withUpdatedText(updated)
                        }
                    }
                    showInsertToast("已替换当前匹配项")
                },
                onReplaceAll = {
                    if (findQuery.isEmpty() || searchEvaluation.regexError != null) return@EditorSearchPopup
                    pushUndoSnapshot()
                    var totalReplaced = 0
                    if (isSourceMode) {
                        val res = NoteSearchEngine.replaceAllInText(
                            sourceFieldValue.text,
                            findQuery,
                            replaceQuery,
                            searchOptions
                        )
                        if (res != null) {
                            sourceFieldValue = TextFieldValue(res.first, TextRange(res.first.length))
                            totalReplaced = res.second
                        }
                    } else {
                        for (bIdx in blocks.indices) {
                            val txt = blocks[bIdx].editableTextOrNull() ?: continue
                            val res = NoteSearchEngine.replaceAllInText(txt, findQuery, replaceQuery, searchOptions)
                            if (res != null && res.second > 0) {
                                totalReplaced += res.second
                                blocks[bIdx] = blocks[bIdx].withUpdatedText(res.first)
                            }
                        }
                    }
                    showInsertToast(if (totalReplaced > 0) "已完成 $totalReplaced 处替换" else "未找到可替换项")
                },
                onDismiss = { showFindReplaceBar = false }
            )

            // Floating Control Island ("控件岛") ONLY visible in EDIT mode when drawers are closed!
            val showBottomIsland = isEditMode && mathEditRequest == null && !showInsertSheet && !showTagPickerDrawer && !showOutlineSheet
            val activeSelectedCount = if (isEditMode) {
                if (isSourceMode) abs(sourceFieldValue.selection.end - sourceFieldValue.selection.start) else liveSelectionLength
            } else {
                0
            }
            LaunchedEffect(showBottomIsland) {
                if (!showBottomIsland) bottomIslandTopY = 0f
            }
            AnimatedVisibility(
                visible = showBottomIsland,
                enter = slideInVertically(initialOffsetY = { it }, animationSpec = MistMotion.smoothSpring()) + fadeIn(animationSpec = tween(220)),
                exit = slideOutVertically(targetOffsetY = { it }, animationSpec = MistMotion.smoothSpring()) + fadeOut(animationSpec = tween(220)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(30f)
                    .imePadding()
                    .navigationBarsPadding()
            ) {
                val activeCrossSel = if (!isSourceMode) crossBlockSelection else null
                var lastRenderedCrossSel by remember { mutableStateOf<CrossBlockSelection?>(null) }
                if (activeCrossSel != null) {
                    lastRenderedCrossSel = activeCrossSel
                }
                AnimatedContent(
                    targetState = activeCrossSel != null,
                    transitionSpec = {
                        if (targetState) {
                            (slideInVertically(
                                initialOffsetY = { it / 2 },
                                animationSpec = MistMotion.smoothSpring()
                            ) + fadeIn(tween(220, easing = MistMotion.EmphasizedDecelerate)) +
                                scaleIn(initialScale = 0.94f, animationSpec = MistMotion.smoothSpring()))
                                .togetherWith(
                                    slideOutVertically(
                                        targetOffsetY = { it / 3 },
                                        animationSpec = MistMotion.gentleNoBounceSpring()
                                    ) + fadeOut(tween(150, easing = MistMotion.EmphasizedAccelerate)) +
                                        scaleOut(targetScale = 0.96f, animationSpec = MistMotion.gentleNoBounceSpring())
                                )
                        } else {
                            (slideInVertically(
                                initialOffsetY = { it / 2 },
                                animationSpec = MistMotion.smoothSpring()
                            ) + fadeIn(tween(220, easing = MistMotion.EmphasizedDecelerate)) +
                                scaleIn(initialScale = 0.95f, animationSpec = MistMotion.smoothSpring()))
                                .togetherWith(
                                    slideOutVertically(
                                        targetOffsetY = { it / 2 },
                                        animationSpec = MistMotion.gentleNoBounceSpring()
                                    ) + fadeOut(tween(160, easing = MistMotion.EmphasizedAccelerate)) +
                                        scaleOut(targetScale = 0.94f, animationSpec = MistMotion.gentleNoBounceSpring())
                                )
                        }.using(
                            SizeTransform(
                                clip = false,
                                sizeAnimationSpec = { _, _ -> MistMotion.smoothSpring() }
                            )
                        )
                    },
                    label = "BottomIslandCrossSelectionTransition",
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(animationSpec = MistMotion.smoothSpring())
                ) { inCrossSelection ->
                    if (inCrossSelection) {
                        val renderedSel = activeCrossSel ?: lastRenderedCrossSel ?: CrossBlockSelection(emptySet())
                        val selCount = renderedSel.blockCount
                        val selCharCount = CrossBlockSelectionHelper.countSelectedCharacters(title, blocks, renderedSel)
                        CrossBlockSelectionBar(
                            selectedBlockCount = selCount,
                            selectedCharCount = selCharCount,
                            onSelectAll = {
                                val minIdx = if (!isExternalMode && title.isNotBlank()) CrossBlockSelectionHelper.TITLE_INDEX else 0
                                if (blocks.isNotEmpty() || (!isExternalMode && title.isNotBlank())) {
                                    val maxIdx = blocks.lastIndex.coerceAtLeast(minIdx)
                                    crossBlockSelection = CrossBlockSelection(selectedIndices = (minIdx..maxIdx).toSet())
                                }
                            },
                            onCopy = {
                                val sel = activeCrossSel ?: renderedSel
                                val md = CrossBlockSelectionHelper.serializeSelectedContent(title, blocks, sel)
                                context.getSystemService(ClipboardManager::class.java)
                                    ?.setPrimaryClip(ClipData.newPlainText("Markdown", md))
                                showInsertToast("已复制所选 ${sel.blockCount} 段")
                            },
                            onCut = {
                                val sel = activeCrossSel ?: renderedSel
                                val md = CrossBlockSelectionHelper.serializeSelectedContent(title, blocks, sel)
                                context.getSystemService(ClipboardManager::class.java)
                                    ?.setPrimaryClip(ClipData.newPlainText("Markdown", md))
                                pushUndoSnapshot()
                                val deleted = CrossBlockSelectionHelper.deleteSelectedContent(title, blocks, sel)
                                if (deleted.newTitle != null) title = deleted.newTitle
                                blocks.clear()
                                blocks.addAll(deleted.remainingBlocks)
                                crossBlockSelection = null
                                showInsertToast("已剪切所选 ${sel.blockCount} 段")
                            },
                            onPrecisionTrimInSource = {
                                val sel = activeCrossSel ?: renderedSel
                                val bodyIndices = sel.selectedBodyIndices(blocks.size)
                                if (bodyIndices.isEmpty()) {
                                    crossBlockSelection = null
                                    focusedBlockId = null
                                    activeTableBlockId = null
                                    activeCodeBlockId = null
                                    liveSelectionLength = 0
                                    try {
                                        titleFocusRequester.requestFocus()
                                    } catch (_: Exception) {
                                    }
                                    keyboardController?.show()
                                    showInsertToast("已进入标题编辑，可精细删改")
                                } else {
                                    val isContiguous = sel.isContiguousBodySelection(blocks.size)
                                    val sourceRange = if (isContiguous) {
                                        bodyIndices.first()..bodyIndices.last()
                                    } else {
                                        bodyIndices.first()..bodyIndices.first()
                                    }
                                    val snapshotBlocks = blocks.toList()
                                    val serialized = MarkdownCodec.serialize(snapshotBlocks)
                                    val charRange = CrossBlockSelectionHelper.computeCharacterRangeInSerializedMarkdown(
                                        snapshotBlocks,
                                        sourceRange
                                    )
                                    val safeStart = charRange.first.coerceIn(0, serialized.length)
                                    val safeEnd = (charRange.last + 1).coerceIn(safeStart, serialized.length)
                                    sourceFieldValue = TextFieldValue(serialized, TextRange(safeStart, safeEnd))
                                    focusedBlockId = null
                                    isTitleFocused = false
                                    activeTableBlockId = null
                                    activeCodeBlockId = null
                                    crossBlockSelection = null
                                    liveSelectionLength = 0
                                    isSourceMode = true
                                    showInsertToast(
                                        when {
                                            !isContiguous -> "非连续多段已定位至首段源码，可精细删改"
                                            sel.includesTitle -> "已定位正文源码片段（标题需单独编辑）"
                                            else -> "已定位至源码片段，可精细删改"
                                        }
                                    )
                                }
                            },
                            onDeleteSelected = {
                                val sel = activeCrossSel ?: renderedSel
                                pushUndoSnapshot()
                                val deleted = CrossBlockSelectionHelper.deleteSelectedContent(title, blocks, sel)
                                if (deleted.newTitle != null) title = deleted.newTitle
                                blocks.clear()
                                blocks.addAll(deleted.remainingBlocks)
                                crossBlockSelection = null
                                showInsertToast("已删除 ${sel.blockCount} 段（可撤销）")
                            },
                            onCancel = { crossBlockSelection = null },
                            modifier = Modifier.onGloballyPositioned { coords ->
                                if (coords.isAttached) {
                                    bottomIslandTopY = coords.boundsInWindow().top
                                }
                            }
                        )
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                        // Quick MD3 Delete Selected Text Pill + Cross-Block Promotion Pill
                        AnimatedVisibility(
                            visible = activeSelectedCount > 0,
                            enter = scaleIn(initialScale = 0.88f, animationSpec = MistMotion.smoothSpring()) + fadeIn(),
                            exit = scaleOut(targetScale = 0.90f, animationSpec = MistMotion.gentleNoBounceSpring()) + fadeOut(),
                            modifier = Modifier.padding(bottom = 8.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    onClick = ::deleteActiveSelectedText,
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                                    shadowElevation = 6.dp
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = MistIcons.Delete,
                                            contentDescription = "删除所选文本",
                                            tint = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "删除所选 ($activeSelectedCount 字)",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                }

                                if (!isSourceMode && (focusedBlockId != null || (isTitleFocused && title.isNotBlank()))) {
                                    Surface(
                                        onClick = ::enterCrossBlockSelectionFromCurrentContext,
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                                        shadowElevation = 6.dp
                                    ) {
                                        Text(
                                            text = "跨段选择",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }
                        }

                        val headingCnNames = listOf("", "一级标题", "二级标题", "三级标题", "四级标题", "五级标题", "六级标题")
                        FloatingControlIsland(
                            showHeadingBar = showHeadingBar,
                            showFormatBar = showFormatBar,
                            activeHeadingLevel = activeHeadingLv,
                            isBulletActive = isBulletFocused,
                            isTaskActive = isTaskFocused,
                            isQuoteActive = isQuoteFocused,
                            onToggleHeadingBar = {
                                showHeadingBar = !showHeadingBar
                                if (showHeadingBar) showFormatBar = false
                            },
                            onToggleFormatBar = {
                                showFormatBar = !showFormatBar
                                if (showFormatBar) showHeadingBar = false
                            },
                            onSelectHeading = { lv ->
                                showHeadingBar = false
                                if (lv == null) {
                                    convertFocusedBlockStructural { txt -> EditorBlock.Paragraph(text = txt) }
                                    showInsertToast("已切换为正文")
                                } else {
                                    convertFocusedBlockStructural { txt -> EditorBlock.Heading(level = lv, text = txt) }
                                    showInsertToast("已插入${headingCnNames.getOrElse(lv) { "标题" }}")
                                }
                            },
                            onToggleBulletList = {
                                showHeadingBar = false
                                showFormatBar = false
                                if (isBulletFocused) {
                                    convertFocusedBlockStructural { txt -> EditorBlock.Paragraph(text = txt) }
                                    showInsertToast("已退出无序列表")
                                } else {
                                    convertFocusedBlockStructural { txt -> EditorBlock.ListItem(kind = ListKind.BULLET, text = txt) }
                                    showInsertToast("已插入无序列表")
                                }
                            },
                            onToggleTask = {
                                showHeadingBar = false
                                showFormatBar = false
                                if (isTaskFocused) {
                                    convertFocusedBlockStructural { txt -> EditorBlock.Paragraph(text = txt) }
                                    showInsertToast("已退出待办事项")
                                } else {
                                    convertFocusedBlockStructural { txt -> EditorBlock.ListItem(kind = ListKind.TASK, checked = false, text = txt) }
                                    showInsertToast("已插入待办事项")
                                }
                            },
                            onToggleQuote = {
                                showHeadingBar = false
                                showFormatBar = false
                                if (isQuoteFocused) {
                                    convertFocusedBlockStructural { txt -> EditorBlock.Paragraph(text = txt) }
                                    showInsertToast("已退出引用块")
                                } else {
                                    convertFocusedBlockStructural { txt -> EditorBlock.Quote(text = txt) }
                                    showInsertToast("已插入引用块")
                                }
                            },
                            onOpenMath = {
                                showHeadingBar = false
                                showFormatBar = false
                                dismissSoftKeyboardForOverlay()
                                mathEditRequest = MathEditRequest.NewFormula(preferBlock = focusedBlockId == null)
                            },
                            onInlineFormat = { action ->
                                when (action) {
                                    FormatInlineAction.BOLD -> {
                                        applyInlineWrap("**", "**", "加粗文字")
                                        showInsertToast("已应用粗体")
                                    }
                                    FormatInlineAction.ITALIC -> {
                                        applyInlineWrap("*", "*", "斜体文字")
                                        showInsertToast("已应用斜体")
                                    }
                                    FormatInlineAction.UNDERLINE -> {
                                        applyInlineWrap("<u>", "</u>", "下划线文字")
                                        showInsertToast("已应用下划线")
                                    }
                                    FormatInlineAction.STRIKE -> {
                                        applyInlineWrap("~~", "~~", "删除文字")
                                        showInsertToast("已应用删除线")
                                    }
                                    FormatInlineAction.HIGHLIGHT -> {
                                        applyInlineWrap("==", "==", "重点内容")
                                        showInsertToast("已应用高亮标记")
                                    }
                                    FormatInlineAction.TEXT_SUP -> {
                                        applyInlineWrap("^", "^", "2")
                                        showInsertToast("已插入上标")
                                    }
                                    FormatInlineAction.TEXT_SUB -> {
                                        applyInlineWrap("~", "~", "0")
                                        showInsertToast("已插入下标")
                                    }
                                    FormatInlineAction.INLINE_CODE -> {
                                        applyInlineWrap("`", "`", "code")
                                        showInsertToast("已插入行内代码")
                                    }
                                    FormatInlineAction.QUOTE -> {
                                        convertFocusedBlockStructural { txt -> EditorBlock.Quote(text = txt) }
                                        showInsertToast("已插入引用块")
                                    }
                                    FormatInlineAction.BULLET_LIST -> {
                                        convertFocusedBlockStructural { txt -> EditorBlock.ListItem(kind = ListKind.BULLET, text = txt) }
                                        showInsertToast("已插入无序列表")
                                    }
                                    FormatInlineAction.ORDERED_LIST -> {
                                        convertFocusedBlockStructural { txt -> EditorBlock.ListItem(kind = ListKind.ORDERED, orderNumber = 1, text = txt) }
                                        showInsertToast("已插入有序列表")
                                    }
                                    FormatInlineAction.INDENT -> {
                                        val idx = blocks.indexOfFirst { it.id == focusedBlockId }
                                        val li = blocks.getOrNull(idx) as? EditorBlock.ListItem
                                        if (li != null && li.indent < 4) {
                                            pushUndoSnapshot()
                                            blocks[idx] = li.copy(indent = li.indent + 1)
                                            showInsertToast("已增加列表缩进")
                                        }
                                    }
                                    FormatInlineAction.OUTDENT -> {
                                        val idx = blocks.indexOfFirst { it.id == focusedBlockId }
                                        val li = blocks.getOrNull(idx) as? EditorBlock.ListItem
                                        if (li != null && li.indent > 0) {
                                            pushUndoSnapshot()
                                            blocks[idx] = li.copy(indent = li.indent - 1)
                                            showInsertToast("已减少列表缩进")
                                        }
                                    }
                                    FormatInlineAction.LINK -> showLinkDialog = true
                                }
                            },
                            onOpenAddSheet = {
                                showHeadingBar = false
                                showFormatBar = false
                                dismissSoftKeyboardForOverlay()
                                showInsertSheet = true
                            },
                            modifier = Modifier.onGloballyPositioned { coords ->
                                if (coords.isAttached) {
                                    bottomIslandTopY = coords.boundsInWindow().top
                                }
                            }
                        )
                        }
                    }
                }
            }

            // 120Hz In-Window Physics Drawers (kept inside root Box so zIndex layers cleanly!)
            TyporaInsertBottomSheet(
                visible = showInsertSheet && isEditMode,
                onDismiss = { showInsertSheet = false },
                onSelectAction = { action ->
                    showInsertSheet = false
                    when (action) {
                        InsertTileAction.GALLERY_IMAGE -> {
                            launchPhotoPicker()
                        }
                        InsertTileAction.CAMERA_PHOTO -> {
                            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                            if (granted) launchCameraWithTempUri() else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                        InsertTileAction.MATH_BLOCK -> {
                            dismissSoftKeyboardForOverlay()
                            mathEditRequest = MathEditRequest.NewFormula(preferBlock = true)
                        }
                        InsertTileAction.MATH_INLINE -> {
                            dismissSoftKeyboardForOverlay()
                            mathEditRequest = MathEditRequest.NewFormula(preferBlock = false)
                        }
                        InsertTileAction.TABLE -> showTableWizardDialog = true
                        InsertTileAction.CODE_BLOCK -> {
                            insertBlockAfterFocused(EditorBlock.CodeFence(language = "kotlin", code = ""), focusNextParagraph = false)
                            showInsertToast("已插入代码块")
                        }
                        InsertTileAction.MERMAID_DIAGRAM -> {
                            insertBlockAfterFocused(EditorBlock.CodeFence(language = "mermaid", code = DEFAULT_MERMAID_TEMPLATE), focusNextParagraph = false)
                            showInsertToast("已插入 Mermaid 图表")
                        }
                        InsertTileAction.BULLET_LIST -> {
                            convertFocusedBlockStructural { txt -> EditorBlock.ListItem(kind = ListKind.BULLET, text = txt) }
                            showInsertToast("已插入无序列表")
                        }
                        InsertTileAction.ALERT_TIP -> {
                            val alert = EditorBlock.Alert(kind = AlertKind.TIP, text = "在此输入提示内容…")
                            insertBlockAfterFocused(alert)
                            requestBlockFocus(alert.id, alert.text.length)
                            showInsertToast("已插入提示卡片")
                        }
                        InsertTileAction.QUOTE_BLOCK -> {
                            convertFocusedBlockStructural { txt -> EditorBlock.Quote(text = txt) }
                            showInsertToast("已插入引用块")
                        }
                        InsertTileAction.TOC -> {
                            pushUndoSnapshot()
                            if (blocks.none { it is EditorBlock.Toc }) {
                                blocks.add(0, EditorBlock.Toc())
                                showInsertToast("已插入目录大纲")
                            } else {
                                showInsertToast("文档已包含目录大纲")
                            }
                        }
                        InsertTileAction.DIVIDER -> {
                            insertBlockAfterFocused(EditorBlock.Divider(), focusNextParagraph = true)
                            showInsertToast("已插入分割线")
                        }
                        InsertTileAction.HYPERLINK -> showLinkDialog = true
                        InsertTileAction.FOOTNOTE -> {
                            val nextNum = blocks.count { it is EditorBlock.FootnoteDef } + 1
                            applyInlineWrap("[^$nextNum]", "", "")
                            blocks.add(EditorBlock.FootnoteDef(label = nextNum.toString(), text = "脚注说明内容"))
                            showInsertToast("已插入脚注")
                        }
                    }
                }
            )

            // Tag Picker & Order Drawer
            NoteTagPickerDrawer(
                visible = showTagPickerDrawer && isEditMode,
                noteTitle = title.ifBlank { "未命名笔记" },
                boundTagIds = currentTagIds,
                globalTags = globalTags,
                recentTagIds = recentTagIds,
                onToggleBindTag = { tagId ->
                    if (tagId in currentTagIds) {
                        currentTagIds.remove(tagId)
                    } else {
                        currentTagIds.add(tagId)
                        onRecordTagUsed(tagId)
                    }
                },
                onCreateAndBindTag = { name, color ->
                    val created = onCreateGlobalTag(name, color)
                    if (created != null) {
                        if (created.id !in currentTagIds) {
                            currentTagIds.add(created.id)
                        } else {
                            onRecordTagUsed(created.id)
                        }
                    }
                },
                onMoveTagLeft = { tid ->
                    val idx = currentTagIds.indexOf(tid)
                    if (idx > 0) {
                        val item = currentTagIds.removeAt(idx)
                        currentTagIds.add(idx - 1, item)
                    }
                },
                onMoveTagRight = { tid ->
                    val idx = currentTagIds.indexOf(tid)
                    if (idx >= 0 && idx < currentTagIds.lastIndex) {
                        val item = currentTagIds.removeAt(idx)
                        currentTagIds.add(idx + 1, item)
                    }
                },
                onDismiss = { showTagPickerDrawer = false }
            )

            // Desmos-Style Visual Formula Drawer
            mathEditRequest?.let { req ->
                val (initLatex, initBlock, allowSwitch) = when (req) {
                    is MathEditRequest.NewFormula -> Triple("", req.preferBlock, true)
                    is MathEditRequest.EditDisplayBlock -> Triple(req.currentLatex, true, false)
                    is MathEditRequest.EditInlineSpan -> Triple(req.currentLatex, false, false)
                }

                DesmosMathBottomSheet(
                    visible = true,
                    initialLatex = initLatex,
                    initialIsBlock = initBlock,
                    allowModeSwitch = allowSwitch,
                    onDismiss = { mathEditRequest = null },
                    onConfirm = { finalLatex, asBlock ->
                        pushUndoSnapshot()
                        when (req) {
                            is MathEditRequest.EditDisplayBlock -> {
                                val idx = blocks.indexOfFirst { it.id == req.blockId }
                                if (idx >= 0) {
                                    blocks[idx] = EditorBlock.MathDisplay(id = req.blockId, latex = finalLatex)
                                }
                            }
                            is MathEditRequest.EditInlineSpan -> {
                                val idx = blocks.indexOfFirst { it.id == req.blockId }
                                if (idx >= 0) {
                                    val blk = blocks[idx]
                                    val old = blk.editableTextOrNull().orEmpty()
                                    val safeStart = req.range.first.coerceIn(0, old.length)
                                    val safeEnd = (req.range.last + 1).coerceIn(safeStart, old.length)
                                    val updated = old.substring(0, safeStart) + "$$finalLatex$" + old.substring(safeEnd)
                                    blocks[idx] = blk.withUpdatedText(updated)
                                    if (focusedBlockId == blk.id) {
                                        val cPos = safeStart + finalLatex.length + 2
                                        activeFieldHolder.value = TextFieldValue(updated, TextRange(cPos))
                                    }
                                }
                            }
                            is MathEditRequest.NewFormula -> {
                                if (asBlock) {
                                    insertBlockAfterFocused(EditorBlock.MathDisplay(latex = finalLatex), focusNextParagraph = true)
                                    showInsertToast("已插入数学公式")
                                } else {
                                    if (isSourceMode) {
                                        val txt = sourceFieldValue.text
                                        val pos = sourceFieldValue.selection.end.coerceIn(0, txt.length)
                                        val inserted = "$$finalLatex$"
                                        val next = txt.substring(0, pos) + inserted + txt.substring(pos)
                                        sourceFieldValue = TextFieldValue(next, TextRange(pos + inserted.length))
                                    } else {
                                        applyInlineWrap("$$finalLatex$", "", "")
                                    }
                                    showInsertToast("已插入行内公式")
                                }
                            }
                        }
                        if (req !is MathEditRequest.NewFormula) {
                            showInsertToast("已更新数学公式")
                        }
                        mathEditRequest = null
                    }
                )
            }

            // Outline TOC Physics Drawer
            PhysicsBottomDrawer(
                visible = showOutlineSheet,
                onDismissRequest = { showOutlineSheet = false }
            ) { requestClose ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "文档大纲",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        if (outlineItems.isNotEmpty()) {
                            Text(
                                text = "共 ${outlineItems.size} 节",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    if (outlineItems.isEmpty()) {
                        Text(
                            "当前文档暂无标题段落",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 20.dp)
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 420.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            outlineItems.forEach { item ->
                                Surface(
                                    onClick = {
                                        requestClose()
                                        scope.launch { listState.animateScrollToItem(item.lazyListItemIndex) }
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color.Transparent,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = item.title.ifBlank { "未命名标题" },
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = when {
                                            item.level == 1 -> FontWeight.Bold
                                            item.level == 2 -> FontWeight.SemiBold
                                            else -> FontWeight.Normal
                                        },
                                        modifier = Modifier.padding(
                                            start = ((item.level - 1) * 16).dp,
                                            top = 9.dp,
                                            bottom = 9.dp
                                        )
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }
            }
        }
    }

    // --- MD3 Unsaved Changes Interception Dialog (System Back in Edit Mode!) ---
    if (showUnsavedExitDialog) {
        AlertDialog(
            onDismissRequest = { showUnsavedExitDialog = false },
            title = { Text("是否保存当前更改？") },
            text = { Text("当前处于编辑模式且存在未保存的内容修改，请选择退出编辑前的操作：") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showUnsavedExitDialog = false
                        commitDraftAndExitToReadMode()
                    }
                ) {
                    Text("保存并退出编辑", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            showUnsavedExitDialog = false
                            discardDraftAndExitToReadMode()
                        }
                    ) {
                        Text("放弃更改", color = MaterialTheme.colorScheme.error)
                    }
                    TextButton(onClick = { showUnsavedExitDialog = false }) {
                        Text("取消")
                    }
                }
            }
        )
    }

    // Table Size Wizard Dialog
    if (showTableWizardDialog) {
        var rowsCount by remember { mutableFloatStateOf(3f) }
        var colsCount by remember { mutableFloatStateOf(3f) }
        AlertDialog(
            onDismissRequest = { showTableWizardDialog = false },
            title = { Text("插入可视化表格") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("列数：${colsCount.toInt()} 列")
                    Slider(value = colsCount, onValueChange = { colsCount = it }, valueRange = 2f..6f, steps = 3)
                    Text("数据行数：${rowsCount.toInt()} 行")
                    Slider(value = rowsCount, onValueChange = { rowsCount = it }, valueRange = 1f..8f, steps = 6)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val c = colsCount.toInt()
                    val r = rowsCount.toInt()
                    val tbl = EditorBlock.Table(
                        headers = List(c) { "表头 ${it + 1}" },
                        alignments = List(c) { TableAlign.LEFT },
                        rows = List(r) { List(c) { "" } }
                    )
                    insertBlockAfterFocused(tbl, focusNextParagraph = true)
                    activeTableBlockId = tbl.id
                    showTableWizardDialog = false
                    showInsertToast("已插入 ${r}×${c} 表格")
                }) { Text("插入") }
            },
            dismissButton = {
                TextButton(onClick = { showTableWizardDialog = false }) { Text("取消") }
            }
        )
    }

    // Hyperlink Dialog
    if (showLinkDialog) {
        var linkLabel by remember { mutableStateOf("") }
        var linkUrl by remember { mutableStateOf("https://") }
        AlertDialog(
            onDismissRequest = { showLinkDialog = false },
            title = { Text("插入 Markdown 超链接") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = linkLabel,
                        onValueChange = { linkLabel = it },
                        label = { Text("显示文字") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = linkUrl,
                        onValueChange = { linkUrl = it },
                        label = { Text("链接地址 URL") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val lbl = linkLabel.ifBlank { "链接" }
                    applyInlineWrap("[$lbl]($linkUrl)", "", "")
                    showLinkDialog = false
                    showInsertToast("已插入超链接")
                }) { Text("插入") }
            },
            dismissButton = {
                TextButton(onClick = { showLinkDialog = false }) { Text("取消") }
            }
        )
    }

    // Move to Notebook Dialog
    if (showNotebookSwitchDialog) {
        AlertDialog(
            onDismissRequest = { showNotebookSwitchDialog = false },
            title = { Text("所属分册") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    notebooks.forEach { nb ->
                        val selected = nb.id == currentNotebookId
                        Surface(
                            onClick = {
                                currentNotebookId = nb.id
                                showNotebookSwitchDialog = false
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(MistIcons.Book, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(nb.name, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNotebookSwitchDialog = false }) { Text("关闭") }
            }
        )
    }

    // Full-screen Uncropped Zoomable Image Preview Lightbox
    previewImagePath?.let { path ->
        FullScreenImagePreviewOverlay(
            path = path,
            imageResolutionContext = imageResolutionContext,
            imageReloadNonce = imageReloadNonce,
            onRequestAuthorizeImageDir = if (onAddAuthorizedImageTreeUri != null) {
                { authorizeImageTreeLauncher.launch(null) }
            } else {
                null
            },
            onDismiss = { previewImagePath = null }
        )
    }

    // Full-screen Pinch-Zoomable Mermaid Diagram Preview Lightbox
    previewMermaidCode?.let { mmdCode ->
        FullScreenMermaidPreviewOverlay(
            code = mmdCode,
            onDismiss = { previewMermaidCode = null }
        )
    }

    if (showWordStatsDialog) {
        val rawMd = currentSerializedMarkdown()
        val charCountNoSpace = rawMd.count { !it.isWhitespace() } + (if (isExternalMode) 0 else title.count { !it.isWhitespace() })
        val mathBlockCount = blocks.count { it is EditorBlock.MathDisplay }
        val inlineMathCount = Regex("(?<!\\$)\\$([^$\\n]+)\\$(?!\\$)").findAll(rawMd).count()
        val readMinutes = ((liveWordCount / 320.0).coerceAtLeast(0.5)).let {
            if (it < 1.0) "约 1 分钟" else "约 ${it.toInt()} 分钟"
        }
        AlertDialog(
            onDismissRequest = { showWordStatsDialog = false },
            title = { Text("文档统计详情") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("中英文词数：$liveWordCount 字")
                    Text("非空白字符数：$charCountNoSpace 字符")
                    Text("结构化段落块：${blocks.size} 个")
                    Text("数学公式总数：${mathBlockCount + inlineMathCount} 处（独立块 $mathBlockCount / 行内 $inlineMathCount）")
                    Text("预计阅读时长：$readMinutes")
                }
            },
            confirmButton = {
                TextButton(onClick = { showWordStatsDialog = false }) { Text("关闭") }
            }
        )
    }

    SyncHistoryDrawer(
        note = if (showSyncHistoryDrawer) noteMeta else null,
        syncManager = syncManager,
        onRestored = { restoredDoc ->
            title = restoredDoc.meta.title
            sourceFieldValue = TextFieldValue(restoredDoc.markdownBody)
            replaceBlocksFromMarkdown(restoredDoc.markdownBody)
            baselineSnapshot = NoteSnapshot(
                title = restoredDoc.meta.title,
                markdownBody = restoredDoc.markdownBody,
                notebookId = restoredDoc.meta.notebookId,
                tagIds = restoredDoc.meta.tagIds
            )
            undoStack.clear()
            redoStack.clear()
            showInsertToast("已恢复到所选历史快照")
        },
        onDismiss = { showSyncHistoryDrawer = false }
    )

    if (showCloudMissingDialog) {
        CloudMissingActionDialog(
            note = noteMeta,
            onReuploadRestore = {
                scope.launch {
                    showInsertToast("正在重新上传恢复…")
                    val res = syncManager.restoreMissingNoteToCloud(noteMeta.id)
                    showInsertToast(res.message)
                }
            },
            onConfirmDeleteLocal = {
                onDeleteNote()
            },
            onDismiss = { showCloudMissingDialog = false }
        )
    }

    if (showSimpleConflictDialog) {
        SimpleConflictResolutionDialog(
            note = noteMeta,
            onResolve = { choice ->
                scope.launch {
                    showInsertToast("正在处理冲突并同步…")
                    val res = syncManager.resolveConflictSimple(noteMeta.id, choice)
                    showInsertToast(res.message)
                }
            },
            onDismiss = { showSimpleConflictDialog = false }
        )
    }

    if (showManualSyncTargetDialog) {
        val nbName = notebooks.find { it.id == currentNotebookId }?.name ?: "默认分册"
        ManualSyncTargetDialog(
            noteTitle = title,
            notebookName = nbName,
            configs = webDavConfigs,
            onConfirmUpload = { cfgId, bindNotebook ->
                scope.launch {
                    showInsertToast("正在上传至 WebDAV…")
                    val res = syncManager.uploadOneOffManual(
                        noteId = noteMeta.id,
                        configId = cfgId,
                        bindNotebook = bindNotebook
                    )
                    showInsertToast(res.message)
                }
            },
            onOpenWebDavSettings = onOpenWebDavSettings,
            onDismiss = { showManualSyncTargetDialog = false }
        )
    }

    if (showDeleteConfirm) {
        val isSyncedNote = WebDavSyncManager.resolveNoteConfig(
            noteMeta.copy(notebookId = currentNotebookId),
            notebooks,
            webDavConfigs
        ) != null
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("删除这篇笔记？") },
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
                    showDeleteConfirm = false
                    onDeleteNote()
                }) { Text("确认删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("取消") }
            }
        )
    }

    if (showReadOnlyExternalSaveDialog) {
        AlertDialog(
            onDismissRequest = { showReadOnlyExternalSaveDialog = false },
            title = { Text("当前文件为只读模式") },
            text = {
                Text(
                    activeExternalSession?.readOnlyReason
                        ?: "该来源文件不支持原位写回。您可以将修改另存为新的 .md 文件，或直接导入到 MistNote 书架。"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showReadOnlyExternalSaveDialog = false
                    val suggested = activeExternalSession?.displayName?.ifBlank { "外部文档.md" } ?: "外部文档.md"
                    saveAsExternalMdLauncher.launch(suggested)
                }) {
                    Text("另存为 .md", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        showReadOnlyExternalSaveDialog = false
                        showExternalImportNotebookDialog = true
                    }) {
                        Text("导入到书架")
                    }
                    TextButton(onClick = {
                        showReadOnlyExternalSaveDialog = false
                        discardDraftAndExitToReadMode()
                    }) {
                        Text("放弃更改", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        )
    }

    if (showExternalImportNotebookDialog && isExternalMode) {
        AlertDialog(
            onDismissRequest = { showExternalImportNotebookDialog = false },
            title = { Text("导入到哪个分册？") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    notebooks.forEach { nb ->
                        Surface(
                            onClick = {
                                showExternalImportNotebookDialog = false
                                val md = currentSerializedMarkdown()
                                val fileName = activeExternalSession?.displayName ?: "$title.md"
                                scope.launch {
                                    val localizedMd = withContext(Dispatchers.IO) {
                                        RelativeImageResolver.localizeMarkdownImagesForShelfImport(
                                            context = context,
                                            markdown = md,
                                            resCtx = imageResolutionContext,
                                            saveMedia = { bytes, name -> repository.saveMediaBytes(bytes, name) }
                                        )
                                    }
                                    val (impTitle, impBody) = ExternalMarkdownHelper.prepareImportTitleAndBody(localizedMd, fileName)
                                    val created = onImportExternalToShelf?.invoke(impTitle, impBody, nb.id)
                                    if (created != null) {
                                        showInsertToast("已导入到分册「${nb.name}」")
                                    } else {
                                        showInsertToast("导入失败")
                                    }
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(MistIcons.Book, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(nb.name)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showExternalImportNotebookDialog = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun EditorSearchPopup(
    visible: Boolean,
    isEditMode: Boolean,
    query: String,
    replaceText: String,
    caseSensitive: Boolean,
    useRegex: Boolean,
    matchCount: Int,
    activeMatchIndex: Int,
    regexError: String?,
    onQueryChange: (String) -> Unit,
    onReplaceTextChange: (String) -> Unit,
    onToggleCaseSensitive: () -> Unit,
    onToggleUseRegex: () -> Unit,
    onPrevMatch: () -> Unit,
    onNextMatch: () -> Unit,
    onReplaceCurrent: () -> Unit,
    onReplaceAll: () -> Unit,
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
        enter = slideInVertically(initialOffsetY = { -it }, animationSpec = MistMotion.smoothSpring()) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { -it }, animationSpec = MistMotion.gentleNoBounceSpring()) + fadeOut(),
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(50f)
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.97f),
            shadowElevation = 10.dp,
            tonalElevation = 4.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.48f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        placeholder = { Text(if (useRegex) "输入正则表达式…" else "页内搜索…", fontSize = 14.sp) },
                        leadingIcon = { Icon(MistIcons.Search, null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(28.dp)) {
                                    Icon(MistIcons.Close, contentDescription = "清空", modifier = Modifier.size(15.dp))
                                }
                            }
                        },
                        isError = regexError != null,
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(focusRequester)
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                        Icon(MistIcons.Close, contentDescription = "关闭搜索", modifier = Modifier.size(19.dp))
                    }
                }

                // Case-Sensitive (Aa), Regex (.*), Match Counter, and Prev/Next Navigation
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = caseSensitive,
                        onClick = onToggleCaseSensitive,
                        label = { Text("Aa 大小写", fontSize = 11.5.sp, maxLines = 1, softWrap = false) }
                    )
                    FilterChip(
                        selected = useRegex,
                        onClick = onToggleUseRegex,
                        label = { Text(".* 正则", fontSize = 11.5.sp, maxLines = 1, softWrap = false) }
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = when {
                            query.isEmpty() -> ""
                            regexError != null -> "正则错误"
                            matchCount == 0 -> "0/0"
                            else -> "${(activeMatchIndex.coerceIn(0, matchCount - 1)) + 1}/$matchCount"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (regexError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                    IconButton(
                        enabled = matchCount > 0,
                        onClick = onPrevMatch,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(MistIcons.ArrowUp, contentDescription = "上一个匹配", modifier = Modifier.size(17.dp))
                    }
                    IconButton(
                        enabled = matchCount > 0,
                        onClick = onNextMatch,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(MistIcons.ArrowDown, contentDescription = "下一个匹配", modifier = Modifier.size(17.dp))
                    }
                }

                if (regexError != null) {
                    Text(
                        text = regexError,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (isEditMode) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = replaceText,
                            onValueChange = onReplaceTextChange,
                            placeholder = { Text("替换为…", fontSize = 14.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            enabled = matchCount > 0 && regexError == null,
                            onClick = onReplaceCurrent
                        ) {
                            Text("替换", fontSize = 12.5.sp)
                        }
                        TextButton(
                            enabled = query.isNotEmpty() && regexError == null,
                            onClick = onReplaceAll
                        ) {
                            Text("全部", fontSize = 12.5.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CircularTopBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    desc: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = if (enabled) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.50f)
        },
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (enabled) 0.35f else 0.16f)
        ),
        modifier = Modifier.size(38.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = desc,
                tint = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.30f),
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
private fun RenderTyporaBlockItem(
    block: EditorBlock,
    isSingleBlock: Boolean,
    tocHeadings: List<EditorBlock.Heading>,
    isEditMode: Boolean,
    isFocused: Boolean,
    pendingFocus: Boolean,
    pendingCursorPos: Int?,
    focusRequestNonce: Long,
    isActiveTable: Boolean,
    callbacks: EditorBlockCallbacks,
    imageResolutionContext: ImageResolutionContext = ImageResolutionContext(),
    imageReloadNonce: Int = 0,
    onRequestAuthorizeImageDir: (() -> Unit)? = null
) {
    when (block) {
        is EditorBlock.Heading -> {
            val hStyle = when (block.level) {
                1 -> MaterialTheme.typography.headlineMedium.copy(fontSize = 25.sp, fontWeight = FontWeight.Bold)
                2 -> MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp, fontWeight = FontWeight.Bold)
                3 -> MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                4 -> MaterialTheme.typography.bodyLarge.copy(fontSize = 16.5.sp, fontWeight = FontWeight.SemiBold)
                else -> MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }.copy(color = MaterialTheme.colorScheme.onSurface)

            Column(modifier = Modifier.fillMaxWidth().padding(top = if (block.level <= 2) 8.dp else 4.dp)) {
                EditableTyporaRichLine(
                    blockId = block.id,
                    rawText = block.text,
                    placeholder = if (isEditMode) "${"#".repeat(block.level)} 标题 ${block.level}" else "",
                    textStyle = hStyle,
                    isEditMode = isEditMode,
                    isFocused = isFocused,
                    pendingFocus = pendingFocus,
                    pendingCursorPos = pendingCursorPos,
                    focusRequestNonce = focusRequestNonce,
                    callbacks = callbacks
                )
                if (block.level == 1) {
                    HorizontalDivider(
                        modifier = Modifier.padding(top = 6.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )
                }
            }
        }

        is EditorBlock.Paragraph -> {
            val hint = when {
                !isEditMode && isSingleBlock && block.text.isEmpty() -> "双击或长按此处开始输入正文…"
                isEditMode && isSingleBlock -> "轻触输入正文，或点击下方控件岛插入公式与排版…"
                else -> ""
            }
            EditableTyporaRichLine(
                blockId = block.id,
                rawText = block.text,
                placeholder = hint,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                isEditMode = isEditMode,
                isFocused = isFocused,
                pendingFocus = pendingFocus,
                pendingCursorPos = pendingCursorPos,
                focusRequestNonce = focusRequestNonce,
                callbacks = callbacks
            )
        }

        is EditorBlock.ListItem -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = (block.indent * 18).dp),
                verticalAlignment = Alignment.Top
            ) {
                when (block.kind) {
                    ListKind.BULLET -> {
                        Text(
                            text = "•",
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 1.dp, end = 10.dp)
                        )
                    }
                    ListKind.ORDERED -> {
                        Text(
                            text = "${block.orderNumber}.",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 1.dp, end = 8.dp)
                        )
                    }
                    ListKind.TASK -> {
                        Checkbox(
                            checked = block.checked,
                            enabled = true,
                            onCheckedChange = { checked -> callbacks.onToggleTaskChecked(block.id, checked) },
                            modifier = Modifier
                                .size(26.dp)
                                .padding(top = 2.dp, end = 6.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                }

                val itemStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = if (block.kind == ListKind.TASK && block.checked) {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    textDecoration = if (block.kind == ListKind.TASK && block.checked) TextDecoration.LineThrough else TextDecoration.None
                )

                EditableTyporaRichLine(
                    blockId = block.id,
                    rawText = block.text,
                    placeholder = if (isEditMode) (if (block.kind == ListKind.TASK) "待办事项…" else "列表项…") else "",
                    textStyle = itemStyle,
                    isEditMode = isEditMode,
                    isFocused = isFocused,
                    pendingFocus = pendingFocus,
                    pendingCursorPos = pendingCursorPos,
                    focusRequestNonce = focusRequestNonce,
                    callbacks = callbacks,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        is EditorBlock.Quote -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topEnd = 12.dp, bottomEnd = 12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.88f))
            ) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .heightIn(min = 38.dp)
                        .background(MaterialTheme.colorScheme.primary)
                )
                Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp).weight(1f)) {
                    EditableTyporaRichLine(
                        blockId = block.id,
                        rawText = block.text,
                        placeholder = if (isEditMode) "引用文字…" else "",
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontStyle = FontStyle.Italic
                        ),
                        isEditMode = isEditMode,
                        isFocused = isFocused,
                        pendingFocus = pendingFocus,
                        pendingCursorPos = pendingCursorPos,
                        focusRequestNonce = focusRequestNonce,
                        callbacks = callbacks
                    )
                }
            }
        }

        is EditorBlock.Alert -> {
            val accent = when (block.kind) {
                AlertKind.NOTE -> MaterialTheme.colorScheme.primary
                AlertKind.TIP -> MaterialTheme.colorScheme.tertiary
                AlertKind.IMPORTANT -> MaterialTheme.colorScheme.secondary
                AlertKind.WARNING -> lerp(Color(0xFFD97706), MaterialTheme.colorScheme.tertiary, 0.35f)
                AlertKind.CAUTION -> MaterialTheme.colorScheme.error
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = accent.copy(alpha = 0.09f),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.32f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            onClick = {
                                if (isEditMode) {
                                    val entries = AlertKind.entries
                                    val next = entries[(entries.indexOf(block.kind) + 1) % entries.size]
                                    callbacks.onUpdateBlockDirect(block.id, block.copy(kind = next))
                                }
                            },
                            enabled = isEditMode,
                            shape = CircleShape,
                            color = accent.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = if (isEditMode) "${block.kind.title} ↻" else block.kind.title,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = accent,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        if (isEditMode) {
                            IconButton(onClick = { callbacks.onDeleteBlock(block.id) }, modifier = Modifier.size(26.dp)) {
                                Icon(MistIcons.Close, contentDescription = "移除提示块", modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    EditableTyporaRichLine(
                        blockId = block.id,
                        rawText = block.text,
                        placeholder = if (isEditMode) "提示内容…" else "",
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                        isEditMode = isEditMode,
                        isFocused = isFocused,
                        pendingFocus = pendingFocus,
                        pendingCursorPos = pendingCursorPos,
                        focusRequestNonce = focusRequestNonce,
                        callbacks = callbacks
                    )
                }
            }
        }

        is EditorBlock.CodeFence -> {
            val isDark = MaterialTheme.colorScheme.background.luminanceApprox() < 0.35f
            val isMermaid = isMermaidLanguage(block.language)
            var showLangMenu by remember(block.id) { mutableStateOf(false) }
            var showCustomLangDialog by remember(block.id) { mutableStateOf(false) }
            var showMermaidPreview by remember(block.id, isMermaid) { mutableStateOf(true) }
            var debouncedMermaidCode by remember(block.id) { mutableStateOf(block.code) }

            LaunchedEffect(block.code, isMermaid, isEditMode) {
                if (isMermaid && isEditMode) {
                    delay(450L)
                    debouncedMermaidCode = block.code
                } else {
                    debouncedMermaidCode = block.code
                }
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(isEditMode, block.id) {
                        if (!isEditMode) {
                            detectTapGestures(
                                onDoubleTap = { callbacks.onEnterEditFromReadOnly(block.id) },
                                onLongPress = { callbacks.onEnterEditFromReadOnly(block.id) }
                            )
                        }
                    }
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box {
                            Surface(
                                onClick = { if (isEditMode) showLangMenu = true },
                                enabled = isEditMode,
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = if (isEditMode) "${block.language} ▾" else block.language,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }

                            DropdownMenu(
                                expanded = showLangMenu,
                                onDismissRequest = { showLangMenu = false },
                                shape = RoundedCornerShape(16.dp),
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.heightIn(max = 320.dp)
                            ) {
                                DropdownMenuItem(
                                    text = { Text("自定义语言…", fontWeight = FontWeight.Medium) },
                                    leadingIcon = { Icon(MistIcons.Edit, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    onClick = {
                                        showLangMenu = false
                                        showCustomLangDialog = true
                                    }
                                )
                                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                                CODE_FENCE_PRESET_LANGS.forEach { lang ->
                                    val selected = block.language.equals(lang, ignoreCase = true)
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = lang,
                                                fontFamily = FontFamily.Monospace,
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
                                            showLangMenu = false
                                            callbacks.onUpdateBlockDirect(block.id, block.copy(language = lang))
                                        }
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.weight(1f))

                        if (isMermaid) {
                            if (isEditMode) {
                                Surface(
                                    onClick = { showMermaidPreview = !showMermaidPreview },
                                    shape = CircleShape,
                                    color = if (showMermaidPreview) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainer
                                    },
                                    modifier = Modifier.padding(end = 6.dp)
                                ) {
                                    Text(
                                        text = if (showMermaidPreview) "收起预览" else "预览",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (showMermaidPreview) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            if (block.code.isNotBlank()) {
                                Surface(
                                    onClick = { callbacks.onPreviewMermaid(block.code) },
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.padding(end = 6.dp)
                                ) {
                                    Text(
                                        text = "全屏",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        IconButton(onClick = { callbacks.onCopyCode(block.code) }, modifier = Modifier.size(28.dp)) {
                            Icon(MistIcons.Copy, contentDescription = "复制代码", modifier = Modifier.size(16.dp))
                        }
                        if (isEditMode) {
                            IconButton(onClick = { callbacks.onDeleteBlock(block.id) }, modifier = Modifier.size(28.dp)) {
                                Icon(MistIcons.Close, contentDescription = "删除代码块", modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    if (!isEditMode && isMermaid) {
                        if (block.code.isBlank()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "◇ 空白 Mermaid 图表",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(8.dp)
                            ) {
                                MermaidDiagramView(
                                    code = block.code,
                                    isDark = isDark,
                                    primaryColor = MaterialTheme.colorScheme.primary,
                                    surfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    onSurfaceColor = MaterialTheme.colorScheme.onSurface,
                                    outlineColor = MaterialTheme.colorScheme.outlineVariant,
                                    interactiveZoom = false
                                )
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .pointerInput(block.id, block.code) {
                                            detectTapGestures(
                                                onTap = { callbacks.onPreviewMermaid(block.code) },
                                                onDoubleTap = { callbacks.onEnterEditFromReadOnly(block.id) },
                                                onLongPress = { callbacks.onEnterEditFromReadOnly(block.id) }
                                            )
                                        }
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(12.dp)
                        ) {
                            val lineCount = block.code.lines().size.coerceAtLeast(1)
                            Text(
                                text = (1..lineCount).joinToString("\n"),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.5.sp,
                                lineHeight = 20.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.padding(end = 12.dp)
                            )
                            if (!isEditMode) {
                                val highlightedCode = remember(block.code, isDark) {
                                    CodeSyntaxHighlighter.highlight(block.code, isDark)
                                }
                                Text(
                                    text = highlightedCode,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 13.5.sp,
                                    lineHeight = 20.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            } else {
                                EditableCodeFenceField(
                                    blockId = block.id,
                                    code = block.code,
                                    isMermaid = isMermaid,
                                    isDark = isDark,
                                    onCodeChange = { updatedCode ->
                                        callbacks.onUpdateBlockDirect(block.id, block.copy(code = updatedCode))
                                    },
                                    onCodeFocused = { callbacks.onSelectCodeBlock(block.id) },
                                    onReportCursorBounds = callbacks.onReportCursorBounds
                                )
                            }
                        }

                        if (isEditMode && isMermaid && showMermaidPreview && debouncedMermaidCode.isNotBlank()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(8.dp)
                            ) {
                                Text(
                                    text = "Mermaid 实时预览（点击放大）",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    MermaidDiagramView(
                                        code = debouncedMermaidCode,
                                        isDark = isDark,
                                        primaryColor = MaterialTheme.colorScheme.primary,
                                        surfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        onSurfaceColor = MaterialTheme.colorScheme.onSurface,
                                        outlineColor = MaterialTheme.colorScheme.outlineVariant,
                                        interactiveZoom = false
                                    )
                                    Box(
                                        modifier = Modifier
                                            .matchParentSize()
                                            .clickable { callbacks.onPreviewMermaid(debouncedMermaidCode) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (showCustomLangDialog) {
                var customLangDraft by remember(block.id) { mutableStateOf(block.language) }
                AlertDialog(
                    onDismissRequest = { showCustomLangDialog = false },
                    title = { Text("自定义代码语言") },
                    text = {
                        OutlinedTextField(
                            value = customLangDraft,
                            onValueChange = { customLangDraft = it },
                            label = { Text("语言标识") },
                            placeholder = { Text("如：matlab、dockerfile、latex") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            val cleaned = customLangDraft.trim().ifBlank { "plain" }
                            callbacks.onUpdateBlockDirect(block.id, block.copy(language = cleaned))
                            showCustomLangDialog = false
                        }) {
                            Text("确定")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showCustomLangDialog = false }) {
                            Text("取消")
                        }
                    }
                )
            }
        }

        is EditorBlock.MathDisplay -> {
            val slot = remember(block.latex) { LatexCodec.parseLatex(block.latex) }
            val hScroll = rememberScrollState()
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.90f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(isEditMode, block.id, block.latex) {
                        detectTapGestures(
                            onDoubleTap = if (!isEditMode) {
                                { callbacks.onEnterEditFromReadOnly(block.id) }
                            } else null,
                            onLongPress = if (!isEditMode) {
                                { callbacks.onEnterEditFromReadOnly(block.id) }
                            } else null,
                            onTap = {
                                if (isEditMode) callbacks.onOpenDisplayMathEditor(block.id, block.latex)
                            }
                        )
                    }
            ) {
                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 12.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalEdgeFade(hScroll, fadeWidth = 22.dp)
                            .horizontalScroll(hScroll),
                        contentAlignment = Alignment.Center
                    ) {
                        if (block.latex.isBlank()) {
                            Text(
                                text = if (isEditMode) "∑ 点击打开可视化结构化公式编辑器" else "∑ 空白数学公式",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            MathFormulaCanvas(
                                slot = slot,
                                fontSize = 22.sp,
                                interactive = false
                            )
                        }
                    }
                    if (isEditMode) {
                        IconButton(
                            onClick = { callbacks.onDeleteBlock(block.id) },
                            modifier = Modifier.align(Alignment.TopEnd).size(24.dp)
                        ) {
                            Icon(
                                MistIcons.Close,
                                contentDescription = "移除公式块",
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                            )
                        }
                    }
                }
            }
        }

        is EditorBlock.Table -> {
            val tableHScroll = rememberScrollState()
            val dividerColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.48f)
            val colCount = block.headers.size.coerceAtLeast(1)
            var pendingFocusCell by remember(block.id) { mutableStateOf<Pair<Int, Int>?>(null) }
            Column(modifier = Modifier.fillMaxWidth()) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val colWidth = if (colCount <= 3) {
                        (maxWidth / colCount).coerceAtLeast(96.dp)
                    } else {
                        maxOf(124.dp, maxWidth / colCount)
                    }
                    val totalTableWidth = colWidth * colCount

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.92f),
                        border = BorderStroke(
                            width = if (isActiveTable) 1.5.dp else 1.dp,
                            color = if (isActiveTable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (!isEditMode) {
                                    Modifier.pointerInput(block.id) {
                                        detectTapGestures(
                                            onDoubleTap = { callbacks.onEnterEditFromReadOnly(block.id) },
                                            onLongPress = { callbacks.onEnterEditFromReadOnly(block.id) }
                                        )
                                    }
                                } else {
                                    Modifier
                                }
                            )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalEdgeFade(tableHScroll, fadeWidth = 18.dp)
                                .horizontalScroll(tableHScroll)
                        ) {
                            Column(modifier = Modifier.width(totalTableWidth)) {
                                // Header Row (uniform IntrinsicSize.Max cell height)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(IntrinsicSize.Max)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                ) {
                                    block.headers.forEachIndexed { colIdx, hText ->
                                        val align = block.alignments.getOrNull(colIdx) ?: TableAlign.LEFT
                                        val headerFocusRequester = remember(block.id, colIdx) { FocusRequester() }
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .then(
                                                    if (isEditMode) {
                                                        Modifier.clickable(
                                                            interactionSource = remember { MutableInteractionSource() },
                                                            indication = null
                                                        ) {
                                                            callbacks.onSelectTable(block.id)
                                                            try {
                                                                headerFocusRequester.requestFocus()
                                                            } catch (_: Exception) {
                                                            }
                                                        }
                                                    } else {
                                                        Modifier
                                                    }
                                                )
                                                .padding(horizontal = 10.dp, vertical = 9.dp),
                                            contentAlignment = Alignment.CenterStart
                                        ) {
                                            if (!isEditMode) {
                                                RenderedInlineMarkdownCellText(
                                                    markdown = hText,
                                                    style = MaterialTheme.typography.labelLarge.copy(
                                                        fontSize = 13.5.sp,
                                                        lineHeight = 19.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        textAlign = align.toComposeAlign()
                                                    ),
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                            } else {
                                                EditableTableCellField(
                                                    blockId = block.id,
                                                    cellKey = "h_$colIdx",
                                                    text = hText,
                                                    placeholder = "",
                                                    textStyle = MaterialTheme.typography.labelLarge.copy(
                                                        fontSize = 13.5.sp,
                                                        lineHeight = 19.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        textAlign = align.toComposeAlign()
                                                    ),
                                                    focusRequester = headerFocusRequester,
                                                    shouldRequestFocus = false,
                                                    onConsumeFocusRequest = {},
                                                    onCellFocused = { callbacks.onSelectTable(block.id) },
                                                    onTextChange = { updatedCell ->
                                                        callbacks.onSelectTable(block.id)
                                                        val newHeaders = block.headers.toMutableList()
                                                        newHeaders[colIdx] = updatedCell
                                                        callbacks.onUpdateBlockDirect(block.id, block.copy(headers = newHeaders))
                                                    },
                                                    onReportCursorBounds = callbacks.onReportCursorBounds
                                                )
                                            }
                                        }
                                        if (colIdx < colCount - 1) {
                                            Box(
                                                modifier = Modifier
                                                    .width(0.8.dp)
                                                    .fillMaxHeight()
                                                    .background(dividerColor)
                                            )
                                        }
                                    }
                                }
                                HorizontalDivider(thickness = 0.8.dp, color = dividerColor)

                                // Body Rows (uniform IntrinsicSize.Max cell height + inline Markdown rendering)
                                block.rows.forEachIndexed { rowIdx, rowCells ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(IntrinsicSize.Max)
                                            .background(
                                                if (rowIdx % 2 == 1) {
                                                    MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.42f)
                                                } else {
                                                    Color.Transparent
                                                }
                                            )
                                    ) {
                                        for (colIdx in block.headers.indices) {
                                            val cellVal = rowCells.getOrNull(colIdx).orEmpty()
                                            val align = block.alignments.getOrNull(colIdx) ?: TableAlign.LEFT
                                            val cellFocusRequester = remember(block.id, rowIdx, colIdx) { FocusRequester() }
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                                    .then(
                                                        if (isEditMode) {
                                                            Modifier.clickable(
                                                                interactionSource = remember { MutableInteractionSource() },
                                                                indication = null
                                                            ) {
                                                                callbacks.onSelectTable(block.id)
                                                                try {
                                                                    cellFocusRequester.requestFocus()
                                                                } catch (_: Exception) {
                                                                }
                                                            }
                                                        } else {
                                                            Modifier
                                                        }
                                                    )
                                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                                contentAlignment = Alignment.CenterStart
                                            ) {
                                                if (!isEditMode) {
                                                    RenderedInlineMarkdownCellText(
                                                        markdown = cellVal.ifEmpty { "—" },
                                                        style = MaterialTheme.typography.bodyMedium.copy(
                                                            fontSize = 13.5.sp,
                                                            lineHeight = 19.sp,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            textAlign = align.toComposeAlign()
                                                        ),
                                                        modifier = Modifier.fillMaxWidth()
                                                    )
                                                } else {
                                                    val shouldFocusThisCell = pendingFocusCell == (rowIdx to colIdx)
                                                    EditableTableCellField(
                                                        blockId = block.id,
                                                        cellKey = "r_${rowIdx}_c_${colIdx}",
                                                        text = cellVal,
                                                        placeholder = "—",
                                                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                                                            fontSize = 13.5.sp,
                                                            lineHeight = 19.sp,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            textAlign = align.toComposeAlign()
                                                        ),
                                                        focusRequester = cellFocusRequester,
                                                        shouldRequestFocus = shouldFocusThisCell,
                                                        onConsumeFocusRequest = {
                                                            if (pendingFocusCell == (rowIdx to colIdx)) {
                                                                pendingFocusCell = null
                                                            }
                                                        },
                                                        onCellFocused = { callbacks.onSelectTable(block.id) },
                                                        onTextChange = { updatedVal ->
                                                            callbacks.onSelectTable(block.id)
                                                            val newRows = block.rows.mapIndexed { rI, rList ->
                                                                if (rI == rowIdx) {
                                                                    List(block.headers.size) { cI ->
                                                                        if (cI == colIdx) updatedVal else rList.getOrNull(cI).orEmpty()
                                                                    }
                                                                } else rList
                                                            }
                                                            callbacks.onUpdateBlockDirect(block.id, block.copy(rows = newRows))
                                                        },
                                                        onReportCursorBounds = callbacks.onReportCursorBounds
                                                    )
                                                }
                                            }
                                            if (colIdx < colCount - 1) {
                                                Box(
                                                    modifier = Modifier
                                                        .width(0.8.dp)
                                                        .fillMaxHeight()
                                                        .background(dividerColor)
                                                )
                                            }
                                        }
                                    }
                                    if (rowIdx < block.rows.lastIndex) {
                                        HorizontalDivider(thickness = 0.8.dp, color = dividerColor)
                                    }
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = isActiveTable && isEditMode) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TableActionChip("+ 行") {
                            val newRow = List(block.headers.size) { "" }
                            val newRowIndex = block.rows.size
                            callbacks.onUpdateBlockDirect(block.id, block.copy(rows = block.rows + listOf(newRow)))
                            pendingFocusCell = newRowIndex to 0
                        }
                        TableActionChip("- 行") {
                            if (block.rows.size > 1) {
                                callbacks.onUpdateBlockDirect(block.id, block.copy(rows = block.rows.dropLast(1)))
                            }
                        }
                        TableActionChip("+ 列") {
                            callbacks.onUpdateBlockDirect(
                                block.id,
                                block.copy(
                                    headers = block.headers + "新列",
                                    alignments = block.alignments + TableAlign.LEFT,
                                    rows = block.rows.map { it + "" }
                                )
                            )
                        }
                        TableActionChip("- 列") {
                            if (block.headers.size > 1) {
                                callbacks.onUpdateBlockDirect(
                                    block.id,
                                    block.copy(
                                        headers = block.headers.dropLast(1),
                                        alignments = block.alignments.dropLast(1),
                                        rows = block.rows.map { it.dropLast(1) }
                                    )
                                )
                            }
                        }
                        TableActionChip("对齐") {
                            val cycled = block.alignments.map {
                                when (it) {
                                    TableAlign.LEFT -> TableAlign.CENTER
                                    TableAlign.CENTER -> TableAlign.RIGHT
                                    TableAlign.RIGHT -> TableAlign.LEFT
                                }
                            }
                            callbacks.onUpdateBlockDirect(block.id, block.copy(alignments = cycled))
                        }
                        Spacer(Modifier.weight(1f))
                        TableActionChip("删除", isDanger = true, onClick = { callbacks.onDeleteBlock(block.id) })
                    }
                }
            }
        }

        is EditorBlock.Image -> {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.90f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(10.dp)
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        LocalMarkdownImage(
                            path = block.uriOrPath,
                            alt = block.alt,
                            maxHeight = 440.dp,
                            cornerRadius = 12.dp,
                            imageResolutionContext = imageResolutionContext,
                            imageReloadNonce = imageReloadNonce,
                            onRequestAuthorizeImageDir = onRequestAuthorizeImageDir,
                            modifier = Modifier
                                .fillMaxWidth()
                                .pointerInput(isEditMode, block.id, block.uriOrPath) {
                                    detectTapGestures(
                                        onDoubleTap = if (!isEditMode) {
                                            { callbacks.onEnterEditFromReadOnly(block.id) }
                                        } else null,
                                        onLongPress = if (!isEditMode) {
                                            { callbacks.onEnterEditFromReadOnly(block.id) }
                                        } else null,
                                        onTap = { callbacks.onPreviewImage(block.uriOrPath) }
                                    )
                                }
                        )
                        if (isEditMode) {
                            IconButton(
                                onClick = { callbacks.onDeleteBlock(block.id) },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(28.dp)
                                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f), CircleShape)
                            ) {
                                Icon(MistIcons.Close, contentDescription = "移除图片", tint = MaterialTheme.colorScheme.inverseOnSurface, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                    if (block.alt.isNotBlank() || isEditMode) {
                        Spacer(Modifier.height(6.dp))
                        if (!isEditMode) {
                            Text(
                                text = block.alt,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        } else {
                            BasicTextField(
                                value = block.alt,
                                onValueChange = { callbacks.onUpdateBlockDirect(block.id, block.copy(alt = it)) },
                                textStyle = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        is EditorBlock.Toc -> {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.90f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(MistIcons.OutlineToc, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("目录 [TOC]", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.weight(1f))
                        if (isEditMode) {
                            IconButton(onClick = { callbacks.onDeleteBlock(block.id) }, modifier = Modifier.size(24.dp)) {
                                Icon(MistIcons.Close, null, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    if (tocHeadings.isEmpty()) {
                        Text("暂无标题段落", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        tocHeadings.forEach { h ->
                            Text(
                                text = "• ${h.text.ifBlank { "未命名标题" }}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { callbacks.onJumpToHeading(h.id) }
                                    .padding(start = ((h.level - 1) * 14).dp, top = 3.dp, bottom = 3.dp)
                            )
                        }
                    }
                }
            }
        }

        is EditorBlock.Divider -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp)
                    .then(if (isEditMode) Modifier.clickable { callbacks.onDeleteBlock(block.id) } else Modifier),
                contentAlignment = Alignment.Center
            ) {
                HorizontalDivider(thickness = 1.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
            }
        }

        is EditorBlock.FootnoteDef -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "[^${block.label}]: ",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontFamily = FontFamily.Monospace
                )
                EditableTyporaRichLine(
                    blockId = block.id,
                    rawText = block.text,
                    placeholder = if (isEditMode) "脚注解释…" else "",
                    textStyle = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                    isEditMode = isEditMode,
                    isFocused = isFocused,
                    pendingFocus = pendingFocus,
                    pendingCursorPos = pendingCursorPos,
                    focusRequestNonce = focusRequestNonce,
                    callbacks = callbacks,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun EditableTyporaRichLine(
    blockId: String,
    rawText: String,
    placeholder: String,
    textStyle: TextStyle,
    isEditMode: Boolean,
    isFocused: Boolean,
    pendingFocus: Boolean,
    pendingCursorPos: Int?,
    focusRequestNonce: Long,
    callbacks: EditorBlockCallbacks,
    modifier: Modifier = Modifier
) {
    if (!isEditMode || (!isFocused && !pendingFocus)) {
        val readOnlyEnterAction = remember(blockId, isEditMode, callbacks) {
            if (!isEditMode) {
                { callbacks.onEnterEditFromReadOnly(blockId) }
            } else {
                null
            }
        }
        RenderedInlineMarkdownText(
            markdown = rawText,
            style = textStyle,
            placeholder = placeholder,
            allowSingleTapFocus = isEditMode,
            onFocusBlock = { tappedRawCursor -> callbacks.onFocusBlockAt(blockId, tappedRawCursor) },
            onDoubleTapBlock = readOnlyEnterAction,
            onLongPressBlock = readOnlyEnterAction,
            onEditInlineMath = if (isEditMode) {
                { range, latex -> callbacks.onOpenInlineMathEditor(blockId, range, latex) }
            } else null,
            modifier = modifier.fillMaxWidth()
        )
        return
    }

    val focusRequester = remember { FocusRequester() }
    var tfv by remember(blockId, isFocused) {
        val pos = (pendingCursorPos ?: rawText.length).coerceIn(0, rawText.length)
        mutableStateOf(TextFieldValue(rawText, TextRange(pos)))
    }
    var latestTextLayout by remember(blockId) { mutableStateOf<TextLayoutResult?>(null) }
    var fieldCoords by remember(blockId) { mutableStateOf<LayoutCoordinates?>(null) }
    // Single-fire Enter guard preventing duplicate IME batchEdit / finishComposingText callbacks
    var enterConsumedInCycle by remember(blockId, focusRequestNonce) { mutableStateOf(false) }

    fun pushCursorBounds(shouldNudge: Boolean) {
        if (!isFocused) return
        val layout = latestTextLayout ?: return
        val coords = fieldCoords?.takeIf { it.isAttached } ?: return
        val maxIdx = layout.layoutInput.text.length
        val safeOffset = tfv.selection.end.coerceIn(0, maxIdx)
        val cursorRect = layout.getCursorRect(safeOffset)
        val topY = coords.localToWindow(Offset(0f, cursorRect.top)).y
        val botY = coords.localToWindow(Offset(0f, cursorRect.bottom)).y
        callbacks.onReportCursorBounds(blockId, topY, botY, shouldNudge)
    }

    if (tfv.text != rawText && tfv.composition == null) {
        val safeCursor = (pendingCursorPos ?: tfv.selection.end).coerceIn(0, rawText.length)
        tfv = TextFieldValue(rawText, TextRange(safeCursor))
    }

    LaunchedEffect(isFocused, tfv.text, tfv.selection.end, latestTextLayout) {
        if (isFocused) {
            pushCursorBounds(shouldNudge = true)
        }
    }

    LaunchedEffect(pendingFocus, isFocused, focusRequestNonce) {
        if (pendingFocus || isFocused) {
            enterConsumedInCycle = false
            if (pendingCursorPos != null) {
                val safe = pendingCursorPos.coerceIn(0, rawText.length)
                tfv = TextFieldValue(rawText, TextRange(safe))
            }
            try {
                focusRequester.requestFocus()
            } catch (_: Exception) {
            }
            callbacks.onConsumePendingFocus(blockId)
        }
    }

    val colorScheme = MaterialTheme.colorScheme
    val visualTrans = remember(colorScheme) {
        TyporaLiveVisualTransformation(
            markerColor = colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
            codeBgColor = colorScheme.surfaceContainerHighest,
            codeTextColor = colorScheme.primary,
            highlightBgColor = colorScheme.tertiaryContainer,
            highlightTextColor = colorScheme.onTertiaryContainer,
            linkColor = colorScheme.primary,
            mathColor = colorScheme.tertiary,
            mathBgColor = colorScheme.tertiaryContainer.copy(alpha = 0.35f)
        )
    }

    val activeInlineMath = remember(tfv.text, tfv.selection.end) {
        findInlineMathAtCursor(tfv.text, tfv.selection.end)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        AnimatedVisibility(
            visible = activeInlineMath != null,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            if (activeInlineMath != null) {
                Surface(
                    onClick = { callbacks.onOpenInlineMathEditor(blockId, activeInlineMath.range, activeInlineMath.latex) },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.padding(bottom = 4.dp)
                ) {
                    Text(
                        text = "∑ 用模板编辑此行内公式",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        BasicTextField(
            value = tfv,
            onValueChange = { updated ->
                val prevText = tfv.text
                val newText = updated.text

                // Real-Time Render Mode Paste: parse pasted Markdown as if pasted in Markdown Source Mode!
                // Note: Do NOT gate on `updated.composition == null`, because Android IMEs frequently attach
                // a composing span when pasting from clipboard!
                if (newText != prevText && isFocused) {
                    val handledAsPaste = callbacks.onTryPaste(blockId, prevText, newText)
                    if (handledAsPaste) {
                        enterConsumedInCycle = true
                        tfv = TextFieldValue(prevText, TextRange(0))
                        return@BasicTextField
                    }
                }

                if (newText.contains('\n')) {
                    if (!enterConsumedInCycle && isFocused) {
                        enterConsumedInCycle = true
                        val nlIdx = newText.indexOf('\n')
                        val before = newText.substring(0, nlIdx)
                        val after = newText.substring(nlIdx + 1).replace("\n", "")
                        // Immediately strip '\n' from local TextFieldValue so any trailing IME batch callback
                        // NEVER sees '\n' a second time!
                        val cleanLocalText = if (nlIdx == 0 && after.isNotEmpty()) after else before
                        tfv = TextFieldValue(cleanLocalText, TextRange(0))
                        callbacks.onEnterPressed(blockId, nlIdx, before, after)
                    }
                    return@BasicTextField
                }

                val wasEmpty = prevText.isEmpty()
                tfv = updated
                callbacks.onTextFieldValueChanged(blockId, updated)
                if (wasEmpty && updated.text.isEmpty()) {
                    callbacks.onBackspaceAtStart(blockId)
                }
            },
            textStyle = textStyle,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            visualTransformation = visualTrans,
            onTextLayout = { result ->
                latestTextLayout = result
                pushCursorBounds(shouldNudge = false)
            },
            decorationBox = { inner ->
                Box {
                    if (tfv.text.isEmpty() && placeholder.isNotEmpty()) {
                        Text(
                            text = placeholder,
                            style = textStyle.copy(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f))
                        )
                    }
                    inner()
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .onGloballyPositioned { coords ->
                    fieldCoords = coords
                    pushCursorBounds(shouldNudge = false)
                }
                .onFocusChanged { st -> if (st.isFocused && !isFocused) callbacks.onFocusBlockAt(blockId, tfv.selection.end) }
                .onPreviewKeyEvent { ev ->
                    if (ev.type == KeyEventType.KeyDown && ev.key == Key.Backspace &&
                        tfv.selection.collapsed && tfv.selection.start == 0
                    ) {
                        callbacks.onBackspaceAtStart(blockId)
                        true
                    } else {
                        false
                    }
                }
        )
    }
}

@Composable
private fun EditableTableCellField(
    blockId: String,
    cellKey: String,
    text: String,
    placeholder: String,
    textStyle: TextStyle,
    focusRequester: FocusRequester,
    shouldRequestFocus: Boolean,
    onConsumeFocusRequest: () -> Unit,
    onCellFocused: () -> Unit,
    onTextChange: (String) -> Unit,
    onReportCursorBounds: (blockId: String, topY: Float, bottomY: Float, shouldNudge: Boolean) -> Unit
) {
    var tfv by remember(blockId, cellKey) {
        mutableStateOf(TextFieldValue(text, TextRange(text.length)))
    }
    if (tfv.text != text && tfv.composition == null) {
        val safeCursor = tfv.selection.end.coerceIn(0, text.length)
        tfv = TextFieldValue(text, TextRange(safeCursor))
    }
    var isCellFocused by remember(blockId, cellKey) { mutableStateOf(false) }
    var latestTextLayout by remember(blockId, cellKey) { mutableStateOf<TextLayoutResult?>(null) }
    var fieldCoords by remember(blockId, cellKey) { mutableStateOf<LayoutCoordinates?>(null) }

    fun pushCursorBounds(shouldNudge: Boolean) {
        if (!isCellFocused) return
        val layout = latestTextLayout ?: return
        val coords = fieldCoords?.takeIf { it.isAttached } ?: return
        val maxIdx = layout.layoutInput.text.length
        val safeOffset = tfv.selection.end.coerceIn(0, maxIdx)
        val cursorRect = layout.getCursorRect(safeOffset)
        val topY = coords.localToWindow(Offset(0f, cursorRect.top)).y
        val botY = coords.localToWindow(Offset(0f, cursorRect.bottom)).y
        onReportCursorBounds(blockId, topY, botY, shouldNudge)
    }

    LaunchedEffect(shouldRequestFocus) {
        if (shouldRequestFocus) {
            withFrameNanos { }
            try {
                focusRequester.requestFocus()
            } catch (_: Exception) {
            }
            onConsumeFocusRequest()
        }
    }

    LaunchedEffect(isCellFocused, tfv.text, tfv.selection.end, latestTextLayout) {
        if (isCellFocused) {
            pushCursorBounds(shouldNudge = true)
        }
    }

    BasicTextField(
        value = tfv,
        onValueChange = { updated ->
            tfv = updated
            if (updated.text != text) {
                onTextChange(updated.text)
            }
        },
        textStyle = textStyle,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        onTextLayout = { result ->
            latestTextLayout = result
            pushCursorBounds(shouldNudge = false)
        },
        decorationBox = { inner ->
            Box(modifier = Modifier.fillMaxWidth()) {
                if (tfv.text.isEmpty() && placeholder.isNotEmpty()) {
                    Text(placeholder, color = MaterialTheme.colorScheme.outlineVariant, fontSize = 12.sp)
                }
                inner()
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .onGloballyPositioned { coords ->
                fieldCoords = if (coords.isAttached) coords else null
                pushCursorBounds(shouldNudge = false)
            }
            .onFocusChanged { st ->
                val gained = st.isFocused && !isCellFocused
                isCellFocused = st.isFocused
                if (gained) {
                    onCellFocused()
                    pushCursorBounds(shouldNudge = true)
                }
            }
    )
}

@Composable
private fun EditableCodeFenceField(
    blockId: String,
    code: String,
    isMermaid: Boolean,
    isDark: Boolean,
    onCodeChange: (String) -> Unit,
    onCodeFocused: () -> Unit,
    onReportCursorBounds: (blockId: String, topY: Float, bottomY: Float, shouldNudge: Boolean) -> Unit
) {
    var tfv by remember(blockId) {
        mutableStateOf(TextFieldValue(code, TextRange(code.length)))
    }
    if (tfv.text != code && tfv.composition == null) {
        val safeCursor = tfv.selection.end.coerceIn(0, code.length)
        tfv = TextFieldValue(code, TextRange(safeCursor))
    }
    var isCodeFocused by remember(blockId) { mutableStateOf(false) }
    var latestTextLayout by remember(blockId) { mutableStateOf<TextLayoutResult?>(null) }
    var fieldCoords by remember(blockId) { mutableStateOf<LayoutCoordinates?>(null) }

    fun pushCursorBounds(shouldNudge: Boolean) {
        if (!isCodeFocused) return
        val layout = latestTextLayout ?: return
        val coords = fieldCoords?.takeIf { it.isAttached } ?: return
        val maxIdx = layout.layoutInput.text.length
        val safeOffset = tfv.selection.end.coerceIn(0, maxIdx)
        val cursorRect = layout.getCursorRect(safeOffset)
        val topY = coords.localToWindow(Offset(0f, cursorRect.top)).y
        val botY = coords.localToWindow(Offset(0f, cursorRect.bottom)).y
        onReportCursorBounds(blockId, topY, botY, shouldNudge)
    }

    LaunchedEffect(isCodeFocused, tfv.text, tfv.selection.end, latestTextLayout) {
        if (isCodeFocused) {
            pushCursorBounds(shouldNudge = true)
        }
    }

    BasicTextField(
        value = tfv,
        onValueChange = { updated ->
            tfv = updated
            if (updated.text != code) {
                onCodeChange(updated.text)
            }
        },
        textStyle = TextStyle(
            fontFamily = FontFamily.Monospace,
            fontSize = 13.5.sp,
            lineHeight = 20.sp,
            color = MaterialTheme.colorScheme.onSurface
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        visualTransformation = remember(isDark) { CodeSyntaxHighlighter.visualTransformation(isDark) },
        onTextLayout = { result ->
            latestTextLayout = result
            pushCursorBounds(shouldNudge = false)
        },
        decorationBox = { inner ->
            Box(modifier = Modifier.widthIn(min = 240.dp)) {
                if (tfv.text.isEmpty()) {
                    Text(
                        if (isMermaid) "// 在此输入 Mermaid 语法…" else "// 在此输入代码…",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                    )
                }
                inner()
            }
        },
        modifier = Modifier
            .onGloballyPositioned { coords ->
                fieldCoords = if (coords.isAttached) coords else null
                pushCursorBounds(shouldNudge = false)
            }
            .onFocusChanged { st ->
                val gained = st.isFocused && !isCodeFocused
                isCodeFocused = st.isFocused
                if (gained) {
                    onCodeFocused()
                    pushCursorBounds(shouldNudge = true)
                }
            }
    )
}

@Composable
private fun TableActionChip(label: String, isDanger: Boolean = false, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = if (isDanger) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (isDanger) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
        )
    }
}

private sealed interface LocalImageLoadState {
    data object Loading : LocalImageLoadState
    data class Loaded(val bitmap: android.graphics.Bitmap) : LocalImageLoadState
    data object NeedsTreePermission : LocalImageLoadState
    data object NotFound : LocalImageLoadState
}

@Composable
private fun LocalMarkdownImage(
    path: String,
    alt: String,
    modifier: Modifier = Modifier,
    maxHeight: androidx.compose.ui.unit.Dp? = 440.dp,
    cornerRadius: androidx.compose.ui.unit.Dp = 0.dp,
    contentScale: ContentScale = ContentScale.Fit,
    imageResolutionContext: ImageResolutionContext = ImageResolutionContext(),
    imageReloadNonce: Int = 0,
    onRequestAuthorizeImageDir: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val loadState by produceState<LocalImageLoadState>(
        initialValue = LocalImageLoadState.Loading,
        key1 = path,
        key2 = imageResolutionContext,
        key3 = imageReloadNonce
    ) {
        value = withContext(Dispatchers.IO) {
            when (val resolved = RelativeImageResolver.resolve(context, path, imageResolutionContext)) {
                is ResolvedImageSource.LocalFile, is ResolvedImageSource.ContentUri -> {
                    val bmp = RelativeImageResolver.decodeSampledBitmap(context, resolved, maxDimPx = 2048)
                    if (bmp != null) LocalImageLoadState.Loaded(bmp) else LocalImageLoadState.NotFound
                }
                ResolvedImageSource.NeedsTreePermission -> LocalImageLoadState.NeedsTreePermission
                ResolvedImageSource.NotFound -> LocalImageLoadState.NotFound
            }
        }
    }

    val imageShape = if (cornerRadius > 0.dp) RoundedCornerShape(cornerRadius) else androidx.compose.ui.graphics.RectangleShape
    when (val state = loadState) {
        is LocalImageLoadState.Loaded -> {
            val bmp = state.bitmap
            val aspect = bmp.width.toFloat() / bmp.height.toFloat().coerceAtLeast(1f)
            if (maxHeight != null) {
                BoxWithConstraints(
                    modifier = modifier,
                    contentAlignment = Alignment.Center
                ) {
                    val availW = maxWidth
                    val naturalH = availW / aspect
                    val targetH = naturalH.coerceAtMost(maxHeight)
                    val targetW = if (naturalH > maxHeight) targetH * aspect else availW
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = alt,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(width = targetW, height = targetH)
                            .clip(imageShape)
                    )
                }
            } else {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = alt,
                    contentScale = contentScale,
                    modifier = modifier.clip(imageShape)
                )
            }
        }
        LocalImageLoadState.Loading -> {
            Box(
                modifier = modifier
                    .heightIn(min = 120.dp)
                    .clip(imageShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center
            ) {
                Text(alt.ifBlank { "图片加载中…" }, style = MaterialTheme.typography.bodySmall)
            }
        }
        LocalImageLoadState.NeedsTreePermission -> {
            Column(
                modifier = modifier
                    .heightIn(min = 120.dp)
                    .clip(imageShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
            ) {
                Text(
                    text = "需授权图片所在目录以读取相对路径图片",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                if (onRequestAuthorizeImageDir != null) {
                    Surface(
                        onClick = onRequestAuthorizeImageDir,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Text(
                            text = "授权图片目录",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
        LocalImageLoadState.NotFound -> {
            Column(
                modifier = modifier
                    .heightIn(min = 120.dp)
                    .clip(imageShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
            ) {
                Text(
                    text = "未找到图片",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = alt.ifBlank { path.substringAfterLast('/') },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun FullScreenImagePreviewOverlay(
    path: String,
    imageResolutionContext: ImageResolutionContext = ImageResolutionContext(),
    imageReloadNonce: Int = 0,
    onRequestAuthorizeImageDir: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }
    var scale by remember(path) { mutableFloatStateOf(1f) }
    var offset by remember(path) { mutableStateOf(Offset.Zero) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(85f)
            .background(Color.Black.copy(alpha = 0.94f))
            .statusBarsPadding()
            .navigationBarsPadding()
            .pointerInput(path) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val nextScale = (scale * zoom).coerceIn(1f, 4f)
                    scale = nextScale
                    offset = if (nextScale <= 1.02f) Offset.Zero else offset + pan
                }
            }
            .pointerInput(path) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1.2f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.2f
                        }
                    },
                    onTap = {
                        if (scale <= 1.05f) onDismiss()
                    }
                )
            }
    ) {
        LocalMarkdownImage(
            path = path,
            alt = "图片全屏预览",
            maxHeight = null,
            contentScale = ContentScale.Fit,
            imageResolutionContext = imageResolutionContext,
            imageReloadNonce = imageReloadNonce,
            onRequestAuthorizeImageDir = onRequestAuthorizeImageDir,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 56.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                }
        )

        Surface(
            onClick = onDismiss,
            shape = CircleShape,
            color = Color.White.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(16.dp)
        ) {
            Text(
                text = "关闭预览",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
            )
        }
    }
}

private val CODE_FENCE_PRESET_LANGS = listOf(
    "kotlin", "java", "python", "javascript", "typescript",
    "c", "cpp", "csharp", "go", "rust", "swift",
    "html", "css", "sql", "bash", "json", "yaml", "xml",
    "markdown", "mermaid", "plain"
)

@Composable
private fun CrossBlockSelectionBar(
    selectedBlockCount: Int,
    selectedCharCount: Int,
    onSelectAll: () -> Unit,
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onPrecisionTrimInSource: () -> Unit,
    onDeleteSelected: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.97f),
        shadowElevation = 10.dp,
        tonalElevation = 4.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = if (selectedBlockCount > 0) {
                            "已选 $selectedBlockCount 段 · $selectedCharCount 字"
                        } else {
                            "点选或长按拖动多选段落"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
                Spacer(Modifier.weight(1f))
                if (selectedBlockCount > 0) {
                    Text(
                        text = "长按已选段落可拖动排序",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(end = 6.dp)
                    )
                }
                IconButton(onClick = onCancel, modifier = Modifier.size(30.dp)) {
                    Icon(MistIcons.Close, contentDescription = "取消跨段选择", modifier = Modifier.size(18.dp))
                }
            }

            val hasSelection = selectedBlockCount > 0
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CrossSelActionChip(label = "全选", enabled = true, onClick = onSelectAll)
                CrossSelActionChip(label = "复制", enabled = hasSelection, onClick = onCopy)
                CrossSelActionChip(label = "剪切", enabled = hasSelection, onClick = onCut)
                CrossSelActionChip(label = "精剪", enabled = hasSelection, onClick = onPrecisionTrimInSource)
                Surface(
                    onClick = onDeleteSelected,
                    enabled = hasSelection,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = if (hasSelection) 1f else 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = if (hasSelection) 0.45f else 0.18f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            MistIcons.Delete,
                            contentDescription = "删除所选片段",
                            tint = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = if (hasSelection) 1f else 0.45f),
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "删除",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = if (hasSelection) 1f else 0.45f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CrossSelActionChip(
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (enabled) 1f else 0.45f)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.40f),
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
        )
    }
}

private fun TableAlign.toComposeAlign(): TextAlign = when (this) {
    TableAlign.LEFT -> TextAlign.Start
    TableAlign.CENTER -> TextAlign.Center
    TableAlign.RIGHT -> TextAlign.End
}

private fun handleLiveBlockTextUpdate(
    index: Int,
    block: EditorBlock,
    tfv: TextFieldValue,
    blocks: MutableList<EditorBlock>,
    pushUndo: () -> Unit,
    onFocusTarget: (String, Int) -> Unit,
    onTriggerDisplayMath: (String) -> Unit
) {
    if (index !in blocks.indices) return
    val text = tfv.text.replace("\n", "")

    if (block is EditorBlock.Paragraph && tfv.composition == null) {
        Regex("^(#{1,6})\\s(.*)$").matchEntire(text)?.let { m ->
            pushUndo()
            val h = EditorBlock.Heading(level = m.groupValues[1].length, text = m.groupValues[2])
            blocks[index] = h
            onFocusTarget(h.id, h.text.length)
            return
        }
        Regex("^[-*+]\\s\\[([ xX])]\\s(.*)$").matchEntire(text)?.let { m ->
            pushUndo()
            val item = EditorBlock.ListItem(kind = ListKind.TASK, checked = m.groupValues[1].equals("x", true), text = m.groupValues[2])
            blocks[index] = item
            onFocusTarget(item.id, item.text.length)
            return
        }
        Regex("^[-*+]\\s(.*)$").matchEntire(text)?.let { m ->
            pushUndo()
            val item = EditorBlock.ListItem(kind = ListKind.BULLET, text = m.groupValues[1])
            blocks[index] = item
            onFocusTarget(item.id, item.text.length)
            return
        }
        Regex("^(\\d+)\\.\\s(.*)$").matchEntire(text)?.let { m ->
            pushUndo()
            val item = EditorBlock.ListItem(kind = ListKind.ORDERED, orderNumber = m.groupValues[1].toIntOrNull() ?: 1, text = m.groupValues[2])
            blocks[index] = item
            onFocusTarget(item.id, item.text.length)
            return
        }
        if (text.startsWith("> ")) {
            pushUndo()
            val q = EditorBlock.Quote(text = text.removePrefix("> "))
            blocks[index] = q
            onFocusTarget(q.id, q.text.length)
            return
        }
        if (text == "---" || text == "***") {
            pushUndo()
            blocks[index] = EditorBlock.Divider()
            val trail = EditorBlock.Paragraph()
            blocks.add(index + 1, trail)
            onFocusTarget(trail.id, 0)
            return
        }
        if (text.equals("[TOC]", ignoreCase = true)) {
            pushUndo()
            blocks[index] = EditorBlock.Toc()
            val trail = EditorBlock.Paragraph()
            blocks.add(index + 1, trail)
            onFocusTarget(trail.id, 0)
            return
        }
        if (text == "$$") {
            pushUndo()
            val mBlk = EditorBlock.MathDisplay(latex = "")
            blocks[index] = mBlk
            val trail = EditorBlock.Paragraph()
            blocks.add(index + 1, trail)
            onTriggerDisplayMath(mBlk.id)
            return
        }
        if (text.startsWith("```") && text.length >= 3) {
            val lang = text.removePrefix("```").trim()
            if (text.endsWith(" ")) {
                pushUndo()
                blocks[index] = EditorBlock.CodeFence(language = lang.ifBlank { "kotlin" }, code = "")
                return
            }
        }
    }

    blocks[index] = block.withUpdatedText(text)
}

private fun handleBackspaceAtStart(
    index: Int,
    block: EditorBlock,
    blocks: MutableList<EditorBlock>,
    pushUndo: () -> Unit,
    onFocusTarget: (String, Int) -> Unit
) {
    val res = BlockEnterController.applyBackspaceAtStart(blocks, index) ?: return
    pushUndo()
    blocks.clear()
    blocks.addAll(res.blocks)
    if (res.focusBlockId.isNotEmpty()) {
        onFocusTarget(res.focusBlockId, res.cursorIndex)
    }
}

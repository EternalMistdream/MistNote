package com.mistdream.mistnote

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.preferredFrameRate
import com.mistdream.mistnote.data.CropTargetCategory
import com.mistdream.mistnote.data.ExternalLoadResult
import com.mistdream.mistnote.data.ExternalMarkdownHelper
import com.mistdream.mistnote.data.ExternalMarkdownSession
import com.mistdream.mistnote.data.MistNoteRepository
import com.mistdream.mistnote.data.NoteDocument
import com.mistdream.mistnote.data.NoteMeta
import com.mistdream.mistnote.data.ReleaseInfo
import com.mistdream.mistnote.data.UpdateCheckResult
import com.mistdream.mistnote.data.UpdateChecker
import com.mistdream.mistnote.data.WorkspaceStateHolder
import com.mistdream.mistnote.data.webdav.WebDavSyncManager
import com.mistdream.mistnote.ui.components.PendingCropRequest
import com.mistdream.mistnote.ui.components.UniversalImageCropperOverlay
import com.mistdream.mistnote.ui.components.VersionUpdateDialog
import com.mistdream.mistnote.ui.editor.ConflictMergeScreen
import com.mistdream.mistnote.ui.editor.TyporaEditorScreen
import com.mistdream.mistnote.ui.home.NotebookShelfScreen
import com.mistdream.mistnote.ui.perf.HighRefreshRateController
import com.mistdream.mistnote.ui.settings.SettingsScreen
import com.mistdream.mistnote.ui.settings.TagManagementScreen
import com.mistdream.mistnote.ui.settings.WebDavSettingsScreen
import com.mistdream.mistnote.ui.theme.MistMotion
import com.mistdream.mistnote.ui.theme.MistNoteTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private sealed interface AppRoute {
    data object Shelf : AppRoute
    data class NoteDetail(val doc: NoteDocument) : AppRoute
    data class ExternalMarkdown(val session: ExternalMarkdownSession) : AppRoute
    data class ConflictMerge(val noteId: String, val returnToNoteId: String? = null) : AppRoute
    data object Settings : AppRoute
    data object TagManagement : AppRoute
    data object WebDavSettings : AppRoute
}

class MainActivity : ComponentActivity() {

    private var targetRefreshHz by mutableFloatStateOf(120f)
    private var pendingExternalIntent by mutableStateOf<Intent?>(null)
    private var externalIntentNonce by mutableLongStateOf(0L)
    private lateinit var stateHolder: WorkspaceStateHolder
    private lateinit var syncManager: WebDavSyncManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        targetRefreshHz = HighRefreshRateController.applyHighRefreshRate(this)
        val repository = MistNoteRepository(applicationContext)
        stateHolder = WorkspaceStateHolder(repository)
        syncManager = WebDavSyncManager(applicationContext, stateHolder)

        // Sweep any orphaned camera temp files from previous interrupted sessions
        Thread { repository.cleanupStaleCameraCache(0L) }.start()
        // Lightweight background repository sync check on startup (honors Wi-Fi only policy)
        syncManager.syncAllConfiguredNotebooksAsync(isManual = false)

        if (ExternalMarkdownHelper.isExternalMarkdownIntent(intent)) {
            pendingExternalIntent = intent
            externalIntentNonce++
        }

        setContent {
            MistNoteRoot(
                stateHolder = stateHolder,
                syncManager = syncManager,
                targetRefreshHz = targetRefreshHz,
                pendingExternalIntent = pendingExternalIntent,
                externalIntentNonce = externalIntentNonce,
                onExternalIntentConsumed = { pendingExternalIntent = null },
                onFinishActivity = { finish() }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (ExternalMarkdownHelper.isExternalMarkdownIntent(intent)) {
            pendingExternalIntent = intent
            externalIntentNonce++
        }
    }

    override fun onResume() {
        super.onResume()
        targetRefreshHz = HighRefreshRateController.applyHighRefreshRate(this)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            targetRefreshHz = HighRefreshRateController.applyHighRefreshRate(this)
        }
    }

    override fun onStop() {
        super.onStop()
        if (::syncManager.isInitialized) {
            syncManager.flushPendingAutoSyncs()
        }
    }
}

@Composable
private fun MistNoteRoot(
    stateHolder: WorkspaceStateHolder,
    syncManager: WebDavSyncManager,
    targetRefreshHz: Float,
    pendingExternalIntent: Intent?,
    externalIntentNonce: Long,
    onExternalIntentConsumed: () -> Unit,
    onFinishActivity: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val uiState by stateHolder.uiState.collectAsState()

    var selectedNotebookId by remember { mutableStateOf<String?>(null) }
    var currentRoute by remember { mutableStateOf<AppRoute>(AppRoute.Shelf) }
    var pendingCropRequest by remember { mutableStateOf<PendingCropRequest?>(null) }
    var startupUpdateRelease by remember { mutableStateOf<ReleaseInfo?>(null) }
    var externalLoadError by remember { mutableStateOf<String?>(null) }

    val appVersionName = remember(context) {
        try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            info.versionName ?: "1.1.3"
        } catch (_: Exception) {
            "1.1.3"
        }
    }

    LaunchedEffect(externalIntentNonce) {
        val extIntent = pendingExternalIntent ?: return@LaunchedEffect
        onExternalIntentConsumed()
        when (val loaded = ExternalMarkdownHelper.loadFromIntent(context, extIntent)) {
            is ExternalLoadResult.Success -> {
                externalLoadError = null
                currentRoute = AppRoute.ExternalMarkdown(loaded.session)
            }
            is ExternalLoadResult.Error -> {
                externalLoadError = loaded.message
            }
        }
    }

    LaunchedEffect(Unit) {
        if (pendingExternalIntent == null &&
            currentRoute !is AppRoute.ExternalMarkdown &&
            !stateHolder.uiState.value.suppressStartupUpdatePrompt
        ) {
            val res = UpdateChecker.checkLatestRelease(appVersionName)
            if (res is UpdateCheckResult.UpdateAvailable && currentRoute !is AppRoute.ExternalMarkdown) {
                startupUpdateRelease = res.release
            }
        }
    }

    val bgBitmap by produceState<android.graphics.Bitmap?>(
        initialValue = null,
        key1 = uiState.globalBackgroundUri
    ) {
        val p = uiState.globalBackgroundUri
        value = if (p.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                try {
                    val f = File(p)
                    if (!f.exists()) return@withContext null
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(f.absolutePath, bounds)
                    var sample = 1
                    while (bounds.outWidth / sample > 1600 || bounds.outHeight / sample > 2400) sample *= 2
                    BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
                } catch (_: Exception) {
                    null
                }
            }
        }
    }

    MistNoteTheme(
        themeMode = uiState.themeMode,
        dynamicColor = uiState.dynamicColor,
        customThemeColorArgb = uiState.customThemeColorArgb
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .preferredFrameRate(targetRefreshHz)
                    .background(MaterialTheme.colorScheme.background)
            ) {
                // Global Custom Background Wallpaper + Readability Scrim Layer
                if (bgBitmap != null) {
                    Image(
                        bitmap = bgBitmap!!.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background.copy(alpha = uiState.backgroundMaskAlpha))
                    )
                }

                // Silky 120Hz Physics Navigation Transitions
                AnimatedContent(
                    targetState = currentRoute,
                    transitionSpec = {
                        val isForward = targetState !is AppRoute.Shelf &&
                            !(initialState is AppRoute.ConflictMerge && targetState is AppRoute.NoteDetail) &&
                            !((initialState is AppRoute.TagManagement || initialState is AppRoute.WebDavSettings) && targetState is AppRoute.Settings)
                        if (isForward) {
                            (slideInHorizontally(
                                initialOffsetX = { it / 4 },
                                animationSpec = MistMotion.smoothSpring()
                            ) + fadeIn(tween(220, easing = MistMotion.EmphasizedDecelerate)) + scaleIn(initialScale = 0.97f, animationSpec = MistMotion.smoothSpring())) togetherWith
                                (slideOutHorizontally(
                                    targetOffsetX = { -it / 6 },
                                    animationSpec = MistMotion.gentleNoBounceSpring()
                                ) + fadeOut(tween(180)))
                        } else {
                            (slideInHorizontally(
                                initialOffsetX = { -it / 6 },
                                animationSpec = MistMotion.smoothSpring()
                            ) + fadeIn(tween(220, easing = MistMotion.EmphasizedDecelerate))) togetherWith
                                (slideOutHorizontally(
                                    targetOffsetX = { it / 4 },
                                    animationSpec = MistMotion.gentleNoBounceSpring()
                                ) + fadeOut(tween(180)) + scaleOut(targetScale = 0.97f))
                        }
                    },
                    contentKey = { route ->
                        when (route) {
                            AppRoute.Shelf -> "shelf"
                            is AppRoute.NoteDetail -> "note_${route.doc.meta.id}"
                            is AppRoute.ExternalMarkdown -> "external_${route.session.sessionId}"
                            is AppRoute.ConflictMerge -> "conflict_${route.noteId}"
                            AppRoute.Settings -> "settings"
                            AppRoute.TagManagement -> "tag_mgmt"
                            AppRoute.WebDavSettings -> "webdav_settings"
                        }
                    },
                    label = "appRouteTransition"
                ) { route ->
                    when (route) {
                        AppRoute.Shelf -> {
                            NotebookShelfScreen(
                                notebooks = uiState.notebooks,
                                notes = uiState.notes,
                                globalTags = uiState.globalTags,
                                recentTagIds = uiState.recentTagIds,
                                selectedNotebookId = selectedNotebookId,
                                noteSortOrder = uiState.noteSortOrder,
                                webDavConfigs = uiState.webDavConfigs,
                                webDavSettings = uiState.webDavSettings,
                                hasGlobalBackground = bgBitmap != null,
                                repository = stateHolder.repository,
                                syncManager = syncManager,
                                onSelectNotebook = { selectedNotebookId = it },
                                onUpdateNoteSortOrder = { order -> stateHolder.updateNoteSortOrder(order) },
                                onCreateNote = { targetNbId ->
                                    val newDoc = stateHolder.createNewNote(targetNbId)
                                    currentRoute = AppRoute.NoteDetail(newDoc)
                                },
                                onOpenNote = { meta ->
                                    stateHolder.recordNoteOpened(meta.id)
                                    // Always use freshest NoteMeta from StateFlow!
                                    val latestMeta = stateHolder.uiState.value.notes.find { it.id == meta.id } ?: meta
                                    val md = stateHolder.repository.readNoteMarkdown(latestMeta)
                                    currentRoute = AppRoute.NoteDetail(NoteDocument(latestMeta, md))
                                },
                                onSaveNotebook = { savedNb ->
                                    val prevNb = stateHolder.uiState.value.notebooks.find { it.id == savedNb.id }
                                    stateHolder.upsertNotebook(savedNb)
                                    if (prevNb != null && prevNb.name != savedNb.name) {
                                        scope.launch {
                                            syncManager.handleNotebookRenamed(savedNb.id, prevNb.name, savedNb.name)
                                        }
                                    } else if (prevNb != null && savedNb.webDavConfigId != null && (
                                            prevNb.subtitle != savedNb.subtitle ||
                                                prevNb.themeColor != savedNb.themeColor ||
                                                prevNb.coverPattern != savedNb.coverPattern ||
                                                prevNb.coverImageUri != savedNb.coverImageUri
                                            )
                                    ) {
                                        scope.launch {
                                            syncManager.syncNotebookRepo(savedNb.id, isManual = false)
                                        }
                                    }
                                },
                                onReorderNotebooks = { orderedIds ->
                                    stateHolder.reorderNotebooks(orderedIds)
                                },
                                onDeleteNotebook = { targetNb ->
                                    stateHolder.deleteNotebook(targetNb.id)
                                    if (selectedNotebookId == targetNb.id) selectedNotebookId = null
                                },
                                onUpdateNotebookWebDavConfig = { nbId, cfgId ->
                                    stateHolder.updateNotebookWebDavConfig(nbId, cfgId)
                                },
                                onOpenConflictMerge = { noteId ->
                                    currentRoute = AppRoute.ConflictMerge(noteId = noteId, returnToNoteId = null)
                                },
                                onRequestCropNotebookCover = { srcUri, onReady ->
                                    pendingCropRequest = PendingCropRequest(
                                        sourceUri = srcUri,
                                        category = CropTargetCategory.NOTEBOOK_COVER,
                                        onCroppedSaved = onReady
                                    )
                                },
                                onTogglePinNote = { meta -> stateHolder.togglePinNote(meta.id) },
                                onUpdateNoteTags = { noteId, orderedTagIds ->
                                    stateHolder.updateNoteTagsImmediately(noteId, orderedTagIds)
                                },
                                onCreateGlobalTag = { name, color ->
                                    stateHolder.createOrGetGlobalTag(name, color)
                                },
                                onRecordTagUsed = { tagId -> stateHolder.recordTagUsed(tagId) },
                                onMoveNote = { meta, targetNbId ->
                                    val prevNbId = meta.notebookId
                                    stateHolder.moveNote(meta.id, targetNbId)
                                    scope.launch {
                                        syncManager.handleNoteMoved(meta, prevNbId, targetNbId)
                                    }
                                },
                                onDeleteNote = { meta ->
                                    stateHolder.deleteNote(meta.id)
                                    scope.launch {
                                        syncManager.handleNoteDeletedLocally(meta)
                                    }
                                },
                                onCreateImportedNote = { impTitle, impBody, targetNbId ->
                                    stateHolder.createImportedNoteWithNewUuid(impTitle, impBody, targetNbId)
                                },
                                onImportNotebookBundle = { bundle ->
                                    stateHolder.importNotebookBundle(bundle)
                                },
                                onOverwriteNoteFromImport = { noteId, impTitle, impBody ->
                                    stateHolder.overwriteNoteBodyFromImportOrRestore(noteId, impTitle, impBody)
                                },
                                onOpenSettings = { currentRoute = AppRoute.Settings },
                                onOpenWebDavSettings = { currentRoute = AppRoute.WebDavSettings }
                            )
                        }

                        is AppRoute.NoteDetail -> {
                            val liveMeta = uiState.notes.find { it.id == route.doc.meta.id } ?: route.doc.meta
                            TyporaEditorScreen(
                                noteMeta = liveMeta,
                                initialMarkdown = route.doc.markdownBody,
                                notebooks = uiState.notebooks,
                                globalTags = uiState.globalTags,
                                recentTagIds = uiState.recentTagIds,
                                webDavConfigs = uiState.webDavConfigs,
                                webDavSettings = uiState.webDavSettings,
                                hasGlobalBackground = bgBitmap != null,
                                autoContinueListOnEnter = uiState.autoContinueListOnEnter,
                                repository = stateHolder.repository,
                                syncManager = syncManager,
                                onRequestCropInlineImage = { srcUri, onReady, onCleanup ->
                                    pendingCropRequest = PendingCropRequest(
                                        sourceUri = srcUri,
                                        category = CropTargetCategory.NOTE_INLINE_IMAGE,
                                        startInCropMode = false,
                                        onCroppedSaved = onReady,
                                        onCleanup = onCleanup
                                    )
                                },
                                onCreateGlobalTag = { name, color ->
                                    stateHolder.createOrGetGlobalTag(name, color)
                                },
                                onRecordTagUsed = { tagId -> stateHolder.recordTagUsed(tagId) },
                                onOpenConflictMerge = { noteId ->
                                    currentRoute = AppRoute.ConflictMerge(noteId = noteId, returnToNoteId = noteId)
                                },
                                onOpenWebDavSettings = {
                                    currentRoute = AppRoute.WebDavSettings
                                },
                                onCommitSaveSnapshot = { snapshot ->
                                    val prevMeta = stateHolder.uiState.value.notes.find { it.id == route.doc.meta.id }
                                    stateHolder.saveNoteSnapshot(route.doc.meta.id, snapshot)
                                    if (prevMeta != null && prevMeta.notebookId != snapshot.notebookId) {
                                        scope.launch {
                                            syncManager.handleNoteMoved(prevMeta, prevMeta.notebookId, snapshot.notebookId)
                                        }
                                    }
                                },
                                onDeleteNote = {
                                    val deletedMeta = stateHolder.uiState.value.notes.find { it.id == route.doc.meta.id } ?: liveMeta
                                    stateHolder.deleteNote(route.doc.meta.id)
                                    scope.launch {
                                        syncManager.handleNoteDeletedLocally(deletedMeta)
                                    }
                                    currentRoute = AppRoute.Shelf
                                },
                                onExitReadModeToShelf = {
                                    syncManager.flushPendingAutoSyncs()
                                    currentRoute = AppRoute.Shelf
                                },
                                authorizedImageTreeUris = uiState.authorizedImageTreeUris,
                                onAddAuthorizedImageTreeUri = { uriStr ->
                                    stateHolder.addAuthorizedImageTreeUri(uriStr)
                                }
                            )
                        }

                        is AppRoute.ExternalMarkdown -> {
                            val extMeta = remember(route.session.sessionId, route.session.displayName) {
                                NoteMeta(
                                    id = "ext_${route.session.sessionId}",
                                    notebookId = "",
                                    title = ExternalMarkdownHelper.stripMarkdownExtension(route.session.displayName)
                                )
                            }
                            TyporaEditorScreen(
                                noteMeta = extMeta,
                                initialMarkdown = route.session.content,
                                notebooks = uiState.notebooks,
                                globalTags = uiState.globalTags,
                                recentTagIds = uiState.recentTagIds,
                                webDavConfigs = uiState.webDavConfigs,
                                webDavSettings = uiState.webDavSettings,
                                hasGlobalBackground = bgBitmap != null,
                                autoContinueListOnEnter = uiState.autoContinueListOnEnter,
                                repository = stateHolder.repository,
                                syncManager = syncManager,
                                onRequestCropInlineImage = { srcUri, onReady, onCleanup ->
                                    pendingCropRequest = PendingCropRequest(
                                        sourceUri = srcUri,
                                        category = CropTargetCategory.NOTE_INLINE_IMAGE,
                                        startInCropMode = false,
                                        onCroppedSaved = onReady,
                                        onCleanup = onCleanup
                                    )
                                },
                                onCreateGlobalTag = { name, color ->
                                    stateHolder.createOrGetGlobalTag(name, color)
                                },
                                onRecordTagUsed = { tagId -> stateHolder.recordTagUsed(tagId) },
                                onOpenConflictMerge = {},
                                onOpenWebDavSettings = {},
                                onCommitSaveSnapshot = {},
                                onDeleteNote = {},
                                onExitReadModeToShelf = { currentRoute = AppRoute.Shelf },
                                externalSession = route.session,
                                onExternalSessionUpdated = { updated ->
                                    currentRoute = AppRoute.ExternalMarkdown(updated)
                                },
                                onImportExternalToShelf = { impTitle, impBody, targetNbId ->
                                    stateHolder.createImportedNoteWithNewUuid(impTitle, impBody, targetNbId)
                                },
                                onOpenShelfFromExternal = { currentRoute = AppRoute.Shelf },
                                onExitExternalToCaller = onFinishActivity,
                                authorizedImageTreeUris = uiState.authorizedImageTreeUris,
                                onAddAuthorizedImageTreeUri = { uriStr ->
                                    stateHolder.addAuthorizedImageTreeUri(uriStr)
                                }
                            )
                        }

                        is AppRoute.ConflictMerge -> {
                            ConflictMergeScreen(
                                noteId = route.noteId,
                                syncManager = syncManager,
                                hasGlobalBackground = bgBitmap != null,
                                onResolved = {
                                    val returnId = route.returnToNoteId
                                    if (returnId != null) {
                                        val latestMeta = stateHolder.uiState.value.notes.find { it.id == returnId }
                                        if (latestMeta != null) {
                                            val md = stateHolder.repository.readNoteMarkdown(latestMeta)
                                            currentRoute = AppRoute.NoteDetail(NoteDocument(latestMeta, md))
                                        } else {
                                            currentRoute = AppRoute.Shelf
                                        }
                                    } else {
                                        currentRoute = AppRoute.Shelf
                                    }
                                },
                                onNavigateBack = {
                                    val returnId = route.returnToNoteId
                                    if (returnId != null) {
                                        val latestMeta = stateHolder.uiState.value.notes.find { it.id == returnId }
                                        if (latestMeta != null) {
                                            val md = stateHolder.repository.readNoteMarkdown(latestMeta)
                                            currentRoute = AppRoute.NoteDetail(NoteDocument(latestMeta, md))
                                        } else {
                                            currentRoute = AppRoute.Shelf
                                        }
                                    } else {
                                        currentRoute = AppRoute.Shelf
                                    }
                                }
                            )
                        }

                        AppRoute.Settings -> {
                            SettingsScreen(
                                themeMode = uiState.themeMode,
                                dynamicColor = uiState.dynamicColor,
                                customThemeColorArgb = uiState.customThemeColorArgb,
                                globalBackgroundUri = uiState.globalBackgroundUri,
                                hasGlobalBackground = bgBitmap != null,
                                backgroundMaskAlpha = uiState.backgroundMaskAlpha,
                                autoContinueListOnEnter = uiState.autoContinueListOnEnter,
                                globalTags = uiState.globalTags,
                                webDavConfigs = uiState.webDavConfigs,
                                suppressStartupUpdatePrompt = uiState.suppressStartupUpdatePrompt,
                                authorizedImageTreeUris = uiState.authorizedImageTreeUris,
                                onAddAuthorizedImageTreeUri = { uriStr -> stateHolder.addAuthorizedImageTreeUri(uriStr) },
                                onRemoveAuthorizedImageTreeUri = { uriStr -> stateHolder.removeAuthorizedImageTreeUri(uriStr) },
                                onUpdateTheme = { mode, dyn -> stateHolder.updateTheme(mode, dyn) },
                                onUpdateCustomThemeColor = { color -> stateHolder.updateCustomThemeColor(color) },
                                onRequestCropGlobalBackground = { srcUri ->
                                    pendingCropRequest = PendingCropRequest(
                                        sourceUri = srcUri,
                                        category = CropTargetCategory.GLOBAL_BACKGROUND,
                                        onCroppedSaved = { path -> stateHolder.updateGlobalBackground(path) }
                                    )
                                },
                                onClearGlobalBackground = { stateHolder.updateGlobalBackground(null) },
                                onUpdateMaskAlpha = { alpha -> stateHolder.updateBackgroundMaskAlpha(alpha) },
                                onUpdateAutoContinueList = { enabled -> stateHolder.updateAutoContinueListOnEnter(enabled) },
                                onUpdateSuppressStartupUpdatePrompt = { suppress -> stateHolder.updateSuppressStartupUpdatePrompt(suppress) },
                                onOpenTagManagement = { currentRoute = AppRoute.TagManagement },
                                onOpenWebDavSettings = { currentRoute = AppRoute.WebDavSettings },
                                onNavigateBack = { currentRoute = AppRoute.Shelf }
                            )
                        }

                        AppRoute.TagManagement -> {
                            TagManagementScreen(
                                globalTags = uiState.globalTags,
                                notes = uiState.notes,
                                hasGlobalBackground = bgBitmap != null,
                                onCreateTag = { name, color -> stateHolder.createOrGetGlobalTag(name, color) },
                                onUpdateTag = { id, name, color -> stateHolder.updateGlobalTag(id, name, color) },
                                onDeleteTag = { id -> stateHolder.deleteGlobalTag(id) },
                                onNavigateBack = { currentRoute = AppRoute.Settings }
                            )
                        }

                        AppRoute.WebDavSettings -> {
                            WebDavSettingsScreen(
                                configs = uiState.webDavConfigs,
                                settings = uiState.webDavSettings,
                                hasGlobalBackground = bgBitmap != null,
                                syncManager = syncManager,
                                onUpsertConfig = { cfg -> stateHolder.upsertWebDavConfig(cfg) },
                                onDeleteConfig = { id -> stateHolder.deleteWebDavConfig(id) },
                                onUpdateSettings = { s -> stateHolder.updateWebDavSettings(s) },
                                onNavigateBack = { currentRoute = AppRoute.Settings }
                            )
                        }
                    }
                }

                // Universal Pre-Save Image Cropper Overlay (Covers, Global Background, Note Images)
                UniversalImageCropperOverlay(
                    request = pendingCropRequest,
                    repository = stateHolder.repository,
                    onDismiss = { pendingCropRequest = null }
                )

                externalLoadError?.let { errMsg ->
                    AlertDialog(
                        onDismissRequest = { externalLoadError = null },
                        title = { Text("无法打开外部文件") },
                        text = { Text(errMsg) },
                        confirmButton = {
                            TextButton(onClick = {
                                externalLoadError = null
                                currentRoute = AppRoute.Shelf
                            }) {
                                Text("进入主书架")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = {
                                externalLoadError = null
                                onFinishActivity()
                            }) {
                                Text("返回")
                            }
                        }
                    )
                }

                startupUpdateRelease?.let { rel ->
                    VersionUpdateDialog(
                        release = rel,
                        currentVersion = appVersionName,
                        showDontPromptAgainOption = true,
                        onDismiss = { suppress ->
                            if (suppress) {
                                stateHolder.updateSuppressStartupUpdatePrompt(true)
                            }
                            startupUpdateRelease = null
                        },
                        onOpenUrl = { url ->
                            try {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            } catch (_: Exception) {
                            }
                        }
                    )
                }
            }
        }
    }
}

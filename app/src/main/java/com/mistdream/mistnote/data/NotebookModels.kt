package com.mistdream.mistnote.data

import java.util.UUID

enum class CoverPreset(
    val label: String,
    val primaryHex: Long,
    val secondaryHex: Long,
    val accentHex: Long
) {
    MIST_INDIGO("雾霭靛蓝", 0xFF335594, 0xFF5A82C8, 0xFFD9E4FF),
    SAKURA_ROSE("樱粉晨曦", 0xFF8F3F5E, 0xFFC96E90, 0xFFFFD9E4),
    FOREST_SAGE("松林青翠", 0xFF2B6B51, 0xFF529B7D, 0xFFCEF6E3),
    AMBER_SUNSET("琥珀暖阳", 0xFF8C5319, 0xFFCB853B, 0xFFFFDDB8),
    OCEAN_CYAN("深海碧波", 0xFF18647A, 0xFF3E95AE, 0xFFC4F0FF),
    LAVENDER_DREAM("鸢尾紫韵", 0xFF5D468C, 0xFF8B70C2, 0xFFE9DDFF),
    OBSIDIAN_INK("玄墨极简", 0xFF22262E, 0xFF3F4654, 0xFFD7DCE8),
    WARM_PARCHMENT("典藏羊皮纸", 0xFF6B5A43, 0xFF9C8668, 0xFFF6ECDA);

    companion object {
        fun fromName(name: String): CoverPreset =
            entries.find { it.name == name } ?: MIST_INDIGO
    }
}

enum class CoverPattern(val label: String) {
    CLASSIC_SPINE("经典书脊"),
    GEOMETRIC_ARCS("几何弧光"),
    MATH_GRID("函数坐标格"),
    DOT_MATRIX("极简点阵"),
    RULED_LINES("手账横线"),
    WAVE_CONTOUR("等高波纹");

    companion object {
        fun fromName(name: String): CoverPattern =
            entries.find { it.name == name } ?: CLASSIC_SPINE
    }
}

/**
 * Notebook ("笔记分册"):
 * `themeColor` and `coverImageUri` are strictly decoupled orthogonal fields.
 * Changing `themeColor` NEVER clears or overwrites `coverImageUri`, and vice versa.
 */
data class Notebook(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val subtitle: String = "",
    val themeColor: Long = CoverPreset.MIST_INDIGO.primaryHex,
    val coverPattern: CoverPattern = CoverPattern.CLASSIC_SPINE,
    val coverImageUri: String? = null,
    val isPinned: Boolean = false,
    val sortOrder: Int = 0,
    val webDavConfigId: String? = null,
    val remoteRepoDirName: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * Global reusable Tag entity persisted in the Global Tag Library.
 */
data class NoteTag(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val colorArgb: Long = 0xFF3B64B0,
    val createdAt: Long = System.currentTimeMillis()
)

data class NoteMeta(
    val id: String = UUID.randomUUID().toString(),
    val notebookId: String,
    val tagIds: List<String> = emptyList(),
    val title: String,
    val preview: String = "",
    val wordCount: Int = 0,
    val hasMath: Boolean = false,
    val isPinned: Boolean = false,
    val relativeMdPath: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val lastOpenedAt: Long = updatedAt,
    val remoteFolderName: String? = null,
    val lastSyncedConfigId: String? = null,
    val lastSyncedHash: String? = null,
    val lastSyncedEtag: String? = null,
    val lastSyncedLastModified: String? = null,
    val lastSyncedContentLength: Long? = null,
    val lastSyncedRemotePath: String? = null,
    val lastSyncedAt: Long? = null,
    /** Set true when the file existed in the last sync snapshot and returned HTTP 404 on WebDAV. */
    val cloudMissingOnLastSync: Boolean = false,
    /** Set true when a 3-way merge conflict is pending user resolution. */
    val hasSyncConflict: Boolean = false
)

data class NoteDocument(
    val meta: NoteMeta,
    val markdownBody: String
)

enum class NoteViewMode {
    READ_ONLY,
    EDIT
}

enum class NoteSortOrder(val label: String) {
    LAST_OPENED_DESC("最近打开"),
    UPDATED_DESC("最近修改"),
    CREATED_DESC("创建时间"),
    TITLE_ASC("标题顺序"),
    WORD_COUNT_DESC("字数最多");

    companion object {
        fun fromName(name: String): NoteSortOrder =
            entries.find { it.name == name } ?: LAST_OPENED_DESC
    }
}

data class WebDavConfig(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val serverUrl: String,
    val username: String,
    val password: String,
    val enabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

data class WebDavGlobalSettings(
    val wifiOnly: Boolean = false,
    /** Skip uploading attachments larger than this threshold (in MB). 0 means no limit. */
    val maxAttachmentSizeMb: Int = 20,
    /** Enable VS Code style block-level Diff3 merge screen on conflicts instead of simple 3-choice dialog. */
    val advancedBlockMergeEnabled: Boolean = false
)

enum class SyncStatusKind {
    NONE,
    UNSYNCED,
    SYNCING,
    SYNCED,
    CONFLICT,
    FAILED
}

data class NoteSyncUiState(
    val status: SyncStatusKind = SyncStatusKind.NONE,
    val message: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * Immutable snapshot of a note's editable content & metadata for accurate dirty-checking
 * and clean rollback ("放弃更改") in the Read/Edit state machine.
 */
data class NoteSnapshot(
    val title: String,
    val markdownBody: String,
    val notebookId: String,
    val tagIds: List<String>
)

enum class AppThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("明亮纸张"),
    DARK("深邃暗夜"),
    WARM_PAPER("暖色护眼");

    companion object {
        fun fromName(name: String): AppThemeMode =
            entries.find { it.name == name } ?: SYSTEM
    }
}

enum class CropTargetCategory {
    NOTEBOOK_COVER,
    GLOBAL_BACKGROUND,
    NOTE_INLINE_IMAGE
}

data class WorkspaceUiState(
    val notebooks: List<Notebook> = emptyList(),
    val notes: List<NoteMeta> = emptyList(),
    val globalTags: List<NoteTag> = emptyList(),
    val recentTagIds: List<String> = emptyList(),
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val customThemeColorArgb: Long? = null,
    val globalBackgroundUri: String? = null,
    val backgroundMaskAlpha: Float = 0.80f,
    val autoContinueListOnEnter: Boolean = true,
    val noteSortOrder: NoteSortOrder = NoteSortOrder.UPDATED_DESC,
    val webDavConfigs: List<WebDavConfig> = emptyList(),
    val webDavSettings: WebDavGlobalSettings = WebDavGlobalSettings(),
    val suppressStartupUpdatePrompt: Boolean = false,
    val authorizedImageTreeUris: List<String> = emptyList()
)

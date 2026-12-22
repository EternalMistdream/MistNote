package com.mistdream.mistnote.ui.settings

import android.Manifest
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mistdream.mistnote.data.AppThemeMode
import com.mistdream.mistnote.data.DocumentTreeIndexCache
import com.mistdream.mistnote.data.LocalFileIndexCache
import com.mistdream.mistnote.data.NoteTag
import com.mistdream.mistnote.data.RelativeImageResolver
import com.mistdream.mistnote.data.ReleaseInfo
import com.mistdream.mistnote.data.UpdateCheckResult
import com.mistdream.mistnote.data.UpdateChecker
import com.mistdream.mistnote.data.WebDavConfig
import com.mistdream.mistnote.ui.components.VersionUpdateDialog
import com.mistdream.mistnote.ui.components.rememberLiveImagePickerLauncher
import com.mistdream.mistnote.ui.icons.MistIcons
import com.mistdream.mistnote.ui.theme.MistMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    themeMode: AppThemeMode,
    dynamicColor: Boolean,
    customThemeColorArgb: Long?,
    globalBackgroundUri: String?,
    hasGlobalBackground: Boolean,
    backgroundMaskAlpha: Float,
    autoContinueListOnEnter: Boolean,
    globalTags: List<NoteTag>,
    webDavConfigs: List<WebDavConfig>,
    suppressStartupUpdatePrompt: Boolean,
    authorizedImageTreeUris: List<String> = emptyList(),
    onAddAuthorizedImageTreeUri: (String) -> Unit = {},
    onRemoveAuthorizedImageTreeUri: (String) -> Unit = {},
    onUpdateTheme: (AppThemeMode, Boolean) -> Unit,
    onUpdateCustomThemeColor: (Long?) -> Unit,
    onRequestCropGlobalBackground: (Uri) -> Unit,
    onClearGlobalBackground: () -> Unit,
    onUpdateMaskAlpha: (Float) -> Unit,
    onUpdateAutoContinueList: (Boolean) -> Unit,
    onUpdateSuppressStartupUpdatePrompt: (Boolean) -> Unit,
    onOpenTagManagement: () -> Unit,
    onOpenWebDavSettings: () -> Unit,
    onNavigateBack: () -> Unit
) {
    BackHandler { onNavigateBack() }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var hasAllFilesAccess by remember {
        mutableStateOf(RelativeImageResolver.hasAllFilesAccess(context))
    }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val now = RelativeImageResolver.hasAllFilesAccess(context)
                if (now != hasAllFilesAccess) {
                    hasAllFilesAccess = now
                    LocalFileIndexCache.invalidateAll()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val allFilesAccessLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        hasAllFilesAccess = RelativeImageResolver.hasAllFilesAccess(context)
        LocalFileIndexCache.invalidateAll()
    }

    val legacyReadStorageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAllFilesAccess = granted
        LocalFileIndexCache.invalidateAll()
    }

    fun requestAllFilesAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            allFilesAccessLauncher.launch(RelativeImageResolver.createAllFilesAccessIntent(context))
        } else {
            legacyReadStorageLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    val appVersionName = remember(context) {
        try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            info.versionName ?: "1.1.3"
        } catch (_: Exception) {
            "1.1.3"
        }
    }
    var checkingUpdate by remember { mutableStateOf(false) }
    var updateStatusText by remember { mutableStateOf<String?>(null) }
    var updateStatusIsError by remember { mutableStateOf(false) }
    var availableRelease by remember { mutableStateOf<ReleaseInfo?>(null) }

    fun openExternalUrl(url: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            updateStatusText = "无法打开系统浏览器"
            updateStatusIsError = true
        }
    }

    val launchBgPicker = rememberLiveImagePickerLauncher { uri ->
        onRequestCropGlobalBackground(uri)
    }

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
        label = "settingsTopMaskAlpha"
    )

    val bgPreviewBitmap by produceState<android.graphics.Bitmap?>(initialValue = null, key1 = globalBackgroundUri) {
        val p = globalBackgroundUri
        value = if (p.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                try {
                    val f = File(p)
                    if (!f.exists()) return@withContext null
                    val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                    BitmapFactory.decodeFile(f.absolutePath, opts)
                } catch (_: Exception) {
                    null
                }
            }
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                title = { Text("设置中心", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(MistIcons.ArrowBack, contentDescription = "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent
                )
            )
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = innerPadding.calculateTopPadding() + 8.dp,
                    bottom = innerPadding.calculateBottomPadding() + 36.dp
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize()
            ) {
            // 1. Appearance & MD3 Theme Card
            item {
                SettingsGroupCard(title = "主题与外观规范", icon = MistIcons.Palette) {
                    Text(
                        text = "色彩模式",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AppThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = themeMode == mode,
                                onClick = { onUpdateTheme(mode, dynamicColor) },
                                label = { Text(mode.label) }
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Material You 动态取色", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            Text(
                                "基于系统壁纸实时生成 MD3 调色板（Android 12+）",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = dynamicColor,
                            onCheckedChange = { onUpdateTheme(themeMode, it) }
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    Spacer(Modifier.height(12.dp))

                    CustomThemeColorSection(
                        dynamicColorEnabled = dynamicColor,
                        isWarmPaper = themeMode == AppThemeMode.WARM_PAPER,
                        customThemeColorArgb = customThemeColorArgb,
                        onSelectColor = { argb ->
                            if (dynamicColor) {
                                onUpdateTheme(themeMode, false)
                            }
                            onUpdateCustomThemeColor(argb)
                        },
                        onResetDefault = { onUpdateCustomThemeColor(null) }
                    )
                }
            }

            // 2. Global Custom Wallpaper Background + Cropper + Readability Scrim Slider
            item {
                SettingsGroupCard(title = "全局自定义背景", icon = MistIcons.ImageGallery) {
                    Text(
                        text = "支持选取本地图片并经自由/屏幕比例裁切后设为全局背景，自动叠加柔和遮罩确保笔记文字清晰可读。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))

                    if (bgPreviewBitmap != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(136.dp)
                                .clip(RoundedCornerShape(16.dp))
                        ) {
                            Image(
                                bitmap = bgPreviewBitmap!!.asImageBitmap(),
                                contentDescription = "全局背景预览",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.background.copy(alpha = backgroundMaskAlpha)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "正文可读性预览 · 遮罩浓度 ${(backgroundMaskAlpha * 100).roundToInt()}%",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))

                        Text(
                            text = "背景遮罩不透明度：${(backgroundMaskAlpha * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Slider(
                            value = backgroundMaskAlpha,
                            onValueChange = onUpdateMaskAlpha,
                            valueRange = 0.35f..0.95f
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = launchBgPicker,
                            shape = CircleShape
                        ) {
                            Icon(MistIcons.ImageGallery, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (globalBackgroundUri == null) "选择并裁切背景图" else "更换并裁切背景图")
                        }

                        if (globalBackgroundUri != null) {
                            TextButton(onClick = onClearGlobalBackground) {
                                Text("清除背景图", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }

            // 3. Editor Typing & Enter Behavior Settings
            item {
                SettingsGroupCard(title = "编辑与输入行为", icon = MistIcons.Edit) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "回车自动续写列表/待办项",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "开启后在无序列表、有序列表及待办末尾回车自动生成下一项并递进编号；关闭后仅执行普通换行。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = autoContinueListOnEnter,
                            onCheckedChange = onUpdateAutoContinueList
                        )
                    }
                }
            }

            // 4. WebDAV Cloud Sync Management Entry
            item {
                val enabledCount = webDavConfigs.count { it.enabled }
                Surface(
                    onClick = onOpenWebDavSettings,
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.90f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    MistIcons.Cloud,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("WebDAV 云同步", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = if (webDavConfigs.isEmpty()) {
                                    "支持坚果云/Nextcloud 多账号增量同步与附件去重"
                                } else {
                                    "已配置 ${webDavConfigs.size} 个账号（已启用 $enabledCount 个）· 点击管理"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(MistIcons.ArrowForward, contentDescription = "进入 WebDAV 管理", modifier = Modifier.size(20.dp))
                    }
                }
            }

            // 5. Global Tag Library Management Entry
            item {
                Surface(
                    onClick = onOpenTagManagement,
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.90f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    MistIcons.Tag,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("全局标签管理", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "当前共 ${globalTags.size} 个全局标签 · 支持新建、改名与同步清理",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(MistIcons.ArrowForward, contentDescription = "进入标签管理", modifier = Modifier.size(20.dp))
                    }
                }
            }

            // 5.5 Local File & Image Access Permission Card
            item(key = "authorized_image_dirs") {
                SettingsGroupCard(title = "本地文件与图片读取权限", icon = MistIcons.ImageGallery) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "所有文件访问权限",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "用于打开外部 .md 文件与 Obsidian 笔记时自动读取相对路径图片（含 .nomedia 目录），全局仅需授权一次。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = if (hasAllFilesAccess) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            }
                        ) {
                            Text(
                                text = if (hasAllFilesAccess) "已开启" else "未开启",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (hasAllFilesAccess) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = ::requestAllFilesAccess) {
                        Text(if (hasAllFilesAccess) "管理权限" else "前往开启")
                    }

                    if (authorizedImageTreeUris.isNotEmpty()) {
                        Spacer(Modifier.height(14.dp))
                        HorizontalDivider()
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "旧版已授权目录（兼容保留）",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            authorizedImageTreeUris.forEach { rawUri ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)
                                    ) {
                                        Text(
                                            text = RelativeImageResolver.formatTreeUriDisplayName(rawUri),
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = {
                                                try {
                                                    val parsed = Uri.parse(rawUri)
                                                    DocumentTreeIndexCache.invalidate(parsed)
                                                    context.contentResolver.releasePersistableUriPermission(
                                                        parsed,
                                                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                                                    )
                                                } catch (_: Exception) {
                                                }
                                                onRemoveAuthorizedImageTreeUri(rawUri)
                                            }
                                        ) {
                                            Icon(
                                                imageVector = MistIcons.Delete,
                                                contentDescription = "移除旧授权目录",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 6. About & Version Update Checker Card
            item {
                SettingsGroupCard(title = "关于 MistNote 与版本更新", icon = MistIcons.Info) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "当前版本：v$appVersionName",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "检查 GitHub Releases 获取最新版本与更新说明",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "启动时自动检查更新",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "打开应用时检查 GitHub Releases 新版本并弹窗提示",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = !suppressStartupUpdatePrompt,
                            onCheckedChange = { autoCheck -> onUpdateSuppressStartupUpdatePrompt(!autoCheck) }
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            enabled = !checkingUpdate,
                            shape = CircleShape,
                            onClick = {
                                checkingUpdate = true
                                updateStatusText = null
                                updateStatusIsError = false
                                scope.launch {
                                    when (val res = UpdateChecker.checkLatestRelease(appVersionName)) {
                                        is UpdateCheckResult.UpdateAvailable -> {
                                            availableRelease = res.release
                                            updateStatusText = "发现新版本 ${res.release.tagName}"
                                            updateStatusIsError = false
                                        }
                                        is UpdateCheckResult.UpToDate -> {
                                            updateStatusText = "当前已是最新版本 (${res.latestTag})"
                                            updateStatusIsError = false
                                        }
                                        is UpdateCheckResult.Error -> {
                                            updateStatusText = res.message
                                            updateStatusIsError = true
                                        }
                                    }
                                    checkingUpdate = false
                                }
                            }
                        ) {
                            if (checkingUpdate) {
                                CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(6.dp))
                                Text("检查中…")
                            } else {
                                Icon(MistIcons.Sync, null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("检查最新版本")
                            }
                        }

                        TextButton(onClick = { openExternalUrl(UpdateChecker.RELEASES_PAGE_URL) }) {
                            Text("查看发布页")
                        }
                    }

                    updateStatusText?.let { msg ->
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (updateStatusIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

            // Feathered MD-tinted top mask matching NotebookShelfScreen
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

    availableRelease?.let { rel ->
        VersionUpdateDialog(
            release = rel,
            currentVersion = appVersionName,
            showDontPromptAgainOption = false,
            onDismiss = { availableRelease = null },
            onOpenUrl = ::openExternalUrl
        )
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.90f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(14.dp))
            content()
        }
    }
}

private val THEME_SEED_SWATCHES = listOf(
    0xFF335CA8L, // 默认雾霭靛蓝
    0xFFB83B5EL, // 樱绯红
    0xFF2B6B51L, // 松林青
    0xFFD96B27L, // 琥珀橙
    0xFF18647AL, // 深海青
    0xFF6A4C93L, // 鸢尾紫
    0xFF00838FL, // 孔雀蓝
    0xFF455A64L  // 蓝岩灰
)

@Composable
private fun CustomThemeColorSection(
    dynamicColorEnabled: Boolean,
    isWarmPaper: Boolean,
    customThemeColorArgb: Long?,
    onSelectColor: (Long) -> Unit,
    onResetDefault: () -> Unit
) {
    val activeArgb = customThemeColorArgb ?: 0xFF335CA8L
    var hexInput by remember { mutableStateOf(formatHexColor(activeArgb)) }

    LaunchedEffect(activeArgb) {
        if (parseHexColorArgb(hexInput) != activeArgb) {
            hexInput = formatHexColor(activeArgb)
        }
    }

    val r = ((activeArgb ushr 16) and 0xFF).toInt()
    val g = ((activeArgb ushr 8) and 0xFF).toInt()
    val b = (activeArgb and 0xFF).toInt()
    val parsedHex = parseHexColorArgb(hexInput)
    val isHexInvalid = hexInput.isNotBlank() && parsedHex == null

    fun applyRgb(newR: Int, newG: Int, newB: Int) {
        val rr = newR.coerceIn(0, 255).toLong()
        val gg = newG.coerceIn(0, 255).toLong()
        val bb = newB.coerceIn(0, 255).toLong()
        val combined = 0xFF000000L or (rr shl 16) or (gg shl 8) or bb
        onSelectColor(combined)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("自定义主题色（Hex / RGB）", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Text(
                    text = when {
                        isWarmPaper -> "暖色护眼模式保持纸张色调；切换为跟随系统/明亮/暗夜即生效"
                        dynamicColorEnabled -> "调整下方任意色值将自动关闭动态取色并立即应用"
                        customThemeColorArgb == null -> "当前使用默认雾霭靛蓝"
                        else -> "已应用自定义主题色 ${formatHexColor(activeArgb)}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (customThemeColorArgb != null) {
                TextButton(onClick = onResetDefault) {
                    Text("恢复默认")
                }
            }
        }

        // Preset Swatches
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            THEME_SEED_SWATCHES.forEach { argb ->
                val selected = activeArgb == argb && !dynamicColorEnabled
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .border(
                            width = if (selected) 2.8.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.onSurface else Color.White.copy(alpha = 0.4f),
                            shape = CircleShape
                        )
                        .clickable { onSelectColor(argb) }
                )
            }
        }

        // Hex Input + Live Preview Badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(parsedHex ?: activeArgb))
                    .border(
                        width = 1.6.dp,
                        color = if (isHexInvalid) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline,
                        shape = CircleShape
                    )
            )
            OutlinedTextField(
                value = hexInput,
                onValueChange = { raw ->
                    val filtered = raw.filter { it == '#' || it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }.take(9)
                    hexInput = filtered
                    parseHexColorArgb(filtered)?.let { parsed ->
                        onSelectColor(0xFF000000L or (parsed and 0xFFFFFFL))
                    }
                },
                label = { Text("十六进制 (#RRGGBB)", fontSize = 12.sp) },
                placeholder = { Text("#335CA8", fontFamily = FontFamily.Monospace) },
                isError = isHexInvalid,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            )
        }

        // RGB Sliders
        RgbChannelSlider(
            label = "R",
            value = r,
            tintColor = Color(0xFFE53935),
            onValueChange = { applyRgb(it, g, b) }
        )
        RgbChannelSlider(
            label = "G",
            value = g,
            tintColor = Color(0xFF43A047),
            onValueChange = { applyRgb(r, it, b) }
        )
        RgbChannelSlider(
            label = "B",
            value = b,
            tintColor = Color(0xFF1E88E5),
            onValueChange = { applyRgb(r, g, it) }
        )
    }
}

@Composable
private fun RgbChannelSlider(
    label: String,
    value: Int,
    tintColor: Color,
    onValueChange: (Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            color = tintColor,
            modifier = Modifier.width(16.dp)
        )
        Slider(
            value = value.toFloat(),
            onValueChange = { onValueChange(it.roundToInt()) },
            valueRange = 0f..255f,
            colors = SliderDefaults.colors(
                thumbColor = tintColor,
                activeTrackColor = tintColor
            ),
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value.toString().padStart(3, ' '),
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(30.dp)
        )
    }
}

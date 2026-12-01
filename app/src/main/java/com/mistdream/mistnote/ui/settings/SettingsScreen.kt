package com.mistdream.mistnote.ui.settings

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mistdream.mistnote.data.AppThemeMode
import com.mistdream.mistnote.data.NoteTag
import com.mistdream.mistnote.ui.components.rememberLiveImagePickerLauncher
import com.mistdream.mistnote.ui.icons.MistIcons
import com.mistdream.mistnote.ui.theme.MistMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    themeMode: AppThemeMode,
    dynamicColor: Boolean,
    globalBackgroundUri: String?,
    hasGlobalBackground: Boolean,
    backgroundMaskAlpha: Float,
    autoContinueListOnEnter: Boolean,
    globalTags: List<NoteTag>,
    lockedRefreshHz: Int,
    onUpdateTheme: (AppThemeMode, Boolean) -> Unit,
    onRequestCropGlobalBackground: (Uri) -> Unit,
    onClearGlobalBackground: () -> Unit,
    onUpdateMaskAlpha: (Float) -> Unit,
    onUpdateAutoContinueList: (Boolean) -> Unit,
    onOpenTagManagement: () -> Unit,
    onNavigateBack: () -> Unit
) {
    BackHandler { onNavigateBack() }
    val listState = rememberLazyListState()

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
                        modifier = Modifier.fillMaxWidth(),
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

            // 4. Global Tag Library Management Entry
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

            // 4. High Refresh Rate & LTPO Guard Status Card
            item {
                SettingsGroupCard(title = "高帧率与 LTPO 策略", icon = MistIcons.Settings) {
                    Text(
                        text = "窗口锁定刷新率：${lockedRefreshHz}Hz 高刷模式已激活",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "智能防过早降频守护已开启：在手势滑动、弹簧动画、编辑输入及状态落盘完全静止前维持满帧输出，静止冷却后自动交还系统省电。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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

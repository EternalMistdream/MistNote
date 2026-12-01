package com.mistdream.mistnote.ui.home

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mistdream.mistnote.data.CoverPattern
import com.mistdream.mistnote.data.CoverPreset
import com.mistdream.mistnote.data.Notebook
import com.mistdream.mistnote.ui.components.PhysicsBottomDrawer
import com.mistdream.mistnote.ui.components.rememberLiveImagePickerLauncher
import com.mistdream.mistnote.ui.icons.MistIcons
import com.mistdream.mistnote.ui.theme.MistMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.sin

private val independentThemeSwatches = listOf(
    CoverPreset.MIST_INDIGO.primaryHex,
    CoverPreset.SAKURA_ROSE.primaryHex,
    CoverPreset.FOREST_SAGE.primaryHex,
    CoverPreset.AMBER_SUNSET.primaryHex,
    CoverPreset.OCEAN_CYAN.primaryHex,
    CoverPreset.LAVENDER_DREAM.primaryHex,
    CoverPreset.OBSIDIAN_INK.primaryHex,
    CoverPreset.WARM_PARCHMENT.primaryHex,
    0xFF2B50AA,
    0xFFB83B5E,
    0xFF1E7F5C,
    0xFFD96B27
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BookCoverCard(
    notebook: Notebook,
    noteCount: Int,
    selected: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = when {
            pressed -> 0.95f
            selected -> 1.03f
            else -> 1f
        },
        animationSpec = MistMotion.smoothSpring(),
        label = "bookCoverScale"
    )

    // `themeColor` ALWAYS styles spine, selection border, badge tint, and gradient fallback!
    val basePrimary = Color(notebook.themeColor)
    val baseSecondary = Color(
        red = (basePrimary.red * 1.24f).coerceAtMost(1f),
        green = (basePrimary.green * 1.24f).coerceAtMost(1f),
        blue = (basePrimary.blue * 1.24f).coerceAtMost(1f),
        alpha = 1f
    )

    val animPrimary by animateColorAsState(basePrimary, animationSpec = MistMotion.smoothSpring(), label = "coverPrimary")
    val animSecondary by animateColorAsState(baseSecondary, animationSpec = MistMotion.smoothSpring(), label = "coverSecondary")

    // Keyed on BOTH coverImageUri AND updatedAt so cropping/saving a new image reloads on the very next frame!
    val coverBitmap by produceState<android.graphics.Bitmap?>(
        initialValue = null,
        key1 = notebook.coverImageUri,
        key2 = notebook.updatedAt
    ) {
        val p = notebook.coverImageUri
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
                    while (bounds.outWidth / sample > 900 || bounds.outHeight / sample > 900) sample *= 2
                    BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
                } catch (_: Exception) {
                    null
                }
            }
        }
    }

    val bookShape = RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 18.dp, bottomEnd = 18.dp)

    Box(
        modifier = modifier
            .scale(scale)
            .aspectRatio(0.74f)
            .shadow(
                elevation = if (selected) 10.dp else 5.dp,
                shape = bookShape
            )
            .clip(bookShape)
            .border(
                width = if (selected) 2.4.dp else 0.9.dp,
                color = if (selected) animSecondary else Color.White.copy(alpha = 0.24f),
                shape = bookShape
            )
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        if (coverBitmap != null) {
            Image(
                bitmap = coverBitmap!!.asImageBitmap(),
                contentDescription = notebook.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            // Subtle themeColor-tinted gradient scrim so themeColor and coverImageUri harmonize without overwriting!
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                animPrimary.copy(alpha = 0.20f),
                                Color.Black.copy(alpha = 0.68f)
                            )
                        )
                    )
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(animPrimary, animSecondary),
                            start = Offset.Zero,
                            end = Offset(400f, 600f)
                        )
                    )
            )
            Canvas(modifier = Modifier.fillMaxSize()) {
                val overlay = Color.White.copy(alpha = 0.13f)
                when (notebook.coverPattern) {
                    CoverPattern.CLASSIC_SPINE -> {
                        drawRect(
                            color = Color.White.copy(alpha = 0.16f),
                            topLeft = Offset(size.width * 0.22f, size.height * 0.14f),
                            size = androidx.compose.ui.geometry.Size(size.width * 0.62f, size.height * 0.28f),
                            style = Stroke(width = 2.5f)
                        )
                    }
                    CoverPattern.GEOMETRIC_ARCS -> {
                        drawCircle(overlay, radius = size.width * 0.65f, center = Offset(size.width * 0.95f, size.height * 0.18f))
                        drawCircle(overlay, radius = size.width * 0.45f, center = Offset(size.width * 0.88f, size.height * 0.82f), style = Stroke(3f))
                    }
                    CoverPattern.MATH_GRID -> {
                        val step = size.width / 6f
                        var x = step
                        while (x < size.width) {
                            drawLine(overlay, Offset(x, 0f), Offset(x, size.height), 1.2f)
                            x += step
                        }
                        var y = step
                        while (y < size.height) {
                            drawLine(overlay, Offset(0f, y), Offset(size.width, y), 1.2f)
                            y += step
                        }
                        val wave = Path()
                        val midY = size.height * 0.36f
                        wave.moveTo(0f, midY)
                        var px = 0f
                        while (px <= size.width) {
                            val py = midY - sin((px / size.width) * 6.28f) * (size.height * 0.10f)
                            wave.lineTo(px, py)
                            px += 6f
                        }
                        drawPath(wave, Color.White.copy(alpha = 0.32f), style = Stroke(3f, cap = StrokeCap.Round))
                    }
                    CoverPattern.DOT_MATRIX -> {
                        val gap = size.width / 7f
                        var y = gap
                        while (y < size.height - gap * 0.5f) {
                            var x = gap * 1.4f
                            while (x < size.width - gap * 0.4f) {
                                drawCircle(overlay, radius = 2.6f, center = Offset(x, y))
                                x += gap
                            }
                            y += gap
                        }
                    }
                    CoverPattern.RULED_LINES -> {
                        val gap = size.height / 9f
                        var y = gap * 1.5f
                        while (y < size.height - gap) {
                            drawLine(overlay, Offset(size.width * 0.16f, y), Offset(size.width * 0.88f, y), 1.8f)
                            y += gap
                        }
                    }
                    CoverPattern.WAVE_CONTOUR -> {
                        for (k in 0..4) {
                            val p = Path()
                            val baseY = size.height * (0.20f + k * 0.14f)
                            p.moveTo(0f, baseY)
                            p.cubicTo(
                                size.width * 0.35f, baseY - 26f,
                                size.width * 0.65f, baseY + 26f,
                                size.width, baseY - 8f
                            )
                            drawPath(p, overlay, style = Stroke(2.2f))
                        }
                    }
                }
            }
        }

        // Tactile Left Book Spine tinted by independent `themeColor`
        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .width(11.dp)
                    .fillMaxHeight()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                animPrimary.copy(alpha = 0.88f),
                                animSecondary.copy(alpha = 0.78f)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(horizontal = 11.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = animPrimary.copy(alpha = 0.65f)
                    ) {
                        Text(
                            text = "$noteCount 篇",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    if (notebook.isPinned) {
                        Text("★", color = Color(0xFFFFE082), fontSize = 12.sp)
                    }
                }

                Column {
                    Text(
                        text = notebook.name,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 15.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (notebook.subtitle.isNotBlank()) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = notebook.subtitle,
                            fontSize = 10.5.sp,
                            lineHeight = 14.sp,
                            color = Color.White.copy(alpha = 0.82f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Decoupled Notebook Customizer Drawer:
 * - Modifying `themeColor` NEVER clears `coverImageUri`!
 * - Selecting a local photo routes through `onRequestCropCoverImage` (UniversalImageCropperOverlay)
 *   before writing `coverImageUri`!
 */
@Composable
fun NotebookCustomizerSheet(
    visible: Boolean,
    initialNotebook: Notebook?,
    canDelete: Boolean,
    onRequestCropCoverImage: (sourceUri: Uri, onCroppedPathReady: (String) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onSave: (Notebook) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    var name by remember { mutableStateOf(initialNotebook?.name ?: "") }
    var subtitle by remember { mutableStateOf(initialNotebook?.subtitle ?: "") }
    var themeColor by remember { mutableLongStateOf(initialNotebook?.themeColor ?: CoverPreset.MIST_INDIGO.primaryHex) }
    var pattern by remember { mutableStateOf(initialNotebook?.coverPattern ?: CoverPattern.CLASSIC_SPINE) }
    var coverImageUri by remember { mutableStateOf(initialNotebook?.coverImageUri) }
    var previewTimestamp by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var pinned by remember { mutableStateOf(initialNotebook?.isPinned ?: false) }

    // Reset draft fields every time the sheet opens so creating another notebook never inherits stale state
    LaunchedEffect(visible, initialNotebook) {
        if (visible) {
            name = initialNotebook?.name ?: ""
            subtitle = initialNotebook?.subtitle ?: ""
            themeColor = initialNotebook?.themeColor ?: CoverPreset.MIST_INDIGO.primaryHex
            pattern = initialNotebook?.coverPattern ?: CoverPattern.CLASSIC_SPINE
            coverImageUri = initialNotebook?.coverImageUri
            previewTimestamp = System.currentTimeMillis()
            pinned = initialNotebook?.isPinned ?: false
        }
    }

    val launchCoverPicker = rememberLiveImagePickerLauncher { uri ->
        onRequestCropCoverImage(uri) { croppedLocalPath ->
            coverImageUri = croppedLocalPath
            previewTimestamp = System.currentTimeMillis()
        }
    }

    val previewNotebook = Notebook(
        id = initialNotebook?.id ?: "preview",
        name = name.ifBlank { "未命名分册" },
        subtitle = subtitle,
        themeColor = themeColor,
        coverPattern = pattern,
        coverImageUri = coverImageUri,
        isPinned = pinned,
        updatedAt = previewTimestamp
    )

    PhysicsBottomDrawer(
        visible = visible,
        onDismissRequest = onDismiss,
        dragDistanceThreshold = 156.dp,
        velocityThresholdDpPerSec = 1650.dp
    ) { requestAnimatedClose ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (initialNotebook == null) "新建笔记分册" else "自定义分册主题色与封面",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (canDelete && onDelete != null) {
                    TextButton(onClick = {
                        requestAnimatedClose()
                        onDelete()
                    }) {
                        Text("删除分册", color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                BookCoverCard(
                    notebook = previewNotebook,
                    noteCount = 1,
                    selected = true,
                    onClick = {},
                    modifier = Modifier.width(114.dp)
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("分册名称") },
                        placeholder = { Text("例如：植物学笔记") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = subtitle,
                        onValueChange = { subtitle = it },
                        label = { Text("副标题（选填）") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    FilterChip(
                        selected = pinned,
                        onClick = { pinned = !pinned },
                        label = { Text("★ 书架置顶") }
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // Independent Field 1: Cover Image (via Universal Image Cropper!)
            Text("独立封面图片（裁切后保存）", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = launchCoverPicker,
                    shape = CircleShape
                ) {
                    Icon(MistIcons.ImageGallery, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (coverImageUri == null) "选择并裁切封面图" else "更换封面图")
                }
                if (!coverImageUri.isNullOrBlank()) {
                    TextButton(onClick = {
                        coverImageUri = null
                        previewTimestamp = System.currentTimeMillis()
                    }) {
                        Text("移除封面图")
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Independent Field 2: Theme Color (NEVER clears coverImageUri!)
            Text("独立分册主题色（书脊/角标/氛围色，不影响封面图）", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                independentThemeSwatches.forEach { argb ->
                    val isSel = themeColor == argb
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color(argb))
                            .border(
                                width = if (isSel) 3.dp else 1.dp,
                                color = if (isSel) MaterialTheme.colorScheme.onSurface else Color.White.copy(alpha = 0.4f),
                                shape = CircleShape
                            )
                            .clickable {
                                // Strictly decoupled: updates themeColor ONLY, leaving coverImageUri untouched!
                                themeColor = argb
                            }
                    )
                }
            }

            if (coverImageUri == null) {
                Spacer(Modifier.height(16.dp))
                Text("默认封面纹理（无封面图时显示）", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CoverPattern.entries.forEach { pat ->
                        FilterChip(
                            selected = pattern == pat,
                            onClick = { pattern = pat },
                            label = { Text(pat.label) }
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = requestAnimatedClose) { Text("取消") }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        val saved = (initialNotebook ?: Notebook(name = "")).copy(
                            name = name.trim().ifBlank { "未命名分册" },
                            subtitle = subtitle.trim(),
                            themeColor = themeColor,
                            coverPattern = pattern,
                            coverImageUri = coverImageUri,
                            isPinned = pinned,
                            updatedAt = System.currentTimeMillis()
                        )
                        onSave(saved)
                        requestAnimatedClose()
                    },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp)
                ) {
                    Text("立即保存")
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

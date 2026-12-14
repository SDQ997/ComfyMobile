package com.comfyui.mobile.ui.studio

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.automirrored.rounded.Input
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.comfyui.mobile.data.models.HistoryAssetItem
import com.comfyui.mobile.ui.i18n.AppI18n
import com.comfyui.mobile.ui.i18n.tr
import com.comfyui.mobile.ui.theme.*
import kotlin.math.roundToInt

private enum class ToolSubPage {
    HOME,
    IMAGE_COMPARE
}

private enum class CompareMode(val zhLabel: String, val enLabel: String) {
    SIDE_BY_SIDE("并排对比", "Side by Side"),
    TOP_BOTTOM("上下对比", "Top / Bottom"),
    SLIDE_HORIZONTAL("左右滑动", "H-Slider"),
    SLIDE_VERTICAL("上下滑动", "V-Slider");

    val label: String
        get() = AppI18n.tr(zhLabel, enLabel)
}

private data class CompareImageItem(
    val model: Any,
    val label: String,
    val sourceTag: String
)

@Composable
fun StudioToolsScreen(
    pickerAssets: List<HistoryAssetItem>,
    isLoadingPicker: Boolean,
    pickerHasMore: Boolean,
    nsfwMode: Boolean,
    nsfwAssetKeys: Set<String>,
    hiddenAssetKeys: Set<String>,
    onLoadPickerAssets: (String, String) -> Unit,
    onLoadMorePickerAssets: () -> Unit
) {
    var currentTool by remember { mutableStateOf(ToolSubPage.HOME) }

    when (currentTool) {
        ToolSubPage.HOME -> ToolsHomePage(
            onOpenImageCompare = { currentTool = ToolSubPage.IMAGE_COMPARE }
        )
        ToolSubPage.IMAGE_COMPARE -> ImageCompareToolPage(
            pickerAssets = pickerAssets,
            isLoadingPicker = isLoadingPicker,
            pickerHasMore = pickerHasMore,
            nsfwMode = nsfwMode,
            nsfwAssetKeys = nsfwAssetKeys,
            hiddenAssetKeys = hiddenAssetKeys,
            onLoadPickerAssets = onLoadPickerAssets,
            onLoadMorePickerAssets = onLoadMorePickerAssets,
            onBack = { currentTool = ToolSubPage.HOME }
        )
    }
}

@Composable
private fun ToolsHomePage(onOpenImageCompare: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundDark)
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(Modifier.height(4.dp))
        Text(
            text = tr("实用工具", "Tools"),
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = TextPrimary
        )

        StudioCard(
            shape = RoundedCornerShape(18.dp),
            isHero = true,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .clickable(onClick = onOpenImageCompare)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(PrimaryPurpleBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Compare,
                        contentDescription = null,
                        tint = PrimaryPurpleLight,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Text(
                    text = tr("图像对比", "Image Compare"),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = TextHint,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(Modifier.height(80.dp))
    }
}

@Composable
private fun ImageCompareToolPage(
    pickerAssets: List<HistoryAssetItem>,
    isLoadingPicker: Boolean,
    pickerHasMore: Boolean,
    nsfwMode: Boolean,
    nsfwAssetKeys: Set<String>,
    hiddenAssetKeys: Set<String>,
    onLoadPickerAssets: (String, String) -> Unit,
    onLoadMorePickerAssets: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var imageA by remember { mutableStateOf<CompareImageItem?>(null) }
    var imageB by remember { mutableStateOf<CompareImageItem?>(null) }
    var compareMode by remember { mutableStateOf(CompareMode.SLIDE_HORIZONTAL) }
    var sliderFraction by remember { mutableFloatStateOf(0.5f) }
    var pickingSlot by remember { mutableStateOf<Int?>(null) } // 0 = A, 1 = B
    var serverPickerDir by remember { mutableStateOf<String?>(null) } // "input" or "output"
    var isFullscreen by remember { mutableStateOf(false) }

    val localImageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        val slot = pickingSlot
        if (uri != null && slot != null) {
            val name = resolveUriDisplayName(context, uri) ?: AppI18n.tr("本地图片", "Local Image")
            val item = CompareImageItem(model = uri, label = name, sourceTag = AppI18n.tr("本地", "Local"))
            if (slot == 0) imageA = item else imageB = item
        }
        pickingSlot = null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundDark)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 顶部返回栏
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SurfaceDark,
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onBack)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = tr("返回", "Back"),
                        tint = TextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = "图像对比",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                modifier = Modifier.weight(1f)
            )
            if (imageA != null && imageB != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SurfaceDark,
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { isFullscreen = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Fullscreen,
                            contentDescription = tr("全屏", "Fullscreen"),
                            tint = TextPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(tr("全屏", "Fullscreen"), fontSize = 12.sp, color = TextPrimary)
                    }
                }
            }
        }

        // 图 A / 图 B 选择槽位
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CompareImageSlotCard(
                slotTitle = tr("图 A", "Image A"),
                item = imageA,
                accentColor = PrimaryPurpleLight,
                onClick = { pickingSlot = 0 },
                modifier = Modifier.weight(1f)
            )
            Surface(
                shape = CircleShape,
                color = SurfaceDark,
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable {
                        val tmp = imageA
                        imageA = imageB
                        imageB = tmp
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.SwapHoriz,
                        contentDescription = tr("交换 A/B", "Swap A/B"),
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            CompareImageSlotCard(
                slotTitle = tr("图 B", "Image B"),
                item = imageB,
                accentColor = AccentCyan,
                onClick = { pickingSlot = 1 },
                modifier = Modifier.weight(1f)
            )
        }

        // 对比模式切换
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CompareMode.entries.forEach { mode ->
                val selected = compareMode == mode
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) PrimaryPurple else SurfaceDark,
                    border = BorderStroke(1.dp, if (selected) PrimaryPurple else BorderSubtle),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { compareMode = mode }
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = mode.label,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) BackgroundDark else TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 对比画布区域
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(bottom = 12.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(SurfaceDark),
            contentAlignment = Alignment.Center
        ) {
            if (imageA == null || imageB == null) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Compare,
                        contentDescription = null,
                        tint = TextHint,
                        modifier = Modifier.size(40.dp)
                    )
                    Text(
                        text = tr("请选择图 A 与图 B 开始对比", "Select Image A and Image B to compare"),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextSecondary
                    )
                    Text(
                        text = tr("支持从本地相册、服务端 input 或 output 选图", "Pick from device gallery, server input, or output"),
                        fontSize = 12.sp,
                        color = TextHint
                    )
                }
            } else {
                ImageCompareCanvas(
                    imageA = imageA!!,
                    imageB = imageB!!,
                    mode = compareMode,
                    sliderFraction = sliderFraction,
                    onSliderChange = { sliderFraction = it },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }

    // 选择图片来源弹窗（本地 / input / output）
    if (pickingSlot != null && serverPickerDir == null) {
        val slotName = if (pickingSlot == 0) tr("图 A", "Image A") else tr("图 B", "Image B")
        AlertDialog(
            onDismissRequest = { pickingSlot = null },
            containerColor = SurfaceDark,
            title = {
                Text(tr("选择$slotName 来源", "Select $slotName Source"), color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SourceOptionButton(
                        icon = Icons.Rounded.PhotoLibrary,
                        title = tr("本地相册", "Device Gallery"),
                        subtitle = tr("从手机相册或文件选择图片", "Choose an image from phone gallery or files"),
                        onClick = { localImageLauncher.launch("image/*") }
                    )
                    SourceOptionButton(
                        icon = Icons.AutoMirrored.Rounded.Input,
                        title = tr("服务端 input", "Server input"),
                        subtitle = tr("从 ComfyUI 输入目录选择图片", "Choose from ComfyUI input directory"),
                        onClick = {
                            serverPickerDir = "input"
                            onLoadPickerAssets("image", "input")
                        }
                    )
                    SourceOptionButton(
                        icon = Icons.Rounded.Collections,
                        title = tr("服务端 output", "Server output"),
                        subtitle = tr("从 ComfyUI 生成输出目录选择图片", "Choose from ComfyUI output directory"),
                        onClick = {
                            serverPickerDir = "output"
                            onLoadPickerAssets("image", "output")
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { pickingSlot = null }) {
                    Text(tr("取消", "Cancel"), color = TextSecondary)
                }
            }
        )
    }

    // 服务端 input / output 选图列表弹窗
    if (pickingSlot != null && serverPickerDir != null) {
        val dir = serverPickerDir!!
        val filteredAssets = remember(pickerAssets, nsfwMode, nsfwAssetKeys, hiddenAssetKeys) {
            pickerAssets.filter { asset ->
                (nsfwMode || !asset.matchesKeySet(nsfwAssetKeys)) && !asset.matchesKeySet(hiddenAssetKeys)
            }
        }
        Dialog(
            onDismissRequest = {
                serverPickerDir = null
                pickingSlot = null
            },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = SurfaceDark,
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .fillMaxHeight(0.76f)
            ) {
                Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = tr("选择服务端 $dir 图片", "Select Server $dir Image"),
                            color = TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(
                            onClick = {
                                serverPickerDir = null
                                pickingSlot = null
                            }
                        ) {
                            Icon(Icons.Rounded.Close, tr("关闭", "Close"), tint = TextSecondary)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    if (isLoadingPicker && filteredAssets.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = PrimaryPurple)
                        }
                    } else if (filteredAssets.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(tr("当前 $dir 目录暂无可选图片", "No images in $dir directory"), color = TextHint, fontSize = 13.sp)
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            items(filteredAssets, key = { it.uniqueKey }) { asset ->
                                Box(
                                    modifier = Modifier
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(BackgroundAlt)
                                        .clickable {
                                            val item = CompareImageItem(
                                                model = asset.url,
                                                label = asset.filename,
                                                sourceTag = dir
                                            )
                                            if (pickingSlot == 0) imageA = item else imageB = item
                                            serverPickerDir = null
                                            pickingSlot = null
                                        }
                                ) {
                                    AsyncImage(
                                        model = asset.thumbnailUrl.ifBlank { asset.url },
                                        contentDescription = asset.filename,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                            if (pickerHasMore) {
                                item(span = { GridItemSpan(3) }) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        TextButton(
                                            enabled = !isLoadingPicker,
                                            onClick = onLoadMorePickerAssets
                                        ) {
                                            Text(
                                                text = if (isLoadingPicker) tr("加载中...", "Loading...") else tr("加载更多", "Load More"),
                                                color = PrimaryPurpleLight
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

    // 全屏对比弹窗
    if (isFullscreen && imageA != null && imageB != null) {
        Dialog(
            onDismissRequest = { isFullscreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                ImageCompareCanvas(
                    imageA = imageA!!,
                    imageB = imageB!!,
                    mode = compareMode,
                    sliderFraction = sliderFraction,
                    onSliderChange = { sliderFraction = it },
                    modifier = Modifier.fillMaxSize()
                )
                IconButton(
                    onClick = { isFullscreen = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(12.dp)
                ) {
                    Icon(Icons.Rounded.Close, tr("关闭全屏", "Close Fullscreen"), tint = Color.White)
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CompareMode.entries.forEach { mode ->
                        val selected = compareMode == mode
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) PrimaryPurple else Color.Black.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, if (selected) PrimaryPurple else Color.White.copy(alpha = 0.2f)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { compareMode = mode }
                        ) {
                            Text(
                                text = mode.label,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) BackgroundDark else Color.White,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompareImageSlotCard(
    slotTitle: String,
    item: CompareImageItem?,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = SurfaceDark,
        border = BorderStroke(1.dp, if (item != null) accentColor.copy(alpha = 0.45f) else BorderSubtle),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(BackgroundAlt),
                contentAlignment = Alignment.Center
            ) {
                if (item != null) {
                    AsyncImage(
                        model = item.model,
                        contentDescription = item.label,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.AddPhotoAlternate,
                        contentDescription = null,
                        tint = TextHint,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(slotTitle, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = accentColor)
                    if (item != null) {
                        Text(
                            text = item.sourceTag,
                            fontSize = 10.sp,
                            color = TextHint
                        )
                    }
                }
                Text(
                    text = item?.label ?: tr("点击选择图片", "Tap to select"),
                    fontSize = 11.sp,
                    color = if (item != null) TextPrimary else TextHint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SourceOptionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = BackgroundAlt,
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, contentDescription = null, tint = PrimaryPurpleLight, modifier = Modifier.size(22.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                Text(subtitle, fontSize = 11.sp, color = TextHint)
            }
        }
    }
}

@Composable
private fun ImageCompareCanvas(
    imageA: CompareImageItem,
    imageB: CompareImageItem,
    mode: CompareMode,
    sliderFraction: Float,
    onSliderChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    when (mode) {
        CompareMode.SIDE_BY_SIDE -> {
            Row(
                modifier = modifier.padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LabeledComparePane("A", imageA, PrimaryPurpleLight, Modifier.weight(1f).fillMaxHeight())
                LabeledComparePane("B", imageB, AccentCyan, Modifier.weight(1f).fillMaxHeight())
            }
        }
        CompareMode.TOP_BOTTOM -> {
            Column(
                modifier = modifier.padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LabeledComparePane("A", imageA, PrimaryPurpleLight, Modifier.weight(1f).fillMaxWidth())
                LabeledComparePane("B", imageB, AccentCyan, Modifier.weight(1f).fillMaxWidth())
            }
        }
        CompareMode.SLIDE_HORIZONTAL -> {
            var boxSize by remember { mutableStateOf(IntSize.Zero) }
            Box(
                modifier = modifier
                    .onSizeChanged { boxSize = it }
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            if (boxSize.width > 0) {
                                onSliderChange((offset.x / boxSize.width.toFloat()).coerceIn(0.02f, 0.98f))
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            if (boxSize.width > 0) {
                                onSliderChange((change.position.x / boxSize.width.toFloat()).coerceIn(0.02f, 0.98f))
                            }
                        }
                    }
            ) {
                // 底层 B（右侧）
                AsyncImage(
                    model = imageB.model,
                    contentDescription = imageB.label,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithContent {
                            val splitX = size.width * sliderFraction
                            clipRect(left = splitX, top = 0f, right = size.width, bottom = size.height) {
                                this@drawWithContent.drawContent()
                            }
                        }
                )
                // 顶层 A（左侧）
                AsyncImage(
                    model = imageA.model,
                    contentDescription = imageA.label,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithContent {
                            val splitX = size.width * sliderFraction
                            clipRect(left = 0f, top = 0f, right = splitX, bottom = size.height) {
                                this@drawWithContent.drawContent()
                            }
                        }
                )
                // A / B 角标
                CornerTag("A", PrimaryPurpleLight, Modifier.align(Alignment.TopStart).padding(10.dp))
                CornerTag("B", AccentCyan, Modifier.align(Alignment.TopEnd).padding(10.dp))

                // 分割线与滑块
                if (boxSize.width > 0) {
                    val splitPx = (boxSize.width * sliderFraction).roundToInt()
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(splitPx - 1, 0) }
                            .width(2.dp)
                            .fillMaxHeight()
                            .background(Color.White.copy(alpha = 0.9f))
                    )
                    Surface(
                        shape = CircleShape,
                        color = PrimaryPurple,
                        border = BorderStroke(2.dp, Color.White),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .offset { IntOffset(splitPx - 18.dp.roundToPx(), boxSize.height / 2 - 18.dp.roundToPx()) }
                            .size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.CompareArrows,
                                contentDescription = tr("滑动对比", "Slide Compare"),
                                tint = BackgroundDark,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
        CompareMode.SLIDE_VERTICAL -> {
            var boxSize by remember { mutableStateOf(IntSize.Zero) }
            Box(
                modifier = modifier
                    .onSizeChanged { boxSize = it }
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            if (boxSize.height > 0) {
                                onSliderChange((offset.y / boxSize.height.toFloat()).coerceIn(0.02f, 0.98f))
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        detectVerticalDragGestures { change, _ ->
                            change.consume()
                            if (boxSize.height > 0) {
                                onSliderChange((change.position.y / boxSize.height.toFloat()).coerceIn(0.02f, 0.98f))
                            }
                        }
                    }
            ) {
                // 底层 B（下侧）
                AsyncImage(
                    model = imageB.model,
                    contentDescription = imageB.label,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithContent {
                            val splitY = size.height * sliderFraction
                            clipRect(left = 0f, top = splitY, right = size.width, bottom = size.height) {
                                this@drawWithContent.drawContent()
                            }
                        }
                )
                // 顶层 A（上侧）
                AsyncImage(
                    model = imageA.model,
                    contentDescription = imageA.label,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithContent {
                            val splitY = size.height * sliderFraction
                            clipRect(left = 0f, top = 0f, right = size.width, bottom = splitY) {
                                this@drawWithContent.drawContent()
                            }
                        }
                )
                // A / B 角标
                CornerTag("A", PrimaryPurpleLight, Modifier.align(Alignment.TopStart).padding(10.dp))
                CornerTag("B", AccentCyan, Modifier.align(Alignment.BottomStart).padding(10.dp))

                // 分割线与滑块
                if (boxSize.height > 0) {
                    val splitPx = (boxSize.height * sliderFraction).roundToInt()
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(0, splitPx - 1) }
                            .height(2.dp)
                            .fillMaxWidth()
                            .background(Color.White.copy(alpha = 0.9f))
                    )
                    Surface(
                        shape = CircleShape,
                        color = PrimaryPurple,
                        border = BorderStroke(2.dp, Color.White),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .offset { IntOffset(boxSize.width / 2 - 18.dp.roundToPx(), splitPx - 18.dp.roundToPx()) }
                            .size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.UnfoldMore,
                                contentDescription = tr("上下滑动对比", "Vertical Slide Compare"),
                                tint = BackgroundDark,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LabeledComparePane(
    badge: String,
    item: CompareImageItem,
    badgeColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(BackgroundAlt),
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = item.model,
            contentDescription = item.label,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )
        CornerTag(badge, badgeColor, Modifier.align(Alignment.TopStart).padding(8.dp))
    }
}

@Composable
private fun CornerTag(label: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = CircleShape,
        color = Color.Black.copy(alpha = 0.68f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.7f)),
        modifier = modifier.size(24.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = color,
                maxLines = 1
            )
        }
    }
}

private fun resolveUriDisplayName(context: android.content.Context, uri: Uri): String? {
    if (uri.scheme == "content") {
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return cursor.getString(idx)
                }
            }
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/')
}

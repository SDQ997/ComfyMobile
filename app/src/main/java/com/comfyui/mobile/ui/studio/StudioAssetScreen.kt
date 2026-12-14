package com.comfyui.mobile.ui.studio

import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.comfyui.mobile.ui.i18n.AppI18n
import com.comfyui.mobile.ui.i18n.tr
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import me.saket.telephoto.zoomable.ZoomSpec
import me.saket.telephoto.zoomable.coil.ZoomableAsyncImage
import me.saket.telephoto.zoomable.rememberZoomableImageState
import me.saket.telephoto.zoomable.rememberZoomableState
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.comfyui.mobile.data.models.AssetKind
import com.comfyui.mobile.data.models.HistoryAssetItem
import com.comfyui.mobile.data.models.WorkflowCategory
import com.comfyui.mobile.ui.components.VideoPlayer
import com.comfyui.mobile.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun StudioAssetScreen(
    assets: List<HistoryAssetItem>,
    assetMetaMap: Map<String, String>,
    videoThumbMap: Map<String, String>,
    isLoading: Boolean,
    assetDir: String,
    filterKind: String,
    totalCount: Int,
    allCount: Int,
    hasMore: Boolean,
    isLoadingMore: Boolean,
    downloadProgress: Float?,
    downloadingFilename: String?,
    isDownloadPaused: Boolean,
    selectedAsset: HistoryAssetItem?,
    nsfwMode: Boolean,
    hiddenAssetKeys: Set<String>,
    nsfwAssetKeys: Set<String>,
    onToggleAssetHidden: (HistoryAssetItem) -> Unit,
    onToggleAssetNsfw: (HistoryAssetItem) -> Unit,
    onSelectAsset: (HistoryAssetItem?) -> Unit,
    onSelectDir: (String) -> Unit,
    onSelectFilter: (String) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onSaveToGallery: (HistoryAssetItem) -> Unit,
    onTogglePauseDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onResolveAssetMeta: (HistoryAssetItem) -> Unit,
    onReportImageSize: (String, Int, Int) -> Unit,
    onLoadAssetDetailMeta: suspend (HistoryAssetItem) -> JsonObject?,
    onDeleteAssets: (List<HistoryAssetItem>) -> Unit,
    onRelayToCategory: (HistoryAssetItem, WorkflowCategory) -> Unit
) {
    var isPrivacyMode by remember { mutableStateOf(false) }
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var previewFullScreen by remember { mutableStateOf<HistoryAssetItem?>(null) }

    val gridState = rememberLazyGridState()
    val visibleAssets = remember(assets, nsfwMode, nsfwAssetKeys) {
        if (nsfwMode) assets else assets.filterNot { it.matchesKeySet(nsfwAssetKeys) }
    }
    val previewableAssets = remember(visibleAssets, isPrivacyMode, hiddenAssetKeys) {
        visibleAssets.filterNot { isPrivacyMode || it.matchesKeySet(hiddenAssetKeys) }
    }
    val firstAssetKey = visibleAssets.firstOrNull()?.uniqueKey

    LaunchedEffect(Unit) {
        if (assets.isEmpty() && !isLoading) {
            onRefresh()
        }
    }

    LaunchedEffect(filterKind, firstAssetKey) {
        if (firstAssetKey != null) {
            gridState.scrollToItem(0)
        }
    }

    LaunchedEffect(gridState, hasMore, isLoadingMore, assets.size) {
        snapshotFlow {
            val layoutInfo = gridState.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            gridState.isScrollInProgress && totalItems > 0 && lastVisible >= totalItems - 2
        }
            .distinctUntilChanged()
            .collect { shouldLoadMore ->
                if (shouldLoadMore && hasMore && !isLoadingMore) {
                    onLoadMore()
                }
            }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundDark)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isSelectionMode) {
                Text(tr("已选 ${selectedKeys.size} 项", "${selectedKeys.size} selected"), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = {
                        selectedKeys = if (selectedKeys.size == assets.size) emptySet()
                        else assets.map { it.uniqueKey }.toSet()
                    }) {
                        Text(
                            text = if (selectedKeys.size == assets.size && assets.isNotEmpty()) tr("全不选", "Deselect All") else tr("全选", "Select All"),
                            color = PrimaryPurpleLight,
                            fontSize = 13.sp
                        )
                    }
                    TextButton(
                        enabled = selectedKeys.isNotEmpty(),
                        onClick = { showDeleteConfirm = true }
                    ) {
                        Text(tr("删除(${selectedKeys.size})", "Delete (${selectedKeys.size})"), color = if (selectedKeys.isNotEmpty()) SemanticRose else TextHint, fontSize = 13.sp)
                    }
                    TextButton(onClick = {
                        isSelectionMode = false
                        selectedKeys = emptySet()
                    }) {
                        Text(tr("取消", "Cancel"), color = TextSecondary, fontSize = 13.sp)
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(tr("资产库", "Assets"), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SurfaceDark,
                        border = BorderStroke(1.dp, BorderSubtle)
                    ) {
                        Row(modifier = Modifier.padding(2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            listOf("output" to tr("输出", "Output"), "input" to tr("输入", "Input")).forEach { (dirKey, label) ->
                                val selected = assetDir == dirKey
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (selected) PrimaryPurpleBg else Color.Transparent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onSelectDir(dirKey) }
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (selected) PrimaryPurpleLight else TextSecondary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isPrivacyMode) PrimaryPurpleBg else SurfaceDark,
                        border = BorderStroke(1.dp, if (isPrivacyMode) PrimaryPurple else BorderSubtle),
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { isPrivacyMode = !isPrivacyMode }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isPrivacyMode) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (isPrivacyMode) tr("退出隐藏模式", "Exit Privacy Mode") else tr("隐藏模式", "Privacy Mode"),
                                tint = if (isPrivacyMode) PrimaryPurpleLight else TextSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SurfaceDark,
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onRefresh)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isLoading) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = PrimaryPurple)
                            } else {
                                Icon(Icons.Rounded.Refresh, tr("刷新", "Refresh"), tint = TextSecondary, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "all" to tr("全部 ($allCount)", "All ($allCount)"),
                "image" to tr("图片", "Images"),
                "video" to tr("视频", "Videos"),
                "text" to tr("文本", "Text"),
                "audio" to tr("音频", "Audio")
            ).forEach { (kindKey, label) ->
                val selected = filterKind == kindKey
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (selected) PrimaryPurple else SurfaceDark,
                    border = BorderStroke(if (selected) 0.dp else 0.75.dp, if (selected) Color.Transparent else BorderSubtle),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onSelectFilter(kindKey) }
                ) {
                    Text(
                        text = label,
                        color = if (selected) BackgroundDark else TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        if (downloadProgress != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = SurfaceDark,
                border = BorderStroke(1.dp, PrimaryPurple.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val pct = (downloadProgress * 100).toInt().coerceIn(0, 100)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isDownloadPaused) {
                                tr("已暂停 ${downloadingFilename.orEmpty()}", "Paused ${downloadingFilename.orEmpty()}")
                            } else {
                                tr("正在保存 ${downloadingFilename.orEmpty()}", "Saving ${downloadingFilename.orEmpty()}")
                            },
                            fontSize = 12.sp,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "$pct%",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryPurpleLight
                        )
                        Surface(
                            shape = CircleShape,
                            color = BackgroundAlt,
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onTogglePauseDownload)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isDownloadPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                    contentDescription = if (isDownloadPaused) tr("继续", "Resume") else tr("暂停", "Pause"),
                                    tint = PrimaryPurpleLight,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = BackgroundAlt,
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onCancelDownload)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = tr("取消", "Cancel"),
                                    tint = SemanticRose,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                    LinearProgressIndicator(
                        progress = { downloadProgress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = PrimaryPurple,
                        trackColor = BackgroundAlt
                    )
                }
            }
        }

        if (visibleAssets.isEmpty() && !isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(tr("暂无服务端作品", "No Server Assets"), color = TextSecondary, fontSize = 14.sp)
            }
        } else {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
                contentPadding = PaddingValues(bottom = 96.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(visibleAssets, key = { it.uniqueKey }) { asset ->
                    LaunchedEffect(asset.uniqueKey) {
                        onResolveAssetMeta(asset)
                    }
                    val isChecked = asset.uniqueKey in selectedKeys
                    val isAssetHidden = isPrivacyMode || asset.matchesKeySet(hiddenAssetKeys)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SurfaceDark,
                        border = if (isChecked) BorderStroke(2.dp, PrimaryPurple) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .combinedClickable(
                                onClick = {
                                    if (isSelectionMode) {
                                        selectedKeys = if (isChecked) selectedKeys - asset.uniqueKey else selectedKeys + asset.uniqueKey
                                    } else if (!isAssetHidden) {
                                        onSelectAsset(asset)
                                    }
                                },
                                onLongClick = {
                                    isSelectionMode = true
                                    selectedKeys = selectedKeys + asset.uniqueKey
                                }
                            )
                    ) {
                        Column {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(206.dp)
                                    .background(SurfaceElevated)
                            ) {
                                when (asset.kind) {
                                    AssetKind.VIDEO -> {
                                        val thumbPath = videoThumbMap[asset.uniqueKey]
                                        var isThumbLoading by remember(asset.uniqueKey, thumbPath) { mutableStateOf(true) }
                                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            if (!thumbPath.isNullOrBlank()) {
                                                AsyncImage(
                                                    model = if (thumbPath.startsWith("http", ignoreCase = true)) {
                                                        thumbPath
                                                    } else {
                                                        java.io.File(thumbPath)
                                                    },
                                                    contentDescription = asset.filename,
                                                    contentScale = ContentScale.Crop,
                                                    onLoading = { isThumbLoading = true },
                                                    onSuccess = { isThumbLoading = false },
                                                    onError = { isThumbLoading = false },
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .then(if (isAssetHidden) Modifier.blur(26.dp) else Modifier)
                                                )
                                            }
                                            if (thumbPath.isNullOrBlank() || isThumbLoading) {
                                                ShimmerSweepOverlay(modifier = Modifier.fillMaxSize())
                                            }
                                            Icon(
                                                Icons.Rounded.PlayCircleFilled,
                                                contentDescription = tr("视频", "Video"),
                                                tint = Color.White.copy(alpha = 0.88f),
                                                modifier = Modifier.size(44.dp)
                                            )
                                        }
                                    }
                                    AssetKind.AUDIO -> {
                                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Rounded.AudioFile,
                                                contentDescription = tr("音频", "Audio"),
                                                tint = PrimaryPurpleLight,
                                                modifier = Modifier.size(42.dp)
                                            )
                                        }
                                    }
                                    AssetKind.TEXT -> {
                                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Rounded.Description,
                                                contentDescription = tr("文本", "Text"),
                                                tint = AccentCyan,
                                                modifier = Modifier.size(42.dp)
                                            )
                                        }
                                    }
                                    AssetKind.IMAGE -> {
                                        var useOriginalFallback by remember(asset.uniqueKey) { mutableStateOf(false) }
                                        var isImageLoading by remember(asset.uniqueKey) { mutableStateOf(true) }
                                        Box(modifier = Modifier.fillMaxSize()) {
                                            AsyncImage(
                                                model = if (useOriginalFallback) asset.url else asset.thumbnailUrl,
                                                contentDescription = asset.filename,
                                                contentScale = ContentScale.Crop,
                                                onLoading = { isImageLoading = true },
                                                onSuccess = { state ->
                                                    isImageLoading = false
                                                    if (useOriginalFallback || asset.thumbnailUrl == asset.url) {
                                                        val d = state.result.drawable
                                                        onReportImageSize(asset.uniqueKey, d.intrinsicWidth, d.intrinsicHeight)
                                                    }
                                                },
                                                onError = {
                                                    if (!useOriginalFallback && asset.thumbnailUrl != asset.url) {
                                                        useOriginalFallback = true
                                                    } else {
                                                        isImageLoading = false
                                                    }
                                                },
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .then(if (isAssetHidden) Modifier.blur(26.dp) else Modifier)
                                            )
                                            if (isImageLoading) {
                                                ShimmerSweepOverlay(modifier = Modifier.fillMaxSize())
                                            }
                                        }
                                    }
                                }
                                if (isAssetHidden) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color(0xB8101218)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.VisibilityOff,
                                            contentDescription = tr("已隐藏", "Hidden"),
                                            tint = TextSecondary,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                }
                                if (asset.kind == AssetKind.TEXT || asset.kind == AssetKind.AUDIO) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = Color.Black.copy(alpha = 0.55f),
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(8.dp)
                                    ) {
                                        Text(
                                            text = if (asset.kind == AssetKind.AUDIO) tr("音频", "Audio") else tr("文字", "Text"),
                                            color = Color.White,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                if (isSelectionMode) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(8.dp)
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(if (isChecked) PrimaryPurple else Color.Black.copy(alpha = 0.55f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isChecked) {
                                            Icon(Icons.Rounded.Check, null, tint = BackgroundDark, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp)
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.55f))
                                            .clickable { onToggleAssetHidden(asset) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (isAssetHidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = if (isAssetHidden) tr("显示资源", "Show Asset") else tr("隐藏资源", "Hide Asset"),
                                            tint = if (isAssetHidden) TextSecondary else Color.White.copy(alpha = 0.9f),
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                                val overlayMeta = assetMetaMap[asset.uniqueKey]
                                if (!overlayMeta.isNullOrBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = Color.Black.copy(alpha = 0.6f),
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(8.dp)
                                    ) {
                                        Text(
                                            text = overlayMeta,
                                            color = Color.White,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = asset.filename,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
                item(key = "paging_footer", span = { GridItemSpan(2) }) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = hasMore && !isLoadingMore) {
                                onLoadMore()
                            }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = when {
                                isLoadingMore -> tr("正在加载更多...", "Loading more...")
                                hasMore -> tr("上滑或点击加载更多 (${assets.size}/$totalCount)", "Scroll or tap to load more (${assets.size}/$totalCount)")
                                else -> tr("已加载全部 $totalCount 项", "All $totalCount items loaded")
                            },
                            fontSize = 11.sp,
                            color = if (hasMore) PrimaryPurpleLight else TextHint
                        )
                    }
                }
            }
        }
    }

    // 底部操作抽屉
    if (selectedAsset != null) {
        var detailMeta by remember(selectedAsset.uniqueKey) { mutableStateOf<JsonObject?>(null) }
        var isLoadingMeta by remember(selectedAsset.uniqueKey) { mutableStateOf(true) }
        LaunchedEffect(selectedAsset.uniqueKey) {
            isLoadingMeta = true
            detailMeta = onLoadAssetDetailMeta(selectedAsset)
            isLoadingMeta = false
        }
        val clipboardManager = LocalClipboardManager.current
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

        ModalBottomSheet(
            onDismissRequest = { onSelectAsset(null) },
            sheetState = sheetState,
            containerColor = SurfaceDark,
            contentColor = TextPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.clickable {
                        previewFullScreen = selectedAsset
                        onSelectAsset(null)
                    }
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceElevated),
                        contentAlignment = Alignment.Center
                    ) {
                        if (selectedAsset.isVideo) {
                            val thumbPath = videoThumbMap[selectedAsset.uniqueKey]
                            if (!thumbPath.isNullOrBlank()) {
                                AsyncImage(
                                    model = java.io.File(thumbPath),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(Icons.Rounded.PlayArrow, null, tint = PrimaryPurpleLight)
                            }
                        } else {
                            AsyncImage(
                                model = selectedAsset.thumbnailUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(selectedAsset.filename, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(tr("点击查看大图 / 播放视频", "Tap to view full image / play video"), fontSize = 12.sp, color = PrimaryPurpleLight)
                    }
                }

                // 源数据信息卡片（独立滚动，避免把底部按钮顶出屏幕）
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = BackgroundAlt,
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 200.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(tr("资源源数据", "Metadata"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextSecondary)
                            if (isLoadingMeta) {
                                Text(tr("读取中...", "Loading..."), fontSize = 11.sp, color = TextHint)
                            }
                        }

                        val meta = detailMeta
                        val w = meta?.get("width")?.jsonPrimitive?.intOrNull
                        val h = meta?.get("height")?.jsonPrimitive?.intOrNull
                        val sizeBytes = meta?.get("size")?.jsonPrimitive?.doubleOrNull?.toLong()
                        val format = meta?.get("format")?.jsonPrimitive?.contentOrNull
                        val codec = meta?.get("codec")?.jsonPrimitive?.contentOrNull
                        val durationSec = meta?.get("durationSec")?.jsonPrimitive?.doubleOrNull
                        val fps = meta?.get("fps")?.jsonPrimitive?.doubleOrNull
                        val createdAt = meta?.get("createdAt")?.jsonPrimitive?.doubleOrNull?.toLong()
                            ?: selectedAsset.timestamp.takeIf { it > 0L }
                        val model = meta?.get("model")?.jsonPrimitive?.contentOrNull
                        val seed = meta?.get("seed")?.jsonPrimitive?.contentOrNull
                        val steps = meta?.get("steps")?.jsonPrimitive?.contentOrNull
                        val cfg = meta?.get("cfg")?.jsonPrimitive?.contentOrNull
                        val sampler = meta?.get("sampler")?.jsonPrimitive?.contentOrNull
                        val prompt = meta?.get("prompt")?.jsonPrimitive?.contentOrNull

                        val infoPairs = buildList {
                            if (w != null && h != null) add(tr("分辨率", "Resolution") to "${w} × ${h}")
                            else assetMetaMap[selectedAsset.uniqueKey]?.let { add(tr("规格", "Size") to it) }
                            if (sizeBytes != null) {
                                val sizeStr = when {
                                    sizeBytes >= 1024L * 1024L -> String.format(Locale.US, "%.2f MB", sizeBytes / (1024.0 * 1024.0))
                                    sizeBytes >= 1024L -> String.format(Locale.US, "%.1f KB", sizeBytes / 1024.0)
                                    else -> "${sizeBytes} B"
                                }
                                add(tr("大小", "File Size") to sizeStr)
                            }
                            val fmtText = listOfNotNull(format, codec).distinct().joinToString(" · ")
                            if (fmtText.isNotBlank()) add(tr("格式", "Format") to fmtText)
                            if (durationSec != null) {
                                val fpsPart = if (fps != null) " · ${fps}fps" else ""
                                add(tr("时长", "Duration") to "${durationSec}s$fpsPart")
                            }
                            if (createdAt != null && createdAt > 0L) {
                                val tsStr = remember(createdAt) {
                                    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(createdAt))
                                }
                                add(tr("时间", "Time") to tsStr)
                            }
                            if (!model.isNullOrBlank()) add(tr("模型", "Model") to model)
                            val sampleParts = listOfNotNull(
                                steps?.let { tr("${it}步", "${it} steps") },
                                cfg?.let { "CFG $it" },
                                sampler
                            ).joinToString(" · ")
                            if (sampleParts.isNotBlank()) add(tr("采样", "Sampling") to sampleParts)
                            if (!seed.isNullOrBlank()) add(tr("种子", "Seed") to seed)
                        }

                        if (infoPairs.isEmpty() && !isLoadingMeta) {
                            Text(tr("目录: ${selectedAsset.type.ifBlank { "output" }}", "Dir: ${selectedAsset.type.ifBlank { "output" }}"), fontSize = 11.sp, color = TextHint)
                        } else {
                            infoPairs.chunked(2).forEach { rowPairs ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    rowPairs.forEach { (label, value) ->
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(label, fontSize = 10.sp, color = TextHint)
                                            Text(
                                                text = value,
                                                fontSize = 12.sp,
                                                color = TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (rowPairs.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }

                        if (!prompt.isNullOrBlank()) {
                            HorizontalDivider(color = BorderSubtle, thickness = 0.75.dp)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(tr("提示词", "Prompt"), fontSize = 10.sp, color = TextHint)
                                Text(
                                    text = tr("复制", "Copy"),
                                    fontSize = 11.sp,
                                    color = PrimaryPurpleLight,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { clipboardManager.setText(AnnotatedString(prompt)) }
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            SelectionContainer {
                                Text(
                                    text = prompt,
                                    fontSize = 11.sp,
                                    color = TextSecondary,
                                    lineHeight = 16.sp
                                )
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            previewFullScreen = selectedAsset
                            onSelectAsset(null)
                        },
                        border = BorderStroke(1.dp, BorderDefault),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(tr("全屏预览", "Preview"), color = TextPrimary, fontSize = 13.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            val target = selectedAsset
                            onSelectAsset(null)
                            onSaveToGallery(target)
                        },
                        border = BorderStroke(1.dp, BorderDefault),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(tr("保存到相册", "Save"), color = TextPrimary, fontSize = 13.sp, maxLines = 1)
                    }
                }
                val isMarkedNsfw = selectedAsset.matchesKeySet(nsfwAssetKeys)
                OutlinedButton(
                    onClick = { onToggleAssetNsfw(selectedAsset) },
                    border = BorderStroke(1.dp, if (isMarkedNsfw) SemanticRose.copy(alpha = 0.5f) else BorderDefault),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = if (isMarkedNsfw) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                        contentDescription = null,
                        tint = if (isMarkedNsfw) SemanticRose else TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isMarkedNsfw) tr("取消 NSFW", "Unmark NSFW") else tr("标记为 NSFW", "Mark NSFW"),
                        color = if (isMarkedNsfw) SemanticRose else TextPrimary,
                        fontSize = 13.sp
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showDeleteConfirm) {
        val toDelete = assets.filter { it.uniqueKey in selectedKeys }
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = SurfaceDark,
            title = { Text(tr("确认删除 ${toDelete.size} 项资产？", "Delete ${toDelete.size} assets?"), color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = { Text(tr("将直接物理删除服务端 output 目录中的对应文件，不可恢复。", "This will permanently delete the files from the server directory."), color = TextSecondary, fontSize = 13.sp) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteAssets(toDelete)
                        showDeleteConfirm = false
                        isSelectionMode = false
                        selectedKeys = emptySet()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SemanticRose)
                ) {
                    Text(tr("删除", "Delete"), color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(tr("取消", "Cancel"), color = TextSecondary)
                }
            }
        )
    }

    // 全屏预览弹窗（支持左右滑动切换上一项/下一项）
    if (previewFullScreen != null) {
        val targetAsset = previewFullScreen!!
        val pagerItems = remember(previewableAssets, targetAsset.uniqueKey) {
            if (previewableAssets.any { it.uniqueKey == targetAsset.uniqueKey }) previewableAssets
            else listOf(targetAsset) + previewableAssets
        }
        val currentPagerItems by rememberUpdatedState(pagerItems)
        val initialPage = remember(targetAsset.uniqueKey, pagerItems) {
            pagerItems.indexOfFirst { it.uniqueKey == targetAsset.uniqueKey }.coerceAtLeast(0)
        }
        val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { currentPagerItems.size })
        var isCurrentImageZoomed by remember { mutableStateOf(false) }

        LaunchedEffect(pagerState.currentPage, pagerItems) {
            isCurrentImageZoomed = false
            val currentItem = pagerItems.getOrNull(pagerState.currentPage)
            if (currentItem != null && selectedAsset != null && selectedAsset.uniqueKey != currentItem.uniqueKey) {
                onSelectAsset(currentItem)
            }
            if (pagerState.currentPage >= pagerItems.size - 3 && hasMore && !isLoadingMore) {
                onLoadMore()
            }
        }

        Dialog(
            onDismissRequest = { previewFullScreen = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                HorizontalPager(
                    state = pagerState,
                    key = { page -> currentPagerItems.getOrNull(page)?.uniqueKey ?: "empty_$page" },
                    userScrollEnabled = !isCurrentImageZoomed,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    val asset = currentPagerItems.getOrNull(page) ?: return@HorizontalPager
                    val isCurrentPage = pagerState.currentPage == page
                    Box(modifier = Modifier.fillMaxSize()) {
                        when (asset.kind) {
                            AssetKind.VIDEO -> {
                                if (isCurrentPage) {
                                    VideoPlayer(
                                        videoUrl = asset.url,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    val thumbPath = videoThumbMap[asset.uniqueKey]
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (!thumbPath.isNullOrBlank()) {
                                            AsyncImage(
                                                model = thumbPath,
                                                contentDescription = asset.filename,
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                        Icon(
                                            Icons.Rounded.PlayCircle,
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.7f),
                                            modifier = Modifier.size(56.dp)
                                        )
                                    }
                                }
                            }
                            AssetKind.AUDIO -> {
                                var isPrepared by remember(asset.url) { mutableStateOf(false) }
                                var isPlaying by remember(asset.url) { mutableStateOf(false) }
                                var durationMs by remember(asset.url) { mutableStateOf(0) }
                                var positionMs by remember(asset.url) { mutableStateOf(0) }
                                var audioError by remember(asset.url) { mutableStateOf<String?>(null) }

                                if (isCurrentPage) {
                                    val audioContext = LocalContext.current
                                    val mediaPlayer = remember(asset.url) { MediaPlayer() }

                                    DisposableEffect(asset.url, isCurrentPage) {
                                        var released = false
                                        isPrepared = false
                                        isPlaying = false
                                        audioError = null
                                        try {
                                            mediaPlayer.setAudioAttributes(
                                                AudioAttributes.Builder()
                                                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                                    .setUsage(AudioAttributes.USAGE_MEDIA)
                                                    .build()
                                            )
                                            val authHeaders = (audioContext.applicationContext as? com.comfyui.mobile.ComfyUIMobileApp)
                                                ?.api?.getAuthHeaders().orEmpty()
                                            if (authHeaders.isNotEmpty()) {
                                                mediaPlayer.setDataSource(audioContext, android.net.Uri.parse(asset.url), authHeaders)
                                            } else {
                                                mediaPlayer.setDataSource(asset.url)
                                            }
                                            mediaPlayer.setOnPreparedListener { mp ->
                                                if (!released) {
                                                    isPrepared = true
                                                    durationMs = mp.duration.coerceAtLeast(0)
                                                    mp.start()
                                                    isPlaying = true
                                                }
                                            }
                                            mediaPlayer.setOnCompletionListener {
                                                if (!released) {
                                                    isPlaying = false
                                                    positionMs = durationMs
                                                }
                                            }
                                            mediaPlayer.setOnErrorListener { _, what, extra ->
                                                if (!released) {
                                                    audioError = AppI18n.tr("播放失败 ($what/$extra)", "Playback error ($what/$extra)")
                                                    isPrepared = false
                                                    isPlaying = false
                                                }
                                                true
                                            }
                                            mediaPlayer.prepareAsync()
                                        } catch (e: Exception) {
                                            audioError = e.message ?: AppI18n.tr("无法加载音频", "Failed to load audio")
                                        }
                                        onDispose {
                                            released = true
                                            runCatching {
                                                if (mediaPlayer.isPlaying) mediaPlayer.stop()
                                                mediaPlayer.release()
                                            }
                                        }
                                    }

                                    LaunchedEffect(isPlaying, isPrepared) {
                                        while (isPlaying && isPrepared) {
                                            positionMs = runCatching { mediaPlayer.currentPosition }.getOrDefault(positionMs)
                                            delay(250)
                                        }
                                    }

                                    fun fmtTime(ms: Int): String {
                                        val sec = (ms / 1000).coerceAtLeast(0)
                                        return String.format(Locale.getDefault(), "%02d:%02d", sec / 60, sec % 60)
                                    }

                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(24.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(20.dp),
                                            color = SurfaceDark,
                                            border = BorderStroke(1.dp, BorderSubtle),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(24.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(18.dp)
                                            ) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = PrimaryPurpleBg,
                                                    border = BorderStroke(1.dp, PrimaryPurple.copy(alpha = 0.45f)),
                                                    modifier = Modifier.size(72.dp)
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(
                                                            Icons.Rounded.AudioFile,
                                                            contentDescription = null,
                                                            tint = PrimaryPurpleLight,
                                                            modifier = Modifier.size(36.dp)
                                                        )
                                                    }
                                                }

                                                Text(
                                                    text = asset.filename,
                                                    color = TextPrimary,
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )

                                                when {
                                                    audioError != null -> {
                                                        Text(audioError!!, color = SemanticRose, fontSize = 13.sp)
                                                    }
                                                    !isPrepared -> {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                        ) {
                                                            CircularProgressIndicator(
                                                                modifier = Modifier.size(20.dp),
                                                                strokeWidth = 2.dp,
                                                                color = PrimaryPurple
                                                            )
                                                            Text(tr("正在加载音频...", "Loading audio..."), color = TextSecondary, fontSize = 13.sp)
                                                        }
                                                    }
                                                    else -> {
                                                        val maxDur = durationMs.coerceAtLeast(1).toFloat()
                                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                            Slider(
                                                                value = positionMs.coerceIn(0, durationMs.coerceAtLeast(1)).toFloat(),
                                                                onValueChange = { newVal ->
                                                                    val target = newVal.toInt()
                                                                    positionMs = target
                                                                    runCatching { mediaPlayer.seekTo(target) }
                                                                },
                                                                valueRange = 0f..maxDur,
                                                                colors = SliderDefaults.colors(
                                                                    thumbColor = PrimaryPurple,
                                                                    activeTrackColor = PrimaryPurple
                                                                )
                                                            )
                                                            Row(
                                                                modifier = Modifier.fillMaxWidth(),
                                                                horizontalArrangement = Arrangement.SpaceBetween
                                                            ) {
                                                                Text(fmtTime(positionMs), color = TextSecondary, fontSize = 12.sp)
                                                                Text(fmtTime(durationMs), color = TextSecondary, fontSize = 12.sp)
                                                            }
                                                        }

                                                        Surface(
                                                            shape = CircleShape,
                                                            color = PrimaryPurple,
                                                            modifier = Modifier
                                                                .size(56.dp)
                                                                .clip(CircleShape)
                                                                .clickable {
                                                                    runCatching {
                                                                        if (mediaPlayer.isPlaying) {
                                                                            mediaPlayer.pause()
                                                                            isPlaying = false
                                                                        } else {
                                                                            if (positionMs >= durationMs && durationMs > 0) {
                                                                                mediaPlayer.seekTo(0)
                                                                                positionMs = 0
                                                                            }
                                                                            mediaPlayer.start()
                                                                            isPlaying = true
                                                                        }
                                                                    }
                                                                }
                                                        ) {
                                                            Box(contentAlignment = Alignment.Center) {
                                                                Icon(
                                                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                                    contentDescription = if (isPlaying) tr("暂停", "Pause") else tr("播放", "Play"),
                                                                    tint = Color.White,
                                                                    modifier = Modifier.size(30.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    Box(
                                        modifier = Modifier.fillMaxSize().padding(24.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(20.dp),
                                            color = SurfaceDark,
                                            border = BorderStroke(1.dp, BorderSubtle),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(24.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.AudioFile,
                                                    contentDescription = null,
                                                    tint = PrimaryPurpleLight,
                                                    modifier = Modifier.size(44.dp)
                                                )
                                                Text(
                                                    text = asset.filename,
                                                    color = TextPrimary,
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                    AssetKind.TEXT -> {
                        val clipboard = LocalClipboardManager.current
                        val textContext = LocalContext.current
                        var textContent by remember(asset.url) { mutableStateOf<String?>(null) }
                        var textError by remember(asset.url) { mutableStateOf<String?>(null) }
                        var copied by remember(asset.url) { mutableStateOf(false) }

                        LaunchedEffect(asset.url) {
                            textContent = null
                            textError = null
                            copied = false
                            try {
                                val authHeaders = (textContext.applicationContext as? com.comfyui.mobile.ComfyUIMobileApp)
                                    ?.api?.getAuthHeaders().orEmpty()
                                val loaded = withContext(Dispatchers.IO) {
                                    val conn = (URL(asset.url).openConnection() as HttpURLConnection).apply {
                                        connectTimeout = 8000
                                        readTimeout = 8000
                                        requestMethod = "GET"
                                        authHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
                                    }
                                    try {
                                        val code = conn.responseCode
                                        if (code !in 200..299) {
                                            error("HTTP $code")
                                        }
                                        conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                                    } finally {
                                        conn.disconnect()
                                    }
                                }
                                textContent = loaded
                            } catch (e: Exception) {
                                textError = e.message ?: AppI18n.tr("加载文本失败", "Failed to load text")
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .statusBarsPadding()
                                .navigationBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(end = 44.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Description,
                                    contentDescription = null,
                                    tint = AccentCyan,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = asset.filename,
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (!textContent.isNullOrEmpty()) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (copied) SemanticGreenBg else PrimaryPurple.copy(alpha = 0.25f),
                                        border = BorderStroke(
                                            1.dp,
                                            if (copied) SemanticGreen.copy(alpha = 0.5f) else PrimaryPurple.copy(alpha = 0.6f)
                                        ),
                                        modifier = Modifier.clickable {
                                            clipboard.setText(AnnotatedString(textContent.orEmpty()))
                                            copied = true
                                        }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                                contentDescription = null,
                                                tint = if (copied) SemanticGreen else PrimaryPurpleLight,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = if (copied) tr("已复制", "Copied") else tr("复制", "Copy"),
                                                color = if (copied) SemanticGreen else PrimaryPurpleLight,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = SurfaceDark,
                                border = BorderStroke(1.dp, BorderSubtle),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(16.dp)
                                ) {
                                    when {
                                        textError != null -> {
                                            Text(
                                                text = tr("读取失败: $textError", "Load failed: $textError"),
                                                color = SemanticRose,
                                                fontSize = 14.sp,
                                                modifier = Modifier.align(Alignment.Center)
                                            )
                                        }
                                        textContent == null -> {
                                            Column(
                                                modifier = Modifier.align(Alignment.Center),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                CircularProgressIndicator(color = PrimaryPurple)
                                                Text(
                                                    tr("正在加载文本...", "Loading text..."),
                                                    color = Color.White.copy(alpha = 0.8f),
                                                    fontSize = 13.sp
                                                )
                                            }
                                        }
                                        else -> {
                                            SelectionContainer {
                                                Text(
                                                    text = textContent.orEmpty().ifBlank { tr("(空文本)", "(Empty)") },
                                                    color = TextPrimary,
                                                    fontSize = 14.sp,
                                                    lineHeight = 22.sp,
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .verticalScroll(rememberScrollState())
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        val context = LocalContext.current
                        var retryTrigger by remember(asset.url) { mutableIntStateOf(0) }
                        val zoomableState = rememberZoomableState(
                            zoomSpec = ZoomSpec(maxZoomFactor = 5f)
                        )
                        val imageState = rememberZoomableImageState(zoomableState)
                        val fullImageRequest = remember(asset.url, retryTrigger) {
                            ImageRequest.Builder(context)
                                .data(asset.url)
                                .crossfade(false)
                                .build()
                        }

                        LaunchedEffect(zoomableState.zoomFraction, isCurrentPage) {
                            if (isCurrentPage) {
                                isCurrentImageZoomed = (zoomableState.zoomFraction ?: 0f) > 0.05f
                            }
                        }

                        Box(modifier = Modifier.fillMaxSize()) {
                            ZoomableAsyncImage(
                                model = fullImageRequest,
                                contentDescription = asset.filename,
                                state = imageState,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (!imageState.isImageDisplayed) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    ShimmerSweepOverlay(modifier = Modifier.fillMaxSize())
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color.Black.copy(alpha = 0.55f),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .navigationBarsPadding()
                                            .padding(bottom = 48.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .clickable { retryTrigger++ }
                                    ) {
                                        Text(
                                            text = tr("正在加载原图...", "Loading full image..."),
                                            color = Color.White.copy(alpha = 0.85f),
                                            fontSize = 12.sp,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                        }
                    }
                }
                val currentAsset = pagerItems.getOrNull(pagerState.currentPage)
                if (currentAsset != null) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.Black.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .statusBarsPadding()
                            .padding(start = 16.dp, top = 16.dp, end = 64.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "${pagerState.currentPage + 1} / ${pagerItems.size}",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = currentAsset.filename,
                                color = Color.White.copy(alpha = 0.78f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                IconButton(
                    onClick = { previewFullScreen = null },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(12.dp)
                ) {
                    Icon(Icons.Rounded.Close, tr("关闭", "Close"), tint = Color.White)
                }
            }
        }
    }
}

@Composable
private fun ShimmerSweepOverlay(modifier: Modifier = Modifier) {
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    val transition = rememberInfiniteTransition(label = "asset_shimmer")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_progress"
    )
    val period = (boxSize.width.toFloat() * 1.15f).coerceAtLeast(360f)
    val shiftX = progress * period
    val shiftY = shiftX * 0.55f
    val brush = Brush.linearGradient(
        colors = listOf(
            Color.Transparent,
            Color.White.copy(alpha = 0.05f),
            Color.White.copy(alpha = 0.16f),
            Color.White.copy(alpha = 0.05f),
            Color.Transparent
        ),
        start = Offset(shiftX, shiftY),
        end = Offset(shiftX + period, shiftY + period * 0.55f),
        tileMode = TileMode.Repeated
    )
    Box(
        modifier = modifier
            .onSizeChanged { boxSize = it }
            .background(brush)
    )
}

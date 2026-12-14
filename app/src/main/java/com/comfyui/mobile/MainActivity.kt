package com.comfyui.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.comfyui.mobile.data.models.HistoryAssetItem
import com.comfyui.mobile.ui.i18n.AppLanguage
import com.comfyui.mobile.ui.i18n.LocalAppLanguage
import com.comfyui.mobile.ui.i18n.tr
import com.comfyui.mobile.ui.studio.*
import com.comfyui.mobile.ui.theme.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ComfyUIMobileTheme(darkTheme = true) {
                StudioApp()
            }
        }
    }
}

enum class StudioTab(
    val labelZh: String,
    val labelEn: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    STUDIO("创作", "Create", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
    TASKS("任务", "Tasks", Icons.Rounded.Bolt, Icons.Outlined.Bolt),
    ASSETS("资产", "Assets", Icons.Rounded.PhotoLibrary, Icons.Outlined.PhotoLibrary),
    TOOLS("工具", "Tools", Icons.Rounded.Build, Icons.Outlined.Build),
    SETTINGS("设置", "Settings", Icons.Rounded.Settings, Icons.Outlined.Settings);

    @Composable
    fun label(): String = tr(labelZh, labelEn)
}

@Composable
fun StudioApp(vm: StudioViewModel = viewModel()) {
    var currentTab by remember { mutableStateOf(StudioTab.STUDIO) }

    LaunchedEffect(currentTab) {
        if (currentTab == StudioTab.ASSETS) {
            vm.refreshAssets()
        }
    }
    var selectedAsset by remember { mutableStateOf<HistoryAssetItem?>(null) }

    val isConnected by vm.isConnected.collectAsStateWithLifecycle()
    val serverUrl by vm.serverUrl.collectAsStateWithLifecycle()
    val workflowDir by vm.workflowDir.collectAsStateWithLifecycle()
    val urlHistory by vm.urlHistory.collectAsStateWithLifecycle()
    val loraSearchHistory by vm.loraSearchHistory.collectAsStateWithLifecycle()
    val nodeUrlHistory by vm.nodeUrlHistory.collectAsStateWithLifecycle()
    val workflowDirHistory by vm.workflowDirHistory.collectAsStateWithLifecycle()
    val autoCleanup by vm.autoCleanup.collectAsStateWithLifecycle()
    val nsfwMode by vm.nsfwMode.collectAsStateWithLifecycle()
    val fullDurationFormat by vm.fullDurationFormat.collectAsStateWithLifecycle()
    val appLanguage by vm.appLanguage.collectAsStateWithLifecycle()
    val accessToken by vm.accessToken.collectAsStateWithLifecycle()
    val hiddenAssetKeys by vm.hiddenAssetKeys.collectAsStateWithLifecycle()
    val nsfwAssetKeys by vm.nsfwAssetKeys.collectAsStateWithLifecycle()
    val isCurrentWorkflowNsfw by vm.isCurrentWorkflowNsfw.collectAsStateWithLifecycle()
    val workflows by vm.workflows.collectAsStateWithLifecycle()
    val draftWorkflowPaths by vm.draftWorkflowPaths.collectAsStateWithLifecycle()
    val selectedCategory by vm.selectedCategory.collectAsStateWithLifecycle()
    val isLoadingWorkflows by vm.isLoadingWorkflows.collectAsStateWithLifecycle()

    val activeWorkflow by vm.activeWorkflow.collectAsStateWithLifecycle()
    val fields by vm.fields.collectAsStateWithLifecycle()
    val aiConfig by vm.aiConfig.collectAsStateWithLifecycle()
    val aiConfigs by vm.aiConfigs.collectAsStateWithLifecycle()
    val activeAiConfigId by vm.activeAiConfigId.collectAsStateWithLifecycle()
    val skills by vm.promptSkills.collectAsStateWithLifecycle()
    val workflowSkillMap by vm.workflowSkillMap.collectAsStateWithLifecycle()
    val optimizingFieldId by vm.optimizingFieldId.collectAsStateWithLifecycle()
    val undoPromptMap by vm.undoPromptMap.collectAsStateWithLifecycle()
    val presets by vm.promptPresets.collectAsStateWithLifecycle()
    val isLoadingConfig by vm.isLoadingConfig.collectAsStateWithLifecycle()
    val isSubmitting by vm.isSubmitting.collectAsStateWithLifecycle()
    val uploadingFieldId by vm.uploadingFieldId.collectAsStateWithLifecycle()
    val uploadProgress by vm.uploadProgress.collectAsStateWithLifecycle()

    val runningTask by vm.runningTask.collectAsStateWithLifecycle()
    val queuedTasks by vm.queuedTasks.collectAsStateWithLifecycle()
    val completedTasks by vm.completedTasks.collectAsStateWithLifecycle()

    val assets by vm.assets.collectAsStateWithLifecycle()
    val assetMetaMap by vm.assetMetaMap.collectAsStateWithLifecycle()
    val videoThumbMap by vm.videoThumbMap.collectAsStateWithLifecycle()
    val isLoadingAssets by vm.isLoadingAssets.collectAsStateWithLifecycle()
    val isNodeConnected by vm.isNodeConnected.collectAsStateWithLifecycle()
    val nodeUrl by vm.nodeUrl.collectAsStateWithLifecycle()
    val nodePort by vm.nodePort.collectAsStateWithLifecycle()
    val assetDir by vm.assetDir.collectAsStateWithLifecycle()
    val assetFilterKind by vm.assetFilterKind.collectAsStateWithLifecycle()
    val assetTotalCount by vm.assetTotalCount.collectAsStateWithLifecycle()
    val assetAllCount by vm.assetAllCount.collectAsStateWithLifecycle()
    val hasMoreAssets by vm.hasMoreAssets.collectAsStateWithLifecycle()
    val isLoadingMoreAssets by vm.isLoadingMoreAssets.collectAsStateWithLifecycle()
    val downloadProgress by vm.downloadProgress.collectAsStateWithLifecycle()
    val downloadingFilename by vm.downloadingFilename.collectAsStateWithLifecycle()
    val isDownloadPaused by vm.isDownloadPaused.collectAsStateWithLifecycle()
    val inputPickerAssets by vm.inputPickerAssets.collectAsStateWithLifecycle()
    val isLoadingInputPicker by vm.isLoadingInputPicker.collectAsStateWithLifecycle()
    val inputPickerHasMore by vm.inputPickerHasMore.collectAsStateWithLifecycle()
    val cacheConfig by vm.cacheConfig.collectAsStateWithLifecycle()
    val cacheStats by vm.cacheStats.collectAsStateWithLifecycle()
    val toastMessage by vm.toastMessage.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> vm.setAppForeground(true)
                Lifecycle.Event.ON_STOP -> vm.setAppForeground(false)
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(toastMessage) {
        if (toastMessage != null) {
            kotlinx.coroutines.delay(1600)
            vm.clearToast()
        }
    }

    BackHandler(enabled = activeWorkflow != null) {
        vm.closeWorkflow()
    }

    CompositionLocalProvider(LocalAppLanguage provides appLanguage) {
    val uploadingBlockedMsg = tr("图片正在上传中，请稍候...", "Uploading media, please wait...")
    Scaffold(
        containerColor = BackgroundDark
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(BackgroundDark)
        ) {
            if (activeWorkflow != null) {
                // 独立全屏工作流参数配置页
                WorkflowConfigScreen(
                    workflow = activeWorkflow!!,
                    fields = fields,
                    presets = presets,
                    skills = skills,
                    nsfwMode = nsfwMode,
                    isWorkflowNsfw = isCurrentWorkflowNsfw,
                    boundSkillId = workflowSkillMap[activeWorkflow!!.filename],
                    optimizingFieldId = optimizingFieldId,
                    undoPromptMap = undoPromptMap,
                    isLoading = isLoadingConfig,
                    isSubmitting = isSubmitting,
                    uploadingFieldId = uploadingFieldId,
                    uploadProgress = uploadProgress,
                    isNodeConnected = isNodeConnected,
                    inputPickerAssets = inputPickerAssets,
                    isLoadingInputPicker = isLoadingInputPicker,
                    inputPickerHasMore = inputPickerHasMore,
                    onBack = { vm.closeWorkflow() },
                    onSaveDraft = { vm.saveCurrentWorkflowDraft() },
                    onReset = { vm.resetWorkflowFields() },
                    onCleanMemory = { vm.cleanMemoryAndVram() },
                    onUpdateField = { id, value -> vm.updateFieldValue(id, value) },
                    onToggleWorkflowNsfw = { vm.setCurrentWorkflowNsfw(it) },
                    onAppendPreset = { id, text -> vm.appendPresetToField(id, text) },
                    onSelectWorkflowSkill = { skillId -> vm.bindWorkflowSkill(activeWorkflow!!.filename, skillId) },
                    onOptimizePrompt = { fieldId, skill, extra -> vm.optimizePromptWithAi(fieldId, skill, extra) },
                    onUndoOptimize = { fieldId -> vm.undoPromptOptimize(fieldId) },
                    onUploadMedia = { id, uri -> vm.uploadMediaForField(id, uri) },
                    onLoadInputPicker = { kind, dir -> vm.loadPickerAssets(kind, dir) },
                    onLoadMoreInputPicker = { vm.loadMoreInputPickerAssets() },
                    onSelectServerAsset = { fieldId, asset -> vm.importServerAssetForField(fieldId, asset) },
                    getInputPreviewUrl = { filename -> vm.getInputPreviewUrl(filename) },
                    loraSearchHistory = loraSearchHistory,
                    onAddLoraSearchHistory = { vm.addLoraSearchHistory(it) },
                    onRemoveLoraSearchHistory = { vm.removeLoraSearchHistory(it) },
                    onUploadingBlocked = { vm.showToastMessage(uploadingBlockedMsg) },
                    onSubmit = {
                        vm.submitCurrentWorkflow {
                            vm.closeWorkflow()
                            currentTab = StudioTab.TASKS
                        }
                    }
                )
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    // 顶部连接状态胶囊
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val nodeBlue = AccentCyan
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isNodeConnected) nodeBlue.copy(alpha = 0.14f) else SurfaceDark,
                            border = BorderStroke(1.dp, if (isNodeConnected) nodeBlue.copy(alpha = 0.4f) else BorderSubtle),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { vm.checkNodeStatus() }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(if (isNodeConnected) nodeBlue else TextHint)
                                )
                                Text(
                                    text = if (isNodeConnected) tr("Node 已连", "Node Online") else tr("Node 未连", "Node Offline"),
                                    fontSize = 11.sp,
                                    color = if (isNodeConnected) nodeBlue else TextSecondary,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isConnected) SemanticGreenBg else SurfaceDark,
                            border = BorderStroke(1.dp, if (isConnected) SemanticGreen.copy(alpha = 0.35f) else BorderSubtle),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { currentTab = StudioTab.SETTINGS }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(if (isConnected) SemanticGreen else TextHint)
                                )
                                Text(
                                    text = if (isConnected) tr("ComfyUI 已连接", "ComfyUI Online") else tr("未连接 · 点击设置", "Disconnected · Settings"),
                                    fontSize = 11.sp,
                                    color = if (isConnected) SemanticGreen else TextSecondary,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    // 主页面内容
                    Box(modifier = Modifier.weight(1f)) {
                        when (currentTab) {
                            StudioTab.STUDIO -> StudioHubScreen(
                                workflows = workflows,
                                draftWorkflowPaths = draftWorkflowPaths,
                                selectedCategory = selectedCategory,
                                isLoading = isLoadingWorkflows,
                                isConnected = isConnected,
                                onSelectCategory = { vm.selectCategory(it) },
                                onRefresh = { vm.refreshWorkflows() },
                                onOpenWorkflow = { vm.openWorkflow(it) },
                                onGoSettings = { currentTab = StudioTab.SETTINGS }
                            )
                            StudioTab.TASKS -> StudioTaskScreen(
                                runningTask = runningTask,
                                queuedTasks = queuedTasks,
                                completedTasks = completedTasks,
                                fullDurationFormat = fullDurationFormat,
                                onInterrupt = { vm.interruptCurrentTask() },
                                onCancelQueued = { vm.cancelQueuedTask(it) },
                                onClearCompleted = { vm.clearCompletedTasks() },
                                onRefreshQueue = { vm.refreshQueue() },
                                onPreviewAsset = { asset ->
                                    selectedAsset = asset
                                    currentTab = StudioTab.ASSETS
                                },
                                onRegenerate = { task ->
                                    vm.regenerateFromTask(task) {
                                        currentTab = StudioTab.STUDIO
                                    }
                                }
                            )
                            StudioTab.ASSETS -> StudioAssetScreen(
                                assets = assets,
                                assetMetaMap = assetMetaMap,
                                videoThumbMap = videoThumbMap,
                                isLoading = isLoadingAssets,
                                assetDir = assetDir,
                                filterKind = assetFilterKind,
                                totalCount = assetTotalCount,
                                allCount = assetAllCount,
                                hasMore = hasMoreAssets,
                                isLoadingMore = isLoadingMoreAssets,
                                downloadProgress = downloadProgress,
                                downloadingFilename = downloadingFilename,
                                isDownloadPaused = isDownloadPaused,
                                selectedAsset = selectedAsset,
                                nsfwMode = nsfwMode,
                                hiddenAssetKeys = hiddenAssetKeys,
                                nsfwAssetKeys = nsfwAssetKeys,
                                onToggleAssetHidden = { vm.toggleAssetHidden(it) },
                                onToggleAssetNsfw = { vm.toggleAssetNsfw(it) },
                                onSelectAsset = { selectedAsset = it },
                                onSelectDir = { vm.setAssetDir(it) },
                                onSelectFilter = { vm.setAssetFilter(it) },
                                onRefresh = { vm.refreshAssets() },
                                onLoadMore = { vm.loadMoreAssets() },
                                onSaveToGallery = { vm.saveAssetToGallery(it) },
                                onTogglePauseDownload = { vm.togglePauseDownload() },
                                onCancelDownload = { vm.cancelDownload() },
                                onResolveAssetMeta = { vm.resolveAssetMeta(it) },
                                onReportImageSize = { key, w, h -> vm.reportImageSize(key, w, h) },
                                onLoadAssetDetailMeta = { asset -> vm.fetchAssetDetailMeta(asset) },
                                onDeleteAssets = { vm.deleteAssets(it) },
                                onRelayToCategory = { asset, cat ->
                                    vm.relayAssetToCategory(asset, cat) {
                                        currentTab = StudioTab.STUDIO
                                    }
                                }
                            )
                            StudioTab.TOOLS -> StudioToolsScreen(
                                pickerAssets = inputPickerAssets,
                                isLoadingPicker = isLoadingInputPicker,
                                pickerHasMore = inputPickerHasMore,
                                nsfwMode = nsfwMode,
                                nsfwAssetKeys = nsfwAssetKeys,
                                hiddenAssetKeys = hiddenAssetKeys,
                                onLoadPickerAssets = { kind, dir -> vm.loadPickerAssets(kind, dir) },
                                onLoadMorePickerAssets = { vm.loadMoreInputPickerAssets() }
                            )
                            StudioTab.SETTINGS -> StudioSettingsScreen(
                                serverUrl = serverUrl,
                                workflowDir = workflowDir,
                                nodeUrl = nodeUrl,
                                nodePort = nodePort,
                                urlHistory = urlHistory,
                                nodeUrlHistory = nodeUrlHistory,
                                workflowDirHistory = workflowDirHistory,
                                autoCleanup = autoCleanup,
                                nsfwMode = nsfwMode,
                                fullDurationFormat = fullDurationFormat,
                                appLanguage = appLanguage,
                                accessToken = accessToken,
                                isConnected = isConnected,
                                isNodeConnected = isNodeConnected,
                                workflows = workflows,
                                presets = presets,
                                aiConfig = aiConfig,
                                aiConfigs = aiConfigs,
                                activeAiConfigId = activeAiConfigId,
                                skills = skills,
                                cacheConfig = cacheConfig,
                                cacheStats = cacheStats,
                                onSaveComfyConfig = { url, dir -> vm.saveComfyConfig(url, dir) },
                                onTestComfyConnection = { url, dir -> vm.testComfyConnection(url, dir) },
                                onSaveNodeConfig = { nUrl, port, dir -> vm.saveNodeConfigOnly(nUrl, port, dir) },
                                onTestNodeConnection = { nUrl, port, dir -> vm.testNodeConnection(nUrl, port, dir) },
                                onDeleteUrlHistory = { vm.deleteUrlHistory(it) },
                                onDeleteNodeUrlHistory = { vm.deleteNodeUrlHistory(it) },
                                onDeleteDirHistory = { vm.deleteWorkflowDirHistory(it) },
                                onToggleAutoCleanup = { vm.setAutoCleanup(it) },
                                onToggleNsfwMode = { vm.setNsfwMode(it) },
                                onToggleFullDurationFormat = { vm.setFullDurationFormat(it) },
                                onChangeLanguage = { vm.setAppLanguage(it) },
                                onSaveAccessToken = { vm.saveAccessToken(it) },
                                onRefreshSchema = { vm.syncAllFromServer(forceRefreshSchema = true) },
                                onAddPreset = { name, content, wfPaths, isNsfw -> vm.addPromptPreset(name, content, wfPaths, isNsfw) },
                                onUpdatePreset = { id, name, content, wfPaths, isNsfw -> vm.updatePromptPreset(id, name, content, wfPaths, isNsfw) },
                                onDeletePreset = { vm.deletePromptPreset(it) },
                                onSaveAiConfig = { vm.saveAiConfig(it) },
                                onSetActiveAiConfig = { vm.setActiveAiConfig(it) },
                                onDeleteAiConfig = { vm.deleteAiConfig(it) },
                                onTestAiConnection = { vm.testAiConnection(it) },
                                onSaveSkill = { vm.addOrUpdateSkill(it) },
                                onDeleteSkill = { vm.deleteSkill(it) },
                                onRefreshCacheStats = { vm.refreshCacheStats() },
                                onSaveCacheConfig = { vm.updateCacheConfig(it) },
                                onClearImageCache = { vm.clearImageCache() },
                                onClearVideoCache = { vm.clearVideoCache() },
                                onClearAllCaches = { vm.clearAllCaches() },
                                onClearUploadHashCache = { vm.clearUploadHashCache() },
                                onShowToast = { vm.showToastMessage(it) }
                            )
                        }
                    }
                }

                // 底部 4 Tab 导航栏
                val activeTaskCount = (if (runningTask != null) 1 else 0) + queuedTasks.size
                StudioBottomBar(
                    currentTab = currentTab,
                    activeTaskCount = activeTaskCount,
                    onSelectTab = { currentTab = it },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }

            // 顶部轻量提示条（不遮挡底部 TabBar）
            AnimatedVisibility(
                visible = toastMessage != null,
                enter = fadeIn() + slideInVertically { -it },
                exit = fadeOut() + slideOutVertically { -it },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 10.dp, start = 20.dp, end = 20.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = SurfaceElevated.copy(alpha = 0.96f),
                    border = BorderStroke(1.dp, BorderActive),
                    shadowElevation = 8.dp
                ) {
                    Text(
                        text = toastMessage.orEmpty(),
                        color = TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun StudioBottomBar(
    currentTab: StudioTab,
    activeTaskCount: Int,
    onSelectTab: (StudioTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color(0xFF0E0E11),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(thickness = 0.5.dp, color = BorderSubtle)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(62.dp)
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudioTab.entries.forEach { tab ->
                    val selected = currentTab == tab
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onSelectTab(tab) }
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Box(
                                modifier = Modifier
                                    .width(48.dp)
                                    .height(28.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (selected) PrimaryPurpleBg else Color.Transparent),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label(),
                                    tint = if (selected) TextPrimary else TextHint,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            if (tab == StudioTab.TASKS && activeTaskCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .offset(x = 3.dp, y = (-3).dp)
                                        .defaultMinSize(minWidth = 17.dp, minHeight = 17.dp)
                                        .clip(CircleShape)
                                        .background(PrimaryPurple)
                                        .padding(horizontal = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = activeTaskCount.toString(),
                                        color = BackgroundDark,
                                        fontSize = 10.sp,
                                        lineHeight = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = tab.label(),
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) TextPrimary else TextHint
                        )
                    }
                }
            }
        }
    }
}

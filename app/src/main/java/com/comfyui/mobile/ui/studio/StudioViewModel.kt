package com.comfyui.mobile.ui.studio

import android.app.Application
import android.content.ContentValues
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.comfyui.mobile.ComfyUIMobileApp
import com.comfyui.mobile.data.api.AiPromptService
import com.comfyui.mobile.data.api.ImageUploadService
import com.comfyui.mobile.data.local.MobileWorkflowParser
import com.comfyui.mobile.data.local.PreferencesManager
import com.comfyui.mobile.data.models.AiConfig
import com.comfyui.mobile.data.models.AssetKind
import com.comfyui.mobile.data.models.CacheConfig
import com.comfyui.mobile.data.models.ConnectionConfig
import com.comfyui.mobile.data.models.HistoryAssetItem
import com.comfyui.mobile.data.models.LoraEntry
import com.comfyui.mobile.data.models.MobileFieldType
import com.comfyui.mobile.data.models.MobileNodeField
import com.comfyui.mobile.data.models.MobileWorkflowItem
import com.comfyui.mobile.data.models.PromptPreset
import com.comfyui.mobile.data.models.PromptSkill
import com.comfyui.mobile.data.models.WorkflowCategory
import kotlinx.coroutines.Dispatchers
import com.comfyui.mobile.ui.i18n.AppI18n
import com.comfyui.mobile.ui.i18n.AppI18n.tr
import com.comfyui.mobile.ui.i18n.AppLanguage
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.Date
import java.util.Locale
import java.util.UUID

data class RunningTaskUi(
    val promptId: String,
    val workflowName: String,
    val currentNode: String = tr("准备中...", "Preparing..."),
    val step: Int = 0,
    val maxStep: Int = 0
) {
    val progress: Float get() = if (maxStep > 0) (step.toFloat() / maxStep).coerceIn(0f, 1f) else 0f
}

data class QueuedTaskUi(
    val promptId: String,
    val workflowName: String
)

@Serializable
data class PendingPromptMeta(
    val promptId: String,
    val workflowName: String,
    val workflowRelativePath: String,
    val fieldParams: Map<String, JsonElement> = emptyMap(),
    val isNsfw: Boolean = false,
    val nsfwPrefixes: List<String> = emptyList(),
    val submittedAt: Long = System.currentTimeMillis()
)

@Serializable
data class TaskHistoryRecord(
    val promptId: String,
    val workflowName: String,
    val statusLabel: String = tr("完成", "Done"),
    val isSuccess: Boolean = true,
    val logs: List<String> = emptyList(),
    val finishedAt: Long = System.currentTimeMillis(),
    val durationSec: Int? = null,
    val outputFilename: String? = null,
    val outputSubfolder: String = "",
    val outputType: String = "output",
    val outputIsVideo: Boolean = false,
    val workflowRelativePath: String? = null,
    val fieldParams: Map<String, JsonElement> = emptyMap()
)

data class CompletedTaskUi(
    val promptId: String,
    val workflowName: String,
    val outputs: List<HistoryAssetItem>,
    val statusLabel: String = tr("完成", "Done"),
    val isSuccess: Boolean = true,
    val logs: List<String> = emptyList(),
    val durationSec: Int? = null,
    val finishedAt: Long = System.currentTimeMillis(),
    val workflowRelativePath: String? = null,
    val fieldParams: Map<String, JsonElement> = emptyMap()
)

data class CacheStatsUi(
    val imageBytes: Long = 0L,
    val videoBytes: Long = 0L,
    val tempBytes: Long = 0L,
    val isScanning: Boolean = false
) {
    val totalBytes: Long get() = imageBytes + videoBytes + tempBytes
}

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val TAG = "StudioViewModel"
    }

    val api = (application as ComfyUIMobileApp).api
    private val prefs = PreferencesManager(application)
    private val uploadService = ImageUploadService(application)

    val isConnected: StateFlow<Boolean> = api.isConnected

    val nodeUrl: StateFlow<String> = prefs.nodeUrl
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    val nodePort: StateFlow<Int> = prefs.nodePort
        .stateIn(viewModelScope, SharingStarted.Eagerly, 18189)

    val workflowDir: StateFlow<String> = prefs.workflowDir
        .stateIn(viewModelScope, SharingStarted.Eagerly, "apiWorkFlows")

    val promptPresets: StateFlow<List<PromptPreset>> = prefs.promptPresets
        .stateIn(viewModelScope, SharingStarted.Eagerly, PreferencesManager.DEFAULT_PRESETS)

    val urlHistory: StateFlow<List<String>> = prefs.urlHistory
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val loraSearchHistory: StateFlow<List<String>> = prefs.loraSearchHistory
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val nodeUrlHistory: StateFlow<List<String>> = prefs.nodeUrlHistory
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val workflowDirHistory: StateFlow<List<String>> = prefs.workflowDirHistory
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val autoCleanup: StateFlow<Boolean> = prefs.autoCleanup
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val nsfwMode: StateFlow<Boolean> = prefs.nsfwMode
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val fullDurationFormat: StateFlow<Boolean> = prefs.fullDurationFormat
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val appLanguage: StateFlow<AppLanguage> = prefs.appLanguage
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppLanguage.ZH)

    val accessToken: StateFlow<String> = prefs.accessToken
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    val hiddenAssetKeys: StateFlow<Set<String>> = prefs.hiddenAssetKeys
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val nsfwAssetKeys: StateFlow<Set<String>> = prefs.nsfwAssetKeys
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    private val _isCurrentWorkflowNsfw = MutableStateFlow(false)
    val isCurrentWorkflowNsfw: StateFlow<Boolean> = _isCurrentWorkflowNsfw.asStateFlow()

    val aiConfig: StateFlow<AiConfig> = prefs.aiConfig
        .stateIn(viewModelScope, SharingStarted.Eagerly, AiConfig())

    val aiConfigs: StateFlow<List<AiConfig>> = prefs.aiConfigs
        .stateIn(viewModelScope, SharingStarted.Eagerly, listOf(AiConfig()))

    val activeAiConfigId: StateFlow<String> = prefs.activeAiConfigId
        .stateIn(viewModelScope, SharingStarted.Eagerly, "default")

    val cacheConfig: StateFlow<CacheConfig> = prefs.cacheConfig
        .stateIn(viewModelScope, SharingStarted.Eagerly, CacheConfig())

    private val _cacheStats = MutableStateFlow(CacheStatsUi())
    val cacheStats: StateFlow<CacheStatsUi> = _cacheStats.asStateFlow()

    val promptSkills: StateFlow<List<PromptSkill>> = prefs.promptSkills
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val workflowSkillMap: StateFlow<Map<String, String>> = prefs.workflowSkillMap
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private val _optimizingFieldId = MutableStateFlow<String?>(null)
    val optimizingFieldId: StateFlow<String?> = _optimizingFieldId.asStateFlow()

    private val _undoPromptMap = MutableStateFlow<Map<String, String>>(emptyMap())
    val undoPromptMap: StateFlow<Map<String, String>> = _undoPromptMap.asStateFlow()

    private val _serverUrl = MutableStateFlow("")
    val serverUrl: StateFlow<String> = _serverUrl.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    // 创作大厅状态
    private val _workflows = MutableStateFlow<List<MobileWorkflowItem>>(emptyList())
    val workflows: StateFlow<List<MobileWorkflowItem>> = _workflows.asStateFlow()

    private val _draftWorkflowPaths = MutableStateFlow<Set<String>>(emptySet())
    val draftWorkflowPaths: StateFlow<Set<String>> = _draftWorkflowPaths.asStateFlow()

    private val _selectedCategory = MutableStateFlow<WorkflowCategory?>(null) // null = 全部
    val selectedCategory: StateFlow<WorkflowCategory?> = _selectedCategory.asStateFlow()

    private val _isLoadingWorkflows = MutableStateFlow(false)
    val isLoadingWorkflows: StateFlow<Boolean> = _isLoadingWorkflows.asStateFlow()

    // 独立工作流配置页状态
    private val _activeWorkflow = MutableStateFlow<MobileWorkflowItem?>(null)
    val activeWorkflow: StateFlow<MobileWorkflowItem?> = _activeWorkflow.asStateFlow()

    private var activeWorkflowRawJson: JsonObject? = null
    private var cachedObjectInfo: JsonObject? = null

    private val _fields = MutableStateFlow<List<MobileNodeField>>(emptyList())
    val fields: StateFlow<List<MobileNodeField>> = _fields.asStateFlow()

    private val _isLoadingConfig = MutableStateFlow(false)
    val isLoadingConfig: StateFlow<Boolean> = _isLoadingConfig.asStateFlow()

    private val _uploadingFieldId = MutableStateFlow<String?>(null)
    val uploadingFieldId: StateFlow<String?> = _uploadingFieldId.asStateFlow()

    private val _uploadProgress = MutableStateFlow<Float?>(null)
    val uploadProgress: StateFlow<Float?> = _uploadProgress.asStateFlow()

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    // 任务状态
    private val _runningTask = MutableStateFlow<RunningTaskUi?>(null)
    val runningTask: StateFlow<RunningTaskUi?> = _runningTask.asStateFlow()

    private val _queuedTasks = MutableStateFlow<List<QueuedTaskUi>>(emptyList())
    val queuedTasks: StateFlow<List<QueuedTaskUi>> = _queuedTasks.asStateFlow()

    private val _completedTasks = MutableStateFlow<List<CompletedTaskUi>>(emptyList())
    val completedTasks: StateFlow<List<CompletedTaskUi>> = _completedTasks.asStateFlow()

    // 资产库状态（Node 伴生服务服务端分页）
    private val _assets = MutableStateFlow<List<HistoryAssetItem>>(emptyList())
    val assets: StateFlow<List<HistoryAssetItem>> = _assets.asStateFlow()

    private val _isLoadingAssets = MutableStateFlow(false)
    val isLoadingAssets: StateFlow<Boolean> = _isLoadingAssets.asStateFlow()

    private val _isLoadingMoreAssets = MutableStateFlow(false)
    val isLoadingMoreAssets: StateFlow<Boolean> = _isLoadingMoreAssets.asStateFlow()

    private val _assetFilterKind = MutableStateFlow("all")
    val assetFilterKind: StateFlow<String> = _assetFilterKind.asStateFlow()

    private val _assetDir = MutableStateFlow("output")
    val assetDir: StateFlow<String> = _assetDir.asStateFlow()

    private val _downloadProgress = MutableStateFlow<Float?>(null)
    val downloadProgress: StateFlow<Float?> = _downloadProgress.asStateFlow()

    private val _downloadingFilename = MutableStateFlow<String?>(null)
    val downloadingFilename: StateFlow<String?> = _downloadingFilename.asStateFlow()

    private val _isDownloadPaused = MutableStateFlow(false)
    val isDownloadPaused: StateFlow<Boolean> = _isDownloadPaused.asStateFlow()

    @Volatile
    private var downloadCancelled = false
    private var downloadJob: Job? = null

    // 工作流媒体选择：服务端 input 目录弹窗列表
    private val _inputPickerAssets = MutableStateFlow<List<HistoryAssetItem>>(emptyList())
    val inputPickerAssets: StateFlow<List<HistoryAssetItem>> = _inputPickerAssets.asStateFlow()

    private val _isLoadingInputPicker = MutableStateFlow(false)
    val isLoadingInputPicker: StateFlow<Boolean> = _isLoadingInputPicker.asStateFlow()

    private val _inputPickerHasMore = MutableStateFlow(false)
    val inputPickerHasMore: StateFlow<Boolean> = _inputPickerHasMore.asStateFlow()

    private var inputPickerPage = 1
    private var inputPickerKind = "image"
    private var inputPickerDir = "input"

    private val _assetTotalCount = MutableStateFlow(0)
    val assetTotalCount: StateFlow<Int> = _assetTotalCount.asStateFlow()

    private val _assetAllCount = MutableStateFlow(0)
    val assetAllCount: StateFlow<Int> = _assetAllCount.asStateFlow()

    private val _hasMoreAssets = MutableStateFlow(false)
    val hasMoreAssets: StateFlow<Boolean> = _hasMoreAssets.asStateFlow()

    private val _isNodeConnected = MutableStateFlow(false)
    val isNodeConnected: StateFlow<Boolean> = _isNodeConnected.asStateFlow()

    private var currentAssetPage = 1
    private val assetPageSize = 10

    private val _assetMetaMap = MutableStateFlow<Map<String, String>>(emptyMap())
    val assetMetaMap: StateFlow<Map<String, String>> = _assetMetaMap.asStateFlow()
    private val _videoThumbMap = MutableStateFlow<Map<String, String>>(emptyMap())
    val videoThumbMap: StateFlow<Map<String, String>> = _videoThumbMap.asStateFlow()
    private val resolvingMetaKeys = mutableSetOf<String>()

    private val promptNameMap = mutableMapOf<String, String>()
    private val promptWorkflowPathMap = mutableMapOf<String, String>()
    private val promptFieldParamsMap = mutableMapOf<String, Map<String, JsonElement>>()
    private val promptNsfwMap = mutableMapOf<String, Boolean>()
    private val nsfwFilenamePrefixes = mutableSetOf<String>()
    private val sessionCancelledNsfwKeys = mutableSetOf<String>()
    private val uploadedVideoDurationsSec = mutableMapOf<String, Double>()
    private var lastNsfwSubmitTimeMs: Long = 0L
    private var workflowDraftsLoaded = false
    private val workflowDraftsMap = mutableMapOf<String, Map<String, JsonElement>>()
    private val taskLogsMap = mutableMapOf<String, MutableList<String>>()
    private val taskStartTimeMap = mutableMapOf<String, Long>()
    private val inMemoryDeletedAssetKeys = mutableSetOf<String>()
    private val inMemoryClearedTaskIds = mutableSetOf<String>()
    private val pendingPromptMetaMap = mutableMapOf<String, PendingPromptMeta>()
    private val historyJsonCodec = Json { ignoreUnknownKeys = true }
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    init {
        viewModelScope.launch {
            prefs.appLanguage.collect { AppI18n.setLanguage(it) }
        }
        viewModelScope.launch {
            prefs.hideAllNsfwAssets()
            restorePendingPromptMeta()
            ensureWorkflowDraftsLoaded()
            api.setAccessToken(prefs.accessToken.first())
            val saved = prefs.currentConnection.first()
            if (saved != null && saved.isValid) {
                _serverUrl.value = saved.baseUrl
                api.setBaseUrl(saved.baseUrl)
                restoreTaskHistory()
                api.connectWebSocket()
                syncAllFromServer()
            } else if (api.isConfigured()) {
                _serverUrl.value = api.getBaseUrl()
                restoreTaskHistory()
                api.connectWebSocket()
                syncAllFromServer()
            } else {
                restoreTaskHistory()
            }
        }
        observeWebSocket()
        observeNodeHealth()
    }

    @Volatile
    private var isAppForeground: Boolean = true

    fun setAppForeground(foreground: Boolean) {
        val wasBg = !isAppForeground
        isAppForeground = foreground
        if (foreground && wasBg && api.isConfigured()) {
            api.connectWebSocket()
            refreshQueue()
            viewModelScope.launch {
                _isNodeConnected.value = api.checkNodeHealth()
            }
        }
    }

    private fun observeNodeHealth() {
        viewModelScope.launch {
            while (true) {
                if (isAppForeground) {
                    if (api.isConfigured()) {
                        _isNodeConnected.value = api.checkNodeHealth()
                    } else {
                        _isNodeConnected.value = false
                    }
                }
                delay(30_000)
            }
        }
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun addLoraSearchHistory(keyword: String) {
        viewModelScope.launch { prefs.addLoraSearchHistory(keyword) }
    }

    fun removeLoraSearchHistory(keyword: String) {
        viewModelScope.launch { prefs.removeLoraSearchHistory(keyword) }
    }

    fun showToastMessage(msg: String) {
        _toastMessage.value = msg
    }

    private fun showToast(msg: String) {
        _toastMessage.value = msg
    }

    fun getInputPreviewUrl(filename: String): String {
        if (filename.isBlank() || !api.isConfigured()) return ""
        val subfolder = filename.substringBeforeLast('/', "")
        val name = filename.substringAfterLast('/')
        return api.getOutputUrl(name, subfolder = subfolder, type = "input", preview = "webp;75")
    }

    // ========== 连接与设置 ==========

    fun saveComfyConfig(rawUrl: String, dir: String) {
        viewModelScope.launch {
            val cleanedUrl = normalizeUrl(rawUrl)
            val cleanedDir = dir.trim().trim('/')
            _serverUrl.value = cleanedUrl
            prefs.saveWorkflowDir(cleanedDir)
            if (cleanedUrl.isNotBlank()) prefs.addUrlHistory(cleanedUrl)
            if (cleanedDir.isNotBlank()) prefs.addWorkflowDirHistory(cleanedDir)

            val uri = runCatching { Uri.parse(cleanedUrl) }.getOrNull()
            val host = uri?.host ?: ""
            val port = if ((uri?.port ?: -1) > 0) uri!!.port else 0
            val useSsl = uri?.scheme.equals("https", ignoreCase = true)
            if (host.isNotBlank()) {
                prefs.saveCurrentConnection(
                    ConnectionConfig(
                        id = "default",
                        name = host,
                        host = host,
                        port = port,
                        useSSL = useSsl,
                        lastUsed = System.currentTimeMillis()
                    )
                )
            }
            api.setBaseUrl(cleanedUrl)
            showToast(tr("已保存 ComfyUI 配置", "ComfyUI config saved"))
        }
    }

    fun testComfyConnection(rawUrl: String, dir: String) {
        viewModelScope.launch {
            val cleanedUrl = normalizeUrl(rawUrl)
            val cleanedDir = dir.trim().trim('/')
            _serverUrl.value = cleanedUrl
            if (cleanedDir.isNotBlank()) prefs.saveWorkflowDir(cleanedDir)
            api.setBaseUrl(cleanedUrl)
            val res = api.testConnection()
            res.fold(
                onSuccess = { latency ->
                    showToast(tr("ComfyUI 连接成功 (${latency}ms)", "ComfyUI connected (${latency}ms)"))
                    api.connectWebSocket()
                    syncAllFromServer(forceRefreshSchema = true)
                },
                onFailure = { e ->
                    showToast(tr("ComfyUI 连接失败: ${e.message}", "ComfyUI connection failed: ${e.message}"))
                }
            )
        }
    }

    fun saveAndTestConnection(rawUrl: String, dir: String) {
        viewModelScope.launch {
            val cleanedUrl = normalizeUrl(rawUrl)
            val cleanedDir = dir.trim().trim('/')
            _serverUrl.value = cleanedUrl
            prefs.saveWorkflowDir(cleanedDir)
            if (cleanedUrl.isNotBlank()) prefs.addUrlHistory(cleanedUrl)
            if (cleanedDir.isNotBlank()) prefs.addWorkflowDirHistory(cleanedDir)

            val uri = runCatching { Uri.parse(cleanedUrl) }.getOrNull()
            val host = uri?.host ?: ""
            val port = if ((uri?.port ?: -1) > 0) uri!!.port else 0
            val useSsl = uri?.scheme.equals("https", ignoreCase = true)
            if (host.isNotBlank()) {
                prefs.saveCurrentConnection(
                    ConnectionConfig(
                        id = "default",
                        name = host,
                        host = host,
                        port = port,
                        useSSL = useSsl,
                        lastUsed = System.currentTimeMillis()
                    )
                )
            }

            api.setBaseUrl(cleanedUrl)
            val res = api.testConnection()
            res.fold(
                onSuccess = { latency ->
                    showToast(tr("连接成功 (${latency}ms)", "Connected (${latency}ms)"))
                    api.connectWebSocket()
                    syncAllFromServer(forceRefreshSchema = true)
                },
                onFailure = { e ->
                    showToast(tr("连接失败: ${e.message}", "Connection failed: ${e.message}"))
                }
            )
        }
    }

    fun refreshCacheStats() {
        viewModelScope.launch {
            _cacheStats.value = _cacheStats.value.copy(isScanning = true)
            val stats = withContext(Dispatchers.IO) {
                val cacheRoot = getApplication<Application>().cacheDir
                val imgSize = dirSizeBytes(File(cacheRoot, "image_cache"))
                val vidSize = dirSizeBytes(File(cacheRoot, "video_stream_cache")) +
                    (cacheRoot.listFiles { _, name -> name.startsWith("vthumb_") }?.sumOf { it.length() } ?: 0L)
                val otherSize = (cacheRoot.listFiles()?.sumOf { f ->
                    if (f.name == "image_cache" || f.name == "video_stream_cache" || f.name.startsWith("vthumb_")) 0L
                    else if (f.isDirectory) dirSizeBytes(f) else f.length()
                } ?: 0L)
                CacheStatsUi(
                    imageBytes = imgSize,
                    videoBytes = vidSize,
                    tempBytes = otherSize,
                    isScanning = false
                )
            }
            _cacheStats.value = stats
        }
    }

    fun updateCacheConfig(config: CacheConfig) {
        viewModelScope.launch {
            prefs.saveCacheConfig(config)
            ComfyUIMobileApp.instance.applyCacheConfig(config)
            showToast(tr("缓存配置已保存并生效", "Cache settings saved"))
        }
    }

    @OptIn(androidx.media3.common.util.UnstableApi::class)
    fun clearImageCache() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                runCatching {
                    val loader = coil.Coil.imageLoader(getApplication())
                    loader.memoryCache?.clear()
                    loader.diskCache?.clear()
                }
                File(getApplication<Application>().cacheDir, "image_cache").deleteRecursively()
            }
            refreshCacheStats()
            showToast(tr("已清理图片缓存", "Image cache cleared"))
        }
    }

    @OptIn(androidx.media3.common.util.UnstableApi::class)
    fun clearVideoCache() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                com.comfyui.mobile.ui.components.VideoCacheProvider.clearCache(getApplication())
                val cacheRoot = getApplication<Application>().cacheDir
                cacheRoot.listFiles { _, name -> name.startsWith("vthumb_") }?.forEach { it.delete() }
            }
            _videoThumbMap.value = emptyMap()
            refreshCacheStats()
            showToast(tr("已清理视频与封面缓存", "Video cache cleared"))
        }
    }

    @OptIn(androidx.media3.common.util.UnstableApi::class)
    fun clearAllCaches() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                runCatching {
                    val loader = coil.Coil.imageLoader(getApplication())
                    loader.memoryCache?.clear()
                    loader.diskCache?.clear()
                }
                com.comfyui.mobile.ui.components.VideoCacheProvider.clearCache(getApplication())
                val cacheRoot = getApplication<Application>().cacheDir
                cacheRoot.listFiles()?.forEach { f ->
                    if (f.isDirectory) f.deleteRecursively() else f.delete()
                }
            }
            _videoThumbMap.value = emptyMap()
            refreshCacheStats()
            showToast(tr("已清理全部本地缓存", "All local caches cleared"))
        }
    }

    fun clearUploadHashCache() {
        viewModelScope.launch {
            prefs.clearUploadedFileHashes()
            showToast(tr("已重置上传去重指纹记录", "Upload hash cache cleared"))
        }
    }

    private fun dirSizeBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        return dir.listFiles()?.sumOf { if (it.isDirectory) dirSizeBytes(it) else it.length() } ?: 0L
    }

    private fun normalizeUrl(raw: String): String {
        val t = raw.trim().trimEnd('/')
        if (t.isBlank()) return ""
        val hasScheme = t.startsWith("http://", ignoreCase = true) || t.startsWith("https://", ignoreCase = true)
        val scheme = if (t.startsWith("https://", ignoreCase = true)) "https://" else "http://"
        val body = if (hasScheme) t.substringAfter("://") else t
        val normalizedBody = if (body.count { it == ':' } >= 2 && !body.startsWith("[")) {
            val slashIdx = body.indexOf('/')
            if (slashIdx >= 0) "[${body.substring(0, slashIdx)}]${body.substring(slashIdx)}" else "[$body]"
        } else body
        return "$scheme$normalizedBody"
    }

    private var syncAllJob: Job? = null

    fun syncAllFromServer(forceRefreshSchema: Boolean = false) {
        if (!api.isConfigured()) return
        if (syncAllJob?.isActive == true && !forceRefreshSchema) return
        if (forceRefreshSchema) syncAllJob?.cancel()
        syncAllJob = viewModelScope.launch {
            launch {
                val ok = api.checkNodeHealth()
                _isNodeConnected.value = ok
                if (ok) refreshCompletedTaskUrls()
            }
            refreshWorkflows()
            api.getObjectInfo(forceRefresh = forceRefreshSchema).onSuccess {
                cachedObjectInfo = it
            }
            refreshQueue()
            refreshAssets()
        }
    }

    private fun extractSchemeAndHost(rawNodeUrl: String): String {
        if (rawNodeUrl.isBlank()) return ""
        val normalized = normalizeUrl(rawNodeUrl)
        val uri = runCatching { Uri.parse(normalized) }.getOrNull()
        val scheme = uri?.scheme ?: "http"
        val host = uri?.host
        return if (!host.isNullOrBlank()) "$scheme://$host" else normalized
    }

    fun saveNodeConfigOnly(rawNodeUrl: String, port: Int, dir: String) {
        val safePort = port.coerceIn(1, 65535)
        val cleanedUrl = extractSchemeAndHost(rawNodeUrl)
        val cleanedDir = dir.trim().trim('/')
        api.setNodeConfig(cleanedUrl, safePort)
        viewModelScope.launch {
            prefs.setNodeUrl(cleanedUrl)
            prefs.setNodePort(safePort)
            if (cleanedUrl.isNotBlank()) prefs.addNodeUrlHistory("$cleanedUrl:$safePort")
            if (cleanedDir.isNotBlank()) {
                prefs.saveWorkflowDir(cleanedDir)
                prefs.addWorkflowDirHistory(cleanedDir)
            }
            showToast(tr("已保存 Node 服务配置 ($safePort)", "Node server config saved ($safePort)"))
        }
    }

    fun testNodeConnection(rawNodeUrl: String, port: Int, dir: String) {
        val safePort = port.coerceIn(1, 65535)
        val cleanedUrl = extractSchemeAndHost(rawNodeUrl)
        val cleanedDir = dir.trim().trim('/')
        api.setNodeConfig(cleanedUrl, safePort)
        viewModelScope.launch {
            if (cleanedDir.isNotBlank()) prefs.saveWorkflowDir(cleanedDir)
            val ok = api.checkNodeHealth()
            _isNodeConnected.value = ok
            showToast(if (ok) tr("Node 服务连接成功 ($safePort)", "Node server connected ($safePort)") else tr("Node 服务未连接 ($safePort)", "Node server offline ($safePort)"))
            if (ok) {
                refreshCompletedTaskUrls()
                refreshAssets()
            }
        }
    }

    fun saveNodeConfig(rawNodeUrl: String, port: Int) {
        val safePort = port.coerceIn(1, 65535)
        val cleanedUrl = extractSchemeAndHost(rawNodeUrl)
        api.setNodeConfig(cleanedUrl, safePort)
        viewModelScope.launch {
            prefs.setNodeUrl(cleanedUrl)
            prefs.setNodePort(safePort)
            if (cleanedUrl.isNotBlank()) prefs.addNodeUrlHistory("$cleanedUrl:$safePort")
            val ok = api.checkNodeHealth()
            _isNodeConnected.value = ok
            showToast(if (ok) tr("Node 服务已保存并连接 ($safePort)", "Node server saved & connected ($safePort)") else tr("Node 服务已保存 ($safePort)，但未连接", "Node server saved ($safePort), offline"))
            if (ok) {
                refreshCompletedTaskUrls()
                refreshAssets()
            }
        }
    }

    fun deleteNodeUrlHistory(url: String) {
        viewModelScope.launch { prefs.removeNodeUrlHistory(url) }
    }

    fun updateNodePort(port: Int) {
        saveNodeConfig(nodeUrl.value, port)
    }

    fun checkNodeStatus() {
        viewModelScope.launch {
            val nUrl = nodeUrl.value
            val port = nodePort.value
            api.setNodeConfig(nUrl, port)
            val ok = api.checkNodeHealth()
            _isNodeConnected.value = ok
            showToast(if (ok) tr("Node 资产服务已连接 ($port)", "Node asset server connected ($port)") else tr("Node 资产服务未连接 ($port)", "Node asset server offline ($port)"))
            if (ok) refreshAssets()
        }
    }

    fun deleteUrlHistory(url: String) {
        viewModelScope.launch { prefs.removeUrlHistory(url) }
    }

    fun deleteWorkflowDirHistory(dir: String) {
        viewModelScope.launch { prefs.removeWorkflowDirHistory(dir) }
    }

    fun setAutoCleanup(enabled: Boolean) {
        viewModelScope.launch { prefs.setAutoCleanup(enabled) }
    }

    fun setNsfwMode(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setNsfwMode(enabled)
            if (enabled) prefs.hideAllNsfwAssets()
        }
    }

    fun setFullDurationFormat(enabled: Boolean) {
        viewModelScope.launch { prefs.setFullDurationFormat(enabled) }
    }

    fun setAppLanguage(lang: AppLanguage) {
        AppI18n.setLanguage(lang)
        viewModelScope.launch { prefs.setAppLanguage(lang) }
    }

    fun saveAccessToken(token: String) {
        val trimmed = token.trim()
        api.setAccessToken(trimmed)
        viewModelScope.launch {
            prefs.setAccessToken(trimmed)
            val ok = api.checkNodeHealth()
            _isNodeConnected.value = ok
            showToast(if (trimmed.isBlank()) tr("已清除访问密钥", "Access token cleared") else tr("访问密钥已保存", "Access token saved"))
        }
    }

    fun setCurrentWorkflowNsfw(enabled: Boolean) {
        _isCurrentWorkflowNsfw.value = enabled
    }

    fun toggleAssetHidden(asset: HistoryAssetItem) {
        viewModelScope.launch { prefs.toggleHiddenAssetKey(asset.stableKey, asset.uniqueKey) }
    }

    fun toggleAssetNsfw(asset: HistoryAssetItem) {
        viewModelScope.launch {
            if (asset.matchesKeySet(nsfwAssetKeys.value)) {
                sessionCancelledNsfwKeys.add(asset.stableKey)
            } else {
                sessionCancelledNsfwKeys.remove(asset.stableKey)
            }
            prefs.toggleNsfwAssetKey(asset.stableKey, asset.uniqueKey)
        }
    }

    // ========== AI 润色与 Skill 管理 ==========

    fun saveAiConfig(config: AiConfig) {
        viewModelScope.launch {
            val current = aiConfigs.value
            val normalizedId = config.id.ifBlank { UUID.randomUUID().toString() }
            val target = config.copy(id = normalizedId)
            val exists = current.any { it.id == normalizedId }
            val updated = if (exists) {
                current.map { if (it.id == normalizedId) target else it }
            } else {
                current + target
            }
            prefs.saveAiConfigs(updated, activeId = if (current.isEmpty()) normalizedId else null)
            showToast(tr("已保存 AI 接口配置", "AI config saved"))
        }
    }

    fun setActiveAiConfig(id: String) {
        viewModelScope.launch {
            prefs.setActiveAiConfigId(id)
            showToast(tr("已切换默认 AI 模型", "Default AI profile switched"))
        }
    }

    fun deleteAiConfig(id: String) {
        viewModelScope.launch {
            val current = aiConfigs.value
            if (current.size <= 1) {
                showToast(tr("至少保留一个 AI 配置", "Keep at least one AI profile"))
                return@launch
            }
            val updated = current.filterNot { it.id == id }
            val nextActive = if (activeAiConfigId.value == id) updated.first().id else activeAiConfigId.value
            prefs.saveAiConfigs(updated, activeId = nextActive)
            showToast(tr("已删除 AI 配置", "AI profile deleted"))
        }
    }

    fun testAiConnection(config: AiConfig) {
        viewModelScope.launch {
            showToast(tr("正在测试 AI 连接...", "Testing AI connection..."))
            AiPromptService.testConnection(config).fold(
                onSuccess = { ms -> showToast(tr("AI 连接成功 (${ms}ms)", "AI connected (${ms}ms)")) },
                onFailure = { e -> showToast(tr("AI 连接失败: ${e.message}", "AI connection failed: ${e.message}")) }
            )
        }
    }

    fun addOrUpdateSkill(skill: PromptSkill) {
        if (skill.name.isBlank() || skill.content.isBlank()) return
        viewModelScope.launch {
            val current = promptSkills.value
            val exists = current.any { it.id == skill.id }
            val updated = if (exists) {
                current.map { if (it.id == skill.id) skill else it }
            } else {
                current + skill
            }
            prefs.savePromptSkills(updated)
            showToast(if (exists) tr("已更新 Skill", "Skill updated") else tr("已添加 Skill", "Skill added"))
        }
    }

    fun deleteSkill(id: String) {
        viewModelScope.launch {
            prefs.savePromptSkills(promptSkills.value.filterNot { it.id == id })
            showToast(tr("已删除 Skill", "Skill deleted"))
        }
    }

    fun bindWorkflowSkill(workflowFilename: String, skillId: String?) {
        viewModelScope.launch {
            prefs.setWorkflowSkill(workflowFilename, skillId)
        }
    }

    fun optimizePromptWithAi(fieldId: String, skill: PromptSkill?, extraContext: String = "") {
        val currentText = _fields.value.find { it.id == fieldId }?.value?.toString() ?: ""
        val combinedUserPrompt = buildString {
            if (extraContext.isNotBlank()) {
                append("【附带的工作流配置参数】\n")
                append(extraContext.trim())
                append("\n\n")
            }
            append("【用户提示词】\n")
            append(currentText)
        }
        viewModelScope.launch {
            _optimizingFieldId.value = fieldId
            AiPromptService.optimizePrompt(aiConfig.value, skill, combinedUserPrompt).fold(
                onSuccess = { optimized ->
                    _undoPromptMap.value = _undoPromptMap.value + (fieldId to currentText)
                    updateFieldValue(fieldId, optimized)
                    showToast(tr("AI 优化完成（可点击撤销还原）", "AI enhancement done (tap Undo to revert)"))
                },
                onFailure = { e ->
                    showToast(tr("AI 优化失败: ${e.message}", "AI enhancement failed: ${e.message}"))
                }
            )
            _optimizingFieldId.value = null
        }
    }

    fun undoPromptOptimize(fieldId: String) {
        val prev = _undoPromptMap.value[fieldId] ?: return
        updateFieldValue(fieldId, prev)
        _undoPromptMap.value = _undoPromptMap.value - fieldId
        showToast(tr("已恢复优化前内容", "Reverted to original prompt"))
    }

    // ========== 预留提示词管理 ==========

    fun addPromptPreset(name: String, content: String, workflowPaths: List<String> = emptyList(), isNsfw: Boolean = false) {
        if (name.isBlank() || content.isBlank()) return
        val cleanPaths = workflowPaths.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        viewModelScope.launch {
            val updated = promptPresets.value + PromptPreset(
                id = UUID.randomUUID().toString(),
                name = name.trim(),
                content = content.trim(),
                workflowPath = null,
                workflowPaths = cleanPaths,
                isNsfw = isNsfw
            )
            prefs.savePromptPresets(updated)
            showToast(tr("已添加预留提示词", "Preset added"))
        }
    }

    fun deletePromptPreset(id: String) {
        viewModelScope.launch {
            prefs.savePromptPresets(promptPresets.value.filterNot { it.id == id })
            showToast(tr("已删除预留提示词", "Preset deleted"))
        }
    }

    fun updatePromptPreset(id: String, name: String, content: String, workflowPaths: List<String> = emptyList(), isNsfw: Boolean = false) {
        if (name.isBlank() || content.isBlank()) return
        val cleanPaths = workflowPaths.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        viewModelScope.launch {
            val updated = promptPresets.value.map {
                if (it.id == id) it.copy(
                    name = name.trim(),
                    content = content.trim(),
                    workflowPath = null,
                    workflowPaths = cleanPaths,
                    isNsfw = isNsfw
                ) else it
            }
            prefs.savePromptPresets(updated)
            showToast(tr("已更新预留提示词", "Preset updated"))
        }
    }

    // ========== 工作流列表与动态表单 ==========

    fun selectCategory(category: WorkflowCategory?) {
        _selectedCategory.value = category
    }

    fun refreshWorkflows() {
        if (!api.isConfigured()) {
            showToast(tr("请先在设置中配置 ComfyUI 地址", "Please set ComfyUI server URL in Settings"))
            return
        }
        viewModelScope.launch {
            _isLoadingWorkflows.value = true
            val dir = prefs.workflowDir.first().ifBlank { "apiWorkFlows" }
            api.listUserDataFiles(dir).fold(
                onSuccess = { files ->
                    val parsed = MobileWorkflowParser.parseWorkflowList(files, dir)
                    _workflows.value = parsed
                },
                onFailure = { e ->
                    showToast(tr("拉取工作流失败: ${e.message}", "Failed to load workflows: ${e.message}"))
                }
            )
            _isLoadingWorkflows.value = false
        }
    }

    private var openWorkflowJob: Job? = null

    fun openWorkflow(
        item: MobileWorkflowItem,
        prefillImageName: String? = null,
        prefillParams: Map<String, JsonElement>? = null
    ) {
        openWorkflowJob?.cancel()
        _activeWorkflow.value = item
        activeWorkflowRawJson = null
        _fields.value = emptyList()
        _undoPromptMap.value = emptyMap()
        _optimizingFieldId.value = null
        _isCurrentWorkflowNsfw.value = nsfwMode.value
        _isLoadingConfig.value = true

        openWorkflowJob = viewModelScope.launch {
            _isCurrentWorkflowNsfw.value = prefs.nsfwMode.first()
            if (cachedObjectInfo == null) {
                api.getObjectInfo().onSuccess { cachedObjectInfo = it }
            }
            if (_activeWorkflow.value?.relativePath != item.relativePath) return@launch

            api.getUserDataJson(item.relativePath).fold(
                onSuccess = { wfJson ->
                    if (_activeWorkflow.value?.relativePath != item.relativePath) return@launch
                    activeWorkflowRawJson = wfJson
                    var parsedFields = MobileWorkflowParser.parseFields(wfJson, cachedObjectInfo)
                    ensureWorkflowDraftsLoaded()
                    val effectiveParams = when {
                        !prefillParams.isNullOrEmpty() -> prefillParams
                        else -> workflowDraftsMap[item.relativePath]
                    }
                    if (!effectiveParams.isNullOrEmpty()) {
                        parsedFields = applyPrefillParams(parsedFields, effectiveParams)
                    }
                    if (prefillImageName != null) {
                        var applied = false
                        parsedFields = parsedFields.map { f ->
                            if (!applied && f.fieldType == MobileFieldType.IMAGE) {
                                applied = true
                                f.copy(value = prefillImageName)
                            } else f
                        }
                    }
                    _fields.value = parsedFields
                },
                onFailure = { e ->
                    if (_activeWorkflow.value?.relativePath == item.relativePath) {
                        showToast(tr("读取工作流失败: ${e.message}", "Failed to read workflow: ${e.message}"))
                    }
                }
            )
            if (_activeWorkflow.value?.relativePath == item.relativePath) {
                _isLoadingConfig.value = false
            }
        }
    }

    fun closeWorkflow() {
        openWorkflowJob?.cancel()
        openWorkflowJob = null
        _isLoadingConfig.value = false
        _activeWorkflow.value = null
        activeWorkflowRawJson = null
        _fields.value = emptyList()
        _undoPromptMap.value = emptyMap()
        _optimizingFieldId.value = null
    }

    fun resetWorkflowFields() {
        val raw = activeWorkflowRawJson ?: return
        _fields.value = MobileWorkflowParser.parseFields(raw, cachedObjectInfo)
        _undoPromptMap.value = emptyMap()
        _optimizingFieldId.value = null
        _isCurrentWorkflowNsfw.value = nsfwMode.value
        val path = _activeWorkflow.value?.relativePath
        if (!path.isNullOrBlank() && workflowDraftsMap.remove(path) != null) {
            _draftWorkflowPaths.value = workflowDraftsMap.keys.toSet()
            viewModelScope.launch {
                runCatching { prefs.saveWorkflowDraftsJson(historyJsonCodec.encodeToString(workflowDraftsMap)) }
            }
        }
        showToast(tr("已恢复默认值", "Reset to defaults"))
    }

    fun saveCurrentWorkflowDraft() {
        val wf = _activeWorkflow.value ?: return
        val serialized = serializeFieldValues(_fields.value)
        viewModelScope.launch {
            ensureWorkflowDraftsLoaded()
            workflowDraftsMap[wf.relativePath] = serialized
            _draftWorkflowPaths.value = workflowDraftsMap.keys.toSet()
            runCatching {
                prefs.saveWorkflowDraftsJson(historyJsonCodec.encodeToString(workflowDraftsMap))
            }
            showToast(tr("已暂存当前参数", "Draft saved"))
        }
    }

    private suspend fun ensureWorkflowDraftsLoaded() {
        if (workflowDraftsLoaded) return
        workflowDraftsLoaded = true
        val raw = prefs.workflowDraftsJson.first() ?: return
        val decoded = runCatching {
            historyJsonCodec.decodeFromString<Map<String, Map<String, JsonElement>>>(raw)
        }.getOrNull() ?: return
        workflowDraftsMap.putAll(decoded)
        _draftWorkflowPaths.value = workflowDraftsMap.keys.toSet()
    }

    fun updateFieldValue(fieldId: String, newValue: Any) {
        _fields.value = _fields.value.map {
            if (it.id == fieldId) it.copy(value = newValue) else it
        }
    }

    fun appendPresetToField(fieldId: String, presetText: String) {
        updateFieldValue(fieldId, presetText)
    }

    fun uploadMediaForField(fieldId: String, uri: Uri) {
        viewModelScope.launch {
            _uploadingFieldId.value = fieldId
            _uploadProgress.value = 0f
            uploadService.uploadUri(
                uri = uri,
                api = api,
                prefs = prefs,
                onProgress = { p -> _uploadProgress.value = p }
            ).fold(
                onSuccess = { res ->
                    updateFieldValue(fieldId, res.filename)
                    if (res.durationSec != null && res.durationSec > 0.0) {
                        uploadedVideoDurationsSec[res.filename] = res.durationSec
                    } else if (fieldId.endsWith("___director_video__")) {
                        val detectedSec = withContext(Dispatchers.IO) {
                            runCatching {
                                val mmr = android.media.MediaMetadataRetriever()
                                try {
                                    mmr.setDataSource(getApplication<Application>(), uri)
                                    val ms = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                                    if (ms > 0L) ms / 1000.0 else null
                                } finally {
                                    mmr.release()
                                }
                            }.getOrNull()
                        }
                        if (detectedSec != null) {
                            uploadedVideoDurationsSec[res.filename] = detectedSec
                        }
                    }
                    showToast(
                        if (res.reused) tr("已复用服务端文件，跳过重复上传", "Reused existing server file")
                        else tr("上传成功: ${res.filename}", "Uploaded: ${res.filename}")
                    )
                },
                onFailure = { e ->
                    showToast(tr("上传失败: ${e.message}", "Upload failed: ${e.message}"))
                }
            )
            _uploadProgress.value = null
            _uploadingFieldId.value = null
        }
    }

    /**
     * 从服务端目录选择资产填入工作流字段：
     * - input 目录直接复用文件名
     * - output 目录先下载再上传到 ComfyUI /upload/image（写入 input），确保加载节点可正常读取
     */
    fun importServerAssetForField(fieldId: String, asset: HistoryAssetItem) {
        if (asset.type != "output") {
            updateFieldValue(fieldId, asset.filename)
            return
        }
        if (_uploadingFieldId.value != null) {
            showToast(tr("当前有媒体正在处理中，请稍候...", "Media upload in progress, please wait..."))
            return
        }
        viewModelScope.launch {
            _uploadingFieldId.value = fieldId
            _uploadProgress.value = 0f
            val bytes = api.downloadFile(asset.url)
            if (bytes == null) {
                showToast(tr("读取服务端 output 资产失败", "Failed to read server output asset"))
                _uploadProgress.value = null
                _uploadingFieldId.value = null
                return@launch
            }
            val safeName = asset.filename.replace('\\', '/').substringAfterLast('/').ifBlank { "asset" }
            val ext = safeName.substringAfterLast('.', "").lowercase()
            val mimeType = when (asset.kind) {
                AssetKind.VIDEO -> when (ext) {
                    "webm" -> "video/webm"
                    "mov" -> "video/quicktime"
                    else -> "video/mp4"
                }
                AssetKind.AUDIO -> when (ext) {
                    "wav" -> "audio/wav"
                    "ogg" -> "audio/ogg"
                    "flac" -> "audio/flac"
                    else -> "audio/mpeg"
                }
                else -> when (ext) {
                    "jpg", "jpeg" -> "image/jpeg"
                    "webp" -> "image/webp"
                    else -> "image/png"
                }
            }
            val tempFile = withContext(Dispatchers.IO) {
                File(getApplication<Application>().cacheDir, "import_${System.currentTimeMillis()}_$safeName").apply {
                    FileOutputStream(this).use { it.write(bytes) }
                }
            }
            try {
                api.uploadMediaFile(
                    file = tempFile,
                    mimeType = mimeType,
                    onProgress = { p -> _uploadProgress.value = p }
                ).fold(
                    onSuccess = { uploadedName ->
                        updateFieldValue(fieldId, uploadedName)
                        if (fieldId.endsWith("___director_video__")) {
                            val detectedSec = withContext(Dispatchers.IO) {
                                runCatching {
                                    val mmr = android.media.MediaMetadataRetriever()
                                    try {
                                        mmr.setDataSource(tempFile.absolutePath)
                                        val ms = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                                        if (ms > 0L) ms / 1000.0 else null
                                    } finally {
                                        mmr.release()
                                    }
                                }.getOrNull()
                            }
                            if (detectedSec != null) {
                                uploadedVideoDurationsSec[uploadedName] = detectedSec
                            }
                        }
                        showToast(tr("已从 output 导入: $uploadedName", "Imported from output: $uploadedName"))
                    },
                    onFailure = { e ->
                        showToast(tr("导入 output 资产失败: ${e.message}", "Failed to import output asset: ${e.message}"))
                    }
                )
            } finally {
                tempFile.delete()
                _uploadProgress.value = null
                _uploadingFieldId.value = null
            }
        }
    }

    fun submitCurrentWorkflow(onSubmitted: () -> Unit) {
        val wf = _activeWorkflow.value ?: return
        val raw = activeWorkflowRawJson ?: return
        viewModelScope.launch {
            _isSubmitting.value = true
            if (autoCleanup.value) {
                showToast(tr("正在清理内存/显存占用...", "Freeing server VRAM..."))
                submitCleanupWorkflow()
                showToast(tr("清理完成，5 秒后开始生成...", "VRAM freed, starting in 5s..."))
                delay(5000)
            }
            val submittedParams = serializeFieldValues(_fields.value)
            val wfPath = wf.relativePath
            val submitAsNsfw = _isCurrentWorkflowNsfw.value
            val directorVideoName = _fields.value
                .find { it.inputKey == "__director_video__" }
                ?.value?.toString()?.trim()?.takeIf { it.isNotBlank() }
            if (directorVideoName != null && !uploadedVideoDurationsSec.containsKey(directorVideoName)) {
                val cleanPath = directorVideoName.replace('\\', '/')
                val sub = cleanPath.substringBeforeLast('/', "")
                val fname = cleanPath.substringAfterLast('/')
                api.getNodeAssetMeta(fname, dir = "input", subfolder = sub).onSuccess { meta ->
                    val dur = meta["durationSec"]?.jsonPrimitive?.doubleOrNull
                    if (dur != null && dur > 0.0) {
                        uploadedVideoDurationsSec[directorVideoName] = dur
                    }
                }
                if (!uploadedVideoDurationsSec.containsKey(directorVideoName)) {
                    val remoteDur = withContext(Dispatchers.IO) {
                        runCatching {
                            val mmr = android.media.MediaMetadataRetriever()
                            try {
                                val url = api.getOutputUrl(fname, sub, "input")
                                mmr.setDataSource(url, api.getAuthHeaders())
                                val ms = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                                if (ms > 0L) ms / 1000.0 else null
                            } finally {
                                mmr.release()
                            }
                        }.getOrNull()
                    }
                    if (remoteDur != null && remoteDur > 0.0) {
                        uploadedVideoDurationsSec[directorVideoName] = remoteDur
                    }
                }
            }
            val finalPrompt = MobileWorkflowParser.applyFieldsToWorkflow(
                raw,
                _fields.value,
                uploadedVideoDurationsSec.toMap()
            )
            api.submitWorkflow(finalPrompt).fold(
                onSuccess = { rsp ->
                    val name = "${wf.displayName} · ${wf.category.label}"
                    promptNameMap[rsp.promptId] = name
                    promptWorkflowPathMap[rsp.promptId] = wfPath
                    promptFieldParamsMap[rsp.promptId] = submittedParams
                    val extractedNsfwPrefixes = mutableListOf<String>()
                    if (submitAsNsfw) {
                        promptNsfwMap[rsp.promptId] = true
                        lastNsfwSubmitTimeMs = System.currentTimeMillis()
                        val saveNameKeys = listOf("filename_prefix", "file_name", "filename", "prefix")
                        val linkedValueKeys = listOf("value", "string", "text", "filename_prefix", "file_name", "filename", "prefix")
                        fun resolveStringValue(el: JsonElement?, hops: Int = 0): String? {
                            if (el == null || hops > 4) return null
                            if (el is JsonPrimitive && el.isString) return el.contentOrNull
                            if (el is JsonArray) {
                                val targetId = (el.firstOrNull() as? JsonPrimitive)?.contentOrNull ?: return null
                                val targetInputs = (finalPrompt[targetId] as? JsonObject)?.get("inputs") as? JsonObject ?: return null
                                return linkedValueKeys.firstNotNullOfOrNull { k -> resolveStringValue(targetInputs[k], hops + 1) }
                            }
                            return null
                        }
                        finalPrompt.values.forEach { nodeEl ->
                            val inputs = (nodeEl as? JsonObject)?.get("inputs") as? JsonObject ?: return@forEach
                            val prefix = saveNameKeys.firstNotNullOfOrNull { key ->
                                resolveStringValue(inputs[key])
                            }?.substringAfterLast('/')?.substringAfterLast('\\')?.takeIf { it.isNotBlank() }
                            if (prefix != null) {
                                nsfwFilenamePrefixes.add(prefix)
                                extractedNsfwPrefixes.add(prefix)
                            }
                        }
                    }
                    pendingPromptMetaMap[rsp.promptId] = PendingPromptMeta(
                        promptId = rsp.promptId,
                        workflowName = name,
                        workflowRelativePath = wfPath,
                        fieldParams = submittedParams,
                        isNsfw = submitAsNsfw,
                        nsfwPrefixes = extractedNsfwPrefixes
                    )
                    persistPendingPromptMeta()
                    taskStartTimeMap[rsp.promptId] = System.currentTimeMillis()
                    appendTaskLog(rsp.promptId, tr("已提交到 ComfyUI 队列 (${wf.filename})", "Submitted to ComfyUI queue (${wf.filename})"))
                    if (_runningTask.value == null) {
                        _runningTask.value = RunningTaskUi(rsp.promptId, name)
                    } else {
                        _queuedTasks.value = _queuedTasks.value + QueuedTaskUi(rsp.promptId, name)
                        appendTaskLog(rsp.promptId, tr("当前有任务运行中，已加入排队", "Task queued behind running job"))
                    }
                    showToast(tr("已提交任务到 ComfyUI", "Task submitted to ComfyUI"))
                    ensureWorkflowDraftsLoaded()
                    if (workflowDraftsMap.remove(wfPath) != null) {
                        _draftWorkflowPaths.value = workflowDraftsMap.keys.toSet()
                        runCatching { prefs.saveWorkflowDraftsJson(historyJsonCodec.encodeToString(workflowDraftsMap)) }
                    }
                    _fields.value = MobileWorkflowParser.parseFields(raw, cachedObjectInfo)
                    _undoPromptMap.value = emptyMap()
                    _optimizingFieldId.value = null
                    onSubmitted()
                },
                onFailure = { e ->
                    showToast(tr("提交失败: ${e.message}", "Submit failed: ${e.message}"))
                }
            )
            _isSubmitting.value = false
        }
    }

    private suspend fun submitCleanupWorkflow() = run {
        val cleanupJson = """
            {
              "2": {
                "inputs": {
                  "clean_file_cache": true,
                  "clean_processes": true,
                  "clean_dlls": true,
                  "retry_times": 3
                },
                "class_type": "RAMCleanup",
                "_meta": {
                  "title": "🎈RAM-Cleanup"
                }
              },
              "3": {
                "inputs": {
                  "offload_model": true,
                  "offload_cache": true,
                  "anything": ["2", 0]
                },
                "class_type": "VRAMCleanup",
                "_meta": {
                  "title": "🎈VRAM-Cleanup"
                }
              }
            }
        """.trimIndent()
        val promptObj = historyJsonCodec.parseToJsonElement(cleanupJson).jsonObject
        api.submitWorkflow(promptObj)
    }

    /**
     * 内置清理内存/显存占用工作流 (RAMCleanup + VRAMCleanup)
     */
    fun cleanMemoryAndVram() {
        if (!api.isConfigured()) {
            showToast(tr("请先配置 ComfyUI 地址", "Please configure ComfyUI server URL"))
            return
        }
        viewModelScope.launch {
            submitCleanupWorkflow().fold(
                onSuccess = { showToast(tr("已发送内存/显存清理指令", "Free VRAM command sent")) },
                onFailure = { e -> showToast(tr("清理失败: ${e.message}", "Free VRAM failed: ${e.message}")) }
            )
        }
    }

    // ========== 任务与 WebSocket 实时监听 ==========

    private val finishingPromptIds = mutableSetOf<String>()

    private fun observeWebSocket() {
        viewModelScope.launch {
            api.wsMessages.collect { msg ->
                when (msg.type) {
                    "connected" -> {
                        if (_workflows.value.isEmpty() && api.isConfigured()) {
                            syncAllFromServer()
                        }
                    }
                    "status" -> {
                        val remaining = msg.data["status"]?.jsonObject
                            ?.get("exec_info")?.jsonObject
                            ?.get("queue_remaining")?.jsonPrimitive?.intOrNull
                        if (remaining == 0 && _runningTask.value != null) {
                            refreshQueue()
                        }
                    }
                    "executing" -> {
                        val promptId = msg.data["prompt_id"]?.jsonPrimitive?.contentOrNull ?: return@collect
                        val node = msg.data["node"]?.jsonPrimitive?.contentOrNull
                            ?.takeIf { it.isNotBlank() && it != "null" }
                        if (node == null) {
                            // node == null (或 JsonNull) 表示该 promptId 执行结束
                            handlePromptFinished(promptId)
                        } else {
                            val nodeTitle = activeWorkflowRawJson
                                ?.get(node)?.jsonObject
                                ?.get("_meta")?.jsonObject
                                ?.get("title")?.jsonPrimitive?.contentOrNull
                                ?: activeWorkflowRawJson?.get(node)?.jsonObject?.get("class_type")?.jsonPrimitive?.contentOrNull
                                ?: tr("节点 #$node", "Node #$node")
                            val current = _runningTask.value
                            val wfName = promptNameMap[promptId] ?: current?.workflowName ?: "生成任务"
                            if (!taskStartTimeMap.containsKey(promptId)) {
                                taskStartTimeMap[promptId] = System.currentTimeMillis()
                            }
                            appendTaskLog(promptId, tr("执行节点: $nodeTitle", "Running: $nodeTitle"))
                            _runningTask.value = (current?.takeIf { it.promptId == promptId }
                                ?: RunningTaskUi(promptId, wfName)).copy(currentNode = nodeTitle)
                        }
                    }
                    "progress" -> {
                        val value = msg.data["value"]?.jsonPrimitive?.intOrNull ?: 0
                        val max = msg.data["max"]?.jsonPrimitive?.intOrNull ?: 0
                        val promptId = msg.data["prompt_id"]?.jsonPrimitive?.contentOrNull
                        val current = _runningTask.value
                        if (current != null && (promptId == null || current.promptId == promptId)) {
                            _runningTask.value = current.copy(step = value, maxStep = max)
                            if (max > 0 && (value == 1 || value == max || value % ((max / 4).coerceAtLeast(1)) == 0)) {
                                appendTaskLog(current.promptId, tr("采样进度: $value / $max", "Step: $value / $max"))
                            }
                        }
                    }
                    "execution_success" -> {
                        val promptId = msg.data["prompt_id"]?.jsonPrimitive?.contentOrNull ?: return@collect
                        if (_runningTask.value?.promptId == promptId || promptNameMap.containsKey(promptId)) {
                            handlePromptFinished(promptId)
                        }
                    }
                    "execution_error" -> {
                        val promptId = msg.data["prompt_id"]?.jsonPrimitive?.contentOrNull ?: ""
                        val nodeType = msg.data["node_type"]?.jsonPrimitive?.contentOrNull ?: ""
                        val errMsg = msg.data["exception_message"]?.jsonPrimitive?.contentOrNull ?: tr("执行出错", "Execution error")
                        appendTaskLog(promptId, tr("错误 ($nodeType): $errMsg", "Error ($nodeType): $errMsg"))
                        showToast(tr("任务失败: $errMsg", "Task failed: $errMsg"))
                        val wfName = promptNameMap[promptId] ?: _runningTask.value?.workflowName ?: "生成任务"
                        recordFinishedTask(
                            promptId = promptId.ifBlank { UUID.randomUUID().toString() },
                            wfName = wfName,
                            outputs = emptyList(),
                            statusLabel = tr("失败", "Failed"),
                            isSuccess = false
                        )
                        if (_runningTask.value?.promptId == promptId) {
                            _runningTask.value = null
                        }
                        refreshQueue()
                    }
                }
            }
        }
    }

    private fun handlePromptFinished(promptId: String) {
        if (!finishingPromptIds.add(promptId)) return
        val wfName = promptNameMap[promptId] ?: _runningTask.value?.workflowName ?: "生成任务"
        if (_runningTask.value?.promptId == promptId) {
            _runningTask.value = null
        }
        _queuedTasks.value = _queuedTasks.value.filterNot { it.promptId == promptId }

        viewModelScope.launch {
            try {
                var outputs: List<HistoryAssetItem> = emptyList()
                val retryDelays = listOf(0L, 350L, 700L, 1200L)
                for (waitMs in retryDelays) {
                    if (waitMs > 0L) delay(waitMs)
                    api.getHistory(promptId).onSuccess { historyObj ->
                        outputs = parseHistoryOutputs(historyObj)
                    }
                    if (outputs.isNotEmpty()) break
                }
                appendTaskLog(promptId, tr("任务完成，产出 ${outputs.size} 个文件", "Completed with ${outputs.size} output(s)"))
                if (outputs.isNotEmpty() && promptNsfwMap.remove(promptId) == true) {
                    prefs.addNsfwAssetKeys(outputs.map { it.stableKey })
                }
                recordFinishedTask(
                    promptId = promptId,
                    wfName = wfName,
                    outputs = outputs,
                    statusLabel = tr("完成", "Done"),
                    isSuccess = true
                )
                refreshQueue()
                delay(250)
                refreshAssets()
            } finally {
                finishingPromptIds.remove(promptId)
            }
        }
    }

    fun refreshQueue() {
        if (!api.isConfigured()) return
        viewModelScope.launch {
            api.getQueue().onSuccess { q ->
                val runningArr = q["queue_running"] as? JsonArray
                val pendingArr = q["queue_pending"] as? JsonArray

                val firstRunning = runningArr?.firstOrNull() as? JsonArray
                val runId = firstRunning?.getOrNull(1)?.jsonPrimitive?.content
                val prevRunningId = _runningTask.value?.promptId
                if (runId != null && _runningTask.value == null) {
                    _runningTask.value = RunningTaskUi(runId, promptNameMap[runId] ?: tr("运行中任务", "Running Task"))
                } else if (runId == null && prevRunningId != null) {
                    handlePromptFinished(prevRunningId)
                } else if (runId == null) {
                    _runningTask.value = null
                }

                // 同步服务端最近历史到任务历史（补充未在当前会话记录的历史任务）
                val clearedIds = prefs.clearedTaskIds.first() + inMemoryClearedTaskIds
                api.getHistory(maxItems = 15).onSuccess { historyObj ->
                    val existingIds = _completedTasks.value.map { it.promptId }.toSet()
                    val serverTasks = historyObj.entries.mapNotNull { (pid, entryEl) ->
                        if (pid in existingIds || pid in clearedIds || pid in finishingPromptIds) return@mapNotNull null
                        val entryObj = entryEl as? JsonObject ?: return@mapNotNull null
                        val singleObj = JsonObject(mapOf(pid to entryObj))
                        val outputs = parseHistoryOutputs(singleObj)
                        if (outputs.isNotEmpty() && promptNsfwMap.remove(pid) == true) {
                            prefs.addNsfwAssetKeys(outputs.map { it.stableKey })
                        }
                        val statusObj = entryObj["status"]?.jsonObject
                        val statusStr = statusObj?.get("status_str")?.jsonPrimitive?.content ?: "success"
                        val isSuccess = statusStr == "success"
                        val wfTitle = promptNameMap[pid] ?: outputs.firstOrNull()?.filename ?: "服务端历史任务"
                        val wfPath = promptWorkflowPathMap.remove(pid)
                        val fieldParams = promptFieldParamsMap.remove(pid).orEmpty()
                        if (pendingPromptMetaMap.remove(pid) != null) {
                            persistPendingPromptMeta()
                        }
                        CompletedTaskUi(
                            promptId = pid,
                            workflowName = wfTitle,
                            outputs = outputs,
                            statusLabel = if (isSuccess) tr("完成", "Done") else tr("失败", "Failed"),
                            isSuccess = isSuccess,
                            logs = listOf(
                                "[服务端历史] Prompt ID: ${pid.take(8)}...",
                                "[服务端历史] 状态: $statusStr，产出 ${outputs.size} 个文件"
                            ),
                            workflowRelativePath = wfPath,
                            fieldParams = fieldParams
                        )
                    }.reversed()
                    if (serverTasks.isNotEmpty()) {
                        val updated = (_completedTasks.value + serverTasks).take(30)
                        _completedTasks.value = updated
                        persistTaskHistory(updated)
                        refreshAssets()
                    }
                }

                _queuedTasks.value = pendingArr?.mapNotNull { entry ->
                    val pid = (entry as? JsonArray)?.getOrNull(1)?.jsonPrimitive?.content ?: return@mapNotNull null
                    QueuedTaskUi(pid, promptNameMap[pid] ?: tr("排队任务", "Queued Task"))
                } ?: emptyList()
            }
        }
    }

    fun interruptCurrentTask() {
        val current = _runningTask.value
        viewModelScope.launch {
            api.interruptTask().fold(
                onSuccess = {
                    showToast(tr("已发送中断指令", "Interrupt signal sent"))
                    if (current != null) {
                        appendTaskLog(current.promptId, tr("用户手动中断任务", "Interrupted by user"))
                        recordFinishedTask(
                            promptId = current.promptId,
                            wfName = current.workflowName,
                            outputs = emptyList(),
                            statusLabel = tr("已中断", "Interrupted"),
                            isSuccess = false
                        )
                    }
                    _runningTask.value = null
                    refreshQueue()
                },
                onFailure = { showToast(tr("中断失败: ${it.message}", "Interrupt failed: ${it.message}")) }
            )
        }
    }

    fun cancelQueuedTask(promptId: String) {
        viewModelScope.launch {
            api.deleteQueueItem(promptId).fold(
                onSuccess = {
                    _queuedTasks.value = _queuedTasks.value.filterNot { it.promptId == promptId }
                    showToast(tr("已取消排队", "Queue item cancelled"))
                },
                onFailure = { showToast(tr("取消失败: ${it.message}", "Cancel failed: ${it.message}")) }
            )
        }
    }

    fun clearCompletedTasks() {
        val currentIds = _completedTasks.value.map { it.promptId }
        inMemoryClearedTaskIds.addAll(currentIds)
        _completedTasks.value = emptyList()
        viewModelScope.launch {
            prefs.clearTaskHistoryJson()
            val serverHistoryIds = api.getHistory(maxItems = 50).getOrNull()?.keys?.toList().orEmpty()
            val allToClear = (currentIds + serverHistoryIds).distinct()
            inMemoryClearedTaskIds.addAll(allToClear)
            prefs.addClearedTaskIds(allToClear)
            showToast(tr("已清空任务历史", "Task history cleared"))
        }
    }

    private fun appendTaskLog(promptId: String, message: String) {
        if (promptId.isBlank()) return
        val list = taskLogsMap.getOrPut(promptId) { mutableListOf() }
        val line = "[${timeFmt.format(Date())}] $message"
        if (list.lastOrNull() != line) {
            list.add(line)
        }
    }

    private suspend fun recordFinishedTask(
        promptId: String,
        wfName: String,
        outputs: List<HistoryAssetItem>,
        statusLabel: String,
        isSuccess: Boolean
    ) {
        val startMs = taskStartTimeMap.remove(promptId)
        val durationSec = if (startMs != null) ((System.currentTimeMillis() - startMs) / 1000).toInt().coerceAtLeast(1) else null
        val logs = taskLogsMap.remove(promptId)?.toList() ?: listOf("[${timeFmt.format(Date())}] 状态: $statusLabel")
        val wfPath = promptWorkflowPathMap.remove(promptId)
        val fieldParams = promptFieldParamsMap.remove(promptId).orEmpty()
        if (pendingPromptMetaMap.remove(promptId) != null) {
            persistPendingPromptMeta()
        }
        val item = CompletedTaskUi(
            promptId = promptId,
            workflowName = wfName,
            outputs = outputs,
            statusLabel = statusLabel,
            isSuccess = isSuccess,
            logs = logs,
            durationSec = durationSec,
            workflowRelativePath = wfPath,
            fieldParams = fieldParams
        )
        val updated = (listOf(item) + _completedTasks.value.filterNot { it.promptId == promptId }).take(30)
        _completedTasks.value = updated
        persistTaskHistory(updated)
    }

    private suspend fun persistPendingPromptMeta() {
        val cutoff = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
        val list = pendingPromptMetaMap.values.filter { it.submittedAt >= cutoff }
        runCatching {
            prefs.savePendingPromptsJson(historyJsonCodec.encodeToString(list))
        }
    }

    private suspend fun restorePendingPromptMeta() {
        val raw = prefs.pendingPromptsJson.first() ?: return
        val list = runCatching { historyJsonCodec.decodeFromString<List<PendingPromptMeta>>(raw) }.getOrNull() ?: return
        val cutoff = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
        list.filter { it.submittedAt >= cutoff }.forEach { meta ->
            pendingPromptMetaMap[meta.promptId] = meta
            promptNameMap[meta.promptId] = meta.workflowName
            taskStartTimeMap[meta.promptId] = meta.submittedAt
            if (meta.workflowRelativePath.isNotBlank()) {
                promptWorkflowPathMap[meta.promptId] = meta.workflowRelativePath
            }
            if (meta.fieldParams.isNotEmpty()) {
                promptFieldParamsMap[meta.promptId] = meta.fieldParams
            }
            if (meta.isNsfw) {
                promptNsfwMap[meta.promptId] = true
                if (meta.submittedAt > lastNsfwSubmitTimeMs) {
                    lastNsfwSubmitTimeMs = meta.submittedAt
                }
                nsfwFilenamePrefixes.addAll(meta.nsfwPrefixes)
            }
        }
    }

    private suspend fun persistTaskHistory(list: List<CompletedTaskUi>) {
        val records = list.map { ui ->
            val first = ui.outputs.firstOrNull()
            TaskHistoryRecord(
                promptId = ui.promptId,
                workflowName = ui.workflowName,
                statusLabel = ui.statusLabel,
                isSuccess = ui.isSuccess,
                logs = ui.logs,
                finishedAt = ui.finishedAt,
                durationSec = ui.durationSec,
                outputFilename = first?.filename,
                outputSubfolder = first?.subfolder ?: "",
                outputType = first?.type ?: "output",
                outputIsVideo = first?.isVideo ?: false,
                workflowRelativePath = ui.workflowRelativePath,
                fieldParams = ui.fieldParams
            )
        }
        runCatching {
            prefs.saveTaskHistoryJson(historyJsonCodec.encodeToString(records))
        }
    }

    private suspend fun restoreTaskHistory() {
        val raw = prefs.taskHistoryJson.first() ?: return
        val records = runCatching { historyJsonCodec.decodeFromString<List<TaskHistoryRecord>>(raw) }.getOrNull() ?: return
        _completedTasks.value = records.map { rec ->
            val outputs = if (!rec.outputFilename.isNullOrBlank() && api.isConfigured()) {
                val ver = rec.finishedAt.takeIf { it > 0L }
                val url = api.getOutputUrl(rec.outputFilename, rec.outputSubfolder, rec.outputType, version = ver)
                val thumb = if (rec.outputIsVideo) url else api.getOutputUrl(rec.outputFilename, rec.outputSubfolder, rec.outputType, preview = "webp;75", version = ver)
                listOf(
                    HistoryAssetItem(
                        promptId = rec.promptId,
                        filename = rec.outputFilename,
                        subfolder = rec.outputSubfolder,
                        type = rec.outputType,
                        isVideo = rec.outputIsVideo,
                        url = url,
                        thumbnailUrl = thumb,
                        timestamp = rec.finishedAt
                    )
                )
            } else emptyList()
            CompletedTaskUi(
                promptId = rec.promptId,
                workflowName = rec.workflowName,
                outputs = outputs,
                statusLabel = rec.statusLabel,
                isSuccess = rec.isSuccess,
                logs = rec.logs,
                durationSec = rec.durationSec,
                finishedAt = rec.finishedAt,
                workflowRelativePath = rec.workflowRelativePath,
                fieldParams = rec.fieldParams
            )
        }
    }

    fun regenerateFromTask(task: CompletedTaskUi, onOpenConfig: () -> Unit) {
        val targetPath = task.workflowRelativePath
        val targetWf = if (!targetPath.isNullOrBlank()) {
            _workflows.value.find { it.relativePath == targetPath }
        } else null
        if (targetWf == null) {
            showToast(tr("工作流不存在", "Workflow not found"))
            return
        }
        openWorkflow(targetWf, prefillParams = task.fieldParams)
        onOpenConfig()
    }

    private fun serializeFieldValues(fields: List<MobileNodeField>): Map<String, JsonElement> {
        val map = mutableMapOf<String, JsonElement>()
        fields.forEach { field ->
            val elem: JsonElement? = when (val v = field.value) {
                is Boolean -> JsonPrimitive(v)
                is Int -> JsonPrimitive(v)
                is Long -> JsonPrimitive(v)
                is Float -> JsonPrimitive(v)
                is Double -> JsonPrimitive(v)
                is String -> JsonPrimitive(v)
                is List<*> -> {
                    val loras = v.filterIsInstance<LoraEntry>()
                    if (loras.isNotEmpty() || field.fieldType == MobileFieldType.LORA_LIST) {
                        historyJsonCodec.encodeToJsonElement(loras)
                    } else null
                }
                else -> null
            }
            if (elem != null) map[field.id] = elem
        }
        return map
    }

    private fun applyPrefillParams(
        fields: List<MobileNodeField>,
        params: Map<String, JsonElement>
    ): List<MobileNodeField> {
        if (params.isEmpty()) return fields
        return fields.map { field ->
            val elem = params[field.id] ?: return@map field
            val restored: Any? = runCatching {
                when (field.fieldType) {
                    MobileFieldType.BOOLEAN -> elem.jsonPrimitive.booleanOrNull
                    MobileFieldType.INT_NUMBER,
                    MobileFieldType.INT_SLIDER,
                    MobileFieldType.SEED -> elem.jsonPrimitive.intOrNull
                    MobileFieldType.FLOAT_NUMBER,
                    MobileFieldType.FLOAT_SLIDER -> elem.jsonPrimitive.doubleOrNull
                    MobileFieldType.LORA_LIST -> historyJsonCodec.decodeFromJsonElement<List<LoraEntry>>(elem)
                    else -> elem.jsonPrimitive.contentOrNull
                }
            }.getOrNull()
            if (restored != null) field.copy(value = restored) else field
        }
    }

    // ========== 资产库 (Node 伴生服务分页 + 物理删除) ==========

    suspend fun fetchAssetDetailMeta(asset: HistoryAssetItem): JsonObject? {
        return api.getNodeAssetMeta(
            filename = asset.filename,
            dir = asset.type.ifBlank { "output" },
            subfolder = asset.subfolder
        ).getOrNull()
    }

    fun setAssetFilter(kind: String) {
        if (_assetFilterKind.value == kind) return
        _assetFilterKind.value = kind
        refreshAssets()
    }

    fun setAssetDir(dir: String) {
        val safeDir = if (dir.equals("input", ignoreCase = true)) "input" else "output"
        if (_assetDir.value == safeDir) return
        _assetDir.value = safeDir
        _assets.value = emptyList()
        refreshAssets()
    }

    fun refreshAssets() {
        if (!api.isConfigured()) return
        viewModelScope.launch {
            _isLoadingAssets.value = true
            _isLoadingMoreAssets.value = false
            currentAssetPage = 1
            val dir = _assetDir.value
            api.getNodeAssets(
                dir = dir,
                page = 1,
                pageSize = assetPageSize,
                kind = _assetFilterKind.value
            ).fold(
                onSuccess = { rsp ->
                    _isNodeConnected.value = true
                    _assets.value = parseNodeAssetsPage(rsp, dir)
                    _assetTotalCount.value = rsp["total"]?.jsonPrimitive?.intOrNull ?: _assets.value.size
                    _assetAllCount.value = rsp["counts"]?.jsonObject?.get("all")?.jsonPrimitive?.intOrNull
                        ?: _assetTotalCount.value
                    _hasMoreAssets.value = rsp["hasMore"]?.jsonPrimitive?.contentOrNull == "true"
                    if (dir == "output") refreshCompletedTaskUrls()
                },
                onFailure = { e ->
                    _isNodeConnected.value = false
                    showToast(tr("Node 资产服务未连接 (${api.getNodePort()}): ${e.message}", "Node server offline (${api.getNodePort()}): ${e.message}"))
                }
            )
            _isLoadingAssets.value = false
        }
    }

    fun loadMoreAssets() {
        if (!api.isConfigured()) return
        if (_isLoadingAssets.value || _isLoadingMoreAssets.value || !_hasMoreAssets.value) return
        viewModelScope.launch {
            _isLoadingMoreAssets.value = true
            val nextPage = currentAssetPage + 1
            val dir = _assetDir.value
            api.getNodeAssets(
                dir = dir,
                page = nextPage,
                pageSize = assetPageSize,
                kind = _assetFilterKind.value
            ).fold(
                onSuccess = { rsp ->
                    val newItems = parseNodeAssetsPage(rsp, dir)
                    val existingKeys = _assets.value.map { it.uniqueKey }.toSet()
                    val merged = _assets.value + newItems.filterNot { it.uniqueKey in existingKeys }
                    _assets.value = merged
                    currentAssetPage = nextPage
                    _assetTotalCount.value = rsp["total"]?.jsonPrimitive?.intOrNull ?: merged.size
                    _assetAllCount.value = rsp["counts"]?.jsonObject?.get("all")?.jsonPrimitive?.intOrNull
                        ?: _assetTotalCount.value
                    _hasMoreAssets.value = rsp["hasMore"]?.jsonPrimitive?.contentOrNull == "true"
                },
                onFailure = { e ->
                    showToast(tr("加载更多失败: ${e.message}", "Load more failed: ${e.message}"))
                }
            )
            _isLoadingMoreAssets.value = false
        }
    }

    fun loadInputPickerAssets(kind: String) {
        loadPickerAssets(kind = kind, dir = "input")
    }

    fun loadPickerAssets(kind: String, dir: String = "input") {
        if (!api.isConfigured()) return
        val safeDir = if (dir == "output") "output" else "input"
        inputPickerKind = kind
        inputPickerDir = safeDir
        inputPickerPage = 1
        _inputPickerAssets.value = emptyList()
        _inputPickerHasMore.value = false
        viewModelScope.launch {
            _isLoadingInputPicker.value = true
            api.getNodeAssets(dir = safeDir, page = 1, pageSize = 20, kind = kind).fold(
                onSuccess = { rsp ->
                    _inputPickerAssets.value = parseNodeAssetsPage(rsp, safeDir)
                    _inputPickerHasMore.value = rsp["hasMore"]?.jsonPrimitive?.contentOrNull == "true"
                },
                onFailure = { e ->
                    showToast(tr("读取服务端 $safeDir 目录失败: ${e.message}", "Failed to list server $safeDir: ${e.message}"))
                }
            )
            _isLoadingInputPicker.value = false
        }
    }

    fun loadMoreInputPickerAssets() {
        if (!api.isConfigured() || _isLoadingInputPicker.value || !_inputPickerHasMore.value) return
        viewModelScope.launch {
            _isLoadingInputPicker.value = true
            val nextPage = inputPickerPage + 1
            api.getNodeAssets(dir = inputPickerDir, page = nextPage, pageSize = 20, kind = inputPickerKind).fold(
                onSuccess = { rsp ->
                    val more = parseNodeAssetsPage(rsp, inputPickerDir)
                    val existing = _inputPickerAssets.value.map { it.uniqueKey }.toSet()
                    _inputPickerAssets.value = _inputPickerAssets.value + more.filterNot { it.uniqueKey in existing }
                    inputPickerPage = nextPage
                    _inputPickerHasMore.value = rsp["hasMore"]?.jsonPrimitive?.contentOrNull == "true"
                },
                onFailure = { e ->
                    showToast(tr("加载更多失败: ${e.message}", "Load more failed: ${e.message}"))
                }
            )
            _isLoadingInputPicker.value = false
        }
    }

    private fun parseNodeAssetsPage(rsp: JsonObject, dir: String): List<HistoryAssetItem> {
        val arr = rsp["items"] as? JsonArray ?: return emptyList()
        val hasFfmpeg = rsp["hasFfmpeg"]?.jsonPrimitive?.contentOrNull == "true"
        val extraMeta = mutableMapOf<String, String>()
        val extraVideoThumbs = mutableMapOf<String, String>()
        val items = arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val filename = obj["filename"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val kindStr = obj["kind"]?.jsonPrimitive?.contentOrNull?.lowercase() ?: ""
            val kind = when (kindStr) {
                "video" -> AssetKind.VIDEO
                "audio" -> AssetKind.AUDIO
                "text" -> AssetKind.TEXT
                "image" -> AssetKind.IMAGE
                else -> classifyAssetKind(filename) ?: return@mapNotNull null
            }
            val createdAt = obj["createdAt"]?.jsonPrimitive?.doubleOrNull?.toLong() ?: 0L
            val sizeBytes = obj["size"]?.jsonPrimitive?.doubleOrNull?.toLong()
            val urlVersion = createdAt.takeIf { it > 0L }
            val viewUrl = api.getOutputUrl(filename, "", dir, version = urlVersion)
            val thumbUrl = when {
                kind == AssetKind.IMAGE -> api.getOutputUrl(filename, "", dir, preview = "webp;75", version = urlVersion)
                kind == AssetKind.VIDEO && hasFfmpeg -> api.getNodeVideoThumbUrl(filename, dir, version = urlVersion)
                else -> viewUrl
            }
            val item = HistoryAssetItem(
                promptId = "${dir}_$filename",
                filename = filename,
                subfolder = "",
                type = dir,
                isVideo = kind == AssetKind.VIDEO,
                kind = kind,
                url = viewUrl,
                thumbnailUrl = thumbUrl,
                timestamp = createdAt
            )
            if (kind == AssetKind.VIDEO && hasFfmpeg) {
                extraVideoThumbs[item.uniqueKey] = thumbUrl
            }
            if (kind == AssetKind.TEXT && sizeBytes != null) {
                val sizeLabel = if (sizeBytes < 1024) "${sizeBytes} B" else "${String.format(Locale.getDefault(), "%.1f", sizeBytes / 1024.0)} KB"
                extraMeta[item.uniqueKey] = sizeLabel
            }
            val shortName = filename.replace('\\', '/').substringAfterLast('/')
            val isMatchedNsfwPrefix = dir == "output" && nsfwFilenamePrefixes.any { prefix ->
                filename.startsWith(prefix) || shortName.startsWith(prefix)
            }
            val isUnresolvedRecentNsfw = dir == "output" && promptNsfwMap.isNotEmpty() &&
                lastNsfwSubmitTimeMs > 0L && createdAt >= lastNsfwSubmitTimeMs - 2000L
            if ((isMatchedNsfwPrefix || isUnresolvedRecentNsfw) && item.stableKey !in sessionCancelledNsfwKeys) {
                if (!item.matchesKeySet(nsfwAssetKeys.value)) {
                    viewModelScope.launch { prefs.addNsfwAssetKeys(listOf(item.stableKey)) }
                }
            }
            item
        }
        if (extraVideoThumbs.isNotEmpty()) {
            _videoThumbMap.value = _videoThumbMap.value + extraVideoThumbs
        }
        if (extraMeta.isNotEmpty()) {
            _assetMetaMap.value = _assetMetaMap.value + extraMeta
        }
        return items
    }

    fun deleteAssets(items: List<HistoryAssetItem>) {
        if (items.isEmpty()) return
        val filenames = items.map { it.filename }.distinct()
        val dir = _assetDir.value
        viewModelScope.launch {
            api.deleteNodeAssets(filenames, dir).fold(
                onSuccess = { rsp ->
                    val deletedArr = (rsp["deleted"] as? JsonArray)
                        ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                        ?.toSet()
                        ?: filenames.toSet()
                    if (deletedArr.isNotEmpty()) {
                        val deletedItems = items.filter { it.filename in deletedArr }
                        _assets.value = _assets.value.filterNot { it.filename in deletedArr }
                        _assetTotalCount.value = (_assetTotalCount.value - deletedArr.size).coerceAtLeast(0)
                        _assetAllCount.value = (_assetAllCount.value - deletedArr.size).coerceAtLeast(0)
                        purgeLocalCachesForDeletedAssets(deletedItems)
                        showToast(tr("已从服务端 $dir 目录物理删除 ${deletedArr.size} 个文件", "Deleted ${deletedArr.size} file(s) from server $dir"))
                    } else {
                        showToast(tr("未删除任何文件", "No files deleted"))
                    }
                },
                onFailure = { e ->
                    showToast(tr("删除失败: ${e.message}", "Delete failed: ${e.message}"))
                }
            )
        }
    }

    @OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun purgeLocalCachesForDeletedAssets(deletedItems: List<HistoryAssetItem>) {
        if (deletedItems.isEmpty()) return
        val deletedKeys = deletedItems.map { it.uniqueKey }.toSet()
        val thumbPaths = deletedKeys.mapNotNull { _videoThumbMap.value[it] }
        _videoThumbMap.value = _videoThumbMap.value - deletedKeys
        _assetMetaMap.value = _assetMetaMap.value - deletedKeys
        resolvingMetaKeys.removeAll(deletedKeys)

        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val loader = coil.Coil.imageLoader(getApplication())
                val memCache = loader.memoryCache
                val diskCache = loader.diskCache
                deletedItems.forEach { item ->
                    val urls = listOfNotNull(
                        item.url.takeIf { it.isNotBlank() },
                        item.thumbnailUrl.takeIf { it.isNotBlank() },
                        api.getOutputUrl(item.filename, item.subfolder, item.type),
                        api.getOutputUrl(item.filename, item.subfolder, item.type, preview = "webp;75")
                    ).distinct()
                    urls.forEach { u ->
                        memCache?.remove(coil.memory.MemoryCache.Key(u))
                        diskCache?.remove(u)
                    }
                    if (item.isVideo) {
                        com.comfyui.mobile.ui.components.VideoCacheProvider.removeUrl(getApplication(), item.url)
                    }
                }
                thumbPaths.forEach { path ->
                    if (!path.startsWith("http", ignoreCase = true)) {
                        runCatching { File(path).delete() }
                    }
                }
            }
            refreshCacheStats()
        }
    }

    fun reportImageSize(uniqueKey: String, width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        if (_assetMetaMap.value[uniqueKey] != null) return
        _assetMetaMap.value = _assetMetaMap.value + (uniqueKey to "${width} × ${height}")
    }

    fun resolveAssetMeta(asset: HistoryAssetItem) {
        val key = asset.uniqueKey
        if (_assetMetaMap.value.containsKey(key) || !resolvingMetaKeys.add(key)) return

        viewModelScope.launch {
            val label = when (asset.kind) {
                AssetKind.TEXT -> {
                    val bytes = api.fetchContentLength(asset.url)
                    if (bytes != null) formatByteSize(bytes) else tr("文本文件", "Text")
                }
                AssetKind.AUDIO -> {
                    val durMs = extractMediaDurationMs(asset.url)
                    if (durMs != null) formatDuration(durMs) else tr("音频", "Audio")
                }
                AssetKind.VIDEO -> {
                    val thumbKey = "${key}_${asset.timestamp}".hashCode()
                    val thumbFile = File(getApplication<Application>().cacheDir, "vthumb_${thumbKey}.jpg")
                    if (thumbFile.exists() && thumbFile.length() > 0) {
                        _videoThumbMap.value = _videoThumbMap.value + (key to thumbFile.absolutePath)
                    }
                    val dim = extractVideoDimensionsAndThumb(asset.url, if (thumbFile.exists()) null else thumbFile)
                    if (thumbFile.exists() && thumbFile.length() > 0) {
                        _videoThumbMap.value = _videoThumbMap.value + (key to thumbFile.absolutePath)
                    }
                    dim ?: tr("视频", "Video")
                }
                AssetKind.IMAGE -> {
                    val nodeMeta = api.getNodeAssetMeta(
                        filename = asset.filename,
                        dir = asset.type,
                        subfolder = asset.subfolder
                    ).getOrNull()
                    val w = nodeMeta?.get("width")?.jsonPrimitive?.intOrNull
                    val h = nodeMeta?.get("height")?.jsonPrimitive?.intOrNull
                    if (w != null && h != null && w > 0 && h > 0) {
                        "$w × $h"
                    } else {
                        extractImageDimensions(asset.url) ?: ""
                    }
                }
            }
            if (label.isNotBlank()) {
                _assetMetaMap.value = _assetMetaMap.value + (key to label)
            }
        }
    }

    private suspend fun extractImageDimensions(url: String): String? = withContext(Dispatchers.IO) {
        if (url.isBlank()) return@withContext null
        runCatching {
            val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
            conn.connectTimeout = 5000
            conn.readTimeout = 8000
            conn.inputStream.use { stream ->
                val opts = android.graphics.BitmapFactory.Options().apply {
                    inJustDecodeBounds = true
                }
                android.graphics.BitmapFactory.decodeStream(stream, null, opts)
                if (opts.outWidth > 0 && opts.outHeight > 0) "${opts.outWidth} × ${opts.outHeight}" else null
            }
        }.getOrNull()
    }

    private suspend fun extractMediaDurationMs(url: String): Long? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(url, emptyMap())
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        } catch (e: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private suspend fun extractVideoDimensionsAndThumb(url: String, thumbOut: File?): String? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(url, emptyMap())
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
            if (thumbOut != null) {
                val frame = retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (frame != null) {
                    val maxEdge = 480
                    val scaled = if (frame.width > maxEdge || frame.height > maxEdge) {
                        val ratio = maxEdge.toFloat() / maxOf(frame.width, frame.height)
                        Bitmap.createScaledBitmap(
                            frame,
                            (frame.width * ratio).toInt().coerceAtLeast(1),
                            (frame.height * ratio).toInt().coerceAtLeast(1),
                            true
                        )
                    } else frame
                    FileOutputStream(thumbOut).use { out ->
                        scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
                    }
                    if (scaled != frame) scaled.recycle()
                    frame.recycle()
                }
            }
            if (!w.isNullOrBlank() && !h.isNullOrBlank()) "$w × $h" else null
        } catch (e: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun formatByteSize(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> String.format(Locale.getDefault(), "%.1f KB", bytes / 1024.0)
        else -> String.format(Locale.getDefault(), "%.1f MB", bytes / (1024.0 * 1024.0))
    }

    private fun formatDuration(ms: Long): String {
        val totalSec = (ms / 1000).toInt().coerceAtLeast(0)
        val min = totalSec / 60
        val sec = totalSec % 60
        return String.format(Locale.getDefault(), "%02d:%02d", min, sec)
    }

    private fun refreshCompletedTaskUrls() {
        val current = _completedTasks.value
        if (current.isEmpty()) return
        val assetMap = _assets.value.associateBy { "${it.type}|${it.subfolder}|${it.filename}" }
        _completedTasks.value = current.map { task ->
            if (task.outputs.isEmpty()) task
            else task.copy(
                outputs = task.outputs.map { out ->
                    val matched = assetMap["${out.type}|${out.subfolder}|${out.filename}"]
                    if (matched != null) {
                        out.copy(url = matched.url, thumbnailUrl = matched.thumbnailUrl, timestamp = matched.timestamp)
                    } else {
                        val ver = out.timestamp.takeIf { it > 0L }
                        val newUrl = api.getOutputUrl(out.filename, out.subfolder, out.type, version = ver)
                        val newThumb = if (out.kind == AssetKind.IMAGE) {
                            api.getOutputUrl(out.filename, out.subfolder, out.type, preview = "webp;75", version = ver)
                        } else newUrl
                        out.copy(url = newUrl, thumbnailUrl = newThumb)
                    }
                }
            )
        }
    }

    private fun parseHistoryOutputs(historyObj: JsonObject): List<HistoryAssetItem> {
        val list = mutableListOf<HistoryAssetItem>()
        val seenFiles = mutableSetOf<String>()
        historyObj.entries.forEach { (promptId, entryEl) ->
            val entryObj = entryEl as? JsonObject ?: return@forEach
            val outputsObj = entryObj["outputs"]?.jsonObject ?: return@forEach
            val promptTuple = entryObj["prompt"] as? JsonArray
            val promptGraph = promptTuple?.getOrNull(2) as? JsonObject
            val historyTimestamp = extractHistoryTimestamp(entryObj) ?: 0L

            outputsObj.values.forEach { nodeOutEl ->
                val nodeOut = nodeOutEl as? JsonObject ?: return@forEach
                val mediaArrays = listOfNotNull(
                    nodeOut["images"] as? JsonArray,
                    nodeOut["gifs"] as? JsonArray,
                    nodeOut["videos"] as? JsonArray,
                    nodeOut["audio"] as? JsonArray,
                    nodeOut["files"] as? JsonArray
                )
                mediaArrays.forEach { arr ->
                    arr.forEach { itemEl ->
                        val itemObj = itemEl as? JsonObject ?: return@forEach
                        val type = itemObj["type"]?.jsonPrimitive?.content ?: "output"
                        if (type != "output") return@forEach
                        val rawFilename = (itemObj["filename"]?.jsonPrimitive?.content ?: return@forEach).replace('\\', '/')
                        val rawSubfolder = (itemObj["subfolder"]?.jsonPrimitive?.content ?: "").replace('\\', '/').trim('/')
                        val fileDir = rawFilename.substringBeforeLast('/', "")
                        val filename = rawFilename.substringAfterLast('/')
                        val subfolder = listOf(rawSubfolder, fileDir).filter { it.isNotBlank() }.joinToString("/")
                        val dedupKey = "$subfolder/$filename"
                        if (!seenFiles.add(dedupKey)) return@forEach
                        val kind = classifyAssetKind(filename) ?: return@forEach
                        val isVideo = kind == AssetKind.VIDEO
                        val versionTs = if (historyTimestamp > 0L) historyTimestamp else System.currentTimeMillis()
                        val matchedAsset = _assets.value.find {
                            it.filename == filename && it.subfolder == subfolder && it.type == type
                        }
                        val fullUrl = matchedAsset?.url ?: api.getOutputUrl(filename, subfolder, type, version = versionTs)
                        val thumbUrl = matchedAsset?.thumbnailUrl ?: if (kind == AssetKind.IMAGE) {
                            api.getOutputUrl(filename, subfolder, type, preview = "webp;75", version = versionTs)
                        } else fullUrl
                        list.add(
                            HistoryAssetItem(
                                promptId = promptId,
                                filename = filename,
                                subfolder = subfolder,
                                type = type,
                                isVideo = isVideo,
                                kind = kind,
                                url = fullUrl,
                                thumbnailUrl = thumbUrl,
                                timestamp = matchedAsset?.timestamp ?: versionTs,
                                workflowPrompt = promptGraph
                            )
                        )
                    }
                }
            }
        }
        return list.sortedByDescending { it.timestamp }
    }

    private fun parseServerAssets(assetsObj: JsonObject): List<HistoryAssetItem> {
        val arr = assetsObj["assets"] as? JsonArray ?: return emptyList()
        arr.firstOrNull()?.let { Log.d(TAG, "Sample server asset: $it") }
        return arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val id = obj["id"]?.jsonPrimitive?.contentOrNull
            val rawName = (obj["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null).replace('\\', '/')
            val nameSubfolder = rawName.substringBeforeLast('/', "").trim('/')
            val explicitSubfolder = obj["subfolder"]?.jsonPrimitive?.contentOrNull?.trim('/') ?: ""
            val metaSubfolder = obj["user_metadata"]?.jsonObject?.get("subfolder")?.jsonPrimitive?.contentOrNull?.trim('/') ?: ""
            if (nameSubfolder.isNotBlank() || explicitSubfolder.isNotBlank() || metaSubfolder.isNotBlank()) {
                return@mapNotNull null
            }
            val subfolder = ""
            val filename = rawName.substringAfterLast('/')
            val mime = obj["mime_type"]?.jsonPrimitive?.content?.lowercase() ?: ""
            val kind = classifyAssetKind(filename, mime) ?: return@mapNotNull null
            val promptId = obj["prompt_id"]?.jsonPrimitive?.content ?: (id ?: rawName)
            val createdAtMs = parseTimestampMs(obj["created_at"])
                ?: parseTimestampMs(obj["updated_at"])
                ?: parseTimestampMs(obj["last_access_time"])
                ?: 0L
            val viewUrl = api.getOutputUrl(filename, subfolder, "output")
            val thumbUrl = if (kind == AssetKind.IMAGE) {
                api.getOutputUrl(filename, subfolder, "output", preview = "webp;75")
            } else viewUrl
            HistoryAssetItem(
                promptId = promptId,
                assetId = id,
                filename = filename,
                subfolder = subfolder,
                type = "output",
                isVideo = kind == AssetKind.VIDEO,
                kind = kind,
                url = viewUrl,
                thumbnailUrl = thumbUrl,
                timestamp = createdAtMs
            )
        }
    }

    private fun classifyAssetKind(filename: String, mimeType: String = ""): AssetKind? {
        val lower = filename.lowercase()
        val mime = mimeType.lowercase()
        return when {
            mime.startsWith("video/") || lower.endsWith(".mp4") || lower.endsWith(".webm") ||
                lower.endsWith(".mov") || lower.endsWith(".mkv") || lower.endsWith(".avi") -> AssetKind.VIDEO
            mime.startsWith("audio/") || lower.endsWith(".mp3") || lower.endsWith(".wav") ||
                lower.endsWith(".flac") || lower.endsWith(".ogg") || lower.endsWith(".m4a") -> AssetKind.AUDIO
            mime.startsWith("text/") || lower.endsWith(".txt") || lower.endsWith(".json") ||
                lower.endsWith(".csv") || lower.endsWith(".md") -> AssetKind.TEXT
            mime.startsWith("image/") || lower.endsWith(".png") || lower.endsWith(".jpg") ||
                lower.endsWith(".jpeg") || lower.endsWith(".webp") || lower.endsWith(".gif") ||
                lower.endsWith(".bmp") || lower.endsWith(".avif") -> AssetKind.IMAGE
            else -> null
        }
    }

    private fun extractHistoryTimestamp(entryObj: JsonObject): Long? {
        val messages = entryObj["status"]?.jsonObject?.get("messages") as? JsonArray ?: return null
        var latest: Long? = null
        messages.forEach { msgEl ->
            val msgPair = msgEl as? JsonArray ?: return@forEach
            val payload = msgPair.getOrNull(1) as? JsonObject ?: return@forEach
            val ts = parseTimestampMs(payload["timestamp"])
            if (ts != null && (latest == null || ts > latest!!)) {
                latest = ts
            }
        }
        return latest
    }

    private fun parseTimestampMs(el: JsonElement?): Long? {
        val prim = el as? JsonPrimitive ?: return null
        val num = prim.doubleOrNull
        if (num != null) {
            // ComfyUI 有的时间戳是秒级浮点数，有的是毫秒级整数
            return if (num < 10_000_000_000.0) (num * 1000.0).toLong() else num.toLong()
        }
        val raw = prim.contentOrNull?.trim()?.takeIf { it.isNotBlank() } ?: return null
        return runCatching { Instant.parse(raw).toEpochMilli() }.getOrNull()
            ?: runCatching { OffsetDateTime.parse(raw).toInstant().toEpochMilli() }.getOrNull()
            ?: runCatching { LocalDateTime.parse(raw).toInstant(ZoneOffset.UTC).toEpochMilli() }.getOrNull()
    }

    /**
     * 将资产图下载并上传到 /upload/image 后，自动跳转到对应 i2i / i2v 工作流
     */
    fun relayAssetToCategory(asset: HistoryAssetItem, targetCategory: WorkflowCategory, onReady: () -> Unit) {
        val targetWf = _workflows.value.firstOrNull { it.category == targetCategory }
        if (targetWf == null) {
            showToast(tr("未找到 ${targetCategory.label} 工作流 (需 mobile-${targetCategory.code}-* 前缀)", "No ${targetCategory.label} workflow found (needs mobile-${targetCategory.code}-* prefix)"))
            return
        }
        viewModelScope.launch {
            showToast(tr("正在导入参考图到 ${targetWf.displayName}...", "Importing image to ${targetWf.displayName}..."))
            val bytes = api.downloadFile(asset.url)
            if (bytes == null) {
                showToast(tr("读取原图失败", "Failed to read image"))
                return@launch
            }
            val tempFile = withContext(Dispatchers.IO) {
                File(getApplication<Application>().cacheDir, "relay_${System.currentTimeMillis()}_${asset.filename}").apply {
                    FileOutputStream(this).use { it.write(bytes) }
                }
            }
            try {
                val uploadRes = api.uploadMediaFile(tempFile, if (asset.isVideo) "video/mp4" else "image/png")
                uploadRes.fold(
                    onSuccess = { uploadedName ->
                        openWorkflow(targetWf, prefillImageName = uploadedName)
                        onReady()
                    },
                    onFailure = { e -> showToast(tr("导入失败: ${e.message}", "Import failed: ${e.message}")) }
                )
            } finally {
                tempFile.delete()
            }
        }
    }

    fun togglePauseDownload() {
        _isDownloadPaused.value = !_isDownloadPaused.value
    }

    fun cancelDownload() {
        downloadCancelled = true
        _isDownloadPaused.value = false
        downloadJob?.cancel()
        downloadJob = null
        _downloadProgress.value = null
        _downloadingFilename.value = null
        showToast(tr("已取消保存", "Save cancelled"))
    }

    fun saveAssetToGallery(asset: HistoryAssetItem) {
        downloadJob?.cancel()
        downloadCancelled = false
        _isDownloadPaused.value = false
        downloadJob = viewModelScope.launch {
            val cachedBytes = if (asset.kind == AssetKind.IMAGE) {
                withContext(Dispatchers.IO) {
                    runCatching {
                        coil.Coil.imageLoader(getApplication()).diskCache
                            ?.openSnapshot(asset.url)
                            ?.use { snap -> snap.data.toFile().readBytes() }
                    }.getOrNull()
                }
            } else null

            val bytes = if (cachedBytes != null) {
                cachedBytes
            } else {
                _downloadingFilename.value = asset.filename
                _downloadProgress.value = 0f
                try {
                    var result = api.downloadFileWithProgress(
                        url = asset.url,
                        isPaused = { _isDownloadPaused.value },
                        isCancelled = { downloadCancelled },
                        onProgress = { p -> _downloadProgress.value = p }
                    )
                    if (result == null && !downloadCancelled) {
                        kotlinx.coroutines.delay(600)
                        if (!downloadCancelled) {
                            result = api.downloadFileWithProgress(
                                url = asset.url,
                                isPaused = { _isDownloadPaused.value },
                                isCancelled = { downloadCancelled },
                                onProgress = { p -> _downloadProgress.value = p }
                            )
                        }
                    }
                    result
                } finally {
                    _downloadProgress.value = null
                    _downloadingFilename.value = null
                    _isDownloadPaused.value = false
                }
            }
            if (downloadCancelled) return@launch
            if (bytes == null) {
                showToast(tr("下载失败", "Download failed"))
                return@launch
            }
            val saved = withContext(Dispatchers.IO) {
                try {
                    val resolver = getApplication<Application>().contentResolver
                    val collection = if (asset.isVideo) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                        else MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                    } else {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                        else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                    }
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, asset.filename)
                        put(MediaStore.MediaColumns.MIME_TYPE, if (asset.isVideo) "video/mp4" else "image/png")
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            put(
                                MediaStore.MediaColumns.RELATIVE_PATH,
                                if (asset.isVideo) Environment.DIRECTORY_MOVIES + "/ComfyUI"
                                else Environment.DIRECTORY_PICTURES + "/ComfyUI"
                            )
                        }
                    }
                    val uri = resolver.insert(collection, values) ?: return@withContext false
                    resolver.openOutputStream(uri)?.use { it.write(bytes) }
                    true
                } catch (e: Exception) {
                    Log.e(TAG, "saveAssetToGallery error", e)
                    false
                }
            }
            showToast(if (saved) tr("已保存到相册", "Saved to gallery") else tr("保存失败", "Save failed"))
        }
    }
}

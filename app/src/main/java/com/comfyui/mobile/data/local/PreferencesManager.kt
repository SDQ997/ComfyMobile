package com.comfyui.mobile.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import com.comfyui.mobile.data.models.AiConfig
import com.comfyui.mobile.data.models.CacheConfig
import com.comfyui.mobile.data.models.ConnectionConfig
import com.comfyui.mobile.data.models.PromptPreset
import com.comfyui.mobile.data.models.PromptSkill
import com.comfyui.mobile.ui.i18n.AppLanguage

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "comfyui_settings")

class PreferencesManager(private val context: Context) {

    companion object {
        private val KEY_CURRENT_CONNECTION = stringPreferencesKey("current_connection")
        private val KEY_CONNECTION_LIST = stringPreferencesKey("connection_list")
        private val KEY_DARK_MODE = booleanPreferencesKey("dark_mode")
        private val KEY_AUTO_CONNECT = booleanPreferencesKey("auto_connect")
        private val KEY_TASK_STATE = stringPreferencesKey("task_state")
        private val KEY_IMAGE_HISTORY = stringPreferencesKey("image_history")
        private val KEY_VIDEO_HISTORY = stringPreferencesKey("video_history")
        private val KEY_WORKFLOW_DIR = stringPreferencesKey("workflow_dir")
        private val KEY_PROMPT_PRESETS = stringPreferencesKey("prompt_presets")
        private val KEY_TASK_HISTORY = stringPreferencesKey("task_history_records")
        private val KEY_DELETED_ASSETS = stringPreferencesKey("deleted_asset_keys")
        private val KEY_URL_HISTORY = stringPreferencesKey("url_history")
        private val KEY_NODE_URL_HISTORY = stringPreferencesKey("node_url_history")
        private val KEY_DIR_HISTORY = stringPreferencesKey("dir_history")
        private val KEY_AUTO_CLEANUP = booleanPreferencesKey("auto_cleanup_before_task")
        private val KEY_NSFW_MODE = booleanPreferencesKey("nsfw_mode")
        private val KEY_FULL_DURATION_FORMAT = booleanPreferencesKey("full_duration_format")
        private val KEY_HIDDEN_ASSETS = stringPreferencesKey("hidden_asset_keys")
        private val KEY_NSFW_ASSETS = stringPreferencesKey("nsfw_asset_keys")
        private val KEY_CLEARED_TASK_IDS = stringPreferencesKey("cleared_task_ids")
        private val KEY_UPLOADED_HASHES = stringPreferencesKey("uploaded_file_hashes")
        private val KEY_AI_CONFIG = stringPreferencesKey("ai_config")
        private val KEY_AI_CONFIGS = stringPreferencesKey("ai_configs_list")
        private val KEY_ACTIVE_AI_ID = stringPreferencesKey("active_ai_config_id")
        private val KEY_PROMPT_SKILLS = stringPreferencesKey("prompt_skills")
        private val KEY_WORKFLOW_SKILL_MAP = stringPreferencesKey("workflow_skill_map")
        private val KEY_NODE_PORT = intPreferencesKey("node_port")
        private val KEY_NODE_URL = stringPreferencesKey("node_url")
        private val KEY_ACCESS_TOKEN = stringPreferencesKey("access_token")
        private val KEY_CACHE_CONFIG = stringPreferencesKey("cache_config")
        private val KEY_WORKFLOW_DRAFTS = stringPreferencesKey("workflow_drafts_json")
        private val KEY_PENDING_PROMPTS = stringPreferencesKey("pending_prompts_json")
        private val KEY_LORA_SEARCH_HISTORY = stringPreferencesKey("lora_search_history")
        private val KEY_APP_LANGUAGE = stringPreferencesKey("app_language")

        val DEFAULT_PRESETS = listOf(
            PromptPreset("p1", "画质增强", "masterpiece, best quality, 8k, ultra detailed"),
            PromptPreset("p2", "电影光影", "cinematic lighting, dramatic shadows, depth of field"),
            PromptPreset("p3", "日系动漫", "anime style, vibrant colors, clean lineart"),
            PromptPreset("p4", "通用负面", "blurry, lowres, watermark, bad anatomy, extra fingers")
        )

        val DEFAULT_SKILLS = listOf(
            PromptSkill(
                id = "default_general_skill",
                name = "通用视觉润色",
                content = "将用户的简短描述扩展为结构清晰的视觉提示词：\n" +
                    "1. 主体描述：明确人物/物体特征、服饰、表情、姿态或动作。\n" +
                    "2. 场景与环境：补充背景细节、时间段、天气或空间层次。\n" +
                    "3. 光影与色彩：补充自然光/电影光/霓虹光等光源方向与色调氛围。\n" +
                    "4. 构图与画质：补充景别（特写/中景/广角）、镜头感与真实质感描述；若是视频描述则额外补充主体动态与镜头运动（推/拉/摇/跟）。\n" +
                    "输出与用户输入相同的语言，保持精炼自然，不堆砌无意义词汇。"
            )
        )

        private val json = Json { ignoreUnknownKeys = true }
    }

    /** 伴生 Node 资产服务地址（留空则默认复用 ComfyUI 主机） */
    val nodeUrl: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_NODE_URL] ?: ""
    }

    suspend fun setNodeUrl(url: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_NODE_URL] = url.trim().trimEnd('/')
        }
    }

    /** 伴生 Node 资产服务端口（默认 18189，避开 ComfyUI 8188 顺延端口） */
    val nodePort: Flow<Int> = context.dataStore.data.map { prefs ->
        (prefs[KEY_NODE_PORT] ?: 18189).coerceIn(1, 65535)
    }

    suspend fun setNodePort(port: Int) {
        val safe = port.coerceIn(1, 65535)
        context.dataStore.edit { prefs ->
            prefs[KEY_NODE_PORT] = safe
        }
    }

    /** 缓存管理配置（图片/视频缓存开关与容量上限） */
    val cacheConfig: Flow<CacheConfig> = context.dataStore.data.map { prefs ->
        prefs[KEY_CACHE_CONFIG]?.let { raw ->
            runCatching { json.decodeFromString<CacheConfig>(raw) }.getOrNull()
        } ?: CacheConfig()
    }

    suspend fun saveCacheConfig(config: CacheConfig) {
        context.dataStore.edit { prefs ->
            prefs[KEY_CACHE_CONFIG] = json.encodeToString(config)
        }
    }

    suspend fun clearUploadedFileHashes() {
        context.dataStore.edit { prefs ->
            prefs.remove(KEY_UPLOADED_HASHES)
        }
    }

    /** 当前选中的连接配置 */
    val currentConnection: Flow<ConnectionConfig?> = context.dataStore.data.map { prefs ->
        prefs[KEY_CURRENT_CONNECTION]?.let {
            try { json.decodeFromString<ConnectionConfig>(it) }
            catch (e: Exception) { null }
        }
    }

    suspend fun saveCurrentConnection(config: ConnectionConfig) {
        context.dataStore.edit { prefs ->
            prefs[KEY_CURRENT_CONNECTION] = json.encodeToString(config)
        }
    }

    /** 连接列表 */
    val connectionList: Flow<List<ConnectionConfig>> = context.dataStore.data.map { prefs ->
        prefs[KEY_CONNECTION_LIST]?.let {
            try { json.decodeFromString<List<ConnectionConfig>>(it) }
            catch (e: Exception) { emptyList() }
        } ?: emptyList()
    }

    suspend fun saveConnectionList(list: List<ConnectionConfig>) {
        context.dataStore.edit { prefs ->
            prefs[KEY_CONNECTION_LIST] = json.encodeToString(list)
        }
    }

    /** 深色模式 */
    val darkMode: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_DARK_MODE] ?: false
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[KEY_DARK_MODE] = enabled
        }
    }

    /** 自动连接 */
    val autoConnect: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_AUTO_CONNECT] ?: false
    }

    suspend fun setAutoConnect(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[KEY_AUTO_CONNECT] = enabled
        }
    }

    /** 任务状态持久化 */
    val taskState: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[KEY_TASK_STATE]
    }

    suspend fun saveTaskState(stateJson: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_TASK_STATE] = stateJson
        }
    }

    suspend fun clearTaskState() {
        context.dataStore.edit { prefs ->
            prefs.remove(KEY_TASK_STATE)
        }
    }

    /** 图片上传历史记录 */
    val imageHistory: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[KEY_IMAGE_HISTORY]
    }

    suspend fun saveImageHistory(historyJson: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_IMAGE_HISTORY] = historyJson
        }
    }

    suspend fun clearImageHistory() {
        context.dataStore.edit { prefs ->
            prefs.remove(KEY_IMAGE_HISTORY)
        }
    }

    /** 视频上传历史记录 */
    val videoHistory: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[KEY_VIDEO_HISTORY]
    }

    suspend fun saveVideoHistory(historyJson: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_VIDEO_HISTORY] = historyJson
        }
    }

    suspend fun getVideoHistory(): String {
        return context.dataStore.data.first()[KEY_VIDEO_HISTORY] ?: ""
    }

    suspend fun clearVideoHistory() {
        context.dataStore.edit { prefs ->
            prefs.remove(KEY_VIDEO_HISTORY)
        }
    }

    /** 远程工作流目录（默认 apiWorkFlows） */
    val workflowDir: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_WORKFLOW_DIR] ?: "apiWorkFlows"
    }

    suspend fun saveWorkflowDir(dir: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_WORKFLOW_DIR] = dir.trim().trim('/')
        }
    }

    /** 预留提示词模板 */
    val promptPresets: Flow<List<PromptPreset>> = context.dataStore.data.map { prefs ->
        prefs[KEY_PROMPT_PRESETS]?.let { raw ->
            try { json.decodeFromString<List<PromptPreset>>(raw) }
            catch (e: Exception) { DEFAULT_PRESETS }
        } ?: DEFAULT_PRESETS
    }

    suspend fun savePromptPresets(list: List<PromptPreset>) {
        context.dataStore.edit { prefs ->
            prefs[KEY_PROMPT_PRESETS] = json.encodeToString(list)
        }
    }

    /** 任务历史与日志持久化 */
    val taskHistoryJson: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[KEY_TASK_HISTORY]
    }

    suspend fun saveTaskHistoryJson(rawJson: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_TASK_HISTORY] = rawJson
        }
    }

    /** 运行中/排队中任务的元数据持久化（防切后台进程被杀后丢失 NSFW 标记与重新生成参数） */
    val pendingPromptsJson: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[KEY_PENDING_PROMPTS]
    }

    suspend fun savePendingPromptsJson(rawJson: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_PENDING_PROMPTS] = rawJson
        }
    }

    /** 工作流暂存参数持久化 */
    val workflowDraftsJson: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[KEY_WORKFLOW_DRAFTS]
    }

    suspend fun saveWorkflowDraftsJson(rawJson: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_WORKFLOW_DRAFTS] = rawJson
        }
    }

    suspend fun clearTaskHistoryJson() {
        context.dataStore.edit { prefs ->
            prefs.remove(KEY_TASK_HISTORY)
        }
    }

    /** 客户端已删除资产过滤集合 */
    val deletedAssetKeys: Flow<Set<String>> = context.dataStore.data.map { prefs ->
        prefs[KEY_DELETED_ASSETS]?.let { raw ->
            try { json.decodeFromString<Set<String>>(raw) }
            catch (e: Exception) { emptySet() }
        } ?: emptySet()
    }

    /** 资产单条隐藏集合（眼睛图标控制） */
    val hiddenAssetKeys: Flow<Set<String>> = context.dataStore.data.map { prefs ->
        prefs[KEY_HIDDEN_ASSETS]?.let { raw ->
            runCatching { json.decodeFromString<Set<String>>(raw) }.getOrNull()
        } ?: emptySet()
    }

    /** 资产 NSFW 标记集合（与隐藏状态解耦，仅受生成标记与手动“标记/取消 NSFW”影响） */
    val nsfwAssetKeys: Flow<Set<String>> = context.dataStore.data.map { prefs ->
        prefs[KEY_NSFW_ASSETS]?.let { raw ->
            runCatching { json.decodeFromString<Set<String>>(raw) }.getOrNull()
        } ?: emptySet()
    }

    suspend fun addHiddenAssetKeys(keys: Collection<String>) {
        if (keys.isEmpty()) return
        context.dataStore.edit { prefs ->
            val cur = prefs[KEY_HIDDEN_ASSETS]?.let { raw ->
                runCatching { json.decodeFromString<Set<String>>(raw) }.getOrNull()
            } ?: emptySet()
            prefs[KEY_HIDDEN_ASSETS] = json.encodeToString(cur + keys)
        }
    }

    suspend fun toggleHiddenAssetKey(primaryKey: String, legacyKey: String? = null) {
        context.dataStore.edit { prefs ->
            val cur = prefs[KEY_HIDDEN_ASSETS]?.let { raw ->
                runCatching { json.decodeFromString<Set<String>>(raw) }.getOrNull()
            } ?: emptySet()
            val isHidden = primaryKey in cur || (legacyKey != null && legacyKey in cur)
            val updated = if (isHidden) {
                cur - primaryKey - setOfNotNull(legacyKey)
            } else {
                cur + primaryKey
            }
            prefs[KEY_HIDDEN_ASSETS] = json.encodeToString(updated)
        }
    }

    /** 标记为 NSFW 资产，同时默认加入隐藏集合 */
    suspend fun addNsfwAssetKeys(keys: Collection<String>) {
        if (keys.isEmpty()) return
        context.dataStore.edit { prefs ->
            val curNsfw = prefs[KEY_NSFW_ASSETS]?.let { raw ->
                runCatching { json.decodeFromString<Set<String>>(raw) }.getOrNull()
            } ?: emptySet()
            val curHidden = prefs[KEY_HIDDEN_ASSETS]?.let { raw ->
                runCatching { json.decodeFromString<Set<String>>(raw) }.getOrNull()
            } ?: emptySet()
            prefs[KEY_NSFW_ASSETS] = json.encodeToString(curNsfw + keys)
            prefs[KEY_HIDDEN_ASSETS] = json.encodeToString(curHidden + keys)
        }
    }

    /** 手动切换资产 NSFW 状态：标记时默认隐藏，取消时同步取消隐藏 */
    suspend fun toggleNsfwAssetKey(primaryKey: String, legacyKey: String? = null) {
        context.dataStore.edit { prefs ->
            val curNsfw = prefs[KEY_NSFW_ASSETS]?.let { raw ->
                runCatching { json.decodeFromString<Set<String>>(raw) }.getOrNull()
            } ?: emptySet()
            val curHidden = prefs[KEY_HIDDEN_ASSETS]?.let { raw ->
                runCatching { json.decodeFromString<Set<String>>(raw) }.getOrNull()
            } ?: emptySet()
            val isNsfw = primaryKey in curNsfw || (legacyKey != null && legacyKey in curNsfw)
            if (isNsfw) {
                val removeSet = setOfNotNull(primaryKey, legacyKey)
                prefs[KEY_NSFW_ASSETS] = json.encodeToString(curNsfw - removeSet)
                prefs[KEY_HIDDEN_ASSETS] = json.encodeToString(curHidden - removeSet)
            } else {
                prefs[KEY_NSFW_ASSETS] = json.encodeToString(curNsfw + primaryKey)
                prefs[KEY_HIDDEN_ASSETS] = json.encodeToString(curHidden + primaryKey)
            }
        }
    }

    /** 初始化/重置时将所有 NSFW 资产恢复为隐藏状态 */
    suspend fun hideAllNsfwAssets() {
        context.dataStore.edit { prefs ->
            val curNsfw = prefs[KEY_NSFW_ASSETS]?.let { raw ->
                runCatching { json.decodeFromString<Set<String>>(raw) }.getOrNull()
            } ?: emptySet()
            if (curNsfw.isEmpty()) return@edit
            val curHidden = prefs[KEY_HIDDEN_ASSETS]?.let { raw ->
                runCatching { json.decodeFromString<Set<String>>(raw) }.getOrNull()
            } ?: emptySet()
            prefs[KEY_HIDDEN_ASSETS] = json.encodeToString(curHidden + curNsfw)
        }
    }

    suspend fun addDeletedAssetKeys(keys: Collection<String>) {
        if (keys.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = prefs[KEY_DELETED_ASSETS]?.let { raw ->
                try { json.decodeFromString<Set<String>>(raw) }
                catch (e: Exception) { emptySet() }
            } ?: emptySet()
            prefs[KEY_DELETED_ASSETS] = json.encodeToString(current + keys)
        }
    }

    /** 服务器 URL 历史 */
    val urlHistory: Flow<List<String>> = context.dataStore.data.map { prefs ->
        prefs[KEY_URL_HISTORY]?.let { raw ->
            try { json.decodeFromString<List<String>>(raw) }
            catch (e: Exception) { emptyList() }
        } ?: emptyList()
    }

    suspend fun addUrlHistory(url: String) {
        if (url.isBlank()) return
        context.dataStore.edit { prefs ->
            val cur = prefs[KEY_URL_HISTORY]?.let {
                runCatching { json.decodeFromString<List<String>>(it) }.getOrNull()
            } ?: emptyList()
            val updated = (listOf(url) + cur.filterNot { it == url }).take(6)
            prefs[KEY_URL_HISTORY] = json.encodeToString(updated)
        }
    }

    suspend fun removeUrlHistory(url: String) {
        context.dataStore.edit { prefs ->
            val cur = prefs[KEY_URL_HISTORY]?.let {
                runCatching { json.decodeFromString<List<String>>(it) }.getOrNull()
            } ?: emptyList()
            prefs[KEY_URL_HISTORY] = json.encodeToString(cur.filterNot { it == url })
        }
    }

    /** LoRA 搜索记录 */
    val loraSearchHistory: Flow<List<String>> = context.dataStore.data.map { prefs ->
        prefs[KEY_LORA_SEARCH_HISTORY]?.let { raw ->
            runCatching { json.decodeFromString<List<String>>(raw) }.getOrNull()
        } ?: emptyList()
    }

    suspend fun addLoraSearchHistory(keyword: String) {
        val trimmed = keyword.trim()
        if (trimmed.isBlank()) return
        context.dataStore.edit { prefs ->
            val cur = prefs[KEY_LORA_SEARCH_HISTORY]?.let {
                runCatching { json.decodeFromString<List<String>>(it) }.getOrNull()
            } ?: emptyList()
            val updated = (listOf(trimmed) + cur.filterNot { it.equals(trimmed, ignoreCase = true) }).take(8)
            prefs[KEY_LORA_SEARCH_HISTORY] = json.encodeToString(updated)
        }
    }

    suspend fun removeLoraSearchHistory(keyword: String) {
        context.dataStore.edit { prefs ->
            val cur = prefs[KEY_LORA_SEARCH_HISTORY]?.let {
                runCatching { json.decodeFromString<List<String>>(it) }.getOrNull()
            } ?: emptyList()
            prefs[KEY_LORA_SEARCH_HISTORY] = json.encodeToString(cur.filterNot { it == keyword })
        }
    }

    /** Node 服务 URL 历史 */
    val nodeUrlHistory: Flow<List<String>> = context.dataStore.data.map { prefs ->
        prefs[KEY_NODE_URL_HISTORY]?.let { raw ->
            runCatching { json.decodeFromString<List<String>>(raw) }.getOrNull()
        } ?: emptyList()
    }

    suspend fun addNodeUrlHistory(url: String) {
        val cleaned = url.trim().trimEnd('/')
        if (cleaned.isBlank()) return
        context.dataStore.edit { prefs ->
            val cur = prefs[KEY_NODE_URL_HISTORY]?.let {
                runCatching { json.decodeFromString<List<String>>(it) }.getOrNull()
            } ?: emptyList()
            val updated = (listOf(cleaned) + cur.filterNot { it == cleaned }).take(8)
            prefs[KEY_NODE_URL_HISTORY] = json.encodeToString(updated)
        }
    }

    suspend fun removeNodeUrlHistory(url: String) {
        context.dataStore.edit { prefs ->
            val cur = prefs[KEY_NODE_URL_HISTORY]?.let {
                runCatching { json.decodeFromString<List<String>>(it) }.getOrNull()
            } ?: emptyList()
            prefs[KEY_NODE_URL_HISTORY] = json.encodeToString(cur.filterNot { it == url })
        }
    }

    /** 工作流目录历史 */
    val workflowDirHistory: Flow<List<String>> = context.dataStore.data.map { prefs ->
        prefs[KEY_DIR_HISTORY]?.let { raw ->
            try { json.decodeFromString<List<String>>(raw) }
            catch (e: Exception) { emptyList() }
        } ?: emptyList()
    }

    suspend fun addWorkflowDirHistory(dir: String) {
        if (dir.isBlank()) return
        context.dataStore.edit { prefs ->
            val cur = prefs[KEY_DIR_HISTORY]?.let {
                runCatching { json.decodeFromString<List<String>>(it) }.getOrNull()
            } ?: emptyList()
            val updated = (listOf(dir) + cur.filterNot { it == dir }).take(6)
            prefs[KEY_DIR_HISTORY] = json.encodeToString(updated)
        }
    }

    suspend fun removeWorkflowDirHistory(dir: String) {
        context.dataStore.edit { prefs ->
            val cur = prefs[KEY_DIR_HISTORY]?.let {
                runCatching { json.decodeFromString<List<String>>(it) }.getOrNull()
            } ?: emptyList()
            prefs[KEY_DIR_HISTORY] = json.encodeToString(cur.filterNot { it == dir })
        }
    }

    /** 执行任务前自动清理占用 */
    val autoCleanup: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_AUTO_CLEANUP] ?: false
    }

    suspend fun setAutoCleanup(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[KEY_AUTO_CLEANUP] = enabled
        }
    }

    /** NSFW 模式开关（默认关闭） */
    val nsfwMode: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_NSFW_MODE] ?: false
    }

    suspend fun setNsfwMode(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[KEY_NSFW_MODE] = enabled
        }
    }

    /** 全局访问密钥（用于 Node 服务与反代鉴权） */
    val accessToken: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_ACCESS_TOKEN] ?: ""
    }

    suspend fun setAccessToken(token: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_ACCESS_TOKEN] = token.trim()
        }
    }

    /** 耗时格式：false = 简单(秒)，true = 完整(时分秒) */
    val fullDurationFormat: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_FULL_DURATION_FORMAT] ?: false
    }

    suspend fun setFullDurationFormat(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[KEY_FULL_DURATION_FORMAT] = enabled
        }
    }

    /** 已清理的任务 ID 集合（防止刷新队列时从服务端 /history 重新拉回） */
    val clearedTaskIds: Flow<Set<String>> = context.dataStore.data.map { prefs ->
        prefs[KEY_CLEARED_TASK_IDS]?.let { raw ->
            try { json.decodeFromString<Set<String>>(raw) }
            catch (e: Exception) { emptySet() }
        } ?: emptySet()
    }

    suspend fun addClearedTaskIds(ids: Collection<String>) {
        if (ids.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = prefs[KEY_CLEARED_TASK_IDS]?.let { raw ->
                try { json.decodeFromString<Set<String>>(raw) }
                catch (e: Exception) { emptySet() }
            } ?: emptySet()
            prefs[KEY_CLEARED_TASK_IDS] = json.encodeToString(current + ids)
        }
    }

    /** 已上传文件 SHA-256 -> 服务端 input 文件名映射（避免重复上传） */
    suspend fun getUploadedFilenameByHash(sha256: String): String? {
        val raw = context.dataStore.data.first()[KEY_UPLOADED_HASHES] ?: return null
        val map = runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrNull() ?: return null
        return map[sha256]
    }

    suspend fun saveUploadedFileHash(sha256: String, serverFilename: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[KEY_UPLOADED_HASHES]?.let { raw ->
                runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrNull()
            } ?: emptyMap()
            val updated = (current + (sha256 to serverFilename)).entries.toList().takeLast(200).associate { it.key to it.value }
            prefs[KEY_UPLOADED_HASHES] = json.encodeToString(updated)
        }
    }

    /** 多 AI 润色配置列表（兼容旧版单条配置迁移） */
    val aiConfigs: Flow<List<AiConfig>> = context.dataStore.data.map { prefs ->
        val list = prefs[KEY_AI_CONFIGS]?.let { raw ->
            runCatching { json.decodeFromString<List<AiConfig>>(raw) }.getOrNull()
        }
        if (!list.isNullOrEmpty()) {
            list
        } else {
            val legacy = prefs[KEY_AI_CONFIG]?.let { raw ->
                runCatching { json.decodeFromString<AiConfig>(raw) }.getOrNull()
            } ?: AiConfig()
            listOf(legacy.copy(id = legacy.id.ifBlank { "default" }))
        }
    }

    val activeAiConfigId: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_ACTIVE_AI_ID] ?: "default"
    }

    /** 当前默认/激活的 AI 润色配置 */
    val aiConfig: Flow<AiConfig> = context.dataStore.data.map { prefs ->
        val list = prefs[KEY_AI_CONFIGS]?.let { raw ->
            runCatching { json.decodeFromString<List<AiConfig>>(raw) }.getOrNull()
        }?.takeIf { it.isNotEmpty() } ?: listOf(
            prefs[KEY_AI_CONFIG]?.let { raw ->
                runCatching { json.decodeFromString<AiConfig>(raw) }.getOrNull()
            } ?: AiConfig()
        )
        val activeId = prefs[KEY_ACTIVE_AI_ID] ?: "default"
        list.find { it.id == activeId } ?: list.first()
    }

    suspend fun saveAiConfigs(configs: List<AiConfig>, activeId: String? = null) {
        val safeList = configs.ifEmpty { listOf(AiConfig()) }
        context.dataStore.edit { prefs ->
            prefs[KEY_AI_CONFIGS] = json.encodeToString(safeList)
            if (activeId != null) {
                prefs[KEY_ACTIVE_AI_ID] = activeId
            }
            val currentActive = activeId ?: prefs[KEY_ACTIVE_AI_ID] ?: safeList.first().id
            val activeCfg = safeList.find { it.id == currentActive } ?: safeList.first()
            prefs[KEY_AI_CONFIG] = json.encodeToString(activeCfg)
        }
    }

    suspend fun setActiveAiConfigId(id: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_ACTIVE_AI_ID] = id
        }
    }

    suspend fun saveAiConfig(config: AiConfig) {
        context.dataStore.edit { prefs ->
            prefs[KEY_AI_CONFIG] = json.encodeToString(config)
        }
    }

    /** 应用语言设置（默认简体中文） */
    val appLanguage: Flow<AppLanguage> = context.dataStore.data.map { prefs ->
        AppLanguage.fromCode(prefs[KEY_APP_LANGUAGE])
    }

    suspend fun setAppLanguage(lang: AppLanguage) {
        context.dataStore.edit { prefs ->
            prefs[KEY_APP_LANGUAGE] = lang.code
        }
    }

    /** Skill 列表 */
    val promptSkills: Flow<List<PromptSkill>> = context.dataStore.data.map { prefs ->
        prefs[KEY_PROMPT_SKILLS]?.let { raw ->
            runCatching { json.decodeFromString<List<PromptSkill>>(raw) }.getOrNull()
        } ?: DEFAULT_SKILLS
    }

    suspend fun savePromptSkills(skills: List<PromptSkill>) {
        context.dataStore.edit { prefs ->
            prefs[KEY_PROMPT_SKILLS] = json.encodeToString(skills)
        }
    }

    /** 工作流文件名 -> 绑定的 Skill ID */
    val workflowSkillMap: Flow<Map<String, String>> = context.dataStore.data.map { prefs ->
        prefs[KEY_WORKFLOW_SKILL_MAP]?.let { raw ->
            runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrNull()
        } ?: emptyMap()
    }

    suspend fun setWorkflowSkill(workflowFilename: String, skillId: String?) {
        context.dataStore.edit { prefs ->
            val current = prefs[KEY_WORKFLOW_SKILL_MAP]?.let { raw ->
                runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrNull()
            } ?: emptyMap()
            val updated = if (skillId == null) current - workflowFilename else current + (workflowFilename to skillId)
            prefs[KEY_WORKFLOW_SKILL_MAP] = json.encodeToString(updated)
        }
    }
}

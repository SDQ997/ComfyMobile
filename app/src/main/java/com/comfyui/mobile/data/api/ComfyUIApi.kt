package com.comfyui.mobile.data.api

import android.util.Log
import com.comfyui.mobile.data.models.SubmitWorkflowRequest
import com.comfyui.mobile.data.models.SubmitWorkflowResponse
import com.comfyui.mobile.data.models.WebSocketMessage
import com.comfyui.mobile.ui.i18n.AppI18n.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.Dns
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.logging.HttpLoggingInterceptor
import java.io.File
import java.io.IOException
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.TimeUnit

class ComfyUIApi(val clientId: String = UUID.randomUUID().toString()) {
    companion object {
        private const val TAG = "ComfyUI_API"

        /** 双栈 DNS：优先尝试 IPv6（AAAA），不可达时快速回退 IPv4（A），避免 CGNAT/无公网 IPv4 卡死超时 */
        val dualStackDns = object : Dns {
            override fun lookup(hostname: String): List<java.net.InetAddress> {
                val addresses = Dns.SYSTEM.lookup(hostname)
                val ipv6 = addresses.filterIsInstance<Inet6Address>()
                val ipv4 = addresses.filterIsInstance<Inet4Address>()
                return if (ipv6.isNotEmpty() && ipv4.isNotEmpty()) ipv6 + ipv4 else addresses
            }
        }
    }
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Volatile
    private var accessToken: String = ""

    fun setAccessToken(token: String) {
        accessToken = token.trim()
    }

    fun getAccessToken(): String = accessToken

    fun getAuthHeaders(): Map<String, String> {
        val raw = accessToken.trim()
        if (raw.isBlank()) return emptyMap()
        fun isHttpHeaderSafe(s: String): Boolean = s.all { ch -> ch == '\t' || ch.code in 0x20..0x7E }
        val sepIdx = raw.indexOfFirst { it == ':' || it == ';' || it == '：' || it == '；' }
        return if (sepIdx > 0 && sepIdx < raw.lastIndex) {
            val user = raw.substring(0, sepIdx).trim()
            val pass = raw.substring(sepIdx + 1).trim()
            val encoded = android.util.Base64.encodeToString(
                "$user:$pass".toByteArray(Charsets.UTF_8),
                android.util.Base64.NO_WRAP
            )
            val normalizedToken = "$user;$pass"
            buildMap {
                put("Authorization", "Basic $encoded")
                if (isHttpHeaderSafe(normalizedToken)) put("X-Access-Token", normalizedToken)
            }
        } else {
            if (!isHttpHeaderSafe(raw)) return emptyMap()
            mapOf(
                "Authorization" to "Bearer $raw",
                "X-Access-Token" to raw
            )
        }
    }

    private val okHttpClient = OkHttpClient.Builder()
        .dns(dualStackDns)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val headers = getAuthHeaders()
            val req = if (headers.isNotEmpty()) {
                val b = chain.request().newBuilder()
                headers.forEach { (k, v) -> b.header(k, v) }
                b.build()
            } else {
                chain.request()
            }
            chain.proceed(req)
        }
        .addInterceptor(HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC })
        .build()

    private var webSocket: WebSocket? = null
    private var baseUrl: String = ""
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val _wsMessages = MutableSharedFlow<WebSocketMessage>(replay = 0, extraBufferCapacity = 64)
    val wsMessages: SharedFlow<WebSocketMessage> = _wsMessages.asSharedFlow()

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private var cachedObjectInfo: JsonObject? = null

    fun setBaseUrl(url: String) {
        val cleaned = url.trim().trimEnd('/')
        if (cleaned != baseUrl) {
            cachedObjectInfo = null
        }
        baseUrl = cleaned
        Log.d(TAG, "Base URL set to: $baseUrl")
    }

    fun getBaseUrl(): String = baseUrl

    fun isConfigured(): Boolean = baseUrl.isNotBlank() && (baseUrl.startsWith("http://") || baseUrl.startsWith("https://"))

    // ========== ComfyUI Native UserData API (Workflows) ==========

    /**
     * 列出远程目录中的文件（优先走高速 Node /userdata，失败时回退 ComfyUI /api/userdata）
     */
    suspend fun listUserDataFiles(dir: String = "apiWorkFlows"): Result<List<String>> {
        val encodedDir = URLEncoder.encode(dir, "UTF-8").replace("+", "%20")
        val nodeBase = getNodeBaseUrl()
        if (nodeBase.isNotBlank()) {
            val nodeRes = withContext(Dispatchers.IO) {
                try {
                    val client = okHttpClient.newBuilder()
                        .connectTimeout(3, TimeUnit.SECONDS)
                        .readTimeout(15, TimeUnit.SECONDS)
                        .build()
                    val req = Request.Builder().url("$nodeBase/userdata?dir=$encodedDir").get().build()
                    client.newCall(req).execute().use { response ->
                        if (!response.isSuccessful) return@withContext null
                        val bodyStr = response.body?.string() ?: return@withContext null
                        val element = json.parseToJsonElement(bodyStr)
                        if (element is JsonArray) {
                            element.mapNotNull { item ->
                                when (item) {
                                    is JsonPrimitive -> item.content
                                    is JsonObject -> item["path"]?.jsonPrimitive?.content ?: item["name"]?.jsonPrimitive?.content
                                    else -> null
                                }
                            }
                        } else null
                    }
                } catch (_: Exception) {
                    null
                }
            }
            if (nodeRes != null) return Result.success(nodeRes)
        }

        if (!isConfigured()) return Result.failure(IOException(tr("未配置 ComfyUI 服务器地址", "ComfyUI server URL not configured")))
        return withContext(Dispatchers.IO) {
            try {
                val url = "$baseUrl/api/userdata?dir=$encodedDir"
                val request = Request.Builder().url(url).get().build()
                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(IOException(tr("获取工作流目录失败: HTTP ${response.code}", "Failed to list workflows: HTTP ${response.code}")))
                    }
                    val bodyStr = response.body?.string() ?: "[]"
                    val element = json.parseToJsonElement(bodyStr)
                    val files = when (element) {
                        is JsonArray -> element.mapNotNull { item ->
                            when (item) {
                                is JsonPrimitive -> item.content
                                is JsonObject -> item["path"]?.jsonPrimitive?.content ?: item["name"]?.jsonPrimitive?.content
                                else -> null
                            }
                        }
                        else -> emptyList()
                    }
                    Result.success(files)
                }
            } catch (e: Exception) {
                Log.e(TAG, "listUserDataFiles error", e)
                Result.failure(e)
            }
        }
    }

    /**
     * 读取远程工作流 JSON 内容（优先走高速 Node /userdata-file，失败时回退 ComfyUI /api/userdata）
     */
    suspend fun getUserDataJson(relativePath: String): Result<JsonObject> {
        val encodedPath = URLEncoder.encode(relativePath, "UTF-8").replace("+", "%20")
        val nodeBase = getNodeBaseUrl()
        if (nodeBase.isNotBlank()) {
            val nodeRes = withContext(Dispatchers.IO) {
                try {
                    val client = okHttpClient.newBuilder()
                        .connectTimeout(3, TimeUnit.SECONDS)
                        .readTimeout(20, TimeUnit.SECONDS)
                        .build()
                    val req = Request.Builder().url("$nodeBase/userdata-file?path=$encodedPath").get().build()
                    client.newCall(req).execute().use { response ->
                        if (!response.isSuccessful) return@withContext null
                        val bodyStr = response.body?.string() ?: return@withContext null
                        json.parseToJsonElement(bodyStr).jsonObject
                    }
                } catch (_: Exception) {
                    null
                }
            }
            if (nodeRes != null) return Result.success(nodeRes)
        }

        if (!isConfigured()) return Result.failure(IOException(tr("未配置 ComfyUI 服务器地址", "ComfyUI server URL not configured")))
        return withContext(Dispatchers.IO) {
            try {
                val url = "$baseUrl/api/userdata/$encodedPath"
                val request = Request.Builder().url(url).get().build()
                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(IOException(tr("读取工作流失败: HTTP ${response.code}", "Failed to read workflow: HTTP ${response.code}")))
                    }
                    val bodyStr = response.body?.string() ?: "{}"
                    Result.success(json.parseToJsonElement(bodyStr).jsonObject)
                }
            } catch (e: Exception) {
                Log.e(TAG, "getUserDataJson error: $relativePath", e)
                Result.failure(e)
            }
        }
    }

    // ========== ComfyUI Native Node Schema & Execution ==========

    suspend fun getObjectInfo(forceRefresh: Boolean = false): Result<JsonObject> {
        if (!forceRefresh && cachedObjectInfo != null) {
            return Result.success(cachedObjectInfo!!)
        }
        val nodeBase = getNodeBaseUrl()
        if (nodeBase.isNotBlank()) {
            val nodeRes = withContext(Dispatchers.IO) {
                try {
                    val client = okHttpClient.newBuilder()
                        .connectTimeout(3, TimeUnit.SECONDS)
                        .readTimeout(30, TimeUnit.SECONDS)
                        .build()
                    val q = if (forceRefresh) "?refresh=1" else ""
                    val req = Request.Builder().url("$nodeBase/object_info$q").get().build()
                    client.newCall(req).execute().use { response ->
                        if (!response.isSuccessful) return@withContext null
                        val bodyStr = response.body?.string() ?: return@withContext null
                        json.parseToJsonElement(bodyStr).jsonObject
                    }
                } catch (_: Exception) {
                    null
                }
            }
            if (nodeRes != null) {
                cachedObjectInfo = nodeRes
                return Result.success(nodeRes)
            }
        }
        return apiGet("/object_info").also { res ->
            res.onSuccess { cachedObjectInfo = it }
        }
    }

    suspend fun getSystemStats(): Result<JsonObject> = apiGet("/system_stats")

    suspend fun getQueue(): Result<JsonObject> = apiGet("/queue")

    suspend fun getHistory(promptId: String? = null, maxItems: Int = 60): Result<JsonObject> {
        val path = if (promptId != null) "/history/$promptId" else "/history?max_items=$maxItems"
        return apiGet(path)
    }

    @Volatile
    private var nodeUrl: String = ""

    @Volatile
    private var nodePort: Int = 18189

    @Volatile
    private var nodeReachable: Boolean = false

    fun setNodePort(port: Int) {
        nodePort = port.coerceIn(1, 65535)
    }

    fun setNodeConfig(url: String, port: Int) {
        nodeUrl = url.trim().trimEnd('/')
        nodePort = port.coerceIn(1, 65535)
    }

    fun getNodeUrl(): String = nodeUrl

    fun getNodePort(): Int = nodePort

    /**
     * 伴生 Node 资产服务地址（支持独立地址与端口；若地址留空则默认复用 ComfyUI 主机）
     */
    private fun getNodeBaseUrl(): String {
        val source = nodeUrl.ifBlank { baseUrl }
        if (source.isBlank()) return ""
        return try {
            val normalized = if (source.startsWith("http://") || source.startsWith("https://")) source else "http://$source"
            val uri = java.net.URI(normalized)
            val scheme = uri.scheme ?: "http"
            val host = uri.host ?: return normalized.trimEnd('/')
            "$scheme://$host:$nodePort"
        } catch (_: Exception) {
            source.trimEnd('/')
        }
    }

    /**
     * 轻量检查伴生 Node 资产服务 (HEAD /health，零磁盘扫描/零响应体) 是否在线
     */
    suspend fun checkNodeHealth(): Boolean {
        val target = getNodeBaseUrl()
        if (target.isBlank()) {
            nodeReachable = false
            return false
        }
        val ok = withContext(Dispatchers.IO) {
            try {
                val client = okHttpClient.newBuilder()
                    .connectTimeout(4, TimeUnit.SECONDS)
                    .readTimeout(4, TimeUnit.SECONDS)
                    .build()
                val request = Request.Builder().url("$target/health").head().build()
                client.newCall(request).execute().use { response ->
                    response.isSuccessful
                }
            } catch (_: Exception) {
                false
            }
        }
        nodeReachable = ok
        return ok
    }

    fun getNodeVideoThumbUrl(filename: String, dir: String = "output", version: Long? = null): String {
        val f = URLEncoder.encode(filename, "UTF-8").replace("+", "%20")
        val d = URLEncoder.encode(dir, "UTF-8").replace("+", "%20")
        val v = if (version != null && version > 0L) "&v=$version" else ""
        return "${getNodeBaseUrl()}/video-thumb?filename=$f&dir=$d$v"
    }

    /**
     * 获取单个资产的详细源数据（分辨率、大小、时长、PNG ComfyUI 提示词/参数等）
     */
    suspend fun getNodeAssetMeta(filename: String, dir: String = "output", subfolder: String = ""): Result<JsonObject> {
        val nodeBase = getNodeBaseUrl()
        if (nodeBase.isBlank()) return Result.failure(IOException(tr("未配置 Node 服务地址", "Node server URL not configured")))
        return withContext(Dispatchers.IO) {
            try {
                val f = URLEncoder.encode(filename, "UTF-8").replace("+", "%20")
                val d = URLEncoder.encode(dir, "UTF-8").replace("+", "%20")
                val s = URLEncoder.encode(subfolder, "UTF-8").replace("+", "%20")
                val req = Request.Builder().url("$nodeBase/asset-meta?filename=$f&dir=$d&subfolder=$s").get().build()
                okHttpClient.newCall(req).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(IOException(tr("读取元数据失败: HTTP ${response.code}", "Failed to read metadata: HTTP ${response.code}")))
                    }
                    val bodyStr = response.body?.string() ?: "{}"
                    Result.success(json.parseToJsonElement(bodyStr).jsonObject)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    /**
     * 从 Node 伴生服务分页获取 output 或 input 根目录资产
     */
    suspend fun getNodeAssets(
        dir: String = "output",
        page: Int = 1,
        pageSize: Int = 10,
        kind: String = "all"
    ): Result<JsonObject> {
        if (!isConfigured()) return Result.failure(IOException(tr("未配置 ComfyUI 服务器地址", "ComfyUI server URL not configured")))
        return withContext(Dispatchers.IO) {
            try {
                val safeDir = if (dir.equals("input", ignoreCase = true)) "input" else "output"
                val url = "${getNodeBaseUrl()}/assets?dir=$safeDir&page=$page&pageSize=$pageSize&kind=$kind"
                val request = Request.Builder().url(url).get().build()
                okHttpClient.newCall(request).execute().use { response ->
                    val bodyStr = response.body?.string() ?: "{}"
                    if (response.isSuccessful) {
                        Result.success(json.parseToJsonElement(bodyStr).jsonObject)
                    } else {
                        Result.failure(IOException(tr("Node 资产服务请求失败: HTTP ${response.code}", "Node asset request failed: HTTP ${response.code}")))
                    }
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    /**
     * 通过 Node 伴生服务物理删除 output 或 input 根目录文件
     */
    suspend fun deleteNodeAssets(filenames: List<String>, dir: String = "output"): Result<JsonObject> {
        if (!isConfigured() || filenames.isEmpty()) return Result.success(JsonObject(emptyMap()))
        return withContext(Dispatchers.IO) {
            try {
                val safeDir = if (dir.equals("input", ignoreCase = true)) "input" else "output"
                val arr = kotlinx.serialization.json.buildJsonArray {
                    filenames.forEach { add(JsonPrimitive(it)) }
                }
                val payload = JsonObject(
                    mapOf(
                        "dir" to JsonPrimitive(safeDir),
                        "filenames" to arr
                    )
                ).toString()
                val body = payload.toRequestBody("application/json; charset=utf-8".toMediaType())
                val request = Request.Builder()
                    .url("${getNodeBaseUrl()}/assets")
                    .delete(body)
                    .build()
                okHttpClient.newCall(request).execute().use { response ->
                    val bodyStr = response.body?.string() ?: "{}"
                    if (response.isSuccessful) {
                        Result.success(json.parseToJsonElement(bodyStr).jsonObject)
                    } else {
                        Result.failure(IOException(tr("物理删除失败: HTTP ${response.code}", "Delete failed: HTTP ${response.code}")))
                    }
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    /**
     * 获取 ComfyUI 服务端已扫描的 output 资产列表（需启动 --enable-assets）
     */
    suspend fun getServerAssets(limit: Int = 200, offset: Int = 0): Result<JsonObject> {
        val safeLimit = limit.coerceIn(1, 200)
        val offsetPart = if (offset > 0) "&offset=$offset" else ""
        return apiGet("/api/assets?include_tags=output&limit=$safeLimit$offsetPart")
    }

    suspend fun deleteServerAsset(assetId: String): Result<Unit> {
        if (!isConfigured() || assetId.isBlank()) return Result.success(Unit)
        return withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder().url("$baseUrl/api/assets/$assetId").delete().build()
                okHttpClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) Result.success(Unit)
                    else Result.failure(IOException(tr("删除服务端资产失败: HTTP ${response.code}", "Failed to delete server asset: HTTP ${response.code}")))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    suspend fun submitWorkflow(prompt: JsonObject): Result<SubmitWorkflowResponse> {
        if (!isConfigured()) {
            return Result.failure(IOException(tr("未配置 ComfyUI 服务器地址", "ComfyUI server URL not configured")))
        }
        return withContext(Dispatchers.IO) {
            try {
                val requestBody = SubmitWorkflowRequest(prompt = prompt, clientId = clientId)
                val jsonBody = json.encodeToString(SubmitWorkflowRequest.serializer(), requestBody)
                val body = jsonBody.toRequestBody("application/json".toMediaType())
                val request = Request.Builder().url("$baseUrl/prompt").post(body).build()
                okHttpClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val rsp = response.body?.string() ?: "{}"
                        Result.success(json.decodeFromString<SubmitWorkflowResponse>(rsp))
                    } else {
                        val err = response.body?.string() ?: ""
                        Result.failure(IOException(tr("提交失败 (${response.code}): ${err.take(200)}", "Submit failed (${response.code}): ${err.take(200)}")))
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "submitWorkflow error", e)
                Result.failure(e)
            }
        }
    }

    suspend fun interruptTask(): Result<Unit> {
        if (!isConfigured()) return Result.failure(IOException(tr("未配置服务器", "Server not configured")))
        return withContext(Dispatchers.IO) {
            try {
                val body = "{}".toRequestBody("application/json".toMediaType())
                val request = Request.Builder().url("$baseUrl/interrupt").post(body).build()
                okHttpClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) Result.success(Unit)
                    else Result.failure(IOException(tr("中断失败: HTTP ${response.code}", "Interrupt failed: HTTP ${response.code}")))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    suspend fun deleteQueueItem(promptId: String): Result<Unit> {
        if (!isConfigured()) return Result.failure(IOException(tr("未配置服务器", "Server not configured")))
        return withContext(Dispatchers.IO) {
            try {
                val payload = buildJsonObject {
                    put("delete", JsonArray(listOf(JsonPrimitive(promptId))))
                }
                val body = payload.toString().toRequestBody("application/json".toMediaType())
                val request = Request.Builder().url("$baseUrl/queue").post(body).build()
                okHttpClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) Result.success(Unit)
                    else Result.failure(IOException(tr("取消排队失败: HTTP ${response.code}", "Cancel failed: HTTP ${response.code}")))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    /**
     * 删除 ComfyUI 服务端 /history 记录
     */
    suspend fun deleteHistoryItems(promptIds: List<String>): Result<Unit> {
        if (!isConfigured() || promptIds.isEmpty()) return Result.success(Unit)
        return withContext(Dispatchers.IO) {
            try {
                val payload = buildJsonObject {
                    put("delete", JsonArray(promptIds.distinct().map { JsonPrimitive(it) }))
                }
                val body = payload.toString().toRequestBody("application/json".toMediaType())
                val request = Request.Builder().url("$baseUrl/history").post(body).build()
                okHttpClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) Result.success(Unit)
                    else Result.failure(IOException(tr("删除历史失败: HTTP ${response.code}", "Delete history failed: HTTP ${response.code}")))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    suspend fun fetchContentLength(url: String): Long? {
        return withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder().url(url).head().build()
                okHttpClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        response.header("Content-Length")?.toLongOrNull()
                    } else null
                }
            } catch (e: Exception) {
                null
            }
        }
    }

    /**
     * 检查服务端 /view 文件是否仍然存在（仅当服务端明确返回 404/410 时判定为已删除）
     */
    suspend fun checkFileExists(url: String): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder().url(url).head().build()
                okHttpClient.newCall(request).execute().use { response ->
                    response.code != 404 && response.code != 410
                }
            } catch (e: Exception) {
                true
            }
        }
    }

    /**
     * 原生上传图片/视频到 ComfyUI /upload/image（支持上传进度回调）
     */
    suspend fun uploadMediaFile(
        file: File,
        mimeType: String = "application/octet-stream",
        onProgress: (Float) -> Unit = {}
    ): Result<String> {
        if (!isConfigured()) return Result.failure(IOException(tr("未配置服务器", "Server not configured")))
        return withContext(Dispatchers.IO) {
            try {
                val mediaType = mimeType.toMediaType()
                val totalLen = file.length().coerceAtLeast(1L)
                val progressBody = object : RequestBody() {
                    override fun contentType() = mediaType
                    override fun contentLength() = file.length()
                    override fun writeTo(sink: okio.BufferedSink) {
                        val buffer = ByteArray(16 * 1024)
                        var uploaded = 0L
                        file.inputStream().use { input ->
                            var read: Int
                            while (input.read(buffer).also { read = it } != -1) {
                                sink.write(buffer, 0, read)
                                uploaded += read
                                onProgress((uploaded.toFloat() / totalLen).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
                val requestBody = MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart("image", file.name, progressBody)
                    .addFormDataPart("overwrite", "true")
                    .build()

                val nodeBase = getNodeBaseUrl()
                val uploadBase = if (nodeReachable && nodeBase.isNotBlank()) nodeBase else baseUrl

                fun executeUpload(targetBase: String): Result<String> {
                    val request = Request.Builder()
                        .url("$targetBase/upload/image")
                        .post(requestBody)
                        .build()
                    return okHttpClient.newCall(request).execute().use { response ->
                        if (response.isSuccessful) {
                            val rsp = response.body?.string() ?: "{}"
                            val obj = json.parseToJsonElement(rsp).jsonObject
                            val name = obj["name"]?.jsonPrimitive?.content ?: file.name
                            val subfolder = obj["subfolder"]?.jsonPrimitive?.content ?: ""
                            val fullName = if (subfolder.isNotBlank()) "$subfolder/$name" else name
                            Result.success(fullName)
                        } else {
                            Result.failure(IOException(tr("上传失败: HTTP ${response.code}", "Upload failed: HTTP ${response.code}")))
                        }
                    }
                }

                val firstResult = executeUpload(uploadBase)
                if (firstResult.isFailure && uploadBase != baseUrl && baseUrl.isNotBlank()) {
                    Log.w(TAG, "Node /upload/image failed (${firstResult.exceptionOrNull()?.message}), falling back to ComfyUI direct upload")
                    executeUpload(baseUrl)
                } else {
                    firstResult
                }
            } catch (e: Exception) {
                Log.e(TAG, "uploadMediaFile error", e)
                Result.failure(e)
            }
        }
    }

    fun getOutputUrl(
        filename: String,
        subfolder: String = "",
        type: String = "output",
        preview: String? = null,
        version: Long? = null
    ): String {
        val f = URLEncoder.encode(filename, "UTF-8").replace("+", "%20")
        val s = URLEncoder.encode(subfolder, "UTF-8").replace("+", "%20")
        val t = URLEncoder.encode(type, "UTF-8").replace("+", "%20")
        val previewPart = if (!preview.isNullOrBlank()) {
            "&preview=${URLEncoder.encode(preview, "UTF-8").replace("+", "%20")}"
        } else ""
        val versionPart = if (version != null && version > 0L) "&v=$version" else ""
        val nodeBase = getNodeBaseUrl()
        val targetBase = if (nodeReachable && nodeBase.isNotBlank()) nodeBase else baseUrl
        return "$targetBase/view?filename=$f&subfolder=$s&type=$t$previewPart$versionPart"
    }

    suspend fun testConnection(): Result<Long> {
        if (!isConfigured()) return Result.failure(IOException(tr("请输入有效的服务器地址", "Please enter a valid server URL")))
        return withContext(Dispatchers.IO) {
            try {
                val start = System.currentTimeMillis()
                val request = Request.Builder().url("$baseUrl/system_stats").get().build()
                okHttpClient.newCall(request).execute().use { response ->
                    val latency = System.currentTimeMillis() - start
                    if (response.isSuccessful) {
                        _isConnected.value = true
                        Result.success(latency)
                    } else {
                        _isConnected.value = false
                        Result.failure(IOException(tr("服务器返回错误: HTTP ${response.code}", "Server error: HTTP ${response.code}")))
                    }
                }
            } catch (e: Exception) {
                _isConnected.value = false
                val reason = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
                Result.failure(IOException("${e.javaClass.simpleName}: $reason", e))
            }
        }
    }

    // ========== WebSocket ==========

    fun connectWebSocket() {
        if (!isConfigured()) return
        disconnectWebSocket()
        val wsBase = baseUrl.replaceFirst("https://", "wss://").replaceFirst("http://", "ws://")
        val wsUrl = "$wsBase/ws?clientId=$clientId"
        Log.d(TAG, "WS connect: $wsUrl")

        val request = Request.Builder().url(wsUrl).build()
        webSocket = okHttpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                _isConnected.value = true
                scope.launch {
                    _wsMessages.emit(WebSocketMessage("connected", JsonObject(mapOf("clientId" to JsonPrimitive(clientId)))))
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                scope.launch {
                    try {
                        val data = json.parseToJsonElement(text).jsonObject
                        val type = data["type"]?.jsonPrimitive?.content ?: "unknown"
                        val msgData = data["data"]?.jsonObject ?: JsonObject(emptyMap())
                        _wsMessages.emit(WebSocketMessage(type = type, data = msgData))
                    } catch (e: Exception) {
                        Log.w(TAG, "WS parse error: ${e.message}")
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                _isConnected.value = false
                scope.launch {
                    _wsMessages.emit(WebSocketMessage("error", JsonObject(mapOf("message" to JsonPrimitive(t.message ?: "Unknown")))))
                    delay(5000)
                    if (isConfigured()) connectWebSocket()
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                _isConnected.value = false
                scope.launch {
                    _wsMessages.emit(WebSocketMessage("disconnected", JsonObject(emptyMap())))
                }
            }
        })
    }

    fun disconnectWebSocket() {
        webSocket?.close(1000, "Client closing")
        webSocket = null
    }

    fun destroy() {
        disconnectWebSocket()
        scope.cancel()
        okHttpClient.dispatcher.executorService.shutdown()
        okHttpClient.connectionPool.evictAll()
    }

    private suspend fun apiGet(path: String): Result<JsonObject> {
        if (!isConfigured()) return Result.failure(IOException(tr("未配置 ComfyUI 服务器地址", "ComfyUI server URL not configured")))
        return withContext(Dispatchers.IO) {
            try {
                val url = "$baseUrl$path"
                val request = Request.Builder().url(url).get().build()
                okHttpClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val bodyStr = response.body?.string() ?: "{}"
                        Result.success(json.parseToJsonElement(bodyStr).jsonObject)
                    } else {
                        Result.failure(IOException(tr("请求失败 (${response.code}): $path", "Request failed (${response.code}): $path")))
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "apiGet error: $path", e)
                Result.failure(e)
            }
        }
    }

    suspend fun downloadFile(url: String): ByteArray? = downloadFileWithProgress(url) {}

    suspend fun downloadFileWithProgress(
        url: String,
        isPaused: () -> Boolean = { false },
        isCancelled: () -> Boolean = { false },
        onProgress: (Float) -> Unit
    ): ByteArray? {
        return withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder().url(url).get().build()
                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    val body = response.body ?: return@use null
                    val total = body.contentLength()
                    val out = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(16 * 1024)
                    var readTotal = 0L
                    body.byteStream().use { input ->
                        var read: Int
                        while (true) {
                            while (isPaused()) {
                                if (isCancelled()) return@use null
                                Thread.sleep(100)
                            }
                            if (isCancelled()) return@use null
                            read = input.read(buffer)
                            if (read == -1) break
                            out.write(buffer, 0, read)
                            readTotal += read
                            if (total > 0) {
                                onProgress((readTotal.toFloat() / total).coerceIn(0f, 1f))
                            }
                        }
                    }
                    if (isCancelled()) return@use null
                    onProgress(1f)
                    out.toByteArray()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Download error: $url", e)
                null
            }
        }
    }
}

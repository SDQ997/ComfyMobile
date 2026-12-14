package com.comfyui.mobile.data.api

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.comfyui.mobile.data.models.AiConfig
import com.comfyui.mobile.data.models.PromptSkill
import com.comfyui.mobile.ui.i18n.AppI18n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

/**
 * AI 提示词润色 & Skill 多文件/ZIP 解析工具
 */
object AiPromptService {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val textExtensions = setOf(".md", ".txt", ".json", ".yaml", ".yml", ".prompt")

    data class ImportedSkillBundle(
        val suggestedName: String,
        val mergedContent: String,
        val fileNames: List<String>
    )

    /**
     * 调用 OpenAI 兼容 /chat/completions 接口优化提示词
     */
    suspend fun optimizePrompt(
        aiConfig: AiConfig,
        skill: PromptSkill?,
        userPrompt: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val base = aiConfig.baseUrl.trim().trimEnd('/')
        if (base.isBlank() || aiConfig.apiKey.isBlank() || aiConfig.model.isBlank()) {
            return@withContext Result.failure(IOException(tr("请先在设置中完整配置 AI 接口地址、API Key 和模型", "Please configure AI Base URL, API Key and Model in Settings")))
        }
        val endpoint = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"

        val systemMsg = buildString {
            val baseSys = aiConfig.systemPrompt.ifBlank { AiConfig.DEFAULT_SYSTEM_PROMPT }
            append(baseSys.trim())
            if (skill != null && skill.content.isNotBlank()) {
                append("\n\n=== 当前使用的 Skill 规范 ===\n")
                append(skill.content.trim())
            }
        }

        val payload = buildJsonObject {
            put("model", aiConfig.model.trim())
            put("temperature", 0.7)
            put(
                "messages",
                JsonArray(
                    listOf(
                        buildJsonObject {
                            put("role", "system")
                            put("content", systemMsg)
                        },
                        buildJsonObject {
                            put("role", "user")
                            put("content", userPrompt.ifBlank { "请根据规范生成一组高质量默认提示词" })
                        }
                    )
                )
            )
        }

        try {
            val body = payload.toString().toRequestBody("application/json".toMediaType())
            val request = Request.Builder()
                .url(endpoint)
                .addHeader("Authorization", "Bearer ${aiConfig.apiKey.trim()}")
                .post(body)
                .build()

            client.newCall(request).execute().use { response ->
                val raw = response.body?.string() ?: ""
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IOException(tr("AI 请求失败 (${response.code}): ${raw.take(180)}", "AI request failed (${response.code}): ${raw.take(180)}")))
                }
                val root = json.parseToJsonElement(raw).jsonObject
                val content = root["choices"]?.jsonArray
                    ?.firstOrNull()?.jsonObject
                    ?.get("message")?.jsonObject
                    ?.get("content")?.jsonPrimitive?.content
                    ?.trim()
                    ?: return@withContext Result.failure(IOException(tr("AI 返回内容为空", "AI returned empty content")))
                Result.success(content)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * 测试 AI 接口连通性与模型可用性
     */
    suspend fun testConnection(aiConfig: AiConfig): Result<Long> = withContext(Dispatchers.IO) {
        val base = aiConfig.baseUrl.trim().trimEnd('/')
        if (base.isBlank() || aiConfig.apiKey.isBlank() || aiConfig.model.isBlank()) {
            return@withContext Result.failure(IOException(tr("请先填写完整的 Base URL、API Key 和模型名称", "Please fill in Base URL, API Key, and Model")))
        }
        val endpoint = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
        val payload = buildJsonObject {
            put("model", aiConfig.model.trim())
            put("max_tokens", 5)
            put(
                "messages",
                JsonArray(
                    listOf(
                        buildJsonObject {
                            put("role", "user")
                            put("content", "ping")
                        }
                    )
                )
            )
        }
        try {
            val start = System.currentTimeMillis()
            val body = payload.toString().toRequestBody("application/json".toMediaType())
            val request = Request.Builder()
                .url(endpoint)
                .addHeader("Authorization", "Bearer ${aiConfig.apiKey.trim()}")
                .post(body)
                .build()
            client.newCall(request).execute().use { response ->
                val latency = System.currentTimeMillis() - start
                if (response.isSuccessful) {
                    Result.success(latency)
                } else {
                    val err = response.body?.string() ?: ""
                    Result.failure(IOException("HTTP ${response.code}: ${err.take(150)}"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * 从多选文件或单个 ZIP 压缩包中读取并合并 Skill 文档与辅助文本文件
     */
    suspend fun importSkillFromUris(context: Context, uris: List<Uri>): Result<ImportedSkillBundle> =
        withContext(Dispatchers.IO) {
            if (uris.isEmpty()) return@withContext Result.failure(IOException(tr("未选择文件", "No file selected")))
            val entries = mutableListOf<Pair<String, String>>()

            uris.forEach { uri ->
                val displayName = getFileName(context, uri) ?: "skill_file"
                if (displayName.lowercase().endsWith(".zip")) {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        ZipInputStream(stream).use { zis ->
                            var entry = zis.nextEntry
                            while (entry != null) {
                                val entryName = entry.name.substringAfterLast('/')
                                if (!entry.isDirectory && !entryName.startsWith(".") && isSupportedTextFile(entryName)) {
                                    val text = zis.readBytes().toString(Charsets.UTF_8).trim()
                                    if (text.isNotBlank()) {
                                        entries.add(entry.name to text)
                                    }
                                }
                                zis.closeEntry()
                                entry = zis.nextEntry
                            }
                        }
                    }
                } else {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val text = stream.readBytes().toString(Charsets.UTF_8).trim()
                        if (text.isNotBlank()) {
                            entries.add(displayName to text)
                        }
                    }
                }
            }

            if (entries.isEmpty()) {
                return@withContext Result.failure(IOException(tr("未读取到有效的文本/Markdown 内容", "No valid text/Markdown content found")))
            }

            // 将 SKILL.md 排在最前面，其余按文件名排序
            val sorted = entries.sortedWith(
                compareByDescending<Pair<String, String>> {
                    it.first.substringAfterLast('/').equals("SKILL.md", ignoreCase = true)
                }.thenBy { it.first.lowercase() }
            )

            val merged = sorted.joinToString("\n\n") { (name, content) ->
                if (sorted.size == 1) content else "=== $name ===\n$content"
            }
            val firstZipOrFile = getFileName(context, uris.first()) ?: tr("自定义 Skill", "Custom Skill")
            val suggestedName = firstZipOrFile
                .substringBeforeLast('.')
                .ifBlank { tr("自定义 Skill", "Custom Skill") }

            Result.success(
                ImportedSkillBundle(
                    suggestedName = suggestedName,
                    mergedContent = merged,
                    fileNames = sorted.map { it.first }
                )
            )
        }

    private fun isSupportedTextFile(name: String): Boolean {
        val lower = name.lowercase()
        return textExtensions.any { lower.endsWith(it) }
    }

    private fun getFileName(context: Context, uri: Uri): String? {
        var name: String? = null
        if (uri.scheme == "content") {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) name = cursor.getString(idx)
                }
            }
        }
        return name ?: uri.lastPathSegment?.substringAfterLast('/')
    }
}

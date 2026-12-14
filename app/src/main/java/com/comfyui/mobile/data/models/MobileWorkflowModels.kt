package com.comfyui.mobile.data.models

import com.comfyui.mobile.ui.i18n.AppI18n
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/**
 * 工作流分类（根据 mobile-<type>-<name> 解析）
 */
enum class WorkflowCategory(val code: String, val zhLabel: String, val enLabel: String) {
    T2I("t2i", "文生图", "Text2Img"),
    I2I("i2i", "图生图", "Img2Img"),
    T2V("t2v", "文生视频", "Text2Vid"),
    I2V("i2v", "图生视频", "Img2Vid"),
    FL2V("fl2v", "首尾帧生视频", "First-Last"),
    V2V("v2v", "视频编辑", "Video Edit"),
    OTHER("other", "其他", "Other");

    val label: String
        get() = AppI18n.tr(zhLabel, enLabel)

    companion object {
        fun fromCode(code: String): WorkflowCategory {
            return entries.find { it.code.equals(code, ignoreCase = true) } ?: OTHER
        }
    }
}

/**
 * 远程工作流元数据
 */
data class MobileWorkflowItem(
    val relativePath: String,
    val filename: String,
    val category: WorkflowCategory,
    val displayName: String
)

/**
 * 动态表单控件类型
 */
enum class MobileFieldType {
    IMAGE,
    VIDEO,
    AUDIO,
    PROMPT,
    TEXT,
    INT_SLIDER,
    INT_NUMBER,
    FLOAT_SLIDER,
    FLOAT_NUMBER,
    SEED,
    COMBO,
    BOOLEAN,
    LORA_LIST
}

@Serializable
data class LoraEntry(
    val on: Boolean = true,
    val lora: String = "",
    val strength: Double = 1.0
)

/**
 * 从工作流 mobile- 节点解析出的单个可编辑字段
 */
data class MobileNodeField(
    val id: String,               // "${nodeId}_${inputKey}"
    val nodeId: String,
    val classType: String,
    val nodeTitle: String,        // 去掉 mobile- 前缀后的标题
    val inputKey: String,
    val fieldType: MobileFieldType,
    val value: Any,               // String / Int / Double / Boolean
    val min: Double? = null,
    val max: Double? = null,
    val step: Double? = null,
    val options: List<String> = emptyList(),
    val trueLabel: String = "开启",
    val falseLabel: String = "关闭",
    val hasCustomLabels: Boolean = false
) {
    val isMedia: Boolean get() = fieldType == MobileFieldType.IMAGE || fieldType == MobileFieldType.VIDEO || fieldType == MobileFieldType.AUDIO
    val isPrompt: Boolean get() = fieldType == MobileFieldType.PROMPT
}

/**
 * 预留提示词模板
 */
@Serializable
data class PromptPreset(
    val id: String,
    val name: String,
    val content: String,
    val workflowPath: String? = null,
    val workflowPaths: List<String> = emptyList(),
    val isNsfw: Boolean = false
) {
    val effectiveWorkflowPaths: List<String>
        get() = (workflowPaths + listOfNotNull(workflowPath?.takeIf { it.isNotBlank() })).distinct()

    fun matchesWorkflow(relativePath: String, filename: String): Boolean {
        val paths = effectiveWorkflowPaths
        return paths.isEmpty() || relativePath in paths || filename in paths
    }
}

/**
 * AI 润色接口配置 (OpenAI 兼容格式)
 */
@Serializable
data class AiConfig(
    val id: String = "default",
    val name: String = "",
    val baseUrl: String = "https://api.openai.com/v1",
    val apiKey: String = "",
    val model: String = "gpt-4o-mini",
    val systemPrompt: String = DEFAULT_SYSTEM_PROMPT
) {
    companion object {
        const val DEFAULT_SYSTEM_PROMPT =
            "你是一个专业的 AI 图像与视频生成提示词工程专家。\n" +
            "请根据用户输入的描述（若附带了 Skill 规范则同时遵循该规范），将其改写为画面具体、光影质感丰富、构图与运镜明确的高质量提示词。\n" +
            "要求：\n" +
            "1. 忠实保留用户的核心主体、动作和意图，不随意删改关键元素。\n" +
            "2. 若附带了 Skill 规范，则严格遵循其中的格式、语言及标签要求；未附带 Skill 时，保持与用户输入相同的语言（输入为空时默认输出高质量英文提示词）。\n" +
            "3. 只输出最终优化后的提示词正文，不要输出任何解释、说明或 Markdown 代码块包裹。"
    }
}

/**
 * 提示词优化 Skill（支持多文件/ZIP 合并导入）
 */
@Serializable
data class PromptSkill(
    val id: String,
    val name: String,
    val content: String,
    val fileNames: List<String> = emptyList()
)

enum class AssetKind {
    IMAGE, VIDEO, AUDIO, TEXT
}

/**
 * 服务端历史作品（来自 /history）
 */
data class HistoryAssetItem(
    val promptId: String,
    val assetId: String? = null,
    val filename: String,
    val subfolder: String,
    val type: String,
    val isVideo: Boolean,
    val kind: AssetKind = if (isVideo) AssetKind.VIDEO else AssetKind.IMAGE,
    val url: String,
    val thumbnailUrl: String = url,
    val metaLabel: String = "",
    val timestamp: Long,
    val workflowPrompt: JsonObject? = null
) {
    val uniqueKey: String get() = "${promptId}_${subfolder}_${filename}"

    /** 与数据来源无关的稳定文件标识（dir/subfolder/filename），用于跨来源持久化隐藏与 NSFW 状态 */
    val stableKey: String
        get() {
            val cleanSub = subfolder.replace('\\', '/').trim('/')
            val cleanFile = filename.replace('\\', '/').trimStart('/')
            val relPath = if (cleanSub.isBlank()) cleanFile else "$cleanSub/$cleanFile"
            return "${type.lowercase()}/$relPath"
        }

    fun matchesKeySet(keys: Set<String>): Boolean = stableKey in keys || uniqueKey in keys
}

@Serializable
data class CacheConfig(
    val enableImageCache: Boolean = true,
    val enableVideoCache: Boolean = true,
    val imageCacheLimitMb: Int = 256,
    val videoCacheLimitMb: Int = 512
)

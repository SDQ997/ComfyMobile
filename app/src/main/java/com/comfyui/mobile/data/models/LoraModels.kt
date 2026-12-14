package com.comfyui.mobile.data.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.longOrNull

/**
 * 单个 LoRA 文件信息（来自服务端 API）
 */
data class LoraInfo(
    val filename: String,   // 文件名
    val path: String,        // 相对于 loras 目录的路径 (如 "ltx2.3/some_lora.safetensors")
    val size: Long = 0,
    val modified: String = ""
)

/**
 * LoRA 分类（子目录）
 */
data class LoraCategory(
    val name: String,          // 分类名（子目录名 或 "(根目录)"）
    val path: String,          // 分类路径
    val loras: List<LoraInfo>  // 该分类下的 LoRA 文件
)

/**
 * 用户选择的 LoRA 配置（对应 Power Lora Loader 的一个 lora_N 条目）
 */
data class LoraConfig(
    val isEnabled: Boolean = true,
    val loraPath: String = "",    // LoRA 文件路径（如 "ltx2.3/some_lora.safetensors"）
    val strength: Float = 1.0f,
    val displayName: String = ""  // 显示名称（仅用于 UI）
)

/**
 * 一个 Power Lora Loader 节点对应的 LoRA 组
 * 支持多个 Power Lora Loader 节点（通过 nodeId 和 title 区分）
 */
data class LoraGroup(
    val nodeId: String,           // 节点 ID（用于 apply 时定位节点）
    val title: String,            // _meta.title（如 "Power Lora Loader (rgthree)High"）
    val loras: List<LoraConfig>   // 该节点下的 LoRA 列表
)

/**
 * 解析服务端 LoRA API 响应
 */
object LoraApiParser {
    fun parseCategories(json: JsonObject): List<LoraCategory> {
        val categories = mutableListOf<LoraCategory>()
        val categoriesArray = json["categories"]?.jsonArray ?: return categories

        for (catElement in categoriesArray) {
            val cat = catElement.jsonObject
            val name = cat["name"]?.jsonPrimitive?.contentOrNull ?: continue
            val path = cat["path"]?.jsonPrimitive?.contentOrNull ?: ""
            val lorasArray = cat["loras"]?.jsonArray ?: continue

            val loras = lorasArray.map { loraElement ->
                val lora = loraElement.jsonObject
                LoraInfo(
                    filename = lora["filename"]?.jsonPrimitive?.contentOrNull ?: "",
                    path = lora["path"]?.jsonPrimitive?.contentOrNull ?: "",
                    size = lora["size"]?.jsonPrimitive?.longOrNull ?: 0,
                    modified = lora["modified"]?.jsonPrimitive?.contentOrNull ?: ""
                )
            }
            categories.add(LoraCategory(name = name, path = path, loras = loras))
        }

        return categories
    }
}
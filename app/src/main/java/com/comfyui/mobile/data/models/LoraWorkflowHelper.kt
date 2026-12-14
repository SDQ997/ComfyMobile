package com.comfyui.mobile.data.models

import android.util.Log
import kotlinx.serialization.json.*

object LoraWorkflowHelper {
    private const val TAG = "LoraWorkflowHelper"
    private const val CLASS_TYPE = "Power Lora Loader (rgthree)"

    fun hasPowerLoraLoader(workflowJson: JsonObject): Boolean {
        return workflowJson.values.any { node ->
            node.jsonObject["class_type"]?.jsonPrimitive?.contentOrNull == CLASS_TYPE
        }
    }

    /**
     * 从工作流 JSON 中解析所有 Power Lora Loader 节点
     * 返回 LoraGroup 列表，每个 group 对应一个节点（含 nodeId 和 title）
     */
    fun parseLoraGroups(workflowJson: JsonObject): List<LoraGroup> {
        val groups = mutableListOf<LoraGroup>()

        for ((nodeId, nodeElement) in workflowJson) {
            val node = nodeElement.jsonObject
            val classType = node["class_type"]?.jsonPrimitive?.contentOrNull ?: continue
            if (classType != CLASS_TYPE) continue

            val title = node["_meta"]?.jsonObject?.get("title")?.jsonPrimitive?.contentOrNull ?: CLASS_TYPE
            val inputs = node["inputs"]?.jsonObject ?: continue
            val loras = mutableListOf<LoraConfig>()

            Log.d(TAG, "节点 $nodeId: '$title'")

            for ((key, value) in inputs) {
                if (!key.startsWith("lora_")) continue
                val loraObj = value.jsonObject
                val on = loraObj["on"]?.jsonPrimitive?.booleanOrNull ?: true
                val loraPath = loraObj["lora"]?.jsonPrimitive?.contentOrNull ?: ""
                val strength = loraObj["strength"]?.jsonPrimitive?.floatOrNull ?: 1.0f
                if (loraPath.isNotEmpty()) {
                    loras.add(LoraConfig(
                        isEnabled = on, loraPath = loraPath, strength = strength,
                        displayName = loraPath.substringAfterLast("/").substringAfterLast("\\")
                    ))
                }
            }

            groups.add(LoraGroup(nodeId = nodeId, title = title, loras = loras))
            Log.d(TAG, "  → ${loras.size} 个 LoRA")
        }

        Log.d(TAG, "共 ${groups.size} 个 Power Lora Loader 节点")
        return groups
    }

    /**
     * 将 LoraGroup 列表应用到工作流 JSON 中对应的 Power Lora Loader 节点
     */
    fun applyLoraGroups(workflowJson: JsonObject, groups: List<LoraGroup>): JsonObject {
        val result = workflowJson.toMutableMap()
        Log.d(TAG, "========== applyLoraGroups 开始 ==========")

        for (group in groups) {
            // 通过 nodeId 精确定位节点
            val nodeElement = result[group.nodeId] ?: continue
            val node = nodeElement.jsonObject
            val classType = node["class_type"]?.jsonPrimitive?.contentOrNull
            if (classType != CLASS_TYPE) continue

            val loraNode = node.toMutableMap()
            val inputs = loraNode["inputs"]?.jsonObject?.toMutableMap() ?: mutableMapOf()

            // 移除旧的 lora_N
            inputs.keys.filter { it.startsWith("lora_") }.forEach { inputs.remove(it) }

            // 生成新的 lora_N
            group.loras.forEachIndexed { index, loraConfig ->
                val loraKey = "lora_${index + 1}"
                inputs[loraKey] = JsonObject(mapOf(
                    "on" to JsonPrimitive(loraConfig.isEnabled),
                    "lora" to JsonPrimitive(loraConfig.loraPath),
                    "strength" to JsonPrimitive(loraConfig.strength)
                ))
            }

            loraNode["inputs"] = JsonObject(inputs)
            result[group.nodeId] = JsonObject(loraNode)
            Log.d(TAG, "应用 '${group.title}' [${group.nodeId}]: ${group.loras.size} 个 LoRA")
        }

        Log.d(TAG, "========== applyLoraGroups 结束 ==========")
        return JsonObject(result)
    }
}
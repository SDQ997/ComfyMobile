package com.comfyui.mobile.data.models

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/**
 * 视频插帧工作流配置数据类
 */
data class VideoFrameInterpolationConfig(
    val inputVideoFilename: String = "",
    val inputVideoPath: String = "",
    val videoUrl: String = "",
    val videoPath: String = "",
    val frameMultiplier: Int = 3, // 帧数倍数，范围1-5
    val filenamePrefix: String = "Rife"
)

/**
 * 视频插帧工作流解析器
 */
class VideoFrameInterpolationWorkflowParser {
    
    /**
     * 解析工作流JSON，提取配置参数
     */
    fun parseWorkflow(workflowJson: JsonObject): VideoFrameInterpolationConfig {
        var inputVideoFilename = ""
        var frameMultiplier = 3
        var filenamePrefix = "Rife"
        
        // 遍历工作流节点
        for ((nodeId, nodeElement) in workflowJson) {
            val node = nodeElement.jsonObject
            val classType = node["class_type"]?.jsonPrimitive?.contentOrNull ?: continue
            val inputs = node["inputs"]?.jsonObject ?: continue
            
            when (classType) {
                "LoadVideo" -> {
                    // 加载视频节点
                    inputVideoFilename = inputs["file"]?.jsonPrimitive?.contentOrNull ?: ""
                }
                
                "easy int" -> {
                    // 帧数倍数节点
                    frameMultiplier = inputs["value"]?.jsonPrimitive?.intOrNull ?: 3
                }
                
                "SaveVideo" -> {
                    // 保存视频节点
                    filenamePrefix = inputs["filename_prefix"]?.jsonPrimitive?.contentOrNull ?: "Rife"
                }
            }
        }
        
        return VideoFrameInterpolationConfig(
            inputVideoFilename = inputVideoFilename,
            frameMultiplier = frameMultiplier,
            filenamePrefix = filenamePrefix
        )
    }
    
    /**
     * 将配置应用到工作流模板
     * 通过 class_type 查找节点（而非硬编码节点ID），确保修改正确的节点
     */
    fun applyConfig(workflow: JsonObject, config: VideoFrameInterpolationConfig): JsonObject {
        val result = workflow.toMutableMap()
        
        // 调试日志
        android.util.Log.d("VideoFrameInterpolationParser", "========== applyConfig 开始 ==========")
        android.util.Log.d("VideoFrameInterpolationParser", "config.inputVideoFilename = '${config.inputVideoFilename}'")
        android.util.Log.d("VideoFrameInterpolationParser", "config.inputVideoPath = '${config.inputVideoPath}'")
        android.util.Log.d("VideoFrameInterpolationParser", "config.frameMultiplier = ${config.frameMultiplier}")
        android.util.Log.d("VideoFrameInterpolationParser", "config.filenamePrefix = '${config.filenamePrefix}'")
        
        var loadVideoFound = false
        var easyIntFound = false
        var saveVideoFound = false
        
        // 遍历所有节点，按 class_type 查找并更新
        for ((nodeId, nodeElement) in workflow) {
            val node = nodeElement.jsonObject
            val classType = node["class_type"]?.jsonPrimitive?.contentOrNull ?: continue
            
            when (classType) {
                "LoadVideo" -> {
                    val loadVideoNode = node.toMutableMap()
                    val inputs = loadVideoNode["inputs"]?.jsonObject?.toMutableMap()
                    if (inputs != null) {
                        val videoPath = config.inputVideoPath.ifEmpty { config.inputVideoFilename }
                        val originalFile = inputs["file"]?.jsonPrimitive?.contentOrNull
                        android.util.Log.d("VideoFrameInterpolationParser", "LoadVideo [节点$nodeId]: '$originalFile' → '$videoPath'")
                        inputs["file"] = kotlinx.serialization.json.JsonPrimitive(videoPath)
                        loadVideoNode["inputs"] = JsonObject(inputs)
                        result[nodeId] = JsonObject(loadVideoNode)
                        loadVideoFound = true
                    }
                }
                
                "easy int" -> {
                    val easyIntNode = node.toMutableMap()
                    val inputs = easyIntNode["inputs"]?.jsonObject?.toMutableMap()
                    if (inputs != null) {
                        val originalValue = inputs["value"]?.jsonPrimitive?.intOrNull
                        android.util.Log.d("VideoFrameInterpolationParser", "easy int [节点$nodeId]: $originalValue → ${config.frameMultiplier}")
                        inputs["value"] = kotlinx.serialization.json.JsonPrimitive(config.frameMultiplier)
                        easyIntNode["inputs"] = JsonObject(inputs)
                        result[nodeId] = JsonObject(easyIntNode)
                        easyIntFound = true
                    }
                }
                
                "SaveVideo" -> {
                    val saveVideoNode = node.toMutableMap()
                    val inputs = saveVideoNode["inputs"]?.jsonObject?.toMutableMap()
                    if (inputs != null) {
                        val originalPrefix = inputs["filename_prefix"]?.jsonPrimitive?.contentOrNull
                        android.util.Log.d("VideoFrameInterpolationParser", "SaveVideo [节点$nodeId]: '$originalPrefix' → '${config.filenamePrefix}'")
                        inputs["filename_prefix"] = kotlinx.serialization.json.JsonPrimitive(config.filenamePrefix)
                        saveVideoNode["inputs"] = JsonObject(inputs)
                        result[nodeId] = JsonObject(saveVideoNode)
                        saveVideoFound = true
                    }
                }
            }
        }
        
        if (!loadVideoFound) {
            android.util.Log.e("VideoFrameInterpolationParser", "❌ 未找到 LoadVideo 节点！工作流节点列表: ${workflow.keys}")
        }
        if (!easyIntFound) {
            android.util.Log.w("VideoFrameInterpolationParser", "⚠️ 未找到 easy int 节点")
        }
        if (!saveVideoFound) {
            android.util.Log.w("VideoFrameInterpolationParser", "⚠️ 未找到 SaveVideo 节点")
        }
        
        android.util.Log.d("VideoFrameInterpolationParser", "========== applyConfig 结束 ==========")
        
        return JsonObject(result)
    }
}
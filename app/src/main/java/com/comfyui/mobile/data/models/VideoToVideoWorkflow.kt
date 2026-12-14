package com.comfyui.mobile.data.models

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.longOrNull

/**
 * 图生视频工作流配置数据类
 */
data class VideoToVideoConfig(
    val imageUrl: String = "",
    val imagePath: String = "",
    val positivePrompt: String = "",
    val negativePrompt: String = "",
    val width: Int = 640,
    val height: Int = 640,
    val duration: Float = 5.0f, // 秒数
    val fps: Float = 16.0f,
    val enable4StepLora: Boolean = true,
    val steps: Int = 4, // 4步LoRA模式下的步数
    val splitStep: Int = 2, // 4步LoRA模式下的split_step
    val cfg: Float = 1.0f, // 4步LoRA模式下的CFG
    val normalSteps: Int = 20, // 正常模式下的步数
    val normalSplitStep: Int = 10, // 正常模式下的split_step
    val normalCfg: Float = 3.5f, // 正常模式下的CFG
    val samplerName: String = "euler",
    val scheduler: String = "simple",
    val seed: Long = 0L,
    val shift: Float = 5.0f
) {
    /**
     * 计算总帧数
     */
    fun calculateFrameCount(): Int {
        return (duration * fps + 1).toInt()
    }
}

/**
 * 图生视频工作流解析器
 */
class VideoToVideoWorkflowParser {
    
    /**
     * 解析工作流JSON，提取配置参数
     */
    fun parseWorkflow(workflowJson: JsonObject): VideoToVideoConfig {
        var imageUrl = ""
        var positivePrompt = ""
        var negativePrompt = ""
        var width = 640
        var height = 640
        var duration = 5.0f
        var fps = 16.0f
        var enable4StepLora = true
        var steps = 4
        var splitStep = 2
        var cfg = 1.0f
        var normalSteps = 20
        var normalSplitStep = 10
        var normalCfg = 3.5f
        var samplerName = "euler"
        var scheduler = "simple"
        var seed = 0L
        var shift = 5.0f
        
        // 遍历工作流节点
        for ((nodeId, nodeElement) in workflowJson) {
            val node = nodeElement.jsonObject
            val classType = node["class_type"]?.jsonPrimitive?.contentOrNull ?: continue
            val inputs = node["inputs"]?.jsonObject ?: continue
            
            when (classType) {
                "LoadImage" -> {
                    // 不再提取默认图片，默认为空
                    imageUrl = ""
                }
                
                "CLIPTextEncode" -> {
                    // 正向提示词默认为空，负向提示词保留工作流默认值
                    val title = node["_meta"]?.jsonObject?.get("title")?.jsonPrimitive?.contentOrNull ?: ""
                    val text = inputs["text"]?.jsonPrimitive?.contentOrNull ?: ""
                    if (title.contains("Negative") && text.isNotEmpty()) {
                        negativePrompt = text
                    }
                }
                
                "WanImageToVideo" -> {
                    width = inputs["width"]?.jsonPrimitive?.intOrNull ?: 640
                    height = inputs["height"]?.jsonPrimitive?.intOrNull ?: 640
                }
                
                "PrimitiveFloat" -> {
                    val title = node["_meta"]?.jsonObject?.get("title")?.jsonPrimitive?.contentOrNull ?: ""
                    val value = inputs["value"]?.jsonPrimitive?.floatOrNull ?: 0f
                    when {
                        title.contains("Duration") -> duration = value
                        title.contains("FPS") -> fps = value
                        title.contains("CFG") -> {
                            if (title.contains("Float (CFG)")) {
                                cfg = value
                            }
                        }
                    }
                }
                
                "PrimitiveInt" -> {
                    val title = node["_meta"]?.jsonObject?.get("title")?.jsonPrimitive?.contentOrNull ?: ""
                    val value = inputs["value"]?.jsonPrimitive?.intOrNull ?: 0
                    when {
                        title.contains("Steps") && !title.contains("split") -> {
                            if (title.contains("Int (Steps)")) {
                                steps = value
                                normalSteps = value
                            }
                        }
                        title.contains("split_step") -> {
                            splitStep = value
                            normalSplitStep = value
                        }
                    }
                }
                
                "PrimitiveBoolean" -> {
                    val title = node["_meta"]?.jsonObject?.get("title")?.jsonPrimitive?.contentOrNull ?: ""
                    if (title.contains("Enable 4steps LoRA")) {
                        enable4StepLora = inputs["value"]?.jsonPrimitive?.booleanOrNull ?: true
                    }
                }
                
                "KSamplerAdvanced" -> {
                    samplerName = inputs["sampler_name"]?.jsonPrimitive?.contentOrNull ?: "euler"
                    scheduler = inputs["scheduler"]?.jsonPrimitive?.contentOrNull ?: "simple"
                    seed = inputs["noise_seed"]?.jsonPrimitive?.longOrNull ?: 0L
                }
                
                "ModelSamplingSD3" -> {
                    shift = inputs["shift"]?.jsonPrimitive?.floatOrNull ?: 5.0f
                }
            }
        }
        
        return VideoToVideoConfig(
            imageUrl = imageUrl,
            positivePrompt = positivePrompt,
            negativePrompt = negativePrompt,
            width = width,
            height = height,
            duration = duration,
            fps = fps,
            enable4StepLora = enable4StepLora,
            steps = steps,
            splitStep = splitStep,
            cfg = cfg,
            normalSteps = normalSteps,
            normalSplitStep = normalSplitStep,
            normalCfg = normalCfg,
            samplerName = samplerName,
            scheduler = scheduler,
            seed = seed,
            shift = shift
        )
    }
    
    /**
     * 将配置应用到工作流模板
     * 通过 class_type 查找节点（而非硬编码节点ID），确保修改正确的节点
     */
    fun applyConfig(workflow: JsonObject, config: VideoToVideoConfig): JsonObject {
        val result = workflow.toMutableMap()
        
        android.util.Log.d("VideoToVideoWorkflowParser", "========== applyConfig 开始 ==========")
        android.util.Log.d("VideoToVideoWorkflowParser", "config.imageUrl = '${config.imageUrl}'")
        android.util.Log.d("VideoToVideoWorkflowParser", "config.imagePath = '${config.imagePath}'")
        
        var loadImageFound = false
        
        // 遍历原始工作流节点（避免修改迭代中的 map）
        for ((nodeId, nodeElement) in workflow) {
            val node = nodeElement.jsonObject
            val classType = node["class_type"]?.jsonPrimitive?.contentOrNull ?: continue
            
            when (classType) {
                "LoadImage" -> {
                    val loadImageNode = node.toMutableMap()
                    val inputs = loadImageNode["inputs"]?.jsonObject?.toMutableMap()
                    if (inputs != null) {
                        val filename = extractFilenameFromUrl(config.imageUrl)
                        val originalFile = inputs["image"]?.jsonPrimitive?.contentOrNull
                        android.util.Log.d("VideoToVideoWorkflowParser", "LoadImage [节点$nodeId]: '$originalFile' → '$filename'")
                        inputs["image"] = kotlinx.serialization.json.JsonPrimitive(filename)
                        loadImageNode["inputs"] = JsonObject(inputs)
                        result[nodeId] = JsonObject(loadImageNode)
                        loadImageFound = true
                    }
                }
                
                "CLIPTextEncode" -> {
                    val title = node["_meta"]?.jsonObject?.get("title")?.jsonPrimitive?.contentOrNull ?: ""
                    val clipNode = node.toMutableMap()
                    val inputs = clipNode["inputs"]?.jsonObject?.toMutableMap()
                    if (inputs != null) {
                        if (title.contains("Positive")) {
                            val originalText = inputs["text"]?.jsonPrimitive?.contentOrNull
                            android.util.Log.d("VideoToVideoWorkflowParser", "正向CLIP [节点$nodeId]: '${originalText?.take(30)}...' → '${config.positivePrompt.take(30)}...'")
                            inputs["text"] = kotlinx.serialization.json.JsonPrimitive(config.positivePrompt)
                        } else if (title.contains("Negative")) {
                            val originalText = inputs["text"]?.jsonPrimitive?.contentOrNull
                            android.util.Log.d("VideoToVideoWorkflowParser", "负向CLIP [节点$nodeId]: '${originalText?.take(30)}...' → '${config.negativePrompt.take(30)}...'")
                            inputs["text"] = kotlinx.serialization.json.JsonPrimitive(config.negativePrompt)
                        }
                        clipNode["inputs"] = JsonObject(inputs)
                        result[nodeId] = JsonObject(clipNode)
                    }
                }
                
                "WanImageToVideo" -> {
                    val wanNode = node.toMutableMap()
                    val inputs = wanNode["inputs"]?.jsonObject?.toMutableMap()
                    if (inputs != null) {
                        val originalW = inputs["width"]?.jsonPrimitive?.intOrNull
                        val originalH = inputs["height"]?.jsonPrimitive?.intOrNull
                        android.util.Log.d("VideoToVideoWorkflowParser", "WanImageToVideo [节点$nodeId]: ${originalW}x${originalH} → ${config.width}x${config.height}")
                        inputs["width"] = kotlinx.serialization.json.JsonPrimitive(config.width)
                        inputs["height"] = kotlinx.serialization.json.JsonPrimitive(config.height)
                        wanNode["inputs"] = JsonObject(inputs)
                        result[nodeId] = JsonObject(wanNode)
                    }
                }
                
                "PrimitiveFloat" -> {
                    val floatNode = node.toMutableMap()
                    val inputs = floatNode["inputs"]?.jsonObject?.toMutableMap() ?: continue
                    val title = node["_meta"]?.jsonObject?.get("title")?.jsonPrimitive?.contentOrNull ?: ""
                    
                    when {
                        title.contains("Duration") -> {
                            inputs["value"] = kotlinx.serialization.json.JsonPrimitive(config.duration)
                        }
                        title.contains("FPS") -> {
                            inputs["value"] = kotlinx.serialization.json.JsonPrimitive(config.fps)
                        }
                        title.contains("CFG") -> {
                            if (title.contains("Float (CFG)")) {
                                val cfgValue = if (config.enable4StepLora) config.cfg else config.normalCfg
                                inputs["value"] = kotlinx.serialization.json.JsonPrimitive(cfgValue)
                            }
                        }
                    }
                    floatNode["inputs"] = JsonObject(inputs)
                    result[nodeId] = JsonObject(floatNode)
                }
                
                "PrimitiveInt" -> {
                    val intNode = node.toMutableMap()
                    val inputs = intNode["inputs"]?.jsonObject?.toMutableMap() ?: continue
                    val title = node["_meta"]?.jsonObject?.get("title")?.jsonPrimitive?.contentOrNull ?: ""
                    
                    when {
                        title.contains("Steps") && !title.contains("split") -> {
                            if (title.contains("Int (Steps)")) {
                                val stepsValue = if (config.enable4StepLora) config.steps else config.normalSteps
                                inputs["value"] = kotlinx.serialization.json.JsonPrimitive(stepsValue)
                            }
                        }
                        title.contains("split_step") -> {
                            val splitStepValue = if (config.enable4StepLora) config.splitStep else config.normalSplitStep
                            inputs["value"] = kotlinx.serialization.json.JsonPrimitive(splitStepValue)
                        }
                    }
                    intNode["inputs"] = JsonObject(inputs)
                    result[nodeId] = JsonObject(intNode)
                }
                
                "PrimitiveBoolean" -> {
                    val boolNode = node.toMutableMap()
                    val inputs = boolNode["inputs"]?.jsonObject?.toMutableMap() ?: continue
                    val title = node["_meta"]?.jsonObject?.get("title")?.jsonPrimitive?.contentOrNull ?: ""
                    
                    if (title.contains("Enable 4steps LoRA")) {
                        inputs["value"] = kotlinx.serialization.json.JsonPrimitive(config.enable4StepLora)
                    }
                    boolNode["inputs"] = JsonObject(inputs)
                    result[nodeId] = JsonObject(boolNode)
                }
                
                "KSamplerAdvanced" -> {
                    val samplerNode = node.toMutableMap()
                    val inputs = samplerNode["inputs"]?.jsonObject?.toMutableMap()
                    if (inputs != null) {
                        inputs["sampler_name"] = kotlinx.serialization.json.JsonPrimitive(config.samplerName)
                        inputs["scheduler"] = kotlinx.serialization.json.JsonPrimitive(config.scheduler)
                        inputs["noise_seed"] = kotlinx.serialization.json.JsonPrimitive(config.seed)
                        samplerNode["inputs"] = JsonObject(inputs)
                        result[nodeId] = JsonObject(samplerNode)
                    }
                }
                
                "ModelSamplingSD3" -> {
                    val shiftNode = node.toMutableMap()
                    val inputs = shiftNode["inputs"]?.jsonObject?.toMutableMap()
                    if (inputs != null) {
                        inputs["shift"] = kotlinx.serialization.json.JsonPrimitive(config.shift)
                        shiftNode["inputs"] = JsonObject(inputs)
                        result[nodeId] = JsonObject(shiftNode)
                    }
                }
            }
        }
        
        if (!loadImageFound) {
            android.util.Log.e("VideoToVideoWorkflowParser", "❌ 未找到 LoadImage 节点！工作流节点列表: ${workflow.keys}")
        }
        
        android.util.Log.d("VideoToVideoWorkflowParser", "========== applyConfig 结束 ==========")
        
        return JsonObject(result)
    }
    
    /**
     * 从URL中提取文件名
     */
    private fun extractFilenameFromUrl(url: String): String {
        // 如果是本地文件路径
        if (url.startsWith("file://")) {
            return url.substringAfterLast("/").substringBefore("?")
        }
        
        // 如果是远程URL
        if (url.contains("?path=")) {
            val pathParam = url.substringAfterLast("?path=")
            return java.net.URLDecoder.decode(pathParam, "UTF-8").substringAfterLast("/")
        }
        
        // 其他情况，直接取最后一部分
        return url.substringAfterLast("/").substringBefore("?")
    }
    
}
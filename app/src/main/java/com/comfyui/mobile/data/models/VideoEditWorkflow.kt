package com.comfyui.mobile.data.models

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.booleanOrNull

/** 安全获取 JsonPrimitive，如果不是则返回 null */
private fun kotlinx.serialization.json.JsonElement?.safePrimitive(): JsonPrimitive? {
    return this as? JsonPrimitive
}

/**
 * 视频编辑工作流配置数据类
 */
data class VideoEditConfig(
    val inputVideoFilename: String = "",
    val inputVideoPath: String = "",
    val videoUrl: String = "",
    val videoPath: String = "",
    val prompt: String = "",
    val positivePrompt: String = "",
    val negativePrompt: String = "",
    val cfg: Float = 1.0f,
    val seed: Long = 666L,
    val steps: Int = 8,
    val samplerName: String = "euler_ancestral_cfg_pp",
    val loras: List<LoraConfig> = emptyList()  // Power Lora Loader 配置列表
)

/**
 * 视频编辑工作流解析器
 */
class VideoEditWorkflowParser {
    
    /**
     * 解析工作流JSON，提取配置参数
     */
    fun parseWorkflow(workflowJson: JsonObject): VideoEditConfig {
        var inputVideoFilename = ""
        var positivePrompt = ""
        var negativePrompt = ""
        var cfg = 1.0f
        var seed = 666L
        var steps = 8
        var samplerName = "euler_ancestral_cfg_pp"
        val loras = mutableListOf<LoraConfig>()
        
        // 遍历工作流节点
        for ((nodeId, nodeElement) in workflowJson) {
            val node = nodeElement.jsonObject
            val classType = node["class_type"]?.safePrimitive()?.contentOrNull ?: continue
            val inputs = node["inputs"]?.jsonObject ?: continue
            
            when (classType) {
                "LoadVideo" -> {
                    // 加载视频节点
                    inputVideoFilename = inputs["file"]?.safePrimitive()?.contentOrNull ?: ""
                }
                
                "CLIPTextEncode" -> {
                    // 正向提示词默认为空，负向提示词保留工作流默认值
                    val text = inputs["text"]?.safePrimitive()?.contentOrNull ?: ""
                    // 通过标题判断是否为负向提示词（硬编码节点ID兼容旧工作流）
                    val title = node["_meta"]?.jsonObject?.get("title")?.safePrimitive()?.contentOrNull ?: ""
                    if ((nodeId == "966" || title.contains("负向")) && text.isNotEmpty()) {
                        negativePrompt = text
                    }
                }
                
                "CFGGuider" -> {
                    // CFG引导器
                    cfg = inputs["cfg"]?.safePrimitive()?.floatOrNull ?: 1.0f
                }
                
                "RandomNoise" -> {
                    // 随机噪波节点
                    seed = inputs["noise_seed"]?.safePrimitive()?.longOrNull ?: 666L
                }
                
                "KSamplerSelect" -> {
                    // K采样器选择
                    samplerName = inputs["sampler_name"]?.safePrimitive()?.contentOrNull ?: "euler_ancestral_cfg_pp"
                }
                
                "KSampler" -> {
                    // 标准K采样器（V2V-bernini等工作流使用）
                    seed = inputs["seed"]?.safePrimitive()?.longOrNull ?: seed
                    val nodeSteps = inputs["steps"]?.safePrimitive()?.intOrNull
                    if (nodeSteps != null) steps = nodeSteps
                    cfg = inputs["cfg"]?.safePrimitive()?.floatOrNull ?: cfg
                }
                
                "Power Lora Loader (rgthree)" -> {
                    // 解析 Power Lora Loader 中的 LoRA 配置
                    // 遍历 inputs 中的所有 lora_N 条目
                    for ((key, value) in inputs) {
                        if (key.startsWith("lora_")) {
                            val loraObj = value.jsonObject
                            val on = loraObj["on"]?.safePrimitive()?.booleanOrNull ?: true
                            val loraPath = loraObj["lora"]?.safePrimitive()?.contentOrNull ?: ""
                            val strength = loraObj["strength"]?.safePrimitive()?.floatOrNull ?: 1.0f
                            if (loraPath.isNotEmpty()) {
                                loras.add(LoraConfig(
                                    isEnabled = on,
                                    loraPath = loraPath,
                                    strength = strength,
                                    displayName = loraPath.substringAfterLast("/").substringAfterLast("\\")
                                ))
                            }
                        }
                    }
                }
            }
        }
        
        return VideoEditConfig(
            inputVideoFilename = inputVideoFilename,
            positivePrompt = positivePrompt,
            negativePrompt = negativePrompt,
            cfg = cfg,
            seed = seed,
            steps = steps,
            samplerName = samplerName,
            loras = loras
        )
    }
    
    /**
     * 将配置应用到工作流模板
     * 通过 class_type 查找节点（而非硬编码节点ID），确保修改正确的节点
     */
    fun applyConfig(workflow: JsonObject, config: VideoEditConfig): JsonObject {
        val result = workflow.toMutableMap()
        
        android.util.Log.d("VideoEditWorkflowParser", "========== applyConfig 开始 ==========")
        android.util.Log.d("VideoEditWorkflowParser", "config.inputVideoFilename = '${config.inputVideoFilename}'")
        android.util.Log.d("VideoEditWorkflowParser", "config.inputVideoPath = '${config.inputVideoPath}'")
        android.util.Log.d("VideoEditWorkflowParser", "config.loras.size = ${config.loras.size}")
        config.loras.forEachIndexed { i, l ->
            android.util.Log.d("VideoEditWorkflowParser", "  config.loras[$i]: on=${l.isEnabled}, path='${l.loraPath}', strength=${l.strength}")
        }
        
        var loadVideoFound = false
        var positivePromptFound = false
        var negativePromptFound = false
        var cfgGuiderFound = false
        var randomNoiseFound = false
        var kSamplerFound = false
        var powerLoraFound = false
        
        // 遍历所有节点，按 class_type 查找并更新
        for ((nodeId, nodeElement) in workflow) {
            val node = nodeElement.jsonObject
            val classType = node["class_type"]?.safePrimitive()?.contentOrNull ?: continue
            
            when (classType) {
                "LoadVideo" -> {
                    val loadVideoNode = node.toMutableMap()
                    val inputs = loadVideoNode["inputs"]?.jsonObject?.toMutableMap()
                    if (inputs != null) {
                        val videoPath = config.inputVideoPath.ifEmpty { config.inputVideoFilename }
                        val originalFile = inputs["file"]?.safePrimitive()?.contentOrNull
                        android.util.Log.d("VideoEditWorkflowParser", "LoadVideo [节点$nodeId]: '$originalFile' → '$videoPath'")
                        inputs["file"] = kotlinx.serialization.json.JsonPrimitive(videoPath)
                        loadVideoNode["inputs"] = JsonObject(inputs)
                        result[nodeId] = JsonObject(loadVideoNode)
                        loadVideoFound = true
                    }
                }
                
                "CLIPTextEncode" -> {
                    // 通过节点ID区分正向/负向（parseWorkflow中已分析过）
                    // 根据标题或连接关系判断
                    val title = node["_meta"]?.jsonObject?.get("title")?.safePrimitive()?.contentOrNull ?: ""
                    if (nodeId == "967" || (title.contains("CLIP文本编码") && !title.contains("负向"))) {
                        // 正向提示词
                        val clipNode = node.toMutableMap()
                        val inputs = clipNode["inputs"]?.jsonObject?.toMutableMap()
                        if (inputs != null) {
                            val originalText = inputs["text"]?.safePrimitive()?.contentOrNull
                            android.util.Log.d("VideoEditWorkflowParser", "正向CLIP [节点$nodeId]: '${originalText?.take(30)}...' → '${config.positivePrompt.take(30)}...'")
                            inputs["text"] = kotlinx.serialization.json.JsonPrimitive(config.positivePrompt)
                            clipNode["inputs"] = JsonObject(inputs)
                            result[nodeId] = JsonObject(clipNode)
                            positivePromptFound = true
                        }
                    } else if (nodeId == "966" || title.contains("负向")) {
                        // 负向提示词
                        val clipNode = node.toMutableMap()
                        val inputs = clipNode["inputs"]?.jsonObject?.toMutableMap()
                        if (inputs != null) {
                            val originalText = inputs["text"]?.safePrimitive()?.contentOrNull
                            android.util.Log.d("VideoEditWorkflowParser", "负向CLIP [节点$nodeId]: '${originalText?.take(30)}...' → '${config.negativePrompt.take(30)}...'")
                            inputs["text"] = kotlinx.serialization.json.JsonPrimitive(config.negativePrompt)
                            clipNode["inputs"] = JsonObject(inputs)
                            result[nodeId] = JsonObject(clipNode)
                            negativePromptFound = true
                        }
                    }
                }
                
                "CFGGuider" -> {
                    val cfgNode = node.toMutableMap()
                    val inputs = cfgNode["inputs"]?.jsonObject?.toMutableMap()
                    if (inputs != null) {
                        val originalCfg = inputs["cfg"]?.safePrimitive()?.floatOrNull
                        android.util.Log.d("VideoEditWorkflowParser", "CFGGuider [节点$nodeId]: $originalCfg → ${config.cfg}")
                        inputs["cfg"] = kotlinx.serialization.json.JsonPrimitive(config.cfg)
                        cfgNode["inputs"] = JsonObject(inputs)
                        result[nodeId] = JsonObject(cfgNode)
                        cfgGuiderFound = true
                    }
                }
                
                "RandomNoise" -> {
                    val noiseNode = node.toMutableMap()
                    val inputs = noiseNode["inputs"]?.jsonObject?.toMutableMap()
                    if (inputs != null) {
                        val originalSeed = inputs["noise_seed"]?.safePrimitive()?.longOrNull
                        android.util.Log.d("VideoEditWorkflowParser", "RandomNoise [节点$nodeId]: $originalSeed → ${config.seed}")
                        inputs["noise_seed"] = kotlinx.serialization.json.JsonPrimitive(config.seed)
                        noiseNode["inputs"] = JsonObject(inputs)
                        result[nodeId] = JsonObject(noiseNode)
                        randomNoiseFound = true
                    }
                }
                
                "KSamplerSelect" -> {
                    val samplerNode = node.toMutableMap()
                    val inputs = samplerNode["inputs"]?.jsonObject?.toMutableMap()
                    if (inputs != null) {
                        val originalSampler = inputs["sampler_name"]?.safePrimitive()?.contentOrNull
                        android.util.Log.d("VideoEditWorkflowParser", "KSamplerSelect [节点$nodeId]: '$originalSampler' → '${config.samplerName}'")
                        inputs["sampler_name"] = kotlinx.serialization.json.JsonPrimitive(config.samplerName)
                        samplerNode["inputs"] = JsonObject(inputs)
                        result[nodeId] = JsonObject(samplerNode)
                        kSamplerFound = true
                    }
                }
                
                "KSampler" -> {
                    // 标准K采样器（V2V-bernini等工作流使用）
                    val ksNode = node.toMutableMap()
                    val inputs = ksNode["inputs"]?.jsonObject?.toMutableMap()
                    if (inputs != null) {
                        val origSeed = inputs["seed"]?.safePrimitive()?.longOrNull
                        val origSteps = inputs["steps"]?.safePrimitive()?.intOrNull
                        val origCfg = inputs["cfg"]?.safePrimitive()?.floatOrNull
                        android.util.Log.d("VideoEditWorkflowParser", "KSampler [节点$nodeId]: seed=$origSeed→${config.seed}, steps=$origSteps→${config.steps}, cfg=$origCfg→${config.cfg}")
                        inputs["seed"] = kotlinx.serialization.json.JsonPrimitive(config.seed)
                        inputs["steps"] = kotlinx.serialization.json.JsonPrimitive(config.steps)
                        inputs["cfg"] = kotlinx.serialization.json.JsonPrimitive(config.cfg)
                        ksNode["inputs"] = JsonObject(inputs)
                        result[nodeId] = JsonObject(ksNode)
                        kSamplerFound = true
                        cfgGuiderFound = true  // KSampler包含cfg
                        randomNoiseFound = true  // KSampler包含seed
                    }
                }
                // Power Lora Loader 节点的处理已由 LoraWorkflowHelper 统一接管
            }
        }
        
        // 检查是否找到所有关键节点
        if (!loadVideoFound) {
            android.util.Log.e("VideoEditWorkflowParser", "❌ 未找到 LoadVideo 节点！工作流节点列表: ${workflow.keys}")
        }
        if (!positivePromptFound) android.util.Log.w("VideoEditWorkflowParser", "⚠️ 未找到正向CLIPTextEncode节点")
        if (!negativePromptFound) android.util.Log.w("VideoEditWorkflowParser", "⚠️ 未找到负向CLIPTextEncode节点")
        if (!cfgGuiderFound) android.util.Log.w("VideoEditWorkflowParser", "⚠️ 未找到 CFGGuider 节点")
        if (!randomNoiseFound) android.util.Log.w("VideoEditWorkflowParser", "⚠️ 未找到 RandomNoise 节点")
        if (!kSamplerFound) android.util.Log.w("VideoEditWorkflowParser", "⚠️ 未找到 KSamplerSelect 节点")
        
        android.util.Log.d("VideoEditWorkflowParser", "========== applyConfig 结束 ==========")
        
        return JsonObject(result)
    }
}
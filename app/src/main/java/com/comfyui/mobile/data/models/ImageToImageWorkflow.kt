package com.comfyui.mobile.data.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

/**
 * 图生图工作流配置
 */
@Serializable
data class ImageToImageConfig(
    val prompt: String = "",
    val negativePrompt: String = "",
    val imageUrl: String = "",
    val imagePath: String = "",
    val seed: Long = 0,
    val steps: Int = 40,
    val cfg: Float = 4f,
    val samplerName: String = "euler",
    val scheduler: String = "simple",
    val denoise: Float = 1f,
    val width: Int = 0,
    val height: Int = 0,
    val shift: Float = 3.1f,
    val strength: Float = 1f
)

/**
 * 图生图工作流模板解析器
 */
class ImageToImageWorkflowParser {
    
    /**
     * 解析工作流JSON，提取可配置参数
     */
    fun parseWorkflow(workflowJson: JsonObject): ImageToImageConfig {
        var prompt = ""
        var negativePrompt = ""
        var imageUrl = ""
        var imagePath = ""
        var seed = 0L
        var steps = 40
        var cfg = 4f
        var samplerName = "euler"
        var scheduler = "simple"
        var denoise = 1f
        var width = 0
        var height = 0
        var shift = 3.1f
        var strength = 1f
        
        // 遍历所有节点
        workflowJson.forEach { (nodeId, node) ->
            val nodeObj = node.jsonObject
            val classType = nodeObj["class_type"]?.jsonPrimitive?.content ?: ""
            val inputs = nodeObj["inputs"]?.jsonObject ?: return@forEach
            
            when (classType) {
                // LoadImage 节点 - 图片输入
                "LoadImage" -> {
                    imagePath = inputs["image"]?.jsonPrimitive?.content ?: ""
                }
                
                // TextEncodeQwenImageEditPlus 节点 - 文本编码
                "TextEncodeQwenImageEditPlus" -> {
                    val promptText = inputs["prompt"]?.jsonPrimitive?.content ?: ""
                    val meta = nodeObj["_meta"]?.jsonObject
                    val title = meta?.get("title")?.jsonPrimitive?.content ?: ""
                    
                    // 根据标题区分正向和负向提示词
                    if (title.contains("Positive") || (!title.contains("Negative") && prompt.isEmpty())) {
                        prompt = promptText
                    } else {
                        negativePrompt = promptText
                    }
                }
                
                // KSampler 节点 - 采样器配置
                "KSampler" -> {
                    seed = inputs["seed"]?.jsonPrimitive?.long ?: 0L
                    steps = inputs["steps"]?.jsonPrimitive?.int ?: 40
                    cfg = inputs["cfg"]?.jsonPrimitive?.float ?: 4f
                    samplerName = inputs["sampler_name"]?.jsonPrimitive?.content ?: "euler"
                    scheduler = inputs["scheduler"]?.jsonPrimitive?.content ?: "simple"
                    denoise = inputs["denoise"]?.jsonPrimitive?.float ?: 1f
                }
                
                // ModelSamplingAuraFlow 节点 - 采样算法配置
                "ModelSamplingAuraFlow" -> {
                    shift = inputs["shift"]?.jsonPrimitive?.float ?: 3.1f
                }
                
                // CFGNorm 节点 - CFG归一化配置
                "CFGNorm" -> {
                    strength = inputs["strength"]?.jsonPrimitive?.float ?: 1f
                }
            }
        }
        
        return ImageToImageConfig(
            prompt = prompt,
            negativePrompt = negativePrompt,
            imageUrl = imageUrl,
            imagePath = imagePath,
            seed = seed,
            steps = steps,
            cfg = cfg,
            samplerName = samplerName,
            scheduler = scheduler,
            denoise = denoise,
            width = width,
            height = height,
            shift = shift,
            strength = strength
        )
    }
    
    /**
     * 将配置应用到工作流模板
     */
    fun applyConfig(
        workflowTemplate: JsonObject,
        config: ImageToImageConfig,
        uploadedImageUrl: String? = null
    ): JsonObject {
        val result = mutableMapOf<String, JsonElement>()
        
        workflowTemplate.forEach { (nodeId, node) ->
            val nodeObj = node.jsonObject.toMutableMap()
            val classType = nodeObj["class_type"]?.jsonPrimitive?.content ?: ""
            val inputs = (nodeObj["inputs"]?.jsonObject ?: buildJsonObject {}).toMutableMap()
            
            when (classType) {
                // LoadImage 节点 - 更新图片路径
                "LoadImage" -> {
                    if (uploadedImageUrl != null) {
                        // 从URL中提取文件名
                        // URL格式: http://host:port/api/inputs/file?path=filename.jpg
                        val pathParam = uploadedImageUrl.substringAfterLast("?path=")
                        val filename = if (pathParam.isNotEmpty()) {
                            // 解码URL编码的文件名
                            java.net.URLDecoder.decode(pathParam, "UTF-8")
                        } else {
                            // 备用方案：从路径中提取
                            uploadedImageUrl.substringAfterLast("/").substringBefore("?")
                        }
                        inputs["image"] = JsonPrimitive(filename)
                    } else if (config.imagePath.isNotEmpty()) {
                        inputs["image"] = JsonPrimitive(config.imagePath)
                    }
                }
                
                // TextEncodeQwenImageEditPlus 节点 - 更新提示词
                "TextEncodeQwenImageEditPlus" -> {
                    val meta = nodeObj["_meta"]?.jsonObject
                    val title = meta?.get("title")?.jsonPrimitive?.content ?: ""
                    
                    if (title.contains("Positive") || (!title.contains("Negative") && config.negativePrompt.isEmpty())) {
                        inputs["prompt"] = JsonPrimitive(config.prompt)
                    } else {
                        inputs["prompt"] = JsonPrimitive(config.negativePrompt)
                    }
                }
                
                // KSampler 节点 - 更新采样器配置
                "KSampler" -> {
                    inputs["seed"] = JsonPrimitive(config.seed)
                    inputs["steps"] = JsonPrimitive(config.steps)
                    inputs["cfg"] = JsonPrimitive(config.cfg)
                    inputs["sampler_name"] = JsonPrimitive(config.samplerName)
                    inputs["scheduler"] = JsonPrimitive(config.scheduler)
                    inputs["denoise"] = JsonPrimitive(config.denoise)
                }
                
                // ModelSamplingAuraFlow 节点 - 更新shift参数
                "ModelSamplingAuraFlow" -> {
                    inputs["shift"] = JsonPrimitive(config.shift)
                }
                
                // CFGNorm 节点 - 更新strength参数
                "CFGNorm" -> {
                    inputs["strength"] = JsonPrimitive(config.strength)
                }
            }
            
            nodeObj["inputs"] = JsonObject(inputs)
            result[nodeId] = JsonObject(nodeObj)
        }
        
        return JsonObject(result)
    }
    
    /**
     * 获取可用的采样器列表
     */
    fun getAvailableSamplers(): List<String> {
        return listOf(
            "euler",
            "euler_ancestral",
            "heun",
            "heunpp2",
            "dpm_2",
            "dpm_2_ancestral",
            "lms",
            "dpm_fast",
            "dpm_adaptive",
            "dpmpp_2s_ancestral",
            "dpmpp_sde",
            "dpmpp_sde_gpu",
            "dpmpp_2m",
            "dpmpp_2m_sde",
            "dpmpp_2m_sde_gpu",
            "dpmpp_3m_sde",
            "dpmpp_3m_sde_gpu",
            "ddim",
            "ddim_uniform",
            "uni_pc",
            "uni_pc_bh2"
        )
    }
    
    /**
     * 获取可用的调度器列表
     */
    fun getAvailableSchedulers(): List<String> {
        return listOf(
            "normal",
            "karras",
            "exponential",
            "sgm_uniform",
            "simple",
            "ddim_uniform",
            "beta"
        )
    }
}
package com.comfyui.mobile.data.local

import com.comfyui.mobile.data.models.LoraEntry
import com.comfyui.mobile.data.models.MobileFieldType
import com.comfyui.mobile.data.models.MobileNodeField
import com.comfyui.mobile.data.models.MobileWorkflowItem
import com.comfyui.mobile.data.models.WorkflowCategory
import com.comfyui.mobile.ui.i18n.AppI18n.tr
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * 解析 mobile- 工作流文件名、mobile- 输入节点及 /object_info Schema
 */
object MobileWorkflowParser {

    private const val MOBILE_PREFIX = "mobile-"

    /**
     * 解析工作流文件列表，仅保留以 mobile- 开头的 .json 文件
     */
    fun parseWorkflowList(files: List<String>, dir: String): List<MobileWorkflowItem> {
        return files.mapNotNull { rawPath ->
            val cleanPath = rawPath.trimStart('/')
            val filename = cleanPath.substringAfterLast('/')
            if (!filename.endsWith(".json", ignoreCase = true)) return@mapNotNull null
            if (!filename.startsWith(MOBILE_PREFIX, ignoreCase = true)) return@mapNotNull null

            val relativePath = if (cleanPath.contains('/')) cleanPath else "$dir/$filename"
            val baseName = filename.removeSuffix(".json").removeSuffix(".JSON")
            val withoutPrefix = baseName.substring(MOBILE_PREFIX.length)
            val parts = withoutPrefix.split("-", limit = 2)
            val category = if (parts.isNotEmpty()) WorkflowCategory.fromCode(parts[0]) else WorkflowCategory.OTHER
            val displayName = if (parts.size > 1 && parts[1].isNotBlank()) parts[1] else withoutPrefix

            MobileWorkflowItem(
                relativePath = relativePath,
                filename = filename,
                category = category,
                displayName = displayName
            )
        }.sortedWith(compareBy({ it.category.ordinal }, { it.displayName.lowercase() }))
    }

    /**
     * 遍历工作流 JSON，筛选 _meta.title 以 mobile- 开头的节点，结合 /object_info 自动生成控件描述
     */
    fun parseFields(workflowJson: JsonObject, objectInfo: JsonObject?): List<MobileNodeField> {
        val result = mutableListOf<MobileNodeField>()

        workflowJson.entries.forEach { (nodeId, element) ->
            val nodeObj = element as? JsonObject ?: return@forEach
            val metaTitle = nodeObj["_meta"]?.jsonObject?.get("title")?.jsonPrimitive?.content ?: ""
            if (!metaTitle.startsWith(MOBILE_PREFIX, ignoreCase = true)) return@forEach

            val displayTitle = metaTitle.substring(MOBILE_PREFIX.length).trim().ifBlank { tr("参数 $nodeId", "Param $nodeId") }
            val classType = nodeObj["class_type"]?.jsonPrimitive?.content ?: ""
            val inputs = nodeObj["inputs"]?.jsonObject ?: return@forEach

            // 特殊节点：Power Lora Loader (rgthree) 多选器
            if (classType.contains("Power Lora Loader", ignoreCase = true)) {
                val existingLoras = inputs.entries
                    .filter { (k, v) -> k.startsWith("lora_", ignoreCase = true) && v is JsonObject }
                    .sortedBy { it.key }
                    .mapNotNull { (_, v) ->
                        val obj = v as JsonObject
                        val loraName = obj["lora"]?.jsonPrimitive?.content ?: return@mapNotNull null
                        val on = obj["on"]?.jsonPrimitive?.booleanOrNull ?: true
                        val strength = obj["strength"]?.jsonPrimitive?.doubleOrNull ?: 1.0
                        LoraEntry(on = on, lora = loraName, strength = strength)
                    }
                val loraOptions = extractAvailableLoras(objectInfo)
                result.add(
                    MobileNodeField(
                        id = "${nodeId}_loras",
                        nodeId = nodeId,
                        classType = classType,
                        nodeTitle = displayTitle,
                        inputKey = "__loras__",
                        fieldType = MobileFieldType.LORA_LIST,
                        value = existingLoras,
                        options = loraOptions
                    )
                )
                return@forEach
            }

            // 特殊节点：MiniMaxH3Director (导演台全能节点) 根据 fl2v / v2v 自动提取对应参数
            if (classType.equals("MiniMaxH3Director", ignoreCase = true)) {
                val rawTimeline = (inputs["timeline_data"] as? JsonPrimitive)?.content
                val tlObj = rawTimeline?.let { runCatching { Json.parseToJsonElement(it).jsonObject }.getOrNull() }
                val outObj = tlObj?.get("output")?.jsonObject
                val taskTypeStr = (inputs["task_type"] as? JsonPrimitive)?.content ?: ""
                val timelineMode = tlObj?.get("timelineMode")?.jsonPrimitive?.content ?: ""
                val isFl2v = timelineMode.equals("fl2v", ignoreCase = true) ||
                    taskTypeStr.startsWith("fl2v", ignoreCase = true) ||
                    taskTypeStr.contains("首尾帧")
                val isR2v = !isFl2v && (
                    timelineMode.equals("r2v", ignoreCase = true) ||
                        taskTypeStr.startsWith("r2v", ignoreCase = true) ||
                        taskTypeStr.contains("参考主体")
                    )
                val isI2v = !isFl2v && !isR2v && (
                    timelineMode.equals("i2v", ignoreCase = true) ||
                        taskTypeStr.startsWith("i2v", ignoreCase = true) ||
                        taskTypeStr.contains("图生视频")
                    )
                val isT2v = !isFl2v && !isR2v && !isI2v && (
                    timelineMode.equals("t2v", ignoreCase = true) ||
                        taskTypeStr.startsWith("t2v", ignoreCase = true) ||
                        taskTypeStr.contains("文生视频")
                    )

                val globalPrompt = (inputs["global_prompt"] as? JsonPrimitive)?.content ?: ""
                val fps = tlObj?.get("frameRate")?.jsonPrimitive?.intOrNull
                    ?: (inputs["frame_rate"] as? JsonPrimitive)?.intOrNull ?: 24

                if (isT2v || isI2v) {
                    if (isI2v) {
                        result.add(
                            MobileNodeField(
                                id = "${nodeId}___director_start_image__",
                                nodeId = nodeId,
                                classType = classType,
                                nodeTitle = tr("输入图片", "Input Image"),
                                inputKey = "__director_start_image__",
                                fieldType = MobileFieldType.IMAGE,
                                value = ""
                            )
                        )
                    }
                    result.add(
                        MobileNodeField(
                            id = "${nodeId}_global_prompt",
                            nodeId = nodeId,
                            classType = classType,
                            nodeTitle = tr("提示词", "Prompt"),
                            inputKey = "global_prompt",
                            fieldType = MobileFieldType.PROMPT,
                            value = globalPrompt
                        )
                    )
                    val wsKey = if (isT2v) "t2v" else "i2v"
                    val segDuration = tlObj?.get("batchWorkspaces")?.jsonObject
                        ?.get(wsKey)?.jsonObject
                        ?.get("segments")?.jsonArray?.firstOrNull()?.jsonObject
                        ?.get("durationSec")?.jsonPrimitive?.intOrNull
                        ?: tlObj?.get("segments")?.jsonArray?.firstOrNull()?.jsonObject
                            ?.get("durationSec")?.jsonPrimitive?.intOrNull
                        ?: tlObj?.get("durationSec")?.jsonPrimitive?.intOrNull
                        ?: if (isT2v) 10 else 5
                    result.add(
                        MobileNodeField(
                            id = "${nodeId}___director_duration_sec__",
                            nodeId = nodeId,
                            classType = classType,
                            nodeTitle = tr("时长 (秒)", "Duration (s)"),
                            inputKey = "__director_duration_sec__",
                            fieldType = MobileFieldType.INT_NUMBER,
                            value = segDuration
                        )
                    )

                    val rawRatio = outObj?.get("aspectRatio")?.jsonPrimitive?.content ?: "16:9 (宽屏)"
                    val baseRatios = listOf(
                        "1:1 (方形)",
                        "2:3 (竖版照片)",
                        "3:2 (横版照片)",
                        "3:4 (竖版标准)",
                        "4:3 (标准)",
                        "9:16 (竖屏)",
                        "16:9 (宽屏)",
                        "21:9 (超宽)"
                    )
                    val ratioOptions = if (baseRatios.any { it == rawRatio }) baseRatios else listOf(rawRatio) + baseRatios
                    result.add(
                        MobileNodeField(
                            id = "${nodeId}___director_aspect_ratio__",
                            nodeId = nodeId,
                            classType = classType,
                            nodeTitle = tr("分辨率比例", "Aspect Ratio"),
                            inputKey = "__director_aspect_ratio__",
                            fieldType = MobileFieldType.COMBO,
                            value = rawRatio,
                            options = ratioOptions
                        )
                    )

                    val megapixels = outObj?.get("megapixels")?.jsonPrimitive?.doubleOrNull ?: 1.0
                    result.add(
                        MobileNodeField(
                            id = "${nodeId}___director_megapixels__",
                            nodeId = nodeId,
                            classType = classType,
                            nodeTitle = tr("百万像素", "Megapixels"),
                            inputKey = "__director_megapixels__",
                            fieldType = MobileFieldType.FLOAT_SLIDER,
                            value = megapixels,
                            min = 0.1,
                            max = 2.0,
                            step = 0.1
                        )
                    )

                    result.add(
                        MobileNodeField(
                            id = "${nodeId}___director_frame_rate__",
                            nodeId = nodeId,
                            classType = classType,
                            nodeTitle = tr("帧率", "FPS"),
                            inputKey = "__director_frame_rate__",
                            fieldType = MobileFieldType.INT_NUMBER,
                            value = fps
                        )
                    )
                    return@forEach
                }

                if (isR2v) {
                    for (i in 1..9) {
                        result.add(
                            MobileNodeField(
                                id = "${nodeId}___director_ref_image_${i}__",
                                nodeId = nodeId,
                                classType = classType,
                                nodeTitle = tr("参考图 $i", "Ref Image $i"),
                                inputKey = "__director_ref_image_${i}__",
                                fieldType = MobileFieldType.IMAGE,
                                value = ""
                            )
                        )
                    }
                    for (i in 1..3) {
                        result.add(
                            MobileNodeField(
                                id = "${nodeId}___director_ref_video_${i}__",
                                nodeId = nodeId,
                                classType = classType,
                                nodeTitle = tr("参考视频 $i", "Ref Video $i"),
                                inputKey = "__director_ref_video_${i}__",
                                fieldType = MobileFieldType.VIDEO,
                                value = ""
                            )
                        )
                    }
                    for (i in 1..3) {
                        result.add(
                            MobileNodeField(
                                id = "${nodeId}___director_ref_audio_${i}__",
                                nodeId = nodeId,
                                classType = classType,
                                nodeTitle = tr("参考音频 $i", "Ref Audio $i"),
                                inputKey = "__director_ref_audio_${i}__",
                                fieldType = MobileFieldType.AUDIO,
                                value = ""
                            )
                        )
                    }
                    result.add(
                        MobileNodeField(
                            id = "${nodeId}_global_prompt",
                            nodeId = nodeId,
                            classType = classType,
                            nodeTitle = tr("提示词", "Prompt"),
                            inputKey = "global_prompt",
                            fieldType = MobileFieldType.PROMPT,
                            value = globalPrompt
                        )
                    )

                    val segDuration = tlObj?.get("segments")?.jsonArray?.firstOrNull()?.jsonObject
                        ?.get("durationSec")?.jsonPrimitive?.intOrNull
                        ?: tlObj?.get("durationSec")?.jsonPrimitive?.intOrNull
                        ?: 6
                    result.add(
                        MobileNodeField(
                            id = "${nodeId}___director_duration_sec__",
                            nodeId = nodeId,
                            classType = classType,
                            nodeTitle = tr("时长 (秒)", "Duration (s)"),
                            inputKey = "__director_duration_sec__",
                            fieldType = MobileFieldType.INT_NUMBER,
                            value = segDuration
                        )
                    )

                    val rawRatio = outObj?.get("aspectRatio")?.jsonPrimitive?.content ?: "16:9 (宽屏)"
                    val baseRatios = listOf(
                        "1:1 (方形)",
                        "2:3 (竖版照片)",
                        "3:2 (横版照片)",
                        "3:4 (竖版标准)",
                        "4:3 (标准)",
                        "9:16 (竖屏)",
                        "16:9 (宽屏)",
                        "21:9 (超宽)"
                    )
                    val ratioOptions = if (baseRatios.any { it == rawRatio }) baseRatios else listOf(rawRatio) + baseRatios
                    result.add(
                        MobileNodeField(
                            id = "${nodeId}___director_aspect_ratio__",
                            nodeId = nodeId,
                            classType = classType,
                            nodeTitle = tr("分辨率比例", "Aspect Ratio"),
                            inputKey = "__director_aspect_ratio__",
                            fieldType = MobileFieldType.COMBO,
                            value = rawRatio,
                            options = ratioOptions
                        )
                    )

                    val megapixels = outObj?.get("megapixels")?.jsonPrimitive?.doubleOrNull ?: 1.0
                    result.add(
                        MobileNodeField(
                            id = "${nodeId}___director_megapixels__",
                            nodeId = nodeId,
                            classType = classType,
                            nodeTitle = tr("百万像素", "Megapixels"),
                            inputKey = "__director_megapixels__",
                            fieldType = MobileFieldType.FLOAT_SLIDER,
                            value = megapixels,
                            min = 0.1,
                            max = 2.0,
                            step = 0.1
                        )
                    )

                    result.add(
                        MobileNodeField(
                            id = "${nodeId}___director_frame_rate__",
                            nodeId = nodeId,
                            classType = classType,
                            nodeTitle = tr("帧率", "FPS"),
                            inputKey = "__director_frame_rate__",
                            fieldType = MobileFieldType.INT_NUMBER,
                            value = fps
                        )
                    )
                    return@forEach
                }

                if (isFl2v) {
                    result.add(
                        MobileNodeField(
                            id = "${nodeId}___director_start_image__",
                            nodeId = nodeId,
                            classType = classType,
                            nodeTitle = tr("首帧图 1", "First Frame 1"),
                            inputKey = "__director_start_image__",
                            fieldType = MobileFieldType.IMAGE,
                            value = ""
                        )
                    )
                    result.add(
                        MobileNodeField(
                            id = "${nodeId}___director_end_image__",
                            nodeId = nodeId,
                            classType = classType,
                            nodeTitle = tr("尾帧图 2", "Last Frame 2"),
                            inputKey = "__director_end_image__",
                            fieldType = MobileFieldType.IMAGE,
                            value = ""
                        )
                    )
                    result.add(
                        MobileNodeField(
                            id = "${nodeId}_global_prompt",
                            nodeId = nodeId,
                            classType = classType,
                            nodeTitle = tr("提示词", "Prompt"),
                            inputKey = "global_prompt",
                            fieldType = MobileFieldType.PROMPT,
                            value = globalPrompt
                        )
                    )

                    val durationSec = tlObj?.get("durationSec")?.jsonPrimitive?.intOrNull ?: 5
                    result.add(
                        MobileNodeField(
                            id = "${nodeId}___director_duration_sec__",
                            nodeId = nodeId,
                            classType = classType,
                            nodeTitle = tr("时长 (秒)", "Duration (s)"),
                            inputKey = "__director_duration_sec__",
                            fieldType = MobileFieldType.INT_NUMBER,
                            value = durationSec
                        )
                    )

                    val rawRatio = outObj?.get("aspectRatio")?.jsonPrimitive?.content ?: "16:9 (宽屏)"
                    val baseRatios = listOf(
                        "1:1 (方形)",
                        "2:3 (竖版照片)",
                        "3:2 (横版照片)",
                        "3:4 (竖版标准)",
                        "4:3 (标准)",
                        "9:16 (竖屏)",
                        "16:9 (宽屏)",
                        "21:9 (超宽)"
                    )
                    val ratioOptions = if (baseRatios.any { it == rawRatio }) baseRatios else listOf(rawRatio) + baseRatios
                    result.add(
                        MobileNodeField(
                            id = "${nodeId}___director_aspect_ratio__",
                            nodeId = nodeId,
                            classType = classType,
                            nodeTitle = tr("分辨率比例", "Aspect Ratio"),
                            inputKey = "__director_aspect_ratio__",
                            fieldType = MobileFieldType.COMBO,
                            value = rawRatio,
                            options = ratioOptions
                        )
                    )

                    val megapixels = outObj?.get("megapixels")?.jsonPrimitive?.doubleOrNull ?: 1.0
                    result.add(
                        MobileNodeField(
                            id = "${nodeId}___director_megapixels__",
                            nodeId = nodeId,
                            classType = classType,
                            nodeTitle = tr("百万像素", "Megapixels"),
                            inputKey = "__director_megapixels__",
                            fieldType = MobileFieldType.FLOAT_SLIDER,
                            value = megapixels,
                            min = 0.1,
                            max = 2.0,
                            step = 0.1
                        )
                    )

                    result.add(
                        MobileNodeField(
                            id = "${nodeId}___director_frame_rate__",
                            nodeId = nodeId,
                            classType = classType,
                            nodeTitle = tr("帧率", "FPS"),
                            inputKey = "__director_frame_rate__",
                            fieldType = MobileFieldType.INT_NUMBER,
                            value = fps
                        )
                    )
                    return@forEach
                }

                // v2v 模式
                result.add(
                    MobileNodeField(
                        id = "${nodeId}___director_video__",
                        nodeId = nodeId,
                        classType = classType,
                        nodeTitle = tr("加载视频", "Load Video"),
                        inputKey = "__director_video__",
                        fieldType = MobileFieldType.VIDEO,
                        value = ""
                    )
                )
                result.add(
                    MobileNodeField(
                        id = "${nodeId}_global_prompt",
                        nodeId = nodeId,
                        classType = classType,
                        nodeTitle = tr("提示词", "Prompt"),
                        inputKey = "global_prompt",
                        fieldType = MobileFieldType.PROMPT,
                        value = globalPrompt
                    )
                )

                val longEdge = outObj?.get("longEdge")?.jsonPrimitive?.intOrNull
                    ?: (inputs["ref_max_size"] as? JsonPrimitive)?.intOrNull ?: 1440
                result.add(
                    MobileNodeField(
                        id = "${nodeId}___director_long_edge__",
                        nodeId = nodeId,
                        classType = classType,
                        nodeTitle = tr("最长边", "Longest Edge"),
                        inputKey = "__director_long_edge__",
                        fieldType = MobileFieldType.INT_NUMBER,
                        value = longEdge
                    )
                )

                val rawMode = outObj?.get("mode")?.jsonPrimitive?.content ?: "long_edge"
                val modeOptions = listOf("long_edge (最长边缩放)", "fixed (固定尺寸)", "aspect_ratio (宽高比)")
                val selectedMode = modeOptions.firstOrNull { it.startsWith(rawMode) } ?: modeOptions.first()
                result.add(
                    MobileNodeField(
                        id = "${nodeId}___director_output_mode__",
                        nodeId = nodeId,
                        classType = classType,
                        nodeTitle = tr("输出模式", "Output Mode"),
                        inputKey = "__director_output_mode__",
                        fieldType = MobileFieldType.COMBO,
                        value = selectedMode,
                        options = modeOptions
                    )
                )

                result.add(
                    MobileNodeField(
                        id = "${nodeId}___director_frame_rate__",
                        nodeId = nodeId,
                        classType = classType,
                        nodeTitle = tr("帧率", "FPS"),
                        inputKey = "__director_frame_rate__",
                        fieldType = MobileFieldType.INT_NUMBER,
                        value = fps
                    )
                )

                val rawAudio = outObj?.get("audioMode")?.jsonPrimitive?.content ?: "source"
                val audioOptions = listOf("source (保留原声)", "generate (AI生成)", "none (静音)")
                val selectedAudio = audioOptions.firstOrNull { it.startsWith(rawAudio) } ?: audioOptions.first()
                result.add(
                    MobileNodeField(
                        id = "${nodeId}___director_audio_mode__",
                        nodeId = nodeId,
                        classType = classType,
                        nodeTitle = tr("声音", "Audio"),
                        inputKey = "__director_audio_mode__",
                        fieldType = MobileFieldType.COMBO,
                        value = selectedAudio,
                        options = audioOptions
                    )
                )
                return@forEach
            }

            // 特殊节点：视频加载节点 (VHS_LoadVideo / LoadVideo) 仅暴露视频上传按钮，隐藏 force_rate/format 等附属参数
            if (classType.contains("LoadVideo", ignoreCase = true)) {
                val videoKey = when {
                    inputs.containsKey("video") -> "video"
                    inputs.containsKey("file") -> "file"
                    else -> null
                }
                if (videoKey != null && inputs[videoKey] is JsonPrimitive) {
                    result.add(
                        MobileNodeField(
                            id = "${nodeId}_${videoKey}",
                            nodeId = nodeId,
                            classType = classType,
                            nodeTitle = displayTitle,
                            inputKey = videoKey,
                            fieldType = MobileFieldType.VIDEO,
                            value = ""
                        )
                    )
                    return@forEach
                }
            }

            val nodeSchema = objectInfo?.get(classType)?.jsonObject?.get("input")?.jsonObject
            val requiredSchema = nodeSchema?.get("required")?.jsonObject
            val optionalSchema = nodeSchema?.get("optional")?.jsonObject

            // 特殊节点：CLIPLoader 仅暴露 clip 类型 (type) 选择，隐藏 clip_name 与 device
            if (classType.equals("CLIPLoader", ignoreCase = true)) {
                val typePrim = inputs["type"] as? JsonPrimitive
                if (typePrim != null) {
                    val schemaEntry = requiredSchema?.get("type") ?: optionalSchema?.get("type")
                    buildField(
                        nodeId = nodeId,
                        classType = classType,
                        nodeTitle = displayTitle,
                        inputKey = "type",
                        rawValue = typePrim,
                        schemaEntry = schemaEntry
                    )?.let { result.add(it) }
                }
                return@forEach
            }

            // 特殊节点：TextGenerateV2 仅暴露 温度 (sampling_mode.temperature) 与 最大长度 (max_length)
            if (classType.equals("TextGenerateV2", ignoreCase = true)) {
                val tempPrim = inputs["sampling_mode.temperature"] as? JsonPrimitive
                if (tempPrim != null) {
                    val schemaEntry = requiredSchema?.get("sampling_mode.temperature")
                        ?: optionalSchema?.get("sampling_mode.temperature")
                    val tempField = if (schemaEntry != null) {
                        buildField(
                            nodeId = nodeId,
                            classType = classType,
                            nodeTitle = "$displayTitle · ${tr("温度", "Temperature")}",
                            inputKey = "sampling_mode.temperature",
                            rawValue = tempPrim,
                            schemaEntry = schemaEntry
                        )
                    } else {
                        MobileNodeField(
                            id = "${nodeId}_sampling_mode.temperature",
                            nodeId = nodeId,
                            classType = classType,
                            nodeTitle = "$displayTitle · ${tr("温度", "Temperature")}",
                            inputKey = "sampling_mode.temperature",
                            fieldType = MobileFieldType.FLOAT_SLIDER,
                            value = tempPrim.doubleOrNull ?: 0.7,
                            min = 0.0,
                            max = 2.0,
                            step = 0.05
                        )
                    }
                    if (tempField != null) {
                        result.add(tempField)
                    }
                }

                val maxLenPrim = inputs["max_length"] as? JsonPrimitive
                if (maxLenPrim != null) {
                    val schemaEntry = requiredSchema?.get("max_length") ?: optionalSchema?.get("max_length")
                    buildField(
                        nodeId = nodeId,
                        classType = classType,
                        nodeTitle = "$displayTitle · ${tr("最大长度", "Max Tokens")}",
                        inputKey = "max_length",
                        rawValue = maxLenPrim,
                        schemaEntry = schemaEntry
                    )?.let { result.add(it) }
                }
                return@forEach
            }

            // 特殊节点：JoyCaptionBeta1ExtraOptions 翻译反推风格开关并保留全部选项
            if (classType.contains("JoyCaptionBeta1ExtraOptions", ignoreCase = true)) {
                val styleLabels = linkedMapOf(
                    "refer_character_name" to tr("使用指定角色名", "Use Specific Character Name"),
                    "character_name" to tr("指定角色名称", "Character Name"),
                    "exclude_people_info" to tr("排除人物固有信息", "Exclude People Info"),
                    "include_lighting" to tr("包含光照与氛围光", "Include Lighting"),
                    "include_camera_angle" to tr("包含拍摄角度", "Include Camera Angle"),
                    "include_watermark" to tr("包含水印描述", "Include Watermark"),
                    "include_JPEG_artifacts" to tr("包含压缩伪影", "Include JPEG Artifacts"),
                    "include_exif" to tr("包含 EXIF 信息", "Include EXIF"),
                    "exclude_sexual" to tr("排除性感/色情描述", "Exclude Sexual"),
                    "exclude_image_resolution" to tr("排除图像分辨率", "Exclude Image Resolution"),
                    "include_aesthetic_quality" to tr("包含美学质量评价", "Include Aesthetic Quality"),
                    "include_composition_style" to tr("包含构图风格", "Include Composition Style"),
                    "exclude_text" to tr("排除文字/Logo/签名", "Exclude Text/Logo"),
                    "specify_depth_field" to tr("明确景深描述", "Specify Depth of Field"),
                    "specify_lighting_sources" to tr("明确光源种类与位置", "Specify Lighting Sources"),
                    "do_not_use_ambiguous_language" to tr("禁用模糊表述", "No Ambiguous Language"),
                    "include_nsfw" to tr("允许 NSFW 内容", "Include NSFW"),
                    "only_describe_most_important_elements" to tr("仅描述核心元素", "Core Elements Only"),
                    "do_not_include_artist_name_or_title" to tr("排除艺术家/作品名", "Exclude Artist/Title"),
                    "identify_image_orientation" to tr("识别图像方向", "Identify Orientation"),
                    "use_vulgar_slang_and_profanity" to tr("允许粗俗/俚语", "Allow Slang & Profanity"),
                    "do_not_use_polite_euphemisms" to tr("禁用委婉语", "No Polite Euphemisms"),
                    "include_character_age" to tr("明确人物年龄", "Include Character Age"),
                    "include_camera_shot_type" to tr("包含景别类型", "Include Shot Type"),
                    "exclude_mood_feeling" to tr("排除情绪与氛围", "Exclude Mood/Feeling"),
                    "include_camera_vantage_height" to tr("包含机位高度", "Include Vantage Height"),
                    "mention_watermark" to tr("明确提及水印", "Mention Watermark"),
                    "avoid_meta_descriptive_phrases" to tr("禁用元描述废话", "Avoid Meta Phrases")
                )
                styleLabels.forEach { (key, label) ->
                    val prim = inputs[key] as? JsonPrimitive ?: return@forEach
                    val schemaEntry = requiredSchema?.get(key) ?: optionalSchema?.get(key)
                    buildField(
                        nodeId = nodeId,
                        classType = classType,
                        nodeTitle = label,
                        inputKey = key,
                        rawValue = prim,
                        schemaEntry = schemaEntry
                    )?.let { result.add(it) }
                }
                return@forEach
            }

            // 特殊节点：JoyCaptionBeta1 仅抛出必要配置项，隐藏 top_p / top_k / user_prompt
            if (classType.equals("LayerUtility: JoyCaptionBeta1", ignoreCase = true) ||
                classType.equals("JoyCaptionBeta1", ignoreCase = true)
            ) {
                val necessaryKeys = listOf(
                    "caption_type" to tr("反推类型", "Caption Type"),
                    "caption_length" to tr("反推长度", "Caption Length"),
                    "max_new_tokens" to tr("最大长度", "Max Tokens"),
                    "temperature" to tr("温度", "Temperature")
                )
                necessaryKeys.forEach { (key, label) ->
                    val prim = inputs[key] as? JsonPrimitive ?: return@forEach
                    val schemaEntry = requiredSchema?.get(key) ?: optionalSchema?.get(key)
                    buildField(
                        nodeId = nodeId,
                        classType = classType,
                        nodeTitle = "$displayTitle · $label",
                        inputKey = key,
                        rawValue = prim,
                        schemaEntry = schemaEntry
                    )?.let { result.add(it) }
                }
                return@forEach
            }

            val literalInputs = inputs.entries.filter { (key, valEl) ->
                valEl is JsonPrimitive && !isIgnoredInternalInput(classType, key)
            }
            val hasMultipleInputs = literalInputs.size > 1

            literalInputs.forEach { (inputKey, inputVal) ->
                val prim = inputVal as JsonPrimitive
                val fieldLabel = if (hasMultipleInputs) {
                    "$displayTitle · ${friendlyKeyLabel(inputKey)}"
                } else {
                    displayTitle
                }

                val schemaEntry = requiredSchema?.get(inputKey) ?: optionalSchema?.get(inputKey)
                val field = buildField(
                    nodeId = nodeId,
                    classType = classType,
                    nodeTitle = fieldLabel,
                    inputKey = inputKey,
                    rawValue = prim,
                    schemaEntry = schemaEntry
                )
                if (field != null) {
                    result.add(field)
                }
            }
        }

        // 排序：媒体输入(按标题末尾数字自然排序) -> 提示词 -> 其他参数
        return result.sortedWith(
            compareBy<MobileNodeField> {
                when {
                    it.isMedia -> 0
                    it.isPrompt -> 1
                    else -> 2
                }
            }.thenBy {
                if (it.isMedia) extractTrailingNumber(it.nodeTitle) else Int.MAX_VALUE
            }.thenBy { it.nodeId.toIntOrNull() ?: Int.MAX_VALUE }
        )
    }

    private fun buildField(
        nodeId: String,
        classType: String,
        nodeTitle: String,
        inputKey: String,
        rawValue: JsonPrimitive,
        schemaEntry: JsonElement?
    ): MobileNodeField? {
        val id = "${nodeId}_${inputKey}"
        val schemaArray = schemaEntry as? JsonArray
        val firstSchema = schemaArray?.firstOrNull()
        val configObj = schemaArray?.getOrNull(1) as? JsonObject

        // 1. 判断媒体上传节点 (图片 / 视频)
        val lowerClass = classType.lowercase()
        val lowerKey = inputKey.lowercase()
        val isImageUpload = configObj?.get("image_upload")?.jsonPrimitive?.booleanOrNull == true ||
            (lowerClass.contains("loadimage") && lowerKey == "image")
        val isVideoUpload = (lowerClass.contains("loadvideo") || lowerClass.contains("vhs_loadvideo")) &&
            (lowerKey == "video" || lowerKey == "file")

        if (isVideoUpload) {
            return MobileNodeField(
                id = id, nodeId = nodeId, classType = classType, nodeTitle = nodeTitle,
                inputKey = inputKey, fieldType = MobileFieldType.VIDEO, value = ""
            )
        }
        if (isImageUpload) {
            return MobileNodeField(
                id = id, nodeId = nodeId, classType = classType, nodeTitle = nodeTitle,
                inputKey = inputKey, fieldType = MobileFieldType.IMAGE, value = ""
            )
        }

        // 2. 枚举类型 (COMBO): 兼容 [["a","b"], {...}] 和 ["COMBO", {"options": ["a","b"]}]
        val typeStr = (firstSchema as? JsonPrimitive)?.content?.uppercase()
        if (firstSchema is JsonArray) {
            val options = firstSchema.mapNotNull { (it as? JsonPrimitive)?.content }
            return MobileNodeField(
                id = id, nodeId = nodeId, classType = classType, nodeTitle = nodeTitle,
                inputKey = inputKey, fieldType = MobileFieldType.COMBO,
                value = rawValue.content, options = options
            )
        }
        if (typeStr == "COMBO") {
            val options = (configObj?.get("options") as? JsonArray)
                ?.mapNotNull { (it as? JsonPrimitive)?.content }
                ?: emptyList()
            return MobileNodeField(
                id = id, nodeId = nodeId, classType = classType, nodeTitle = nodeTitle,
                inputKey = inputKey, fieldType = MobileFieldType.COMBO,
                value = rawValue.content, options = options
            )
        }

        // 3. 布尔类型
        if (typeStr == "BOOLEAN" || rawValue.booleanOrNull != null && typeStr == null) {
            val info = parseBooleanTitle(classType, nodeTitle)
            return MobileNodeField(
                id = id, nodeId = nodeId, classType = classType, nodeTitle = info.title,
                inputKey = inputKey, fieldType = MobileFieldType.BOOLEAN,
                value = rawValue.booleanOrNull ?: false,
                trueLabel = info.trueLabel,
                falseLabel = info.falseLabel,
                hasCustomLabels = info.hasCustomLabels
            )
        }

        // 4. INT 类型
        if (typeStr == "INT" || (typeStr == null && rawValue.isString.not() && rawValue.intOrNull != null)) {
            val intVal = rawValue.intOrNull ?: configObj?.get("default")?.jsonPrimitive?.intOrNull ?: 0
            val min = configObj?.get("min")?.jsonPrimitive?.doubleOrNull
            val max = configObj?.get("max")?.jsonPrimitive?.doubleOrNull
            val step = configObj?.get("step")?.jsonPrimitive?.doubleOrNull ?: 1.0

            val isSeed = lowerKey.contains("seed") || nodeTitle.contains("种子")
            if (isSeed) {
                return MobileNodeField(
                    id = id, nodeId = nodeId, classType = classType, nodeTitle = nodeTitle,
                    inputKey = inputKey, fieldType = MobileFieldType.SEED, value = intVal
                )
            }

            val useSlider = min != null && max != null && (max - min) in 1.0..120.0
            return MobileNodeField(
                id = id, nodeId = nodeId, classType = classType, nodeTitle = nodeTitle,
                inputKey = inputKey,
                fieldType = if (useSlider) MobileFieldType.INT_SLIDER else MobileFieldType.INT_NUMBER,
                value = intVal, min = min, max = max, step = step
            )
        }

        // 5. FLOAT 类型
        if (typeStr == "FLOAT" || (typeStr == null && rawValue.isString.not() && rawValue.doubleOrNull != null)) {
            val floatVal = rawValue.doubleOrNull ?: configObj?.get("default")?.jsonPrimitive?.doubleOrNull ?: 0.0
            val min = configObj?.get("min")?.jsonPrimitive?.doubleOrNull
            val max = configObj?.get("max")?.jsonPrimitive?.doubleOrNull
            val step = configObj?.get("step")?.jsonPrimitive?.doubleOrNull ?: 0.05

            val useSlider = min != null && max != null && (max - min) <= 30.0
            return MobileNodeField(
                id = id, nodeId = nodeId, classType = classType, nodeTitle = nodeTitle,
                inputKey = inputKey,
                fieldType = if (useSlider) MobileFieldType.FLOAT_SLIDER else MobileFieldType.FLOAT_NUMBER,
                value = floatVal, min = min, max = max, step = step
            )
        }

        // 6. STRING 类型 (多行提示词 vs 单行文本)
        val multiline = configObj?.get("multiline")?.jsonPrimitive?.booleanOrNull == true ||
            lowerClass.contains("cliptext") ||
            lowerKey.contains("prompt") || lowerKey.contains("text") ||
            nodeTitle.contains("提示词") || nodeTitle.contains("描述") || nodeTitle.contains("指令")

        return MobileNodeField(
            id = id, nodeId = nodeId, classType = classType, nodeTitle = nodeTitle,
            inputKey = inputKey,
            fieldType = if (multiline) MobileFieldType.PROMPT else MobileFieldType.TEXT,
            value = rawValue.content
        )
    }

    /**
     * 将用户修改后的字段值写回工作流 JSON（返回新的 JsonObject 用于 /prompt 提交）
     * 未上传图片的媒体节点将被剔除，同时断开下游节点对它们的连线引用，避免 ComfyUI 报错。
     */
    fun applyFieldsToWorkflow(
        original: JsonObject,
        fields: List<MobileNodeField>,
        videoDurationsSec: Map<String, Double> = emptyMap()
    ): JsonObject {
        val emptyMediaNodeIds = fields
            .filter {
                it.isMedia && it.value.toString().isBlank() &&
                    (it.classType.contains("LoadImage", ignoreCase = true) ||
                        it.classType.contains("LoadVideo", ignoreCase = true))
            }
            .map { it.nodeId }
            .toSet()

        val fieldsByNode = fields.groupBy { it.nodeId }
        val newRoot = original.toMutableMap()

        // 1. 移除未上传媒体的节点
        emptyMediaNodeIds.forEach { newRoot.remove(it) }

        // 2. 更新保留节点的输入值，并清理指向已移除节点的连线
        newRoot.keys.toList().forEach { nodeId ->
            val nodeObj = (newRoot[nodeId] as? JsonObject)?.toMutableMap() ?: return@forEach
            val inputsObj = (nodeObj["inputs"] as? JsonObject)?.toMutableMap() ?: return@forEach

            // 清理连向已移除空媒体节点的输入
            val keysToRemove = inputsObj.entries.mapNotNull { (k, v) ->
                if (v is JsonArray && v.isNotEmpty()) {
                    val targetNodeId = (v[0] as? JsonPrimitive)?.content
                    if (targetNodeId in emptyMediaNodeIds) k else null
                } else null
            }
            keysToRemove.forEach { inputsObj.remove(it) }

            // 写入用户修改的字段值
            val nodeFieldsList = fieldsByNode[nodeId].orEmpty()
            val isDirectorNode = nodeFieldsList.any { it.inputKey.startsWith("__director_") }
            if (isDirectorNode) {
                val uploadedVideo = nodeFieldsList.find { it.inputKey == "__director_video__" }?.value?.toString()?.trim().orEmpty()
                val startImage = nodeFieldsList.find { it.inputKey == "__director_start_image__" }?.value?.toString()?.trim().orEmpty()
                val endImage = nodeFieldsList.find { it.inputKey == "__director_end_image__" }?.value?.toString()?.trim().orEmpty()
                val refImages = (1..9).mapNotNull { i ->
                    nodeFieldsList.find { it.inputKey == "__director_ref_image_${i}__" }?.value?.toString()?.trim()?.takeIf { it.isNotBlank() }
                }
                val refVideos = (1..3).mapNotNull { i ->
                    nodeFieldsList.find { it.inputKey == "__director_ref_video_${i}__" }?.value?.toString()?.trim()?.takeIf { it.isNotBlank() }
                }
                val refAudios = (1..3).mapNotNull { i ->
                    nodeFieldsList.find { it.inputKey == "__director_ref_audio_${i}__" }?.value?.toString()?.trim()?.takeIf { it.isNotBlank() }
                }
                val durationSec = (nodeFieldsList.find { it.inputKey == "__director_duration_sec__" }?.value as? Number)?.toInt()
                val aspectRatio = nodeFieldsList.find { it.inputKey == "__director_aspect_ratio__" }?.value?.toString()?.trim()
                val megapixels = (nodeFieldsList.find { it.inputKey == "__director_megapixels__" }?.value as? Number)?.toDouble()
                val longEdge = (nodeFieldsList.find { it.inputKey == "__director_long_edge__" }?.value as? Number)?.toInt()
                val frameRate = (nodeFieldsList.find { it.inputKey == "__director_frame_rate__" }?.value as? Number)?.toInt()
                val outputMode = nodeFieldsList.find { it.inputKey == "__director_output_mode__" }?.value?.toString()?.substringBefore(' ')
                val audioMode = nodeFieldsList.find { it.inputKey == "__director_audio_mode__" }?.value?.toString()?.substringBefore(' ')
                val promptText = nodeFieldsList.find { it.inputKey == "global_prompt" }?.value?.toString()

                if ((inputsObj["control_after_generate"] as? JsonPrimitive)?.content == "randomize") {
                    inputsObj["seed"] = JsonPrimitive(kotlin.random.Random.nextLong(1L, 999_999_999_999_999L))
                }

                if (longEdge != null) inputsObj["ref_max_size"] = JsonPrimitive(longEdge)
                if (frameRate != null) inputsObj["frame_rate"] = JsonPrimitive(frameRate)

                // v2v 若上传了视频且记录到真实时长，则按 真实时长 * 帧率 自动计算 total_frames；fl2v/i2v/t2v 使用 时长 * 帧率
                val effFps = frameRate ?: (inputsObj["frame_rate"] as? JsonPrimitive)?.intOrNull ?: 24
                val uploadedDurationSec = if (uploadedVideo.isNotBlank()) videoDurationsSec[uploadedVideo] else null
                val calcFrames = when {
                    uploadedDurationSec != null && uploadedDurationSec > 0.0 ->
                        kotlin.math.round(uploadedDurationSec * effFps).toInt().coerceAtLeast(1)
                    durationSec != null && durationSec > 0 -> (durationSec * effFps).coerceAtLeast(1)
                    else -> null
                }
                if (calcFrames != null) {
                    inputsObj["total_frames"] = JsonPrimitive(calcFrames)
                }

                val calcDims = computeDimensionsFromRatioAndMp(aspectRatio, megapixels)
                if (calcDims != null) {
                    val (w, h) = calcDims
                    inputsObj["width"] = JsonPrimitive(w)
                    inputsObj["height"] = JsonPrimitive(h)
                    inputsObj["ref_max_size"] = JsonPrimitive(maxOf(w, h))
                }

                val rawTimeline = (inputsObj["timeline_data"] as? JsonPrimitive)?.content
                if (!rawTimeline.isNullOrBlank()) {
                    inputsObj["timeline_data"] = JsonPrimitive(
                        updateDirectorTimeline(
                            rawTimeline = rawTimeline,
                            uploadedPath = uploadedVideo.ifBlank { null },
                            uploadedVideoDurationSec = uploadedDurationSec,
                            startImagePath = startImage.ifBlank { null },
                            endImagePath = endImage.ifBlank { null },
                            refImagePaths = refImages,
                            refVideoPaths = refVideos,
                            refAudioPaths = refAudios,
                            promptText = promptText,
                            durationSec = durationSec,
                            totalFrames = calcFrames,
                            aspectRatio = aspectRatio,
                            megapixels = megapixels,
                            calcDims = calcDims,
                            longEdge = longEdge,
                            outputMode = outputMode,
                            frameRate = frameRate,
                            audioMode = audioMode
                        )
                    )
                }
            }

            nodeFieldsList.forEach { field ->
                if (field.inputKey.startsWith("__director_")) return@forEach
                if (field.fieldType == MobileFieldType.LORA_LIST) {
                    val oldLoraKeys = inputsObj.keys.filter { it.startsWith("lora_", ignoreCase = true) }
                    oldLoraKeys.forEach { inputsObj.remove(it) }
                    @Suppress("UNCHECKED_CAST")
                    val loras = (field.value as? List<LoraEntry>).orEmpty().filter { it.lora.isNotBlank() }
                    loras.forEachIndexed { index, entry ->
                        inputsObj["lora_${index + 1}"] = buildJsonObject {
                            put("on", entry.on)
                            put("lora", entry.lora)
                            put("strength", entry.strength)
                        }
                    }
                } else {
                    val newVal: JsonPrimitive = when (val v = field.value) {
                        is Int -> JsonPrimitive(v)
                        is Long -> JsonPrimitive(v)
                        is Double -> JsonPrimitive(v)
                        is Float -> JsonPrimitive(v.toDouble())
                        is Boolean -> JsonPrimitive(v)
                        else -> JsonPrimitive(v.toString())
                    }
                    inputsObj[field.inputKey] = newVal
                }
            }

            nodeObj["inputs"] = JsonObject(inputsObj)
            newRoot[nodeId] = JsonObject(nodeObj)
        }

        // 为输出保存节点（保存图片/视频/音频/文本等）自动追加本次提交时间戳，彻底避免同名输出文件覆盖导致的服务端/客户端缓存串图
        val submitTs = (System.currentTimeMillis() / 1000L).toString()
        val saveNameKeys = listOf("filename_prefix", "file_name", "filename", "prefix")
        val linkedValueKeys = listOf("value", "string", "text", "filename_prefix", "file_name", "filename", "prefix")
        val mutableRoot = newRoot.toMutableMap()
        val updatedLinkedNodeIds = mutableSetOf<String>()

        fun appendTimestampToPrefix(rawPrefix: String): String = when {
            rawPrefix.isBlank() -> submitTs
            rawPrefix.endsWith("/") || rawPrefix.endsWith("\\") -> "$rawPrefix$submitTs"
            else -> "${rawPrefix.trimEnd('_')}_$submitTs"
        }

        newRoot.forEach { (nodeId, nodeEl) ->
            val nodeObj = (nodeEl as? JsonObject)?.toMutableMap() ?: return@forEach
            val cls = (nodeObj["class_type"] as? JsonPrimitive)?.content.orEmpty().lowercase()
            val normCls = cls.replace(Regex("[\\s_\\-]+"), "")
            val metaTitle = ((nodeObj["_meta"] as? JsonObject)?.get("title") as? JsonPrimitive)
                ?.content.orEmpty().lowercase()
            val isSaveNode = (
                normCls.contains("saveimage") || normCls.contains("imagesave") || normCls.contains("imagesaver") ||
                    normCls.contains("savevideo") || normCls.contains("videosave") || normCls.contains("videocombine") ||
                    normCls.contains("saveaudio") || normCls.contains("audiosave") || normCls.contains("audiocombine") ||
                    normCls.contains("savetext") || normCls.contains("textsave") ||
                    normCls.contains("saveanimated") || normCls.contains("savegif") ||
                    metaTitle.contains("保存图片") || metaTitle.contains("保存图像") ||
                    metaTitle.contains("保存视频") || metaTitle.contains("保存音频") || metaTitle.contains("保存文本")
                ) && !normCls.contains("preview")
            val inputsMap = (nodeObj["inputs"] as? JsonObject)?.toMutableMap()
            if (!isSaveNode || inputsMap == null) return@forEach

            val directKey = saveNameKeys.firstOrNull { key ->
                val prim = inputsMap[key] as? JsonPrimitive
                prim != null && prim.isString
            }
            if (directKey != null) {
                val rawPrefix = (inputsMap[directKey] as JsonPrimitive).content
                inputsMap[directKey] = JsonPrimitive(appendTimestampToPrefix(rawPrefix))
                nodeObj["inputs"] = JsonObject(inputsMap)
                mutableRoot[nodeId] = JsonObject(nodeObj)
                return@forEach
            }

            // 若保存节点的 filename_prefix 等字段引用了前置字符串节点（如 PrimitiveString ["72", 0]），顺着链路追查并追加时间戳
            val linkedKey = saveNameKeys.firstOrNull { key -> inputsMap[key] is JsonArray }
            if (linkedKey != null) {
                var currTargetId = ((inputsMap[linkedKey] as? JsonArray)?.firstOrNull() as? JsonPrimitive)?.content
                var hops = 0
                while (currTargetId != null && hops < 4) {
                    if (currTargetId in updatedLinkedNodeIds) break
                    val targetNode = (mutableRoot[currTargetId] as? JsonObject)?.toMutableMap() ?: break
                    val targetInputs = (targetNode["inputs"] as? JsonObject)?.toMutableMap() ?: break
                    val strKey = linkedValueKeys.firstOrNull { k ->
                        val prim = targetInputs[k] as? JsonPrimitive
                        prim != null && prim.isString
                    }
                    if (strKey != null) {
                        val rawPrefix = (targetInputs[strKey] as JsonPrimitive).content
                        targetInputs[strKey] = JsonPrimitive(appendTimestampToPrefix(rawPrefix))
                        targetNode["inputs"] = JsonObject(targetInputs)
                        mutableRoot[currTargetId] = JsonObject(targetNode)
                        updatedLinkedNodeIds.add(currTargetId)
                        break
                    }
                    val nextLinkKey = linkedValueKeys.firstOrNull { k -> targetInputs[k] is JsonArray }
                    currTargetId = ((targetInputs[nextLinkKey] as? JsonArray)?.firstOrNull() as? JsonPrimitive)?.content
                    hops++
                }
            }
        }

        return JsonObject(mutableRoot)
    }

    private fun computeDimensionsFromRatioAndMp(aspectRatio: String?, megapixels: Double?): Pair<Int, Int>? {
        if (aspectRatio.isNullOrBlank() || megapixels == null || megapixels <= 0.0) return null
        val match = Regex("(\\d+)\\s*:\\s*(\\d+)").find(aspectRatio) ?: return null
        val rw = match.groupValues[1].toDoubleOrNull() ?: return null
        val rh = match.groupValues[2].toDoubleOrNull() ?: return null
        if (rw <= 0.0 || rh <= 0.0) return null
        val area = megapixels * 1024.0 * 1024.0
        val rawW = kotlin.math.sqrt(area * rw / rh)
        val rawH = rawW * rh / rw
        fun round32(v: Double): Int = (((v / 32.0).let { kotlin.math.round(it) }) * 32.0).toInt().coerceAtLeast(256)
        return round32(rawW) to round32(rawH)
    }

    private fun updateDirectorTimeline(
        rawTimeline: String,
        uploadedPath: String?,
        uploadedVideoDurationSec: Double? = null,
        startImagePath: String?,
        endImagePath: String?,
        refImagePaths: List<String> = emptyList(),
        refVideoPaths: List<String> = emptyList(),
        refAudioPaths: List<String> = emptyList(),
        promptText: String? = null,
        durationSec: Int?,
        totalFrames: Int?,
        aspectRatio: String?,
        megapixels: Double?,
        calcDims: Pair<Int, Int>?,
        longEdge: Int?,
        outputMode: String?,
        frameRate: Int?,
        audioMode: String?
    ): String {
        return runCatching {
            val tlObj = Json.parseToJsonElement(rawTimeline).jsonObject.toMutableMap()

            fun buildImageObj(path: String, old: JsonObject? = null): JsonObject {
                val clean = path.replace('\\', '/')
                val subfolder = clean.substringBeforeLast('/', "")
                val filename = clean.substringAfterLast('/')
                val map = (old ?: JsonObject(emptyMap())).toMutableMap()
                map["imageFile"] = JsonPrimitive(clean)
                map["fileName"] = JsonPrimitive(filename)
                map["subfolder"] = JsonPrimitive(subfolder)
                map["type"] = JsonPrimitive("input")
                return JsonObject(map)
            }

            fun buildVideoRefObj(path: String): JsonObject {
                val clean = path.replace('\\', '/')
                val subfolder = clean.substringBeforeLast('/', "")
                val filename = clean.substringAfterLast('/')
                return buildJsonObject {
                    put("videoFile", clean)
                    put("fileName", filename)
                    put("subfolder", subfolder)
                    put("type", "input")
                }
            }

            fun buildAudioRefObj(path: String): JsonObject {
                val clean = path.replace('\\', '/')
                val subfolder = clean.substringBeforeLast('/', "")
                val filename = clean.substringAfterLast('/')
                return buildJsonObject {
                    put("audioFile", clean)
                    put("fileName", filename)
                    put("subfolder", subfolder)
                    put("type", "input")
                }
            }

            if (!uploadedPath.isNullOrBlank()) {
                val clean = uploadedPath.replace('\\', '/')
                val subfolder = clean.substringBeforeLast('/', "")
                val filename = clean.substringAfterLast('/')

                fun patchVideoObj(old: JsonObject?): JsonObject {
                    val map = (old ?: JsonObject(emptyMap())).toMutableMap()
                    map["fileName"] = JsonPrimitive(filename)
                    map["videoFile"] = JsonPrimitive(clean)
                    map["subfolder"] = JsonPrimitive(subfolder)
                    map["type"] = JsonPrimitive("input")
                    map.remove("frames")
                    map.remove("frameMap")
                    map.remove("deletedSourceRanges")
                    if (totalFrames != null && totalFrames > 0) {
                        map["sourceFrameCount"] = JsonPrimitive(totalFrames)
                        map["nativeFrameCount"] = JsonPrimitive(totalFrames)
                    } else {
                        map.remove("sourceFrameCount")
                        map.remove("nativeFrameCount")
                    }
                    if (uploadedVideoDurationSec != null && uploadedVideoDurationSec > 0.0) {
                        map["duration"] = JsonPrimitive(uploadedVideoDurationSec)
                    } else {
                        map.remove("duration")
                    }
                    if (frameRate != null && frameRate > 0) {
                        map["nativeFps"] = JsonPrimitive(frameRate)
                    }
                    return JsonObject(map)
                }

                tlObj["video"] = patchVideoObj(tlObj["video"] as? JsonObject)
                val topClips = (tlObj["videoClips"] as? JsonArray)?.toMutableList()
                if (!topClips.isNullOrEmpty()) {
                    topClips[0] = patchVideoObj(topClips[0] as? JsonObject)
                    tlObj["videoClips"] = JsonArray(topClips)
                }

                val vw = (tlObj["videoWorkspaces"] as? JsonObject)?.toMutableMap()
                if (vw != null) {
                    val v2vWs = (vw["v2v"] as? JsonObject)?.toMutableMap()
                    if (v2vWs != null) {
                        v2vWs["video"] = patchVideoObj(v2vWs["video"] as? JsonObject)
                        val v2vClips = (v2vWs["videoClips"] as? JsonArray)?.toMutableList()
                        if (!v2vClips.isNullOrEmpty()) {
                            v2vClips[0] = patchVideoObj(v2vClips[0] as? JsonObject)
                            v2vWs["videoClips"] = JsonArray(v2vClips)
                        }
                        vw["v2v"] = JsonObject(v2vWs)
                        tlObj["videoWorkspaces"] = JsonObject(vw)
                    }
                }

                val globalMap = (tlObj["global"] as? JsonObject)?.toMutableMap()
                if (globalMap != null && globalMap.containsKey("referenceVideo")) {
                    globalMap["referenceVideo"] = patchVideoObj(globalMap["referenceVideo"] as? JsonObject)
                    tlObj["global"] = JsonObject(globalMap)
                }

                val segArr = (tlObj["segments"] as? JsonArray)?.toMutableList()
                if (!segArr.isNullOrEmpty()) {
                    val seg0 = (segArr[0] as? JsonObject)?.toMutableMap()
                    if (seg0 != null && seg0.containsKey("referenceVideo")) {
                        seg0["referenceVideo"] = patchVideoObj(seg0["referenceVideo"] as? JsonObject)
                        segArr[0] = JsonObject(seg0)
                        tlObj["segments"] = JsonArray(segArr)
                    }
                }
            }

            // fl2v 首帧 / 尾帧同步写入 global / segments / keyframes / shots
            val hasR2vRefs = refImagePaths.isNotEmpty() || refVideoPaths.isNotEmpty() || refAudioPaths.isNotEmpty()
            val refsJson = JsonArray(refImagePaths.map { buildImageObj(it) })
            val refVideosJson = JsonArray(refVideoPaths.map { buildVideoRefObj(it) })
            val refAudiosJson = JsonArray(refAudioPaths.map { buildAudioRefObj(it) })

            if (!startImagePath.isNullOrBlank() || hasR2vRefs || promptText != null) {
                val globalMap = ((tlObj["global"] as? JsonObject) ?: JsonObject(emptyMap())).toMutableMap()
                if (promptText != null) {
                    globalMap["prompt"] = JsonPrimitive(promptText)
                }
                if (!startImagePath.isNullOrBlank()) {
                    globalMap["genImage"] = buildImageObj(startImagePath, globalMap["genImage"] as? JsonObject)
                }
                if (refImagePaths.isNotEmpty()) globalMap["refs"] = refsJson
                if (refVideoPaths.isNotEmpty()) globalMap["refVideos"] = refVideosJson
                if (refAudioPaths.isNotEmpty()) globalMap["refAudios"] = refAudiosJson
                tlObj["global"] = JsonObject(globalMap)
            }

            val segmentsArr = (tlObj["segments"] as? JsonArray)?.toMutableList()
            if (!segmentsArr.isNullOrEmpty()) {
                val seg0 = (segmentsArr[0] as? JsonObject)?.toMutableMap()
                if (seg0 != null) {
                    if (promptText != null) seg0["prompt"] = JsonPrimitive(promptText)
                    if (!startImagePath.isNullOrBlank()) {
                        seg0["genImage"] = buildImageObj(startImagePath, seg0["genImage"] as? JsonObject)
                    }
                    if (!endImagePath.isNullOrBlank()) {
                        seg0["endImage"] = buildImageObj(endImagePath, seg0["endImage"] as? JsonObject)
                    }
                    if (refImagePaths.isNotEmpty()) seg0["refs"] = refsJson
                    if (refVideoPaths.isNotEmpty()) seg0["refVideos"] = refVideosJson
                    if (refAudioPaths.isNotEmpty()) seg0["refAudios"] = refAudiosJson
                    if (durationSec != null) seg0["durationSec"] = JsonPrimitive(durationSec)
                    if (totalFrames != null) {
                        seg0["length"] = JsonPrimitive(totalFrames)
                        seg0["frameCount"] = JsonPrimitive(totalFrames)
                    }
                    segmentsArr[0] = JsonObject(seg0)
                    tlObj["segments"] = JsonArray(segmentsArr)
                }
            }

            val bwMap = (tlObj["batchWorkspaces"] as? JsonObject)?.toMutableMap()
            if (bwMap != null) {
                listOf("r2v", "t2v", "i2v", "fl2v").forEach { wsKey ->
                    val ws = (bwMap[wsKey] as? JsonObject)?.toMutableMap() ?: return@forEach
                    val segs = (ws["segments"] as? JsonArray)?.toMutableList()
                    if (!segs.isNullOrEmpty()) {
                        val seg0 = (segs[0] as? JsonObject)?.toMutableMap()
                        if (seg0 != null) {
                            if (promptText != null) seg0["prompt"] = JsonPrimitive(promptText)
                            if (wsKey == "i2v" || wsKey == "fl2v") {
                                if (!startImagePath.isNullOrBlank()) {
                                    seg0["genImage"] = buildImageObj(startImagePath, seg0["genImage"] as? JsonObject)
                                }
                                if (!endImagePath.isNullOrBlank()) {
                                    seg0["endImage"] = buildImageObj(endImagePath, seg0["endImage"] as? JsonObject)
                                }
                            }
                            if (wsKey == "r2v") {
                                if (refImagePaths.isNotEmpty()) seg0["refs"] = refsJson
                                if (refVideoPaths.isNotEmpty()) seg0["refVideos"] = refVideosJson
                                if (refAudioPaths.isNotEmpty()) seg0["refAudios"] = refAudiosJson
                            }
                            if (durationSec != null) seg0["durationSec"] = JsonPrimitive(durationSec)
                            if (totalFrames != null) {
                                seg0["length"] = JsonPrimitive(totalFrames)
                                seg0["frameCount"] = JsonPrimitive(totalFrames)
                            }
                            segs[0] = JsonObject(seg0)
                            ws["segments"] = JsonArray(segs)
                            bwMap[wsKey] = JsonObject(ws)
                        }
                    }
                }
                tlObj["batchWorkspaces"] = JsonObject(bwMap)
            }

            val keyframesArr = (tlObj["keyframes"] as? JsonArray)?.toMutableList()
            if (!keyframesArr.isNullOrEmpty()) {
                val kf0 = (keyframesArr[0] as? JsonObject)?.toMutableMap()
                if (kf0 != null) {
                    if (!startImagePath.isNullOrBlank()) {
                        kf0["imageFile"] = JsonPrimitive(startImagePath.replace('\\', '/'))
                    }
                    if (durationSec != null) kf0["durationSec"] = JsonPrimitive(durationSec)
                    if (totalFrames != null) {
                        kf0["length"] = JsonPrimitive(totalFrames)
                        kf0["frameCount"] = JsonPrimitive(totalFrames)
                    }
                    keyframesArr[0] = JsonObject(kf0)
                    tlObj["keyframes"] = JsonArray(keyframesArr)
                }
            }

            val shotsArr = (tlObj["shots"] as? JsonArray)?.toMutableList()
            if (!shotsArr.isNullOrEmpty()) {
                val shot0 = (shotsArr[0] as? JsonObject)?.toMutableMap()
                if (shot0 != null) {
                    if (!startImagePath.isNullOrBlank()) {
                        shot0["startImage"] = buildImageObj(startImagePath, shot0["startImage"] as? JsonObject)
                    }
                    if (!endImagePath.isNullOrBlank()) {
                        shot0["endImage"] = buildImageObj(endImagePath, shot0["endImage"] as? JsonObject)
                    }
                    if (durationSec != null) shot0["durationSec"] = JsonPrimitive(durationSec)
                    shotsArr[0] = JsonObject(shot0)
                    tlObj["shots"] = JsonArray(shotsArr)
                }
            }

            if (durationSec != null) tlObj["durationSec"] = JsonPrimitive(durationSec)
            if (totalFrames != null) {
                tlObj["totalFrames"] = JsonPrimitive(totalFrames)
                val genMap = ((tlObj["gen"] as? JsonObject) ?: JsonObject(emptyMap())).toMutableMap()
                genMap["defaultFrameCount"] = JsonPrimitive(totalFrames)
                tlObj["gen"] = JsonObject(genMap)

                // 同步更新 videoWorkspaces.v2v 的总帧数与片段长度，防止 v2v 仍沿用模板视频的 124 帧（5 秒）
                val vw = (tlObj["videoWorkspaces"] as? JsonObject)?.toMutableMap()
                val v2vWs = (vw?.get("v2v") as? JsonObject)?.toMutableMap()
                if (v2vWs != null) {
                    v2vWs["totalFrames"] = JsonPrimitive(totalFrames)
                    val v2vSegs = (v2vWs["segments"] as? JsonArray)?.toMutableList()
                    if (!v2vSegs.isNullOrEmpty()) {
                        val s0 = (v2vSegs[0] as? JsonObject)?.toMutableMap()
                        if (s0 != null) {
                            s0["length"] = JsonPrimitive(totalFrames)
                            s0["frameCount"] = JsonPrimitive(totalFrames)
                            if (durationSec != null) s0["durationSec"] = JsonPrimitive(durationSec)
                            v2vSegs[0] = JsonObject(s0)
                            v2vWs["segments"] = JsonArray(v2vSegs)
                        }
                    }
                    vw["v2v"] = JsonObject(v2vWs)
                    tlObj["videoWorkspaces"] = JsonObject(vw)
                }
            }

            if (longEdge != null) tlObj["refMaxSize"] = JsonPrimitive(longEdge)
            if (frameRate != null) tlObj["frameRate"] = JsonPrimitive(frameRate)
            if (calcDims != null) {
                tlObj["width"] = JsonPrimitive(calcDims.first)
                tlObj["height"] = JsonPrimitive(calcDims.second)
                tlObj["refMaxSize"] = JsonPrimitive(maxOf(calcDims.first, calcDims.second))
            }

            val outMap = ((tlObj["output"] as? JsonObject) ?: JsonObject(emptyMap())).toMutableMap()
            if (longEdge != null) outMap["longEdge"] = JsonPrimitive(longEdge)
            if (!outputMode.isNullOrBlank()) outMap["mode"] = JsonPrimitive(outputMode)
            if (!audioMode.isNullOrBlank()) outMap["audioMode"] = JsonPrimitive(audioMode)
            if (!aspectRatio.isNullOrBlank()) outMap["aspectRatio"] = JsonPrimitive(aspectRatio)
            if (megapixels != null) outMap["megapixels"] = JsonPrimitive(megapixels)
            if (calcDims != null) {
                outMap["width"] = JsonPrimitive(calcDims.first)
                outMap["height"] = JsonPrimitive(calcDims.second)
                outMap["longEdge"] = JsonPrimitive(maxOf(calcDims.first, calcDims.second))
            }
            tlObj["output"] = JsonObject(outMap)

            JsonObject(tlObj).toString()
        }.getOrDefault(rawTimeline)
    }

    private fun extractTrailingNumber(title: String): Int {
        val match = Regex("(\\d+)$").find(title.trim())
        return match?.groupValues?.get(1)?.toIntOrNull() ?: Int.MAX_VALUE
    }

    private fun isIgnoredInternalInput(classType: String, inputKey: String): Boolean {
        val lowerClass = classType.lowercase()
        val lowerKey = inputKey.lowercase()
        if ((lowerClass.contains("loadimage") || lowerClass.contains("loadvideo")) && lowerKey == "upload") {
            return true
        }
        return lowerKey == "choose file to upload" || lowerKey == "➕ add lora" || lowerKey == "powerloraloaderheaderwidget"
    }

    private fun extractAvailableLoras(objectInfo: JsonObject?): List<String> {
        if (objectInfo == null) return emptyList()
        val loraNode = objectInfo["LoraLoader"]?.jsonObject
            ?: objectInfo["LoraLoaderModelOnly"]?.jsonObject
            ?: return emptyList()
        val loraEntry = loraNode["input"]?.jsonObject?.get("required")?.jsonObject?.get("lora_name") as? JsonArray
            ?: return emptyList()
        val first = loraEntry.firstOrNull()
        if (first is JsonArray) {
            return first.mapNotNull { (it as? JsonPrimitive)?.content }
        }
        if ((first as? JsonPrimitive)?.content?.equals("COMBO", ignoreCase = true) == true) {
            val opts = (loraEntry.getOrNull(1) as? JsonObject)?.get("options") as? JsonArray
            return opts?.mapNotNull { (it as? JsonPrimitive)?.content } ?: emptyList()
        }
        return emptyList()
    }

    private fun friendlyKeyLabel(inputKey: String): String {
        return when (inputKey.lowercase()) {
            "aspect_ratio", "ratio" -> tr("宽高比", "Aspect Ratio")
            "megapixel", "megapixels" -> tr("百万像素", "Megapixels")
            "divisible_by", "multiple_of", "multiple" -> tr("倍数", "Multiple")
            "width" -> tr("宽度", "Width")
            "height" -> tr("高度", "Height")
            "steps" -> tr("步数", "Steps")
            "cfg" -> "CFG"
            "denoise" -> tr("重绘幅度", "Denoise")
            "seed", "noise_seed" -> tr("种子", "Seed")
            "sampler_name" -> tr("采样器", "Sampler")
            "scheduler" -> tr("调度器", "Scheduler")
            "batch_size" -> tr("批次", "Batch")
            "frame_rate", "fps" -> tr("帧率", "FPS")
            "length", "frames", "frame_count" -> tr("帧数", "Frames")
            "text", "prompt" -> tr("文本", "Text")
            "negative" -> tr("负面", "Negative")
            else -> inputKey
        }
    }

    private data class BooleanTitleInfo(
        val title: String,
        val trueLabel: String = tr("开启", "On"),
        val falseLabel: String = tr("关闭", "Off"),
        val hasCustomLabels: Boolean = false
    )

    /**
     * 解析 Boolean 节点的二级/三级命名：
     * 格式为 "mobile-<选项名>-<true文案>true/<false文案>false"，三级缺省兜底为 "开启" / "关闭"。
     */
    private fun parseBooleanTitle(classType: String, rawTitle: String): BooleanTitleInfo {
        if (!classType.contains("boolean", ignoreCase = true)) {
            return BooleanTitleInfo(rawTitle)
        }
        val dashIdx = rawTitle.indexOf('-')
        if (dashIdx <= 0) {
            return BooleanTitleInfo(rawTitle)
        }
        val optionName = rawTitle.substring(0, dashIdx).trim().ifBlank { rawTitle }
        val thirdPart = rawTitle.substring(dashIdx + 1).trim()
        if (thirdPart.isBlank()) {
            return BooleanTitleInfo(optionName)
        }
        val segments = thirdPart.split('/').map { it.trim() }.filter { it.isNotEmpty() }
        var trueLabel = tr("开启", "On")
        var falseLabel = tr("关闭", "Off")
        var hasCustom = false
        segments.forEach { seg ->
            when {
                seg.endsWith("true", ignoreCase = true) -> {
                    val label = seg.dropLast(4).trim()
                    if (label.isNotEmpty()) {
                        trueLabel = label
                        hasCustom = true
                    }
                }
                seg.endsWith("false", ignoreCase = true) -> {
                    val label = seg.dropLast(5).trim()
                    if (label.isNotEmpty()) {
                        falseLabel = label
                        hasCustom = true
                    }
                }
            }
        }
        return BooleanTitleInfo(optionName, trueLabel, falseLabel, hasCustom)
    }
}

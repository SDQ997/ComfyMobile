package com.comfyui.mobile.ui.studio

import android.content.Context
import android.net.Uri
import android.view.View
import android.view.inputmethod.InputMethodManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.comfyui.mobile.ui.i18n.AppI18n
import com.comfyui.mobile.ui.i18n.tr
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.comfyui.mobile.data.models.AssetKind
import com.comfyui.mobile.data.models.HistoryAssetItem
import com.comfyui.mobile.data.models.LoraEntry
import com.comfyui.mobile.data.models.MobileFieldType
import com.comfyui.mobile.data.models.MobileNodeField
import com.comfyui.mobile.data.models.MobileWorkflowItem
import com.comfyui.mobile.data.models.PromptPreset
import com.comfyui.mobile.data.models.PromptSkill
import com.comfyui.mobile.ui.theme.*
import kotlin.math.roundToInt
import kotlin.random.Random

@Composable
fun WorkflowConfigScreen(
    workflow: MobileWorkflowItem,
    fields: List<MobileNodeField>,
    presets: List<PromptPreset>,
    skills: List<PromptSkill>,
    nsfwMode: Boolean,
    isWorkflowNsfw: Boolean,
    boundSkillId: String?,
    optimizingFieldId: String?,
    undoPromptMap: Map<String, String>,
    isLoading: Boolean,
    isSubmitting: Boolean,
    uploadingFieldId: String?,
    uploadProgress: Float?,
    isNodeConnected: Boolean,
    inputPickerAssets: List<HistoryAssetItem>,
    isLoadingInputPicker: Boolean,
    inputPickerHasMore: Boolean,
    onBack: () -> Unit,
    onSaveDraft: () -> Unit,
    onReset: () -> Unit,
    onCleanMemory: () -> Unit,
    onUpdateField: (String, Any) -> Unit,
    onToggleWorkflowNsfw: (Boolean) -> Unit,
    onAppendPreset: (String, String) -> Unit,
    onSelectWorkflowSkill: (String?) -> Unit,
    onOptimizePrompt: (String, PromptSkill?, String) -> Unit,
    onUndoOptimize: (String) -> Unit,
    onUploadMedia: (String, Uri) -> Unit,
    onLoadInputPicker: (String, String) -> Unit,
    onLoadMoreInputPicker: () -> Unit,
    onSelectServerAsset: (String, HistoryAssetItem) -> Unit,
    getInputPreviewUrl: (String) -> String,
    loraSearchHistory: List<String> = emptyList(),
    onAddLoraSearchHistory: (String) -> Unit = {},
    onRemoveLoraSearchHistory: (String) -> Unit = {},
    onUploadingBlocked: () -> Unit,
    onSubmit: () -> Unit
) {
    var pendingUploadFieldId by remember { mutableStateOf<String?>(null) }
    var mediaSourceChoiceField by remember { mutableStateOf<MobileNodeField?>(null) }
    var inputAssetPickerField by remember { mutableStateOf<MobileNodeField?>(null) }
    var serverPickerDir by remember { mutableStateOf("input") }
    var pendingTopAction by remember { mutableStateOf<Triple<String, String, () -> Unit>?>(null) }
    var skillPickerForFieldId by remember { mutableStateOf<String?>(null) }
    var showBindOnlyPicker by remember { mutableStateOf(false) }
    var contextConfirmForFieldId by remember { mutableStateOf<String?>(null) }
    var contextConfirmSkill by remember { mutableStateOf<PromptSkill?>(null) }

    val boundSkill = remember(skills, boundSkillId) {
        skills.find { it.id == boundSkillId }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val fid = pendingUploadFieldId
        if (uri != null && fid != null) {
            onUploadMedia(fid, uri)
        }
        pendingUploadFieldId = null
    }

    val imageFields = fields.filter { it.fieldType == MobileFieldType.IMAGE }
    val videoFields = fields.filter { it.fieldType == MobileFieldType.VIDEO }
    val audioFields = fields.filter { it.fieldType == MobileFieldType.AUDIO }
    val lastFilledImgIdx = imageFields.indexOfLast { it.value.toString().isNotBlank() }
    val lastFilledVidIdx = videoFields.indexOfLast { it.value.toString().isNotBlank() }
    val lastFilledAudioIdx = audioFields.indexOfLast { it.value.toString().isNotBlank() }
    val hasFirstLastFrame = imageFields.any {
        it.inputKey == "__director_start_image__" || it.inputKey == "__director_end_image__" ||
            it.nodeTitle.contains("首帧") || it.nodeTitle.contains("尾帧") || it.nodeTitle.contains("First Frame") || it.nodeTitle.contains("Last Frame")
    }
    val visibleImageFields = when {
        imageFields.isEmpty() -> emptyList()
        hasFirstLastFrame -> imageFields
        else -> imageFields.take((lastFilledImgIdx + 2).coerceIn(1, imageFields.size))
    }
    val visibleVideoFields = if (videoFields.isEmpty()) emptyList() else {
        videoFields.take((lastFilledVidIdx + 2).coerceIn(1, videoFields.size))
    }
    val visibleAudioFields = if (audioFields.isEmpty()) emptyList() else {
        audioFields.take((lastFilledAudioIdx + 2).coerceIn(1, audioFields.size))
    }
    val visibleMediaFields = visibleImageFields + visibleVideoFields + visibleAudioFields
    val promptFields = fields.filter { it.isPrompt }
    val loraFields = fields.filter { it.fieldType == MobileFieldType.LORA_LIST }
    val styleOptionFields = fields.filter {
        it.classType.contains("JoyCaptionBeta1ExtraOptions", ignoreCase = true)
    }
    val paramFields = fields.filter {
        !it.isMedia && !it.isPrompt && it.fieldType != MobileFieldType.LORA_LIST &&
            !it.classType.contains("JoyCaptionBeta1ExtraOptions", ignoreCase = true)
    }
    var styleExpanded by remember(workflow.filename) { mutableStateOf(false) }

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundDark)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                    }
                )
            }
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 顶部返回栏
            Surface(
                color = BackgroundDark,
                border = BorderStroke(0.dp, Color.Transparent)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SurfaceDark,
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onBack)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, tr("返回", "Back"), tint = TextPrimary, modifier = Modifier.size(18.dp))
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = workflow.displayName,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${workflow.category.label} · ${workflow.filename}",
                            fontSize = 11.sp,
                            color = TextHint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = SurfaceDark,
                            border = BorderStroke(0.75.dp, BorderSubtle),
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    pendingTopAction = Triple(
                                        AppI18n.tr("清理服务端显存？", "Clear Server VRAM?"),
                                        AppI18n.tr("将向 ComfyUI 发送卸载模型与释放显存指令，不会影响当前已填写的参数。", "Send unload & free VRAM command to ComfyUI without affecting your inputs."),
                                        onCleanMemory
                                    )
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.CleaningServices,
                                    contentDescription = tr("清理显存", "Free VRAM"),
                                    tint = SemanticRose,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = SurfaceDark,
                            border = BorderStroke(0.75.dp, BorderSubtle),
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    pendingTopAction = Triple(
                                        AppI18n.tr("重置当前参数？", "Reset Parameters?"),
                                        AppI18n.tr("将把所有已修改的媒体、提示词和参数恢复为工作流默认值。", "Reset all modified media, prompts, and parameters to workflow defaults."),
                                        onReset
                                    )
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.RestartAlt,
                                    contentDescription = tr("重置参数", "Reset"),
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = SurfaceDark,
                            border = BorderStroke(0.75.dp, BorderSubtle),
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onSaveDraft)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Save,
                                    contentDescription = tr("暂存参数", "Save Draft"),
                                    tint = AccentCyan,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }
            }
            HorizontalDivider(color = BorderSubtle, thickness = 1.dp)

            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = PrimaryPurple)
                }
            } else if (fields.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = tr("该工作流中没有找到 mobile- 前缀的输入节点。\n请在 ComfyUI 中将需要手动配置的节点标题命名为 mobile-xxx。", "No mobile- prefixed input nodes found in this workflow.\nRename configurable nodes to mobile-xxx in ComfyUI."),
                        color = TextSecondary,
                        fontSize = 14.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 104.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // 1. 媒体输入区（首尾帧双列并排，其余选完一张自动出现下一张）
                    if (visibleMediaFields.isNotEmpty()) {
                        item {
                            SectionHeader(
                                title = tr("媒体输入", "Media Inputs"),
                                hint = if (hasFirstLastFrame) tr("首尾帧可同时选择", "Select first & last frames") else tr("选完一张自动出现下一张", "Next slot appears after selection")
                            )
                        }
                        if (hasFirstLastFrame && visibleMediaFields.size >= 2) {
                            visibleMediaFields.chunked(2).forEachIndexed { rowIdx, pair ->
                                item(key = "media_pair_$rowIdx") {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        pair.forEach { field ->
                                            MediaFieldCard(
                                                field = field,
                                                isUploading = uploadingFieldId == field.id,
                                                uploadProgress = if (uploadingFieldId == field.id) uploadProgress else null,
                                                previewUrl = if (field.fieldType == MobileFieldType.IMAGE) {
                                                    getInputPreviewUrl(field.value.toString())
                                                } else "",
                                                onPick = {
                                                    if (isNodeConnected) {
                                                        mediaSourceChoiceField = field
                                                    } else {
                                                        pendingUploadFieldId = field.id
                                                        imagePicker.launch(
                                                            when (field.fieldType) {
                                                                MobileFieldType.VIDEO -> "video/*"
                                                                MobileFieldType.AUDIO -> "audio/*"
                                                                else -> "image/*"
                                                            }
                                                        )
                                                    }
                                                },
                                                onClear = { onUpdateField(field.id, "") },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        if (pair.size == 1) {
                                            Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        } else {
                            visibleMediaFields.forEach { field ->
                                item(key = field.id) {
                                    MediaFieldCard(
                                        field = field,
                                        isUploading = uploadingFieldId == field.id,
                                        uploadProgress = if (uploadingFieldId == field.id) uploadProgress else null,
                                        previewUrl = if (field.fieldType == MobileFieldType.IMAGE) {
                                            getInputPreviewUrl(field.value.toString())
                                        } else "",
                                        onPick = {
                                            if (isNodeConnected) {
                                                mediaSourceChoiceField = field
                                            } else {
                                                pendingUploadFieldId = field.id
                                                imagePicker.launch(
                                                    when (field.fieldType) {
                                                        MobileFieldType.VIDEO -> "video/*"
                                                        MobileFieldType.AUDIO -> "audio/*"
                                                        else -> "image/*"
                                                    }
                                                )
                                            }
                                        },
                                        onClear = { onUpdateField(field.id, "") }
                                    )
                                }
                            }
                        }
                    }

                    // 2. 提示词输入区 + 预留提示词胶囊 + AI 优化
                    if (promptFields.isNotEmpty()) {
                        val applicablePresets = presets.filter {
                            (nsfwMode || !it.isNsfw) && it.matchesWorkflow(workflow.relativePath, workflow.filename)
                        }
                        item { SectionHeader(tr("提示词", "Prompts"), hint = tr("点击胶囊替换预设", "Tap chip to apply preset")) }
                        promptFields.forEach { field ->
                            item(key = field.id) {
                                PromptFieldCard(
                                    field = field,
                                    presets = applicablePresets,
                                    boundSkill = boundSkill,
                                    isOptimizing = optimizingFieldId == field.id,
                                    canUndo = undoPromptMap.containsKey(field.id),
                                    onValueChange = { onUpdateField(field.id, it) },
                                    onAppendPreset = { onAppendPreset(field.id, it) },
                                    onClickOptimize = {
                                        if (boundSkill != null) {
                                            contextConfirmSkill = boundSkill
                                            contextConfirmForFieldId = field.id
                                        } else {
                                            showBindOnlyPicker = false
                                            skillPickerForFieldId = field.id
                                        }
                                    },
                                    onClickSwitchSkill = {
                                        showBindOnlyPicker = true
                                        skillPickerForFieldId = field.id
                                    },
                                    onUndo = { onUndoOptimize(field.id) }
                                )
                            }
                        }
                    }

                    // 3. LoRA 多选器
                    if (loraFields.isNotEmpty()) {
                        item { SectionHeader(tr("LoRA 模型", "LoRA Models")) }
                        loraFields.forEach { field ->
                            item(key = field.id) {
                                LoraListCard(
                                    field = field,
                                    loraSearchHistory = loraSearchHistory,
                                    onAddSearchHistory = onAddLoraSearchHistory,
                                    onRemoveSearchHistory = onRemoveLoraSearchHistory,
                                    onUpdate = { updatedList -> onUpdateField(field.id, updatedList) }
                                )
                            }
                        }
                    }

                    // 4. 参数区（全部直接展开展示）
                    if (paramFields.isNotEmpty()) {
                        item { SectionHeader(tr("参数配置", "Parameters")) }
                        val rows = paramFields.chunked(2)
                        rows.forEachIndexed { idx, pair ->
                            item(key = "param_row_$idx") {
                                ParamGridRow(pair = pair, onUpdateField = onUpdateField)
                            }
                        }
                    }

                    // 5. 反推风格（默认收起，支持展开/收起）
                    if (styleOptionFields.isNotEmpty()) {
                        item(key = "style_options_header") {
                            val enabledCount = styleOptionFields.count { it.value == true }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = SurfaceDark,
                                border = BorderStroke(1.dp, BorderSubtle),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { styleExpanded = !styleExpanded }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = tr("反推风格", "Caption Styles"),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = TextPrimary
                                        )
                                        Text(
                                            text = tr("已开启 $enabledCount 项 · 共 ${styleOptionFields.size} 项", "$enabledCount enabled · ${styleOptionFields.size} total"),
                                            fontSize = 11.sp,
                                            color = TextSecondary
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = if (styleExpanded) tr("收起", "Collapse") else tr("展开", "Expand"),
                                            fontSize = 12.sp,
                                            color = PrimaryPurpleLight,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Icon(
                                            imageVector = if (styleExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                            contentDescription = if (styleExpanded) tr("收起", "Collapse") else tr("展开", "Expand"),
                                            tint = PrimaryPurpleLight,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                        if (styleExpanded) {
                            val styleRows = styleOptionFields.chunked(2)
                            styleRows.forEachIndexed { idx, pair ->
                                item(key = "style_row_$idx") {
                                    ParamGridRow(pair = pair, onUpdateField = onUpdateField)
                                }
                            }
                        }
                    }

                    // 固定字段：NSFW 标记（默认值跟随设置中的 NSFW 模式）
                    item(key = "fixed_nsfw_toggle") {
                        StudioCard(
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "NSFW",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = tr("开启后生成的资产在资产列表默认隐藏", "Generated outputs are hidden by default in Assets"),
                                        fontSize = 11.sp,
                                        color = TextSecondary
                                    )
                                }
                                Switch(
                                    checked = isWorkflowNsfw,
                                    onCheckedChange = onToggleWorkflowNsfw,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = BackgroundDark,
                                        checkedTrackColor = PrimaryPurple
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        // 底部悬浮渐变遮罩 + 象牙白胶囊主按钮
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, BackgroundDark.copy(alpha = 0.92f), BackgroundDark)
                    )
                )
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(PrimaryPurple)
                    .clickable(enabled = !isSubmitting && !isLoading) {
                        if (uploadingFieldId != null) {
                            onUploadingBlocked()
                        } else {
                            onSubmit()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), color = BackgroundDark, strokeWidth = 2.dp)
                } else if (uploadingFieldId != null) {
                    Text(tr("正在上传媒体...", "Uploading media..."), color = BackgroundDark, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = BackgroundDark,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(tr("开始生成", "Generate"), color = BackgroundDark, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    // 为当前工作流选择/切换 Skill 弹窗
    if (skillPickerForFieldId != null) {
        val targetFieldId = skillPickerForFieldId!!
        AlertDialog(
            onDismissRequest = { skillPickerForFieldId = null },
            containerColor = SurfaceDark,
            title = { Text(tr("选择当前工作流使用的 Skill", "Select Skill for Workflow"), color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 340.dp)) {
                    item(key = "no_skill") {
                        val isSelected = boundSkillId.isNullOrBlank()
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) PrimaryPurpleBg else BackgroundAlt,
                            border = BorderStroke(1.dp, if (isSelected) PrimaryPurple else BorderSubtle),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onSelectWorkflowSkill(null)
                                    skillPickerForFieldId = null
                                    if (!showBindOnlyPicker) {
                                        contextConfirmSkill = null
                                        contextConfirmForFieldId = targetFieldId
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tr("不使用 Skill（直接优化提示词）", "No Skill (Optimize directly)"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                                    Text(tr("仅使用系统提示词对当前内容润色扩写", "Use default system prompt only"), fontSize = 11.sp, color = TextHint)
                                }
                                if (isSelected) {
                                    Icon(Icons.Rounded.Check, null, tint = PrimaryPurpleLight, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    items(skills, key = { it.id }) { skill ->
                        val isSelected = skill.id == boundSkillId
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) PrimaryPurpleBg else BackgroundAlt,
                            border = BorderStroke(1.dp, if (isSelected) PrimaryPurple else BorderSubtle),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onSelectWorkflowSkill(skill.id)
                                    skillPickerForFieldId = null
                                    if (!showBindOnlyPicker) {
                                        contextConfirmSkill = skill
                                        contextConfirmForFieldId = targetFieldId
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(skill.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                                    Text(tr("${skill.content.length} 字", "${skill.content.length} chars"), fontSize = 11.sp, color = TextHint)
                                }
                                if (isSelected) {
                                    Icon(Icons.Rounded.Check, null, tint = PrimaryPurpleLight, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { skillPickerForFieldId = null }) {
                    Text(tr("关闭", "Close"), color = TextSecondary)
                }
            }
        )
    }

    // AI 优化前：勾选要拼接进 User Prompt 的工作流配置项（默认不勾选）
    if (contextConfirmForFieldId != null) {
        val targetFieldId = contextConfirmForFieldId!!
        val skill = contextConfirmSkill
        val selectableFields = remember(fields, targetFieldId) {
            fields.filter { f ->
                if (f.id == targetFieldId) return@filter false
                when (f.fieldType) {
                    MobileFieldType.LORA_LIST -> {
                        @Suppress("UNCHECKED_CAST")
                        ((f.value as? List<LoraEntry>)?.any { it.on && it.lora.isNotBlank() } == true)
                    }
                    else -> f.value.toString().isNotBlank()
                }
            }
        }
        var checkedIds by remember(targetFieldId) { mutableStateOf<Set<String>>(emptySet()) }

        AlertDialog(
            onDismissRequest = {
                contextConfirmForFieldId = null
                contextConfirmSkill = null
            },
            containerColor = SurfaceDark,
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(tr("附带配置参数", "Include Parameters"), color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    if (selectableFields.isNotEmpty()) {
                        Text(
                            text = if (checkedIds.size == selectableFields.size) tr("全不选", "Deselect All") else tr("全选", "Select All"),
                            fontSize = 12.sp,
                            color = PrimaryPurpleLight,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    checkedIds = if (checkedIds.size == selectableFields.size) emptySet()
                                    else selectableFields.map { it.id }.toSet()
                                }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 340.dp)) {
                    Text(
                        text = if (skill != null) {
                            tr("使用 Skill：${skill.name}（勾选的参数将拼接到提示词中）", "Using Skill: ${skill.name} (checked params will be appended)")
                        } else {
                            tr("不使用 Skill，直接由系统提示词优化（勾选的参数将拼接到提示词中）", "No Skill, using system prompt (checked params will be appended)")
                        },
                        fontSize = 11.sp,
                        color = TextHint
                    )
                    if (selectableFields.isEmpty()) {
                        Text(tr("当前无其他可附带的配置参数，将直接优化提示词。", "No extra parameters to attach; optimizing prompt directly."), fontSize = 12.sp, color = TextSecondary)
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(selectableFields, key = { it.id }) { f ->
                                val isChecked = f.id in checkedIds
                                val displayVal = formatFieldValueForAi(f)
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isChecked) PrimaryPurpleBg else BackgroundAlt,
                                    border = BorderStroke(1.dp, if (isChecked) PrimaryPurple else BorderSubtle),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            checkedIds = if (isChecked) checkedIds - f.id else checkedIds + f.id
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Checkbox(
                                            checked = isChecked,
                                            onCheckedChange = null,
                                            colors = CheckboxDefaults.colors(
                                                checkedColor = PrimaryPurple,
                                                uncheckedColor = TextHint
                                            )
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(f.nodeTitle, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                                            Text(
                                                text = displayVal,
                                                fontSize = 11.sp,
                                                color = TextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val extraText = selectableFields
                            .filter { it.id in checkedIds }
                            .joinToString("\n") { "- ${it.nodeTitle}: ${formatFieldValueForAi(it)}" }
                        contextConfirmForFieldId = null
                        contextConfirmSkill = null
                        onOptimizePrompt(targetFieldId, skill, extraText)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple, contentColor = BackgroundDark)
                ) {
                    Text(tr("开始优化", "Optimize"), color = BackgroundDark, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    contextConfirmForFieldId = null
                    contextConfirmSkill = null
                }) {
                    Text(tr("取消", "Cancel"), color = TextSecondary)
                }
            }
        )
    }

    // 选择媒体来源：本地上传 or 服务端 input 已有
    if (mediaSourceChoiceField != null) {
        val targetField = mediaSourceChoiceField!!
        val isVideo = targetField.fieldType == MobileFieldType.VIDEO
        val isAudio = targetField.fieldType == MobileFieldType.AUDIO
        AlertDialog(
            onDismissRequest = { mediaSourceChoiceField = null },
            containerColor = SurfaceDark,
            title = {
                Text(
                    text = tr("选择${if (isVideo) "视频" else "图片"}来源", "Select ${if (isVideo) "Video" else "Image"} Source"),
                    color = TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = BackgroundAlt,
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                mediaSourceChoiceField = null
                                pendingUploadFieldId = targetField.id
                                imagePicker.launch(
                                    when {
                                        isVideo -> "video/*"
                                        isAudio -> "audio/*"
                                        else -> "image/*"
                                    }
                                )
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Rounded.PhoneAndroid, null, tint = PrimaryPurpleLight)
                            Column {
                                Text(tr("从本地选择", "From Device"), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                                Text(tr("从手机相册或文件选择并上传", "Pick from gallery or files and upload"), fontSize = 11.sp, color = TextHint)
                            }
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = BackgroundAlt,
                        border = BorderStroke(1.dp, PrimaryPurple.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                mediaSourceChoiceField = null
                                serverPickerDir = "input"
                                onLoadInputPicker(
                                    when {
                                        isVideo -> "video"
                                        isAudio -> "audio"
                                        else -> "image"
                                    },
                                    "input"
                                )
                                inputAssetPickerField = targetField
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Rounded.FolderOpen, null, tint = AccentCyan)
                            Column {
                                Text(tr("从已有 (input) 选择", "From Server (input)"), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                                Text(tr("直接复用服务端 input 目录资产，无需上传", "Reuse server input assets without uploading"), fontSize = 11.sp, color = TextHint)
                            }
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = BackgroundAlt,
                        border = BorderStroke(1.dp, AccentCyan.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                mediaSourceChoiceField = null
                                serverPickerDir = "output"
                                onLoadInputPicker(
                                    when {
                                        isVideo -> "video"
                                        isAudio -> "audio"
                                        else -> "image"
                                    },
                                    "output"
                                )
                                inputAssetPickerField = targetField
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, null, tint = AccentCyan)
                            Column {
                                Text(tr("从已有 (output) 选择", "From Server (output)"), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                                Text(tr("选择服务端 output 目录资产并导入使用", "Select and import from server output directory"), fontSize = 11.sp, color = TextHint)
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { mediaSourceChoiceField = null }) {
                    Text(tr("取消", "Cancel"), color = TextSecondary)
                }
            }
        )
    }

    // 从服务端 input / output 目录选择已有资产弹窗
    if (inputAssetPickerField != null) {
        val targetField = inputAssetPickerField!!
        val isVideo = targetField.fieldType == MobileFieldType.VIDEO
        val isAudio = targetField.fieldType == MobileFieldType.AUDIO
        val mediaKind = when {
            isVideo -> "video"
            isAudio -> "audio"
            else -> "image"
        }
        val mediaLabel = when {
            isVideo -> tr("视频", "Video")
            isAudio -> tr("音频", "Audio")
            else -> tr("图片", "Image")
        }
        AlertDialog(
            onDismissRequest = { inputAssetPickerField = null },
            containerColor = SurfaceDark,
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = tr("选择服务端 $mediaLabel", "Select Server $mediaLabel"),
                        color = TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("input" to tr("input 目录", "input dir"), "output" to tr("output 目录", "output dir")).forEach { (dirKey, dirLabel) ->
                            val selected = serverPickerDir == dirKey
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (selected) PrimaryPurple.copy(alpha = 0.2f) else BackgroundAlt,
                                border = BorderStroke(1.dp, if (selected) PrimaryPurple else BorderSubtle),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable {
                                        if (serverPickerDir != dirKey) {
                                            serverPickerDir = dirKey
                                            onLoadInputPicker(mediaKind, dirKey)
                                        }
                                    }
                            ) {
                                Text(
                                    text = dirLabel,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) PrimaryPurpleLight else TextSecondary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            },
            text = {
                Box(modifier = Modifier.fillMaxWidth().height(360.dp)) {
                    when {
                        isLoadingInputPicker && inputPickerAssets.isEmpty() -> {
                            CircularProgressIndicator(
                                color = PrimaryPurple,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }
                        inputPickerAssets.isEmpty() -> {
                            Text(
                                text = tr("服务端 $serverPickerDir 目录暂无$mediaLabel", "No $mediaLabel in server $serverPickerDir"),
                                color = TextSecondary,
                                fontSize = 13.sp,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }
                        else -> {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(2),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                gridItems(inputPickerAssets, key = { it.uniqueKey }) { asset ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = BackgroundAlt,
                                        border = BorderStroke(1.dp, BorderSubtle),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                onSelectServerAsset(targetField.id, asset)
                                                inputAssetPickerField = null
                                            }
                                    ) {
                                        Column {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(92.dp)
                                                    .background(SurfaceElevated),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (asset.kind == AssetKind.IMAGE || (asset.kind == AssetKind.VIDEO && asset.thumbnailUrl != asset.url)) {
                                                    AsyncImage(
                                                        model = asset.thumbnailUrl,
                                                        contentDescription = asset.filename,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                } else {
                                                    Icon(
                                                        if (asset.kind == AssetKind.AUDIO) Icons.Rounded.AudioFile else Icons.Rounded.VideoFile,
                                                        contentDescription = null,
                                                        tint = PrimaryPurpleLight,
                                                        modifier = Modifier.size(30.dp)
                                                    )
                                                }
                                                if (asset.kind == AssetKind.VIDEO) {
                                                    Icon(
                                                        Icons.Rounded.PlayCircleFilled,
                                                        contentDescription = null,
                                                        tint = Color.White.copy(alpha = 0.85f),
                                                        modifier = Modifier.size(28.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = asset.filename,
                                                fontSize = 11.sp,
                                                color = TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                                if (inputPickerHasMore) {
                                    item(span = { GridItemSpan(2) }) {
                                        TextButton(
                                            onClick = onLoadMoreInputPicker,
                                            enabled = !isLoadingInputPicker,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = if (isLoadingInputPicker) tr("加载中...", "Loading...") else tr("加载更多", "Load More"),
                                                color = PrimaryPurpleLight,
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { inputAssetPickerField = null }) {
                    Text(tr("关闭", "Close"), color = TextSecondary)
                }
            }
        )
    }

    if (pendingTopAction != null) {
        val (title, message, action) = pendingTopAction!!
        AlertDialog(
            onDismissRequest = { pendingTopAction = null },
            containerColor = SurfaceDark,
            title = { Text(title, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = { Text(message, color = TextSecondary, fontSize = 13.sp) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingTopAction = null
                        action()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple, contentColor = BackgroundDark)
                ) {
                    Text(tr("确认", "Confirm"), color = BackgroundDark, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingTopAction = null }) {
                    Text(tr("取消", "Cancel"), color = TextSecondary)
                }
            }
        )
    }
}

private fun formatFieldValueForAi(field: MobileNodeField): String {
    return when (field.fieldType) {
        MobileFieldType.LORA_LIST -> {
            @Suppress("UNCHECKED_CAST")
            val list = (field.value as? List<LoraEntry>).orEmpty().filter { it.on && it.lora.isNotBlank() }
            list.joinToString(", ") { "${it.lora.replace('\\', '/').substringAfterLast('/')}(${it.strength})" }
        }
        MobileFieldType.BOOLEAN -> if (field.value as? Boolean == true) field.trueLabel else field.falseLabel
        else -> field.value.toString()
    }
}
@Composable
private fun SectionHeader(title: String, hint: String? = null) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextHint)
        if (hint != null) {
            Text(hint, fontSize = 11.sp, color = PrimaryPurpleLight)
        }
    }
}
@Composable
private fun MediaFieldCard(
    field: MobileNodeField,
    isUploading: Boolean,
    uploadProgress: Float?,
    previewUrl: String,
    onPick: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isVideo = field.fieldType == MobileFieldType.VIDEO
    val isAudio = field.fieldType == MobileFieldType.AUDIO
    val currentFile = field.value.toString()

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SurfaceDark,
        border = BorderStroke(0.75.dp, if (currentFile.isNotBlank()) BorderDefault else BorderSubtle),
        modifier = modifier
            .fillMaxWidth()
            .height(136.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = !isUploading, onClick = onPick)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (!isVideo && !isAudio && previewUrl.isNotBlank() && !isUploading) {
                AsyncImage(
                    model = previewUrl,
                    contentDescription = currentFile,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f))
                            )
                        )
                )
            }

            if (isUploading) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val pct = ((uploadProgress ?: 0f) * 100).toInt().coerceIn(0, 100)
                    Text(
                        text = tr("正在上传 $pct%", "Uploading $pct%"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    LinearProgressIndicator(
                        progress = { (uploadProgress ?: 0f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = PrimaryPurple,
                        trackColor = SurfaceElevated
                    )
                }
            } else if (currentFile.isBlank()) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(SurfaceElevated),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when {
                                isVideo -> Icons.Rounded.VideoFile
                                isAudio -> Icons.Rounded.AudioFile
                                else -> Icons.Rounded.AddPhotoAlternate
                            },
                            contentDescription = null,
                            tint = TextPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Text(
                        text = field.nodeTitle,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = tr("点击选择${when {
                            isVideo -> "视频"
                            isAudio -> "音频"
                            else -> "图片"
                        }}", "Tap to select ${when {
                            isVideo -> "video"
                            isAudio -> "audio"
                            else -> "image"
                        }}"),
                        fontSize = 11.sp,
                        color = TextHint
                    )
                }
            } else {
                if (isVideo || isAudio) {
                    Icon(
                        imageVector = if (isAudio) Icons.Rounded.AudioFile else Icons.Rounded.VideoFile,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .offset(y = (-8).dp)
                            .size(32.dp)
                    )
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = field.nodeTitle,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = currentFile,
                        fontSize = 10.sp,
                        color = Color.White.copy(alpha = 0.75f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (currentFile.isNotBlank() && !isUploading) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Black.copy(alpha = 0.6f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(24.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onClear)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = tr("清除", "Clear"),
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}
@Composable
private fun PromptFieldCard(
    field: MobileNodeField,
    presets: List<PromptPreset>,
    boundSkill: PromptSkill?,
    isOptimizing: Boolean,
    canUndo: Boolean,
    onValueChange: (String) -> Unit,
    onAppendPreset: (String) -> Unit,
    onClickOptimize: () -> Unit,
    onClickSwitchSkill: () -> Unit,
    onUndo: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var isPromptFocused by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = SurfaceDark,
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(field.nodeTitle, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (canUndo) {
                        Text(
                            text = tr("撤销", "Undo"),
                            fontSize = 12.sp,
                            color = SemanticAmber,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClick = onUndo)
                                .padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = BackgroundAlt,
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onClickSwitchSkill)
                    ) {
                        Text(
                            text = boundSkill?.name ?: tr("选Skill", "Skill"),
                            fontSize = 11.sp,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .widthIn(max = 88.dp)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = PrimaryPurpleBg,
                        border = BorderStroke(1.dp, BorderActive),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = !isOptimizing, onClick = onClickOptimize)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (isOptimizing) {
                                CircularProgressIndicator(modifier = Modifier.size(11.dp), strokeWidth = 1.5.dp, color = PrimaryPurpleLight)
                            }
                            Text(
                                text = if (isOptimizing) tr("优化中", "Optimizing") else tr("✦ AI优化", "✦ AI Enhance"),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = PrimaryPurpleLight
                            )
                        }
                    }
                    Text(
                        text = tr("清空", "Clear"),
                        fontSize = 12.sp,
                        color = TextSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onValueChange("") }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                    if (isPromptFocused) {
                        val view = LocalView.current
                        Text(
                            text = tr("收起", "Done"),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = PrimaryPurpleLight,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    hideSoftKeyboard(view, focusManager, keyboardController)
                                }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            val externalPromptText = field.value.toString()
            var promptFieldValue by remember(field.id) {
                mutableStateOf(
                    TextFieldValue(
                        text = externalPromptText,
                        selection = TextRange(externalPromptText.length)
                    )
                )
            }
            LaunchedEffect(externalPromptText) {
                if (externalPromptText != promptFieldValue.text) {
                    promptFieldValue = TextFieldValue(
                        text = externalPromptText,
                        selection = TextRange(externalPromptText.length)
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = BackgroundAlt,
                border = BorderStroke(1.dp, if (isPromptFocused) PrimaryPurple else BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.TopStart
                ) {
                    if (promptFieldValue.text.isEmpty()) {
                        Text(
                            text = tr("输入${field.nodeTitle}...", "Enter ${field.nodeTitle}..."),
                            color = TextHint,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            style = TextStyle(platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false))
                        )
                    }
                    BasicTextField(
                        value = promptFieldValue,
                        onValueChange = { newValue ->
                            promptFieldValue = newValue
                            if (newValue.text != externalPromptText) {
                                onValueChange(newValue.text)
                            }
                        },
                        textStyle = TextStyle(
                            color = TextPrimary,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false)
                        ),
                        cursorBrush = SolidColor(PrimaryPurple),
                        minLines = 3,
                        maxLines = 8,
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { isPromptFocused = it.isFocused }
                    )
                }
            }
            if (presets.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presets.forEach { preset ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = PrimaryPurpleBg,
                            border = BorderStroke(1.dp, BorderActive),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onAppendPreset(preset.content) }
                        ) {
                            Text(
                                text = preset.name,
                                fontSize = 11.sp,
                                color = PrimaryPurpleLight,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
@Composable
private fun ParamGridRow(
    pair: List<MobileNodeField>,
    onUpdateField: (String, Any) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        pair.forEach { field ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                CompactParamCard(field = field, onUpdateField = onUpdateField)
            }
        }
        if (pair.size == 1) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}
@Composable
private fun CompactParamCard(
    field: MobileNodeField,
    onUpdateField: (String, Any) -> Unit
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val view = LocalView.current
    var isStringFocused by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SurfaceDark,
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = field.nodeTitle,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (isStringFocused) {
                    Text(
                        text = tr("收起", "Done"),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = PrimaryPurpleLight,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                hideSoftKeyboard(view, focusManager, keyboardController)
                            }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                if (field.fieldType == MobileFieldType.SEED) {
                    Icon(
                        imageVector = Icons.Rounded.Casino,
                        contentDescription = tr("随机种子", "Random Seed"),
                        tint = PrimaryPurpleLight,
                        modifier = Modifier
                            .size(16.dp)
                            .clickable { onUpdateField(field.id, Random.nextInt(1, 999999999)) }
                    )
                }
            }

            when (field.fieldType) {
                MobileFieldType.INT_SLIDER -> {
                    val min = (field.min ?: 1.0).toFloat()
                    val max = (field.max ?: 100.0).toFloat().coerceAtLeast(min + 1f)
                    val cur = (field.value as? Number)?.toFloat() ?: min
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Slider(
                            value = cur.coerceIn(min, max),
                            onValueChange = { onUpdateField(field.id, it.roundToInt()) },
                            valueRange = min..max,
                            colors = SliderDefaults.colors(thumbColor = PrimaryPurple, activeTrackColor = PrimaryPurple),
                            modifier = Modifier.weight(1f)
                        )
                        Text(cur.roundToInt().toString(), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    }
                }
                MobileFieldType.FLOAT_SLIDER -> {
                    val isMegapixelField = field.inputKey == "__director_megapixels__" ||
                        field.inputKey.contains("megapixel", ignoreCase = true) ||
                        field.nodeTitle.contains("百万像素") || field.nodeTitle.contains("Megapixels", ignoreCase = true)
                    val min = (field.min ?: 0.0).toFloat()
                    val max = (field.max ?: 10.0).toFloat().coerceAtLeast(min + 0.1f)
                    val cur = (field.value as? Number)?.toFloat() ?: min
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Slider(
                            value = cur.coerceIn(min, max),
                            onValueChange = {
                                val rounded = if (isMegapixelField) {
                                    (it * 10).roundToInt() / 10.0
                                } else {
                                    (it * 100).roundToInt() / 100.0
                                }
                                onUpdateField(field.id, rounded)
                            },
                            valueRange = min..max,
                            colors = SliderDefaults.colors(thumbColor = PrimaryPurple, activeTrackColor = PrimaryPurple),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (isMegapixelField) {
                                String.format(java.util.Locale.US, "%.1f", cur)
                            } else {
                                String.format(java.util.Locale.US, "%.2f", cur)
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    }
                }
                MobileFieldType.BOOLEAN -> {
                    val checked = field.value as? Boolean ?: false
                    if (field.hasCustomLabels) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = BackgroundAlt,
                            border = BorderStroke(1.dp, BorderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                listOf(true to field.trueLabel, false to field.falseLabel).forEach { (optionVal, label) ->
                                    val selected = checked == optionVal
                                    Surface(
                                        shape = RoundedCornerShape(7.dp),
                                        color = if (selected) PrimaryPurpleBg else Color.Transparent,
                                        border = if (selected) BorderStroke(1.dp, PrimaryPurple) else null,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(7.dp))
                                            .clickable { onUpdateField(field.id, optionVal) }
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 7.dp, horizontal = 4.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = label,
                                                fontSize = 12.sp,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                color = if (selected) PrimaryPurpleLight else TextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(if (checked) field.trueLabel else field.falseLabel, fontSize = 12.sp, color = TextPrimary)
                            Switch(
                                checked = checked,
                                onCheckedChange = { onUpdateField(field.id, it) },
                                colors = SwitchDefaults.colors(checkedThumbColor = BackgroundDark, checkedTrackColor = PrimaryPurple)
                            )
                        }
                    }
                }
                MobileFieldType.COMBO -> {
                    var expanded by remember { mutableStateOf(false) }
                    Box {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = BackgroundAlt,
                            border = BorderStroke(1.dp, BorderSubtle),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { expanded = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = field.value.toString(),
                                    fontSize = 12.sp,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(Icons.Rounded.ArrowDropDown, null, tint = TextSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                        DropdownMenu(
                            expanded = expanded,
                            onDismissRequest = { expanded = false },
                            modifier = Modifier.background(SurfaceElevated)
                        ) {
                            field.options.forEach { opt ->
                                DropdownMenuItem(
                                    text = { Text(opt, color = TextPrimary, fontSize = 13.sp) },
                                    onClick = {
                                        onUpdateField(field.id, opt)
                                        expanded = false
                                    }
                                )
                            }
                        }
                    }
                }
                else -> {
                    val isMegapixelField = field.inputKey == "__director_megapixels__" ||
                        field.inputKey.contains("megapixel", ignoreCase = true) ||
                        field.nodeTitle.contains("百万像素") || field.nodeTitle.contains("Megapixels", ignoreCase = true)
                    var textVal by remember(field.id, field.value) {
                        val initial = if (isMegapixelField && field.value is Number) {
                            String.format(java.util.Locale.US, "%.1f", (field.value as Number).toDouble())
                        } else {
                            field.value.toString()
                        }
                        mutableStateOf(initial)
                    }
                    val isNumeric = field.fieldType in listOf(
                        MobileFieldType.INT_NUMBER,
                        MobileFieldType.FLOAT_NUMBER,
                        MobileFieldType.SEED
                    )
                    if (isNumeric) {
                        OutlinedTextField(
                            value = textVal,
                            onValueChange = { str ->
                                textVal = str
                                when (field.fieldType) {
                                    MobileFieldType.INT_NUMBER, MobileFieldType.SEED ->
                                        str.toIntOrNull()?.let { onUpdateField(field.id, it) }
                                    MobileFieldType.FLOAT_NUMBER ->
                                        str.toDoubleOrNull()?.let { v ->
                                            val finalVal = if (isMegapixelField) (v * 10).roundToInt() / 10.0 else v
                                            onUpdateField(field.id, finalVal)
                                        }
                                    else -> onUpdateField(field.id, str)
                                }
                            },
                            singleLine = true,
                            textStyle = TextStyle(fontSize = 13.sp),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = androidx.compose.ui.text.input.ImeAction.Done
                            ),
                            keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                                onDone = {
                                    hideSoftKeyboard(view, focusManager, keyboardController)
                                }
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = BackgroundAlt,
                                unfocusedContainerColor = BackgroundAlt,
                                focusedBorderColor = PrimaryPurple,
                                unfocusedBorderColor = BorderSubtle,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        var stringFieldValue by remember(field.id) {
                            mutableStateOf(
                                TextFieldValue(
                                    text = textVal,
                                    selection = TextRange(textVal.length)
                                )
                            )
                        }
                        LaunchedEffect(textVal) {
                            if (textVal != stringFieldValue.text) {
                                stringFieldValue = TextFieldValue(
                                    text = textVal,
                                    selection = TextRange(textVal.length)
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = BackgroundAlt,
                            border = BorderStroke(1.dp, if (isStringFocused) PrimaryPurple else BorderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                contentAlignment = Alignment.TopStart
                            ) {
                                if (stringFieldValue.text.isEmpty()) {
                                    Text(
                                        text = tr("输入${field.nodeTitle}...", "Enter ${field.nodeTitle}..."),
                                        color = TextHint,
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp,
                                        style = TextStyle(platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false))
                                    )
                                }
                                BasicTextField(
                                    value = stringFieldValue,
                                    onValueChange = { newValue ->
                                        stringFieldValue = newValue
                                        if (newValue.text != textVal) {
                                            textVal = newValue.text
                                            onUpdateField(field.id, newValue.text)
                                        }
                                    },
                                    textStyle = TextStyle(
                                        color = TextPrimary,
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp,
                                        platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false)
                                    ),
                                    cursorBrush = SolidColor(PrimaryPurple),
                                    minLines = 3,
                                    maxLines = 6,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onFocusChanged { isStringFocused = it.isFocused }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun hideSoftKeyboard(
    view: View,
    focusManager: androidx.compose.ui.focus.FocusManager,
    keyboardController: SoftwareKeyboardController?
) {
    focusManager.clearFocus(force = true)
    keyboardController?.hide()
    val imm = view.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
    imm?.hideSoftInputFromWindow(view.windowToken, 0)
}

@Composable
private fun LoraListCard(
    field: MobileNodeField,
    loraSearchHistory: List<String> = emptyList(),
    onAddSearchHistory: (String) -> Unit = {},
    onRemoveSearchHistory: (String) -> Unit = {},
    onUpdate: (List<LoraEntry>) -> Unit
) {
    @Suppress("UNCHECKED_CAST")
    val entries = (field.value as? List<LoraEntry>).orEmpty()
    var showPickerDialog by remember { mutableStateOf(false) }

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var isPromptFocused by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = SurfaceDark,
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(field.nodeTitle, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = PrimaryPurpleBg,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showPickerDialog = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.Add, null, tint = PrimaryPurpleLight, modifier = Modifier.size(16.dp))
                        Text(tr("添加 LoRA", "Add LoRA"), color = PrimaryPurpleLight, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (entries.isEmpty()) {
                Text(tr("未选择 LoRA（点击右上角添加）", "No LoRA selected (tap Add)"), fontSize = 12.sp, color = TextHint)
            } else {
                entries.forEachIndexed { idx, item ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = BackgroundAlt,
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Switch(
                                    checked = item.on,
                                    onCheckedChange = { checked ->
                                        onUpdate(entries.toMutableList().apply { set(idx, item.copy(on = checked)) })
                                    },
                                    colors = SwitchDefaults.colors(checkedThumbColor = BackgroundDark, checkedTrackColor = PrimaryPurple)
                                )
                                Text(
                                    text = item.lora.replace('\\', '/').substringAfterLast('/'),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (item.on) TextPrimary else TextHint,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        onUpdate(entries.toMutableList().apply { removeAt(idx) })
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Rounded.Delete, tr("移除", "Remove"), tint = SemanticRose, modifier = Modifier.size(17.dp))
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(tr("强度", "Strength"), fontSize = 11.sp, color = TextSecondary)
                                Slider(
                                    value = item.strength.toFloat().coerceIn(0f, 1f),
                                    onValueChange = { v ->
                                        val rounded = (v * 20).roundToInt() / 20.0
                                        onUpdate(entries.toMutableList().apply { set(idx, item.copy(strength = rounded)) })
                                    },
                                    valueRange = 0f..1f,
                                    colors = SliderDefaults.colors(thumbColor = PrimaryPurple, activeTrackColor = PrimaryPurple),
                                    modifier = Modifier.weight(1f)
                                )
                                Text(String.format("%.2f", item.strength), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPickerDialog) {
        var search by remember { mutableStateOf("") }
        val filteredLoras = remember(search, field.options) {
            if (search.isBlank()) field.options
            else field.options.filter { it.contains(search, ignoreCase = true) }
        }
        AlertDialog(
            onDismissRequest = { showPickerDialog = false },
            containerColor = SurfaceDark,
            title = { Text(tr("选择 LoRA", "Select LoRA"), color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 390.dp)) {
                    val dialogView = LocalView.current
                    val dialogFocusManager = LocalFocusManager.current
                    val dialogKeyboard = LocalSoftwareKeyboardController.current
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text(tr("搜索 LoRA 名称...", "Search LoRA..."), color = TextHint, fontSize = 12.sp) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        trailingIcon = {
                            if (search.isNotEmpty()) {
                                IconButton(
                                    onClick = { search = "" },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = tr("清空搜索", "Clear Search"),
                                        tint = TextHint,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 12.sp),
                        keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                            onSearch = {
                                if (search.isNotBlank()) onAddSearchHistory(search.trim())
                                hideSoftKeyboard(dialogView, dialogFocusManager, dialogKeyboard)
                            }
                        ),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = BackgroundAlt,
                            unfocusedContainerColor = BackgroundAlt,
                            focusedBorderColor = PrimaryPurple,
                            unfocusedBorderColor = BorderDefault,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            cursorColor = PrimaryPurple
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (loraSearchHistory.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            loraSearchHistory.forEach { keyword ->
                                val isCurrent = search.equals(keyword, ignoreCase = true)
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (isCurrent) PrimaryPurpleBg else BackgroundAlt,
                                    border = BorderStroke(1.dp, if (isCurrent) PrimaryPurple else BorderSubtle),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable { search = keyword }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 8.dp, end = 5.dp, top = 3.dp, bottom = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = keyword,
                                            fontSize = 10.sp,
                                            color = if (isCurrent) PrimaryPurpleLight else TextSecondary,
                                            maxLines = 1
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = tr("删除记录", "Remove History"),
                                            tint = TextHint,
                                            modifier = Modifier
                                                .size(11.dp)
                                                .clickable { onRemoveSearchHistory(keyword) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (filteredLoras.isEmpty()) {
                        Text(tr("未找到可用的 LoRA（请先刷新节点库）", "No LoRAs found (refresh node info in Settings)"), color = TextHint, fontSize = 12.sp)
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(filteredLoras) { loraName ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = BackgroundAlt,
                                    border = BorderStroke(1.dp, BorderSubtle),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            if (search.isNotBlank()) {
                                                onAddSearchHistory(search.trim())
                                            }
                                            onUpdate(entries + LoraEntry(on = true, lora = loraName, strength = 1.0))
                                            showPickerDialog = false
                                        }
                                ) {
                                    Text(
                                        text = loraName,
                                        fontSize = 12.sp,
                                        color = TextPrimary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showPickerDialog = false }) {
                    Text(tr("关闭", "Close"), color = TextSecondary)
                }
            }
        )
    }
}

package com.comfyui.mobile.ui.studio

import android.content.Context
import android.view.inputmethod.InputMethodManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.comfyui.mobile.R
import com.comfyui.mobile.data.api.AiPromptService
import com.comfyui.mobile.data.models.AiConfig
import com.comfyui.mobile.data.models.CacheConfig
import com.comfyui.mobile.data.models.MobileWorkflowItem
import com.comfyui.mobile.data.models.PromptPreset
import com.comfyui.mobile.data.models.PromptSkill
import com.comfyui.mobile.data.models.WorkflowCategory
import com.comfyui.mobile.ui.i18n.AppI18n
import com.comfyui.mobile.ui.i18n.AppLanguage
import com.comfyui.mobile.ui.i18n.LocalAppLanguage
import com.comfyui.mobile.ui.i18n.tr
import com.comfyui.mobile.ui.theme.*
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

private enum class SettingsSubPage {
    HOME, GENERAL, COMFY_CONNECTION, NODE_CONNECTION, PRESETS, AI_SKILLS, CACHE, DONATE
}

@Composable
fun StudioSettingsScreen(
    serverUrl: String,
    workflowDir: String,
    nodeUrl: String,
    nodePort: Int,
    urlHistory: List<String>,
    nodeUrlHistory: List<String>,
    workflowDirHistory: List<String>,
    autoCleanup: Boolean,
    nsfwMode: Boolean,
    fullDurationFormat: Boolean,
    appLanguage: AppLanguage = AppLanguage.ZH,
    accessToken: String = "",
    isConnected: Boolean,
    isNodeConnected: Boolean,
    workflows: List<MobileWorkflowItem>,
    presets: List<PromptPreset>,
    aiConfig: AiConfig,
    aiConfigs: List<AiConfig>,
    activeAiConfigId: String,
    skills: List<PromptSkill>,
    cacheConfig: CacheConfig,
    cacheStats: CacheStatsUi,
    onSaveComfyConfig: (String, String) -> Unit,
    onTestComfyConnection: (String, String) -> Unit,
    onSaveNodeConfig: (String, Int, String) -> Unit,
    onTestNodeConnection: (String, Int, String) -> Unit,
    onDeleteUrlHistory: (String) -> Unit,
    onDeleteNodeUrlHistory: (String) -> Unit,
    onDeleteDirHistory: (String) -> Unit,
    onToggleAutoCleanup: (Boolean) -> Unit,
    onToggleNsfwMode: (Boolean) -> Unit,
    onToggleFullDurationFormat: (Boolean) -> Unit,
    onChangeLanguage: (AppLanguage) -> Unit = {},
    onSaveAccessToken: (String) -> Unit = {},
    onRefreshSchema: () -> Unit,
    onAddPreset: (String, String, List<String>, Boolean) -> Unit,
    onUpdatePreset: (String, String, String, List<String>, Boolean) -> Unit,
    onDeletePreset: (String) -> Unit,
    onSaveAiConfig: (AiConfig) -> Unit,
    onSetActiveAiConfig: (String) -> Unit,
    onDeleteAiConfig: (String) -> Unit,
    onTestAiConnection: (AiConfig) -> Unit,
    onSaveSkill: (PromptSkill) -> Unit,
    onDeleteSkill: (String) -> Unit,
    onRefreshCacheStats: () -> Unit,
    onSaveCacheConfig: (CacheConfig) -> Unit,
    onClearImageCache: () -> Unit,
    onClearVideoCache: () -> Unit,
    onClearAllCaches: () -> Unit,
    onClearUploadHashCache: () -> Unit,
    onShowToast: (String) -> Unit
) {
    var subPage by remember { mutableStateOf(SettingsSubPage.HOME) }

    BackHandler(enabled = subPage != SettingsSubPage.HOME) {
        subPage = SettingsSubPage.HOME
    }

    when (subPage) {
        SettingsSubPage.HOME -> SettingsHomePage(
            serverUrl = serverUrl,
            nodeUrl = nodeUrl,
            nodePort = nodePort,
            isConnected = isConnected,
            isNodeConnected = isNodeConnected,
            autoCleanup = autoCleanup,
            nsfwMode = nsfwMode,
            fullDurationFormat = fullDurationFormat,
            appLanguage = appLanguage,
            presetsCount = if (nsfwMode) presets.size else presets.count { !it.isNsfw },
            aiConfig = aiConfig,
            skillsCount = skills.size,
            cacheStats = cacheStats,
            onOpenPage = {
                if (it == SettingsSubPage.CACHE) onRefreshCacheStats()
                subPage = it
            }
        )
        SettingsSubPage.GENERAL -> GeneralSettingsPage(
            autoCleanup = autoCleanup,
            nsfwMode = nsfwMode,
            fullDurationFormat = fullDurationFormat,
            appLanguage = appLanguage,
            accessToken = accessToken,
            onBack = { subPage = SettingsSubPage.HOME },
            onToggleAutoCleanup = onToggleAutoCleanup,
            onToggleNsfwMode = onToggleNsfwMode,
            onToggleFullDurationFormat = onToggleFullDurationFormat,
            onChangeLanguage = onChangeLanguage,
            onSaveAccessToken = onSaveAccessToken
        )
        SettingsSubPage.COMFY_CONNECTION -> ComfyConnectionSettingsPage(
            serverUrl = serverUrl,
            workflowDir = workflowDir,
            urlHistory = urlHistory,
            workflowDirHistory = workflowDirHistory,
            isConnected = isConnected,
            onBack = { subPage = SettingsSubPage.HOME },
            onSave = onSaveComfyConfig,
            onTest = onTestComfyConnection,
            onDeleteUrlHistory = onDeleteUrlHistory,
            onDeleteDirHistory = onDeleteDirHistory,
            onRefreshSchema = onRefreshSchema
        )
        SettingsSubPage.NODE_CONNECTION -> NodeConnectionSettingsPage(
            nodeUrl = nodeUrl,
            nodePort = nodePort,
            workflowDir = workflowDir,
            nodeUrlHistory = nodeUrlHistory,
            workflowDirHistory = workflowDirHistory,
            isNodeConnected = isNodeConnected,
            onBack = { subPage = SettingsSubPage.HOME },
            onSave = onSaveNodeConfig,
            onTest = onTestNodeConnection,
            onDeleteNodeUrlHistory = onDeleteNodeUrlHistory,
            onDeleteDirHistory = onDeleteDirHistory
        )
        SettingsSubPage.PRESETS -> PresetsSettingsPage(
            presets = presets,
            workflows = workflows,
            nsfwMode = nsfwMode,
            onBack = { subPage = SettingsSubPage.HOME },
            onAddPreset = onAddPreset,
            onUpdatePreset = onUpdatePreset,
            onDeletePreset = onDeletePreset
        )
        SettingsSubPage.AI_SKILLS -> AiSkillSettingsPage(
            aiConfigs = aiConfigs,
            activeAiConfigId = activeAiConfigId,
            skills = skills,
            onBack = { subPage = SettingsSubPage.HOME },
            onSaveAiConfig = onSaveAiConfig,
            onSetActiveAiConfig = onSetActiveAiConfig,
            onDeleteAiConfig = onDeleteAiConfig,
            onTestAiConnection = onTestAiConnection,
            onSaveSkill = onSaveSkill,
            onDeleteSkill = onDeleteSkill,
            onShowToast = onShowToast
        )
        SettingsSubPage.CACHE -> CacheSettingsPage(
            cacheConfig = cacheConfig,
            cacheStats = cacheStats,
            onBack = { subPage = SettingsSubPage.HOME },
            onRefreshStats = onRefreshCacheStats,
            onSaveConfig = onSaveCacheConfig,
            onClearImageCache = onClearImageCache,
            onClearVideoCache = onClearVideoCache,
            onClearAllCaches = onClearAllCaches,
            onClearUploadHashCache = onClearUploadHashCache
        )
        SettingsSubPage.DONATE -> DonateSettingsPage(
            onBack = { subPage = SettingsSubPage.HOME }
        )
    }
}

@Composable
private fun SettingsHomePage(
    serverUrl: String,
    nodeUrl: String,
    nodePort: Int,
    isConnected: Boolean,
    isNodeConnected: Boolean,
    autoCleanup: Boolean,
    nsfwMode: Boolean,
    fullDurationFormat: Boolean,
    appLanguage: AppLanguage,
    presetsCount: Int,
    aiConfig: AiConfig,
    skillsCount: Int,
    cacheStats: CacheStatsUi,
    onOpenPage: (SettingsSubPage) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundDark)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(tr("设置", "Settings"), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
        }
        item {
            val generalStatus = buildList {
                add(appLanguage.displayName)
                add(if (autoCleanup) tr("自动清理已开", "Auto-cleanup On") else tr("自动清理已关", "Auto-cleanup Off"))
                add(if (nsfwMode) tr("NSFW 已开", "NSFW On") else tr("NSFW 已关", "NSFW Off"))
                add(if (fullDurationFormat) tr("耗时完整", "Full Duration") else tr("耗时简单", "Short Duration"))
            }.joinToString(" · ")
            SettingsEntryCard(
                icon = Icons.Rounded.Tune,
                title = tr("通用", "General"),
                subtitle = generalStatus,
                onClick = { onOpenPage(SettingsSubPage.GENERAL) }
            )
        }
        item {
            SettingsEntryCard(
                icon = Icons.Rounded.Dns,
                title = tr("ComfyUI 连接", "ComfyUI Connection"),
                subtitle = if (isConnected) tr("已连接 · ${serverUrl.ifBlank { "8188" }}", "Connected · ${serverUrl.ifBlank { "8188" }}") else tr("未连接 · 点击配置地址与目录", "Disconnected · Tap to configure"),
                badgeColor = if (isConnected) SemanticGreen else SemanticRose,
                onClick = { onOpenPage(SettingsSubPage.COMFY_CONNECTION) }
            )
        }
        item {
            val nodeSummary = if (nodeUrl.isNotBlank()) "$nodeUrl:$nodePort" else tr("默认主机:$nodePort", "Default host:$nodePort")
            SettingsEntryCard(
                icon = Icons.Rounded.CloudQueue,
                title = tr("Node 文件服务", "Node Asset Server"),
                subtitle = if (isNodeConnected) tr("已连接 · $nodeSummary", "Connected · $nodeSummary") else tr("未连接 · $nodeSummary", "Disconnected · $nodeSummary"),
                badgeColor = if (isNodeConnected) AccentCyan else SemanticRose,
                onClick = { onOpenPage(SettingsSubPage.NODE_CONNECTION) }
            )
        }
        item {
            SettingsEntryCard(
                icon = Icons.Rounded.AutoAwesome,
                title = tr("AI 润色与 Skill 管理", "AI Enhance & Skills"),
                subtitle = if (aiConfig.apiKey.isNotBlank()) tr("${aiConfig.model} · $skillsCount 个 Skill", "${aiConfig.model} · $skillsCount skills") else tr("未配置 API · $skillsCount 个 Skill", "API not set · $skillsCount skills"),
                onClick = { onOpenPage(SettingsSubPage.AI_SKILLS) }
            )
        }
        item {
            SettingsEntryCard(
                icon = Icons.Rounded.Bookmarks,
                title = tr("提示词模板", "Prompt Presets"),
                subtitle = tr("已配置 $presetsCount 个常用词标签", "$presetsCount prompt presets configured"),
                onClick = { onOpenPage(SettingsSubPage.PRESETS) }
            )
        }
        item {
            SettingsEntryCard(
                icon = Icons.Rounded.Storage,
                title = tr("缓存管理", "Cache Management"),
                subtitle = tr("当前占用 ${formatBytesLabel(cacheStats.totalBytes)} · 图片/视频缓存与上限", "Using ${formatBytesLabel(cacheStats.totalBytes)} · Cache & limits"),
                onClick = { onOpenPage(SettingsSubPage.CACHE) }
            )
        }
        item {
            SettingsEntryCard(
                icon = Icons.Rounded.Favorite,
                title = tr("捐款支持", "Donate"),
                subtitle = tr("如果这个项目对你有帮助，欢迎请作者喝杯咖啡", "Buy the author a coffee if you find this helpful"),
                onClick = { onOpenPage(SettingsSubPage.DONATE) }
            )
        }
    }
}

@Composable
private fun SettingsEntryCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badgeColor: Color? = null,
    onClick: () -> Unit
) {
    StudioCard(
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(PrimaryPurpleBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = PrimaryPurpleLight, modifier = Modifier.size(22.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = badgeColor ?: TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = TextHint)
        }
    }
}

@Composable
private fun SubPageTopBar(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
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
        Text(title, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
    }
}

private fun normalizeRawUriInput(raw: String): String {
    val trimmed = raw.trim().trimEnd('/')
    val hasScheme = trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)
    val scheme = if (trimmed.startsWith("https://", ignoreCase = true)) "https://" else "http://"
    val body = if (hasScheme) trimmed.substringAfter("://") else trimmed
    // 若用户输入了未加方括号的裸 IPv6 地址（至少含两个冒号且无方括号），自动包裹 [...]
    val normalizedBody = if (body.count { it == ':' } >= 2 && !body.startsWith("[")) {
        val slashIdx = body.indexOf('/')
        if (slashIdx >= 0) "[${body.substring(0, slashIdx)}]${body.substring(slashIdx)}" else "[$body]"
    } else body
    return "$scheme$normalizedBody"
}

private fun splitSettingsHostAndPort(raw: String, fallbackHost: String, fallbackPort: Int): Pair<String, String> {
    val target = raw.ifBlank { return fallbackHost to fallbackPort.toString() }
    return runCatching {
        val normalized = normalizeRawUriInput(target)
        val uri = java.net.URI(normalized)
        val scheme = uri.scheme ?: "http"
        val host = uri.host ?: return target to ""
        val path = uri.rawPath?.trimEnd('/').orEmpty()
        val portStr = if (uri.port > 0) uri.port.toString() else ""
        "$scheme://$host$path" to portStr
    }.getOrElse { target to "" }
}

private fun combineSettingsHostAndPort(rawHost: String, rawPort: String, fallbackPort: Int): String {
    val trimmed = rawHost.trim().trimEnd('/')
    if (trimmed.isBlank()) return ""
    val portNum = rawPort.trim().toIntOrNull()?.coerceIn(1, 65535)
    return runCatching {
        val normalized = normalizeRawUriInput(trimmed)
        val uri = java.net.URI(normalized)
        val scheme = uri.scheme ?: "http"
        val host = uri.host ?: return normalized
        val path = uri.rawPath?.trimEnd('/').orEmpty()
        when {
            portNum != null -> "$scheme://$host:$portNum$path"
            rawPort.isBlank() -> "$scheme://$host$path"
            else -> "$scheme://$host:$fallbackPort$path"
        }
    }.getOrElse { trimmed }
}

@Composable
private fun GeneralSettingsPage(
    autoCleanup: Boolean,
    nsfwMode: Boolean,
    fullDurationFormat: Boolean,
    appLanguage: AppLanguage,
    accessToken: String,
    onBack: () -> Unit,
    onToggleAutoCleanup: (Boolean) -> Unit,
    onToggleNsfwMode: (Boolean) -> Unit,
    onToggleFullDurationFormat: (Boolean) -> Unit,
    onChangeLanguage: (AppLanguage) -> Unit,
    onSaveAccessToken: (String) -> Unit
) {
    var tokenInput by remember(accessToken) { mutableStateOf(accessToken) }
    var showToken by remember { mutableStateOf(false) }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundDark)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 6.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { SubPageTopBar(tr("通用", "General"), onBack) }
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfaceDark,
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = tr("语言 / Language", "Language"),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AppLanguage.entries.forEach { lang ->
                            val selected = appLanguage == lang
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) PrimaryPurple else BackgroundAlt,
                                border = BorderStroke(1.dp, if (selected) PrimaryPurple else BorderSubtle),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onChangeLanguage(lang) }
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = lang.displayName,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selected) BackgroundDark else TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfaceDark,
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = tr("自动清理占用", "Auto-cleanup VRAM"),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = autoCleanup,
                        onCheckedChange = onToggleAutoCleanup,
                        colors = SwitchDefaults.colors(checkedThumbColor = BackgroundDark, checkedTrackColor = PrimaryPurple)
                    )
                }
            }
        }
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfaceDark,
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = tr("NSFW 模式", "NSFW Mode"),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = nsfwMode,
                        onCheckedChange = onToggleNsfwMode,
                        colors = SwitchDefaults.colors(checkedThumbColor = BackgroundDark, checkedTrackColor = PrimaryPurple)
                    )
                }
            }
        }
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfaceDark,
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = tr("耗时格式", "Duration Format"),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val simpleSelected = !fullDurationFormat
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (simpleSelected) PrimaryPurple else BackgroundAlt,
                            border = BorderStroke(1.dp, if (simpleSelected) PrimaryPurple else BorderSubtle),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onToggleFullDurationFormat(false) }
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = tr("简单（秒）", "Short (sec)"),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (simpleSelected) BackgroundDark else TextSecondary
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (!simpleSelected) PrimaryPurple else BackgroundAlt,
                            border = BorderStroke(1.dp, if (!simpleSelected) PrimaryPurple else BorderSubtle),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onToggleFullDurationFormat(true) }
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = tr("完整（时分秒）", "Full (h/m/s)"),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (!simpleSelected) BackgroundDark else TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfaceDark,
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = tr("访问密钥 / BasicAuth", "Access Token / BasicAuth"),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Text(
                        text = tr("支持纯密钥（Bearer / X-Access-Token）或基本认证格式（用户名:密码 或 用户名;密码），留空则不启用", "Supports Bearer / X-Access-Token or BasicAuth (user:password or user;password). Leave blank to disable."),
                        fontSize = 11.sp,
                        color = TextHint
                    )
                    OutlinedTextField(
                        value = tokenInput,
                        onValueChange = { tokenInput = it },
                        label = { Text(tr("Token 或 用户名;密码", "Token or user:password"), fontSize = 12.sp) },
                        placeholder = { Text(tr("例如 user;password 或纯密钥", "e.g. user:password or token"), fontSize = 13.sp) },
                        singleLine = true,
                        visualTransformation = if (showToken) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showToken = !showToken }) {
                                Icon(
                                    imageVector = if (showToken) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showToken) tr("隐藏", "Hide") else tr("显示", "Show"),
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        colors = darkFieldColors(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { onSaveAccessToken(tokenInput) },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple, contentColor = BackgroundDark),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(tr("保存密钥", "Save Token"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ComfyConnectionSettingsPage(
    serverUrl: String,
    workflowDir: String,
    urlHistory: List<String>,
    workflowDirHistory: List<String>,
    isConnected: Boolean,
    onBack: () -> Unit,
    onSave: (String, String) -> Unit,
    onTest: (String, String) -> Unit,
    onDeleteUrlHistory: (String) -> Unit,
    onDeleteDirHistory: (String) -> Unit,
    onRefreshSchema: () -> Unit
) {
    val (initComfyHost, initComfyPort) = remember(serverUrl) {
        splitSettingsHostAndPort(serverUrl, "http://192.168.1.8", 8188)
    }
    var comfyHostInput by remember(serverUrl) { mutableStateOf(initComfyHost) }
    var comfyPortInput by remember(serverUrl) { mutableStateOf(initComfyPort) }
    var dirInput by remember(workflowDir) { mutableStateOf(workflowDir.ifBlank { "apiWorkFlows" }) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundDark)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 6.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { SubPageTopBar(tr("ComfyUI 连接", "ComfyUI Connection"), onBack) }
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfaceDark,
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(tr("ComfyUI 服务", "ComfyUI Server"), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isConnected) SemanticGreenBg else SemanticRoseBg
                        ) {
                            Text(
                                text = if (isConnected) tr("已连接", "Connected") else tr("未连接", "Disconnected"),
                                color = if (isConnected) SemanticGreen else SemanticRose,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = comfyHostInput,
                        onValueChange = { comfyHostInput = it },
                        label = { Text(tr("请求地址", "Server URL"), fontSize = 12.sp) },
                        placeholder = { Text("http://192.168.1.8", fontSize = 13.sp) },
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp),
                        singleLine = true,
                        colors = darkFieldColors(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = comfyPortInput,
                            onValueChange = { v -> comfyPortInput = v.filter { it.isDigit() }.take(5) },
                            label = { Text(tr("端口", "Port"), fontSize = 12.sp) },
                            placeholder = { Text("8188", fontSize = 13.sp) },
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = darkFieldColors(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(0.36f)
                        )
                        OutlinedTextField(
                            value = dirInput,
                            onValueChange = { dirInput = it },
                            label = { Text(tr("工作流目录", "Workflows Dir"), fontSize = 12.sp) },
                            placeholder = { Text("apiWorkFlows", fontSize = 13.sp) },
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp),
                            singleLine = true,
                            colors = darkFieldColors(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(0.64f)
                        )
                    }

                    if (urlHistory.isNotEmpty()) {
                        HistoryChipRow(
                            urlHistory,
                            onSelect = { selected ->
                                val (h, p) = splitSettingsHostAndPort(selected, selected, 8188)
                                comfyHostInput = h
                                comfyPortInput = p
                            },
                            onDelete = onDeleteUrlHistory
                        )
                    }
                    if (workflowDirHistory.isNotEmpty()) {
                        HistoryChipRow(workflowDirHistory, onSelect = { dirInput = it }, onDelete = onDeleteDirHistory)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                val combinedComfy = combineSettingsHostAndPort(comfyHostInput, comfyPortInput, 8188)
                                onSave(combinedComfy, dirInput)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple, contentColor = BackgroundDark),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(tr("保存", "Save"), color = BackgroundDark, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = {
                                val combinedComfy = combineSettingsHostAndPort(comfyHostInput, comfyPortInput, 8188)
                                onTest(combinedComfy, dirInput)
                            },
                            border = BorderStroke(1.dp, BorderDefault),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(tr("测试", "Test"), color = TextPrimary, fontSize = 13.sp)
                        }
                        OutlinedButton(
                            onClick = onRefreshSchema,
                            border = BorderStroke(1.dp, BorderDefault),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(tr("刷新节点", "Refresh Nodes"), color = TextPrimary, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NodeConnectionSettingsPage(
    nodeUrl: String,
    nodePort: Int,
    workflowDir: String,
    nodeUrlHistory: List<String>,
    workflowDirHistory: List<String>,
    isNodeConnected: Boolean,
    onBack: () -> Unit,
    onSave: (String, Int, String) -> Unit,
    onTest: (String, Int, String) -> Unit,
    onDeleteNodeUrlHistory: (String) -> Unit,
    onDeleteDirHistory: (String) -> Unit
) {
    val (initNodeHost, initNodePort) = remember(nodeUrl, nodePort) {
        if (nodeUrl.isBlank()) "" to nodePort.toString()
        else {
            val (h, p) = splitSettingsHostAndPort(nodeUrl, "", nodePort)
            h to p.ifBlank { nodePort.toString() }
        }
    }
    var nodeHostInput by remember(nodeUrl) { mutableStateOf(initNodeHost) }
    var nodePortInput by remember(nodePort) { mutableStateOf(initNodePort) }
    var dirInput by remember(workflowDir) { mutableStateOf(workflowDir.ifBlank { "apiWorkFlows" }) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundDark)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 6.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { SubPageTopBar(tr("Node 文件服务", "Node Asset Server"), onBack) }
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfaceDark,
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(tr("Node 资产服务", "Node Asset Server"), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isNodeConnected) AccentCyanBg else SemanticRoseBg
                        ) {
                            Text(
                                text = if (isNodeConnected) tr("已连接", "Connected") else tr("未连接", "Disconnected"),
                                color = if (isNodeConnected) AccentCyan else SemanticRose,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = nodeHostInput,
                        onValueChange = { nodeHostInput = it },
                        label = { Text(tr("请求地址", "Server URL"), fontSize = 12.sp) },
                        placeholder = { Text(tr("如 http://公网IP（留空同 ComfyUI）", "e.g. http://host (blank = same as ComfyUI)"), fontSize = 13.sp) },
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp),
                        singleLine = true,
                        colors = darkFieldColors(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = nodePortInput,
                            onValueChange = { v -> nodePortInput = v.filter { it.isDigit() }.take(5) },
                            label = { Text(tr("端口", "Port"), fontSize = 12.sp) },
                            placeholder = { Text("18189", fontSize = 13.sp) },
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = darkFieldColors(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(0.36f)
                        )
                        OutlinedTextField(
                            value = dirInput,
                            onValueChange = { dirInput = it },
                            label = { Text(tr("工作流目录", "Workflows Dir"), fontSize = 12.sp) },
                            placeholder = { Text("apiWorkFlows", fontSize = 13.sp) },
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp),
                            singleLine = true,
                            colors = darkFieldColors(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(0.64f)
                        )
                    }

                    if (nodeUrlHistory.isNotEmpty()) {
                        HistoryChipRow(
                            nodeUrlHistory,
                            onSelect = { selected ->
                                val (h, p) = splitSettingsHostAndPort(selected, selected, 18189)
                                nodeHostInput = h
                                nodePortInput = p
                            },
                            onDelete = onDeleteNodeUrlHistory
                        )
                    }
                    if (workflowDirHistory.isNotEmpty()) {
                        HistoryChipRow(workflowDirHistory, onSelect = { dirInput = it }, onDelete = onDeleteDirHistory)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                val parsedPort = nodePortInput.toIntOrNull() ?: 18189
                                onSave(nodeHostInput, parsedPort, dirInput)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple, contentColor = BackgroundDark),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(tr("保存", "Save"), color = BackgroundDark, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = {
                                val parsedPort = nodePortInput.toIntOrNull() ?: 18189
                                onTest(nodeHostInput, parsedPort, dirInput)
                            },
                            border = BorderStroke(1.dp, BorderDefault),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(tr("测试", "Test"), color = TextPrimary, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PresetsSettingsPage(
    presets: List<PromptPreset>,
    workflows: List<MobileWorkflowItem>,
    nsfwMode: Boolean,
    onBack: () -> Unit,
    onAddPreset: (String, String, List<String>, Boolean) -> Unit,
    onUpdatePreset: (String, String, String, List<String>, Boolean) -> Unit,
    onDeletePreset: (String) -> Unit
) {
    var addPresetInitialWorkflowPaths by remember { mutableStateOf<List<String>?>(null) }
    var editingPreset by remember { mutableStateOf<PromptPreset?>(null) }
    var expandedGroupKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedTypeFilter by remember { mutableStateOf("all") }
    val visiblePresets = remember(presets, nsfwMode) {
        if (nsfwMode) presets else presets.filterNot { it.isNsfw }
    }

    val availableCategories = remember(workflows) {
        val present = workflows.map { it.category }.toSet()
        WorkflowCategory.entries.filter { it in present }
    }

    val generalPresets = remember(visiblePresets) {
        visiblePresets.filter { it.effectiveWorkflowPaths.isEmpty() }
    }
    val workflowGroups = remember(workflows, visiblePresets) {
        workflows.map { wf ->
            val matched = visiblePresets.filter { preset ->
                preset.effectiveWorkflowPaths.any { p -> p == wf.relativePath || p == wf.filename }
            }
            Triple(wf, matched, wf.relativePath)
        }
    }
    val filteredWorkflowGroups = remember(workflowGroups, selectedTypeFilter) {
        when (selectedTypeFilter) {
            "all" -> workflowGroups
            "general" -> emptyList()
            else -> workflowGroups.filter { it.first.category.code == selectedTypeFilter }
        }
    }
    val showGeneralGroup = selectedTypeFilter == "all" || selectedTypeFilter == "general"
    val orphanPresets = remember(workflows, visiblePresets) {
        val knownKeys = workflows.flatMap { listOf(it.relativePath, it.filename) }.toSet()
        visiblePresets.filter { preset ->
            val paths = preset.effectiveWorkflowPaths
            paths.isNotEmpty() && paths.none { it in knownKeys }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundDark)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 6.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { SubPageTopBar(tr("预留提示词模板", "Prompt Presets"), onBack) }

        item(key = "preset_type_filter") {
            val lang = LocalAppLanguage.current
            val filterOptions = remember(availableCategories, lang) {
                buildList {
                    add("all" to AppI18n.tr("全部", "All"))
                    add("general" to AppI18n.tr("通用", "General"))
                    availableCategories.forEach { cat -> add(cat.code to cat.label) }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                filterOptions.forEach { (key, label) ->
                    val selected = selectedTypeFilter == key
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) PrimaryPurpleBg else SurfaceDark,
                        border = BorderStroke(1.dp, if (selected) PrimaryPurple else BorderSubtle),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { selectedTypeFilter = key }
                    ) {
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) PrimaryPurpleLight else TextSecondary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // 第一组固定：通用（全部工作流）
        if (showGeneralGroup) {
            item(key = "preset_group_general") {
                PresetWorkflowGroupCard(
                    title = tr("通用（全部工作流）", "General (All Workflows)"),
                    subtitle = null,
                    presets = generalPresets,
                    isExpanded = "__general__" in expandedGroupKeys,
                    onToggleExpand = {
                        expandedGroupKeys = if ("__general__" in expandedGroupKeys) {
                            expandedGroupKeys - "__general__"
                        } else {
                            expandedGroupKeys + "__general__"
                        }
                    },
                    onAdd = { addPresetInitialWorkflowPaths = emptyList() },
                    onClickPreset = { editingPreset = it }
                )
            }
        }

        // 其余工作流分组（默认全折叠）
        items(filteredWorkflowGroups, key = { "preset_group_${it.third}" }) { (wf, groupPresets, groupKey) ->
            PresetWorkflowGroupCard(
                title = wf.displayName,
                subtitle = wf.category.label,
                presets = groupPresets,
                isExpanded = groupKey in expandedGroupKeys,
                onToggleExpand = {
                    expandedGroupKeys = if (groupKey in expandedGroupKeys) {
                        expandedGroupKeys - groupKey
                    } else {
                        expandedGroupKeys + groupKey
                    }
                },
                onAdd = { addPresetInitialWorkflowPaths = listOf(wf.relativePath) },
                onClickPreset = { editingPreset = it }
            )
        }

        // 若有历史遗留的未匹配工作流模板，兜底展示避免丢失
        if (selectedTypeFilter == "all" && orphanPresets.isNotEmpty()) {
            item(key = "preset_group_other") {
                PresetWorkflowGroupCard(
                    title = tr("其他（未匹配工作流）", "Other (Unmatched Workflows)"),
                    subtitle = null,
                    presets = orphanPresets,
                    isExpanded = "__other__" in expandedGroupKeys,
                    onToggleExpand = {
                        expandedGroupKeys = if ("__other__" in expandedGroupKeys) {
                            expandedGroupKeys - "__other__"
                        } else {
                            expandedGroupKeys + "__other__"
                        }
                    },
                    onAdd = { addPresetInitialWorkflowPaths = emptyList() },
                    onClickPreset = { editingPreset = it }
                )
            }
        }
    }

    if (addPresetInitialWorkflowPaths != null) {
        PromptPresetEditDialog(
            title = tr("新增预留提示词", "New Prompt Preset"),
            initialName = "",
            initialContent = "",
            initialWorkflowPaths = addPresetInitialWorkflowPaths!!,
            initialIsNsfw = false,
            workflows = workflows,
            onDismiss = { addPresetInitialWorkflowPaths = null },
            onConfirm = { name, content, wfPaths, isNsfw ->
                onAddPreset(name, content, wfPaths, isNsfw)
                addPresetInitialWorkflowPaths = null
            }
        )
    }

    if (editingPreset != null) {
        val target = editingPreset!!
        PromptPresetEditDialog(
            title = tr("查看 / 编辑预留提示词", "View / Edit Preset"),
            initialName = target.name,
            initialContent = target.content,
            initialWorkflowPaths = target.effectiveWorkflowPaths,
            initialIsNsfw = target.isNsfw,
            workflows = workflows,
            onDismiss = { editingPreset = null },
            onDelete = {
                onDeletePreset(target.id)
                editingPreset = null
            },
            onConfirm = { name, content, wfPaths, isNsfw ->
                onUpdatePreset(target.id, name, content, wfPaths, isNsfw)
                editingPreset = null
            }
        )
    }
}

@Composable
private fun PresetWorkflowGroupCard(
    title: String,
    subtitle: String?,
    presets: List<PromptPreset>,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onAdd: () -> Unit,
    onClickPreset: (PromptPreset) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SurfaceDark,
        border = BorderStroke(1.dp, if (isExpanded) BorderActive else BorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (isExpanded) Icons.Rounded.ExpandMore else Icons.Rounded.ChevronRight,
                    contentDescription = if (isExpanded) tr("收起", "Collapse") else tr("展开", "Expand"),
                    tint = if (isExpanded) PrimaryPurpleLight else TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = title,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = BackgroundAlt
                        ) {
                            Text(
                                text = "${presets.size}",
                                fontSize = 11.sp,
                                color = if (presets.isNotEmpty()) PrimaryPurpleLight else TextHint,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                            )
                        }
                    }
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            fontSize = 11.sp,
                            color = TextHint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = PrimaryPurpleBg,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onAdd)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(Icons.Rounded.Add, null, tint = PrimaryPurpleLight, modifier = Modifier.size(14.dp))
                        Text(tr("新增", "Add"), color = PrimaryPurpleLight, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (isExpanded) {
                HorizontalDivider(color = BorderSubtle, thickness = 0.5.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (presets.isEmpty()) {
                        Text(
                            text = tr("暂无模板，点击右上角「新增」添加", "No presets yet. Tap Add above."),
                            fontSize = 12.sp,
                            color = TextHint
                        )
                    } else {
                        presets.chunked(3).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowItems.forEach { preset ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = BackgroundAlt,
                                        border = BorderStroke(1.dp, BorderSubtle),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { onClickPreset(preset) }
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = 40.dp)
                                                .padding(horizontal = 8.dp, vertical = 7.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = preset.name,
                                                fontSize = 11.sp,
                                                lineHeight = 14.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = TextPrimary,
                                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                repeat(3 - rowItems.size) { Spacer(modifier = Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PromptPresetEditDialog(
    title: String,
    initialName: String,
    initialContent: String,
    initialWorkflowPaths: List<String>,
    initialIsNsfw: Boolean,
    workflows: List<MobileWorkflowItem>,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null,
    onConfirm: (String, String, List<String>, Boolean) -> Unit
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var content by remember(initialContent) { mutableStateOf(initialContent) }
    var selectedWorkflowPaths by remember(initialWorkflowPaths) {
        mutableStateOf(initialWorkflowPaths.filter { it.isNotBlank() }.toSet())
    }
    var isNsfw by remember(initialIsNsfw) { mutableStateOf(initialIsNsfw) }
    var workflowMenuExpanded by remember { mutableStateOf(false) }
    var showValidationError by remember { mutableStateOf(false) }
    var isContentFocused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val view = LocalView.current

    fun dismissKeyboard() {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        val imm = view.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(view.windowToken, 0)
    }

    val lang = LocalAppLanguage.current
    val selectedWorkflowLabel = remember(selectedWorkflowPaths, workflows, lang) {
        if (selectedWorkflowPaths.isEmpty()) {
            AppI18n.tr("通用（全部工作流）", "General (All Workflows)")
        } else {
            val names = selectedWorkflowPaths.map { path ->
                workflows.find { it.relativePath == path || it.filename == path }?.displayName
                    ?: path.substringAfterLast('/')
            }
            if (names.size == 1) names.first() else AppI18n.tr("已选 ${names.size} 个（${names.first()} 等）", "${names.size} selected (${names.first()}, ...)")
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                if (isContentFocused) {
                    Text(
                        text = tr("收起键盘", "Hide Keyboard"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = PrimaryPurpleLight,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                dismissKeyboard()
                            }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    dismissKeyboard()
                }
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        if (showValidationError && name.isNotBlank() && content.isNotBlank()) {
                            showValidationError = false
                        }
                    },
                    label = { Text(tr("模板名称 *", "Preset Name *"), fontSize = 12.sp) },
                    placeholder = { Text(tr("例如：电影光影", "e.g. Cinematic Lighting"), color = TextHint, fontSize = 13.sp) },
                    isError = showValidationError && name.isBlank(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            dismissKeyboard()
                        }
                    ),
                    colors = darkFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = {
                        content = it
                        if (showValidationError && name.isNotBlank() && content.isNotBlank()) {
                            showValidationError = false
                        }
                    },
                    label = { Text(tr("提示词内容 *", "Prompt Content *"), fontSize = 12.sp) },
                    placeholder = { Text(tr("输入预留提示词内容...", "Enter prompt preset content..."), color = TextHint, fontSize = 13.sp) },
                    isError = showValidationError && content.isBlank(),
                    minLines = 3,
                    maxLines = 6,
                    colors = darkFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { isContentFocused = it.isFocused }
                )
                Box(modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = BackgroundAlt,
                        border = BorderStroke(1.dp, BorderDefault),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                dismissKeyboard()
                                workflowMenuExpanded = true
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tr("适用工作流", "Target Workflows"), fontSize = 11.sp, color = TextHint)
                                Text(
                                    text = selectedWorkflowLabel,
                                    fontSize = 13.sp,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ArrowDropDown,
                                contentDescription = tr("选择工作流", "Select Workflows"),
                                tint = TextSecondary
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = workflowMenuExpanded,
                        onDismissRequest = { workflowMenuExpanded = false },
                        modifier = Modifier
                            .background(SurfaceElevated)
                            .heightIn(max = 300.dp)
                    ) {
                        DropdownMenuItem(
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (selectedWorkflowPaths.isEmpty()) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                        contentDescription = null,
                                        tint = if (selectedWorkflowPaths.isEmpty()) PrimaryPurple else TextHint,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(tr("通用（全部工作流）", "General (All Workflows)"), fontSize = 13.sp, color = TextPrimary)
                                }
                            },
                            onClick = {
                                selectedWorkflowPaths = emptySet()
                                workflowMenuExpanded = false
                            }
                        )
                        workflows.forEach { wf ->
                            val isChecked = wf.relativePath in selectedWorkflowPaths || wf.filename in selectedWorkflowPaths
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isChecked) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                                            contentDescription = null,
                                            tint = if (isChecked) PrimaryPurple else TextHint,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "${wf.displayName} · ${wf.category.label}",
                                            fontSize = 13.sp,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                },
                                onClick = {
                                    selectedWorkflowPaths = if (isChecked) {
                                        selectedWorkflowPaths - wf.relativePath - wf.filename
                                    } else {
                                        selectedWorkflowPaths + wf.relativePath
                                    }
                                }
                            )
                        }
                        if (workflows.isNotEmpty()) {
                            HorizontalDivider(color = BorderSubtle, thickness = 0.75.dp)
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = tr("完成选择", "Done"),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = PrimaryPurple
                                    )
                                },
                                onClick = { workflowMenuExpanded = false }
                            )
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = BackgroundAlt,
                    border = BorderStroke(1.dp, BorderDefault),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { isNsfw = !isNsfw }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tr("NSFW 模板", "NSFW Preset"), fontSize = 13.sp, color = TextPrimary, fontWeight = FontWeight.Medium)
                            Text(tr("仅在开启 NSFW 模式时显示", "Only visible when NSFW Mode is enabled"), fontSize = 11.sp, color = TextHint)
                        }
                        Checkbox(
                            checked = isNsfw,
                            onCheckedChange = { isNsfw = it },
                            colors = CheckboxDefaults.colors(
                                checkedColor = PrimaryPurple,
                                uncheckedColor = TextSecondary,
                                checkmarkColor = BackgroundDark
                            )
                        )
                    }
                }
                if (showValidationError && (name.isBlank() || content.isBlank())) {
                    Text(
                        text = tr("请填写模板名称和提示词内容", "Please enter preset name and prompt content"),
                        color = SemanticRose,
                        fontSize = 12.sp
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank() || content.isBlank()) {
                        showValidationError = true
                    } else {
                        onConfirm(name.trim(), content.trim(), selectedWorkflowPaths.toList(), isNsfw)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple, contentColor = BackgroundDark)
            ) { Text("保存", color = BackgroundDark, fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text("删除", color = SemanticRose) }
                }
                TextButton(onClick = onDismiss) { Text(tr("取消", "Cancel"), color = TextSecondary) }
            }
        }
    )
}

@Composable
private fun AiSkillSettingsPage(
    aiConfigs: List<AiConfig>,
    activeAiConfigId: String,
    skills: List<PromptSkill>,
    onBack: () -> Unit,
    onSaveAiConfig: (AiConfig) -> Unit,
    onSetActiveAiConfig: (String) -> Unit,
    onDeleteAiConfig: (String) -> Unit,
    onTestAiConnection: (AiConfig) -> Unit,
    onSaveSkill: (PromptSkill) -> Unit,
    onDeleteSkill: (String) -> Unit,
    onShowToast: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var expandedAiIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var editingSkill by remember { mutableStateOf<PromptSkill?>(null) }

    val skillFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                AiPromptService.importSkillFromUris(context, uris).fold(
                    onSuccess = { bundle ->
                        editingSkill = PromptSkill(
                            id = UUID.randomUUID().toString(),
                            name = bundle.suggestedName,
                            content = bundle.mergedContent,
                            fileNames = bundle.fileNames
                        )
                        onShowToast(AppI18n.tr("已读取 ${bundle.fileNames.size} 个文件", "Loaded ${bundle.fileNames.size} files"))
                    },
                    onFailure = { e -> onShowToast(AppI18n.tr("导入失败: ${e.message}", "Import failed: ${e.message}")) }
                )
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundDark)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 6.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { SubPageTopBar(tr("AI 润色与 Skill 管理", "AI Enhance & Skills"), onBack) }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(tr("AI 模型配置 (${aiConfigs.size})", "AI Providers (${aiConfigs.size})"), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = PrimaryPurpleBg,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            val newId = UUID.randomUUID().toString()
                            onSaveAiConfig(
                                AiConfig(
                                    id = newId,
                                    name = "AI ${aiConfigs.size + 1}"
                                )
                            )
                            expandedAiIds = expandedAiIds + newId
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.Add, null, tint = PrimaryPurpleLight, modifier = Modifier.size(16.dp))
                        Text(tr("新增 AI", "Add AI"), color = PrimaryPurpleLight, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        items(aiConfigs, key = { it.id }) { cfg ->
            val isDefault = cfg.id == activeAiConfigId || (aiConfigs.none { it.id == activeAiConfigId } && cfg == aiConfigs.firstOrNull())
            val isExpanded = cfg.id in expandedAiIds
            var name by remember(cfg.id, cfg.name) { mutableStateOf(cfg.name) }
            var baseUrl by remember(cfg.id, cfg.baseUrl) { mutableStateOf(cfg.baseUrl) }
            var apiKey by remember(cfg.id, cfg.apiKey) { mutableStateOf(cfg.apiKey) }
            var model by remember(cfg.id, cfg.model) { mutableStateOf(cfg.model) }
            var systemPrompt by remember(cfg.id, cfg.systemPrompt) {
                mutableStateOf(cfg.systemPrompt.ifBlank { AiConfig.DEFAULT_SYSTEM_PROMPT })
            }
            var showKey by remember(cfg.id) { mutableStateOf(false) }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfaceDark,
                border = BorderStroke(1.dp, if (isDefault) PrimaryPurple.copy(alpha = 0.5f) else BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                expandedAiIds = if (isExpanded) expandedAiIds - cfg.id else expandedAiIds + cfg.id
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = name.ifBlank { model.ifBlank { tr("未命名 AI", "Unnamed AI") } },
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${model.ifBlank { tr("未设置模型", "No model") }} · ${if (apiKey.isNotBlank()) tr("已配 Key", "Key set") else tr("未配 Key", "No key")}",
                                fontSize = 11.sp,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isDefault) PrimaryPurple else BackgroundAlt,
                            border = BorderStroke(1.dp, if (isDefault) PrimaryPurple else BorderDefault),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(enabled = !isDefault) { onSetActiveAiConfig(cfg.id) }
                        ) {
                            Text(
                                text = if (isDefault) tr("默认", "Default") else tr("设为默认", "Set Default"),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isDefault) BackgroundDark else TextSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Icon(
                            imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (isExpanded) tr("收起", "Collapse") else tr("展开", "Expand"),
                            tint = TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    if (isExpanded) {
                        HorizontalDivider(color = BorderSubtle, thickness = 0.75.dp)
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text(tr("配置名称", "Profile Name"), fontSize = 12.sp) },
                            placeholder = { Text(tr("例如：DeepSeek / OpenAI", "e.g. DeepSeek / OpenAI"), fontSize = 13.sp) },
                            singleLine = true,
                            colors = darkFieldColors(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = baseUrl,
                            onValueChange = { baseUrl = it },
                            label = { Text("Base URL", fontSize = 12.sp) },
                            placeholder = { Text("https://api.openai.com/v1") },
                            singleLine = true,
                            colors = darkFieldColors(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = apiKey,
                            onValueChange = { apiKey = it },
                            label = { Text("API Key", fontSize = 12.sp) },
                            singleLine = true,
                            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showKey = !showKey }) {
                                    Icon(
                                        imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = null,
                                        tint = TextSecondary
                                    )
                                }
                            },
                            colors = darkFieldColors(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = model,
                            onValueChange = { model = it },
                            label = { Text(tr("模型名称", "Model Name"), fontSize = 12.sp) },
                            placeholder = { Text("gpt-4o-mini / deepseek-chat") },
                            singleLine = true,
                            colors = darkFieldColors(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = systemPrompt,
                            onValueChange = { systemPrompt = it },
                            label = { Text(tr("通用 System Prompt（已内置默认值）", "System Prompt (default built-in)"), fontSize = 12.sp) },
                            minLines = 3,
                            maxLines = 5,
                            colors = darkFieldColors(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    onSaveAiConfig(AiConfig(cfg.id, name.trim(), baseUrl, apiKey, model, systemPrompt))
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple, contentColor = BackgroundDark),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(tr("保存", "Save"), color = BackgroundDark, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                            OutlinedButton(
                                onClick = {
                                    onTestAiConnection(AiConfig(cfg.id, name.trim(), baseUrl, apiKey, model, systemPrompt))
                                },
                                border = BorderStroke(1.dp, BorderDefault),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(tr("测试", "Test"), color = TextPrimary, fontSize = 13.sp)
                            }
                            if (aiConfigs.size > 1) {
                                OutlinedButton(
                                    onClick = { onDeleteAiConfig(cfg.id) },
                                    border = BorderStroke(1.dp, SemanticRose.copy(alpha = 0.5f)),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(tr("删除", "Delete"), color = SemanticRose, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Skill 管理
        item {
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
                        Text(tr("Skill 列表 (${skills.size})", "Skills (${skills.size})"), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = PrimaryPurpleBg,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    skillFilePicker.launch(arrayOf("*/*"))
                                }
                        ) {
                            Text(
                                text = tr("导入文件/ZIP", "Import File/ZIP"),
                                color = PrimaryPurpleLight,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    if (skills.isEmpty()) {
                        Text(tr("支持多选 .md/.txt 等辅助文件或整个 .zip 包一次导入", "Supports multi-select .md/.txt files or .zip archive import"), fontSize = 12.sp, color = TextHint)
                    } else {
                        skills.forEach { skill ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = BackgroundAlt,
                                border = BorderStroke(1.dp, BorderSubtle),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { editingSkill = skill }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(skill.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                                        val fileInfo = if (skill.fileNames.isNotEmpty()) tr("${skill.fileNames.size} 个文件 · ", "${skill.fileNames.size} files · ") else ""
                                        Text(
                                            text = "$fileInfo${tr("${skill.content.length} 字", "${skill.content.length} chars")}",
                                            fontSize = 11.sp,
                                            color = TextHint
                                        )
                                    }
                                    IconButton(onClick = { onDeleteSkill(skill.id) }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Rounded.Delete, "删除", tint = SemanticRose, modifier = Modifier.size(17.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (editingSkill != null) {
        val target = editingSkill!!
        var name by remember(target.id) { mutableStateOf(target.name) }
        var content by remember(target.id) { mutableStateOf(target.content) }
        AlertDialog(
            onDismissRequest = { editingSkill = null },
            containerColor = SurfaceDark,
            title = { Text(tr("编辑 Skill", "Edit Skill"), color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(tr("Skill 名称（如：H3 文生图）", "Skill Name (e.g. H3 T2I)")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = content,
                        onValueChange = { content = it },
                        label = { Text(tr("Skill 规范内容（已合并辅助文件）", "Skill Content (merged)")) },
                        minLines = 6,
                        maxLines = 10,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveSkill(target.copy(name = name, content = content))
                        editingSkill = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple, contentColor = BackgroundDark)
                ) { Text("保存", color = BackgroundDark, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = { TextButton(onClick = { editingSkill = null }) { Text(tr("取消", "Cancel"), color = TextSecondary) } }
        )
    }
}

@Composable
private fun DonateSettingsPage(
    onBack: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundDark)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 6.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { SubPageTopBar(tr("捐款支持", "Donate"), onBack) }
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfaceDark,
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = tr("感谢支持开源项目", "Support This Open-Source Project"),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Text(
                        text = tr("ComfyMobile 完全免费开源。如果你觉得它在手机上用 ComfyUI 很顺手，欢迎随缘打赏支持作者继续维护和更新。", "ComfyMobile is free and open-source. If you find it helpful, consider buying the author a coffee!"),
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        color = TextSecondary
                    )
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = BackgroundAlt,
                            border = BorderStroke(1.dp, BorderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = tr("支付宝", "Alipay"),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = AccentCyan
                                )
                                Image(
                                    painter = painterResource(id = R.drawable.donate_alipay),
                                    contentDescription = tr("支付宝收款码", "Alipay QR"),
                                    contentScale = ContentScale.FillWidth,
                                    modifier = Modifier
                                        .fillMaxWidth(0.75f)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = BackgroundAlt,
                            border = BorderStroke(1.dp, BorderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = tr("微信支付", "WeChat Pay"),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = SemanticGreen
                                )
                                Image(
                                    painter = painterResource(id = R.drawable.donate_wechat),
                                    contentDescription = tr("微信收款码", "WeChat Pay QR"),
                                    contentScale = ContentScale.FillWidth,
                                    modifier = Modifier
                                        .fillMaxWidth(0.75f)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun darkFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = BackgroundAlt,
    unfocusedContainerColor = BackgroundAlt,
    focusedBorderColor = PrimaryPurple,
    unfocusedBorderColor = BorderDefault,
    errorBorderColor = SemanticRose,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary
)

@Composable
private fun HistoryChipRow(
    items: List<String>,
    onSelect: (String) -> Unit,
    onDelete: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items.forEach { entry ->
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = BackgroundAlt,
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onSelect(entry) }
            ) {
                Row(
                    modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = entry,
                        fontSize = 11.sp,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 180.dp)
                    )
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = tr("删除历史", "Remove History"),
                        tint = TextHint,
                        modifier = Modifier
                            .size(13.dp)
                            .clickable { onDelete(entry) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CacheSettingsPage(
    cacheConfig: CacheConfig,
    cacheStats: CacheStatsUi,
    onBack: () -> Unit,
    onRefreshStats: () -> Unit,
    onSaveConfig: (CacheConfig) -> Unit,
    onClearImageCache: () -> Unit,
    onClearVideoCache: () -> Unit,
    onClearAllCaches: () -> Unit,
    onClearUploadHashCache: () -> Unit
) {
    LaunchedEffect(Unit) {
        onRefreshStats()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundDark)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 6.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { SubPageTopBar(tr("缓存管理", "Cache Management"), onBack) }

        // 1. 占用概览与一键清理
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfaceDark,
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(tr("本地缓存占用", "Local Cache Usage"), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                            Text(
                                text = if (cacheStats.isScanning) tr("正在统计...", "Calculating...") else tr("总计 ${formatBytesLabel(cacheStats.totalBytes)}", "Total ${formatBytesLabel(cacheStats.totalBytes)}"),
                                fontSize = 12.sp,
                                color = PrimaryPurpleLight
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = onRefreshStats,
                                border = BorderStroke(1.dp, BorderDefault),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(tr("刷新", "Refresh"), color = TextPrimary, fontSize = 12.sp)
                            }
                            Button(
                                onClick = onClearAllCaches,
                                colors = ButtonDefaults.buttonColors(containerColor = SemanticRose, contentColor = Color.White),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(tr("全部清理", "Clear All"), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        CacheStatChip(tr("图片缓存", "Images"), formatBytesLabel(cacheStats.imageBytes), Modifier.weight(1f))
                        CacheStatChip(tr("视频/封面", "Videos"), formatBytesLabel(cacheStats.videoBytes), Modifier.weight(1f))
                        CacheStatChip(tr("临时文件", "Temp"), formatBytesLabel(cacheStats.tempBytes), Modifier.weight(1f))
                    }
                }
            }
        }

        // 2. 图片缓存设置与上限
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfaceDark,
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tr("图片缓存", "Image Cache"), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                            Text(tr("缓存缩略图与原图预览，秒存相册依赖此缓存", "Caches thumbnails & full images for instant saving"), fontSize = 11.sp, color = TextSecondary)
                        }
                        Switch(
                            checked = cacheConfig.enableImageCache,
                            onCheckedChange = { onSaveConfig(cacheConfig.copy(enableImageCache = it)) },
                            colors = SwitchDefaults.colors(checkedThumbColor = BackgroundDark, checkedTrackColor = PrimaryPurple)
                        )
                    }

                    Text(tr("图片缓存上限", "Image Cache Limit"), fontSize = 12.sp, color = TextSecondary)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(128, 256, 512, 1024, 0).forEach { mb ->
                            val selected = cacheConfig.imageCacheLimitMb == mb
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (selected) PrimaryPurpleBg else BackgroundAlt,
                                border = BorderStroke(1.dp, if (selected) PrimaryPurple else BorderSubtle),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { onSaveConfig(cacheConfig.copy(imageCacheLimitMb = mb)) }
                            ) {
                                Text(
                                    text = when {
                                        mb <= 0 -> tr("无上限", "Unlimited")
                                        mb >= 1024 -> "${mb / 1024} GB"
                                        else -> "$mb MB"
                                    },
                                    fontSize = 12.sp,
                                    color = if (selected) PrimaryPurpleLight else TextSecondary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = onClearImageCache,
                        border = BorderStroke(1.dp, BorderDefault),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(tr("清理图片缓存 (${formatBytesLabel(cacheStats.imageBytes)})", "Clear Image Cache (${formatBytesLabel(cacheStats.imageBytes)})"), color = TextPrimary, fontSize = 12.sp)
                    }
                }
            }
        }

        // 3. 视频缓存设置与上限
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfaceDark,
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tr("视频边下边存缓存", "Video Streaming Cache"), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                            Text(tr("重播与回拖时直接读本地缓存，减少重复拉流", "Reads local cache on replay/seek to save bandwidth"), fontSize = 11.sp, color = TextSecondary)
                        }
                        Switch(
                            checked = cacheConfig.enableVideoCache,
                            onCheckedChange = { onSaveConfig(cacheConfig.copy(enableVideoCache = it)) },
                            colors = SwitchDefaults.colors(checkedThumbColor = BackgroundDark, checkedTrackColor = PrimaryPurple)
                        )
                    }

                    Text(tr("视频缓存上限", "Video Cache Limit"), fontSize = 12.sp, color = TextSecondary)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(256, 512, 1024, 2048, 0).forEach { mb ->
                            val selected = cacheConfig.videoCacheLimitMb == mb
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (selected) PrimaryPurpleBg else BackgroundAlt,
                                border = BorderStroke(1.dp, if (selected) PrimaryPurple else BorderSubtle),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { onSaveConfig(cacheConfig.copy(videoCacheLimitMb = mb)) }
                            ) {
                                Text(
                                    text = when {
                                        mb <= 0 -> tr("无上限", "Unlimited")
                                        mb >= 1024 -> "${mb / 1024} GB"
                                        else -> "$mb MB"
                                    },
                                    fontSize = 12.sp,
                                    color = if (selected) PrimaryPurpleLight else TextSecondary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = onClearVideoCache,
                        border = BorderStroke(1.dp, BorderDefault),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(tr("清理视频与封面缓存 (${formatBytesLabel(cacheStats.videoBytes)})", "Clear Video Cache (${formatBytesLabel(cacheStats.videoBytes)})"), color = TextPrimary, fontSize = 12.sp)
                    }
                }
            }
        }

        // 4. 其他实用缓存设置
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfaceDark,
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(tr("上传去重指纹记录", "Upload Dedup Hashes"), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Text(
                        text = tr("本地记录已上传文件的 SHA-256 指纹实现秒传复用。若你手动清理过服务端 input 目录，可重置此处记录。", "Stores SHA-256 hashes of uploaded files to avoid re-uploading. Reset if you cleared server input."),
                        fontSize = 11.sp,
                        color = TextSecondary
                    )
                    OutlinedButton(
                        onClick = onClearUploadHashCache,
                        border = BorderStroke(1.dp, BorderDefault),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(tr("重置上传指纹记录", "Reset Upload Hash Cache"), color = TextPrimary, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun CacheStatChip(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = BackgroundAlt,
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(label, fontSize = 10.sp, color = TextHint)
            Text(value, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
        }
    }
}

private fun formatBytesLabel(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.getDefault(), "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.getDefault(), "%.1f MB", mb)
    val gb = mb / 1024.0
    return String.format(Locale.getDefault(), "%.2f GB", gb)
}

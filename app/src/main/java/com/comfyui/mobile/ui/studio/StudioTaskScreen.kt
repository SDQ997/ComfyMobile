package com.comfyui.mobile.ui.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.comfyui.mobile.data.models.AssetKind
import com.comfyui.mobile.data.models.HistoryAssetItem
import com.comfyui.mobile.ui.i18n.AppI18n
import com.comfyui.mobile.ui.i18n.tr
import com.comfyui.mobile.ui.theme.*
import kotlin.math.roundToInt

@Composable
fun StudioTaskScreen(
    runningTask: RunningTaskUi?,
    queuedTasks: List<QueuedTaskUi>,
    completedTasks: List<CompletedTaskUi>,
    fullDurationFormat: Boolean,
    onInterrupt: () -> Unit,
    onCancelQueued: (String) -> Unit,
    onClearCompleted: () -> Unit,
    onRefreshQueue: () -> Unit,
    onPreviewAsset: (HistoryAssetItem) -> Unit,
    onRegenerate: (CompletedTaskUi) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundDark)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(tr("任务队列", "Task Queue"), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (completedTasks.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = SurfaceDark,
                        border = BorderStroke(0.75.dp, BorderSubtle),
                        modifier = Modifier
                            .height(36.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(onClick = onClearCompleted)
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(tr("清空历史", "Clear History"), color = TextSecondary, fontSize = 12.sp)
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = SurfaceDark,
                    border = BorderStroke(0.75.dp, BorderSubtle),
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onRefreshQueue)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Refresh, tr("刷新队列", "Refresh Queue"), tint = TextSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (runningTask == null && queuedTasks.isEmpty() && completedTasks.isEmpty()) {
                item {
                    StudioCard(
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Bolt, null, tint = TextHint, modifier = Modifier.size(36.dp))
                            Text(tr("当前没有运行中的任务", "No Running Tasks"), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                            Text(tr("在创作大厅选择工作流并提交后，这里会实时显示生成进度", "Submit a workflow from Studio to track live progress here"), fontSize = 12.sp, color = TextSecondary)
                        }
                    }
                }
            }

            if (runningTask != null) {
                item {
                    Text(tr("正在运行", "Running"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextHint)
                }
                item {
                    StudioCard(
                        shape = RoundedCornerShape(18.dp),
                        isHero = true,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val hasStepProgress = runningTask.maxStep > 0
                                val isProgressFull = hasStepProgress && runningTask.step >= runningTask.maxStep
                                Text(
                                    text = runningTask.workflowName,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(12.dp))
                                Surface(shape = RoundedCornerShape(999.dp), color = PrimaryPurpleBg) {
                                    Text(
                                        text = when {
                                            isProgressFull -> tr("即将完成", "Finishing")
                                            hasStepProgress -> tr("生成中 ${(runningTask.progress * 100).roundToInt()}%", "Running ${(runningTask.progress * 100).roundToInt()}%")
                                            else -> tr("准备中", "Preparing")
                                        },
                                        color = PrimaryPurpleLight,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            if (runningTask.maxStep > 0) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(BackgroundAlt)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .fillMaxWidth(runningTask.progress.coerceAtLeast(0.05f))
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(Brush.horizontalGradient(listOf(GradientStart, GradientEnd)))
                                    )
                                }
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(999.dp)),
                                    color = PrimaryPurple,
                                    trackColor = BackgroundAlt
                                )
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                OutlinedButton(
                                    onClick = onInterrupt,
                                    border = BorderStroke(1.dp, SemanticRose.copy(alpha = 0.4f)),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                ) {
                                    Text(tr("中断任务", "Interrupt"), color = SemanticRose, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }

            if (queuedTasks.isNotEmpty()) {
                item {
                    Text(tr("排队中 (${queuedTasks.size})", "Queued (${queuedTasks.size})"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextHint)
                }
                items(queuedTasks, key = { it.promptId }) { q ->
                    StudioCard(
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(q.workflowName, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                                Text(tr("等待执行...", "Waiting..."), fontSize = 11.sp, color = SemanticAmber)
                            }
                            TextButton(onClick = { onCancelQueued(q.promptId) }) {
                                Text(tr("取消", "Cancel"), color = SemanticRose, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            if (completedTasks.isNotEmpty()) {
                item {
                    Text(tr("任务历史 (${completedTasks.size})", "History (${completedTasks.size})"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextHint)
                }
                items(completedTasks, key = { it.promptId }) { done ->
                    var logsExpanded by remember(done.promptId) { mutableStateOf(false) }
                    val firstOutput = done.outputs.firstOrNull()
                    StudioCard(
                        shape = RoundedCornerShape(16.dp),
                        borderOverride = if (done.isSuccess) null else BorderStroke(1.dp, SemanticRose.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(enabled = firstOutput != null) { firstOutput?.let(onPreviewAsset) }
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = done.workflowName,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val durationText = done.durationSec?.let {
                                        tr("耗时 ${formatTaskDuration(it, fullDurationFormat)} · ", "${formatTaskDuration(it, fullDurationFormat)} · ")
                                    } ?: ""
                                    val hintText = if (firstOutput != null) "${durationText}${firstOutput.filename}" else tr("${durationText}${done.logs.size} 条日志", "${durationText}${done.logs.size} logs")
                                    Text(hintText, fontSize = 11.sp, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (done.isSuccess) SemanticGreenBg else SemanticRoseBg
                                ) {
                                    Text(
                                        text = done.statusLabel,
                                        color = if (done.isSuccess) SemanticGreen else SemanticRose,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (done.logs.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { logsExpanded = !logsExpanded }
                                            .padding(vertical = 2.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = tr("执行日志 (${done.logs.size})", "Logs (${done.logs.size})"),
                                            fontSize = 11.sp,
                                            color = PrimaryPurpleLight,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Icon(
                                            imageVector = if (logsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                            contentDescription = tr("展开日志", "Expand Logs"),
                                            tint = PrimaryPurpleLight,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else {
                                    Spacer(Modifier.weight(1f))
                                }
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = SurfaceElevated,
                                    border = BorderStroke(0.75.dp, BorderSubtle),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable { onRegenerate(done) }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Replay,
                                            contentDescription = tr("重新生成", "Regenerate"),
                                            tint = TextPrimary,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = tr("重新生成", "Regenerate"),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = TextPrimary
                                        )
                                    }
                                }
                            }
                            if (done.logs.isNotEmpty() && logsExpanded) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = BackgroundAlt,
                                    border = BorderStroke(1.dp, BorderSubtle),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        done.logs.forEach { line ->
                                            val isErr = line.contains("错误") || line.contains("失败") || line.contains("error", ignoreCase = true) || line.contains("fail", ignoreCase = true)
                                            Text(
                                                text = line,
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace,
                                                color = if (isErr) SemanticRose else TextSecondary,
                                                lineHeight = 15.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatTaskDuration(sec: Int, fullFormat: Boolean): String {
    if (!fullFormat) return "${sec}s"
    val h = sec / 3600
    val m = (sec % 3600) / 60
    val s = sec % 60
    return when {
        h > 0 -> AppI18n.tr("${h}时${m}分${s}秒", "${h}h ${m}m ${s}s")
        m > 0 -> AppI18n.tr("${m}分${s}秒", "${m}m ${s}s")
        else -> AppI18n.tr("${s}秒", "${s}s")
    }
}

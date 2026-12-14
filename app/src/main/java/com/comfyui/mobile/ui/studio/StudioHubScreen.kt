package com.comfyui.mobile.ui.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.comfyui.mobile.ui.i18n.tr
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.comfyui.mobile.data.models.MobileWorkflowItem
import com.comfyui.mobile.data.models.WorkflowCategory
import com.comfyui.mobile.ui.theme.*

@Composable
fun StudioHubScreen(
    workflows: List<MobileWorkflowItem>,
    draftWorkflowPaths: Set<String> = emptySet(),
    selectedCategory: WorkflowCategory?,
    isLoading: Boolean,
    isConnected: Boolean,
    onSelectCategory: (WorkflowCategory?) -> Unit,
    onRefresh: () -> Unit,
    onOpenWorkflow: (MobileWorkflowItem) -> Unit,
    onGoSettings: () -> Unit
) {
    val filtered = if (selectedCategory == null) workflows else workflows.filter { it.category == selectedCategory }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundDark)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(12.dp))

        // 顶部标题栏
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = tr("工作台", "Studio"),
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Text(
                    text = tr("${workflows.size} 个可用创作流", "${workflows.size} workflows available"),
                    fontSize = 12.sp,
                    color = TextHint
                )
            }
            Surface(
                shape = CircleShape,
                color = SurfaceDark,
                border = BorderStroke(0.75.dp, BorderSubtle),
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onRefresh)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = PrimaryPurple
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = tr("刷新", "Refresh"),
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // 极简下划线分类栏
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                CategoryTab(
                    label = tr("全部", "All"),
                    selected = selectedCategory == null,
                    onClick = { onSelectCategory(null) }
                )
                listOf(
                    WorkflowCategory.T2I,
                    WorkflowCategory.I2I,
                    WorkflowCategory.T2V,
                    WorkflowCategory.I2V,
                    WorkflowCategory.FL2V,
                    WorkflowCategory.V2V,
                    WorkflowCategory.OTHER
                ).forEach { cat ->
                    CategoryTab(
                        label = cat.label,
                        selected = selectedCategory == cat,
                        onClick = { onSelectCategory(cat) }
                    )
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = BorderSubtle)
        }

        Spacer(Modifier.height(16.dp))

        if (!isConnected && workflows.isEmpty()) {
            EmptyHubCard(
                title = tr("尚未连接 ComfyUI", "ComfyUI Disconnected"),
                subtitle = tr("请先前往设置页填写你的 ComfyUI 地址（如 http://192.168.1.8:8188）", "Go to Settings to configure your ComfyUI server URL (e.g. http://192.168.1.8:8188)"),
                actionLabel = tr("去设置连接", "Open Settings"),
                onAction = onGoSettings
            )
        } else if (filtered.isEmpty() && isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = PrimaryPurple)
            }
        } else if (filtered.isEmpty()) {
            EmptyHubCard(
                title = tr("暂无 mobile- 工作流", "No mobile- Workflows"),
                subtitle = tr("请确认远程 apiWorkFlows 目录中有以 mobile-t2i-xxx.json 命名的 API 格式工作流", "Make sure your workflows folder contains API-format files named like mobile-t2i-xxx.json"),
                actionLabel = tr("重新拉取", "Reload"),
                onAction = onRefresh
            )
        } else {
            val heroItem = filtered.firstOrNull()
            val restItems = if (filtered.size > 1) filtered.drop(1) else emptyList()
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 96.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (heroItem != null) {
                    item(key = "hero_${heroItem.relativePath}", span = { GridItemSpan(2) }) {
                        FeaturedWorkflowHeroCard(
                            item = heroItem,
                            hasDraft = heroItem.relativePath in draftWorkflowPaths,
                            onClick = { onOpenWorkflow(heroItem) }
                        )
                    }
                }
                items(restItems, key = { it.relativePath }) { item ->
                    WorkflowHubCard(
                        item = item,
                        hasDraft = item.relativePath in draftWorkflowPaths,
                        onClick = { onOpenWorkflow(item) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryTab(label: String, selected: Boolean, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(top = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            color = if (selected) TextPrimary else TextHint,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        Box(
            modifier = Modifier
                .width(20.dp)
                .height(2.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(if (selected) TextPrimary else Color.Transparent)
        )
    }
}

@Composable
private fun FeaturedWorkflowHeroCard(
    item: MobileWorkflowItem,
    hasDraft: Boolean,
    onClick: () -> Unit
) {
    StudioCard(
        shape = RoundedCornerShape(20.dp),
        isHero = true,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = PrimaryPurpleBg,
                            border = BorderStroke(0.5.dp, BorderActive)
                        ) {
                            Text(
                                text = item.category.label,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = TextPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        if (hasDraft) {
                            DraftBadge()
                        }
                    }
                    Icon(
                        imageVector = categoryIcon(item.category),
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = item.displayName,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = tr("快速进入创作配置", "Quick start workflow configuration"),
                            fontSize = 12.sp,
                            color = TextSecondary
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = PrimaryPurple
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = BackgroundDark,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = tr("开始创作", "Start"),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = BackgroundDark
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DraftBadge() {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = SemanticAmber.copy(alpha = 0.16f),
        border = BorderStroke(0.5.dp, SemanticAmber.copy(alpha = 0.45f))
    ) {
        Text(
            text = tr("草稿", "Draft"),
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = SemanticAmber,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun WorkflowHubCard(
    item: MobileWorkflowItem,
    hasDraft: Boolean,
    onClick: () -> Unit
) {
    StudioCard(
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(SurfaceElevated),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = categoryIcon(item.category),
                        contentDescription = null,
                        tint = TextPrimary,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (hasDraft) {
                        DraftBadge()
                    }
                    Icon(
                        imageVector = Icons.Rounded.NorthEast,
                        contentDescription = null,
                        tint = TextHint,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = item.category.label,
                    fontSize = 11.sp,
                    color = TextHint
                )
                Text(
                    text = item.displayName,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun EmptyHubCard(
    title: String,
    subtitle: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = SurfaceDark,
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.CloudOff,
                contentDescription = null,
                tint = TextHint,
                modifier = Modifier.size(36.dp)
            )
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Text(subtitle, fontSize = 13.sp, color = TextSecondary)
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onAction,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple, contentColor = BackgroundDark),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(actionLabel, color = BackgroundDark, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

private fun categoryIcon(cat: WorkflowCategory): ImageVector = when (cat) {
    WorkflowCategory.T2I -> Icons.Rounded.AutoAwesome
    WorkflowCategory.I2I -> Icons.Rounded.Brush
    WorkflowCategory.T2V -> Icons.Rounded.Videocam
    WorkflowCategory.I2V -> Icons.Rounded.MovieCreation
    WorkflowCategory.FL2V -> Icons.Rounded.Slideshow
    WorkflowCategory.V2V -> Icons.Rounded.AutoFixHigh
    WorkflowCategory.OTHER -> Icons.Rounded.Widgets
}

package com.comfyui.mobile.data.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/**
 * ComfyUI 任务状态
 */
enum class TaskStatus {
    IDLE,
    PENDING,
    RUNNING,
    COMPLETED,
    FAILED,
    CANCELLED;

    companion object {
        fun fromString(value: String): TaskStatus = when (value.lowercase()) {
            "pending" -> PENDING
            "running", "executing" -> RUNNING
            "completed", "success" -> COMPLETED
            "failed", "error" -> FAILED
            "cancelled" -> CANCELLED
            else -> PENDING
        }
    }
}

/**
 * 任务执行进度
 */
@Serializable
data class TaskProgress(
    val promptId: String,
    val status: TaskStatus = TaskStatus.PENDING,
    val currentNode: String = "",
    val progress: Float = 0f,      // 0.0 ~ 1.0
    val totalNodes: Int = 0,
    val completedNodes: Int = 0,
    val previewImage: String? = null,  // Base64 预览图
    val errorMessage: String? = null,
    val startTime: Long = System.currentTimeMillis(),
    val endTime: Long? = null
)

/**
 * 任务输出
 */
@Serializable
data class TaskOutput(
    val nodeId: String,
    val filename: String,
    val type: OutputType = OutputType.IMAGE,
    val url: String? = null,
    val thumbnail: String? = null       // Base64 缩略图
)

enum class OutputType {
    IMAGE,
    VIDEO,
    AUDIO,
    OTHER
}

/**
 * WebSocket 消息
 */
@Serializable
data class WebSocketMessage(
    val type: String = "",
    val data: JsonObject = JsonObject(emptyMap())
)

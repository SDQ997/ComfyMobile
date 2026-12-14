package com.comfyui.mobile.data.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/**
 * ComfyUI 工作流模型
 */
@Serializable
data class WorkflowInfo(
    val name: String = "",
    val path: String = "",
    val description: String = "",
    val nodeCount: Int = 0,
    val category: String = "",
    val thumbnail: String? = null
)

/**
 * ComfyUI API 返回的工作流列表
 */
@Serializable
data class WorkflowListResponse(
    val workflows: List<WorkflowInfo> = emptyList()
)

/**
 * 工作流提交请求
 */
@Serializable
data class SubmitWorkflowRequest(
    val prompt: JsonObject,
    val clientId: String,
    @SerialName("extra_data")
    val extraData: JsonObject = JsonObject(emptyMap())
)

/**
 * 提交响应
 */
@Serializable
data class SubmitWorkflowResponse(
    @SerialName("prompt_id")
    val promptId: String = "",
    val number: Int = 0,
    @SerialName("node_errors")
    val nodeErrors: JsonObject = JsonObject(emptyMap())
)

/**
 * 工作流历史记录
 */
@Serializable
data class HistoryEntry(
    @SerialName("prompt_id")
    val promptId: String = "",
    val outputs: JsonObject = JsonObject(emptyMap()),
    val status: JsonObject = JsonObject(emptyMap())
)

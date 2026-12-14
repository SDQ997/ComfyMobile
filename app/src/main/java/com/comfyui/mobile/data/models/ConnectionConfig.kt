package com.comfyui.mobile.data.models

import kotlinx.serialization.Serializable

/**
 * 连接配置模型 - 对应 Flutter 版 ConnectionConfig
 */
@Serializable
data class ConnectionConfig(
    val id: String = "",
    val name: String = "",
    val host: String = "",
    val port: Int = 8188,
    val useSSL: Boolean = false,
    val isFavorite: Boolean = false,
    val lastUsed: Long = 0L
) {
    /** 生成完整的基础 URL（port <= 0 时省略端口，使用协议默认 80/443） */
    val baseUrl: String
        get() {
            val protocol = if (useSSL) "https" else "http"
            val formattedHost = if (host.contains(':') && !host.startsWith("[")) "[$host]" else host
            return if (port > 0) "$protocol://$formattedHost:$port" else "$protocol://$formattedHost"
        }

    /** WebSocket URL */
    val wsUrl: String
        get() {
            val protocol = if (useSSL) "wss" else "ws"
            val formattedHost = if (host.contains(':') && !host.startsWith("[")) "[$host]" else host
            return if (port > 0) "$protocol://$formattedHost:$port/ws" else "$protocol://$formattedHost/ws"
        }

    /** 是否有效（已填写地址） */
    val isValid: Boolean
        get() = host.isNotBlank()
}

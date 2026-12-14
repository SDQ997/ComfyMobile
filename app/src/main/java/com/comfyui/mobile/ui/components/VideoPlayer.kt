package com.comfyui.mobile.ui.components

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import java.io.File

@OptIn(UnstableApi::class)
internal object VideoCacheProvider {
    @Volatile
    private var cache: SimpleCache? = null
    @Volatile
    private var enabled: Boolean = true
    @Volatile
    private var maxCacheBytes: Long = 512L * 1024L * 1024L

    fun isEnabled(): Boolean = enabled

    fun configure(context: Context, enableCache: Boolean, limitMb: Int) {
        val newLimitBytes = if (limitMb <= 0) 0L else limitMb.coerceIn(64, 8192).toLong() * 1024L * 1024L
        val needRebuild = cache != null && (enabled != enableCache || maxCacheBytes != newLimitBytes)
        enabled = enableCache
        maxCacheBytes = newLimitBytes
        if (needRebuild) {
            synchronized(this) {
                runCatching { cache?.release() }
                cache = null
            }
        }
    }

    fun clearCache(context: Context) {
        synchronized(this) {
            runCatching { cache?.release() }
            cache = null
            val cacheDir = File(context.applicationContext.cacheDir, "video_stream_cache")
            runCatching { cacheDir.deleteRecursively() }
        }
    }

    fun removeUrl(context: Context, url: String) {
        if (url.isBlank()) return
        runCatching {
            getCache(context).removeResource(url)
        }
    }

    fun getCache(context: Context): SimpleCache {
        return cache ?: synchronized(this) {
            cache ?: run {
                val cacheDir = File(context.applicationContext.cacheDir, "video_stream_cache")
                val evictor = if (maxCacheBytes <= 0L) NoOpCacheEvictor() else LeastRecentlyUsedCacheEvictor(maxCacheBytes)
                val dbProvider = StandaloneDatabaseProvider(context.applicationContext)
                SimpleCache(cacheDir, evictor, dbProvider).also { cache = it }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayer(
    videoUrl: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val authHeaders = remember(videoUrl) {
        (context.applicationContext as? com.comfyui.mobile.ComfyUIMobileApp)?.api?.getAuthHeaders().orEmpty()
    }

    // 创建并记住带本地磁盘缓存的 ExoPlayer（已缓冲片段回拖/重放直接读本地，不再重复请求服务端）
    val exoPlayer = remember(authHeaders) {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(30_000)
            .apply {
                if (authHeaders.isNotEmpty()) setDefaultRequestProperties(authHeaders)
            }

        val mediaDataSourceFactory = if (VideoCacheProvider.isEnabled()) {
            CacheDataSource.Factory()
                .setCache(VideoCacheProvider.getCache(context))
                .setUpstreamDataSourceFactory(httpFactory)
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        } else {
            httpFactory
        }

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 2_000,
                /* maxBufferMs = */ 60_000,
                /* bufferForPlaybackMs = */ 1_000,
                /* bufferForPlaybackAfterRebufferMs = */ 2_000
            )
            .build()

        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(mediaDataSourceFactory))
            .setLoadControl(loadControl)
            .build()
            .apply {
                playWhenReady = true
                repeatMode = Player.REPEAT_MODE_OFF
            }
    }

    LaunchedEffect(videoUrl) {
        try {
            val mediaItem = MediaItem.fromUri(Uri.parse(videoUrl))
            exoPlayer.setMediaItem(mediaItem)
            exoPlayer.prepare()
        } catch (e: Exception) {
            errorMessage = e.message
        }
    }

    DisposableEffect(Unit) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) {
                    exoPlayer.play()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                errorMessage = "播放错误: ${error.message}"
            }
        }

        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = true
                    setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                    controllerShowTimeoutMs = -1
                    player = exoPlayer
                }
            },
            modifier = Modifier.fillMaxSize(),
            update = { playerView ->
                playerView.player = exoPlayer
            }
        )

        errorMessage?.let { error ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.7f))
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = error,
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

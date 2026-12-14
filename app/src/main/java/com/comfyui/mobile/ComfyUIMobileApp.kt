package com.comfyui.mobile

import android.app.Application
import android.util.Log
import coil.Coil
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.CachePolicy
import com.comfyui.mobile.data.api.ComfyUIApi
import com.comfyui.mobile.data.local.PreferencesManager
import com.comfyui.mobile.data.models.CacheConfig
import com.comfyui.mobile.ui.components.VideoCacheProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class ComfyUIMobileApp : Application(), ImageLoaderFactory {

    lateinit var api: ComfyUIApi
        private set
    
    private lateinit var prefs: PreferencesManager

    override fun onCreate() {
        super.onCreate()
        instance = this
        val sp = getSharedPreferences("comfyui_device", MODE_PRIVATE)
        val persistentClientId = sp.getString("client_id", null) ?: java.util.UUID.randomUUID().toString().also {
            sp.edit().putString("client_id", it).apply()
        }
        api = ComfyUIApi(clientId = persistentClientId)
        prefs = PreferencesManager(this)
        restoreSavedConnection()
    }

    @Volatile
    private var currentCacheConfig: CacheConfig = CacheConfig()

    private val imageOkHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(ComfyUIApi.dualStackDns)
            .addInterceptor { chain ->
                val headers = api.getAuthHeaders()
                val req = if (headers.isNotEmpty()) {
                    val b = chain.request().newBuilder()
                    headers.forEach { (k, v) -> b.header(k, v) }
                    b.build()
                } else {
                    chain.request()
                }
                chain.proceed(req)
            }
            .dispatcher(Dispatcher().apply {
                maxRequests = 64
                maxRequestsPerHost = 16
            })
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    override fun newImageLoader(): ImageLoader = buildImageLoader(currentCacheConfig)

    fun applyCacheConfig(config: CacheConfig) {
        currentCacheConfig = config
        VideoCacheProvider.configure(this, config.enableVideoCache, config.videoCacheLimitMb)
        Coil.setImageLoader(buildImageLoader(config))
    }

    private fun buildImageLoader(config: CacheConfig): ImageLoader {
        val builder = ImageLoader.Builder(this)
            .okHttpClient { imageOkHttpClient }
            .respectCacheHeaders(false)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .crossfade(true)

        if (config.enableImageCache) {
            val limitBytes = if (config.imageCacheLimitMb <= 0) {
                64L * 1024L * 1024L * 1024L // 无上限（64GB 足够覆盖移动端本地存储）
            } else {
                config.imageCacheLimitMb.coerceIn(32, 4096).toLong() * 1024L * 1024L
            }
            builder.diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(limitBytes)
                    .build()
            }
        } else {
            builder.diskCachePolicy(CachePolicy.DISABLED)
        }
        return builder.build()
    }

    private fun restoreSavedConnection() {
        val prefs = PreferencesManager(this)
        try {
            runBlocking {
                withTimeout(2000) {
                    currentCacheConfig = prefs.cacheConfig.first()
                    VideoCacheProvider.configure(
                        this@ComfyUIMobileApp,
                        currentCacheConfig.enableVideoCache,
                        currentCacheConfig.videoCacheLimitMb
                    )
                    api.setAccessToken(prefs.accessToken.first())
                    api.setNodeConfig(prefs.nodeUrl.first(), prefs.nodePort.first())
                    val config = prefs.currentConnection.first { it != null }
                    if (config != null && config.isValid) {
                        api.setBaseUrl(config.baseUrl)
                        Log.d("ComfyUI_App", "Restored connection: ${config.baseUrl}")
                        
                        // 异步测试连接，如果失败则断开
                        testConnectionAsync(config)
                    }
                }
            }
        } catch (e: Exception) {
            Log.d("ComfyUI_App", "No saved connection to restore: ${e.message}")
        }
    }

    private fun testConnectionAsync(config: com.comfyui.mobile.data.models.ConnectionConfig) {
        CoroutineScope(Dispatchers.IO).launch {
            launch { api.checkNodeHealth() }
            try {
                val result = api.testConnection()
                result.fold(
                    onSuccess = { latency ->
                        Log.d("ComfyUI_App", "Connection test successful: ${latency}ms")
                    },
                    onFailure = { e ->
                        Log.w("ComfyUI_App", "Startup connection test failed (keeping saved config): ${e.message}")
                    }
                )
            } catch (e: Exception) {
                Log.w("ComfyUI_App", "Startup connection test error (keeping saved config): ${e.message}")
            }
        }
    }

    companion object {
        lateinit var instance: ComfyUIMobileApp
            private set
    }
}

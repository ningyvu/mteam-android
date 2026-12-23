package com.ningyvu.mteam.data.remote

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import coil.ImageLoader
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.ningyvu.mteam.BuildConfig
import com.ningyvu.mteam.data.local.ConfigStore
import com.ningyvu.mteam.data.model.AppConfig
import com.ningyvu.mteam.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

object MTeamJson {
    val instance: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
        encodeDefaults = true
    }
}

class MTeamHeaderAndHostInterceptor(
    private val configProvider: () -> AppConfig,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): okhttp3.Response {
        val original = chain.request()
        val config = configProvider()

        val targetBaseUrl = config.baseUrl.toHttpUrlOrNull()
        val newUrl = if (targetBaseUrl != null && original.header(HEADER_SKIP_REWRITE) == null) {
            original.url.newBuilder()
                .scheme(targetBaseUrl.scheme)
                .host(targetBaseUrl.host)
                .port(targetBaseUrl.port)
                .build()
        } else {
            original.url
        }

        val builder = original.newBuilder()
            .url(newUrl)
            .removeHeader(HEADER_SKIP_REWRITE)
            .header("Accept", "application/json, text/plain, */*")
            .header("User-Agent", config.userAgent.ifBlank { AppConfig.DEFAULT_USER_AGENT })

        val explicitKey = original.header("x-api-key")
        if (explicitKey.isNullOrBlank() && config.apiKey.isNotBlank()) {
            builder.header("x-api-key", config.apiKey)
        }

        return chain.proceed(builder.build())
    }

    companion object {
        const val HEADER_SKIP_REWRITE = "X-Internal-Skip-Host-Rewrite"
    }
}

class MTeamNetworkClient(
    private val configStore: ConfigStore,
) {
    val apiOkHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .addInterceptor(MTeamHeaderAndHostInterceptor { configStore.currentConfig() })
        .apply {
            if (BuildConfig.DEBUG) {
                addInterceptor(
                    HttpLoggingInterceptor().apply {
                        level = HttpLoggingInterceptor.Level.BASIC
                        redactHeader("x-api-key")
                    }
                )
            }
        }
        .build()

    val mediaOkHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .addInterceptor { chain ->
            val ua = configStore.currentConfig().userAgent.ifBlank { AppConfig.DEFAULT_USER_AGENT }
            val req = chain.request().newBuilder()
                .header("User-Agent", ua)
                .build()
            chain.proceed(req)
        }
        .build()

    val apiService: MTeamApiService = createService(
        baseUrl = AppConfig.DEFAULT_BASE_URL,
        client = apiOkHttpClient,
    )

    fun createTemporaryService(config: AppConfig): MTeamApiService {
        val tempClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .addInterceptor(MTeamHeaderAndHostInterceptor { config })
            .build()
        return createService(config.baseUrl, tempClient)
    }

    fun createImageLoader(context: Context): ImageLoader {
        return ImageLoader.Builder(context)
            .okHttpClient(mediaOkHttpClient)
            .components {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }
            .memoryCache {
                MemoryCache.Builder(context)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(context.cacheDir.resolve("coil_image_cache"))
                    .maxSizeBytes(128L * 1024L * 1024L)
                    .build()
            }
            .crossfade(true)
            .build()
    }

    suspend fun downloadTorrentToDownloads(
        context: Context,
        downloadUrl: String,
        suggestedName: String,
    ): Result<SavedTorrentFile> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(downloadUrl)
                .get()
                .build()
            val response = mediaOkHttpClient.newCall(request).execute()
            response.use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("下载失败 (HTTP ${resp.code})")
                }
                val bytes = resp.body?.bytes() ?: throw IOException("响应内容为空")
                if (bytes.isEmpty()) {
                    throw IOException("种子文件为空")
                }

                val fileName = Formatters.buildTorrentFileName(suggestedName)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val resolver = context.contentResolver
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                        put(MediaStore.Downloads.MIME_TYPE, "application/x-bittorrent")
                        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/MTeam")
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }
                    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: throw IOException("无法在下载目录创建文件")
                    resolver.openOutputStream(uri)?.use { out ->
                        out.write(bytes)
                    } ?: throw IOException("无法写入文件")
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    SavedTorrentFile(fileName = fileName, uri = uri, locationLabel = "Download/MTeam/$fileName")
                } else {
                    @Suppress("DEPRECATION")
                    val dir = File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                        "MTeam",
                    ).apply { mkdirs() }
                    val file = File(dir, fileName)
                    FileOutputStream(file).use { it.write(bytes) }
                    SavedTorrentFile(fileName = fileName, uri = Uri.fromFile(file), locationLabel = file.absolutePath)
                }
            }
        }
    }

    companion object {
        fun createService(baseUrl: String, client: OkHttpClient): MTeamApiService {
            val normalized = baseUrl.trim().trimEnd('/') + "/"
            val contentType = "application/json".toMediaType()
            return Retrofit.Builder()
                .baseUrl(normalized)
                .client(client)
                .addConverterFactory(MTeamJson.instance.asConverterFactory(contentType))
                .build()
                .create(MTeamApiService::class.java)
        }
    }
}

data class SavedTorrentFile(
    val fileName: String,
    val uri: Uri,
    val locationLabel: String,
)

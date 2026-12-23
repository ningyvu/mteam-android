package com.ningyvu.mteam.data.remote

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.ningyvu.mteam.BuildConfig
import com.ningyvu.mteam.data.model.AppReleaseInfo
import com.ningyvu.mteam.data.model.asBoolOrFalse
import com.ningyvu.mteam.data.model.asLongOrZero
import com.ningyvu.mteam.data.model.arrayOrEmpty
import com.ningyvu.mteam.data.model.str
import com.ningyvu.mteam.data.model.strOrEmpty
import com.ningyvu.mteam.util.SemVer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val release: AppReleaseInfo) : UpdateCheckResult
    data class UpToDate(val latestTag: String?) : UpdateCheckResult
}

enum class InstallLaunchResult {
    LAUNCHED,
    NEEDS_PERMISSION,
    FAILED,
}

class AppUpdateService(
    private val releasesApiUrl: String = DEFAULT_RELEASES_API_URL,
    private val httpClient: OkHttpClient = defaultClient(),
) {
    suspend fun checkForUpdate(
        currentVersion: String = BuildConfig.VERSION_NAME,
        includePrerelease: Boolean,
    ): Result<UpdateCheckResult> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(releasesApiUrl)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "mteam-android/$currentVersion")
                .get()
                .build()

            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val hint = if (resp.code == 403) "GitHub API 频率受限 (HTTP 403)" else "HTTP ${resp.code}"
                    throw IOException("检查更新失败: $hint")
                }
                val body = resp.body?.string().orEmpty()
                val jsonArray = MTeamJson.instance.parseToJsonElement(body) as? JsonArray
                    ?: throw IOException("GitHub Releases 响应格式异常")

                val candidates = jsonArray.mapNotNull { element ->
                    val obj = element as? JsonObject ?: return@mapNotNull null
                    parseRelease(obj, includePrerelease)
                }

                if (candidates.isEmpty()) {
                    return@runCatching UpdateCheckResult.UpToDate(latestTag = null)
                }

                val best = candidates.maxWithOrNull { a, b ->
                    val va = SemVer.parseOrNull(a.tagName)
                    val vb = SemVer.parseOrNull(b.tagName)
                    when {
                        va != null && vb != null -> va.compareTo(vb)
                        va != null -> 1
                        vb != null -> -1
                        else -> a.tagName.compareTo(b.tagName)
                    }
                } ?: return@runCatching UpdateCheckResult.UpToDate(latestTag = null)

                if (SemVer.isNewer(candidate = best.tagName, current = currentVersion)) {
                    UpdateCheckResult.UpdateAvailable(best)
                } else {
                    UpdateCheckResult.UpToDate(latestTag = best.tagName)
                }
            }
        }
    }

    suspend fun downloadApk(
        context: Context,
        release: AppReleaseInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            // Clean up previous cached APKs to avoid wasting storage
            updatesDir.listFiles()?.forEach { old ->
                if (old.isFile && (old.name.endsWith(".apk") || old.name.endsWith(".part"))) {
                    old.delete()
                }
            }

            val safeName = release.apkName
                .replace(Regex("""[^A-Za-z0-9._-]"""), "_")
                .ifBlank { "mteam-update.apk" }
            val targetFile = File(updatesDir, safeName)
            val partFile = File(updatesDir, "$safeName.part")

            val request = Request.Builder()
                .url(release.apkDownloadUrl)
                .header("User-Agent", "mteam-android/${BuildConfig.VERSION_NAME}")
                .get()
                .build()

            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("下载安装包失败 (HTTP ${resp.code})")
                }
                val body = resp.body ?: throw IOException("安装包响应为空")
                val totalBytes = body.contentLength().takeIf { it > 0L } ?: release.apkSizeBytes

                val digest = MessageDigest.getInstance("SHA-256")
                var downloaded = 0L
                val buffer = ByteArray(16 * 1024)
                var lastReportTime = 0L

                body.byteStream().use { input ->
                    FileOutputStream(partFile).use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            downloaded += read

                            val now = System.currentTimeMillis()
                            if (now - lastReportTime >= 100L || downloaded == totalBytes) {
                                lastReportTime = now
                                onProgress(downloaded, totalBytes)
                            }
                        }
                        output.flush()
                    }
                }
                onProgress(downloaded, totalBytes)

                // Verify SHA-256 digest if GitHub provided one
                val expected = release.expectedSha256?.trim()?.lowercase()
                if (!expected.isNullOrBlank()) {
                    val actual = digest.digest().joinToString("") { "%02x".format(it) }
                    if (actual != expected) {
                        partFile.delete()
                        throw IOException("安装包完整性校验失败 (SHA-256 不匹配)")
                    }
                }

                if (targetFile.exists()) targetFile.delete()
                if (!partFile.renameTo(targetFile)) {
                    partFile.copyTo(targetFile, overwrite = true)
                    partFile.delete()
                }
                targetFile
            }
        }
    }

    fun installApk(context: Context, apkFile: File): InstallLaunchResult {
        if (!apkFile.exists()) return InstallLaunchResult.FAILED
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            return InstallLaunchResult.NEEDS_PERMISSION
        }
        return try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile,
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(intent)
            InstallLaunchResult.LAUNCHED
        } catch (_: Exception) {
            InstallLaunchResult.FAILED
        }
    }

    fun openUnknownSourcesSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
        }
    }

    private fun parseRelease(obj: JsonObject, includePrerelease: Boolean): AppReleaseInfo? {
        if (obj["draft"].asBoolOrFalse()) return null
        val isPrerelease = obj["prerelease"].asBoolOrFalse()
        if (isPrerelease && !includePrerelease) return null

        val tagName = obj.str("tag_name")?.takeIf { it.isNotBlank() } ?: return null
        val assets = obj.arrayOrEmpty("assets").mapNotNull { it as? JsonObject }
        val apkAssets = assets.filter {
            it.strOrEmpty("name").endsWith(".apk", ignoreCase = true) &&
                it.strOrEmpty("browser_download_url").startsWith("https://")
        }
        if (apkAssets.isEmpty()) return null

        val chosenAsset = apkAssets.firstOrNull {
            it.strOrEmpty("name").contains("release", ignoreCase = true)
        } ?: apkAssets.first()

        val rawDigest = chosenAsset.str("digest")
        val sha256 = rawDigest
            ?.takeIf { it.startsWith("sha256:", ignoreCase = true) }
            ?.substringAfter(":")
            ?.trim()
            ?.takeIf { it.length == 64 }

        return AppReleaseInfo(
            tagName = tagName,
            title = obj.str("name")?.takeIf { it.isNotBlank() } ?: tagName,
            releaseNotes = obj.str("body").orEmpty().trim(),
            isPrerelease = isPrerelease,
            publishedAt = obj.str("published_at"),
            htmlUrl = obj.str("html_url").orEmpty(),
            apkName = chosenAsset.strOrEmpty("name"),
            apkDownloadUrl = chosenAsset.strOrEmpty("browser_download_url"),
            apkSizeBytes = chosenAsset["size"].asLongOrZero(),
            expectedSha256 = sha256,
        )
    }

    companion object {
        const val DEFAULT_RELEASES_API_URL =
            "https://api.github.com/repos/ningyvu/mteam-android/releases?per_page=20"

        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }
}

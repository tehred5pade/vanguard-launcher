package com.vanguard.launcher.domain.updater

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Immutable
import androidx.core.content.FileProvider
import com.vanguard.launcher.BuildConfig
import com.vanguard.launcher.data.security.SecureTokenStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

@Immutable
data class UpdateInfo(
    val tagName: String,
    val versionName: String,
    val releaseName: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val apkAssetApiUrl: String?,
    val expectedSha256: String?,
    val isNewer: Boolean
)

sealed interface UpdateCheckResult {
    data class Available(val info: UpdateInfo) : UpdateCheckResult
    data class UpToDate(val currentVersion: String, val latestVersion: String) : UpdateCheckResult
    data class Error(val message: String, val needsAuthHint: Boolean = false) : UpdateCheckResult
}

@Serializable
private data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val assets: List<GitHubAssetDto> = emptyList()
)

@Serializable
private data class GitHubAssetDto(
    val name: String = "",
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
    val url: String = "",
    val size: Long = 0L
)

/**
 * Checks GitHub Releases for `tehred5pade/vanguard-launcher`, compares semantic versions,
 * downloads release APKs over HTTPS (verifying SHA-256 when published in release notes),
 * and launches Android's package installer via a scoped FileProvider.
 */
object GitHubUpdateChecker {

    private const val TIMEOUT_MS = 12_000
    private const val MAX_APK_BYTES = 150L * 1024L * 1024L // 150 MB safety cap

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    suspend fun checkForUpdate(
        context: Context,
        tokenStore: SecureTokenStore,
        currentVersion: String = BuildConfig.VERSION_NAME
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val apiUrl = "https://api.github.com/repos/${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}/releases/latest"
        val token = tokenStore.getGitHubToken()

        val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            setRequestProperty("User-Agent", "VanguardLauncher/$currentVersion")
            if (!token.isNullOrBlank()) {
                setRequestProperty("Authorization", "Bearer $token")
            }
        }

        try {
            val code = conn.responseCode
            when (code) {
                200 -> {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val dto = json.decodeFromString<GitHubReleaseDto>(body)
                    val remoteVer = normalizeVersion(dto.tagName)
                    val newer = isRemoteVersionNewer(currentVersion, remoteVer)
                    val apkAsset = dto.assets.firstOrNull {
                        it.name.endsWith(".apk", ignoreCase = true)
                    }
                    val expectedSha = extractSha256FromBody(dto.body)
                    val info = UpdateInfo(
                        tagName = dto.tagName,
                        versionName = remoteVer,
                        releaseName = dto.name.ifBlank { dto.tagName },
                        releaseNotes = dto.body.ifBlank { "No release notes provided." },
                        htmlUrl = dto.htmlUrl,
                        apkDownloadUrl = apkAsset?.browserDownloadUrl?.takeIf { it.startsWith("https://") },
                        apkAssetApiUrl = apkAsset?.url?.takeIf { it.startsWith("https://") },
                        expectedSha256 = expectedSha,
                        isNewer = newer
                    )
                    if (newer) UpdateCheckResult.Available(info)
                    else UpdateCheckResult.UpToDate(normalizeVersion(currentVersion), remoteVer)
                }
                404 -> UpdateCheckResult.Error(
                    message = "No published GitHub release found (or repository is private without a token).",
                    needsAuthHint = token.isNullOrBlank()
                )
                401, 403 -> UpdateCheckResult.Error(
                    message = "GitHub authentication failed or rate-limited (HTTP $code).",
                    needsAuthHint = true
                )
                else -> UpdateCheckResult.Error("GitHub returned HTTP $code.")
            }
        } catch (e: Exception) {
            UpdateCheckResult.Error("Update check failed: ${e.message ?: "Network error"}")
        } finally {
            conn.disconnect()
        }
    }

    suspend fun downloadAndInstallApk(
        context: Context,
        info: UpdateInfo,
        tokenStore: SecureTokenStore
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val token = tokenStore.getGitHubToken()
            // Private repo assets require API asset endpoint with Accept: application/octet-stream
            val downloadUrl = if (!token.isNullOrBlank() && !info.apkAssetApiUrl.isNullOrBlank()) {
                info.apkAssetApiUrl
            } else {
                info.apkDownloadUrl ?: error("This GitHub release does not contain an APK asset.")
            }
            require(downloadUrl.startsWith("https://")) { "Refusing non-HTTPS APK download." }

            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            // Clean previous cached APKs
            updatesDir.listFiles()?.forEach { it.delete() }
            val safeTag = info.versionName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val destFile = File(updatesDir, "vanguard-$safeTag.apk")

            val conn = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = 30_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "VanguardLauncher/${BuildConfig.VERSION_NAME}")
                if (!token.isNullOrBlank() && downloadUrl == info.apkAssetApiUrl) {
                    setRequestProperty("Authorization", "Bearer $token")
                    setRequestProperty("Accept", "application/octet-stream")
                }
            }

            val digest = MessageDigest.getInstance("SHA-256")
            try {
                if (conn.responseCode !in 200..299) error("Download failed (HTTP ${conn.responseCode})")
                if (!conn.url.protocol.equals("https", ignoreCase = true)) {
                    error("Blocked non-HTTPS download redirect")
                }
                var total = 0L
                conn.inputStream.use { input ->
                    destFile.outputStream().use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            total += read
                            if (total > MAX_APK_BYTES) {
                                destFile.delete()
                                error("APK exceeds safety size limit.")
                            }
                            digest.update(buffer, 0, read)
                            output.write(buffer, 0, read)
                        }
                    }
                }
            } finally {
                conn.disconnect()
            }

            val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
            if (!info.expectedSha256.isNullOrBlank() && !actualSha.equals(info.expectedSha256, ignoreCase = true)) {
                destFile.delete()
                error("Downloaded APK SHA-256 verification failed!")
            }

            launchApkInstaller(context, destFile)
            destFile
        }
    }

    private fun launchApkInstaller(context: Context, apkFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.updateprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    }

    fun normalizeVersion(raw: String): String {
        return raw.trim().removePrefix("v").removePrefix("V").substringBefore('-')
    }

    /**
     * Pure semantic version comparator (major.minor.patch).
     */
    fun isRemoteVersionNewer(currentRaw: String, remoteRaw: String): Boolean {
        val currentParts = normalizeVersion(currentRaw).split('.').map { it.toIntOrNull() ?: 0 }
        val remoteParts = normalizeVersion(remoteRaw).split('.').map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(currentParts.size, remoteParts.size, 3)
        for (i in 0 until maxLen) {
            val c = currentParts.getOrElse(i) { 0 }
            val r = remoteParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
    }

    fun extractSha256FromBody(body: String): String? {
        val regex = Regex("(?i)sha-?256\\s*[:=]\\s*([a-f0-9]{64})")
        return regex.find(body)?.groupValues?.getOrNull(1)?.lowercase()
    }
}

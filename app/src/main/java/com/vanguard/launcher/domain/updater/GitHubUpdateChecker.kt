package com.vanguard.launcher.domain.updater

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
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
    val apkSizeBytes: Long,
    val expectedSha256: String?,
    val isNewer: Boolean
)

sealed interface UpdateCheckResult {
    data class Available(val info: UpdateInfo) : UpdateCheckResult
    data class UpToDate(val currentVersion: String, val latestVersion: String, val info: UpdateInfo) : UpdateCheckResult
    data class Error(val message: String, val needsAuthHint: Boolean = false) : UpdateCheckResult
}

sealed interface UpdateInstallResult {
    data class LaunchedInstaller(val apkFile: File) : UpdateInstallResult
    data class NeedsInstallPermission(val apkFile: File) : UpdateInstallResult
    data class Failed(val message: String) : UpdateInstallResult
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
    val digest: String? = null,
    val size: Long = 0L
)

/**
 * Checks GitHub Releases for `tehred5pade/vanguard-launcher`, compares semantic versions,
 * downloads release APKs over HTTPS (safely stripping `Authorization` across GitHub's
 * 302 redirect to `objects.githubusercontent.com` for private repositories!), verifies SHA-256,
 * checks Android's `canRequestPackageInstalls()`, and launches the system installer on Main.
 */
object GitHubUpdateChecker {

    private const val TIMEOUT_MS = 15_000
    private const val MAX_APK_BYTES = 150L * 1024L * 1024L // 150 MB safety cap
    private const val MAX_REDIRECTS = 5

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    suspend fun checkForUpdate(
        context: Context,
        tokenStore: SecureTokenStore,
        currentVersion: String = BuildConfig.VERSION_NAME
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val token = tokenStore.getGitHubToken()
        val latestUrl = "https://api.github.com/repos/${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}/releases/latest"

        val primary = fetchReleaseJson(latestUrl, token, currentVersion)
        if (primary.httpCode == 200 && primary.body != null) {
            return@withContext parseSingleRelease(primary.body, currentVersion)
        }

        // Fallback: if /releases/latest returned 404 (e.g., prereleases only), try /releases?per_page=1
        if (primary.httpCode == 404 && !token.isNullOrBlank()) {
            val listUrl = "https://api.github.com/repos/${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}/releases?per_page=1"
            val listResp = fetchReleaseJson(listUrl, token, currentVersion)
            if (listResp.httpCode == 200 && listResp.body != null) {
                val list = runCatching { json.decodeFromString<List<GitHubReleaseDto>>(listResp.body) }.getOrNull()
                val first = list?.firstOrNull()
                if (first != null) {
                    return@withContext buildCheckResult(first, currentVersion)
                }
            }
        }

        when (primary.httpCode) {
            404 -> UpdateCheckResult.Error(
                message = if (token.isNullOrBlank()) {
                    "Repository is private or has no public release. Add a GitHub token above to check private releases."
                } else {
                    "No GitHub release found (or your token lacks Contents: Read access to ${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO})."
                },
                needsAuthHint = true
            )
            401, 403 -> UpdateCheckResult.Error(
                message = "GitHub authentication failed or rate-limited (HTTP ${primary.httpCode}). Verify your token has Contents: Read permission.",
                needsAuthHint = true
            )
            -1 -> UpdateCheckResult.Error("Network error: ${primary.error ?: "Unable to reach api.github.com"}")
            else -> UpdateCheckResult.Error("GitHub returned HTTP ${primary.httpCode}.")
        }
    }

    private data class ApiResponse(val httpCode: Int, val body: String?, val error: String? = null)

    private fun fetchReleaseJson(urlStr: String, token: String?, currentVersion: String): ApiResponse {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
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
        return try {
            val code = conn.responseCode
            val body = if (code in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else null
            ApiResponse(code, body)
        } catch (e: Exception) {
            ApiResponse(-1, null, e.message)
        } finally {
            conn.disconnect()
        }
    }

    private fun parseSingleRelease(body: String, currentVersion: String): UpdateCheckResult {
        val dto = runCatching { json.decodeFromString<GitHubReleaseDto>(body) }
            .getOrElse { return UpdateCheckResult.Error("Failed to parse GitHub release metadata.") }
        return buildCheckResult(dto, currentVersion)
    }

    private fun buildCheckResult(dto: GitHubReleaseDto, currentVersion: String): UpdateCheckResult {
        val remoteVer = normalizeVersion(dto.tagName)
        val newer = isRemoteVersionNewer(currentVersion, remoteVer)
        val apkAssets = dto.assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
        val apkAsset = apkAssets.firstOrNull { !it.name.contains("fdroid", ignoreCase = true) }
            ?: apkAssets.firstOrNull()
        val expectedSha = extractSha256FromAssetDigest(apkAsset?.digest)
            ?: extractSha256FromBody(dto.body)

        val info = UpdateInfo(
            tagName = dto.tagName,
            versionName = remoteVer,
            releaseName = dto.name.ifBlank { dto.tagName },
            releaseNotes = dto.body.ifBlank { "No release notes provided." },
            htmlUrl = dto.htmlUrl,
            apkDownloadUrl = apkAsset?.browserDownloadUrl?.takeIf { it.startsWith("https://") },
            apkAssetApiUrl = apkAsset?.url?.takeIf { it.startsWith("https://") },
            apkSizeBytes = apkAsset?.size ?: 0L,
            expectedSha256 = expectedSha,
            isNewer = newer
        )
        return if (newer) {
            UpdateCheckResult.Available(info)
        } else {
            UpdateCheckResult.UpToDate(normalizeVersion(currentVersion), remoteVer, info)
        }
    }

    suspend fun downloadAndInstallApk(
        context: Context,
        info: UpdateInfo,
        tokenStore: SecureTokenStore,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): UpdateInstallResult {
        val downloadResult = withContext(Dispatchers.IO) {
            runCatching {
                val token = tokenStore.getGitHubToken()
                val useApiEndpoint = !token.isNullOrBlank() && !info.apkAssetApiUrl.isNullOrBlank()
                val initialUrl = if (useApiEndpoint) {
                    info.apkAssetApiUrl!!
                } else {
                    info.apkDownloadUrl ?: error("This GitHub release does not contain an APK asset.")
                }
                require(initialUrl.startsWith("https://", ignoreCase = true)) {
                    "Refusing non-HTTPS APK download."
                }

                val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
                updatesDir.listFiles()?.forEach { it.delete() }
                val safeTag = info.versionName.replace(Regex("[^A-Za-z0-9._-]"), "_")
                val destFile = File(updatesDir, "vanguard-$safeTag.apk")

                // Manually follow HTTPS redirects so `Authorization` is sent ONLY to api.github.com
                // and NEVER forwarded to pre-signed objects.githubusercontent.com URLs (which reject it!).
                val finalConn = openFollowingHttpsRedirects(
                    initialUrl = initialUrl,
                    token = if (useApiEndpoint) token else null
                )

                val digest = MessageDigest.getInstance("SHA-256")
                try {
                    val expectedTotal = finalConn.contentLengthLong.takeIf { it > 0L } ?: info.apkSizeBytes
                    var downloaded = 0L
                    finalConn.inputStream.use { input ->
                        destFile.outputStream().use { output ->
                            val buffer = ByteArray(16 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read < 0) break
                                downloaded += read
                                if (downloaded > MAX_APK_BYTES) {
                                    destFile.delete()
                                    error("APK exceeds safety size limit.")
                                }
                                digest.update(buffer, 0, read)
                                output.write(buffer, 0, read)
                                onProgress(downloaded, expectedTotal)
                            }
                        }
                    }
                } finally {
                    finalConn.disconnect()
                }

                val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
                if (!info.expectedSha256.isNullOrBlank() && !actualSha.equals(info.expectedSha256, ignoreCase = true)) {
                    destFile.delete()
                    error("SHA-256 checksum mismatch! Expected ${info.expectedSha256.take(12)}…, got ${actualSha.take(12)}…")
                }

                destFile
            }
        }

        val apkFile = downloadResult.getOrElse { err ->
            return UpdateInstallResult.Failed(err.message ?: "Download failed.")
        }

        return installDownloadedApk(context, apkFile)
    }

    suspend fun installDownloadedApk(context: Context, apkFile: File): UpdateInstallResult =
        withContext(Dispatchers.Main) {
            if (!apkFile.exists()) {
                return@withContext UpdateInstallResult.Failed("Downloaded APK file is no longer cached.")
            }
            if (!context.packageManager.canRequestPackageInstalls()) {
                openUnknownSourcesSettings(context)
                return@withContext UpdateInstallResult.NeedsInstallPermission(apkFile)
            }
            runCatching {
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
                UpdateInstallResult.LaunchedInstaller(apkFile)
            }.getOrElse { err ->
                UpdateInstallResult.Failed("Could not open Android installer: ${err.message}")
            }
        }

    fun openUnknownSourcesSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    private fun openFollowingHttpsRedirects(initialUrl: String, token: String?): HttpURLConnection {
        var currentUrl = initialUrl
        var sendAuth = !token.isNullOrBlank()

        for (hop in 0..MAX_REDIRECTS) {
            val url = URL(currentUrl)
            require(url.protocol.equals("https", ignoreCase = true)) {
                "Blocked non-HTTPS download URL."
            }
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = 30_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "VanguardLauncher/${BuildConfig.VERSION_NAME}")
                if (sendAuth && url.host.equals("api.github.com", ignoreCase = true)) {
                    setRequestProperty("Authorization", "Bearer $token")
                    setRequestProperty("Accept", "application/octet-stream")
                    setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                }
            }

            val code = conn.responseCode
            if (code in 200..299) {
                return conn
            }
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    error("Redirect missing Location header (HTTP $code).")
                }
                val resolved = URL(url, location)
                require(resolved.protocol.equals("https", ignoreCase = true)) {
                    "Blocked non-HTTPS redirect target."
                }
                // Strip GitHub Authorization header on cross-host redirects (e.g. to objects.githubusercontent.com)
                if (!resolved.host.equals(url.host, ignoreCase = true)) {
                    sendAuth = false
                }
                currentUrl = resolved.toString()
                continue
            }
            conn.disconnect()
            error("Download failed (HTTP $code).")
        }
        error("Too many HTTP redirects while downloading APK.")
    }

    fun normalizeVersion(raw: String): String {
        return raw.trim().removePrefix("v").removePrefix("V").substringBefore('-')
    }

    /**
     * Pure semantic version comparator supporting arbitrary dot-separated segments (e.g. 0.1.5.1).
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

    fun extractSha256FromAssetDigest(digest: String?): String? {
        if (digest.isNullOrBlank()) return null
        val cleaned = digest.trim().removePrefix("sha256:").removePrefix("SHA256:")
        return if (Regex("^[a-fA-F0-9]{64}$").matches(cleaned)) cleaned.lowercase() else null
    }

    fun extractSha256FromBody(body: String): String? {
        // Matches plain (`SHA-256: <hex>`) and Markdown (`**SHA-256:** `<hex>``) formats
        val regex = Regex("(?i)sha-?256[\\s*`'\"=:]+([a-f0-9]{64})")
        return regex.find(body)?.groupValues?.getOrNull(1)?.lowercase()
    }
}

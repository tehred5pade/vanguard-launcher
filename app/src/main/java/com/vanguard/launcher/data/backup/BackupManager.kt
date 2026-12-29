package com.vanguard.launcher.data.backup

import android.content.Context
import android.net.Uri
import com.vanguard.launcher.BuildConfig
import com.vanguard.launcher.data.model.BackupData
import com.vanguard.launcher.data.model.BackupEnvelope
import com.vanguard.launcher.data.model.HomeItemType
import com.vanguard.launcher.data.model.LauncherSettings
import com.vanguard.launcher.data.model.WorkspaceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.MessageDigest

sealed interface RestoreResult {
    data class Success(val data: BackupData, val exportedAtEpochMs: Long) : RestoreResult
    data class Failure(val reason: String) : RestoreResult
}

/**
 * Exports and restores Vanguard Launcher configuration & workspace with:
 * - Format version verification
 * - SHA-256 integrity checksum verification (detects corruption or tampering)
 * - Strict size ceiling (5 MB) against memory exhaustion DoS
 * - Full numeric clamping and URL sanitization on restore
 * - Zero secrets exported (GitHub PAT is intentionally excluded)
 */
object BackupManager {

    private const val MAX_BACKUP_BYTES = 5 * 1024 * 1024 // 5 MB safety limit

    private val canonicalJson = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
        coerceInputValues = true
        prettyPrint = true
    }

    private val compactJson = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
        coerceInputValues = true
        prettyPrint = false
    }

    fun encodeBackup(
        settings: LauncherSettings,
        workspace: WorkspaceState,
        appVersionName: String = BuildConfig.VERSION_NAME,
        nowEpochMs: Long = System.currentTimeMillis()
    ): String {
        val cleanData = BackupData(
            settings = settings.sanitized(),
            workspace = workspace
        )
        val payloadCompact = compactJson.encodeToString(cleanData)
        val checksum = sha256Hex(payloadCompact)
        val envelope = BackupEnvelope(
            formatVersion = BackupEnvelope.CURRENT_FORMAT_VERSION,
            appVersionName = appVersionName,
            exportedAtEpochMs = nowEpochMs,
            payloadSha256 = checksum,
            payload = cleanData
        )
        return canonicalJson.encodeToString(envelope)
    }

    fun decodeAndValidateBackup(rawJson: String): RestoreResult {
        if (rawJson.toByteArray(Charsets.UTF_8).size > MAX_BACKUP_BYTES) {
            return RestoreResult.Failure("Backup file exceeds maximum allowed size (5 MB).")
        }
        val envelope = runCatching {
            canonicalJson.decodeFromString<BackupEnvelope>(rawJson)
        }.getOrElse {
            return RestoreResult.Failure("Invalid backup JSON format: ${it.message ?: "parse error"}")
        }

        if (envelope.formatVersion > BackupEnvelope.CURRENT_FORMAT_VERSION || envelope.formatVersion < 1) {
            return RestoreResult.Failure("Unsupported backup version: ${envelope.formatVersion}")
        }

        val recomputed = sha256Hex(compactJson.encodeToString(envelope.payload))
        if (!recomputed.equals(envelope.payloadSha256, ignoreCase = true)) {
            return RestoreResult.Failure("Backup integrity check failed (SHA-256 mismatch). File may be corrupted or modified.")
        }

        val sanitizedSettings = envelope.payload.settings.sanitized()
        // Drop live widget IDs on restore since Android AppWidgetIds are host/install specific;
        // retain apps, folders, custom tabs, hidden apps, and icon pack mappings cleanly.
        val sanitizedWorkspace = envelope.payload.workspace.copy(
            pageCount = envelope.payload.workspace.pageCount.coerceIn(1, 9),
            homeItems = envelope.payload.workspace.homeItems
                .filterNot { it.type == HomeItemType.WIDGET }
                .map { item ->
                    item.copy(
                        page = item.page.coerceIn(0, (envelope.payload.workspace.pageCount - 1).coerceAtLeast(0)),
                        col = item.col.coerceIn(0, sanitizedSettings.homeColumns - 1),
                        row = item.row.coerceIn(0, sanitizedSettings.homeRows - 1),
                        spanX = item.spanX.coerceIn(1, sanitizedSettings.homeColumns),
                        spanY = item.spanY.coerceIn(1, sanitizedSettings.homeRows)
                    )
                },
            initialized = true
        )

        return RestoreResult.Success(
            data = BackupData(settings = sanitizedSettings, workspace = sanitizedWorkspace),
            exportedAtEpochMs = envelope.exportedAtEpochMs
        )
    }

    suspend fun exportToUri(
        context: Context,
        uri: Uri,
        settings: LauncherSettings,
        workspace: WorkspaceState
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val encoded = encodeBackup(settings, workspace)
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(encoded.toByteArray(Charsets.UTF_8))
                stream.flush()
            } ?: error("Unable to open destination file for writing.")
        }
    }

    suspend fun importFromUri(context: Context, uri: Uri): RestoreResult = withContext(Dispatchers.IO) {
        val raw = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val bytes = stream.readNBytes(MAX_BACKUP_BYTES + 1)
                if (bytes.size > MAX_BACKUP_BYTES) {
                    return@withContext RestoreResult.Failure("Backup file exceeds maximum allowed size (5 MB).")
                }
                String(bytes, Charsets.UTF_8)
            } ?: return@withContext RestoreResult.Failure("Unable to open backup file.")
        }.getOrElse {
            return@withContext RestoreResult.Failure("Failed to read backup file: ${it.message}")
        }
        decodeAndValidateBackup(raw)
    }

    internal fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}

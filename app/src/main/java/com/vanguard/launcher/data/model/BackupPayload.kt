package com.vanguard.launcher.data.model

import kotlinx.serialization.Serializable

/**
 * Versioned, integrity-checked backup envelope.
 * Never contains sensitive secrets such as GitHub Personal Access Tokens.
 */
@Serializable
data class BackupEnvelope(
    val formatVersion: Int = CURRENT_FORMAT_VERSION,
    val appVersionName: String,
    val exportedAtEpochMs: Long,
    val payloadSha256: String,
    val payload: BackupData
) {
    companion object {
        const val CURRENT_FORMAT_VERSION = 1
    }
}

@Serializable
data class BackupData(
    val settings: LauncherSettings,
    val workspace: WorkspaceState
)

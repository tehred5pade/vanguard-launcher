package com.vanguard.launcher

import com.vanguard.launcher.domain.updater.GitHubUpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SemverComparisonTest {

    @Test
    fun newerVersionsDetectedProperly() {
        assertTrue(GitHubUpdateChecker.isRemoteVersionNewer("0.1", "v0.1.1"))
        assertTrue(GitHubUpdateChecker.isRemoteVersionNewer("0.1", "v0.2"))
        assertTrue(GitHubUpdateChecker.isRemoteVersionNewer("0.1.4", "v0.1.4.1"))
        assertTrue(GitHubUpdateChecker.isRemoteVersionNewer("1.0.0", "v1.0.1"))
        assertTrue(GitHubUpdateChecker.isRemoteVersionNewer("1.0.0", "1.1.0"))
        assertTrue(GitHubUpdateChecker.isRemoteVersionNewer("1.9.9", "2.0.0"))
        assertTrue(GitHubUpdateChecker.isRemoteVersionNewer("1.0.0-debug", "v1.0.2"))
    }

    @Test
    fun sameOrOlderVersionsNotNewer() {
        assertFalse(GitHubUpdateChecker.isRemoteVersionNewer("0.1", "v0.1"))
        assertFalse(GitHubUpdateChecker.isRemoteVersionNewer("0.1", "0.1.0"))
        assertFalse(GitHubUpdateChecker.isRemoteVersionNewer("1.2.0", "v1.2.0"))
        assertFalse(GitHubUpdateChecker.isRemoteVersionNewer("2.0.0", "1.9.9"))
        assertFalse(GitHubUpdateChecker.isRemoteVersionNewer("1.0.5", "v1.0.4"))
    }

    @Test
    fun extractsSha256FromReleaseNotes() {
        val hash = "a".repeat(64)
        val notes = "Release v1.1.0\nSHA-256: $hash\nChangelog: bug fixes"
        assertEquals(hash, GitHubUpdateChecker.extractSha256FromBody(notes))
        assertNull(GitHubUpdateChecker.extractSha256FromBody("No checksum here"))
    }
}

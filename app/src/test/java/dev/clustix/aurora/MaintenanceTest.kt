package dev.clustix.aurora

import dev.clustix.aurora.data.*
import dev.clustix.aurora.ui.ruCount
import org.junit.Assert.*
import org.junit.Test

class MaintenanceTest {
    @Test fun everyLauncherIconHasUniqueAliasAndSurvivesBackup() {
        val icons = LauncherIcons.choices
        assertEquals(12, icons.size)
        assertEquals(icons.size, icons.map { it.alias }.distinct().size)
        assertEquals(icons.size, icons.map { it.id }.distinct().size)
        icons.forEach { icon -> assertEquals(icon.id, BackupCodec.decode(BackupCodec.settings(Preferences(launcherIcon = icon.id))).settings?.launcherIcon) }
        assertTrue(runCatching { BackupCodec.decode(BackupCodec.settings(Preferences(launcherIcon = "invalid"))) }.isFailure)
    }
    @Test fun exitPreferenceMigratesAndSurvivesBackup() {
        assertTrue(kotlinx.serialization.json.Json.decodeFromString<Preferences>("{}").autoDisconnectOnExit)
        val backup = BackupCodec.decode(BackupCodec.settings(Preferences(autoDisconnectOnExit = false)))
        assertEquals(false, backup.settings?.autoDisconnectOnExit)
    }
    @Test fun settingsBackupExcludesLocalReferences() {
        val p = Preferences(selected = "secret-id", wallpaper = "content://private", refreshHours = 24, githubRepository = "owner/project")
        val backup = BackupCodec.decode(BackupCodec.settings(p))
        assertNull(backup.settings?.selected); assertNull(backup.settings?.wallpaper)
        assertEquals(24, backup.settings?.refreshHours)
        assertEquals("owner/project", backup.settings?.githubRepository)
    }
    @Test fun progressRestoreIsIdempotentAndPreservesCheckpoint() {
        val current = UsageStatistics(sessions = 2, downloaded = 100, checkpoint = UsageCheckpoint("active", 50))
        val other = UsageStatistics(sessions = 10, downloaded = 200, missionXp = 25, claimedMissions = setOf("2026-12-05:time"))
        val backup = BackupCodec.decode(BackupCodec.progress(other, "cozy"))
        val merged = BackupCodec.merge(current, requireNotNull(backup.progress))
        assertEquals(10L, merged.sessions); assertEquals(200L, merged.downloaded); assertEquals(current.checkpoint, merged.checkpoint)
        assertEquals(merged, BackupCodec.merge(merged, backup.progress!!))
    }
    @Test fun rejectsInvalidBackup() {
        assertTrue(runCatching { BackupCodec.decode("""{"version":99,"kind":"settings","settings":{}}""") }.isFailure)
        assertTrue(runCatching { BackupCodec.decode(BackupCodec.progress(UsageStatistics(downloaded = -1), "default")) }.isFailure)
    }
    @Test fun githubAddressAndReleaseComparison() {
        assertEquals("owner/repo", normalizeGithubRepo("https://github.com/owner/repo.git"))
        assertNull(normalizeGithubRepo("https://other.example/owner/repo")); assertNull(normalizeGithubRepo("owner/repo?token=1"))
        assertEquals(1, compareReleaseVersions("v0.9.10", "0.9.9")); assertEquals(0, compareReleaseVersions("v1.2.3", "1.2.3")); assertNull(compareReleaseVersions("nightly", "1.2.3"))
        assertEquals(0, compareReleaseVersions("v1.0", "1.0.0")); assertEquals(1, compareReleaseVersions("1.0.1", "1.0")); assertEquals(-1, compareReleaseVersions("0.9.12", "1.0"))
        assertEquals("https://github.com/clustix/AuroraVPN", GithubUpdates.repositoryUrl)
    }
    @Test fun declensionUsesLastTwoDigits() {
        val expected = mapOf(0 to "серверов", 1 to "сервер", 2 to "сервера", 5 to "серверов", 11 to "серверов", 12 to "серверов", 21 to "сервер", 22 to "сервера", 111 to "серверов")
        expected.forEach { (n, word) -> assertEquals("$n $word", ruCount(n, "сервер", "сервера", "серверов")) }
    }
}

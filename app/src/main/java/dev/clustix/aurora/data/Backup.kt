package dev.clustix.aurora.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate
import dev.clustix.aurora.LauncherIcons

@Serializable
data class AuroraBackup(val version: Int = 1, val kind: String, val settings: Preferences? = null, val progress: UsageStatistics? = null, val costume: String? = null)

object BackupCodec {
    private val json = Json { ignoreUnknownKeys = false; prettyPrint = true; encodeDefaults = true }
    fun settings(prefs: Preferences) = json.encodeToString(AuroraBackup.serializer(), AuroraBackup(kind = "settings", settings = prefs.copy(selected = null, wallpaper = null)))
    fun progress(stats: UsageStatistics, costume: String) = json.encodeToString(AuroraBackup.serializer(), AuroraBackup(kind = "progress", progress = stats.copy(checkpoint = UsageCheckpoint()), costume = costume))
    fun decode(raw: String): AuroraBackup {
        require(raw.length <= 2_000_000)
        val backup = json.decodeFromString(AuroraBackup.serializer(), raw)
        require(backup.version == 1)
        when (backup.kind) {
            "settings" -> { val p = requireNotNull(backup.settings); require(backup.progress == null); require(p.uiStyle in setOf("material", "modern") && p.themeMode in setOf("system", "light", "dark", "oled") && p.splitMode in setOf("all", "only", "except") && p.refreshHours in refreshIntervals); require(p.githubRepository.isEmpty() || normalizeGithubRepo(p.githubRepository) != null); require(LauncherIcons.choices.any { it.id == p.launcherIcon }); require(p.splitApps.size <= 1000 && p.autoApps.size <= 1000) }
            "progress" -> { val p = requireNotNull(backup.progress); require(backup.settings == null); require(listOf(p.downloaded,p.uploaded,p.connectedMs,p.sessions,p.longestSessionMs,p.mascotGreetings,p.missionXp).all { it >= 0 }); require(p.days.size <= 30 && p.claimedMissions.size <= 100_000); p.days.forEach { LocalDate.parse(it.date); require(listOf(it.downloaded,it.uploaded,it.connectedMs,it.connections,it.greetings).all { v -> v >= 0 }) }; require(p.streak.length >= 0 && p.streak.best >= p.streak.length); if(p.streak.lastDate.isNotEmpty()) LocalDate.parse(p.streak.lastDate) }
            else -> error("Неизвестный тип копии")
        }
        backup.settings?.let { p -> require(p.autoSites.size <= 100 && p.autoSites.all { normalizeSite(it) == it }) }
        return backup
    }
    fun merge(current: UsageStatistics, other: UsageStatistics): UsageStatistics {
        val days = (current.days + other.days).groupBy { it.date }.map { (date, entries) -> DailyUsage(date, entries.maxOf { it.downloaded }, entries.maxOf { it.uploaded }, entries.maxOf { it.connectedMs }, entries.maxOf { it.connections }, entries.maxOf { it.greetings }) }.sortedBy { it.date }.takeLast(30)
        val a = current.effectiveStreak(); val b = other.effectiveStreak()
        val latest = if (a.lastDate > b.lastDate || a.lastDate == b.lastDate && a.length >= b.length) a else b
        return current.copy(downloaded = maxOf(current.downloaded,other.downloaded), uploaded = maxOf(current.uploaded,other.uploaded), connectedMs = maxOf(current.connectedMs,other.connectedMs), sessions = maxOf(current.sessions,other.sessions), longestSessionMs = maxOf(current.longestSessionMs,other.longestSessionMs), days = days, seenAchievements = current.seenAchievements + other.seenAchievements, mascotGreetings = maxOf(current.mascotGreetings,other.mascotGreetings), streak = latest.copy(best = maxOf(a.best,b.best)), claimedMissions = current.claimedMissions + other.claimedMissions, missionXp = maxOf(current.missionXp,other.missionXp))
    }
}

val refreshIntervals = listOf(0, 1, 3, 6, 12, 24, 48)

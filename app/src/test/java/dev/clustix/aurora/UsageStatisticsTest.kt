package dev.clustix.aurora

import dev.clustix.aurora.data.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class UsageStatisticsTest {
    @Test fun checkpointsAreIdempotentAndNewSessionsAccumulate() {
        val day = "2026-12-04"
        val first = UsageCheckpoint("session1", 1000, 100, 50)
        val a = UsageStatistics().record(first, day)
        assertEquals(a, a.record(first, day))
        val b = a.record(UsageCheckpoint("session1", 2500, 200, 60), day)
        val c = b.record(UsageCheckpoint("session2", 1500, 10, 20), day)
        assertEquals(2, c.sessions)
        assertEquals(4000, c.connectedMs)
        assertEquals(210, c.downloaded)
        assertEquals(80, c.uploaded)
        assertEquals(2500, c.longestSessionMs)
        assertEquals(290, c.totalBytes)
        assertEquals(c.downloaded, c.days.single().downloaded)
    }
    @Test fun staleOrDecreasedCountersNeverDoubleCount() {
        val s = UsageStatistics().record(UsageCheckpoint("s", 5000, 1000, 500), "2026-12-04")
        assertEquals(s, s.record(UsageCheckpoint("s", 4000, 10, 0), "2026-12-04"))
    }
    @Test fun dayHistoryAndLifetimeAreIndependent() {
        var s = UsageStatistics()
        repeat(35) { i -> s = s.record(UsageCheckpoint("s", (i+1)*1000L, (i+1)*100L, 0), java.time.LocalDate.of(2026,10,1).plusDays(i.toLong()).toString()) }
        assertEquals(30, s.days.size)
        assertEquals(3500, s.downloaded)
        assertEquals(35000, s.connectedMs)
        assertEquals(1, s.sessions)
    }
    @Test fun statisticsAndViewedBadgesSerializeTogether() {
        val s = UsageStatistics().record(UsageCheckpoint("s", 3600000, 1000000000, 0), "2026-12-04").copy(seenAchievements = setOf("first", "hour"))
        assertEquals(s, Json.decodeFromString<UsageStatistics>(Json.encodeToString(s)))
        assertTrue(achievements.first { it.id == "gb1" }.unlocked(s))
        assertTrue(achievements.first { it.id == "hour" }.unlocked(s))
        assertFalse(achievements.first { it.id == "gb10" }.unlocked(s))
        assertEquals(.1f, achievements.first { it.id == "gb10" }.progress(s), .001f)
    }
    @Test fun newInstallStartsAtZero() {
        val s = Json.decodeFromString<UsageStatistics>("{}")
        assertEquals(0, s.totalBytes)
        assertTrue(achievements.none { it.unlocked(s) })
    }
    @Test fun upgradedStatisticsKeepPreviouslyEarnedAchievements() {
        val old = Json.decodeFromString<UsageStatistics>("""{"downloaded":1000000000,"uploaded":10,"connectedMs":3600000,"sessions":1,"seenAchievements":["first","hour"]}""")
        assertEquals(0L, old.mascotGreetings)
        assertEquals(setOf("first", "hour"), old.seenAchievements)
        assertTrue(achievements.first { it.id == "first" }.unlocked(old))
        assertTrue(achievements.first { it.id == "gb1" }.unlocked(old))
    }
    @Test fun greetingProgressPersistsAndSurvivesNewCheckpoints() {
        var s = UsageStatistics()
        repeat(10) { s = s.greetMascot() }
        s = s.record(UsageCheckpoint("session", 1000L, 200L, 100L), "2026-12-04")
        assertEquals(10L, s.mascotGreetings)
        assertTrue(achievements.first { it.id == "greet10" }.unlocked(s))
        assertFalse(achievements.first { it.id == "greet50" }.unlocked(s))
        assertEquals(s, Json.decodeFromString<UsageStatistics>(Json.encodeToString(s)))
    }
    @Test fun achievementCatalogueHasUniqueStableIdsAndAllCategories() {
        assertEquals(36, achievements.size)
        assertEquals(achievements.size, achievements.map { it.id }.distinct().size)
        assertEquals(AchievementCategory.entries.toSet(), achievements.map { it.category }.toSet())
        assertTrue(achievements.all { it.target > 0L })
    }
    @Test fun downloadAndUploadAchievementsMeasureSeparateDirections() {
        val s = UsageStatistics(downloaded = 60_000_000_000L, uploaded = 500_000_000L)
        assertTrue(achievements.first { it.id == "down50" }.unlocked(s))
        assertFalse(achievements.first { it.id == "up1" }.unlocked(s))
    }
}

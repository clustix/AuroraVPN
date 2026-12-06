package dev.clustix.aurora

import dev.clustix.aurora.data.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class FriendshipTest {
    @Test fun streakCountsDaysNotSessionsAndSurvivesGaps() {
        var s = UsageStatistics()
        s = s.record(UsageCheckpoint("a", 1000), "2026-12-01")
        s = s.record(UsageCheckpoint("b", 1000), "2026-12-01")
        s = s.record(UsageCheckpoint("b", 2000), "2026-12-02")
        s = s.record(UsageCheckpoint("c", 1000), "2026-12-03")
        assertEquals(3, s.streak.best)
        assertEquals(3, s.streak.current("2026-12-04"))
        assertEquals(0, s.streak.current("2026-12-05"))
        s = s.record(UsageCheckpoint("d", 1000), "2026-12-05")
        assertEquals(1, s.streak.length)
        assertEquals(3, s.streak.best)
        assertEquals(70L, s.friendshipXp)
    }
    @Test fun rewardCannotBeClaimedTwiceOrBeforeCompletion() {
        val date = "2026-12-05"
        var s = UsageStatistics()
        assertEquals(s, s.claimMission(date, "hello"))
        repeat(3) { s = s.greetMascot(date) }
        s = s.claimMission(date, "hello")
        assertEquals(15L, s.missionXp)
        assertEquals(24L, s.friendshipXp)
        assertEquals(s, s.claimMission(date, "hello"))
        assertEquals(s, s.claimMission("2026-12-06", "hello"))
        assertEquals(s, Json.decodeFromString<UsageStatistics>(Json.encodeToString(s)))
    }
    @Test fun oldUsageMigratesStreakAndCostumes() {
        val s = Json.decodeFromString<UsageStatistics>("""{"connectedMs":3600000,"days":[{"date":"2026-12-01","connectedMs":100},{"date":"2026-12-02","connectedMs":100}]}""")
        assertEquals(2, s.effectiveStreak().best)
        assertTrue(auroraCostumes.first { it.id == "starlight" }.unlocked(s))
        assertFalse(auroraCostumes.first { it.id == "cozy" }.unlocked(s))
        assertTrue(achievements.any { it.secret })
    }
    @Test fun holidayCostumeIsFreeOnlyDuringDecemberAndJanuaryEveryYear() {
        val holiday = auroraCostumes.first { it.id == "holiday" }
        val stats = UsageStatistics()
        for (year in listOf(2026, 2027, 2030, 2040)) {
            assertFalse(holiday.unlocked(stats, java.time.LocalDate.of(year, 11, 30)))
            assertTrue(holiday.unlocked(stats, java.time.LocalDate.of(year, 12, 1)))
            assertTrue(holiday.unlocked(stats, java.time.LocalDate.of(year, 12, 31)))
            assertTrue(holiday.unlocked(stats, java.time.LocalDate.of(year + 1, 1, 31)))
            assertFalse(holiday.availableOn(java.time.LocalDate.of(year + 1, 2, 1)))
            assertEquals("default", effectiveCostume("holiday", java.time.LocalDate.of(year + 1, 2, 1)))
            assertEquals("holiday", effectiveCostume("holiday", java.time.LocalDate.of(year, 12, 1)))
        }
    }
    @Test fun newAchievementCostumesRequireCorrectProgress() {
        val empty = UsageStatistics()
        val cyber = auroraCostumes.first { it.id == "cyber" }
        val blossom = auroraCostumes.first { it.id == "blossom" }
        assertFalse(cyber.unlocked(empty)); assertTrue(cyber.unlocked(empty.copy(sessions = 25)))
        assertFalse(blossom.unlocked(empty)); assertTrue(blossom.unlocked(empty.copy(mascotGreetings = 50)))
    }
}

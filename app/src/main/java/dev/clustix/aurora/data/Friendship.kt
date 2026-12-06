package dev.clustix.aurora.data

import java.time.LocalDate
import kotlinx.serialization.Serializable

@Serializable
data class StreakProgress(val lastDate: String = "", val length: Int = 0, val best: Int = 0) {
    fun record(date: String): StreakProgress {
        val day = LocalDate.parse(date)
        val previous = lastDate.takeIf { it.isNotEmpty() }?.let(LocalDate::parse)
        if (previous != null && !day.isAfter(previous)) return this
        val next = if (previous?.plusDays(1) == day) (length + 1).coerceAtLeast(1) else 1
        return StreakProgress(date, next, maxOf(best, next))
    }
    fun current(today: String): Int = if (lastDate.isEmpty()) 0 else if (LocalDate.parse(lastDate) in LocalDate.parse(today).minusDays(1)..LocalDate.parse(today)) length else 0
}

fun UsageStatistics.effectiveStreak(): StreakProgress = if (streak.lastDate.isNotEmpty()) streak else days.filter { it.connectedMs > 0 || it.connections > 0 }.sortedBy { it.date }.fold(StreakProgress()) { acc, day -> acc.record(day.date) }

data class StreakReward(val days: Int, val xp: Long)
val streakRewards = listOf(StreakReward(3, 30), StreakReward(7, 100), StreakReward(14, 200), StreakReward(30, 500), StreakReward(60, 1000))

val UsageStatistics.friendshipXp: Long get() = listOf(sessions.coerceAtMost(Long.MAX_VALUE / 10) * 10, connectedMs / 60_000, mascotGreetings.coerceAtMost(Long.MAX_VALUE / 3) * 3, missionXp, streakRewards.filter { effectiveStreak().best >= it.days }.sumOf { it.xp }).fold(0L, ::safeAdd)
val UsageStatistics.friendshipLevel: Long get() = friendshipXp / 100 + 1

data class DailyMission(val id: String, val title: String, val reward: Long, val target: Long, val value: (DailyUsage) -> Long) {
    fun key(date: String) = "$date:$id"
    fun progress(day: DailyUsage) = (value(day).toDouble() / target).coerceIn(0.0, 1.0).toFloat()
}
val dailyMissions = listOf(
    DailyMission("connect", "Выйти на связь", 15, 1) { if (it.connections > 0 || it.connectedMs > 0) 1 else 0 },
    DailyMission("time", "10 минут с Авророй", 25, 600_000) { it.connectedMs },
    DailyMission("hello", "Поздороваться 3 раза", 15, 3) { it.greetings },
    DailyMission("traffic", "Передать 100 МБ", 20, 100_000_000) { safeAdd(it.downloaded, it.uploaded) }
)
fun UsageStatistics.claimMission(date: String, id: String): UsageStatistics {
    val mission = dailyMissions.firstOrNull { it.id == id } ?: return this
    val key = mission.key(date)
    if (key in claimedMissions || mission.value(daily(date)) < mission.target) return this
    return copy(claimedMissions = claimedMissions + key, missionXp = safeAdd(missionXp, mission.reward))
}

data class AuroraCostume(val id: String, val title: String, val requirement: String?, val unlockText: String, val winterOnly: Boolean = false) {
    fun availableOn(date: LocalDate = LocalDate.now()) = !winterOnly || date.monthValue in setOf(12, 1)
    fun unlocked(stats: UsageStatistics, date: LocalDate = LocalDate.now()) = availableOn(date) && (requirement == null || achievements.any { it.id == requirement && it.unlocked(stats) })
}
val auroraCostumes = listOf(
    AuroraCostume("default", "Классика", null, "Доступен всегда"),
    AuroraCostume("starlight", "Звёздный дозор", "hour", "Достижение «На связи»"),
    AuroraCostume("cozy", "Уютное утро", "greet10", "Достижение «Первые друзья»"),
    AuroraCostume("cyber", "Кибер-курьер", "sessions25", "Достижение «На маршруте»"),
    AuroraCostume("blossom", "Цветение сакуры", "greet50", "Достижение «Лучшие друзья»"),
    AuroraCostume("holiday", "Новогодняя Аврора", null, "Бесплатно · декабрь–январь", winterOnly = true)
)

fun effectiveCostume(id: String, date: LocalDate = LocalDate.now()): String = auroraCostumes.firstOrNull { it.id == id && it.availableOn(date) }?.id ?: "default"

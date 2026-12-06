package dev.clustix.aurora.data

import kotlinx.serialization.Serializable

@Serializable
data class DailyUsage(val date: String, val downloaded: Long = 0, val uploaded: Long = 0, val connectedMs: Long = 0, val connections: Long = 0, val greetings: Long = 0)

@Serializable
data class UsageCheckpoint(val id: String = "", val elapsedMs: Long = 0, val downloaded: Long = 0, val uploaded: Long = 0)

@Serializable
data class UsageStatistics(
    val downloaded: Long = 0,
    val uploaded: Long = 0,
    val connectedMs: Long = 0,
    val sessions: Long = 0,
    val longestSessionMs: Long = 0,
    val days: List<DailyUsage> = emptyList(),
    val checkpoint: UsageCheckpoint = UsageCheckpoint(),
    val seenAchievements: Set<String> = emptySet(),
    val mascotGreetings: Long = 0,
    val streak: StreakProgress = StreakProgress(),
    val claimedMissions: Set<String> = emptySet(),
    val missionXp: Long = 0
) {
    val totalBytes: Long get() = safeAdd(downloaded, uploaded)
    fun daily(date: String) = days.firstOrNull { it.date == date } ?: DailyUsage(date)
    fun greetMascot(date: String = java.time.LocalDate.now().toString()): UsageStatistics {
        val day = daily(date)
        return copy(mascotGreetings = safeAdd(mascotGreetings, 1), days = (days.filterNot { it.date == date } + day.copy(greetings = safeAdd(day.greetings, 1))).sortedBy { it.date }.takeLast(30))
    }

    fun record(sample: UsageCheckpoint, date: String): UsageStatistics {
        require(sample.id.isNotBlank())
        val same = checkpoint.id == sample.id
        val old = if (same) checkpoint else UsageCheckpoint(sample.id)
        val next = UsageCheckpoint(sample.id, maxOf(old.elapsedMs, sample.elapsedMs), maxOf(old.downloaded, sample.downloaded), maxOf(old.uploaded, sample.uploaded))
        val duration = next.elapsedMs - old.elapsedMs
        val down = next.downloaded - old.downloaded
        val up = next.uploaded - old.uploaded
        val today = days.firstOrNull { it.date == date } ?: DailyUsage(date)
        val updatedDay = today.copy(downloaded = safeAdd(today.downloaded, down), uploaded = safeAdd(today.uploaded, up), connectedMs = safeAdd(today.connectedMs, duration), connections = if (same) today.connections else safeAdd(today.connections, 1))
        return copy(downloaded = safeAdd(downloaded, down), uploaded = safeAdd(uploaded, up), connectedMs = safeAdd(connectedMs, duration),
            sessions = if (same) sessions else safeAdd(sessions, 1), longestSessionMs = maxOf(longestSessionMs, next.elapsedMs),
            days = (days.filterNot { it.date == date } + updatedDay).sortedBy { it.date }.takeLast(30), checkpoint = next,
            streak = if (!same || duration > 0) effectiveStreak().record(date) else effectiveStreak())
    }
}

internal fun safeAdd(first: Long, second: Long): Long = if (Long.MAX_VALUE - first < second) Long.MAX_VALUE else first + second

enum class AchievementMetric { Sessions, Bytes, Duration, Longest, Downloaded, Uploaded, Greetings, Streak }

enum class AchievementCategory(val label: String) { Connections("Подключения"), Traffic("Трафик"), Time("Время"), Mascot("Аврора") }

data class Achievement(val id: String, val name: String, val description: String, val metric: AchievementMetric, val target: Long, val badge: String, val secret: Boolean = false) {
    val category: AchievementCategory get() = when (metric) {
        AchievementMetric.Sessions, AchievementMetric.Streak -> AchievementCategory.Connections
        AchievementMetric.Bytes, AchievementMetric.Downloaded, AchievementMetric.Uploaded -> AchievementCategory.Traffic
        AchievementMetric.Duration, AchievementMetric.Longest -> AchievementCategory.Time
        AchievementMetric.Greetings -> AchievementCategory.Mascot
    }
    fun value(stats: UsageStatistics): Long = when (metric) {
        AchievementMetric.Sessions -> stats.sessions
        AchievementMetric.Bytes -> stats.totalBytes
        AchievementMetric.Duration -> stats.connectedMs
        AchievementMetric.Longest -> stats.longestSessionMs
        AchievementMetric.Downloaded -> stats.downloaded
        AchievementMetric.Uploaded -> stats.uploaded
        AchievementMetric.Greetings -> stats.mascotGreetings
        AchievementMetric.Streak -> stats.effectiveStreak().best.toLong()
    }
    fun unlocked(stats: UsageStatistics) = value(stats) >= target
    fun progress(stats: UsageStatistics) = (value(stats).toDouble() / target.toDouble()).coerceIn(0.0, 1.0).toFloat()
}

val achievements = listOf(
    Achievement("first", "Первый шаг", "Подключить VPN впервые", AchievementMetric.Sessions, 1, "01"),
    Achievement("gb1", "Гигабайт пути", "Передать 1 ГБ трафика", AchievementMetric.Bytes, 1_000_000_000L, "1G"),
    Achievement("hour", "На связи", "Использовать VPN 1 час", AchievementMetric.Duration, 3_600_000, "1H"),
    Achievement("sessions10", "Постоянство", "Выполнить 10 подключений", AchievementMetric.Sessions, 10, "10"),
    Achievement("gb10", "Поток", "Передать 10 ГБ трафика", AchievementMetric.Bytes, 10_000_000_000L, "10G"),
    Achievement("marathon", "Марафон", "Один сеанс длиной 2 часа", AchievementMetric.Longest, 7_200_000L, "2H"),
    Achievement("day", "Целые сутки", "Накопить 24 часа работы", AchievementMetric.Duration, 86_400_000L, "24H"),
    Achievement("gb100", "Северное сияние", "Передать 100 ГБ трафика", AchievementMetric.Bytes, 100_000_000_000L, "100G"),
    Achievement("week", "Семь дней", "Накопить 168 часов работы", AchievementMetric.Duration, 604_800_000L, "7D"),
    Achievement("sessions3", "Разведчик", "Выполнить 3 подключения", AchievementMetric.Sessions, 3, "03"),
    Achievement("sessions25", "На маршруте", "Выполнить 25 подключений", AchievementMetric.Sessions, 25, "25"),
    Achievement("sessions50", "Проводник", "Выполнить 50 подключений", AchievementMetric.Sessions, 50, "50"),
    Achievement("sessions100", "Ветеран сети", "Выполнить 100 подключений", AchievementMetric.Sessions, 100, "100"),
    Achievement("mb100", "Искра", "Передать 100 МБ трафика", AchievementMetric.Bytes, 100_000_000L, "100M"),
    Achievement("gb5", "Разгон", "Передать 5 ГБ трафика", AchievementMetric.Bytes, 5_000_000_000L, "5G"),
    Achievement("gb50", "Сверхпоток", "Передать 50 ГБ трафика", AchievementMetric.Bytes, 50_000_000_000L, "50G"),
    Achievement("gb250", "Орбита", "Передать 250 ГБ трафика", AchievementMetric.Bytes, 250_000_000_000L, "250G"),
    Achievement("tb1", "Млечный путь", "Передать 1 ТБ трафика", AchievementMetric.Bytes, 1_000_000_000_000L, "1T"),
    Achievement("down50", "Коллекционер данных", "Скачать 50 ГБ", AchievementMetric.Downloaded, 50_000_000_000L, "↓50"),
    Achievement("up1", "На отправку", "Отправить 1 ГБ", AchievementMetric.Uploaded, 1_000_000_000L, "↑1"),
    Achievement("up10", "Передатчик", "Отправить 10 ГБ", AchievementMetric.Uploaded, 10_000_000_000L, "↑10"),
    Achievement("min10", "Первый маршрут", "Использовать VPN 10 минут", AchievementMetric.Duration, 600_000L, "10M"),
    Achievement("hour6", "Долгий день", "Накопить 6 часов работы", AchievementMetric.Duration, 21_600_000L, "6H"),
    Achievement("hour72", "Три дня пути", "Накопить 72 часа работы", AchievementMetric.Duration, 259_200_000L, "3D"),
    Achievement("month", "Новая эра", "Накопить 30 суток работы", AchievementMetric.Duration, 2_592_000_000L, "30D"),
    Achievement("long8", "Ночной дозор", "Один сеанс длиной 8 часов", AchievementMetric.Longest, 28_800_000L, "8H"),
    Achievement("long24", "Неутомимый", "Один сеанс длиной 24 часа", AchievementMetric.Longest, 86_400_000L, "24H"),
    Achievement("greet1", "Привет, Аврора!", "Один раз коснуться маскота", AchievementMetric.Greetings, 1, "♡"),
    Achievement("greet10", "Первые друзья", "Поздороваться 10 раз", AchievementMetric.Greetings, 10, "10♡"),
    Achievement("greet50", "Лучшие друзья", "Поздороваться 50 раз", AchievementMetric.Greetings, 50, "50♡"),
    Achievement("streak3", "Три рассвета", "Подключаться 3 дня подряд", AchievementMetric.Streak, 3, "3D"),
    Achievement("streak7", "Неделя вместе", "Подключаться 7 дней подряд", AchievementMetric.Streak, 7, "7D"),
    Achievement("streak14", "Созвездие", "Подключаться 14 дней подряд", AchievementMetric.Streak, 14, "14D"),
    Achievement("streak30", "Месяц вместе", "Подключаться 30 дней подряд", AchievementMetric.Streak, 30, "30D", true),
    Achievement("secret77", "Счастливое число", "Поздороваться с Авророй 77 раз", AchievementMetric.Greetings, 77, "77♡", true),
    Achievement("secret12h", "Полярная ночь", "Один сеанс длиной 12 часов", AchievementMetric.Longest, 43_200_000, "12H", true)
)

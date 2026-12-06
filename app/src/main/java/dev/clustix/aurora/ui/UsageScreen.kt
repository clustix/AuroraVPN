package dev.clustix.aurora.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import dev.clustix.aurora.R
import dev.clustix.aurora.data.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

internal fun totalData(bytes: Long): String = when {
    bytes >= 1_000_000_000_000L -> String.format(Locale.getDefault(), "%.2f ТБ", bytes / 1e12)
    bytes >= 1_000_000_000L -> String.format(Locale.getDefault(), "%.2f ГБ", bytes / 1e9)
    bytes >= 1_000_000L -> String.format(Locale.getDefault(), "%.1f МБ", bytes / 1e6)
    bytes >= 1000L -> String.format(Locale.getDefault(), "%.1f КБ", bytes / 1e3)
    else -> "$bytes Б"
}

internal fun usageTime(ms: Long): String {
    val minutes = ms / 60000
    val days = minutes / 1440
    val hours = minutes % 1440 / 60
    val mins = minutes % 60
    return when { days > 0 -> "$days д $hours ч $mins мин"; hours > 0 -> "$hours ч $mins мин"; minutes > 0 -> "$mins мин"; else -> "${ms / 1000} с" }
}

@Composable
internal fun UsagePage(stats: UsageStatistics) {
    val scheme = MaterialTheme.colorScheme
    MascotBanner("Твой трафик", "Общая статистика использования VPN", R.drawable.mascot_guide, "Аврора показывает статистику", variant = 2)
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), colors = CardDefaults.cardColors(containerColor = scheme.primaryContainer, contentColor = scheme.onPrimaryContainer)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Всего передано", style = MaterialTheme.typography.labelLarge)
            Text(totalData(stats.totalBytes), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
            val downFraction = if (stats.totalBytes == 0L) 0f else (stats.downloaded.toDouble() / stats.totalBytes.toDouble()).toFloat().coerceIn(0f, 1f)
            val fraction by animateFloatAsState(downFraction, tween(900), label = "traffic-share")
            Row(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).background(scheme.surfaceContainerHighest)) {
                if (fraction > 0f) Box(Modifier.weight(fraction).fillMaxHeight().background(scheme.primary))
                if (fraction < 1f) Box(Modifier.weight(1f - fraction).fillMaxHeight().background(if (stats.totalBytes > 0) scheme.tertiary else scheme.surfaceContainerHighest))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("↓ ${totalData(stats.downloaded)}", style = MaterialTheme.typography.bodyMedium)
                Text("↑ ${totalData(stats.uploaded)}", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        UsageMetric("Время с VPN", usageTime(stats.connectedMs), Modifier.weight(1f), true)
        UsageMetric("Подключения", stats.sessions.toString(), Modifier.weight(1f))
    }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        UsageMetric("Длиннейший сеанс", usageTime(stats.longestSessionMs), Modifier.weight(1f))
        UsageMetric("За сегодня", totalData(stats.daily(LocalDate.now().toString()).let { safeAdd(it.downloaded, it.uploaded) }), Modifier.weight(1f), true)
    }
    WeeklyChart(stats)
    Text("Статистика хранится на устройстве и собирается с версии 0.9.0.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 8.dp))
}

@Composable
internal fun ProgressPage(stats: UsageStatistics, prefs: Preferences, model: MainViewModel) {
    val scheme = MaterialTheme.colorScheme
    val unlocked = achievements.count { it.unlocked(stats) }
    MascotBanner("Твой путь", "$unlocked из ${achievements.size} наград · всё время", R.drawable.mascot_trophy, "Аврора с кубком", variant = 2)
    FriendshipPanel(stats, prefs, model)
    Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Достижения", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
        Text("$unlocked/${achievements.size}", color = scheme.primary, style = MaterialTheme.typography.titleMedium)
    }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = category == null, onClick = { category = null }, label = { Text("Все") })
        AchievementCategory.entries.forEach { group ->
            FilterChip(selected = category == group.name, onClick = { category = group.name }, label = { Text(group.label) })
        }
    }
    val shown = achievements.filter { category == null || it.category.name == category }.sortedWith(compareBy<Achievement> { it.category.ordinal }.thenBy { it.metric.ordinal }.thenBy { it.target })
    BoxWithConstraints(Modifier.fillMaxWidth()) {
    val columns = if (maxWidth < 275.dp || LocalDensity.current.fontScale > 1.4f) 1 else 2
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { shown.chunked(columns).forEach { pair ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            pair.forEach { item -> key(item.id) { AchievementTile(item, stats, Modifier.weight(1f)) } }
            repeat(columns - pair.size) { Spacer(Modifier.weight(1f)) }
        }
    } } }
}

@Composable
private fun UsageMetric(title: String, value: String, modifier: Modifier, accent: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    Card(modifier.fillMaxHeight().heightIn(min = 110.dp), shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = if (accent) scheme.secondaryContainer else scheme.surfaceContainerLow, contentColor = if (accent) scheme.onSecondaryContainer else scheme.onSurface)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium)
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun WeeklyChart(stats: UsageStatistics) {
    val scheme = MaterialTheme.colorScheme
    val today = LocalDate.now()
    val days = (6 downTo 0).map { today.minusDays(it.toLong()) }
    val values = days.map { day -> stats.days.firstOrNull { it.date == day.toString() }?.let { safeAdd(it.downloaded, it.uploaded) } ?: 0L }
    val max = values.maxOrNull()?.coerceAtLeast(1L) ?: 1L
    val formatter = remember { DateTimeFormatter.ofPattern("dd.MM") }
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Последние 7 дней", style = MaterialTheme.typography.titleLarge)
            Text(totalData(values.fold(0L, ::safeAdd)), style = MaterialTheme.typography.titleMedium, color = scheme.primary)
            Row(Modifier.fillMaxWidth().height(108.dp), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.Bottom) {
                days.forEachIndexed { index, day ->
                    val ratio by animateFloatAsState((values[index].toDouble() / max).toFloat().coerceIn(0f,1f), tween(750), label = "bar-$index")
                    Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                            Box(Modifier.width(23.dp).fillMaxHeight(ratio.coerceAtLeast(.045f)).background(if (day == today) scheme.primary else scheme.secondary, RoundedCornerShape(9.dp)))
                        }
                        Spacer(Modifier.height(5.dp)); Text(day.format(formatter), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun AchievementTile(item: Achievement, stats: UsageStatistics, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val unlocked = item.unlocked(stats)
    val hidden = item.secret && !unlocked
    val progress by animateFloatAsState(if (hidden) 0f else item.progress(stats), tween(850), label = "achievement-progress")
    Card(modifier.fillMaxHeight().heightIn(min = 176.dp), shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = if (unlocked) scheme.tertiaryContainer else scheme.surfaceContainerLow, contentColor = if (unlocked) scheme.onTertiaryContainer else scheme.onSurface)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Badge(if (hidden) item.copy(badge = "?") else item, unlocked)
            Text(if (hidden) "Секретное достижение" else item.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(if (hidden) "Условие пока скрыто" else item.description, style = MaterialTheme.typography.bodySmall)
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape), color = if (unlocked) scheme.tertiary else scheme.primary, trackColor = scheme.surfaceContainerHighest)
            val current = item.value(stats).coerceAtMost(item.target)
            val amount = when (item.metric) {
                AchievementMetric.Bytes, AchievementMetric.Downloaded, AchievementMetric.Uploaded -> "${totalData(current)} / ${totalData(item.target)}"
                AchievementMetric.Duration, AchievementMetric.Longest -> "${usageTime(current)} / ${usageTime(item.target)}"
                else -> "$current / ${item.target}"
            }
            Text(if (unlocked) "Получено" else if (hidden) "???" else "$amount · ${(progress * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun Badge(item: Achievement, unlocked: Boolean, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val scale = remember { Animatable(if (unlocked) .65f else 1f) }
    LaunchedEffect(unlocked) { if (unlocked) { scale.snapTo(.65f); scale.animateTo(1f, spring(dampingRatio = .42f, stiffness = 220f)) } else scale.snapTo(1f) }
    val glow = if (unlocked) {
        val cycle = rememberInfiniteTransition(label = "badge")
        val animated by cycle.animateFloat(.82f, 1f, infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "shine")
        animated
    } else 1f
    Box(modifier.size(58.dp).graphicsLayer { scaleX = scale.value; scaleY = scale.value }, contentAlignment = Alignment.Center) {
        Surface(Modifier.fillMaxSize(), shape = RoundedCornerShape(21.dp), color = if (unlocked) scheme.primary else scheme.surfaceContainerHighest, contentColor = if (unlocked) scheme.onPrimary else scheme.onSurfaceVariant) {
            Box(contentAlignment = Alignment.Center) {
                if (unlocked) Icon(Icons.Rounded.Star, null, Modifier.size(45.dp).graphicsLayer { alpha = .25f * glow; rotationZ = -12f })
                Text(item.badge, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
internal fun AchievementCelebration(items: List<Achievement>, onDismiss: () -> Unit) {
    if (items.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (items.size == 1) "Новое достижение!" else "Новые достижения!") }, text = {
        Column(Modifier.fillMaxWidth().heightIn(max = 390.dp).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.fillMaxWidth().height(162.dp), contentAlignment = Alignment.Center) {
                val motion = rememberInfiniteTransition(label = "confetti")
                val phase by motion.animateFloat(0f, 1f, infiniteRepeatable(tween(2300, easing = LinearEasing)), label = "fall")
                Canvas(Modifier.matchParentSize()) {
                    repeat(18) { i ->
                        val x = size.width * ((i * .618f) % 1f)
                        val y = size.height * ((phase + i * .19f) % 1f)
                        drawRoundRect(if (i % 2 == 0) scheme.primary else scheme.tertiary, Offset(x,y), Size(5.dp.toPx(), 9.dp.toPx()), CornerRadius(2.dp.toPx()))
                    }
                }
                AnimatedMascot(R.drawable.mascot_trophy, "Аврора поздравляет", Modifier.fillMaxHeight().width(145.dp))
            }
            items.forEach { item -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Badge(item, true)
                Column(Modifier.weight(1f)) { Text(item.name, style = MaterialTheme.typography.titleMedium); Text(item.description, style = MaterialTheme.typography.bodySmall) }
            } }
        }
    }, confirmButton = { Button(onDismiss) { Text("Отлично!") } })
}

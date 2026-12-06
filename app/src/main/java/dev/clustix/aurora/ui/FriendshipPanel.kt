package dev.clustix.aurora.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.clustix.aurora.R
import dev.clustix.aurora.data.*
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.delay

internal fun outfitImage(costume: String, awake: Boolean): Int = costumeSprite(costume, if (awake) R.drawable.mascot_awake else R.drawable.mascot_sleep)

@Composable
internal fun AuroraPhrase(status: TunnelStatus, ping: Long?): String {
    var phrase by remember(status, ping?.let { it >= 200 }) { mutableStateOf("") }
    val slow = ping != null && ping >= 200
    LaunchedEffect(status, slow) {
        while (true) {
            val phrases = when {
                status == TunnelStatus.Error -> listOf("Ой… что-то пошло не так.", "Проверим соединение вместе?", "Не переживай, я рядом!")
                status == TunnelStatus.Connecting -> listOf("Ищу путь к серверу!", "Секундочку, уже подключаюсь.", "Приготовились к путешествию!")
                status == TunnelStatus.Disconnecting -> listOf("До скорой встречи!", "Пора немного отдохнуть.")
                slow && status == TunnelStatus.Connected -> listOf("Ох, задержка высокая…", "Этот маршрут немного медленный.", "Может, выберем другой сервер?")
                else -> when (LocalTime.now().hour) {
                    in 5..11 -> listOf("Доброе утро! ♡", "Начнём новый день?", "Утро будет добрым!")
                    in 12..17 -> listOf("Как проходит твой день?", "Рада тебя видеть!", "Вперёд, к новым маршрутам!")
                    in 18..22 -> listOf("Добрый вечер!", "Как насчёт уютного вечера?", "Я всегда рядом.")
                    else -> listOf("Тихая звёздная ночь…", "Не забудь отдохнуть.", "Ловлю северное сияние!")
                }
            }
            phrase = phrases.filterNot { it == phrase }.randomOrNull() ?: phrases.first()
            delay(30_000)
        }
    }
    return phrase
}

@Composable
internal fun SettingsSection(title: String, subtitle: String, initiallyExpanded: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    var expanded by rememberSaveable(title) { mutableStateOf(initiallyExpanded) }
    val turn by animateFloatAsState(if (expanded) 180f else 0f, label = "category-arrow")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Card(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
            Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(title, style = MaterialTheme.typography.titleLarge)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Rounded.KeyboardArrowDown, if (expanded) "Свернуть" else "Развернуть", Modifier.rotate(turn))
            }
        }
        AnimatedVisibility(expanded) { Column(verticalArrangement = Arrangement.spacedBy(8.dp), content = content) }
    }
}

@Composable
internal fun CostumeWardrobe(stats: UsageStatistics, prefs: Preferences, model: MainViewModel) {
    val today by produceState(LocalDate.now()) { while (true) { delay(15_000); value = LocalDate.now() } }
    Text("Гардероб Авроры", style = MaterialTheme.typography.titleLarge)
    Text("Костюмы открываются за достижения. Новогодний наряд бесплатный с 1 декабря по 31 января. Выбранный наряд применяется во всех разделах.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val fontScale = LocalDensity.current.fontScale
        val columns = if (maxWidth < 260.dp || fontScale > 1.45f) 1 else if (maxWidth < 320.dp || fontScale > 1.15f) 2 else 3
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        auroraCostumes.filter { it.availableOn(today) }.chunked(columns).forEach { group ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        group.forEach { costume ->
            val unlocked = costume.unlocked(stats, today)
            val selected = effectiveCostume(prefs.costume, today) == costume.id
            Card(onClick = { model.costume(costume.id) }, enabled = unlocked, modifier = Modifier.weight(1f).fillMaxHeight(), colors = CardDefaults.cardColors(containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh, disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh, disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant)) {
                Column(Modifier.fillMaxWidth().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Image(painterResource(outfitImage(costume.id, true)), costume.title, Modifier.fillMaxWidth().height(120.dp), alignment = Alignment.BottomCenter)
                    Text(costume.title, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, minLines = 2)
                    Text(if (selected) "Выбран" else if (unlocked) (if (costume.winterOnly) "Надеть · бесплатно" else "Надеть") else "🔒 ${costume.unlockText}", style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, minLines = 3)
                }
            }
        }
        repeat(columns - group.size) { Spacer(Modifier.weight(1f)) }
        }
        }
        }
    }
}

@Composable
internal fun FriendshipPanel(stats: UsageStatistics, prefs: Preferences, model: MainViewModel) {
    val scheme = MaterialTheme.colorScheme
    val today by produceState(LocalDate.now().toString()) { while (true) { delay(15_000); value = LocalDate.now().toString() } }
    val day = stats.daily(today)
    val streak = stats.effectiveStreak()
    val xp = stats.friendshipXp
    val progress by animateFloatAsState((xp % 100) / 100f, tween(700), label = "friendship")
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), colors = CardDefaults.cardColors(containerColor = scheme.tertiaryContainer, contentColor = scheme.onTertiaryContainer)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("♡ Дружба с Авророй", style = MaterialTheme.typography.titleLarge)
            Text("Уровень ${stats.friendshipLevel}", style = MaterialTheme.typography.headlineMedium)
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = scheme.tertiary, trackColor = scheme.surfaceContainerHighest)
            Text("${xp % 100}/100 XP до следующего уровня · всего $xp XP", style = MaterialTheme.typography.bodySmall)
            Text("+10 XP за подключение, +1 за минуту, +3 за приветствие", style = MaterialTheme.typography.bodySmall)
            Button(onClick = model::greetMascot, modifier = Modifier.fillMaxWidth()) { Text("Поприветствовать Аврору ♡") }
        }
    }
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text("🔥 Серия подключений", style = MaterialTheme.typography.titleLarge)
            Text("${ruCount(streak.current(today), "день", "дня", "дней")} подряд · рекорд ${ruCount(streak.best, "день", "дня", "дней")}", style = MaterialTheme.typography.titleMedium)
            streakRewards.forEach { reward ->
                val earned = streak.best >= reward.days
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${if (earned) "✓" else "○"} ${ruCount(reward.days, "день", "дня", "дней")}")
                    Text("+${reward.xp} XP", color = if (earned) scheme.primary else scheme.onSurfaceVariant)
                }
            }
            Text("Награды начисляются автоматически, один раз за каждый рубеж.", style = MaterialTheme.typography.bodySmall)
        }
    }
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Ежедневные задания", style = MaterialTheme.typography.titleLarge)
            Text("Обновляются в полночь · $today", style = MaterialTheme.typography.bodySmall)
            dailyMissions.forEach { mission ->
                val claimed = mission.key(today) in stats.claimedMissions
                val done = mission.value(day) >= mission.target
                val p by animateFloatAsState(mission.progress(day), tween(500), label = mission.id)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(mission.title, style = MaterialTheme.typography.titleSmall)
                        LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
                        Text("${(p * 100).toInt()}% · +${mission.reward} XP", style = MaterialTheme.typography.labelSmall)
                    }
                    FilledTonalButton(onClick = { model.claimDaily(mission.id) }, enabled = done && !claimed) { Text(if (claimed) "✓" else if (done) "Забрать" else "XP") }
                }
            }
        }
    }
    CostumeWardrobe(stats, prefs, model)
}

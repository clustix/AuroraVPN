package dev.clustix.aurora.ui

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import dev.clustix.aurora.MainActivity
import dev.clustix.aurora.R
import dev.clustix.aurora.data.*
import dev.clustix.aurora.vpn.LatencyResult
import java.text.SimpleDateFormat
import java.util.*

private enum class SettingsDestination(val page: Int, val title: String, val description: String, val sprite: Int) {
    Connection(6, "Подключение", "Smart Connect, Split Tunneling и автоматическое управление VPN", R.drawable.mascot_guide),
    Appearance(7, "Внешний вид", "Стиль интерфейса, тема, фон и цветовые акценты", R.drawable.mascot_settings),
    Icon(8, "Иконка приложения", "Выбери один из 12 образов Авроры для рабочего стола", R.drawable.mascot_awake),
    Backup(9, "Резервные копии", "Сохранение настроек, достижений и прогресса", R.drawable.mascot_trophy_open);
    companion object { fun forPage(page: Int) = entries.firstOrNull { it.page == page } }
}

private val AuroraTypography = Typography().run {
    copy(
        headlineMedium = headlineMedium.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium),
        headlineSmall = headlineSmall.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold),
        titleLarge = titleLarge.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium),
        bodyLarge = bodyLarge.copy(fontFamily = FontFamily.SansSerif),
        bodyMedium = bodyMedium.copy(fontFamily = FontFamily.SansSerif),
        bodySmall = bodySmall.copy(fontFamily = FontFamily.SansSerif),
        labelLarge = labelLarge.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold),
        labelMedium = labelMedium.copy(fontFamily = FontFamily.SansSerif),
        labelSmall = labelSmall.copy(fontFamily = FontFamily.SansSerif)
    )
}

@Composable
fun AuroraScreen(model: MainViewModel, toggle: () -> Unit, scanQr: () -> Unit, chooseProfile: () -> Unit, chooseBackground: () -> Unit, exportSettings: () -> Unit, exportProgress: () -> Unit, importBackup: () -> Unit, openSite: (String) -> Unit) {
    val context = LocalContext.current
    val prefs by model.preferences.collectAsStateWithLifecycle()
    val subscriptions by model.subscriptions.collectAsStateWithLifecycle()
    val status by model.status.collectAsStateWithLifecycle()
    val usageState = model.usage.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    val incoming by MainActivity.incoming.collectAsStateWithLifecycle()
    val importResult by model.importResult.collectAsStateWithLifecycle()
    val importError by model.importError.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    var page by rememberSaveable { mutableIntStateOf(0) }
    val currentPage = page
    val pageState = rememberSaveableStateHolder()
    BackHandler(enabled = currentPage == 2 || SettingsDestination.forPage(currentPage) != null) { page = 3 }
    var importing by rememberSaveable { mutableStateOf(false) }
    var link by remember { mutableStateOf("") }
    var importSource by remember { mutableStateOf("") }
    val snackbar = remember { SnackbarHostState() }
    val servers = remember(subscriptions) { subscriptions.flatMap { it.servers } }
    val selected = remember(servers, prefs.selected) { servers.firstOrNull { it.id == prefs.selected } ?: servers.firstOrNull() }
    val active = status in listOf(TunnelStatus.Connected, TunnelStatus.Connecting, TunnelStatus.Disconnecting)
    val systemDark = isSystemInDarkTheme()
    val dark = when (prefs.themeMode) { "light" -> false; "dark", "oled" -> true; else -> systemDark }
    val modern = prefs.uiStyle == "modern"
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val systemScheme = remember(context, dark, configuration) { if (Build.VERSION.SDK_INT >= 31) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else if (dark) darkColorScheme() else lightColorScheme() }
    val availableAccents = remember(systemScheme) { listOf(AccentOption("system", "Системный", systemScheme.primary)) + auroraAccents }
    val accent = availableAccents.firstOrNull { it.id == prefs.accent } ?: availableAccents.first()
    val scheme = remember(systemScheme, accent, dark, modern, prefs.themeMode) {
        val base = accentScheme(systemScheme, accent, dark)
        val styled = if (modern) modernScheme(base, dark) else base
        if (prefs.themeMode == "oled") oledScheme(styled) else styled
    }
    val pendingAwards by remember(usageState) { derivedStateOf(structuralEqualityPolicy()) { val usage = usageState.value; achievements.filter { it.unlocked(usage) && it.id !in usage.seenAchievements } } }
    val today by produceState(java.time.LocalDate.now()) {
        while (true) { kotlinx.coroutines.delay(30_000); value = java.time.LocalDate.now() }
    }
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); model.message.value = null } }
    LaunchedEffect(incoming) {
        incoming?.let { value ->
            link = value.content; importSource = value.source
            model.importError.value = null
            importing = true; MainActivity.incoming.value = null
        }
    }
    LaunchedEffect(importResult) {
        if (importResult == true) { importing = false; link = ""; importSource = ""; page = 1; model.importResult.value = null }
    }
    MaterialTheme(colorScheme = scheme, typography = if (modern) AuroraTypography.copy(headlineMedium = AuroraTypography.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-1).sp)) else AuroraTypography) {
        CompositionLocalProvider(LocalContentColor provides scheme.onBackground, LocalMascotGreeting provides model::greetMascot, LocalMascotCostume provides effectiveCostume(prefs.costume, today), LocalModernUi provides modern) {
            Box(Modifier.fillMaxSize().background(scheme.background)) {
                if (modern && prefs.themeMode != "oled") {
                    prefs.wallpaper?.let { AsyncImage(it, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop); Box(Modifier.matchParentSize().background(scheme.background.copy(alpha = .68f))) }
                }
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    bottomBar = { AuroraNavigation(currentPage) { page = it } },
                    snackbarHost = { SnackbarHost(snackbar) }
                ) { insets ->
                    key(currentPage) {
                        pageState.SaveableStateProvider(currentPage) {
                        Column(
                            Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets)
                                .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Header(currentPage, onBack = { page = 3 }) { importing = true; model.importError.value = null }
                            Spacer(Modifier.height(2.dp))
                            when (currentPage) {
                                0 -> {
                                    val traffic by model.traffic.collectAsStateWithLifecycle()
                                    val usage = usageState.value
                                    if (modern) ModernHome(status, traffic, selected, usage, { if (selected == null && !active) importing = true else toggle() }, { if (servers.isEmpty()) importing = true else page = 1 }, { page = 5 }, { page = 2 }) else {
                                    Hero(status, traffic.ping, selected != null, onClick = { if (selected == null && !active) importing = true else toggle() })
                                    TonalCard(onClick = { if (servers.isEmpty()) importing = true else page = 1 }) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            TileIcon(Icons.Rounded.LocationOn)
                                            Column(Modifier.weight(1f)) {
                                                Caption("СЕРВЕР")
                                                Text(selected?.name ?: "Добавить профиль", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(selected?.outbound?.get("type")?.toString()?.trim('"')?.uppercase() ?: "Подписка или ссылка", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                                            }
                                            Icon(Icons.Rounded.KeyboardArrowRight, "Выбрать сервер", tint = scheme.onSurfaceVariant)
                                        }
                                    }
                                    TonalCard {
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                            Text("Трафик", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                            Text(if (active) "●  LIVE" else "○  OFFLINE", color = if (active) scheme.primary else scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                                        }
                                        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Metric("↓ Загрузка", "${bytes(traffic.down)}/с", Modifier.weight(1f))
                                            Metric("↑ Отдача", "${bytes(traffic.up)}/с", Modifier.weight(1f))
                                            Metric("Задержка", traffic.ping?.let { "$it мс" } ?: "—", Modifier.weight(1f))
                                        }
                                        HorizontalDivider(Modifier.padding(vertical = 10.dp), color = scheme.outlineVariant.copy(alpha = .7f))
                                        Text("За сеанс  ↓ ${bytes(traffic.received)}   ↑ ${bytes(traffic.sent)}", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                                    }
                                    Surface(onClick = { page = 5 }, shape = RoundedCornerShape(24.dp), color = scheme.tertiaryContainer, contentColor = scheme.onTertiaryContainer) {
                                        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            Icon(Icons.Rounded.Star, null, Modifier.size(30.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text("Твой прогресс", style = MaterialTheme.typography.titleMedium)
                                                Text("Уровень дружбы ${usage.friendshipLevel} · ${achievements.count { it.unlocked(usage) }} из ${achievements.size} наград", style = MaterialTheme.typography.labelSmall)
                                            }
                                            Icon(Icons.Rounded.KeyboardArrowRight, "Открыть прогресс Авроры")
                                        }
                                    }
                                    if (status == TunnelStatus.Error) TonalCard(onClick = { page = 2 }) {
                                        val logs by model.logs.collectAsStateWithLifecycle()
                                        Text("Открыть диагностику подключения", color = scheme.error, style = MaterialTheme.typography.titleMedium)
                                        Text(logs.firstOrNull { it.error }?.text ?: "Подробности в журнале", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                                    }
                                    }
                                }
                                1 -> {
                                    val latency by model.latency.collectAsStateWithLifecycle()
                                    val nowSeconds by produceState(System.currentTimeMillis() / 1000L) { while (true) { kotlinx.coroutines.delay(30_000); value = System.currentTimeMillis() / 1000L } }
                                    MascotBanner("Выбери маршрут", if (servers.isEmpty()) "Добавь подписку — я помогу найти сервер." else "Доступно: ${ruCount(servers.size, "сервер", "сервера", "серверов")}. Проверь задержку и выбери свой.", R.drawable.mascot_guide, "Аврора показывает на серверы", variant = 2)
                                    if (servers.isNotEmpty()) SettingsSection("Карта серверов", "Страны из добавленных профилей", initiallyExpanded = true) { ServerCountryMap(servers, selected?.id, model::select) }
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        ActionButton(onClick = { importing = true; model.importError.value = null }, modifier = Modifier.weight(1f), enabled = !busy, emphasized = true) { Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(6.dp)); Text("Импорт") }
                                        ActionButton(onClick = model::refresh, modifier = Modifier.weight(1f), enabled = !busy && subscriptions.isNotEmpty()) { Icon(Icons.Rounded.Refresh, null); Spacer(Modifier.width(6.dp)); Text("Обновить") }
                                    }
                                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                                    if (subscriptions.isEmpty()) TonalCard { Text("Пока нет серверов", style = MaterialTheme.typography.titleLarge); Text("Добавь свою подписку или локальный профиль.", color = scheme.onSurfaceVariant) }
                                    subscriptions.forEach { sub -> key(sub.id) {
                                        var expanded by rememberSaveable { mutableStateOf(false) }
                                        val groupRunning = sub.servers.count { latency[it.id] == LatencyResult.Measuring }
                                        val checked = sub.servers.count { latency[it.id] is LatencyResult.Measured }
                                        TonalCard {
                                            Row(Modifier.fillMaxWidth().clickable { expanded = !expanded }, verticalAlignment = Alignment.CenterVertically) {
                                                Column(Modifier.weight(1f)) { Text(sub.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis); Text("${ruCount(sub.servers.size, "сервер", "сервера", "серверов")} · ${SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()).format(Date(sub.updatedAt))}", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
                                                IconButton(onClick = { expanded = !expanded }) { Icon(if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, if (expanded) "Свернуть" else "Развернуть") }
                                            }
                                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                TextButton(onClick = { model.pingAll(sub.servers) }, enabled = sub.servers.isNotEmpty() && latency.values.none { it == LatencyResult.Measuring } && status != TunnelStatus.Connecting && status != TunnelStatus.Disconnecting) {
                                                    Text(if (groupRunning > 0) "Пинг · ${sub.servers.size - groupRunning}/${sub.servers.size}" else "Пинг всех")
                                                }
                                                if (groupRunning == 0 && checked > 0) Text("$checked/${sub.servers.size}", style = MaterialTheme.typography.labelSmall, color = scheme.primary)
                                                Spacer(Modifier.weight(1f))
                                                if (!sub.url.startsWith("local:")) IconButton(onClick = { model.refreshOne(sub.id) }, enabled = !busy) { Icon(Icons.Rounded.Refresh, "Обновить подписку") }
                                                IconButton(onClick = { model.remove(sub.id) }, enabled = !busy && !active) { Icon(Icons.Rounded.Delete, "Удалить") }
                                            }
                                            if (expanded) SubscriptionQuotaCard(sub, nowSeconds)
                                        }
                                        if (expanded) {
                                        var visible by remember(sub.id) { mutableIntStateOf(30) }
                                        sub.servers.take(visible).forEach { server ->
                                            val chosen = selected?.id == server.id
                                            TonalCard(onClick = { if (status != TunnelStatus.Connecting && status != TunnelStatus.Disconnecting) model.select(server.id) }, selected = chosen) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                    TileIcon(if (chosen) Icons.Rounded.CheckCircle else Icons.Rounded.LocationOn)
                                                    Column(Modifier.weight(1f)) { Text(server.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis); Text(server.outbound["type"].toString().trim('"').uppercase(), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium) }
                                                    RadioButton(selected = chosen, onClick = { model.select(server.id) }, enabled = status != TunnelStatus.Connecting && status != TunnelStatus.Disconnecting)
                                                }
                                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                                    val result = latency[server.id]
                                                    Text(when (result) {
                                                        is LatencyResult.Measured -> "${result.milliseconds} мс · ${if (result.viaTunnel) "VPN" else "TCP"}"
                                                        LatencyResult.Measuring -> "Измерение…"
                                                        LatencyResult.Unavailable -> "Нет ответа"
                                                        LatencyResult.ConnectFirst -> "Нужно подключить VPN"
                                                        null -> "Задержка не измерена"
                                                    }, style = MaterialTheme.typography.labelSmall,
                                                        color = when (result) {
                                                            is LatencyResult.Measured -> scheme.primary
                                                            LatencyResult.Unavailable -> scheme.error
                                                            else -> scheme.onSurfaceVariant
                                                        }, modifier = Modifier.weight(1f))
                                                    TextButton(onClick = { model.ping(server) }, enabled = latency.values.none { it == LatencyResult.Measuring } && status != TunnelStatus.Connecting && status != TunnelStatus.Disconnecting) {
                                                        if (result == LatencyResult.Measuring) CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                                                        else Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(5.dp)); Text("Пинг")
                                                    }
                                                }
                                            }
                                        }
                                        if (visible < sub.servers.size) TextButton({ visible += 30 }) { Text("Показать ещё") }
                                        }
                                    } }
                                }
                                2 -> {
                                    val logs by model.logs.collectAsStateWithLifecycle()
                                    MascotBanner("На страже", if (logs.any { it.error }) "Посмотрим, что случилось с соединением." else "Я наблюдаю за событиями туннеля.", R.drawable.mascot_detective, "Аврора исследует журнал", variant = 1)
                                    val clipboard = LocalClipboardManager.current
                                    ActionButton(onClick = { clipboard.setText(androidx.compose.ui.text.AnnotatedString(logs.joinToString("\n") { it.text })); model.message.value = "Журнал скопирован" }, enabled = logs.isNotEmpty(), modifier = Modifier.fillMaxWidth()) { Text("Скопировать диагностику") }
                                    if (logs.isEmpty()) TonalCard { Text("Журнал пуст", style = MaterialTheme.typography.titleLarge); Text("События появятся после импорта или подключения.", color = scheme.onSurfaceVariant) }
                                    var visibleLogs by rememberSaveable { mutableIntStateOf(30) }
                                    logs.take(visibleLogs).forEach { event ->
                                        TonalCard {
                                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                Icon(if (event.error) Icons.Rounded.Warning else Icons.Rounded.Info, null, tint = if (event.error) scheme.error else scheme.primary)
                                                Column(Modifier.weight(1f)) {
                                                    Text(SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(event.time)), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                                                    Text(event.text, style = MaterialTheme.typography.bodyMedium)
                                                }
                                            }
                                        }
                                    }
                                    if (logs.size > visibleLogs) TextButton({ visibleLogs += 30 }, Modifier.fillMaxWidth()) { Text("Показать ещё") }
                                }
                                3 -> {
                                    MascotBanner("Твои настройки", "Настрой приложение под себя.", R.drawable.mascot_settings, "Аврора настраивает устройство")
                                    SettingsDestination.entries.forEach { destination ->
                                        TonalCard(onClick = { page = destination.page }) {
                                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                TileIcon(when (destination) { SettingsDestination.Connection -> Icons.Rounded.Lock; SettingsDestination.Appearance -> Icons.Rounded.Settings; SettingsDestination.Icon -> Icons.Rounded.Star; SettingsDestination.Backup -> Icons.Rounded.List })
                                                Column(Modifier.weight(1f)) { Text(destination.title, style = MaterialTheme.typography.titleLarge); Text(destination.description, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
                                                Icon(Icons.Rounded.KeyboardArrowRight, "Открыть ${destination.title}")
                                            }
                                        }
                                    }
                                    TonalCard(onClick = { page = 2 }) {
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            TileIcon(Icons.Rounded.Info)
                                            Column(Modifier.weight(1f)) { Text("Логи", style = MaterialTheme.typography.titleLarge); Text("Диагностика и события соединения", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant) }
                                            Icon(Icons.Rounded.KeyboardArrowRight, "Открыть логи")
                                        }
                                    }
                                    SettingsSection("Обновления", "GitHub Releases") { TonalCard { UpdateSettings(model) } }
                                    SettingsSection("О приложении", "Версия и автор") { TonalCard { AboutSettings() } }
                                }
                                4 -> UsagePage(usageState.value)
                                5 -> ProgressPage(usageState.value, prefs, model)
                                6 -> {
                                    SettingsBanner(SettingsDestination.Connection)
                                    ConnectionSettings(prefs, model, active, openSite)
                                    TonalCard { SubscriptionRefreshSettings(prefs, model) }
                                }
                                7 -> {
                                    SettingsBanner(SettingsDestination.Appearance)
                                    AppearanceControls(prefs, model, chooseBackground)
                                    TonalCard {
                                        Text("Цветовая схема", style = MaterialTheme.typography.titleLarge)
                                        Text("${if (modern) "Modern UI" else "Material 3"} · ${accent.label}", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                                        Spacer(Modifier.height(6.dp))
                                        availableAccents.chunked(3).forEach { group ->
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                group.forEach { option ->
                                                    val checked = option.id == accent.id
                                                    Surface(onClick = { model.accent(option.id) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(20.dp), color = if (checked) scheme.primaryContainer else scheme.surfaceContainerHighest, contentColor = if (checked) scheme.onPrimaryContainer else scheme.onSurface) {
                                                        Column(Modifier.padding(vertical = 12.dp, horizontal = 3.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                            Box(Modifier.size(38.dp).clip(CircleShape).background(option.color), contentAlignment = Alignment.Center) {
                                                                if (checked) Icon(Icons.Rounded.Check, "Выбран", tint = contrastInk(option.color), modifier = Modifier.size(22.dp))
                                                            }
                                                            Text(option.label, style = MaterialTheme.typography.labelSmall, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                                        }
                                                    }
                                                }
                                                repeat(3 - group.size) { Spacer(Modifier.weight(1f)) }
                                            }
                                            Spacer(Modifier.height(4.dp))
                                        }
                                    }
                                }
                                8 -> { SettingsBanner(SettingsDestination.Icon); IconSettings(prefs, model) }
                                9 -> { SettingsBanner(SettingsDestination.Backup); TonalCard { BackupSettings(exportSettings, exportProgress, importBackup) } }
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                        }
                    }
                }
                if (importing) ImportSheet(link, importSource, busy, importError,
                    onValue = { link = it; importSource = ""; model.importError.value = null },
                    paste = {
                        val value = clipboard.getText()?.text?.trim().orEmpty()
                        model.importError.value = if (value.isBlank()) "Буфер обмена пуст" else null
                        if (value.isNotBlank()) { link = value; importSource = "Буфер обмена" }
                    }, chooseFile = chooseProfile, scan = scanQr,
                    submit = { model.import(link) }, dismiss = { importing = false; link = ""; importSource = ""; model.importError.value = null })
                if (!importing && pendingAwards.isNotEmpty()) AchievementCelebration(pendingAwards) { model.dismissAchievements(pendingAwards.map { it.id }.toSet()) }
            }
        }
    }
}

@Composable
private fun Header(page: Int, onBack: () -> Unit, onAdd: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val destination = SettingsDestination.forPage(page)
    Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        if (page == 2 || destination != null) IconButton(onBack) { Icon(Icons.Rounded.KeyboardArrowLeft, "Назад в настройки") }
        Column(Modifier.weight(1f)) {
            Text(destination?.title ?: listOf("Aurora VPN", "Серверы", "Диагностика", "Настройки", "Статистика", "Аврора").getOrElse(page) { "Настройки" }, style = MaterialTheme.typography.headlineMedium, color = scheme.onBackground)
            Text(if (destination != null) "Настройки · ${destination.title}" else listOf("PRIVATE NETWORK", "Подписки и профили", "События соединения", "Оформление и приложение", "Трафик и время использования", "Дружба, задания и достижения").getOrElse(page) { "" }, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, letterSpacing = 1.sp)
        }
        if (page == 0) {
            FilledTonalIconButton(onAdd, modifier = Modifier.size(48.dp)) { Icon(Icons.Rounded.Add, "Добавить профиль") }
        }
    }
}

@Composable
private fun SettingsBanner(destination: SettingsDestination) {
    MascotBanner(destination.title, destination.description, destination.sprite, "Аврора · ${destination.title}", variant = if (destination == SettingsDestination.Icon) 2 else 0)
}

@Composable
private fun Hero(status: TunnelStatus, ping: Long?, hasServer: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val awake = status == TunnelStatus.Connected
    val connecting = status == TunnelStatus.Connecting
    val disconnecting = status == TunnelStatus.Disconnecting
    val slow = awake && ping != null && ping >= 200
    val phrase = AuroraPhrase(status, ping)
    val sprite = when { status == TunnelStatus.Error || slow -> R.drawable.mascot_detective; connecting -> R.drawable.mascot_guide; awake -> R.drawable.mascot_awake; else -> R.drawable.mascot_sleep }
    val heroColor = if (status == TunnelStatus.Error) scheme.errorContainer else if (awake) scheme.primaryContainer else scheme.secondaryContainer
    val heroInk = if (status == TunnelStatus.Error) scheme.onErrorContainer else if (awake) scheme.onPrimaryContainer else scheme.onSecondaryContainer
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(32.dp), colors = CardDefaults.cardColors(containerColor = heroColor, contentColor = heroInk)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(.46f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(shape = CircleShape, color = if (awake) scheme.primary else scheme.surfaceContainerHighest, contentColor = if (awake) scheme.onPrimary else scheme.onSurface) {
                        Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(if (awake) Icons.Rounded.CheckCircle else Icons.Rounded.Lock, null, modifier = Modifier.size(16.dp))
                            Text(if (awake) "Активен" else if (connecting) "Запуск" else if (disconnecting) "Остановка" else "Неактивен", style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Text(when (status) { TunnelStatus.Connected -> "VPN\nподключён"; TunnelStatus.Connecting -> "Подключение"; TunnelStatus.Disconnecting -> "Отключение"; TunnelStatus.Error -> "Ошибка\nсоединения"; else -> "VPN\nотключён" }, style = MaterialTheme.typography.headlineSmall, color = heroInk)
                    Text(if (slow) "Высокая задержка · $ping мс" else if (awake && ping != null) "Связь проверена" else if (awake) "Туннель запущен" else if (connecting) "Проверка соединения" else if (disconnecting) "Закрытие туннеля" else if (status == TunnelStatus.Error) "Нужна помощь" else "Аврора спит", color = heroInk, style = MaterialTheme.typography.bodyMedium)
                    Text(phrase, color = heroInk, style = MaterialTheme.typography.bodySmall)
                }
                Box(Modifier.weight(.54f).height(242.dp).clip(RoundedCornerShape(24.dp)), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(142.dp).background(if (awake) scheme.primary else scheme.surfaceContainerHighest, CircleShape))
                    Crossfade(targetState = sprite, animationSpec = tween(500), label = "mascot") { state ->
                        AnimatedMascot(state, if (awake || connecting) "Аврора бодрствует" else if (status == TunnelStatus.Error) "Аврора обеспокоена" else "Аврора спит", Modifier.fillMaxSize())
                    }
                }
            }
            Button(onClick, Modifier.fillMaxWidth().heightIn(min = 62.dp), enabled = !disconnecting, shape = RoundedCornerShape(28.dp), colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary)) {
                if (connecting || disconnecting) CircularProgressIndicator(Modifier.size(21.dp), strokeWidth = 2.dp, color = LocalContentColor.current)
                else Power(Modifier.size(22.dp), LocalContentColor.current)
                Spacer(Modifier.width(10.dp))
                Text(if (disconnecting) "Отключаемся…" else if (connecting) "Отменить" else if (awake) "Отключить VPN" else if (!hasServer) "Добавить профиль" else "Подключить VPN", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun Power(modifier: Modifier, color: Color) {
    Canvas(modifier) {
        drawArc(color, -48f, 276f, false, Offset(size.width*.12f,size.height*.12f), Size(size.width*.76f,size.height*.76f), style = Stroke(2.dp.toPx(), cap=StrokeCap.Round))
        drawLine(color, Offset(size.width*.5f,0f), Offset(size.width*.5f,size.height*.48f), 2.dp.toPx(), StrokeCap.Round)
    }
}

@Composable
private fun TileIcon(icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Box(Modifier.size(46.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun AuroraNavigation(page: Int, select: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    NavigationBar(modifier = if (LocalModernUi.current) Modifier.padding(horizontal = 8.dp, vertical = 4.dp).clip(RoundedCornerShape(24.dp)) else Modifier, containerColor = scheme.surfaceContainer, tonalElevation = 0.dp) {
        listOf(Triple(0, "Главная", Icons.Rounded.Lock), Triple(1, "Серверы", Icons.Rounded.List), Triple(4, "Статы", Icons.Rounded.DateRange), Triple(5, "Аврора", Icons.Rounded.Star), Triple(3, "Настройки", Icons.Rounded.Settings)).forEach { item ->
            NavigationBarItem(selected = item.first == page || (page == 2 || SettingsDestination.forPage(page) != null) && item.first == 3, onClick = { select(item.first) }, icon = { Icon(item.third, item.second) }, label = { Text(item.second, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center) },
                colors = NavigationBarItemDefaults.colors(indicatorColor = scheme.primaryContainer, selectedIconColor = scheme.onPrimaryContainer, selectedTextColor = scheme.onSurface, unselectedIconColor = scheme.onSurfaceVariant, unselectedTextColor = scheme.onSurfaceVariant))
        }
    }
}

@Composable
private fun TonalCard(onClick: (() -> Unit)? = null, selected: Boolean = false, padding: Dp = 14.dp, content: @Composable ColumnScope.() -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val modern = LocalModernUi.current
    val shape = RoundedCornerShape(if (modern) 22.dp else 24.dp)
    val container = if (selected) scheme.secondaryContainer else scheme.surfaceContainerLow
    val layout: @Composable () -> Unit = { Column(Modifier.fillMaxWidth().padding(if (modern) padding + 4.dp else padding), verticalArrangement = Arrangement.spacedBy(6.dp), content = content) }
    val colors = CardDefaults.cardColors(containerColor = container, contentColor = if (selected) scheme.onSecondaryContainer else scheme.onSurface)
    if (onClick != null) Card(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = shape, colors = colors) { layout() }
    else Card(Modifier.fillMaxWidth(), shape = shape, colors = colors) { layout() }
}

private val LocalModernUi = compositionLocalOf { false }

@Composable
private fun ActionButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, emphasized: Boolean = false, compact: Boolean = false, content: @Composable RowScope.() -> Unit) {
    val padding = PaddingValues(horizontal = if (compact) 8.dp else 14.dp, vertical = 10.dp)
    if (emphasized) Button(onClick, modifier.heightIn(min = 52.dp), enabled = enabled, contentPadding = padding, content = content)
    else FilledTonalButton(onClick, modifier.heightIn(min = 52.dp), enabled = enabled, contentPadding = padding, content = content)
}

@Composable
private fun Caption(label: String) { Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = 1.sp) }

@Composable
private fun Metric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun bytes(value: Long): String = when { value >= 1073741824 -> "%.1f ГБ".format(value / 1073741824.0); value >= 1048576 -> "%.1f МБ".format(value / 1048576.0); value >= 1024 -> "%.1f КБ".format(value / 1024.0); else -> "$value Б" }

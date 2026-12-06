package dev.clustix.aurora.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clustix.aurora.data.Preferences
import dev.clustix.aurora.data.refreshIntervals
import dev.clustix.aurora.data.GithubUpdates

@Composable
internal fun SubscriptionRefreshSettings(prefs: Preferences, model: MainViewModel) {
    Text("Автообновление подписок", style = MaterialTheme.typography.titleMedium)
    var expanded by remember { mutableStateOf(false) }
    Box {
        FilledTonalButton({ expanded = true }, Modifier.fillMaxWidth()) { Text(if (prefs.refreshHours == 0) "Отключено" else "Интервал: ${ruCount(prefs.refreshHours, "час", "часа", "часов")}") }
        DropdownMenu(expanded, { expanded = false }) { refreshIntervals.forEach { hours -> DropdownMenuItem(text = { Text(if (hours == 0) "Отключено" else ruCount(hours, "час", "часа", "часов")) }, onClick = { model.refreshHours(hours); expanded = false }) } }
    }
    Text("Android запускает обновления при наличии сети; точное время зависит от системы.", style = MaterialTheme.typography.bodySmall)
}

@Composable
internal fun BackupSettings(exportSettings: () -> Unit, exportProgress: () -> Unit, importBackup: () -> Unit) {
    Text("Копии сохраняются локально в JSON. Подписки, ключи и файл фона не включаются.", style = MaterialTheme.typography.bodyMedium)
    FilledTonalButton(exportSettings, Modifier.fillMaxWidth()) { Text("Экспорт настроек") }
    FilledTonalButton(exportProgress, Modifier.fillMaxWidth()) { Text("Резервная копия прогресса") }
    OutlinedButton(importBackup, Modifier.fillMaxWidth()) { Text("Импорт резервной копии") }
    Text("Настройки заменяются, а прогресс объединяется без повторного начисления. Для восстановления настроек отключите VPN.", style = MaterialTheme.typography.bodySmall)
}

@Composable
internal fun UpdateSettings(model: MainViewModel) {
    val release by model.release.collectAsStateWithLifecycle()
    val checking by model.checkingRelease.collectAsStateWithLifecycle()
    val uri = LocalUriHandler.current
    Text("Текущая версия ${GithubUpdates.currentVersion}", style = MaterialTheme.typography.titleMedium)
    Button(model::checkUpdate, Modifier.fillMaxWidth(), enabled = !checking) { Text(if (checking) "Проверяем…" else "Проверить обновления") }
    release?.let { info ->
        Text(if (info.newer) "Доступна версия ${info.tag}" else "Новых версий нет · ${info.tag}")
        if (info.newer) OutlinedButton({ uri.openUri(info.page) }, Modifier.fillMaxWidth()) { Text("Открыть релиз GitHub") }
    }
}

@Composable
internal fun AboutSettings() {
    val uri = LocalUriHandler.current
    Text("Версия ${GithubUpdates.currentVersion}", style = MaterialTheme.typography.titleMedium)
    Text("Создатель: clustix", style = MaterialTheme.typography.bodyMedium)
    FilledTonalButton({ uri.openUri(GithubUpdates.repositoryUrl) }, Modifier.fillMaxWidth()) { Text("Репозиторий GitHub") }
}

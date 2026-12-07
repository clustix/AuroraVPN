package dev.clustix.aurora.ui

import android.content.Intent
import android.net.VpnService
import android.provider.Settings
import android.Manifest
import android.os.Build
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.clustix.aurora.data.Preferences
import dev.clustix.aurora.vpn.AuroraVpnService
import dev.clustix.aurora.vpn.TunnelRuntime
import dev.clustix.aurora.vpn.hasUsageAccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
private fun AppChoiceRow(pkg: String, label: String, checked: Boolean, enabled: Boolean, change: () -> Unit) {
    val context = LocalContext.current
    val pixels = with(LocalDensity.current) { 44.dp.roundToPx().coerceIn(44, 256) }
    val image by produceState<ImageBitmap?>(null, pkg, pixels) {
        value = withContext(Dispatchers.IO) { runCatching { context.packageManager.getApplicationIcon(pkg).toBitmap(pixels, pixels).asImageBitmap() }.getOrNull() }
    }
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    Surface(modifier = Modifier.fillMaxWidth(), shape = shape, color = scheme.surfaceContainer, border = BorderStroke(1.dp, if (checked) scheme.primary else Color.Transparent)) {
        Row(Modifier.fillMaxWidth().toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = { change() }).padding(horizontal = 10.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                if (image != null) Image(requireNotNull(image), null, Modifier.fillMaxSize())
                else Surface(shape = RoundedCornerShape(10.dp), color = scheme.surfaceContainerHighest) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(label.take(1), style = MaterialTheme.typography.titleLarge) } }
            }
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(pkg, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun ConnectionSettings(prefs: Preferences, model: MainViewModel, active: Boolean, openSite: (String) -> Unit) {
    val context = LocalContext.current
    val apps = remember { context.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        .map { it.activityInfo.packageName to it.loadLabel(context.packageManager).toString() }.filter { it.first != context.packageName }.distinctBy { it.first }.sortedBy { it.second.lowercase() } }
    var showSplit by remember { mutableStateOf(false) }
    var showAuto by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf("") }
    var siteInput by remember { mutableStateOf("") }
    val monitoring by TunnelRuntime.autoMonitoring.collectAsState()
    fun startMonitor() {
        if (!hasUsageAccess(context) || VpnService.prepare(context) != null) return
        runCatching { ContextCompat.startForegroundService(context, Intent(context, AuroraVpnService::class.java).setAction(AuroraVpnService.ACTION_MONITOR)) }
            .onFailure { model.message.value = "Не удалось включить автоподключение" }
    }
    val vpnPermission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { if (it.resultCode == android.app.Activity.RESULT_OK) startMonitor() }
    fun prepareVpn() { val request = VpnService.prepare(context); if (request != null) vpnPermission.launch(request) else startMonitor() }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) prepareVpn() else model.message.value = "Для автоподключения разрешите уведомления Aurora VPN"
    }
    fun checkNotification() {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        else prepareVpn()
    }
    val usagePermission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (hasUsageAccess(context)) checkNotification() else model.message.value = "Разрешите Aurora VPN доступ к статистике использования приложений"
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Подключение", style = MaterialTheme.typography.titleLarge)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("Smart Connect", style = MaterialTheme.typography.titleMedium); Text("Выбор быстрого TCP-сервера перед подключением (до 12 секунд).", style = MaterialTheme.typography.bodySmall) }
                Switch(prefs.smartConnect, model::smartConnect, enabled = !active)
            }
            HorizontalDivider()
            Text("Split Tunneling", style = MaterialTheme.typography.titleMedium)
            listOf("all" to "Все приложения", "only" to "Только выбранные", "except" to "Все, кроме выбранных").forEach { (mode, label) ->
                Row(verticalAlignment = Alignment.CenterVertically) { RadioButton(prefs.splitMode == mode, { model.splitMode(mode) }, enabled = !active); Text(label) }
            }
            FilledTonalButton({ filter = ""; showSplit = true }, enabled = !active && prefs.splitMode != "all", modifier = Modifier.fillMaxWidth()) { Text("Выбрать приложения · ${prefs.splitApps.size}") }
            Text("Изменения применяются при следующем подключении.", style = MaterialTheme.typography.bodySmall)
            HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Автоподключение", style = MaterialTheme.typography.titleMedium)
                    Text(if (monitoring) "Ожидание выбранных приложений" else "Выключено", color = if (monitoring) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                }
                Switch(monitoring, { enabled ->
                    if (!enabled) context.startService(Intent(context, AuroraVpnService::class.java).setAction(AuroraVpnService.ACTION_STOP_MONITOR))
                    else if (!hasUsageAccess(context)) usagePermission.launch(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                    else checkNotification()
                }, enabled = monitoring || prefs.autoApps.isNotEmpty())
            }
            Text("VPN подключится при открытии выбранного приложения обычным способом. Нужен доступ к статистике использования; названия открытых приложений не сохраняются. Пока режим активен, отображается уведомление. Начальный трафик может пройти до запуска VPN.", style = MaterialTheme.typography.bodySmall)
            FilledTonalButton({ filter = ""; showAuto = true }, modifier = Modifier.fillMaxWidth()) { Text("Выбрать приложения · ${prefs.autoApps.size}") }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Отключать после выхода", style = MaterialTheme.typography.titleMedium)
                    Text("Через 3 секунды вне выбранных приложений. Вручную подключённый VPN останется активным.", style = MaterialTheme.typography.bodySmall)
                }
                Switch(prefs.autoDisconnectOnExit, model::autoDisconnectOnExit)
            }
            HorizontalDivider()
            Text("Сайты с VPN", style = MaterialTheme.typography.titleMedium)
            Text("Добавьте домен и нажмите «Открыть». Aurora подключит VPN перед запуском браузера. Адреса страниц в сторонних браузерах не отслеживаются.", style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(siteInput, { siteInput = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Домен сайта") }, placeholder = { Text("example.org") }, singleLine = true)
            FilledTonalButton({ model.addSite(siteInput); if (dev.clustix.aurora.data.normalizeSite(siteInput) != null) siteInput = "" }, enabled = siteInput.isNotBlank() && prefs.autoSites.size < 100, modifier = Modifier.fillMaxWidth()) { Text("Добавить сайт") }
            prefs.autoSites.sorted().forEach { domain ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(domain, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    TextButton({ openSite(domain) }) { Text("Открыть") }
                    TextButton({ model.removeSite(domain) }) { Text("Удалить") }
                }
            }
        }
    }
    if (showSplit || showAuto) AlertDialog(onDismissRequest = { showSplit = false; showAuto = false }, title = { Text(if (showSplit) "Раздельный туннель" else "Автоподключение VPN") }, text = {
        Column {
            OutlinedTextField(filter, { filter = it }, label = { Text("Поиск") }, singleLine = true)
            Spacer(Modifier.height(8.dp))
            androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                val filtered = apps.filter { it.second.contains(filter, true) || it.first.contains(filter, true) }
                items(filtered.size, key = { filtered[it].first }) { i ->
                    val (pkg, label) = filtered[i]
                    val selected = pkg in if (showSplit) prefs.splitApps else prefs.autoApps
                    AppChoiceRow(pkg, label, selected, !showSplit || !active) { if (showSplit) model.splitApp(pkg) else model.autoApp(pkg) }
                }
            }
        }
    }, confirmButton = { TextButton({ showSplit = false; showAuto = false }) { Text("Готово") } })
}

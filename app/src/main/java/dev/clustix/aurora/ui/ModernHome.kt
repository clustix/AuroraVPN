package dev.clustix.aurora.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clustix.aurora.R
import dev.clustix.aurora.data.*

@Composable
internal fun ModernHome(status: TunnelStatus, traffic: Traffic, selected: Server?, usage: UsageStatistics, onToggle: () -> Unit, onServers: () -> Unit, onProgress: () -> Unit, onLogs: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val connected = status == TunnelStatus.Connected
    val active = status in listOf(TunnelStatus.Connected, TunnelStatus.Connecting, TunnelStatus.Disconnecting)
    val phrase = AuroraPhrase(status, traffic.ping)
    val sprite = when { status == TunnelStatus.Error || (connected && (traffic.ping ?: 0) >= 200) -> R.drawable.mascot_detective; status == TunnelStatus.Connecting -> R.drawable.mascot_guide; connected -> R.drawable.mascot_awake; else -> R.drawable.mascot_sleep }
    Surface(onClick = onServers, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(50), color = scheme.surfaceContainerLow) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.LocationOn, null, tint = scheme.primary, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(selected?.name ?: "Выбрать сервер", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis); Icon(Icons.Rounded.KeyboardArrowRight, null)
        }
    }
    Text("Привет!", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Medium)
    Text(phrase, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ModernMetric("Загрузка", "${totalData(traffic.down)}/с", Icons.Rounded.KeyboardArrowDown, Modifier.weight(1f))
        ModernMetric("Отдача", "${totalData(traffic.up)}/с", Icons.Rounded.KeyboardArrowUp, Modifier.weight(1f))
    }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ModernMetric("Задержка", traffic.ping?.let { "$it мс" } ?: "—", Icons.Rounded.Info, Modifier.weight(1f))
        ModernMetric("Трафик сеанса", totalData(safeAdd(traffic.received, traffic.sent)), Icons.Rounded.DateRange, Modifier.weight(1f))
    }
    val fill = scheme.primaryContainer
    val second = scheme.tertiaryContainer
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Brush.linearGradient(listOf(fill, second))).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("СОЕДИНЕНИЕ", style = MaterialTheme.typography.labelSmall, color = scheme.onPrimaryContainer)
                Text(when(status) { TunnelStatus.Connected -> "VPN активен"; TunnelStatus.Connecting -> "Подключение"; TunnelStatus.Disconnecting -> "Отключение"; TunnelStatus.Error -> "Ошибка"; else -> "VPN отключён" }, style = MaterialTheme.typography.headlineSmall, color = scheme.onPrimaryContainer)
                Button(onToggle, enabled = status != TunnelStatus.Disconnecting, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) { Text(if (active) "Отключить" else "Подключить") }
            }
            AnimatedMascot(sprite, "Аврора", Modifier.weight(.62f).height(158.dp))
        }
    }
    Surface(onClick = onProgress, shape = RoundedCornerShape(22.dp), color = scheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.Star, null, tint = scheme.primary); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { Text("Аврора", style = MaterialTheme.typography.titleMedium); Text("Уровень дружбы ${usage.friendshipLevel}", style = MaterialTheme.typography.bodySmall) }; Icon(Icons.Rounded.KeyboardArrowRight, null) }
    }
    if (status == TunnelStatus.Error) OutlinedButton(onLogs, Modifier.fillMaxWidth()) { Text("Открыть диагностику") }
}

@Composable
private fun ModernMetric(title: String, value: String, icon: ImageVector, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    Surface(modifier.fillMaxHeight().heightIn(min = 112.dp), shape = RoundedCornerShape(22.dp), color = scheme.surfaceContainerLow) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, null, tint = scheme.primary, modifier = Modifier.size(20.dp))
            Text(title, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

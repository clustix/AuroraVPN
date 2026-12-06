package dev.clustix.aurora.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.clustix.aurora.data.Subscription
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun SubscriptionQuotaCard(sub: Subscription, nowSeconds: Long) {
    val scheme = MaterialTheme.colorScheme
    if (sub.url.startsWith("local:")) return
    val quota = sub.quota
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = scheme.surfaceContainerHigh, contentColor = scheme.onSurface) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            if (sub.deviceRegistration) Text("HWID · регистрация включена", style = MaterialTheme.typography.labelMedium, color = scheme.primary)
            if (quota == null) {
                Text("Провайдер не передал данные о трафике и сроке", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            } else {
                val days = quota.remainingDays(nowSeconds)
                val end = quota.expire
                val expiryText = when {
                    end == null -> "Срок не указан"
                    end == 0L -> "Без срока действия"
                    days == null -> "Срок не указан"
                    days == 0L -> "Срок истёк"
                    days == 1L -> "Осталось до суток"
                    else -> "До окончания: ${ruCount(days, "день", "дня", "дней") }"
                }
                Text(expiryText, style = MaterialTheme.typography.titleSmall, color = if (days == 0L) scheme.error else scheme.onSurface)
                if (end != null && end > 0) Text("До ${Instant.ofEpochSecond(end).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm", Locale.getDefault()))}", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                val used = quota.used
                val total = quota.total
                val usedText = if (used == null) when { total == null -> "Трафик не указан"; total == 0L -> "Безлимитный трафик · расход не указан"; else -> "Лимит ${totalData(total)} · расход не указан" }
                else (if (quota.completeUsage) "Использовано ${totalData(used)}" else "Учтено ${totalData(used)} (неполные данные)") + when { total == null -> ""; total == 0L -> " · безлимит"; else -> " из ${totalData(total)}" }
                Text(usedText, style = MaterialTheme.typography.bodyMedium)
                if (total != null && total > 0 && quota.fraction != null) {
                    val fraction by animateFloatAsState(quota.fraction!!, tween(500), label = "quota")
                    LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth(), color = if (fraction >= 1f) scheme.error else scheme.primary)
                    quota.remaining?.let { Text("Доступно ${totalData(it)}", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant) }
                }
                Text("По данным провайдера при последнем обновлении", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            }
        }
    }
}

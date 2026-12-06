package dev.clustix.aurora.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import dev.clustix.aurora.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ImportSheet(
    value: String, source: String, busy: Boolean, error: String?, onValue: (String) -> Unit,
    paste: () -> Unit, chooseFile: () -> Unit, scan: () -> Unit, submit: () -> Unit, dismiss: () -> Unit
) {
    val currentBusy by rememberUpdatedState(busy)
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { it != SheetValue.Hidden || !currentBusy })
    val scheme = MaterialTheme.colorScheme
    val loadedFile = value.length > 4096 || value.contains('\n')
    val isHapp = value.trimStart().startsWith("happ://", true)
    ModalBottomSheet(onDismissRequest = { if (!busy) dismiss() }, sheetState = state,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        containerColor = scheme.surfaceContainerLow, contentColor = scheme.onSurface,
        dragHandle = { BottomSheetDefaults.DragHandle(color = scheme.outline) }) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp).padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) { Text("Добавить", style = MaterialTheme.typography.headlineSmall); Text("Новый маршрут", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant) }
                AnimatedMascot(R.drawable.mascot_guide, "Аврора показывает на импорт", Modifier.size(82.dp))
            }
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = if (loadedFile) "Конфигурация" else value,
                    onValueChange = onValue, readOnly = loadedFile, enabled = !busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), singleLine = true,
                    placeholder = { Text("Вставьте ссылку", style = MaterialTheme.typography.bodyMedium, maxLines = 1) },
                    shape = RoundedCornerShape(18.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    visualTransformation = if (value.isNotEmpty() && !loadedFile) PasswordVisualTransformation() else VisualTransformation.None,
                    colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = scheme.surfaceContainer, focusedContainerColor = scheme.surfaceContainer)
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    ImportAction("Вставить из буфера", ImportSymbol.Clipboard, !busy, paste)
                    ImportAction("Выбрать файл", ImportSymbol.File, !busy, chooseFile)
                    ImportAction("Сканировать QR-код", ImportSymbol.Qr, !busy, scan)
                }
            }
            if (value.isNotBlank()) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(if (source.isNotBlank()) source else "Ссылка готова к импорту", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                TextButton(onClick = { onValue("") }, enabled = !busy) { Text("Очистить") }
            }
            Button(onClick = submit, enabled = value.isNotBlank() && !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(18.dp)) {
                if (busy) { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = LocalContentColor.current); Spacer(Modifier.width(10.dp)) }
                Text(if (busy) "Добавляем…" else "Добавить", style = MaterialTheme.typography.titleMedium)
            }
            if (isHapp && error == null) Surface(shape = RoundedCornerShape(16.dp), color = scheme.secondaryContainer, contentColor = scheme.onSecondaryContainer) {
                Text("Ссылка Happ распознана. Профили загружаются, если сервер разрешает доступ этому клиенту.", Modifier.fillMaxWidth().padding(12.dp), style = MaterialTheme.typography.bodySmall)
            }
            error?.let { detail ->
                Surface(shape = RoundedCornerShape(18.dp), color = scheme.errorContainer, contentColor = scheme.onErrorContainer) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Не удалось добавить", style = MaterialTheme.typography.titleMedium)
                        Text(detail, style = MaterialTheme.typography.bodySmall)
                        if (isHapp) Text("Если сервер требует регистрацию клиента, запросите обычную HTTPS-подписку или разрешённый экспорт профиля у провайдера.", style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (isHapp) FilledTonalButton(chooseFile, modifier = Modifier.fillMaxWidth(), enabled = !busy) { Text("Импорт файла профиля") }
            }
            Text("Ссылка подписки · VLESS · VMess · Shadowsocks · Trojan · Hysteria · WireGuard · JSON", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = dismiss, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Отмена", style = MaterialTheme.typography.titleMedium) }
        }
    }
}

private enum class ImportSymbol { Clipboard, File, Qr }

@Composable
private fun ImportAction(label: String, symbol: ImportSymbol, enabled: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    FilledTonalIconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(48.dp).semantics { contentDescription = label },
        shape = RoundedCornerShape(17.dp), colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = scheme.surfaceContainerHigh, contentColor = scheme.primary)) {
        val tint = LocalContentColor.current
        Canvas(Modifier.size(23.dp)) {
            val s = size.width / 24f
            val stroke = Stroke(width = 2f * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
            fun p(x: Float, y: Float) = Offset(x * s, y * s)
            when (symbol) {
                ImportSymbol.Clipboard -> {
                    drawRoundRect(tint, p(5f, 4f), Size(14f * s, 18f * s), CornerRadius(2f * s), style = stroke)
                    drawRoundRect(tint, p(9f, 2f), Size(6f * s, 5f * s), CornerRadius(1.3f * s), style = stroke)
                }
                ImportSymbol.File -> {
                    val path = Path().apply { moveTo(3f*s, 6f*s); lineTo(10f*s, 6f*s); lineTo(12f*s, 9f*s); lineTo(21f*s, 9f*s); lineTo(21f*s, 20f*s); lineTo(3f*s, 20f*s); close() }
                    drawPath(path, tint, style = stroke)
                }
                ImportSymbol.Qr -> {
                    listOf(p(2f,2f), p(16f,2f), p(2f,16f)).forEach { top ->
                        drawRect(tint, top, Size(6f*s,6f*s), style = Stroke(1.6f*s))
                        drawRect(tint, top + Offset(2.2f*s,2.2f*s), Size(1.6f*s,1.6f*s))
                    }
                    listOf(p(11f,3f),p(11f,8f),p(11f,12f),p(16f,12f),p(20f,16f),p(12f,19f),p(16f,20f)).forEach { drawRect(tint, it, Size(2.8f*s,2.8f*s)) }
                }
            }
        }
    }
}

package dev.clustix.aurora.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.clustix.aurora.LauncherIcons
import dev.clustix.aurora.data.Preferences

@Composable
internal fun AppearanceControls(prefs: Preferences, model: MainViewModel, chooseBackground: () -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Стиль интерфейса", style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(prefs.uiStyle != "modern", { model.uiStyle("material") }, { Text("Material 3") }, modifier = Modifier.weight(1f))
                FilterChip(prefs.uiStyle == "modern", { model.uiStyle("modern") }, { Text("Modern UI") }, modifier = Modifier.weight(1f))
            }
            Text("Тема", style = MaterialTheme.typography.titleMedium)
            listOf("system" to "Системная", "light" to "Светлая", "dark" to "Тёмная", "oled" to "OLED · чёрная").forEach { (id, label) ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(prefs.themeMode == id, { model.themeMode(id) }); Text(label)
                }
            }
            if (prefs.uiStyle == "modern") {
                Text("Фон приложения", style = MaterialTheme.typography.titleMedium)
                prefs.wallpaper?.let { AsyncImage(it, "Выбранный фон", Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(16.dp)), contentScale = ContentScale.Crop) }
                FilledTonalButton(chooseBackground, modifier = Modifier.fillMaxWidth()) { Text("Выбрать изображение") }
                if (prefs.wallpaper != null) TextButton({ model.wallpaper(null) }) { Text("Убрать изображение") }
                Text(if (prefs.themeMode == "oled") "OLED скрывает фон, сохраняя его для других тем." else "Фото хранится на устройстве. Поверх него — контрастные карточки.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
internal fun IconSettings(prefs: Preferences, model: MainViewModel) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("${LauncherIcons.choices.size} вариантов", style = MaterialTheme.typography.titleLarge)
            val columns = if (LocalDensity.current.fontScale > 1.25f) 2 else 3
            LauncherIcons.choices.chunked(columns).forEach { group ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    group.forEach { choice ->
                        Card(onClick = { model.launcherIcon(choice.id) }, modifier = Modifier.weight(1f).fillMaxHeight(), colors = CardDefaults.cardColors(containerColor = if (choice.id == prefs.launcherIcon) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)) {
                            Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Image(painterResource(choice.preview), choice.title, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(18.dp)), contentScale = ContentScale.Crop)
                                Text(choice.title, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, minLines = 2)
                                Text(if (choice.id == prefs.launcherIcon) "✓" else " ", color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    repeat(columns - group.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Text("Android Launcher может обновить значок с небольшой задержкой.", style = MaterialTheme.typography.bodySmall)
        }
    }
}

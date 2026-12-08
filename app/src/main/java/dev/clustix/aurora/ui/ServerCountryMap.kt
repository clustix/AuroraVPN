package dev.clustix.aurora.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import dev.clustix.aurora.data.Server
import java.util.Locale
import org.json.JSONArray

internal data class MapCountry(val code: String, val longitude: Float, val latitude: Float) {
    val name: String get() = Locale("", code).getDisplayCountry(Locale("ru"))
}

internal val mapCountries = listOf(
    MapCountry("US", -98f, 39f), MapCountry("CA", -106f, 56f), MapCountry("MX", -102f, 23f), MapCountry("BR", -52f, -11f), MapCountry("AR", -64f, -35f), MapCountry("CL", -71f, -30f), MapCountry("CO", -74f, 4f), MapCountry("PE", -75f, -9f),
    MapCountry("GB", -3f, 54f), MapCountry("IE", -8f, 53f), MapCountry("FR", 2f, 46f), MapCountry("DE", 10f, 51f), MapCountry("NL", 5f, 52f), MapCountry("BE", 4f, 50f), MapCountry("CH", 8f, 47f), MapCountry("AT", 14f, 47f), MapCountry("IT", 12f, 42f), MapCountry("ES", -4f, 40f), MapCountry("PT", -8f, 39f), MapCountry("PL", 19f, 52f), MapCountry("CZ", 15f, 50f), MapCountry("SE", 16f, 62f), MapCountry("NO", 10f, 63f), MapCountry("FI", 26f, 64f), MapCountry("DK", 10f, 56f), MapCountry("IS", -19f, 65f), MapCountry("EE", 26f, 59f), MapCountry("LV", 25f, 57f), MapCountry("LT", 24f, 55f), MapCountry("UA", 31f, 49f), MapCountry("RO", 25f, 46f), MapCountry("BG", 25f, 43f), MapCountry("GR", 23f, 39f), MapCountry("HU", 19f, 47f), MapCountry("RS", 21f, 44f), MapCountry("SK", 19f, 49f), MapCountry("BY", 28f, 54f), MapCountry("MD", 29f, 47f),
    MapCountry("RU", 92f, 61f), MapCountry("TR", 35f, 39f), MapCountry("GE", 43f, 42f), MapCountry("AM", 45f, 40f), MapCountry("AZ", 48f, 40f), MapCountry("KZ", 68f, 48f), MapCountry("UZ", 64f, 41f), MapCountry("IL", 35f, 31f), MapCountry("AE", 54f, 24f), MapCountry("SA", 45f, 24f), MapCountry("IR", 53f, 32f), MapCountry("IN", 79f, 22f), MapCountry("PK", 70f, 30f), MapCountry("CN", 104f, 35f), MapCountry("HK", 114f, 22f), MapCountry("TW", 121f, 24f), MapCountry("JP", 138f, 37f), MapCountry("KR", 128f, 36f), MapCountry("SG", 104f, 1f), MapCountry("MY", 102f, 4f), MapCountry("TH", 101f, 15f), MapCountry("VN", 108f, 16f), MapCountry("ID", 117f, -4f), MapCountry("PH", 122f, 13f), MapCountry("AU", 134f, -25f), MapCountry("NZ", 174f, -41f), MapCountry("ZA", 25f, -29f), MapCountry("EG", 30f, 26f), MapCountry("MA", -7f, 32f), MapCountry("NG", 8f, 10f), MapCountry("KE", 38f, 0f)
)

private val countryPatterns by lazy {
    Locale.getISOCountries().flatMap { code ->
        val locale = Locale("", code)
        listOf(locale.getDisplayCountry(Locale.ENGLISH), locale.getDisplayCountry(Locale("ru"))).distinct().filter { it.length > 2 }.map { code to it.lowercase(Locale.ROOT) }
    }.sortedByDescending { it.second.length }.map { (code, name) -> code to Regex("(?<![\\p{L}])${Regex.escape(name)}(?![\\p{L}])") }
}

internal fun countryCode(name: String): String? {
    val points = name.codePoints().toArray()
    for (i in 0 until (points.size - 1).coerceAtLeast(0)) {
        if (points[i] in 0x1F1E6..0x1F1FF && points[i+1] in 0x1F1E6..0x1F1FF) {
            val code = "${('A'.code + points[i] - 0x1F1E6).toChar()}${('A'.code + points[i+1] - 0x1F1E6).toChar()}"
            if (code in Locale.getISOCountries()) return code
        }
    }
    val lower = name.lowercase(Locale.ROOT)
    return countryPatterns.firstOrNull { (_, pattern) -> pattern.containsMatchIn(lower) }?.first
}

private data class CountryOutline(val code: String, val center: MapCountry, val rings: List<List<Offset>>)

private fun readMap(context: android.content.Context): List<CountryOutline> {
    val data = JSONArray(context.assets.open("world-map.json").bufferedReader().use { it.readText() })
    return List(data.length()) { index ->
        val item = data.getJSONObject(index)
        val code = item.optString("code")
        val center = item.getJSONArray("center")
        val polygons = item.getJSONArray("polygons")
        val rings = buildList {
            for (p in 0 until polygons.length()) {
                val polygon = polygons.getJSONArray(p)
                for (r in 0 until polygon.length()) {
                    val ring = polygon.getJSONArray(r)
                    add(List(ring.length()) { i -> val point = ring.getJSONArray(i); Offset(point.getDouble(0).toFloat(), point.getDouble(1).toFloat()) })
                }
            }
        }
        CountryOutline(code, MapCountry(code, center.getDouble(0).toFloat(), center.getDouble(1).toFloat()), rings)
    }
}

@Volatile private var outlineCache: List<CountryOutline>? = null

private fun CountryOutline.contains(point: Offset): Boolean {
    var inside = false
    for (ring in rings) {
        var j = ring.lastIndex
        for (i in ring.indices) {
            val a = ring[i]; val b = ring[j]
            if ((a.y > point.y) != (b.y > point.y) && point.x < (b.x - a.x) * (point.y - a.y) / (b.y - a.y) + a.x) inside = !inside
            j = i
        }
    }
    return inside
}

@Composable
internal fun ServerCountryMap(servers: List<Server>, selectedId: String?, selectServer: (String) -> Unit) {
    val groups by produceState(emptyMap<String?, List<Server>>(), servers) { value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { servers.groupBy { countryCode(it.name) } } }
    var selected by rememberSaveable { mutableStateOf<String?>(servers.firstOrNull { it.id == selectedId }?.let { countryCode(it.name) }) }
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val outlines by produceState(outlineCache.orEmpty(), context) { value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { outlineCache ?: runCatching { readMap(context) }.getOrDefault(emptyList()).also { if (it.isNotEmpty()) outlineCache = it } } }
    val marks = remember(outlines, groups) { groups.keys.filterNotNull().mapNotNull { code -> mapCountries.firstOrNull { it.code == code } ?: outlines.firstOrNull { it.code == code }?.center } }
    val ocean = lerp(scheme.surfaceContainerLowest, scheme.primaryContainer, .22f)
    val land = lerp(scheme.surfaceContainerHighest, scheme.primaryContainer, .18f)
    val available = lerp(scheme.primaryContainer, scheme.primary, .36f)
    fun project(lon: Float, lat: Float, w: Float, h: Float) = Offset((lon + 180f) / 360f * w, (85f - lat) / 145f * h)
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("${ruCount(groups.keys.count { it != null }, "страна", "страны", "стран")} · ${ruCount(servers.size, "профиль", "профиля", "профилей")}", style = MaterialTheme.typography.labelMedium, color = scheme.primary)
            Box(Modifier.fillMaxWidth().aspectRatio(2.35f).clip(RoundedCornerShape(16.dp)).background(ocean).pointerInput(marks, outlines, groups) { detectTapGestures { tap ->
                val w = size.width.toFloat(); val h = size.height.toFloat()
                val nearest = marks.minByOrNull { (project(it.longitude, it.latitude, w, h) - tap).getDistance() }
                if (nearest != null && (project(nearest.longitude, nearest.latitude, w, h) - tap).getDistance() < 16.dp.toPx()) selected = nearest.code
                else outlines.firstOrNull { it.code in groups && it.contains(Offset(tap.x / w * 360f - 180f, 85f - tap.y / h * 145f)) }?.let { selected = it.code }
            } }.drawWithCache {
                val paths = outlines.associate { country -> country.code to Path().apply {
                    fillType = PathFillType.EvenOdd
                    country.rings.forEach { ring -> ring.forEachIndexed { i, point -> val p = project(point.x, point.y, size.width, size.height); if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }; close() }
                } }
                val landPath = Path().apply { fillType = PathFillType.EvenOdd; paths.values.forEach { addPath(it) } }
                val availablePath = Path().apply { fillType = PathFillType.EvenOdd; paths.filterKeys { it in groups }.values.forEach { addPath(it) } }
                val stroke = Stroke(.45.dp.toPx())
                onDrawBehind {
                for (lon in -150..150 step 30) { val x = project(lon.toFloat(), 0f, size.width, size.height).x; drawLine(scheme.primary.copy(alpha = .08f), Offset(x, 0f), Offset(x, size.height), .5.dp.toPx()) }
                for (lat in -30..60 step 30) { val y = project(0f, lat.toFloat(), size.width, size.height).y; drawLine(scheme.primary.copy(alpha = .08f), Offset(0f, y), Offset(size.width, y), .5.dp.toPx()) }
                drawPath(landPath, land)
                drawPath(availablePath, available)
                paths[selected]?.let { drawPath(it, scheme.primary) }
                drawPath(landPath, ocean.copy(alpha = .85f), style = stroke)
                marks.sortedBy { it.code == selected }.forEach { country ->
                    val p = project(country.longitude, country.latitude, size.width, size.height)
                    val picked = country.code == selected
                    drawCircle(scheme.primary.copy(alpha = if (picked) .35f else .18f), (if (picked) 11 else 7).dp.toPx(), p)
                    drawCircle(ocean, (if (picked) 6f else 4.5f).dp.toPx(), p)
                    drawCircle(scheme.primary, (if (picked) 4.5f else 3f).dp.toPx(), p)
                }
                }
            })
            if (outlines.isEmpty()) Text("Карта загружается…", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(available)); Text("Есть профили", style = MaterialTheme.typography.labelSmall)
                Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(scheme.primary)); Text("Выбрано", style = MaterialTheme.typography.labelSmall)
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                groups.keys.filterNotNull().sorted().forEach { code -> FilterChip(selected == code, { selected = code }, { Text("${Locale("", code).getDisplayCountry(Locale("ru"))} · ${groups[code]?.size}") }) }
                if (null in groups) FilterChip(selected == "unknown", { selected = "unknown" }, { Text("Не указано · ${groups[null]?.size}") })
            }
            val current = if (selected == "unknown") groups[null] else groups[selected]
            var visible by rememberSaveable(selected) { mutableIntStateOf(12) }
            if (selected != null) current.orEmpty().take(visible).forEach { server ->
                FilledTonalButton({ selectServer(server.id) }, Modifier.fillMaxWidth()) { Text(if (server.id == selectedId) "✓ ${server.name}" else server.name) }
            }
            if (selected != null && current.orEmpty().size > visible) TextButton({ visible += 12 }, Modifier.fillMaxWidth()) { Text("Показать ещё") }
            Text("Страны определяются по названиям и флагам профилей. Карта работает офлайн; доступность серверов не проверяется.", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
    }
}

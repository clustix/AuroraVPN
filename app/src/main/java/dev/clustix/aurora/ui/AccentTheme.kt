package dev.clustix.aurora.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

internal data class AccentOption(val id: String, val label: String, val color: Color)

internal val auroraAccents = listOf(
    AccentOption("mint", "Мятный", Color(0xFF8FFFE6)),
    AccentOption("lilac", "Лавандовый", Color(0xFFD5CAFF)),
    AccentOption("sky", "Голубой", Color(0xFFA3D8FF)),
    AccentOption("rose", "Розовый", Color(0xFFFFB8D7)),
    AccentOption("amber", "Янтарный", Color(0xFFFFD18B)),
    AccentOption("silver", "Серебряный", Color(0xFFE0E7F5)),
    AccentOption("sakura", "Sakura", Color(0xFFFF91B8)), AccentOption("cyberpunk", "Cyberpunk", Color(0xFFF2FF68)),
    AccentOption("midnight", "Midnight", Color(0xFF9B9DFF)), AccentOption("lavender", "Lavender", Color(0xFFC9A3F7)),
    AccentOption("ocean", "Ocean", Color(0xFF55D9FC)), AccentOption("sunset", "Sunset", Color(0xFFFFA378))
)

internal fun oledScheme(scheme: ColorScheme): ColorScheme = scheme.copy(background = Color.Black, surface = Color.Black, surfaceDim = Color.Black, surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF101010), surfaceContainer = Color(0xFF161616), surfaceContainerHigh = Color(0xFF202020), surfaceContainerHighest = Color(0xFF292929), onBackground = Color.White, onSurface = Color.White)

internal fun modernScheme(scheme: ColorScheme, dark: Boolean): ColorScheme = if (dark) scheme.copy(background = Color(0xFF111114), surface = Color(0xFF17171B), surfaceContainerLow = Color(0xFF202025), surfaceContainer = Color(0xFF25252A), surfaceContainerHigh = Color(0xFF2D2D32), surfaceContainerHighest = Color(0xFF37373C), onBackground = Color(0xFFF4F3F5), onSurface = Color(0xFFF4F3F5), onSurfaceVariant = Color(0xFFC4C2C8)) else scheme.copy(background = Color(0xFFF0EFF1), surface = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color(0xFFFAF9FA), surfaceContainerHigh = Color(0xFFF8F7F9), surfaceContainerHighest = Color(0xFFE8E6E9), onBackground = Color(0xFF242327), onSurface = Color(0xFF242327), onSurfaceVariant = Color(0xFF69666E))

internal fun contrastInk(color: Color): Color = if (color.luminance() > .179f) Color.Black else Color.White

internal fun accentScheme(system: ColorScheme, accent: AccentOption, dark: Boolean): ColorScheme {
    if (accent.id == "system") return system
    val seed = accent.color
    val primary = if (dark) seed else lerp(seed, Color.Black, .62f)
    val primaryContainer = if (dark) lerp(Color(0xFF171A1D), seed, .30f) else lerp(Color.White, seed, .76f)
    val secondary = if (dark) lerp(seed, Color(0xFFDADCE0), .42f) else lerp(primary, Color(0xFF484D52), .42f)
    val secondaryContainer = if (dark) lerp(Color(0xFF24272A), seed, .15f) else lerp(Color(0xFFE5E7EA), seed, .32f)
    val tertiary = if (dark) lerp(seed, Color(0xFFE9D9F3), .48f) else lerp(primary, Color(0xFF654B68), .48f)
    val tertiaryContainer = if (dark) lerp(Color(0xFF27232C), tertiary, .22f) else lerp(Color(0xFFF4EAF6), seed, .20f)
    val surface = if (dark) lerp(Color(0xFF111316), seed, .025f) else lerp(Color(0xFFF9F9FA), seed, .045f)
    val surfaceLow = if (dark) lerp(Color(0xFF1B1D20), seed, .035f) else lerp(Color(0xFFF1F2F4), seed, .06f)
    val surfaceContainer = if (dark) lerp(Color(0xFF212326), seed, .05f) else lerp(Color(0xFFEbedf0), seed, .08f)
    val surfaceHigh = if (dark) lerp(Color(0xFF2A2D30), seed, .06f) else lerp(Color(0xFFE5E7EA), seed, .12f)
    val surfaceHighest = if (dark) lerp(Color(0xFF34373A), seed, .07f) else lerp(Color(0xFFDFE1E5), seed, .16f)
    val onSurface = if (dark) Color(0xFFF0F1F2) else Color(0xFF17191C)
    val onVariant = if (dark) Color(0xFFC6C9CD) else Color(0xFF484C51)
    return system.copy(
        primary = primary, onPrimary = contrastInk(primary), primaryContainer = primaryContainer, onPrimaryContainer = contrastInk(primaryContainer),
        secondary = secondary, onSecondary = contrastInk(secondary), secondaryContainer = secondaryContainer, onSecondaryContainer = contrastInk(secondaryContainer),
        tertiary = tertiary, onTertiary = contrastInk(tertiary), tertiaryContainer = tertiaryContainer, onTertiaryContainer = contrastInk(tertiaryContainer),
        background = surface, onBackground = onSurface, surface = surface, onSurface = onSurface,
        surfaceVariant = surfaceHighest, onSurfaceVariant = onVariant,
        surfaceContainerLowest = if (dark) Color(0xFF0C0E10) else Color.White,
        surfaceContainerLow = surfaceLow, surfaceContainer = surfaceContainer, surfaceContainerHigh = surfaceHigh, surfaceContainerHighest = surfaceHighest,
        surfaceDim = if (dark) surface else surfaceHighest, surfaceBright = if (dark) surfaceHighest else surface,
        outline = if (dark) Color(0xFF969BA1) else Color(0xFF74797E), outlineVariant = if (dark) Color(0xFF42474C) else Color(0xFFC5C8CD),
        surfaceTint = primary, inverseSurface = onSurface, inverseOnSurface = surface, inversePrimary = if (dark) lerp(seed, Color.Black, .62f) else seed
    )
}

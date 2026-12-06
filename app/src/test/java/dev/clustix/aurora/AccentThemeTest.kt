package dev.clustix.aurora

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import dev.clustix.aurora.ui.AccentOption
import dev.clustix.aurora.ui.accentScheme
import dev.clustix.aurora.ui.auroraAccents
import dev.clustix.aurora.ui.oledScheme
import org.junit.Assert.*
import org.junit.Test

class AccentThemeTest {
    @Test fun eachAccentHasReadableRolesInBothModes() {
        fun contrast(a: Color, b: Color): Float = (maxOf(a.luminance(), b.luminance()) + .05f) / (minOf(a.luminance(), b.luminance()) + .05f)
        for (dark in listOf(false, true)) for (accent in auroraAccents) {
            val s = accentScheme(if (dark) darkColorScheme() else lightColorScheme(), accent, dark)
            for ((fg, bg) in listOf(s.onPrimary to s.primary, s.onPrimaryContainer to s.primaryContainer, s.onSecondaryContainer to s.secondaryContainer, s.onSurface to s.surface, s.onSurfaceVariant to s.surfaceContainerHigh)) {
                assertTrue("${accent.id} dark=$dark contrast=${contrast(fg, bg)}", contrast(fg, bg) >= 4.5f)
            }
        }
    }
    @Test fun systemAccentLeavesDynamicPaletteUnchanged() {
        val system = darkColorScheme()
        assertSame(system, accentScheme(system, AccentOption("system", "Системный", system.primary), true))
    }
    @Test fun oledHasBlackCanvasAndKeepsAccent() {
        val original = accentScheme(darkColorScheme(), auroraAccents.first(), true)
        val oled = oledScheme(original)
        assertEquals(Color.Black, oled.background)
        assertEquals(Color.Black, oled.surface)
        assertEquals(Color.White, oled.onBackground)
        assertEquals(original.primary, oled.primary)
    }
}

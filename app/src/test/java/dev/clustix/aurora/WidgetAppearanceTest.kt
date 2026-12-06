package dev.clustix.aurora

import dev.clustix.aurora.ui.auroraAccents
import dev.clustix.aurora.ui.blinkFrames
import dev.clustix.aurora.ui.costumeSprite
import org.junit.Assert.*
import org.junit.Test

class WidgetAppearanceTest {
    @Test fun everyAccentHasDifferentWidgetBackground() {
        val backgrounds = (auroraAccents.map { it.id } + "system").map(AuroraWidgets::backgroundFor)
        assertEquals(backgrounds.size, backgrounds.distinct().size)
        assertEquals(R.drawable.widget_bg_mint, AuroraWidgets.backgroundFor("unknown"))
    }
    @Test fun widgetAwakePoseBlinksForEachCostume() {
        listOf("default", "starlight", "cozy", "cyber", "blossom", "holiday").forEach { costume ->
            val awake = costumeSprite(costume, R.drawable.mascot_awake)
            val frame = requireNotNull(blinkFrames(awake))
            assertNotEquals(frame.open, frame.closed)
            assertNull(blinkFrames(costumeSprite(costume, R.drawable.mascot_sleep)))
        }
    }
}

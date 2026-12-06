package dev.clustix.aurora

import dev.clustix.aurora.ui.blinkFrames
import dev.clustix.aurora.ui.costumeSprite
import org.junit.Assert.*
import org.junit.Test

class MascotFramesTest {
    @Test fun allAwakePosesHaveDistinctBlinkFrames() {
        val poses = listOf(R.drawable.mascot_awake, R.drawable.mascot_guide, R.drawable.mascot_detective, R.drawable.mascot_settings, R.drawable.mascot_trophy)
        for (pose in poses) {
            val frames = requireNotNull(blinkFrames(pose))
            assertNotEquals(frames.open, frames.closed)
        }
        assertEquals(R.drawable.mascot_trophy_open, blinkFrames(R.drawable.mascot_trophy)?.open)
        assertNull(blinkFrames(R.drawable.mascot_sleep))
    }
    @Test fun costumesCoverEveryPoseAndOnlyAwakePosesBlink() {
        val awake = listOf(R.drawable.mascot_awake, R.drawable.mascot_guide, R.drawable.mascot_detective, R.drawable.mascot_settings, R.drawable.mascot_trophy)
        for (costume in listOf("starlight", "cozy", "cyber", "blossom", "holiday")) {
            val poses = awake.map { costumeSprite(costume, it) }
            assertEquals(awake.size, poses.distinct().size)
            assertTrue(poses.zip(awake).all { (variant, original) -> variant != original })
            assertTrue(poses.all { blinkFrames(it) != null })
            assertNull(blinkFrames(costumeSprite(costume, R.drawable.mascot_sleep)))
        }
        assertEquals(awake, awake.map { costumeSprite("default", it) })
    }
}

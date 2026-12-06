package dev.clustix.aurora.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import dev.clustix.aurora.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.random.Random

internal val LocalMascotGreeting = staticCompositionLocalOf<() -> Unit> { {} }
internal val LocalMascotCostume = compositionLocalOf { "default" }

internal data class BlinkFrames(@DrawableRes val open: Int, @DrawableRes val closed: Int)

private data class CostumeSprites(val awake: BlinkFrames, @DrawableRes val sleep: Int, val guide: BlinkFrames, val detective: BlinkFrames, val settings: BlinkFrames, val trophy: BlinkFrames) {
    val frames get() = listOf(awake, guide, detective, settings, trophy)
    fun pose(@DrawableRes image: Int): Int = when (image) {
        R.drawable.mascot_awake -> awake.open
        R.drawable.mascot_sleep -> sleep
        R.drawable.mascot_guide -> guide.open
        R.drawable.mascot_detective -> detective.open
        R.drawable.mascot_settings -> settings.open
        R.drawable.mascot_trophy, R.drawable.mascot_trophy_open -> trophy.open
        else -> image
    }
}

private val newCostumes = mapOf(
    "cyber" to CostumeSprites(BlinkFrames(R.drawable.mascot_cyber_awake, R.drawable.mascot_cyber_awake_blink), R.drawable.mascot_cyber_sleep, BlinkFrames(R.drawable.mascot_cyber_guide, R.drawable.mascot_cyber_guide_blink), BlinkFrames(R.drawable.mascot_cyber_detective, R.drawable.mascot_cyber_detective_blink), BlinkFrames(R.drawable.mascot_cyber_settings, R.drawable.mascot_cyber_settings_blink), BlinkFrames(R.drawable.mascot_cyber_trophy, R.drawable.mascot_cyber_trophy_blink)),
    "blossom" to CostumeSprites(BlinkFrames(R.drawable.mascot_blossom_awake, R.drawable.mascot_blossom_awake_blink), R.drawable.mascot_blossom_sleep, BlinkFrames(R.drawable.mascot_blossom_guide, R.drawable.mascot_blossom_guide_blink), BlinkFrames(R.drawable.mascot_blossom_detective, R.drawable.mascot_blossom_detective_blink), BlinkFrames(R.drawable.mascot_blossom_settings, R.drawable.mascot_blossom_settings_blink), BlinkFrames(R.drawable.mascot_blossom_trophy, R.drawable.mascot_blossom_trophy_blink)),
    "holiday" to CostumeSprites(BlinkFrames(R.drawable.mascot_holiday_awake, R.drawable.mascot_holiday_awake_blink), R.drawable.mascot_holiday_sleep, BlinkFrames(R.drawable.mascot_holiday_guide, R.drawable.mascot_holiday_guide_blink), BlinkFrames(R.drawable.mascot_holiday_detective, R.drawable.mascot_holiday_detective_blink), BlinkFrames(R.drawable.mascot_holiday_settings, R.drawable.mascot_holiday_settings_blink), BlinkFrames(R.drawable.mascot_holiday_trophy, R.drawable.mascot_holiday_trophy_blink))
)
private val newBlinkFrames = newCostumes.values.flatMap { it.frames }.associateBy { it.open }

@DrawableRes
internal fun costumeSprite(costume: String, @DrawableRes image: Int): Int = when (costume) {
    "starlight" -> when (image) {
        R.drawable.mascot_awake -> R.drawable.mascot_starlight
        R.drawable.mascot_sleep -> R.drawable.mascot_starlight_blink
        R.drawable.mascot_guide -> R.drawable.mascot_starlight_guide
        R.drawable.mascot_detective -> R.drawable.mascot_starlight_detective
        R.drawable.mascot_settings -> R.drawable.mascot_starlight_settings
        R.drawable.mascot_trophy, R.drawable.mascot_trophy_open -> R.drawable.mascot_starlight_trophy
        else -> image
    }
    "cozy" -> when (image) {
        R.drawable.mascot_awake -> R.drawable.mascot_cozy
        R.drawable.mascot_sleep -> R.drawable.mascot_cozy_blink
        R.drawable.mascot_guide -> R.drawable.mascot_cozy_guide
        R.drawable.mascot_detective -> R.drawable.mascot_cozy_detective
        R.drawable.mascot_settings -> R.drawable.mascot_cozy_settings
        R.drawable.mascot_trophy, R.drawable.mascot_trophy_open -> R.drawable.mascot_cozy_trophy
        else -> image
    }
    else -> newCostumes[costume]?.pose(image) ?: image
}

internal fun blinkFrames(@DrawableRes image: Int): BlinkFrames? = when (image) {
    R.drawable.mascot_awake -> BlinkFrames(image, R.drawable.mascot_awake_blink)
    R.drawable.mascot_starlight -> BlinkFrames(image, R.drawable.mascot_starlight_idleblink)
    R.drawable.mascot_cozy -> BlinkFrames(image, R.drawable.mascot_cozy_idleblink)
    R.drawable.mascot_starlight_guide -> BlinkFrames(image, R.drawable.mascot_starlight_guide_blink)
    R.drawable.mascot_starlight_detective -> BlinkFrames(image, R.drawable.mascot_starlight_detective_blink)
    R.drawable.mascot_starlight_settings -> BlinkFrames(image, R.drawable.mascot_starlight_settings_blink)
    R.drawable.mascot_starlight_trophy -> BlinkFrames(image, R.drawable.mascot_starlight_trophy_blink)
    R.drawable.mascot_cozy_guide -> BlinkFrames(image, R.drawable.mascot_cozy_guide_blink)
    R.drawable.mascot_cozy_detective -> BlinkFrames(image, R.drawable.mascot_cozy_detective_blink)
    R.drawable.mascot_cozy_settings -> BlinkFrames(image, R.drawable.mascot_cozy_settings_blink)
    R.drawable.mascot_cozy_trophy -> BlinkFrames(image, R.drawable.mascot_cozy_trophy_blink)
    R.drawable.mascot_guide -> BlinkFrames(image, R.drawable.mascot_guide_blink)
    R.drawable.mascot_detective -> BlinkFrames(image, R.drawable.mascot_detective_blink)
    R.drawable.mascot_settings -> BlinkFrames(image, R.drawable.mascot_settings_blink)
    R.drawable.mascot_trophy -> BlinkFrames(R.drawable.mascot_trophy_open, image)
    else -> newBlinkFrames[image]
}

@Composable
internal fun AnimatedMascot(@DrawableRes image: Int, description: String, modifier: Modifier = Modifier) {
    val sprite = costumeSprite(LocalMascotCostume.current, image)
    val bounce = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val onGreeting = LocalMascotGreeting.current
    val frames = remember(sprite) { blinkFrames(sprite) }
    val open = painterResource(frames?.open ?: sprite)
    val closed = frames?.let { painterResource(it.closed) }
    var blinking by remember(sprite) { mutableStateOf(false) }
    val blinkRequests = remember(sprite) { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
    LaunchedEffect(sprite) {
        if (frames == null) return@LaunchedEffect
        try {
            while (isActive) {
                withTimeoutOrNull(Random.nextLong(2600L, 5800L)) { blinkRequests.first() }
                blinking = true
                delay(Random.nextLong(105L, 155L))
                blinking = false
                if (Random.nextInt(5) == 0) {
                    delay(125L)
                    blinking = true
                    delay(115L)
                    blinking = false
                }
            }
        } finally { blinking = false }
    }
    Image(if (blinking && closed != null) closed else open, description, modifier.graphicsLayer {
        scaleX = bounce.value
        scaleY = bounce.value
        transformOrigin = TransformOrigin(.5f, .90f)
    }.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = "Поприветствовать Аврору") {
        onGreeting()
        blinkRequests.tryEmit(Unit)
        scope.launch { bounce.snapTo(.94f); bounce.animateTo(1.06f, spring(dampingRatio = .55f, stiffness = 420f)); bounce.animateTo(1f, spring(dampingRatio = .48f)) }
    }, contentScale = ContentScale.Fit)
}

@Composable
internal fun MascotBanner(title: String, subtitle: String, @DrawableRes image: Int, description: String, modifier: Modifier = Modifier, variant: Int = 0) {
    val scheme = MaterialTheme.colorScheme
    val fill = when (variant) { 1 -> scheme.tertiaryContainer; 2 -> scheme.primaryContainer; else -> scheme.secondaryContainer }
    val ink = when (variant) { 1 -> scheme.onTertiaryContainer; 2 -> scheme.onPrimaryContainer; else -> scheme.onSecondaryContainer }
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = fill, contentColor = ink) {
        Row(Modifier.heightIn(min = 132.dp).padding(start = 18.dp, end = 6.dp, top = 8.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium)
            }
            AnimatedMascot(image, description, Modifier.weight(.58f).height(134.dp))
        }
    }
}

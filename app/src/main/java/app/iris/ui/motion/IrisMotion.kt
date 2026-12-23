@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package app.iris.ui.motion

import android.animation.ValueAnimator
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisync.android.presentation.util.LocalAppSettings

/** How much the app moves (docs/DESIGN.md, section 8). */
enum class MotionLevel {
    /** Everything moves and may overshoot. */
    FULL,

    /** The app's "Bouncy motion" setting is off: the same movements without overshoot, and endless decoration rests. */
    CALM,

    /** Android's "Remove animations" is on: nothing travels, grows or turns; what changes fades. */
    REDUCED;

    /** Whether things may change place, size or angle on their way. */
    val moves: Boolean get() = this != REDUCED

    /** Whether decoration that never comes to an end (a turning shape, a wave, a glow) may run. */
    val decorates: Boolean get() = this == FULL

    /** The springs the theme hands to every Material component. */
    val scheme: MotionScheme get() = if (this == FULL) MotionScheme.expressive() else MotionScheme.standard()

    companion object {
        /** The system setting wins: who removes animations for the whole phone means this app too. */
        fun of(bouncy: Boolean, animatorsEnabled: Boolean): MotionLevel = when {
            !animatorsEnabled -> REDUCED
            bouncy -> FULL
            else -> CALM
        }
    }
}

/** The level in force. The windows set it with [ProvideMotionLevel], a test can set it directly. */
val LocalMotionLevel = compositionLocalOf { MotionLevel.FULL }

/**
 * Works out the level from the app's setting and from Android's, and gives it to [content], which includes the theme.
 * Android's is read again on every return to the app, because it is changed outside of it.
 */
@Composable
fun ProvideMotionLevel(content: @Composable () -> Unit) {
    val bouncy by LocalAppSettings.current.bouncyAnimations.collectAsStateWithLifecycle()
    var animatorsEnabled by remember { mutableStateOf(ValueAnimator.areAnimatorsEnabled()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { animatorsEnabled = ValueAnimator.areAnimatorsEnabled() }
    CompositionLocalProvider(LocalMotionLevel provides MotionLevel.of(bouncy, animatorsEnabled), content = content)
}

/**
 * The specs a component needs beside those of `MaterialTheme.motionScheme`, which already follows the level.
 *
 * With Android's animations removed, Compose ends every animation on the next frame, fades included. So no logic may wait for
 * the end of an animation, and [MotionLevel.REDUCED] decides what the one step looks like and which delays and loops are left out.
 */
object IrisMotion {
    val level: MotionLevel
        @Composable @ReadOnlyComposable get() = LocalMotionLevel.current

    /** For a change that is a movement, but has to be a fade at [MotionLevel.REDUCED]: [move] there, the scheme's fade here. */
    @Composable
    fun <T> moveOrFade(move: FiniteAnimationSpec<T>): FiniteAnimationSpec<T> =
        if (level.moves) move else MaterialTheme.motionScheme.defaultEffectsSpec()

    /** A spring of its own character: it overshoots by [damping] at [MotionLevel.FULL] only. */
    @Composable
    fun <T> bouncySpring(damping: Float, stiffness: Float = Spring.StiffnessMedium): FiniteAnimationSpec<T> =
        moveOrFade(spring(if (level == MotionLevel.FULL) damping else Spring.DampingRatioNoBouncy, stiffness))
}

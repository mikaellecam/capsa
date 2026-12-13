package app.capsa.core.designsystem

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.capsa.core.model.Work

/** Which on-screen cover started a library -> details navigation. */
enum class CoverSlot {
    GRID,
    HERO,
    DETAILS,
}

/**
 * Remembers which cover the user tapped, so only that single cover takes part in the shared
 * element transition (the same work can be on screen twice, e.g. hero card + grid).
 */
@Stable
class CoverTransitionHolder {
    /** Snapshot of the tapped work, so the details screen can draw its cover on the very first frame. */
    var previewWork: Work? by mutableStateOf(null)
        private set
    var slot: CoverSlot by mutableStateOf(CoverSlot.GRID)
        private set

    fun claim(work: Work, slot: CoverSlot) {
        this.previewWork = work
        this.slot = slot
    }

    internal fun isClaimedBy(workId: String, slot: CoverSlot): Boolean =
        previewWork?.id == workId && this.slot == slot
}

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }

val LocalSharedContentScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

val LocalCoverTransitionHolder = compositionLocalOf { CoverTransitionHolder() }

@OptIn(ExperimentalSharedTransitionApi::class)
private val CoverBoundsTransform = BoundsTransform { _, _ ->
    spring(
        dampingRatio = 0.88f,
        stiffness = Spring.StiffnessMedium,
    )
}

/**
 * Marks a cover as a shared element so it flies between the library and the details screen.
 * No-op when no shared transition scope is provided. Apply before any size modifiers.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.coverSharedElement(workId: String, slot: CoverSlot): Modifier {
    val transitionScope = LocalSharedTransitionScope.current ?: return this
    val contentScope = LocalSharedContentScope.current ?: return this
    val holder = LocalCoverTransitionHolder.current
    if (slot != CoverSlot.DETAILS && !holder.isClaimedBy(workId, slot)) return this
    return with(transitionScope) {
        this@coverSharedElement.sharedElement(
            sharedContentState = rememberSharedContentState(key = "cover-$workId"),
            animatedVisibilityScope = contentScope,
            boundsTransform = CoverBoundsTransform,
            clipInOverlayDuringTransition = OverlayClip(RoundedCornerShape(12.dp)),
        )
    }
}

/** Hosts the shared-element transition scope and tap-tracking holder for everything inside. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun CoverSharedTransitionHost(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val holder = remember { CoverTransitionHolder() }
    SharedTransitionLayout(modifier = modifier) {
        CompositionLocalProvider(
            LocalSharedTransitionScope provides this,
            LocalCoverTransitionHolder provides holder,
            content = content,
        )
    }
}

/** Exposes a navigation destination's animation scope to covers drawn inside [content]. */
@Composable
fun AnimatedVisibilityScope.ProvideCoverSharedContent(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalSharedContentScope provides this, content = content)
}

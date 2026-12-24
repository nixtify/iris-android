package app.iris.ui.header

import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.ScrollableState

/** Several pages, each with a list of its own, under one header: to the header they are the one list that is in [front] right now. */
class FrontList(private val front: () -> ScrollableState) : ScrollableState {
    override val isScrollInProgress get() = front().isScrollInProgress
    override val canScrollForward get() = front().canScrollForward
    override val canScrollBackward get() = front().canScrollBackward
    override val lastScrolledForward get() = front().lastScrolledForward
    override val lastScrolledBackward get() = front().lastScrolledBackward
    override fun dispatchRawDelta(delta: Float) = front().dispatchRawDelta(delta)
    override suspend fun scroll(scrollPriority: MutatePriority, block: suspend ScrollScope.() -> Unit) = front().scroll(scrollPriority, block)
}

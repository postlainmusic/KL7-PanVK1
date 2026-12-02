package com.postlain.foundation

/** Pure rail focus and edge-push policy. Never scrolls or centers a card unnecessarily. */
object PortableHomeRail {
    @JvmStatic fun previousFocusIndex(total: Int, index: Int): Int {
        if (total <= 0) return 0
        return (index - 1).coerceIn(0, total - 1)
    }

    @JvmStatic fun nextFocusIndex(total: Int, index: Int): Int {
        if (total <= 0) return 0
        return (index + 1).coerceIn(0, total - 1)
    }

    @JvmStatic fun visibleCount(viewportPixels: Int, stepPixels: Int): Int {
        if (stepPixels <= 0) return 1
        // A partial peek is not a fully visible card.
        return (viewportPixels.coerceAtLeast(1) / stepPixels).coerceAtLeast(1)
    }

    @JvmStatic fun edgeFirst(total: Int, visible: Int, first: Int, focused: Int): Int {
        if (total <= 0) return 0
        val count = visible.coerceAtLeast(1).coerceAtMost(total)
        val limit = (total - count).coerceAtLeast(0)
        val current = first.coerceIn(0, limit)
        val active = focused.coerceIn(0, total - 1)
        return when {
            active < current -> active.coerceIn(0, limit)
            active >= current + count -> (active - count + 1).coerceIn(0, limit)
            else -> current
        }
    }
}

package com.postlain.foundation

/** Pure experience geometry and controller focus. Native hosts only render results. */
data class PortableGallery(val columns: Int, val cellWidth: Int, val artworkHeight: Int, val gap: Int)

object PortableExperience {
    @JvmStatic fun px(reference: Double, scale: Double): Int {
        require(scale.isFinite() && scale > 0.0) { "Invalid scale" }
        return (reference * scale).roundToIntCompat().coerceAtLeast(1)
    }

    @JvmStatic fun gallery(viewportWidth: Int, scale: Double,
        minWidth: Int, gapReference: Int, maxColumns: Int, aspect: Double): PortableGallery {
        require(viewportWidth > 0) { "Invalid viewport" }
        val gap = px(gapReference.toDouble(), scale).coerceAtMost((viewportWidth - 1).coerceAtLeast(0))
        val minimum = px(minWidth.toDouble(), scale)
        val columns = (viewportWidth / (minimum + gap)).coerceIn(1, maxColumns)
        val width = (viewportWidth / columns - gap).coerceAtLeast(1)
        return PortableGallery(columns, width, (width * aspect).roundToIntCompat().coerceAtLeast(1), gap)
    }

    @JvmStatic fun visibleCount(viewport: Int, step: Int): Int =
        ((viewport.coerceAtLeast(0)) / step.coerceAtLeast(1)).coerceAtLeast(1)

    @JvmStatic fun edgeFirst(count: Int, visibleInput: Int, firstInput: Int, selectedInput: Int): Int {
        if (count <= 0) return 0
        val visible = visibleInput.coerceAtLeast(1)
        val selected = selectedInput.coerceIn(0, count - 1)
        val lastFirst = (count - visible).coerceAtLeast(0)
        var first = firstInput.coerceIn(0, lastFirst)
        if (selected >= first + visible) first = selected - visible + 1
        else if (selected < first) first = selected
        return first.coerceIn(0, lastFirst)
    }

    @JvmStatic fun move(count: Int, columnsInput: Int, selectedInput: Int, direction: String): Int {
        if (count <= 0) return -1
        if (selectedInput < 0) return 0
        val selected = selectedInput.coerceAtMost(count - 1)
        val columns = columnsInput.coerceAtLeast(1)
        return when (direction) {
            "LEFT" -> if (selected % columns == 0) selected else selected - 1
            "RIGHT" -> if (selected % columns == columns - 1) selected else (selected + 1).coerceAtMost(count - 1)
            "UP" -> if (selected < columns) selected else selected - columns
            "DOWN" -> if (selected / columns >= (count - 1) / columns) selected else (selected + columns).coerceAtMost(count - 1)
            else -> selected
        }
    }
}

/** Java Math.round(double) semantics for positive geometry values, without a JVM dependency. */
private fun Double.roundToIntCompat(): Int = kotlin.math.floor(this + 0.5).toInt()

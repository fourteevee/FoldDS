package me.magnum.melonds.foldds

/** Picks the window orientation that puts the crease across the middle, between both DS screens. */
object PosturePolicy {

    enum class Orientation { SENSOR_LANDSCAPE, SENSOR_PORTRAIT, LOCKED, SYSTEM }

    /**
     * @param isWindowLandscape whether the window is currently wider than taller
     * @param isCreaseHorizontal how the crease runs in the current window. Null if there's no crease, such as on the cover display
     * @param isHalfOpened whether the phone is partially folded
     * @param areRequestsIgnored whether this display doesn't rotate when apps ask for it. Large displays usually don't, and shrink the app to the requested shape instead. The
     * window can only be left to follow the phone's auto-rotate
     */
    fun desiredOrientation(isWindowLandscape: Boolean, isCreaseHorizontal: Boolean?, isHalfOpened: Boolean, areRequestsIgnored: Boolean = false): Orientation {
        if (areRequestsIgnored) return Orientation.SYSTEM
        return when (isCreaseHorizontal) {
            null -> Orientation.SENSOR_LANDSCAPE
            true -> when {
                // With the bottom half laying flat, the accelerometer can't tell which way is up anymore. Don't let it flip the console
                isHalfOpened -> Orientation.LOCKED
                isWindowLandscape -> Orientation.SENSOR_LANDSCAPE
                else -> Orientation.SENSOR_PORTRAIT
            }
            false -> if (isWindowLandscape) Orientation.SENSOR_PORTRAIT else Orientation.SENSOR_LANDSCAPE
        }
    }

    /** Whether the system shrunk the window to the orientation that was requested instead of rotating the display. */
    fun isShrunk(windowWidth: Int, windowHeight: Int, displayWidth: Int, displayHeight: Int): Boolean {
        // While the display is rotating, one of the sizes may be from before the rotation and the other from after it
        val isRotating = windowWidth == displayHeight && windowHeight == displayWidth
        return !isRotating && (windowWidth > windowHeight) != (displayWidth > displayHeight)
    }
}

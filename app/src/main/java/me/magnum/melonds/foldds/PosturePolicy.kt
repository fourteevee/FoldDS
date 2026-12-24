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

    /**
     * Whether the app is on the outer display.
     *
     * @param density must not depend on the display size that the user picked in the system settings, otherwise a zoomed in inner display looks as small as an outer one
     * @param creaseLength length of the last known crease. Null if there's none. It may still be the one of the previous display
     */
    fun isCoverDisplay(displayWidth: Int, displayHeight: Int, density: Float, windowWidth: Int, windowHeight: Int, creaseLength: Int?): Boolean {
        if (minOf(displayWidth, displayHeight) / density >= MIN_INNER_DISPLAY_DP) return false
        // The inner display of phones that fold into a square is as narrow as the one of a regular phone, but only inner displays have a crease that goes from side to side
        return creaseLength != windowWidth && creaseLength != windowHeight
    }

    private const val MIN_INNER_DISPLAY_DP = 600

    /**
     * How the crease runs in a phone that is held upright. The orientation of the crease is not used because it is relative to the window, and when the phone rotates the crease, the
     * window and the display do not change at the same time.
     *
     * @param physicalWidth size of the display in its natural rotation
     * @return null if it is unknown, which happens if the crease is not as long as the display because the window is smaller
     */
    fun isCreaseVerticalWhenUpright(creaseLength: Int, physicalWidth: Int, physicalHeight: Int): Boolean? {
        return when (creaseLength) {
            physicalHeight -> true
            physicalWidth -> false
            else -> null
        }
    }

    /** Whether the system shrunk the window to the orientation that was requested instead of rotating the display. */
    fun isShrunk(windowWidth: Int, windowHeight: Int, displayWidth: Int, displayHeight: Int): Boolean {
        // While the display is rotating, one of the sizes may be from before the rotation and the other from after it
        val isRotating = windowWidth == displayHeight && windowHeight == displayWidth
        // Right after unfolding, the window may still have the size of the cover display, which is longer than the inner one
        val fitsInDisplay = windowWidth <= displayWidth && windowHeight <= displayHeight
        return !isRotating && fitsInDisplay && (windowWidth > windowHeight) != (displayWidth > displayHeight)
    }
}

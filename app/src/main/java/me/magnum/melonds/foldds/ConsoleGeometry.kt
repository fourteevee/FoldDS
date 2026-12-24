package me.magnum.melonds.foldds

import me.magnum.melonds.domain.model.Rect
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Where everything sits on the open console, in window pixels. The window's crease is horizontal: the top half holds the top screen and the bottom half holds the touch screen,
 * with the controls in the strips that are left over on both sides.
 */
data class ConsoleGeometry(
    val width: Int,
    val height: Int,
    val creaseY: Int,
    val topScreen: Rect,
    val bottomScreen: Rect,
    val leftSpeaker: Rect,
    val rightSpeaker: Rect,
    val dpad: Rect,
    val faceButtons: Rect,
    val shoulderL: Rect,
    val shoulderR: Rect,
    val start: Rect,
    val select: Rect,
    val menu: Rect,
    val fastForward: Rect,
    val scanPassword: Rect,
) {

    val controls get() = listOf(dpad, faceButtons, shoulderL, shoulderR, start, select, menu, fastForward, scanPassword)

    companion object {
        // Side strips are never narrower than this fraction of the width, otherwise the buttons become too small to use
        private const val MIN_STRIP_FRACTION = 0.165f

        // Design space of one bottom-half strip. Matches the strip of a 2152x2076 inner display, where screens can take the full height of each half
        private const val DESIGN_STRIP_WIDTH = 384f
        private const val DESIGN_STRIP_HEIGHT = 1038f

        fun compute(width: Int, height: Int, creaseY: Int, model: ConsoleModel): ConsoleGeometry {
            require(width > 0 && height > 0) { "Window must not be empty" }
            val safeCrease = if (creaseY in (height / 4)..(height * 3 / 4)) creaseY else height / 2
            val halfHeight = min(safeCrease, height - safeCrease)

            val maxScreenWidth = width - 2 * (width * MIN_STRIP_FRACTION).roundToInt()
            // Work in units of 4x3 so that the aspect ratio is always exact
            val unit = min(halfHeight / 3, maxScreenWidth / 4)
            val screenWidth = unit * 4
            val screenHeight = unit * 3
            val screenX = (width - screenWidth) / 2

            // Screens meet at the crease, just like the user is looking at a hinge with no thickness
            val topScreen = Rect(screenX, safeCrease - screenHeight, screenWidth, screenHeight)
            val bottomScreen = Rect(screenX, safeCrease, screenWidth, screenHeight)

            val scale = min(screenX / DESIGN_STRIP_WIDTH, halfHeight / DESIGN_STRIP_HEIGHT)
            val stripInset = (screenX - DESIGN_STRIP_WIDTH * scale) / 2f
            val rightStripX = (screenX + screenWidth).toFloat()

            fun inStrip(originX: Float, originY: Float, x: Int, y: Int, w: Int, h: Int) = Rect(
                (originX + stripInset + x * scale).roundToInt(),
                (originY + y * scale).roundToInt(),
                (w * scale).roundToInt(),
                (h * scale).roundToInt(),
            )

            fun left(x: Int, y: Int, w: Int, h: Int) = inStrip(0f, safeCrease.toFloat(), x, y, w, h)
            fun right(x: Int, y: Int, w: Int, h: Int) = inStrip(rightStripX, safeCrease.toFloat(), x, y, w, h)

            val topStripY = safeCrease - DESIGN_STRIP_HEIGHT * scale
            val leftSpeaker = inStrip(0f, topStripY, 82, 409, 220, 220)
            val rightSpeaker = inStrip(rightStripX, topStripY, 82, 409, 220, 220)

            val shoulderL = left(14, 26, 356, 132)
            val shoulderR = right(14, 26, 356, 132)

            return when (model) {
                // The original model has its small buttons above the big ones
                ConsoleModel.ORIGINAL -> ConsoleGeometry(
                    width, height, safeCrease, topScreen, bottomScreen, leftSpeaker, rightSpeaker,
                    dpad = left(14, 318, 356, 356),
                    faceButtons = right(14, 318, 356, 356),
                    shoulderL = shoulderL,
                    shoulderR = shoulderR,
                    select = right(24, 184, 160, 116),
                    start = right(200, 184, 160, 116),
                    menu = left(24, 184, 160, 116),
                    fastForward = left(200, 184, 160, 116),
                    scanPassword = left(112, 706, 160, 116),
                )
                // The lowest buttons end above the camera, which can be in either corner
                ConsoleModel.LITE, ConsoleModel.DSI -> ConsoleGeometry(
                    width, height, safeCrease, topScreen, bottomScreen, leftSpeaker, rightSpeaker,
                    dpad = left(14, 176, 356, 356),
                    faceButtons = right(14, 176, 356, 356),
                    shoulderL = shoulderL,
                    shoulderR = shoulderR,
                    start = right(40, 552, 304, 100),
                    select = right(40, 660, 304, 100),
                    menu = left(40, 552, 304, 100),
                    fastForward = left(40, 660, 304, 100),
                    scanPassword = left(40, 768, 304, 100),
                )
            }
        }
    }
}

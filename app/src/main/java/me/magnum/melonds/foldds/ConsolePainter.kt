package me.magnum.melonds.foldds

import me.magnum.melonds.domain.model.Input
import me.magnum.melonds.domain.model.Rect
import me.magnum.melonds.foldds.ConsoleSkin.Companion.BLACK
import me.magnum.melonds.foldds.ConsoleSkin.Companion.WHITE
import me.magnum.melonds.foldds.ConsoleSkin.Companion.labelOn
import me.magnum.melonds.foldds.ConsoleSkin.Companion.luminance
import me.magnum.melonds.foldds.ConsoleSkin.Companion.mix
import me.magnum.melonds.foldds.ConsoleSkin.Companion.withAlpha
import kotlin.math.min

/** Draws every part of the console. Only knows about [Pen], so what it draws doesn't depend on a device. */
class ConsolePainter(private val skin: ConsoleSkin) {

    private val body = skin.bodyColor
    private val isGlossy = skin.model == ConsoleModel.LITE
    private val isBodyDark = luminance(body) < 0.12f

    private fun solid(color: Int) = Fill.Solid(color)
    private fun vertical(box: Box, top: Int, bottom: Int) = Fill.Linear(box.left, box.top, box.left, box.bottom, top, bottom)
    private fun Rect.toBox() = Box(x.toFloat(), y.toFloat(), right.toFloat(), bottom.toFloat())

    // region Open console

    /** Draws the inside of the console, leaving transparent holes where the screens are. */
    fun drawInterior(pen: Pen, geometry: ConsoleGeometry) {
        val width = geometry.width.toFloat()
        val height = geometry.height.toFloat()
        val crease = geometry.creaseY.toFloat()
        val unit = geometry.topScreen.x / 384f

        val topHalf = Box(0f, 0f, width, crease)
        val bottomHalf = Box(0f, crease, width, height)
        val bottomColor = if (skin.model == ConsoleModel.ORIGINAL) mix(body, BLACK, 0.06f) else body
        pen.roundRect(topHalf, 0f, vertical(topHalf, mix(body, WHITE, if (isBodyDark) 0.09f else 0.25f), mix(body, BLACK, 0.05f)))
        pen.roundRect(bottomHalf, 0f, vertical(bottomHalf, mix(bottomColor, WHITE, if (isBodyDark) 0.06f else 0.16f), mix(bottomColor, BLACK, 0.10f)))

        // Edge of the lid, which is the only part of its color that can be seen from the inside
        val lidEdge = Box(5 * unit, 5 * unit, width - 5 * unit, crease - 5 * unit)
        pen.strokeRoundRect(lidEdge, 34 * unit, skin.lidColor, 10 * unit)
        drawPanel(pen, topHalf.inset(14 * unit), unit)
        drawPanel(pen, bottomHalf.inset(12 * unit), unit)

        listOf(geometry.topScreen, geometry.bottomScreen).forEach { screen ->
            // Dark frame that peeks out from both sides of the screen
            val frame = screen.toBox().let { Box(it.left - 12 * unit, it.top, it.right + 12 * unit, it.bottom) }
            pen.roundRect(frame, 6 * unit, solid(0xFF0B0B0D.toInt()))
            pen.strokeRoundRect(frame, 6 * unit, withAlpha(WHITE, 0.10f), 2 * unit)
        }

        drawCrease(pen, geometry, unit)
        drawSpeaker(pen, geometry.leftSpeaker.toBox())
        drawSpeaker(pen, geometry.rightSpeaker.toBox())
        drawDetails(pen, geometry, unit)

        drawWell(pen, geometry.dpad.toBox())
        drawWell(pen, geometry.faceButtons.toBox())

        pen.erase(geometry.topScreen.toBox())
        pen.erase(geometry.bottomScreen.toBox())
    }

    private fun drawPanel(pen: Pen, box: Box, unit: Float) {
        val radius = if (skin.model == ConsoleModel.ORIGINAL) 22 * unit else 40 * unit
        pen.strokeRoundRect(box.offset(0f, 2 * unit), radius, withAlpha(WHITE, if (isBodyDark) 0.07f else 0.45f), 3 * unit)
        pen.strokeRoundRect(box, radius, withAlpha(BLACK, if (isBodyDark) 0.45f else 0.16f), 3 * unit)
    }

    private fun drawCrease(pen: Pen, geometry: ConsoleGeometry, unit: Float) {
        val y = geometry.creaseY.toFloat()
        val strips = listOf(0f to geometry.topScreen.x - 12 * unit, geometry.topScreen.right + 12 * unit to geometry.width.toFloat())
        strips.forEach { (left, right) ->
            val shade = Box(left, y - 16 * unit, right, y)
            pen.roundRect(shade, 0f, vertical(shade, withAlpha(BLACK, 0f), withAlpha(BLACK, 0.28f)))
            val light = Box(left, y, right, y + 12 * unit)
            pen.roundRect(light, 0f, vertical(light, withAlpha(WHITE, if (isBodyDark) 0.12f else 0.40f), withAlpha(WHITE, 0f)))
        }
    }

    private fun drawSpeaker(pen: Pen, box: Box) {
        fun hole(x: Float, y: Float, radius: Float) {
            pen.circle(x, y + radius * 0.22f, radius, solid(withAlpha(WHITE, if (isBodyDark) 0.12f else 0.55f)))
            pen.circle(x, y, radius, solid(mix(body, BLACK, 0.80f)))
        }

        when (skin.model) {
            ConsoleModel.ORIGINAL -> {
                // Staggered cluster of small holes
                val rows = listOf(3, 4, 5, 4, 3)
                val step = box.width / 5f
                rows.forEachIndexed { row, count ->
                    val y = box.centerY + (row - 2) * step * 0.87f
                    repeat(count) { hole(box.centerX + (it - (count - 1) / 2f) * step, y, step * 0.21f) }
                }
            }
            ConsoleModel.LITE -> {
                // Two columns of three holes
                repeat(3) { row ->
                    repeat(2) { column -> hole(box.centerX + (column - 0.5f) * box.width * 0.36f, box.centerY + (row - 1) * box.width * 0.36f, box.width * 0.062f) }
                }
            }
            ConsoleModel.DSI -> {
                // A single slot
                val slot = Box.centered(box.centerX, box.centerY, box.width * 0.17f, box.height * 0.85f)
                pen.roundRect(slot.offset(0f, box.width * 0.014f), slot.width / 2, solid(withAlpha(WHITE, if (isBodyDark) 0.12f else 0.55f)))
                pen.roundRect(slot, slot.width / 2, solid(mix(body, BLACK, 0.80f)))
            }
        }
    }

    private fun drawDetails(pen: Pen, geometry: ConsoleGeometry, unit: Float) {
        val crease = geometry.creaseY.toFloat()
        val leftCenter = geometry.leftSpeaker.toBox().centerX
        val rightCenter = geometry.rightSpeaker.toBox().centerX
        val y = crease - 74 * unit

        // Status lights
        val lights = if (skin.model == ConsoleModel.DSI) leftCenter else rightCenter
        listOf(0xFF58D66B.toInt(), 0xFFF2A33C.toInt()).forEachIndexed { index, color ->
            val light = Box.centered(lights + (index - 0.5f) * 58 * unit, y, 34 * unit, 11 * unit)
            pen.roundRect(light.inset(-3 * unit), 9 * unit, solid(withAlpha(BLACK, 0.35f)))
            pen.roundRect(light, 6 * unit, solid(if (index == 0) color else mix(color, BLACK, 0.55f)))
        }

        val opposite = if (skin.model == ConsoleModel.DSI) rightCenter else leftCenter
        if (skin.model == ConsoleModel.DSI) {
            // Inner camera
            pen.circle(opposite, y, 24 * unit, solid(mix(body, BLACK, 0.55f)))
            pen.circle(opposite, y, 17 * unit, Fill.Radial(opposite - 5 * unit, y - 5 * unit, 20 * unit, 0xFF3A4A66.toInt(), 0xFF07090D.toInt()))
            pen.circle(opposite - 6 * unit, y - 6 * unit, 4 * unit, solid(withAlpha(WHITE, 0.7f)))
        } else {
            // Microphone
            pen.circle(opposite, y - 6 * unit, 7 * unit, solid(mix(body, BLACK, 0.80f)))
            pen.text("MIC", opposite, y + 24 * unit, 22 * unit, skin.labelColor)
        }
    }

    /** Shallow dip around the big buttons. */
    private fun drawWell(pen: Pen, box: Box) {
        val radius = box.width * 0.50f
        pen.circle(box.centerX, box.centerY, radius, Fill.Radial(box.centerX, box.centerY, radius, withAlpha(BLACK, if (isBodyDark) 0.26f else 0.11f), withAlpha(BLACK, 0.02f)))
    }

    // endregion

    // region Controls. All are drawn inside of a box that starts at (0, 0)

    fun drawDpad(pen: Pen, size: Float, pressed: Set<Input>) {
        val center = size / 2
        val arm = size * 0.285f
        val length = size * 0.86f
        val radius = size * 0.045f
        val color = skin.buttonColor

        // Leans towards the pressed side
        val shift = size * 0.012f
        val dx = (if (Input.RIGHT in pressed) shift else 0f) - (if (Input.LEFT in pressed) shift else 0f)
        val dy = (if (Input.DOWN in pressed) shift else 0f) - (if (Input.UP in pressed) shift else 0f)

        val shadow = size * if (pressed.isEmpty()) 0.022f else 0.010f
        val vertical = Box.centered(center + dx, center + dy, arm, length)
        val horizontal = Box.centered(center + dx, center + dy, length, arm)
        listOf(vertical, horizontal).forEach { pen.roundRect(it.inset(-size * 0.010f).offset(0f, shadow), radius * 1.2f, solid(withAlpha(BLACK, 0.45f))) }
        listOf(vertical, horizontal).forEach { pen.strokeRoundRect(it, radius, mix(color, WHITE, 0.35f), size * 0.008f) }
        listOf(vertical, horizontal).forEach { pen.roundRect(it, radius, Fill.Linear(0f, 0f, 0f, size, mix(color, WHITE, 0.14f), mix(color, BLACK, 0.12f))) }
        pen.circle(center + dx, center + dy, arm * 0.33f, Fill.Radial(center + dx, center + dy, arm * 0.33f, mix(color, BLACK, 0.20f), mix(color, BLACK, 0.04f)))

        // Ridge at the end of each arm, highlighted while it's pressed
        val reach = length / 2 - size * 0.06f
        listOf(Input.UP to (0f to -reach), Input.DOWN to (0f to reach), Input.LEFT to (-reach to 0f), Input.RIGHT to (reach to 0f)).forEach { (input, offset) ->
            val (ox, oy) = offset
            val ridge = if (ox == 0f) Box.centered(center + dx, center + dy + oy, arm * 0.42f, size * 0.016f) else Box.centered(center + dx + ox, center + dy, size * 0.016f, arm * 0.42f)
            pen.roundRect(ridge, size * 0.008f, solid(if (input in pressed) PRESSED_ACCENT else mix(color, BLACK, 0.32f)))
        }
    }

    fun drawFaceButtons(pen: Pen, size: Float, pressed: Set<Input>) {
        val center = size / 2
        val reach = size * 0.32f
        drawRoundButton(pen, center, center - reach, size * 0.158f, "X", Input.X in pressed)
        drawRoundButton(pen, center - reach, center, size * 0.158f, "Y", Input.Y in pressed)
        drawRoundButton(pen, center + reach, center, size * 0.158f, "A", Input.A in pressed)
        drawRoundButton(pen, center, center + reach, size * 0.158f, "B", Input.B in pressed)
    }

    private fun drawRoundButton(pen: Pen, x: Float, y: Float, radius: Float, label: String, isPressed: Boolean) {
        val color = if (isPressed) mix(skin.buttonColor, BLACK, 0.16f) else skin.buttonColor
        val offset = if (isPressed) radius * 0.05f else 0f
        pen.circle(x, y + radius * (if (isPressed) 0.06f else 0.10f), radius * 1.03f, solid(withAlpha(BLACK, 0.45f)))
        pen.circle(x, y + offset, radius, Fill.Linear(x, y - radius, x, y + radius, mix(color, WHITE, 0.22f), mix(color, BLACK, 0.12f)))
        pen.strokeCircle(x, y + offset, radius * 0.97f, withAlpha(WHITE, if (isPressed) 0.08f else 0.22f), radius * 0.04f)
        val labelColor = if (isPressed) PRESSED_ACCENT else labelOn(color)
        pen.text(label, x, y + offset, radius * 0.95f, labelColor)
    }

    fun drawShoulder(pen: Pen, width: Float, height: Float, label: String, isPressed: Boolean) {
        val color = mix(skin.buttonColor, BLACK, if (isPressed) 0.20f else 0.05f)
        val box = Box(width * 0.02f, height * 0.05f, width * 0.98f, height * 0.88f)
        val radius = height * if (skin.model == ConsoleModel.ORIGINAL) 0.16f else 0.30f
        pen.roundRect(box.offset(0f, height * (if (isPressed) 0.03f else 0.07f)), radius, solid(withAlpha(BLACK, 0.40f)))
        val face = box.offset(0f, if (isPressed) height * 0.03f else 0f)
        pen.roundRect(face, radius, vertical(face, mix(color, WHITE, if (isPressed) 0.05f else 0.24f), mix(color, BLACK, 0.10f)))
        pen.strokeRoundRect(face.inset(height * 0.015f), radius, withAlpha(WHITE, 0.18f), height * 0.015f)
        pen.text(label, face.centerX, face.centerY, height * 0.36f, if (isPressed) PRESSED_ACCENT else skin.labelColor)
    }

    /** Start, Select and similar. [isLit] is used by buttons that can be left on. */
    fun drawSmallButton(pen: Pen, width: Float, height: Float, label: String, isPressed: Boolean, isLit: Boolean = false) {
        val color = when {
            isLit -> LIT_COLOR
            isPressed -> mix(skin.buttonColor, BLACK, 0.18f)
            else -> skin.buttonColor
        }
        if (skin.model == ConsoleModel.ORIGINAL) {
            // Pill with the label on top
            pen.text(label, width / 2, height * 0.20f, height * 0.225f, skin.labelColor)
            val pill = Box.centered(width / 2, height * 0.64f, width * 0.74f, height * 0.42f)
            pen.roundRect(pill.offset(0f, height * (if (isPressed) 0.02f else 0.05f)), pill.height / 2, solid(withAlpha(BLACK, 0.45f)))
            pen.roundRect(pill, pill.height / 2, vertical(pill, mix(color, WHITE, 0.20f), mix(color, BLACK, 0.12f)))
        } else {
            // Round button with the label next to it
            val radius = height * if (skin.model == ConsoleModel.DSI) 0.36f else 0.31f
            val x = height * 0.50f
            val y = height * 0.48f
            pen.circle(x, y + radius * (if (isPressed) 0.06f else 0.14f), radius * 1.06f, solid(withAlpha(BLACK, 0.45f)))
            pen.circle(x, y, radius, Fill.Linear(x, y - radius, x, y + radius, mix(color, WHITE, 0.22f), mix(color, BLACK, 0.12f)))
            pen.strokeCircle(x, y, radius * 0.96f, withAlpha(WHITE, 0.20f), radius * 0.06f)
            pen.text(label, height + (width - height) * 0.46f, y, height * 0.27f, skin.labelColor)
        }
    }

    // endregion

    // region Closed lid

    /**
     * Draws the closed console, as seen from above.
     *
     * @param isHingeOnTop which of the long edges the hinge is on
     */
    fun drawLid(pen: Pen, width: Float, height: Float, isHingeOnTop: Boolean) {
        val unit = min(width, height) / 1080f
        val lid = skin.lidColor
        val isDark = luminance(lid) < 0.12f
        val full = Box(0f, 0f, width, height)
        fun fromHinge(distance: Float) = if (isHingeOnTop) distance else height - distance

        if (skin.model == ConsoleModel.ORIGINAL) {
            // The base is visible around the lid
            val base = mix(lid, BLACK, 0.45f)
            pen.roundRect(full, 0f, vertical(full, mix(base, WHITE, 0.08f), mix(base, BLACK, 0.15f)))
            val cover = Box(70 * unit, 34 * unit, width - 70 * unit, height - 34 * unit)
            pen.roundRect(cover.offset(0f, 10 * unit), 70 * unit, solid(withAlpha(BLACK, 0.35f)))
            pen.roundRect(cover, 70 * unit, Fill.Linear(0f, 0f, width * 0.35f, height, mix(lid, WHITE, 0.24f), mix(lid, BLACK, 0.08f)))
            val raised = Box(width * 0.17f, cover.top, width * 0.83f, cover.bottom)
            pen.roundRect(raised, 0f, Fill.Linear(0f, 0f, 0f, height, withAlpha(WHITE, if (isDark) 0.05f else 0.16f), withAlpha(BLACK, 0.05f)))
            listOf(raised.left, raised.right).forEach { x ->
                pen.roundRect(Box(x - 2 * unit, cover.top, x + 2 * unit, cover.bottom), 0f, solid(withAlpha(BLACK, 0.18f)))
                pen.roundRect(Box(x + 2 * unit, cover.top, x + 5 * unit, cover.bottom), 0f, solid(withAlpha(WHITE, 0.18f)))
            }
        } else {
            pen.roundRect(full, 0f, Fill.Linear(0f, 0f, width * 0.35f, height, mix(lid, WHITE, if (isDark) 0.12f else 0.18f), mix(lid, BLACK, 0.12f)))
            pen.strokeRoundRect(full.inset(16 * unit), 84 * unit, withAlpha(BLACK, if (isDark) 0.35f else 0.14f), 5 * unit)
            pen.strokeRoundRect(full.inset(21 * unit), 80 * unit, withAlpha(WHITE, if (isDark) 0.10f else 0.40f), 3 * unit)
        }

        if (isGlossy) {
            // Clear coat reflecting a light
            val shine = Box(0f, 0f, width, height * 0.46f)
            pen.roundRect(shine, 0f, vertical(shine, withAlpha(WHITE, 0.26f), withAlpha(WHITE, 0.03f)))
        }

        drawHinge(pen, width, unit, lid, ::fromHinge)
        drawEmblem(pen, width / 2, height / 2 + (if (isHingeOnTop) 1 else -1) * 30 * unit, 150 * unit, if (isDark) mix(lid, WHITE, 0.42f) else mix(lid, BLACK, 0.30f), unit)

        if (skin.model == ConsoleModel.DSI) {
            // Outer camera
            val x = width - 170 * unit
            val y = fromHinge(230 * unit)
            pen.circle(x, y, 54 * unit, solid(mix(lid, BLACK, 0.35f)))
            pen.circle(x, y, 44 * unit, solid(0xFF101114.toInt()))
            pen.circle(x, y, 27 * unit, Fill.Radial(x - 8 * unit, y - 8 * unit, 30 * unit, 0xFF42557A.toInt(), 0xFF06080C.toInt()))
            pen.circle(x - 10 * unit, y - 10 * unit, 6 * unit, solid(withAlpha(WHITE, 0.75f)))
            pen.circle(x - 92 * unit, y, 8 * unit, solid(0xFFB9486B.toInt()))
        }
    }

    private fun drawHinge(pen: Pen, width: Float, unit: Float, lid: Int, fromHinge: (Float) -> Float) {
        fun segment(left: Float, right: Float, color: Int) {
            val a = fromHinge(0f)
            val b = fromHinge(74 * unit)
            val box = Box(left, min(a, b), right, maxOf(a, b))
            pen.roundRect(box, 12 * unit, vertical(box, mix(color, WHITE, 0.24f), mix(color, BLACK, 0.26f)))
            pen.strokeRoundRect(box, 12 * unit, withAlpha(BLACK, 0.28f), 3 * unit)
        }
        val base = if (skin.model == ConsoleModel.ORIGINAL) mix(lid, BLACK, 0.45f) else skin.bodyColor
        segment(width * 0.10f, width * 0.23f, base)
        segment(width * 0.232f, width * 0.768f, lid)
        segment(width * 0.77f, width * 0.90f, base)
    }

    /** Two stacked screens. */
    private fun drawEmblem(pen: Pen, x: Float, y: Float, size: Float, color: Int, unit: Float) {
        val w = size
        val h = size * 0.62f
        listOf(-1, 1).forEach { side ->
            pen.strokeRoundRect(Box.centered(x, y + side * h * 0.58f, w, h), 16 * unit, color, 13 * unit)
        }
    }

    // endregion

    companion object {
        private const val PRESSED_ACCENT = 0xFF4FC3F7.toInt()
        private const val LIT_COLOR = 0xFF58D66B.toInt()
    }
}

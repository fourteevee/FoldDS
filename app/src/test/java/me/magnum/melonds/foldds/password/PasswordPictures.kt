package me.magnum.melonds.foldds.password

import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random
import kotlin.random.asJavaRandom

/** Artificial passwords, photos and game screens for the tests. */
object PasswordPictures {

    fun randomText(random: Random) = String(CharArray(RescuePassword.LENGTH) { RescuePassword.ALPHABET.random(random) })

    /** One of the game's windows with a password, in the console's pixels. The first line starts at ([LINE_X], [LINE_Y]). */
    fun panel(password: String): GrayImage {
        val pixels = FloatArray(PANEL_WIDTH * PANEL_HEIGHT) { 0.14f }
        fun set(x: Int, y: Int, value: Float) {
            pixels[y * PANEL_WIDTH + x] = value
        }
        for (x in 0 until PANEL_WIDTH) {
            for (y in listOf(0, 1, 2, 3, PANEL_HEIGHT - 4, PANEL_HEIGHT - 3, PANEL_HEIGHT - 2, PANEL_HEIGHT - 1)) set(x, y, 0.7f)
        }
        password.forEachIndexed { index, character ->
            val row = index / 18
            val column = index % 18
            val lineY = LINE_Y + row * 15 + if (column / 6 == 1) 2 else 0
            for (x in 0 until 13) {
                set(LINE_X + column * 13 + x, lineY, 0.98f)
                set(LINE_X + column * 13 + x, lineY + 1, 0f)
            }
            draw(::set, character, LINE_X + column * 13 + 2, lineY - 11)
        }
        return GrayImage(PANEL_WIDTH, PANEL_HEIGHT, pixels)
    }

    fun draw(set: (Int, Int, Float) -> Unit, character: Char, left: Int, top: Int) {
        PasswordFont.glyphs.getValue(character).forEachIndexed { index, isLit ->
            if (isLit) set(left + index % PasswordFont.GLYPH_WIDTH, top + index / PasswordFont.GLYPH_WIDTH, 0.98f)
        }
    }

    /** A photo of a [panel]: tilted, seen from the side, unevenly lit, blurred, noisy and with the grid of the photographed screen. */
    fun photo(password: String, random: Random, width: Int = 1100, height: Int = 825): GrayImage {
        val panel = panel(password)
        val view = generateSequence { View(random, width, height) }.first { it.showsWholePassword() }
        val brightness = random.nextDouble(0.35, 1.0)
        val shade = random.nextDouble(-0.3, 0.3)
        val noise = random.nextDouble(0.0, 0.03)
        val blur = random.nextDouble(0.2, 0.5)
        val gaussian = random.asJavaRandom()

        return GrayImage(width, height, FloatArray(width * height) { index ->
            val x = index % width
            val y = index / width
            val (panelX, panelY) = view.toPanel(x, y)
            val light = if (panelX < -1 || panelY < -1 || panelX > PANEL_WIDTH || panelY > PANEL_HEIGHT) {
                0.3 + 0.2 * sin(x / 23.0) * cos(y / 31.0)
            } else {
                blurred(panel, panelX - 0.5, panelY - 0.5, blur) * (0.9 + 0.1 * sin(panelX * 2 * Math.PI) * sin(panelY * 2 * Math.PI))
            }
            ((light * brightness * (1 + shade * (x / width.toDouble() - 0.5))) + gaussian.nextGaussian() * noise).toFloat().coerceIn(0f, 1f)
        })
    }

    /** Where the camera is */
    private class View(random: Random, private val width: Int, private val height: Int) {
        private val angle = random.nextDouble(-0.16, 0.16)
        private val unit = random.nextDouble(2.6, 4.2)
        private val perspectiveX = random.nextDouble(-0.0005, 0.0005)
        private val perspectiveY = random.nextDouble(-0.0005, 0.0005)
        private val centerX = width / 2 + random.nextInt(-30, 30)
        private val centerY = height / 2 + random.nextInt(-100, 100)

        fun toPanel(photoX: Int, photoY: Int): Pair<Double, Double> {
            val x = (photoX - centerX).toDouble()
            val y = (photoY - centerY).toDouble()
            val w = 1 + perspectiveX * x + perspectiveY * y
            return (x * cos(angle) + y * sin(angle)) / unit / w + PANEL_WIDTH / 2 to (-x * sin(angle) + y * cos(angle)) / unit / w + PANEL_HEIGHT / 2
        }

        /** The edges of the photo must be outside of the text */
        fun showsWholePassword(): Boolean {
            val edges = (0 until width).flatMap { listOf(it to 0, it to height - 1) } + (0 until height).flatMap { listOf(0 to it, width - 1 to it) }
            return edges.none { (x, y) ->
                val (panelX, panelY) = toPanel(x, y)
                panelX > LINE_X - 4 && panelX < PANEL_WIDTH - LINE_X + 4 && panelY > LINE_Y - 16 && panelY < LINE_Y + 38
            }
        }
    }

    private fun blurred(image: GrayImage, x: Double, y: Double, blur: Double): Double {
        var sum = 0.0
        var weights = 0.0
        val centerX = Math.round(x).toInt()
        val centerY = Math.round(y).toInt()
        for (py in centerY - 1..centerY + 1) {
            for (px in centerX - 1..centerX + 1) {
                val weight = exp(-((px - x) * (px - x) + (py - y) * (py - y)) / (2 * blur * blur))
                sum += weight * image[px.coerceIn(0, image.width - 1), py.coerceIn(0, image.height - 1)]
                weights += weight
            }
        }
        return sum / weights
    }

    const val PANEL_WIDTH = 256
    const val PANEL_HEIGHT = 80
    private const val LINE_X = 10
    private const val LINE_Y = 28
}

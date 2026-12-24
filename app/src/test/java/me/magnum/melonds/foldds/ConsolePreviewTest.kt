package me.magnum.melonds.foldds

import me.magnum.melonds.domain.model.Input
import me.magnum.melonds.domain.model.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/** Renders the console at the real size of the phone's displays. Images are saved to app/build/console-previews. */
class ConsolePreviewTest {

    private val outputDir = File("build/console-previews").apply { mkdirs() }

    private fun renderOpen(skin: ConsoleSkin, pressed: Set<Input> = emptySet()): BufferedImage {
        val geometry = ConsoleGeometry.compute(INNER_WIDTH, INNER_HEIGHT, INNER_HEIGHT / 2, skin.model)
        val image = BufferedImage(INNER_WIDTH, INNER_HEIGHT, BufferedImage.TYPE_INT_ARGB)
        val pen = Java2DPen(image)
        val painter = ConsolePainter(skin)
        painter.drawInterior(pen, geometry)
        fun at(rect: Rect, block: (Float, Float) -> Unit) = pen.translated(rect.x, rect.y) { block(rect.width.toFloat(), rect.height.toFloat()) }
        at(geometry.dpad) { w, _ -> painter.drawDpad(pen, w, pressed) }
        at(geometry.faceButtons) { w, _ -> painter.drawFaceButtons(pen, w, pressed) }
        at(geometry.shoulderL) { w, h -> painter.drawShoulder(pen, w, h, "L", Input.L in pressed) }
        at(geometry.shoulderR) { w, h -> painter.drawShoulder(pen, w, h, "R", Input.R in pressed) }
        at(geometry.start) { w, h -> painter.drawSmallButton(pen, w, h, "START", Input.START in pressed) }
        at(geometry.select) { w, h -> painter.drawSmallButton(pen, w, h, "SELECT", Input.SELECT in pressed) }
        at(geometry.menu) { w, h -> painter.drawSmallButton(pen, w, h, "MENU", false) }
        at(geometry.fastForward) { w, h -> painter.drawSmallButton(pen, w, h, "FAST", false, isLit = pressed.isNotEmpty()) }
        at(geometry.scanPassword) { w, h -> painter.drawSmallButton(pen, w, h, "CODE", false) }
        return image
    }

    private fun renderLid(skin: ConsoleSkin, isHingeOnTop: Boolean = true): BufferedImage {
        val image = BufferedImage(COVER_WIDTH, COVER_HEIGHT, BufferedImage.TYPE_INT_ARGB)
        ConsolePainter(skin).drawLid(Java2DPen(image), COVER_WIDTH.toFloat(), COVER_HEIGHT.toFloat(), isHingeOnTop)
        return image
    }

    @Test
    fun `renders every preset`() {
        ConsoleModel.entries.forEach { model ->
            ConsoleColorPresets.forModel(model).forEach { preset ->
                val skin = ConsoleSkin(model, preset.lidColor, preset.interior)
                val name = "${model.name}-${preset.name.replace(Regex("[^A-Za-z]+"), "-")}".lowercase()
                ImageIO.write(renderOpen(skin), "png", File(outputDir, "$name-open.png"))
                ImageIO.write(renderLid(skin), "png", File(outputDir, "$name-lid.png"))
            }
        }
        ImageIO.write(renderOpen(ConsoleSkin.DEFAULT, setOf(Input.A, Input.UP, Input.L, Input.START)), "png", File(outputDir, "pressed.png"))
    }

    @Test
    fun `screens are left transparent and everything else is opaque`() {
        ConsoleModel.entries.forEach { model ->
            val skin = ConsoleSkin.DEFAULT.copy(model = model)
            val geometry = ConsoleGeometry.compute(INNER_WIDTH, INNER_HEIGHT, INNER_HEIGHT / 2, model)
            val image = renderOpen(skin)
            fun alpha(x: Int, y: Int) = image.getRGB(x, y) ushr 24

            listOf(geometry.topScreen, geometry.bottomScreen).forEach { screen ->
                assertEquals(0, alpha(screen.x, screen.y))
                assertEquals(0, alpha(screen.right - 1, screen.bottom - 1))
                assertEquals(255, alpha(screen.x - 1, screen.y + screen.height / 2))
                assertEquals(255, alpha(screen.right, screen.y + screen.height / 2))
            }
            assertEquals(255, alpha(0, 0))
            assertEquals(255, alpha(INNER_WIDTH - 1, INNER_HEIGHT - 1))
        }
    }

    @Test
    fun `lid covers the whole display`() {
        ConsoleModel.entries.forEach { model ->
            listOf(true, false).forEach { hinge ->
                val image = renderLid(ConsoleSkin.DEFAULT.copy(model = model), hinge)
                assertTrue((0 until COVER_WIDTH step 20).all { x -> (0 until COVER_HEIGHT step 20).all { y -> image.getRGB(x, y) ushr 24 == 255 } })
            }
        }
    }

    companion object {
        const val INNER_WIDTH = 2152
        const val INNER_HEIGHT = 2076
        const val COVER_WIDTH = 2364
        const val COVER_HEIGHT = 1080
    }
}

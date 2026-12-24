package me.magnum.melonds.foldds

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsoleSkinTest {

    @Test
    fun `survives being saved and loaded`() {
        ConsoleModel.entries.forEach { model ->
            ConsoleColorPresets.forModel(model).forEach {
                val skin = ConsoleSkin(model, it.lidColor, it.interior)
                assertEquals(skin, ConsoleSkin.deserialize(skin.serialize()))
            }
        }
    }

    @Test
    fun `damaged values fall back to the default`() {
        listOf(null, "", "LITE", "LITE|zz|BLACK", "GAMEBOY|FF000000|BLACK", "LITE|FF000000|PURPLE", "a|b|c|d").forEach {
            assertEquals(ConsoleSkin.DEFAULT, ConsoleSkin.deserialize(it))
        }
    }

    @Test
    fun `labels are readable on any color`() {
        for (hue in 0 until 360 step 15) for (saturation in listOf(0f, 0.3f, 0.6f, 1f)) for (brightness in listOf(0f, 0.2f, 0.4f, 0.6f, 0.8f, 1f)) {
            val color = java.awt.Color.HSBtoRGB(hue / 360f, saturation, brightness)
            InteriorStyle.entries.forEach { interior ->
                val skin = ConsoleSkin(ConsoleModel.LITE, color, interior)
                val contrast = ConsoleSkin.contrast(skin.labelColor, skin.bodyColor)
                assertTrue("Contrast is $contrast for ${skin.serialize()}", contrast >= 3f)
            }
        }
    }
}

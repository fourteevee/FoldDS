package me.magnum.melonds.foldds.password

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PasswordReaderTest {

    private val reader = PasswordReader()

    @Test
    fun `reads every character of the alphabet`() {
        val text = (RescuePassword.ALPHABET + RescuePassword.ALPHABET.reversed()).take(RescuePassword.LENGTH)
        assertEquals(text, reader.read(PasswordPictures.photo(text, Random(1)))?.text)
    }

    @Test
    fun `reads random passwords in bad photos`() {
        val wrong = (0 until 40).toList().parallelStream().filter { seed ->
            val random = Random(seed)
            val text = PasswordPictures.randomText(random)
            reader.read(PasswordPictures.photo(text, random))?.text != text
        }.toList()
        assertTrue("Misread: $wrong", wrong.isEmpty())
    }

    @Test
    fun `reads photos in any direction`() {
        val text = PasswordPictures.randomText(Random(5))
        val photo = PasswordPictures.photo(text, Random(5))
        for (turns in 0..3) {
            val turned = photo.turned(turns)
            // Random characters aren't a valid password, so it must tell the right direction from how well it can read them
            assertEquals("$turns quarter turns", text, reader.readTurned(turned)?.text)
        }
    }

    @Test
    fun `finds nothing where there is no password`() {
        val random = Random(3)
        val noise = GrayImage(800, 600, FloatArray(800 * 600) { random.nextFloat() })
        val stripes = GrayImage(800, 600, FloatArray(800 * 600) { if (it / 800 % 40 < 3) 1f else 0.1f })
        assertNull(reader.read(noise))
        assertNull(reader.read(stripes))
        assertNull(reader.read(GrayImage(40, 30, FloatArray(40 * 30))))
    }

    @Test
    fun `turning a picture four times gives the same one`() {
        val image = GrayImage(3, 2, floatArrayOf(1f, 2f, 3f, 4f, 5f, 6f))
        assertEquals(listOf(4f, 1f, 5f, 2f, 6f, 3f), image.turned(1).pixels.toList())
        assertEquals(image.pixels.toList(), image.turned(1).turned(3).pixels.toList())
        assertEquals(image.turned(2).pixels.toList(), image.turned(1).turned(1).pixels.toList())
    }
}

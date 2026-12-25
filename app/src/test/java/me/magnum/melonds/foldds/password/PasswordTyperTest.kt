package me.magnum.melonds.foldds.password

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PasswordTyperTest {

    /** Follows the rules of the game's keyboard */
    private class SimulatedGame(private val isInserting: Boolean = false, private val framesPerUpdate: Int = 1, var isTouchEnabled: Boolean = true, var isOpen: Boolean = true) : PasswordTyper.Game {
        val entry = CharArray(RescuePassword.LENGTH) { PasswordEntryScreen.EMPTY }
        private var position = 0
        private var cooldown = 0
        private var wasTouched = false
        /** Taps that get lost, by their number */
        var lostTaps = emptySet<Int>()
        private var taps = 0
        /** How many of the next pictures are black, because the game is asleep */
        var blackPictures = 0

        override suspend fun captureTouchScreen(): GrayImage {
            if (blackPictures > 0) {
                blackPictures--
                return GrayImage(256, 192, FloatArray(256 * 192))
            }
            val pixels = FloatArray(256 * 192) { 0.14f }
            val set = { x: Int, y: Int, value: Float -> pixels[y * 256 + x] = value }
            if (isOpen) {
                RescuePassword.ALPHABET.forEach { character ->
                    val (x, y) = PasswordEntryScreen.getKey(character)
                    PasswordPictures.draw(set, character, x - 6, y - 5)
                }
                entry.forEachIndexed { index, character ->
                    val lineY = 43 + index / 18 * 15 + if (index % 18 / 6 == 1) 2 else 0
                    val left = 10 + index % 18 * 13
                    for (x in left until left + 13) set(x, lineY, 0.98f)
                    if (character != PasswordEntryScreen.EMPTY) PasswordPictures.draw(set, character, left + 2, lineY - 11)
                }
            }
            return GrayImage(256, 192, pixels)
        }

        override suspend fun tapTouchScreen(coordinates: IntArray, holdFrames: Int, gapFrames: Int) {
            coordinates.toList().chunked(2).forEach { (x, y) ->
                val isLost = taps++ in lostTaps
                repeat(gapFrames) { onFrame(null, it) }
                repeat(holdFrames) { onFrame(if (isLost) null else x to y, gapFrames + it) }
            }
        }

        private fun onFrame(touch: Pair<Int, Int>?, frame: Int) {
            if (frame % framesPerUpdate != 0) return
            if (cooldown > 0) cooldown--
            val isNewTouch = touch != null && !wasTouched
            wasTouched = touch != null
            if (!isNewTouch || !isTouchEnabled) return
            val (x, y) = touch
            if (y < 80) {
                val row = if (y > 61) 2 else if (y > 46) 1 else 0
                val touched = row * 18 + (x - 11) / 13
                if (touched <= entry.indexOf(PasswordEntryScreen.EMPTY).let { if (it < 0) entry.size - 1 else it }) position = touched
            } else if (cooldown == 0) {
                val character = RescuePassword.ALPHABET.first { PasswordEntryScreen.getKey(it).let { (keyX, keyY) -> (keyX - 35) / 15 == (x - 35) / 15 && (keyY - 99) / 13 == (y - 99) / 13 } }
                if (isInserting) entry.copyInto(entry, position + 1, position, entry.size - 1)
                entry[position] = character
                if (position < entry.size - 1) position++
                cooldown = 5
            }
        }
    }

    private val password = PasswordPictures.randomText(Random(1))

    private fun type(game: SimulatedGame) = runBlocking { PasswordTyper(game).type(password) }

    @Test
    fun `types into an empty field`() {
        listOf(false, true).forEach { isInserting ->
            // The game's menus may be updated only every other frame
            listOf(1, 2).forEach { framesPerUpdate ->
                val game = SimulatedGame(isInserting, framesPerUpdate)
                assertEquals(PasswordTyper.Result.TYPED, type(game))
                assertEquals(password, String(game.entry))
            }
        }
    }

    @Test
    fun `replaces what was there before`() {
        listOf(false, true).forEach { isInserting ->
            listOf(3, 54).forEach { length ->
                val game = SimulatedGame(isInserting)
                PasswordPictures.randomText(Random(2)).take(length).forEachIndexed { index, character -> game.entry[index] = character }
                assertEquals(PasswordTyper.Result.TYPED, type(game))
                assertEquals(password, String(game.entry))
            }
        }
    }

    @Test
    fun `tries again when the game misses a tap`() {
        val game = SimulatedGame().apply { lostTaps = setOf(20, 80) }
        assertEquals(PasswordTyper.Result.TYPED, type(game))
        assertEquals(password, String(game.entry))
    }

    @Test
    fun `waits until the game wakes up`() {
        val game = SimulatedGame().apply { blackPictures = 3 }
        assertEquals(PasswordTyper.Result.TYPED, type(game))
        assertEquals(password, String(game.entry))
    }

    @Test
    fun `gives up when the game always misses taps`() {
        assertEquals(PasswordTyper.Result.FAILED, type(SimulatedGame().apply { lostTaps = setOf(20, 80, 140) }))
    }

    @Test
    fun `notices that the game ignores the touch screen`() {
        assertEquals(PasswordTyper.Result.TAPS_IGNORED, type(SimulatedGame(isTouchEnabled = false)))
    }

    @Test
    fun `doesn't touch anything unless the password screen is open`() {
        val game = SimulatedGame(isOpen = false)
        assertEquals(PasswordTyper.Result.SCREEN_NOT_OPEN, type(game))
        assertEquals("", String(game.entry).trim())
    }

    @Test
    fun `finds the password screen while the game is still drawing it`() = runBlocking {
        assertTrue(PasswordTyper(SimulatedGame().apply { blackPictures = 3 }).isScreenOpen())
        assertFalse(PasswordTyper(SimulatedGame(isOpen = false)).isScreenOpen())
    }

    @Test
    fun `reads the entered characters`() = runBlocking {
        val game = SimulatedGame()
        password.take(20).forEachIndexed { index, character -> game.entry[index] = character }
        assertEquals(password.take(20).padEnd(RescuePassword.LENGTH), PasswordEntryScreen.read(game.captureTouchScreen()))
        assertNull(PasswordEntryScreen.read(GrayImage(256, 192, FloatArray(256 * 192) { 1f })))
    }
}

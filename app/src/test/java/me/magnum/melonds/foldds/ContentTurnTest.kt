package me.magnum.melonds.foldds

import org.junit.Assert.assertEquals
import org.junit.Test

class ContentTurnTest {

    private val upright = 0
    private val turnedRight = 90
    private val turnedLeft = 270
    private val unknown = -1

    @Test
    fun `without auto-rotate, the console follows the direction in which the phone is turned`() {
        val selector = ContentTurn.Selector()
        selector.onPhoneTurned(turnedRight)
        // The phone turned clockwise, so the content must turn counterclockwise to stay upright
        assertEquals(3, selector.select(displayQuarters = 0))
        selector.onPhoneTurned(turnedLeft)
        assertEquals(1, selector.select(displayQuarters = 0))
    }

    @Test
    fun `nothing is turned when the system already did it`() {
        val selector = ContentTurn.Selector()
        // Display.getRotation is ROTATION_270 for a phone that was turned clockwise
        selector.onPhoneTurned(turnedRight)
        assertEquals(0, selector.select(displayQuarters = 3))
        selector.onPhoneTurned(turnedLeft)
        assertEquals(0, selector.select(displayQuarters = 1))
    }

    @Test
    fun `the console is turned around when the system is locked in the opposite direction`() {
        val selector = ContentTurn.Selector()
        selector.onPhoneTurned(turnedLeft)
        assertEquals(2, selector.select(displayQuarters = 3))
    }

    @Test
    fun `the system is trusted while it is unknown how the phone is held`() {
        val selector = ContentTurn.Selector()
        selector.onPhoneTurned(unknown)
        assertEquals(0, selector.select(displayQuarters = 1))
        assertEquals(0, selector.select(displayQuarters = 3))
        assertEquals(3, selector.select(displayQuarters = 0))
    }

    @Test
    fun `holding the phone upright or flat keeps the last direction`() {
        val selector = ContentTurn.Selector()
        selector.onPhoneTurned(turnedLeft)
        listOf(upright, unknown, 180).forEach {
            selector.onPhoneTurned(it)
            assertEquals(1, selector.select(displayQuarters = 0))
        }
    }

    @Test
    fun `small tilts do not flip the console`() {
        val selector = ContentTurn.Selector()
        for (degrees in 0 until 360) {
            selector.onPhoneTurned(turnedRight)
            selector.onPhoneTurned(degrees)
            assertEquals("$degrees degrees", if (degrees in 240..300) 1 else 3, selector.select(displayQuarters = 0))
        }
    }

    @Test
    fun `a fixed direction ignores how the phone is held`() {
        val selector = ContentTurn.Selector()
        selector.fixedQuarter = 1
        for (degrees in listOf(upright, turnedRight, turnedLeft, unknown)) {
            selector.onPhoneTurned(degrees)
            assertEquals(3, selector.select(displayQuarters = 0))
        }
        // The way it is held was still followed in the meantime
        selector.onPhoneTurned(turnedLeft)
        selector.fixedQuarter = null
        assertEquals(1, selector.select(displayQuarters = 0))
    }

    @Test
    fun `the console is always sideways on the phone`() {
        val selector = ContentTurn.Selector()
        for (degrees in listOf(unknown, 0, 90, 180, 270)) for (display in 0..3) {
            selector.onPhoneTurned(degrees)
            assertEquals(1, (selector.select(display) + display) % 2)
        }
    }

    @Test
    fun `points of the window are found in the turned content`() {
        // Top left corner of a window with 200x300
        assertEquals(0 to 0, ContentTurn.toContent(0, 0, 200, 300, 0))
        assertEquals(0 to 200, ContentTurn.toContent(0, 0, 200, 300, 1))
        assertEquals(200 to 300, ContentTurn.toContent(0, 0, 200, 300, 2))
        assertEquals(300 to 0, ContentTurn.toContent(0, 0, 200, 300, 3))
        // A vertical crease that is not exactly in the middle
        assertEquals(90, ContentTurn.toContent(90, 150, 200, 300, 3).second)
        assertEquals(110, ContentTurn.toContent(90, 150, 200, 300, 1).second)
    }

    @Test
    fun `points of the content can be converted back`() {
        for (turns in 0..3) {
            val (x, y) = ContentTurn.toContent(30, 170, 200, 300, turns)
            assertEquals(30 to 170, ContentTurn.toWindow(x, y, 200, 300, turns))
        }
    }
}

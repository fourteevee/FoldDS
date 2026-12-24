package me.magnum.melonds.common.vibration

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TouchVibrationTest {

    @Test
    fun `pressing and releasing feel different`() {
        assertEquals(TouchVibration.PRESS, TouchVibration.forChange(isMoving = false, wasAnyPressed = false, isAnyPressed = true, hasNewPresses = true, hasReleases = false))
        assertEquals(TouchVibration.RELEASE, TouchVibration.forChange(isMoving = false, wasAnyPressed = true, isAnyPressed = false, hasNewPresses = false, hasReleases = true))
    }

    @Test
    fun `a second finger is a full press`() {
        assertEquals(TouchVibration.PRESS, TouchVibration.forChange(isMoving = false, wasAnyPressed = true, isAnyPressed = true, hasNewPresses = true, hasReleases = false))
        assertEquals(TouchVibration.RELEASE, TouchVibration.forChange(isMoving = false, wasAnyPressed = true, isAnyPressed = true, hasNewPresses = false, hasReleases = true))
    }

    @Test
    fun `changing direction is a single light vibration`() {
        assertEquals(TouchVibration.SLIDE, TouchVibration.forChange(isMoving = true, wasAnyPressed = true, isAnyPressed = true, hasNewPresses = true, hasReleases = true))
        assertEquals(TouchVibration.SLIDE, TouchVibration.forChange(isMoving = true, wasAnyPressed = true, isAnyPressed = true, hasNewPresses = true, hasReleases = false))
        assertNull(TouchVibration.forChange(isMoving = true, wasAnyPressed = true, isAnyPressed = true, hasNewPresses = false, hasReleases = true))
    }

    @Test
    fun `sliding on and off the buttons is like pressing them`() {
        assertEquals(TouchVibration.PRESS, TouchVibration.forChange(isMoving = true, wasAnyPressed = false, isAnyPressed = true, hasNewPresses = true, hasReleases = false))
        assertEquals(TouchVibration.RELEASE, TouchVibration.forChange(isMoving = true, wasAnyPressed = true, isAnyPressed = false, hasNewPresses = false, hasReleases = true))
    }

    @Test
    fun `nothing vibrates while nothing changes`() {
        assertNull(TouchVibration.forChange(isMoving = true, wasAnyPressed = true, isAnyPressed = true, hasNewPresses = false, hasReleases = false))
    }
}

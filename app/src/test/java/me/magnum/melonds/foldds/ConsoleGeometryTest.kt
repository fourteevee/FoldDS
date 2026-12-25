package me.magnum.melonds.foldds

import me.magnum.melonds.domain.model.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsoleGeometryTest {

    private fun overlap(a: Rect, b: Rect) = a.x < b.right && b.x < a.right && a.y < b.bottom && b.y < a.bottom

    @Test
    fun `screens fill both halves of the Pixel 10 Pro Fold and meet at the crease`() {
        ConsoleModel.entries.forEach { model ->
            val geometry = ConsoleGeometry.compute(2152, 2076, 1038, model)
            assertEquals(Rect(384, 0, 1384, 1038), geometry.topScreen)
            assertEquals(Rect(384, 1038, 1384, 1038), geometry.bottomScreen)
        }
    }

    @Test
    fun `controls stay in the bottom half without touching each other or the screens`() {
        val windows = listOf(Triple(2152, 2076, 1038), Triple(1840, 2208, 1104), Triple(2076, 2152, 1076), Triple(2152, 2040, 1002))
        windows.forEach { (width, height, crease) ->
            val window = Rect(0, 0, width, height)
            ConsoleModel.entries.forEach { model ->
                val geometry = ConsoleGeometry.compute(width, height, crease, model)
                geometry.controls.forEachIndexed { index, control ->
                    assertTrue("$model $control outside of $window", window.contains(control))
                    assertTrue("$model $control above the crease", control.y >= crease)
                    assertFalse("$model $control covers the screen", overlap(control, geometry.bottomScreen))
                    geometry.controls.drop(index + 1).forEach { other ->
                        assertFalse("$model $control overlaps $other", overlap(control, other))
                    }
                }
            }
        }
    }

    @Test
    fun `small buttons keep their distance from the big ones`() {
        ConsoleModel.entries.forEach { model ->
            val geometry = ConsoleGeometry.compute(2152, 2076, 1038, model)
            listOf(geometry.menu, geometry.fastForward, geometry.start, geometry.select).forEach { small ->
                listOf(geometry.dpad, geometry.faceButtons).forEach { big ->
                    val gap = maxOf(small.y - big.bottom, big.y - small.bottom)
                    // About 7 mm on the inner display
                    assertTrue("$model $small is only $gap pixels from $big", gap >= 100)
                }
            }
        }
    }

    @Test
    fun `controls avoid the camera hole in every corner`() {
        val hole = 170
        val corners = listOf(Rect(0, 0, hole, hole), Rect(2152 - hole, 0, hole, hole), Rect(0, 2076 - hole, hole, hole), Rect(2152 - hole, 2076 - hole, hole, hole))
        ConsoleModel.entries.forEach { model ->
            val geometry = ConsoleGeometry.compute(2152, 2076, 1038, model)
            geometry.controls.forEach { control ->
                corners.forEach { assertFalse("$model $control is under the camera", overlap(control, it)) }
            }
        }
    }

    @Test
    fun `screens keep the exact DS aspect ratio`() {
        listOf(2152 to 2076, 1840 to 2208, 1999 to 1777, 2076 to 2152).forEach { (width, height) ->
            val geometry = ConsoleGeometry.compute(width, height, height / 2, ConsoleModel.LITE)
            assertEquals(geometry.topScreen.width * 3, geometry.topScreen.height * 4)
        }
    }

    @Test
    fun `an impossible crease position falls back to the middle`() {
        assertEquals(1038, ConsoleGeometry.compute(2152, 2076, 0, ConsoleModel.LITE).creaseY)
    }
}

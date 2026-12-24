package me.magnum.melonds.foldds

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LidControllerTest {

    private class FakeHost : LidController.Host {
        var now = 0L
        private var pending: Pair<Long, () -> Unit>? = null

        var switchClosed = false
        var lid = "hidden"
        var gameRunning = true
        var screenHeld = true
        val lidChanges = mutableListOf<Pair<Long, Boolean>>()

        override fun setConsoleLidClosed(closed: Boolean) { switchClosed = closed; lidChanges += now to closed }
        override fun showLid() { lid = "visible" }
        override fun fadeLidToBlack() { lid = "black" }
        override fun hideLid() { lid = "hidden" }
        override fun pauseGame() { gameRunning = false }
        override fun resumeGame() { gameRunning = true }
        override fun setKeepScreenOn(keepOn: Boolean) { screenHeld = keepOn }
        override fun schedule(delayMs: Long, action: () -> Unit) { pending = (now + delayMs) to action }
        override fun cancelScheduled() { pending = null }

        fun advance(ms: Long) {
            val target = now + ms
            while (true) {
                val next = pending?.takeIf { it.first <= target } ?: break
                pending = null
                now = next.first
                next.second()
            }
            now = target
        }
    }

    private val host = FakeHost()
    private val controller = LidController(host) { host.now }.apply {
        onActivityResumed()
        onGameLoaded(true)
    }

    @Test
    fun `folding shows the lid while the game reacts and then sleeps`() {
        controller.onLidChanged(true)
        assertTrue(host.switchClosed)
        assertEquals("visible", host.lid)
        assertTrue(host.gameRunning)
        assertFalse(controller.mustStayPaused)

        host.advance(LidController.LID_VISIBLE_MS)
        assertFalse(host.gameRunning)
        assertEquals("black", host.lid)
        assertFalse(host.screenHeld)
        assertTrue(controller.mustStayPaused)
        assertTrue(host.switchClosed)
    }

    @Test
    fun `unfolding after sleeping resumes the game with the lid open`() {
        controller.onLidChanged(true)
        host.advance(60_000)
        controller.onLidChanged(false)
        assertEquals("hidden", host.lid)
        assertTrue(host.gameRunning)
        assertTrue(host.screenHeld)
        assertFalse(host.switchClosed)
    }

    @Test
    fun `a quick fold is held long enough for the game to notice`() {
        controller.onLidChanged(true)
        host.advance(200)
        controller.onLidChanged(false)
        assertEquals("hidden", host.lid)
        assertTrue(host.switchClosed)
        host.advance(LidController.MIN_CLOSED_RUN_MS)
        assertFalse(host.switchClosed)
        assertEquals(LidController.MIN_CLOSED_RUN_MS, host.lidChanges[1].first)
    }

    @Test
    fun `game still sees the lid when the phone locks immediately`() {
        controller.onLidChanged(true)
        controller.onActivityPaused()
        host.advance(60_000)
        controller.onLidChanged(false)
        assertTrue(host.switchClosed)
        controller.onActivityResumed()
        assertTrue(host.switchClosed)
        host.advance(LidController.MIN_CLOSED_RUN_MS)
        assertFalse(host.switchClosed)
    }

    @Test
    fun `game still sees the lid when the app resumes before the hinge reports that it opened`() {
        controller.onLidChanged(true)
        controller.onActivityPaused()
        host.advance(60_000)
        controller.onActivityResumed()
        controller.onLidChanged(false)
        assertTrue(host.switchClosed)
        host.advance(LidController.MIN_CLOSED_RUN_MS)
        assertFalse(host.switchClosed)
        assertTrue(host.gameRunning)
    }

    @Test
    fun `tapping the black screen shows the lid again without waking the game`() {
        controller.onLidChanged(true)
        host.advance(10_000)
        controller.onLidTapped()
        assertEquals("visible", host.lid)
        assertFalse(host.gameRunning)
        host.advance(LidController.LID_VISIBLE_MS)
        assertEquals("black", host.lid)
    }

    @Test
    fun `folding again while the lid is being released keeps it closed`() {
        controller.onLidChanged(true)
        host.advance(100)
        controller.onLidChanged(false)
        host.advance(100)
        controller.onLidChanged(true)
        host.advance(2000)
        assertTrue(host.switchClosed)
        assertEquals("visible", host.lid)
    }

    @Test
    fun `nothing is sent to the console without a game`() {
        val emptyHost = FakeHost()
        val empty = LidController(emptyHost) { emptyHost.now }
        empty.onActivityResumed()
        empty.onLidChanged(true)
        emptyHost.advance(10_000)
        empty.onLidChanged(false)
        assertTrue(emptyHost.lidChanges.isEmpty())
        assertEquals("hidden", emptyHost.lid)
    }

    @Test
    fun `starting a game while folded closes its lid`() {
        val foldedHost = FakeHost()
        val folded = LidController(foldedHost) { foldedHost.now }
        folded.onActivityResumed()
        folded.onLidChanged(true)
        folded.onGameLoaded(true)
        assertTrue(foldedHost.switchClosed)
        folded.onLidChanged(false)
        foldedHost.advance(LidController.MIN_CLOSED_RUN_MS)
        assertFalse(foldedHost.switchClosed)
    }
}

class LidDetectorTest {

    @Test
    fun `stays open at every playing angle`() {
        val detector = LidDetector()
        (180 downTo 16).forEach { angle ->
            detector.onHingeAngle(angle.toFloat())
            assertFalse("Closed at $angle", detector.isClosed)
        }
        assertTrue(detector.onHingeAngle(15f))
        assertTrue(detector.isClosed)
    }

    @Test
    fun `doesn't flicker around the limit`() {
        val detector = LidDetector()
        detector.onHingeAngle(10f)
        assertFalse(detector.onHingeAngle(20f))
        assertFalse(detector.onHingeAngle(14f))
        assertFalse(detector.onHingeAngle(29f))
        assertTrue(detector.onHingeAngle(31f))
        assertFalse(detector.isClosed)
    }

    @Test
    fun `cover display always means closed`() {
        val detector = LidDetector()
        detector.onHingeAngle(35f)
        assertTrue(detector.onDisplayChanged(isOnCoverDisplay = true))
        assertTrue(detector.isClosed)
        assertTrue(detector.onDisplayChanged(isOnCoverDisplay = false))
        assertFalse(detector.isClosed)
    }

    @Test
    fun `works without a hinge sensor`() {
        val detector = LidDetector()
        assertTrue(detector.onDisplayChanged(isOnCoverDisplay = true))
        assertTrue(detector.onDisplayChanged(isOnCoverDisplay = false))
        assertFalse(detector.isClosed)
    }
}

class PosturePolicyTest {
    private fun policy(landscape: Boolean, crease: Boolean?, half: Boolean) = PosturePolicy.desiredOrientation(landscape, crease, half)

    @Test
    fun `turns the console so that the crease is between both screens`() {
        assertEquals(PosturePolicy.Orientation.SENSOR_LANDSCAPE, policy(landscape = false, crease = false, half = false))
        assertEquals(PosturePolicy.Orientation.SENSOR_PORTRAIT, policy(landscape = true, crease = false, half = false))
    }

    @Test
    fun `keeps the rotation while partially folded`() {
        assertEquals(PosturePolicy.Orientation.LOCKED, policy(landscape = true, crease = true, half = true))
        assertEquals(PosturePolicy.Orientation.SENSOR_LANDSCAPE, policy(landscape = true, crease = true, half = false))
    }

    @Test
    fun `lid is shown in landscape`() {
        assertEquals(PosturePolicy.Orientation.SENSOR_LANDSCAPE, policy(landscape = false, crease = null, half = false))
    }

    @Test
    fun `follows the system when the display ignores requests`() {
        assertEquals(PosturePolicy.Orientation.SYSTEM, PosturePolicy.desiredOrientation(isWindowLandscape = false, isCreaseHorizontal = false, isHalfOpened = true, areRequestsIgnored = true))
    }

    @Test
    fun `tells the inner display apart from the cover`() {
        // Pixel 10 Pro Fold. The crease may still be the one of the previous display
        assertFalse(PosturePolicy.isCoverDisplay(2076, 2152, 2.4375f, 2076, 2152, creaseLength = null))
        assertTrue(PosturePolicy.isCoverDisplay(1080, 2364, 2.4375f, 1080, 2364, creaseLength = null))
        assertTrue(PosturePolicy.isCoverDisplay(1080, 2364, 2.4375f, 1080, 2364, creaseLength = 2152))
    }

    @Test
    fun `inner display of a flip phone is not a cover`() {
        assertFalse(PosturePolicy.isCoverDisplay(1080, 2640, 2.625f, 1080, 2640, creaseLength = 1080))
        // Right after rotating, before the new crease is known
        assertFalse(PosturePolicy.isCoverDisplay(2640, 1080, 2.625f, 2640, 1080, creaseLength = 1080))
        assertTrue(PosturePolicy.isCoverDisplay(720, 748, 2.625f, 720, 748, creaseLength = 1080))
    }

    @Test
    fun `detects windows that were shrunk instead of rotated`() {
        assertEquals(true, PosturePolicy.isShrunk(2076, 1384, 2076, 2152))
        assertEquals(false, PosturePolicy.isShrunk(2076, 2152, 2076, 2152))
        assertEquals(false, PosturePolicy.isShrunk(2152, 2076, 2152, 2076))
        // Just unfolded, with the window still in the size of the cover display
        assertEquals(false, PosturePolicy.isShrunk(2364, 1080, 2076, 2152))
        // In the middle of a rotation
        assertEquals(false, PosturePolicy.isShrunk(2152, 2076, 2076, 2152))
    }

    @Test
    fun `the direction of the crease does not depend on how the window is rotated`() {
        assertEquals(true, PosturePolicy.isCreaseVerticalWhenUpright(2152, 2076, 2152))
        // Phones that fold into a square
        assertEquals(false, PosturePolicy.isCreaseVerticalWhenUpright(1080, 1080, 2640))
        // Window that was shrunk by the system
        assertEquals(null, PosturePolicy.isCreaseVerticalWhenUpright(1400, 2076, 2152))
    }
}

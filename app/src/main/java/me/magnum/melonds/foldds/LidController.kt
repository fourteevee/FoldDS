package me.magnum.melonds.foldds

/**
 * Decides whether the phone is shut. The hinge angle is the main source, but the moment at which the system moves the app to the cover display doesn't depend on the app, so being
 * on the cover display always counts as shut.
 */
class LidDetector {
    private var hingeAngle: Float? = null
    private var isOnCoverDisplay = false

    var isClosed = false
        private set

    /** @return whether [isClosed] changed */
    fun onHingeAngle(angle: Float): Boolean {
        hingeAngle = angle
        return update()
    }

    /** @return whether [isClosed] changed */
    fun onDisplayChanged(isOnCoverDisplay: Boolean): Boolean {
        this.isOnCoverDisplay = isOnCoverDisplay
        return update()
    }

    private fun update(): Boolean {
        val angle = hingeAngle
        val closed = when {
            isOnCoverDisplay -> true
            angle == null -> false
            // Different thresholds for closing and opening so that a hinge resting near the limit doesn't flicker between both
            isClosed -> angle < OPEN_ANGLE
            else -> angle <= CLOSE_ANGLE
        }
        val changed = closed != isClosed
        isClosed = closed
        return changed
    }

    companion object {
        const val CLOSE_ANGLE = 15f
        const val OPEN_ANGLE = 30f
    }
}

/**
 * Runs the lid sequence. When the phone is shut the game is told about it, the lid artwork is shown for [LID_VISIBLE_MS] while the game reacts, and then the game is paused and the
 * screen goes black so that the phone can lock. Opening the phone reverses everything.
 *
 * Has no Android dependencies. All methods must be called from the same thread.
 */
class LidController(private val host: Host, private val clock: () -> Long) {

    interface Host {
        /** Sets the state of the emulated lid switch. */
        fun setConsoleLidClosed(closed: Boolean)
        fun showLid()
        fun fadeLidToBlack()
        fun hideLid()
        fun pauseGame()
        fun resumeGame()
        fun setKeepScreenOn(keepOn: Boolean)
        fun schedule(delayMs: Long, action: () -> Unit)
        fun cancelScheduled()
    }

    private var isLidClosed = false
    private var isGameLoaded = false
    private var isResumed = false

    private var isConsoleLidClosed = false
    private var isAsleep = false

    // Time that the game spent running with the lid closed. Used to make sure that games always have the time to notice it
    private var closedRunTime = 0L
    private var closedRunStart: Long? = null

    /** Whether the game must not be resumed right now because the phone is shut and already went to sleep. */
    val mustStayPaused get() = isLidClosed && isAsleep

    val isClosed get() = isLidClosed

    fun onLidChanged(closed: Boolean) {
        if (closed == isLidClosed) return
        isLidClosed = closed
        host.cancelScheduled()
        if (closed) onClosed() else onOpened()
    }

    /** Must be called when a game starts or stops running. */
    fun onGameLoaded(loaded: Boolean) {
        if (loaded == isGameLoaded) return
        isGameLoaded = loaded
        isConsoleLidClosed = false
        closedRunTime = 0
        closedRunStart = null
        if (loaded && isLidClosed) {
            // Started while the phone is shut
            host.cancelScheduled()
            onClosed()
        }
    }

    fun onActivityResumed() {
        isResumed = true
        if (isLidClosed) {
            host.cancelScheduled()
            if (isAsleep) wakeLidBriefly() else onClosed()
        } else {
            if (isConsoleLidClosed) {
                releaseConsoleLid()
            }
        }
    }

    fun onActivityPaused() {
        stopClosedRunTimer()
        isResumed = false
        host.cancelScheduled()
        if (isLidClosed) {
            isAsleep = true
        }
    }

    /** The user touched the cover display while the phone is shut. */
    fun onLidTapped() {
        if (isLidClosed && isAsleep && isResumed) {
            host.cancelScheduled()
            wakeLidBriefly()
        }
    }

    private fun onClosed() {
        isAsleep = false
        host.showLid()
        if (isGameLoaded && !isConsoleLidClosed) {
            isConsoleLidClosed = true
            closedRunTime = 0
            host.setConsoleLidClosed(true)
        }
        if (isResumed) {
            startClosedRunTimer()
            host.setKeepScreenOn(true)
            host.schedule(LID_VISIBLE_MS, ::sleep)
        }
    }

    private fun sleep() {
        stopClosedRunTimer()
        isAsleep = true
        if (isGameLoaded) {
            host.pauseGame()
        }
        host.fadeLidToBlack()
        host.setKeepScreenOn(false)
    }

    private fun wakeLidBriefly() {
        host.showLid()
        host.schedule(LID_VISIBLE_MS) { host.fadeLidToBlack() }
    }

    private fun onOpened() {
        stopClosedRunTimer()
        val wasAsleep = isAsleep
        isAsleep = false
        host.hideLid()
        if (isResumed) {
            host.setKeepScreenOn(true)
            if (isGameLoaded && wasAsleep) {
                host.resumeGame()
            }
            releaseConsoleLid()
        }
        // When not resumed, the lid is released in onActivityResumed
    }

    /**
     * Opens the emulated lid. If the system paused the app before the game had a chance to notice that the lid was closed, keeps it closed for a little longer. Some games use the
     * lid in puzzles, and those would never see it otherwise.
     */
    private fun releaseConsoleLid() {
        if (!isConsoleLidClosed) return
        val remaining = MIN_CLOSED_RUN_MS - closedRunTime
        if (remaining <= 0) {
            openConsoleLid()
        } else {
            host.schedule(remaining, ::openConsoleLid)
        }
    }

    private fun openConsoleLid() {
        if (!isConsoleLidClosed) return
        isConsoleLidClosed = false
        closedRunTime = 0
        host.setConsoleLidClosed(false)
    }

    private fun startClosedRunTimer() {
        if (isConsoleLidClosed && closedRunStart == null) {
            closedRunStart = clock()
        }
    }

    private fun stopClosedRunTimer() {
        closedRunStart?.let { closedRunTime += clock() - it }
        closedRunStart = null
    }

    companion object {
        const val LID_VISIBLE_MS = 4000L
        const val MIN_CLOSED_RUN_MS = 750L
    }
}

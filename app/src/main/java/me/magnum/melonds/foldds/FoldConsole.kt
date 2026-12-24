package me.magnum.melonds.foldds

import android.animation.ValueAnimator
import android.content.pm.ActivityInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.DisplayMetrics
import android.util.Size
import android.view.OrientationEventListener
import android.view.Surface
import android.view.WindowManager
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import androidx.core.view.isVisible
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowLayoutInfo
import androidx.window.layout.WindowMetricsCalculator
import me.magnum.melonds.domain.model.input.SoftInputBehaviour
import me.magnum.melonds.domain.model.layout.LayoutComponent
import me.magnum.melonds.domain.model.layout.PositionedLayoutComponent
import me.magnum.melonds.domain.model.layout.ScreenLayout
import me.magnum.melonds.ui.emulator.model.RuntimeInputLayoutConfiguration

/**
 * Turns the emulator screen into a DS that opens and closes with the phone. Connects the hinge sensor and the window's crease to the views and to the emulated console.
 */
class FoldConsole(
    private val activity: AppCompatActivity,
    private val shellView: ConsoleShellView,
    private val lidView: LidView,
    private val host: Host,
) : SensorEventListener {

    interface Host {
        /** Sets the state of the emulated lid switch. */
        fun setConsoleLidClosed(closed: Boolean)
        fun pauseGame()
        fun resumeGame()
        fun hasOpenDialogs(): Boolean
        /** Dialogs are shown in their own window, so they would stay on top of the lid. */
        fun closeDialogs()
        /** The layout must be created again because something that affects it changed. */
        fun onConsoleChanged()
        /** The content must be shown with a different [quarterTurns]. */
        fun onConsoleTurned()
    }

    private val sensorManager = activity.getSystemService<SensorManager>()
    private val hingeSensor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) sensorManager?.getDefaultSensor(Sensor.TYPE_HINGE_ANGLE) else null

    /** Phones without a hinge use the emulator's regular layouts. */
    val isSupported = hingeSensor != null

    private val handler = Handler(Looper.getMainLooper())
    private val lidDetector = LidDetector()
    private var crease: FoldingFeature? = null
    private var lidAnimator: ValueAnimator? = null

    private val turnSelector = ContentTurn.Selector()
    private val turnListener = object : OrientationEventListener(activity) {
        override fun onOrientationChanged(orientation: Int) {
            turnSelector.onPhoneTurned(orientation)
            updateTurn()
        }
    }

    /** How far the content must be turned in the window. See [ContentTurn]. */
    var quarterTurns = 0
        private set

    /** Whether [rotation] makes any difference in this phone. */
    val canTurn get() = isSupported && areOrientationRequestsIgnored && isCreaseVerticalWhenUpright

    var rotation = RotationSetting.Rotation.AUTOMATIC
        set(value) {
            field = value
            turnSelector.fixedQuarter = when (value) {
                RotationSetting.Rotation.TURNED_RIGHT -> 1
                RotationSetting.Rotation.TURNED_LEFT -> 3
                else -> null
            }
            updateTurn()
        }

    var skin: ConsoleSkin = ConsoleSkin.DEFAULT
        set(value) {
            if (field != value) {
                field = value
                updateLidArtwork()
                host.onConsoleChanged()
            }
        }

    private val lidController = LidController(
        host = object : LidController.Host {
            override fun setConsoleLidClosed(closed: Boolean) = this@FoldConsole.host.setConsoleLidClosed(closed)

            override fun showLid() {
                updateLidArtwork()
                lidView.isVisible = true
                setCoverBrightness(null)
                fadeLidTo(1f)
            }

            override fun fadeLidToBlack() {
                // Black pixels are turned off in OLED displays
                fadeLidTo(0f) { setCoverBrightness(0f) }
            }

            override fun hideLid() {
                lidAnimator?.cancel()
                setCoverBrightness(null)
                lidView.isVisible = false
            }

            override fun pauseGame() = this@FoldConsole.host.pauseGame()

            override fun resumeGame() {
                if (!this@FoldConsole.host.hasOpenDialogs()) this@FoldConsole.host.resumeGame()
            }

            override fun setKeepScreenOn(keepOn: Boolean) {
                if (keepOn && !this@FoldConsole.host.hasOpenDialogs()) {
                    activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            override fun schedule(delayMs: Long, action: () -> Unit) {
                handler.postDelayed(action, delayMs)
            }

            override fun cancelScheduled() = handler.removeCallbacksAndMessages(null)
        },
        clock = SystemClock::uptimeMillis,
    )

    val isLidClosed get() = lidController.isClosed
    val mustGameStayPaused get() = lidController.mustStayPaused

    init {
        lidView.isVisible = false
        shellView.isVisible = false
        lidView.setOnClickListener { lidController.onLidTapped() }
        if (isSupported && !areOrientationRequestsIgnored) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    // region Lifecycle

    fun onStart() {
        if (!isSupported) return
        onDisplayChanged()
        turnListener.enable()
        // The sensor always reports its current value when it's registered
        sensorManager?.registerListener(this, hingeSensor, SensorManager.SENSOR_DELAY_NORMAL)
    }

    fun onStop() {
        if (!isSupported) return
        turnListener.disable()
        sensorManager?.unregisterListener(this)
    }

    fun onResume() {
        if (isSupported) lidController.onActivityResumed()
    }

    fun onPause() {
        if (isSupported) lidController.onActivityPaused()
    }

    fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        lidAnimator?.cancel()
    }

    fun onGameLoaded(loaded: Boolean) {
        if (isSupported) lidController.onGameLoaded(loaded)
    }

    // endregion

    // region Folding

    override fun onSensorChanged(event: SensorEvent) {
        if (lidDetector.onHingeAngle(event.values[0])) onLidMoved()
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
    }

    /** Must be called when the window may have moved to a different display. */
    fun onDisplayChanged() {
        if (!isSupported) return
        if (lidDetector.onDisplayChanged(isOnCoverDisplay())) onLidMoved()
        updateLidArtwork()
        updateOrientation()
        updateTurn()
    }

    fun onWindowLayoutChanged(layoutInfo: WindowLayoutInfo) {
        if (!isSupported) return
        val oldCrease = crease
        val newCrease = layoutInfo.displayFeatures.filterIsInstance<FoldingFeature>().firstOrNull()
        crease = newCrease
        if (lidDetector.onDisplayChanged(isOnCoverDisplay())) onLidMoved()
        updateOrientation()
        if (newCrease != null && !isOnCoverDisplay()) {
            val display = ContextCompat.getDisplayOrDefault(activity).mode
            val creaseLength = newCrease.bounds.let { maxOf(it.width(), it.height()) }
            PosturePolicy.isCreaseVerticalWhenUpright(creaseLength, display.physicalWidth, display.physicalHeight)?.let {
                isCreaseVerticalWhenUpright = it
            }
        }
        updateTurn()
        // Bending the phone also gets here. Creating the layout again releases every button, so only do it if the crease moved
        if (oldCrease?.bounds != newCrease?.bounds || oldCrease?.orientation != newCrease?.orientation) {
            host.onConsoleChanged()
        }
    }

    private fun onLidMoved() {
        if (lidDetector.isClosed) {
            host.closeDialogs()
        }
        lidController.onLidChanged(lidDetector.isClosed)
    }

    /** Size of the display in its current rotation. Window metrics can't be used for this because the system hides the real size from apps that it has shrunk. */
    private fun getDisplaySize(): Size {
        val display = ContextCompat.getDisplayOrDefault(activity)
        val mode = display.mode
        val isRotated = display.rotation == Surface.ROTATION_90 || display.rotation == Surface.ROTATION_270
        return if (isRotated) Size(mode.physicalHeight, mode.physicalWidth) else Size(mode.physicalWidth, mode.physicalHeight)
    }

    private fun isOnCoverDisplay(): Boolean {
        val size = getDisplaySize()
        val window = WindowMetricsCalculator.getOrCreate().computeCurrentWindowMetrics(activity).bounds
        return PosturePolicy.isCoverDisplay(
            displayWidth = size.width,
            displayHeight = size.height,
            density = DisplayMetrics.DENSITY_DEVICE_STABLE / DisplayMetrics.DENSITY_DEFAULT.toFloat(),
            windowWidth = window.width(),
            windowHeight = window.height(),
            creaseLength = crease?.bounds?.let { maxOf(it.width(), it.height()) },
        )
    }

    private fun updateOrientation() {
        val isOnCoverDisplay = isOnCoverDisplay()
        val crease = crease.takeUnless { isOnCoverDisplay }
        val bounds = WindowMetricsCalculator.getOrCreate().computeCurrentWindowMetrics(activity).bounds
        val display = getDisplaySize()
        if (!isOnCoverDisplay && !activity.isInMultiWindowMode && PosturePolicy.isShrunk(bounds.width(), bounds.height(), display.width, display.height)) {
            areOrientationRequestsIgnored = true
        }
        val orientation = PosturePolicy.desiredOrientation(
            isWindowLandscape = bounds.width() > bounds.height(),
            isCreaseHorizontal = crease?.let { it.orientation == FoldingFeature.Orientation.HORIZONTAL },
            isHalfOpened = crease?.state == FoldingFeature.State.HALF_OPENED,
            areRequestsIgnored = areOrientationRequestsIgnored && !isOnCoverDisplay,
        )
        val requested = when (orientation) {
            PosturePolicy.Orientation.SENSOR_LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            PosturePolicy.Orientation.SENSOR_PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            PosturePolicy.Orientation.LOCKED -> ActivityInfo.SCREEN_ORIENTATION_LOCKED
            PosturePolicy.Orientation.SYSTEM -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        if (activity.requestedOrientation != requested) {
            activity.requestedOrientation = requested
        }
    }

    private val isTurnedBySystem get() = rotation == RotationSetting.Rotation.SYSTEM || !canTurn || activity.isInMultiWindowMode || isOnCoverDisplay()

    /** How far the content is turned from the phone's upright position, for other screens that must look the same. Null if the system takes care of it. */
    val turnOnPhone: Int?
        get() = if (isTurnedBySystem) null else (quarterTurns + ContextCompat.getDisplayOrDefault(activity).rotation) % 4

    /** Must be called as soon as the display rotates, before anything is drawn. Otherwise the content is shown in the wrong direction for a moment. */
    fun updateTurn() {
        val turns = if (isTurnedBySystem) {
            0
        } else {
            turnSelector.select(ContextCompat.getDisplayOrDefault(activity).rotation)
        }
        if (turns != quarterTurns) {
            quarterTurns = turns
            host.onConsoleTurned()
        }
    }

    // endregion

    // region Open console

    /**
     * Replaces the components of the given layout with the ones of the console.
     *
     * @param width of the content, after turning it
     * @return null if the console can't be shown right now and the regular layout must be used
     */
    fun buildLayout(base: RuntimeInputLayoutConfiguration, width: Int, height: Int): RuntimeInputLayoutConfiguration? {
        if (!isSupported || width <= 0 || height <= 0 || isOnCoverDisplay() || activity.isInMultiWindowMode) {
            shellView.isVisible = false
            return null
        }

        val creaseY = getCreaseY(width, height) ?: (height / 2)
        val geometry = ConsoleGeometry.compute(width, height, creaseY, skin.model)
        shellView.setConsole(skin, geometry)
        shellView.isVisible = true

        val components = listOf(
            PositionedLayoutComponent(geometry.topScreen, LayoutComponent.TOP_SCREEN),
            PositionedLayoutComponent(geometry.bottomScreen, LayoutComponent.BOTTOM_SCREEN),
            PositionedLayoutComponent(geometry.dpad, LayoutComponent.DPAD),
            PositionedLayoutComponent(geometry.faceButtons, LayoutComponent.BUTTONS),
            PositionedLayoutComponent(geometry.shoulderL, LayoutComponent.BUTTON_L),
            PositionedLayoutComponent(geometry.shoulderR, LayoutComponent.BUTTON_R),
            PositionedLayoutComponent(geometry.start, LayoutComponent.BUTTON_START),
            PositionedLayoutComponent(geometry.select, LayoutComponent.BUTTON_SELECT),
            PositionedLayoutComponent(geometry.menu, LayoutComponent.BUTTON_PAUSE),
            PositionedLayoutComponent(geometry.fastForward, LayoutComponent.BUTTON_FAST_FORWARD_TOGGLE),
            PositionedLayoutComponent(geometry.scanPassword, LayoutComponent.BUTTON_SCAN_PASSWORD),
        )
        return base.copy(
            softInputBehaviour = SoftInputBehaviour.ALWAYS_VISIBLE,
            softInputOpacity = 100,
            layout = base.layout.copy(mainScreenLayout = ScreenLayout(components)),
        )
    }

    /** Where the crease is in the turned content. Null if it isn't between both screens. */
    private fun getCreaseY(width: Int, height: Int): Int? {
        val crease = crease ?: return null
        val isTurned = quarterTurns % 2 == 1
        if ((crease.orientation == FoldingFeature.Orientation.VERTICAL) != isTurned) return null
        val windowWidth = if (isTurned) height else width
        val windowHeight = if (isTurned) width else height
        return ContentTurn.toContent(crease.bounds.centerX(), crease.bounds.centerY(), windowWidth, windowHeight, quarterTurns).second
    }

    // endregion

    // region Closed console

    private fun updateLidArtwork() {
        // The hinge is on the left side of the cover display when it's held upright
        val rotation = ContextCompat.getDisplayOrDefault(activity).rotation
        lidView.setLid(skin, isHingeOnTop = rotation != Surface.ROTATION_90)
    }

    private fun fadeLidTo(brightness: Float, onEnd: () -> Unit = {}) {
        lidAnimator?.cancel()
        lidAnimator = ValueAnimator.ofFloat(lidView.lidBrightness, brightness).apply {
            duration = LID_FADE_MS
            addUpdateListener {
                lidView.lidBrightness = it.animatedValue as Float
                if (it.animatedFraction >= 1f) onEnd()
            }
            start()
        }
    }

    private fun setCoverBrightness(brightness: Float?) {
        activity.window.attributes = activity.window.attributes.apply {
            screenBrightness = brightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        }
    }

    // endregion

    private companion object {
        const val LID_FADE_MS = 500L

        // Doesn't change while the phone is on, so there's no need to find out again in every game
        var areOrientationRequestsIgnored = false

        // True for every phone that opens like a book. The crease may not be reported until the hinge moves
        var isCreaseVerticalWhenUpright = true
    }
}

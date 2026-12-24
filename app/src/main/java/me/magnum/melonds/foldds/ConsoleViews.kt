package me.magnum.melonds.foldds

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import me.magnum.melonds.domain.model.Input
import me.magnum.melonds.domain.model.layout.LayoutComponent
import me.magnum.melonds.ui.common.LayoutComponentViewBuilder
import me.magnum.melonds.ui.common.LayoutComponentViewBuilderFactory
import me.magnum.melonds.ui.emulator.input.componentbuilder.RuntimeScreenLayoutComponentViewBuilder

/** The inside of the console. Sits on top of the emulator's surface and has transparent holes for the screens. */
class ConsoleShellView(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    private var skin: ConsoleSkin? = null
    private var geometry: ConsoleGeometry? = null
    // The artwork never changes during the game, so it's drawn only once
    private var artwork: Bitmap? = null

    fun setConsole(skin: ConsoleSkin, geometry: ConsoleGeometry) {
        if (this.skin == skin && this.geometry == geometry) return
        this.skin = skin
        this.geometry = geometry
        artwork = Bitmap.createBitmap(geometry.width, geometry.height, Bitmap.Config.ARGB_8888).also {
            ConsolePainter(skin).drawInterior(CanvasPen(Canvas(it)), geometry)
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        artwork?.let { canvas.drawBitmap(it, 0f, 0f, null) }
    }
}

/** One of the console's controls. Touches are handled by whichever touch listener is set, this only draws it. */
@SuppressLint("ViewConstructor")
class ConsoleControlView(context: Context, private val component: LayoutComponent, skin: ConsoleSkin) : View(context) {

    private val painter = ConsolePainter(skin)
    private var pen: CanvasPen? = null
    private var isTouched = false
    private var isToggledOn = false

    var pressedInputs: Set<Input> = emptySet()
        set(value) {
            val relevant = value.filterTo(mutableSetOf()) { it in component.matchingInputs }
            if (relevant != field) {
                field = relevant
                invalidate()
            }
        }

    init {
        contentDescription = when (component) {
            LayoutComponent.DPAD -> "D-pad"
            LayoutComponent.BUTTONS -> "A, B, X and Y buttons"
            LayoutComponent.BUTTON_PAUSE -> "Menu"
            LayoutComponent.BUTTON_FAST_FORWARD_TOGGLE -> "Fast-forward"
            LayoutComponent.BUTTON_SCAN_PASSWORD -> "Password from a photo"
            else -> component.name.removePrefix("BUTTON_")
        }
    }

    fun setToggleState(isOn: Boolean) {
        if (isOn != isToggledOn) {
            isToggledOn = isOn
            invalidate()
        }
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> setTouched(true)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> setTouched(false)
        }
        return super.dispatchTouchEvent(event)
    }

    private fun setTouched(touched: Boolean) {
        isTouched = touched
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val pen = pen?.also { it.canvas = canvas } ?: CanvasPen(canvas).also { pen = it }
        val w = width.toFloat()
        val h = height.toFloat()
        when (component) {
            LayoutComponent.DPAD -> painter.drawDpad(pen, w, pressedInputs)
            LayoutComponent.BUTTONS -> painter.drawFaceButtons(pen, w, pressedInputs)
            LayoutComponent.BUTTON_L -> painter.drawShoulder(pen, w, h, "L", isTouched)
            LayoutComponent.BUTTON_R -> painter.drawShoulder(pen, w, h, "R", isTouched)
            LayoutComponent.BUTTON_START -> painter.drawSmallButton(pen, w, h, "START", isTouched)
            LayoutComponent.BUTTON_SELECT -> painter.drawSmallButton(pen, w, h, "SELECT", isTouched)
            LayoutComponent.BUTTON_PAUSE -> painter.drawSmallButton(pen, w, h, "MENU", isTouched)
            LayoutComponent.BUTTON_FAST_FORWARD_TOGGLE -> painter.drawSmallButton(pen, w, h, "FAST", isTouched, isLit = isToggledOn)
            LayoutComponent.BUTTON_SCAN_PASSWORD -> painter.drawSmallButton(pen, w, h, "CODE", isTouched)
            else -> { /* Not part of the console */ }
        }
    }
}

/** The closed console, shown on the cover display. */
class LidView(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    private var skin: ConsoleSkin = ConsoleSkin.DEFAULT
    private var isHingeOnTop = true

    /** From 0 (black) to 1. The view itself always stays opaque to hide the game. */
    var lidBrightness = 1f
        set(value) {
            field = value
            invalidate()
        }

    init {
        setBackgroundColor(ConsoleSkin.BLACK)
        contentDescription = "Closed console"
    }

    fun setLid(skin: ConsoleSkin, isHingeOnTop: Boolean) {
        this.skin = skin
        this.isHingeOnTop = isHingeOnTop
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        ConsolePainter(skin).drawLid(CanvasPen(canvas), width.toFloat(), height.toFloat(), isHingeOnTop)
        if (lidBrightness < 1f) {
            canvas.drawColor(ConsoleSkin.withAlpha(ConsoleSkin.BLACK, 1f - lidBrightness))
        }
    }
}

class ConsoleComponentViewBuilderFactory(private val skin: ConsoleSkin) : LayoutComponentViewBuilderFactory {

    override fun getLayoutComponentViewBuilder(layoutComponent: LayoutComponent): LayoutComponentViewBuilder {
        if (layoutComponent.isScreen()) {
            return RuntimeScreenLayoutComponentViewBuilder()
        }
        return object : LayoutComponentViewBuilder() {
            override fun build(context: Context): View = ConsoleControlView(context, layoutComponent, skin)
            override fun getAspectRatio() = 1f
        }
    }
}

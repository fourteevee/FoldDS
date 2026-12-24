package me.magnum.melonds.foldds

import me.magnum.melonds.domain.model.Input
import me.magnum.melonds.domain.model.Point
import me.magnum.melonds.ui.emulator.input.IInputListener

/** Forwards everything to [target], keeping track of what is pressed so that the buttons can be drawn accordingly. */
class PressTracker(private val target: IInputListener, private val onPressedInputsChanged: (Set<Input>) -> Unit) : IInputListener {

    private val pressed = mutableSetOf<Input>()

    override fun onKeyPress(key: Input) {
        target.onKeyPress(key)
        if (pressed.add(key)) onPressedInputsChanged(pressed)
    }

    override fun onKeyReleased(key: Input) {
        target.onKeyReleased(key)
        if (pressed.remove(key)) onPressedInputsChanged(pressed)
    }

    override fun onTouch(point: Point) = target.onTouch(point)

    /** Releases everything that is still held. The views that would report it may be gone already. */
    fun releaseAll() {
        pressed.toList().forEach(::onKeyReleased)
    }
}

package me.magnum.melonds.ui.emulator.input

import android.view.MotionEvent
import android.view.View
import me.magnum.melonds.common.vibration.TouchVibration
import me.magnum.melonds.common.vibration.TouchVibrator
import me.magnum.melonds.domain.model.Input

class SingleButtonInputHandler(inputListener: IInputListener, private val input: Input, enableHapticFeedback: Boolean, touchVibrator: TouchVibrator) : FeedbackInputHandler(inputListener, enableHapticFeedback, touchVibrator) {
    override fun onTouch(v: View, event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                inputListener.onKeyPress(input)
                performHapticFeedback(TouchVibration.PRESS)
            }
            MotionEvent.ACTION_CANCEL -> inputListener.onKeyReleased(input)
            MotionEvent.ACTION_UP -> {
                inputListener.onKeyReleased(input)
                performHapticFeedback(TouchVibration.RELEASE)
            }
        }
        return true
    }
}
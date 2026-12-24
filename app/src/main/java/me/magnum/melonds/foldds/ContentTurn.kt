package me.magnum.melonds.foldds

import android.content.Context
import android.graphics.Color
import android.graphics.Region
import android.graphics.drawable.ColorDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.appcompat.app.AlertDialog
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import kotlin.math.min

/**
 * The console can be drawn sideways by the app itself, so that it doesn't depend on the phone's auto-rotate setting. Turns are always a number of clockwise quarter turns, from 0 to 3,
 * of the content in relation to the window.
 */
object ContentTurn {

    /**
     * Decides how far the content must be turned to be sideways on the phone, and the right way up. Only for phones whose crease is vertical when they are held upright.
     */
    class Selector {
        // Which way the phone is held. Clockwise quarter turns from its upright position, either 1 or 3
        private var heldQuarter: Int? = null

        /** Doesn't follow the way in which the phone is held if it's set. */
        var fixedQuarter: Int? = null

        /** @param degrees clockwise rotation of the phone from its upright position. Negative if it's unknown, such as when the phone lies on a table */
        fun onPhoneTurned(degrees: Int) {
            // Holding the phone upright doesn't tell in which direction it's going to be turned, so the last one is kept
            when (degrees) {
                in TURNED_RIGHT - MAX_TILT..TURNED_RIGHT + MAX_TILT -> heldQuarter = 1
                in TURNED_LEFT - MAX_TILT..TURNED_LEFT + MAX_TILT -> heldQuarter = 3
            }
        }

        /** @param displayQuarters how far the system already turned the window, as in [android.view.Display.getRotation] */
        fun select(displayQuarters: Int): Int {
            // Until the phone moves, assume that the system is right if it already turned the window sideways
            val quarter = fixedQuarter ?: heldQuarter ?: if (displayQuarters % 2 == 1) 4 - displayQuarters else 1
            return Math.floorMod(-quarter - displayQuarters, 4)
        }
    }

    /** Position in the turned content of a point of the window. */
    fun toContent(x: Int, y: Int, windowWidth: Int, windowHeight: Int, quarterTurns: Int): Pair<Int, Int> {
        return when (quarterTurns) {
            1 -> y to (windowWidth - x)
            2 -> (windowWidth - x) to (windowHeight - y)
            3 -> (windowHeight - y) to x
            else -> x to y
        }
    }

    /** The opposite of [toContent]. */
    fun toWindow(x: Int, y: Int, windowWidth: Int, windowHeight: Int, quarterTurns: Int): Pair<Int, Int> {
        return when (quarterTurns) {
            1 -> (windowWidth - y) to x
            2 -> (windowWidth - x) to (windowHeight - y)
            3 -> y to (windowHeight - x)
            else -> x to y
        }
    }

    private const val TURNED_RIGHT = 90
    private const val TURNED_LEFT = 270
    private const val MAX_TILT = 30
}

/** Shows its children turned by [quarterTurns]. They are measured with the size that they have after being turned, and touches are converted by the system. */
class TurnedLayout(context: Context, attrs: AttributeSet? = null) : ViewGroup(context, attrs) {

    var quarterTurns = 0
        set(value) {
            if (field != value) {
                field = value
                requestLayout()
            }
        }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = MeasureSpec.getSize(heightMeasureSpec)
        val isSideways = quarterTurns % 2 == 1
        val childWidth = MeasureSpec.makeMeasureSpec(if (isSideways) height else width, MeasureSpec.EXACTLY)
        val childHeight = MeasureSpec.makeMeasureSpec(if (isSideways) width else height, MeasureSpec.EXACTLY)
        for (i in 0 until childCount) {
            getChildAt(i).measure(childWidth, childHeight)
        }
        setMeasuredDimension(width, height)
    }

    /**
     * Windows with a surface behind them tell the system which of their areas are empty, so that it can skip them. Views work it out without considering their rotation, which would hide
     * parts of the turned content.
     */
    override fun gatherTransparentRegion(region: Region?): Boolean {
        if (quarterTurns == 0 || region == null) return super.gatherTransparentRegion(region)
        val location = IntArray(2)
        getLocationInWindow(location)
        region.op(location[0], location[1], location[0] + width, location[1] + height, Region.Op.DIFFERENCE)
        return false
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        for (i in 0 until childCount) {
            getChildAt(i).apply {
                layout(0, 0, measuredWidth, measuredHeight)
                // Turned around the corner and then moved back into view. Turning around the center could end up between two pixels
                pivotX = 0f
                pivotY = 0f
                rotation = quarterTurns * 90f
                translationX = if (quarterTurns == 1 || quarterTurns == 2) (r - l).toFloat() else 0f
                translationY = if (quarterTurns == 2 || quarterTurns == 3) (b - t).toFloat() else 0f
            }
        }
    }
}

/**
 * Turns a dialog that is already being shown. Dialogs have their own window, which can't be turned, so the window is made as large as the display and the dialog itself is turned inside.
 * Can be called again if the console turns while the dialog is open.
 */
fun AlertDialog.turnContent(quarterTurns: Int, isCancelable: Boolean = true) {
    val window = window ?: return
    val content = window.findViewById<ViewGroup>(android.R.id.content) ?: return
    val panel = content.getChildAt(0) ?: return
    if (panel is TurnedLayout) {
        panel.quarterTurns = quarterTurns
        return
    }
    if (quarterTurns == 0) return

    val background = window.decorView.background
    window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
    window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    content.removeView(panel)

    val density = context.resources.displayMetrics.density
    val card = MaxWidthLayout(context, (MAX_DIALOG_WIDTH_DP * density).toInt()).apply {
        // Its padding leaves space for the shadow
        this.background = background
        // Touches between the options must not reach the area around the dialog
        isClickable = true
        addView(panel, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
    }
    val area = FrameLayout(context).apply {
        addView(card, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        if (isCancelable) setOnClickListener { cancel() }
    }
    val turned = TurnedLayout(context).apply {
        this.quarterTurns = quarterTurns
        addView(area)
    }
    content.addView(turned, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
}

private class MaxWidthLayout(context: Context, private val maxWidth: Int) : FrameLayout(context) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = min(MeasureSpec.getSize(widthMeasureSpec), maxWidth)
        super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), heightMeasureSpec)
    }
}

private const val MAX_DIALOG_WIDTH_DP = 520

/** Same as [TurnedLayout], for the dialogs that are made with Compose. */
val LocalContentTurn = compositionLocalOf { 0 }

fun Modifier.turned(quarterTurns: Int): Modifier {
    if (quarterTurns == 0) return this
    return layout { measurable, constraints ->
        val isSideways = quarterTurns % 2 == 1
        val placeable = measurable.measure(
            if (isSideways) Constraints(constraints.minHeight, constraints.maxHeight, constraints.minWidth, constraints.maxWidth) else constraints
        )
        val width = if (isSideways) placeable.height else placeable.width
        val height = if (isSideways) placeable.width else placeable.height
        layout(width, height) {
            placeable.placeWithLayer((width - placeable.width) / 2, (height - placeable.height) / 2) {
                rotationZ = quarterTurns * 90f
            }
        }
    }
}

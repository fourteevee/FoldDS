package me.magnum.melonds.foldds

/** Area in drawing coordinates. */
data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
    val centerX get() = (left + right) / 2f
    val centerY get() = (top + bottom) / 2f

    fun inset(amount: Float) = Box(left + amount, top + amount, right - amount, bottom - amount)
    fun offset(dx: Float, dy: Float) = Box(left + dx, top + dy, right + dx, bottom + dy)

    companion object {
        fun centered(x: Float, y: Float, width: Float, height: Float) = Box(x - width / 2, y - height / 2, x + width / 2, y + height / 2)
    }
}

sealed interface Fill {
    data class Solid(val color: Int) : Fill
    /** Gradient between two points. */
    data class Linear(val x0: Float, val y0: Float, val x1: Float, val y1: Float, val from: Int, val to: Int) : Fill
    data class Radial(val x: Float, val y: Float, val radius: Float, val center: Int, val edge: Int) : Fill
}

/**
 * The few drawing operations that the console artwork needs. Keeps the artwork independent from Android's canvas, which allows it to be rendered to images in local tests.
 */
interface Pen {
    fun roundRect(box: Box, radius: Float, fill: Fill)
    fun strokeRoundRect(box: Box, radius: Float, color: Int, strokeWidth: Float)
    fun circle(x: Float, y: Float, radius: Float, fill: Fill)
    fun strokeCircle(x: Float, y: Float, radius: Float, color: Int, strokeWidth: Float)
    /** Text centered on the given point. */
    fun text(text: String, x: Float, y: Float, size: Float, color: Int)
    /** Makes an area fully transparent. */
    fun erase(box: Box)
}

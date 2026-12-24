package me.magnum.melonds.foldds

import java.awt.AlphaComposite
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.GradientPaint
import java.awt.Graphics2D
import java.awt.Paint
import java.awt.RadialGradientPaint
import java.awt.RenderingHints
import java.awt.geom.Ellipse2D
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage

/** Draws the console artwork to an image on the development machine. */
class Java2DPen(image: BufferedImage) : Pen {
    private val g: Graphics2D = image.createGraphics().apply {
        setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)
    }

    fun translated(x: Int, y: Int, block: () -> Unit) {
        g.translate(x, y)
        block()
        g.translate(-x, -y)
    }

    private fun Fill.toPaint(): Paint = when (this) {
        is Fill.Solid -> Color(color, true)
        is Fill.Linear -> GradientPaint(x0, y0, Color(from, true), x1, y1, Color(to, true))
        is Fill.Radial -> RadialGradientPaint(x, y, radius, floatArrayOf(0f, 1f), arrayOf(Color(center, true), Color(edge, true)))
    }

    private fun Box.toShape(radius: Float) = RoundRectangle2D.Float(left, top, width, height, radius * 2, radius * 2)

    override fun roundRect(box: Box, radius: Float, fill: Fill) {
        g.paint = fill.toPaint()
        g.fill(box.toShape(radius))
    }

    override fun strokeRoundRect(box: Box, radius: Float, color: Int, strokeWidth: Float) {
        g.color = Color(color, true)
        g.stroke = BasicStroke(strokeWidth)
        g.draw(box.toShape(radius))
    }

    override fun circle(x: Float, y: Float, radius: Float, fill: Fill) {
        g.paint = fill.toPaint()
        g.fill(Ellipse2D.Float(x - radius, y - radius, radius * 2, radius * 2))
    }

    override fun strokeCircle(x: Float, y: Float, radius: Float, color: Int, strokeWidth: Float) {
        g.color = Color(color, true)
        g.stroke = BasicStroke(strokeWidth)
        g.draw(Ellipse2D.Float(x - radius, y - radius, radius * 2, radius * 2))
    }

    override fun text(text: String, x: Float, y: Float, size: Float, color: Int) {
        g.color = Color(color, true)
        g.font = Font(Font.SANS_SERIF, Font.BOLD, 1).deriveFont(size)
        val metrics = g.fontMetrics
        g.drawString(text, x - metrics.stringWidth(text) / 2f, y + (metrics.ascent - metrics.descent) / 2f)
    }

    override fun erase(box: Box) {
        val composite = g.composite
        g.composite = AlphaComposite.Clear
        g.fillRect(box.left.toInt(), box.top.toInt(), box.width.toInt(), box.height.toInt())
        g.composite = composite
    }
}

package me.magnum.melonds.foldds.password

import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.min

/** The brightness of a picture, from 0 to 1. Blue is left out, so that the yellow and the white parts of a password are equally bright. */
class GrayImage(val width: Int, val height: Int, val pixels: FloatArray) {

    operator fun get(x: Int, y: Int) = pixels[y * width + x]

    /** Position (0, 0) is the center of the first pixel */
    fun sample(x: Float, y: Float): Float {
        val cx = x.coerceIn(0f, width - 1.001f)
        val cy = y.coerceIn(0f, height - 1.001f)
        val ix = cx.toInt()
        val iy = cy.toInt()
        val fx = cx - ix
        val fy = cy - iy
        val i = iy * width + ix
        return (pixels[i] * (1 - fx) + pixels[i + 1] * fx) * (1 - fy) + (pixels[i + width] * (1 - fx) + pixels[i + width + 1] * fx) * fy
    }

    /** Every pixel of the smaller picture is the average of the area that it covers, which also removes noise and the grid between the photographed screen's dots */
    fun scaledTo(newWidth: Int): GrayImage {
        if (newWidth >= width) return this
        val newHeight = (height.toLong() * newWidth / width).toInt().coerceAtLeast(2)
        val columns = areaWeights(width, newWidth)
        val rows = areaWeights(height, newHeight)
        val narrow = FloatArray(newWidth * height)
        for (y in 0 until height) {
            for (x in 0 until newWidth) {
                narrow[y * newWidth + x] = columns[x].average { pixels[y * width + it] }
            }
        }
        val result = FloatArray(newWidth * newHeight)
        for (y in 0 until newHeight) {
            for (x in 0 until newWidth) {
                result[y * newWidth + x] = rows[y].average { narrow[it * newWidth + x] }
            }
        }
        return GrayImage(newWidth, newHeight, result)
    }

    /** Turned clockwise */
    fun turned(quarterTurns: Int): GrayImage {
        val turns = quarterTurns.mod(4)
        if (turns == 0) return this
        val w = if (turns == 2) width else height
        val h = if (turns == 2) height else width
        val result = FloatArray(pixels.size)
        for (y in 0 until h) {
            for (x in 0 until w) {
                result[y * w + x] = when (turns) {
                    1 -> this[y, height - 1 - x]
                    2 -> this[width - 1 - x, height - 1 - y]
                    else -> this[width - 1 - y, x]
                }
            }
        }
        return GrayImage(w, h, result)
    }

    private class Area(val first: Int, val weights: FloatArray) {
        inline fun average(value: (Int) -> Float): Float {
            var sum = 0f
            for (i in weights.indices) sum += weights[i] * value(first + i)
            return sum
        }
    }

    companion object {
        fun fromArgb(width: Int, height: Int, argb: IntArray) = GrayImage(width, height, FloatArray(width * height) {
            val color = argb[it]
            (((color shr 16) and 0xFF) + ((color shr 8) and 0xFF)) / 510f
        })

        /** @param pixels red, green, blue and alpha bytes of each pixel */
        fun fromRgba(width: Int, height: Int, pixels: ByteBuffer, rowStride: Int): GrayImage {
            val row = ByteArray(width * 4)
            val result = FloatArray(width * height)
            for (y in 0 until height) {
                pixels.position(y * rowStride)
                pixels.get(row)
                for (x in 0 until width) {
                    result[y * width + x] = ((row[x * 4].toInt() and 0xFF) + (row[x * 4 + 1].toInt() and 0xFF)) / 510f
                }
            }
            return GrayImage(width, height, result)
        }

        private fun areaWeights(size: Int, newSize: Int): Array<Area> {
            val scale = size.toFloat() / newSize
            return Array(newSize) { index ->
                val start = index * scale
                val end = min((index + 1) * scale, size.toFloat())
                val first = start.toInt()
                val last = min((end - 0.0001f).toInt(), size - 1)
                Area(first, FloatArray(last - first + 1) { (min(end, first + it + 1f) - max(start, (first + it).toFloat())) / (end - start) })
            }
        }
    }
}

package me.magnum.melonds.foldds.password

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** A password that was seen in a picture */
class PasswordReading(
    val text: String,
    /** The meaning of the password, or null if the game would reject it because something was misread */
    val password: RescuePassword?,
    /** From 0 to 1, how much each character looks like the one that was chosen */
    val confidence: FloatArray,
    /** How much more each character looks like the one that was chosen than like the next best one */
    val certainty: FloatArray,
    /** The part of the picture with the password, straightened. It has [PICTURE_SCALE] pixels for each of the console's */
    val picture: GrayImage,
    /** How well the lines under the password were found, from 0 to 1 */
    val lineScore: Float,
) {
    val quality = confidence.average().toFloat()

    companion object {
        const val PICTURE_SCALE = 3
        const val PICTURE_ROW_HEIGHT = 16
        const val PICTURE_WIDTH = 234
    }
}

/**
 * Reads the password screen of Pokémon Mystery Dungeon: Explorers of Sky in pictures.
 *
 * The game underlines the password with nine lines: three rows of three groups, with the middle group two pixels lower. Those are long, thin and always in the same places, so they tell
 * exactly where each character has to be, even in tilted photos. Then each character is compared to the shapes of the game's font. The font is the only one that this can read.
 */
class PasswordReader {

    /** Tries all rotations of the picture, in the given order of clockwise quarter turns, until the password makes sense. */
    fun readTurned(image: GrayImage, quarterTurns: List<Int> = listOf(0, 1, 3, 2)): PasswordReading? {
        var best: PasswordReading? = null
        for (turns in quarterTurns) {
            val reading = read(image.turned(turns)) ?: continue
            if (reading.password != null) return reading
            if (best == null || reading.quality > best.quality) best = reading
        }
        return best
    }

    /** Finds the password if the picture is upright, more or less. Returns null if there's nothing that looks like one. */
    fun read(image: GrayImage): PasswordReading? {
        var best: PasswordReading? = null
        for (width in searchWidths(image)) {
            val scaled = image.scaledTo(width)
            val grid = findGrid(scaled) ?: continue
            val reading = readCharacters(image, grid, image.width.toFloat() / scaled.width)
            if (reading.password != null) return reading
            if (best == null || reading.quality > best.quality) best = reading
        }
        return best
    }

    /** The lines are found when each of the console's pixels is 2 to 3.5 pixels big. The console may fill the picture or only a part of it. */
    private fun searchWidths(image: GrayImage): List<Int> {
        val widths = FILL_FACTORS.map { (SCREEN_WIDTH * SEARCH_UNIT / it).roundToInt() }
        val smallerWidths = widths.filter { it < image.width * 0.9f }
        return if (smallerWidths.size < widths.size) smallerWidths + image.width else widths
    }

    // region Finding the lines

    private class Segment(val x0: Float, val y0: Float, val x1: Float, val y1: Float) {
        val length = hypot(x1 - x0, y1 - y0)
        val slope = (y1 - y0) / (x1 - x0)
    }

    private fun findGrid(image: GrayImage): Homography? {
        val ridges = findRidges(image)
        val segments = traceSegments(ridges).sortedByDescending { it.length }.take(MAX_SEGMENTS)
        var best: Homography? = null
        var bestScore = 0f
        for (upper in segments) {
            for (lower in segments) {
                if (upper === lower || lower.y0 <= upper.y0) continue
                if (abs(upper.slope - lower.slope) > 0.09f || max(upper.length, lower.length) > min(upper.length, lower.length) * 1.2f) continue
                val unit = (upper.length + lower.length) / 2 / GROUP_WIDTH
                val rows = ((lower.y0 - upper.y0) + (lower.y1 - upper.y1)) / 2 / unit / ROW_HEIGHT
                val rowDistance = if (rows in 0.7f..1.3f) 1 else if (rows in 1.5f..2.5f) 2 else continue
                if (abs(lower.x0 - upper.x0) > unit * ROW_HEIGHT * rowDistance * 0.45f) continue
                for (group in 0..2) {
                    for (row in 0..2 - rowDistance) {
                        val guess = Homography.fromSegments(upper, lower, group, row, row + rowDistance) ?: continue
                        val score = score(ridges, guess)
                        if (score > bestScore) {
                            bestScore = score
                            best = guess
                        }
                    }
                }
            }
        }
        var grid = best?.takeIf { bestScore > MIN_LINE_SCORE } ?: return null
        // Perspective moves the ends of the lines far away from the first guess, so start with the ends that were seen
        repeat(5) { grid = refine(image, ridges, grid, segments) ?: grid }
        repeat(3) { grid = refine(image, ridges, grid, null) ?: grid }
        grid.score = score(ridges, grid)
        return grid
    }

    /** How much brighter each pixel is than what's above and below it. Only the middle of a bright line is kept, everything else is 0. */
    private fun findRidges(image: GrayImage): GrayImage {
        val w = image.width
        val h = image.height
        // The lines are almost horizontal, so noise can be averaged out along them
        val smooth = FloatArray(w * h)
        for (y in 0 until h) {
            for (x in 2 until w - 2) {
                val i = y * w + x
                smooth[i] = (image.pixels[i - 2] + image.pixels[i - 1] + image.pixels[i] + image.pixels[i + 1] + image.pixels[i + 2]) / 5
            }
        }
        val brightest = brightnessOfLines(smooth)
        val result = FloatArray(w * h)
        for (y in RIDGE_DISTANCE until h - RIDGE_DISTANCE) {
            for (x in 2 until w - 2) {
                val i = y * w + x
                val value = smooth[i]
                if (value < smooth[i - w] || value <= smooth[i + w]) continue
                val contrast = value - max(smooth[i - RIDGE_DISTANCE * w], smooth[i + RIDGE_DISTANCE * w])
                if (contrast > MIN_CONTRAST * brightest) result[i] = contrast / brightest
            }
        }
        return GrayImage(w, h, result)
    }

    /** Only a few pixels are brighter than this */
    private fun brightnessOfLines(pixels: FloatArray): Float {
        val histogram = IntArray(256)
        for (value in pixels) histogram[(value * 255).toInt().coerceIn(0, 255)]++
        var brighter = 0
        for (level in 255 downTo 1) {
            brighter += histogram[level]
            if (brighter > pixels.size * 0.005f) return (level / 255f).coerceAtLeast(0.02f)
        }
        return 0.02f
    }

    private fun traceSegments(ridges: GrayImage): List<Segment> {
        val w = ridges.width
        val used = BooleanArray(ridges.pixels.size)
        val segments = mutableListOf<Segment>()
        val xs = IntArray(w)
        val ys = IntArray(w)
        for (startX in 2 until w - MIN_SEGMENT_LENGTH) {
            for (startY in RIDGE_DISTANCE until ridges.height - RIDGE_DISTANCE) {
                val start = startY * w + startX
                if (used[start] || ridges.pixels[start] == 0f) continue
                var count = 0
                var y = startY
                var gap = 0
                for (x in startX until w - 2) {
                    var next = -1
                    for (candidate in y - 1..y + 1) {
                        val i = candidate * w + x
                        if (candidate in 0 until ridges.height && ridges.pixels[i] > 0 && !used[i] && (next < 0 || ridges.pixels[i] > ridges.pixels[next * w + x])) next = candidate
                    }
                    if (next < 0) {
                        if (++gap > MAX_GAP) break
                        continue
                    }
                    gap = 0
                    y = next
                    used[y * w + x] = true
                    xs[count] = x
                    ys[count++] = y
                }
                if (count < MIN_SEGMENT_LENGTH) continue
                fitLine(xs, ys, count)?.let { segments += it }
            }
        }
        return segments
    }

    private fun fitLine(xs: IntArray, ys: IntArray, count: Int): Segment? {
        val meanX = (0 until count).sumOf { xs[it] } / count.toFloat()
        val meanY = (0 until count).sumOf { ys[it] } / count.toFloat()
        var sxx = 0f
        var sxy = 0f
        for (i in 0 until count) {
            sxx += (xs[i] - meanX) * (xs[i] - meanX)
            sxy += (xs[i] - meanX) * (ys[i] - meanY)
        }
        val slope = sxy / sxx
        val error = (0 until count).sumOf { abs(ys[it] - meanY - slope * (xs[it] - meanX)).toDouble() } / count
        if (abs(slope) > MAX_SLOPE || error > 1.2) return null
        val x0 = xs[0].toFloat()
        val x1 = xs[count - 1].toFloat()
        return Segment(x0, meanY + slope * (x0 - meanX), x1, meanY + slope * (x1 - meanX))
    }

    /** How much of the nine lines is there */
    private fun score(ridges: GrayImage, grid: Homography): Float {
        var hits = 0
        var total = 0
        for (row in 0..2) {
            for (group in 0..2) {
                val y = lineY(group, row)
                for (step in 0 until 13) {
                    total++
                    if (findRidgeNear(ridges, grid, group * GROUP_WIDTH + 3f + step * 6f, y) != null) hits++
                }
            }
            // There's nothing next to the lines
            for (x in floatArrayOf(-3f, TEXT_WIDTH + 3f)) {
                if (findRidgeNear(ridges, grid, x, lineY(0, row)) != null) hits--
            }
        }
        return hits.toFloat() / total
    }

    /** Returns the vertical position of the line that's closest to where [grid] places a point of the password screen */
    private fun findRidgeNear(ridges: GrayImage, grid: Homography, x: Float, y: Float): Int? {
        val px = grid.x(x, y).roundToInt()
        val py = grid.y(x, y).roundToInt()
        if (px !in 0 until ridges.width) return null
        for (distance in 0..2) {
            if (py - distance in 0 until ridges.height && ridges[px, py - distance] > 0) return py - distance
            if (py + distance in 0 until ridges.height && ridges[px, py + distance] > 0) return py + distance
        }
        return null
    }

    /** Fits the grid to all lines at once. This is what accounts for the perspective. Uses the ends of [segments], or looks for the ends more precisely if that's null. */
    private fun refine(image: GrayImage, ridges: GrayImage, grid: Homography, segments: List<Segment>?): Homography? {
        val fit = Homography.Fit(image.width.toFloat())
        for (row in 0..2) {
            for (group in 0..2) {
                val y = lineY(group, row)
                for (step in 0 until 26) {
                    val x = group * GROUP_WIDTH + 1.5f + step * 3f
                    val found = findRidgeNear(ridges, grid, x, y) ?: continue
                    val px = grid.x(x, y).roundToInt()
                    // The middle of the line, more precisely than whole pixels
                    val before = image[px, (found - 1).coerceAtLeast(0)]
                    val center = image[px, found]
                    val after = image[px, (found + 1).coerceAtMost(image.height - 1)]
                    val curve = before - 2 * center + after
                    val offset = if (curve < -0.0001f) ((before - after) / (2 * curve)).coerceIn(-0.6f, 0.6f) else 0f
                    fit.addVertical(x, y, found + offset, 1f)
                }
                val start = group * GROUP_WIDTH - 0.5f
                val end = start + GROUP_WIDTH
                val segment = segments?.find { it.isAlong(grid, start, end, y) }
                val foundStart = if (segments != null) segment?.x0 else findEnd(image, grid, start, y, isStart = true)
                val foundEnd = if (segments != null) segment?.x1 else findEnd(image, grid, end, y, isStart = false)
                foundStart?.let { fit.addHorizontal(start, y, it, 3f) }
                foundEnd?.let { fit.addHorizontal(end, y, it, 3f) }
            }
        }
        return fit.solve()
    }

    private fun Segment.isAlong(grid: Homography, start: Float, end: Float, y: Float): Boolean {
        val x0 = grid.x(start, y)
        val x1 = grid.x(end, y)
        val middle = (max(x0, this.x0) + min(x1, this.x1)) / 2
        val expectedY = grid.y(start, y) + (middle - x0) / (x1 - x0) * (grid.y(end, y) - grid.y(start, y))
        return min(x1, this.x1) - max(x0, this.x0) > 0.6f * max(x1 - x0, this.x1 - this.x0) && abs(this.y0 + slope * (middle - this.x0) - expectedY) < 3f
    }

    /** Looks for the place where a line starts or ends */
    private fun findEnd(image: GrayImage, grid: Homography, x: Float, y: Float, isStart: Boolean): Float? {
        val steps = 24
        val profile = FloatArray(steps + 1) {
            val at = x + (it - steps / 2) * END_SEARCH_STEP
            image.sample(grid.x(at, y), grid.y(at, y))
        }
        val side = if (isStart) 1 else -1
        val window = 5
        var best = -1
        var bestContrast = 0f
        for (i in window..steps - window) {
            var inside = 0f
            var outside = 0f
            for (k in 1..window) {
                inside += profile[i + side * k]
                outside += profile[i - side * k]
            }
            if (inside - outside > bestContrast) {
                bestContrast = inside - outside
                best = i
            }
        }
        if (best < 0 || bestContrast / window < (profile.max() - profile.min()) * 0.5f) return null
        return grid.x(x + (best - steps / 2) * END_SEARCH_STEP, y)
    }

    // endregion

    // region Reading the characters

    private fun readCharacters(original: GrayImage, foundGrid: Homography, foundScale: Float): PasswordReading {
        // Use as many pixels as are useful, but not more, since photographed screens have a grid between their dots
        val unit = foundGrid.unit() * foundScale
        val image = if (unit > SAMPLING_UNIT * 1.3f) original.scaledTo((original.width * SAMPLING_UNIT / unit).roundToInt()) else original
        val scale = foundScale * image.width / original.width

        val samples = Array(RescuePassword.LENGTH) { sampleCell(image, foundGrid, scale, it) }
        // Characters are always at the same place in their cells. Knowing that place makes the comparison more certain. Half of the characters are enough to find it
        val shifts = (0 until 3).map { group ->
            val inGroup = samples.indices.filter { it % RescuePassword.COLUMNS / GROUP_SIZE == group && it % 2 == 0 }.map { compare(samples[it], 0, 0, MAX_SHIFT, 2).first() }.filter { it.similarity > 0.6f }
            inGroup.map { it.shiftX }.median() to inGroup.map { it.shiftY }.median()
        }
        val candidates = samples.mapIndexed { index, sample ->
            val (shiftX, shiftY) = shifts[index % RescuePassword.COLUMNS / GROUP_SIZE]
            compare(sample, shiftX, shiftY, 2, 1)
        }

        val text = candidates.map { it.first().character }.toCharArray()
        val password = RescuePassword.parse(String(text)) ?: correct(text, candidates)
        return PasswordReading(
            text = password?.text ?: String(text),
            password = password,
            confidence = FloatArray(text.size) { candidates[it].first().similarity.coerceIn(0f, 1f) },
            certainty = FloatArray(text.size) { candidates[it][0].similarity - candidates[it][1].similarity },
            picture = straighten(image, foundGrid, scale),
            lineScore = foundGrid.score,
        )
    }

    /** The three rows, one below the other. All groups are at the same height, unlike in the game. */
    private fun straighten(image: GrayImage, grid: Homography, scale: Float): GrayImage {
        val width = PasswordReading.PICTURE_WIDTH * PasswordReading.PICTURE_SCALE
        val rowHeight = PasswordReading.PICTURE_ROW_HEIGHT * PasswordReading.PICTURE_SCALE
        return GrayImage(width, 3 * rowHeight, FloatArray(width * 3 * rowHeight) {
            val x = (it % width + 0.5f) / PasswordReading.PICTURE_SCALE - 0.5f
            val row = it / width / rowHeight
            val y = lineY((x / GROUP_WIDTH).toInt().coerceIn(0, 2), row) + 2.5f - PasswordReading.PICTURE_ROW_HEIGHT + (it / width % rowHeight + 0.5f) / PasswordReading.PICTURE_SCALE
            image.sample((grid.x(x, y) + 0.5f) * scale - 0.5f, (grid.y(x, y) + 0.5f) * scale - 0.5f)
        })
    }

    private class Candidate(val character: Char, val similarity: Float, val shiftX: Int, val shiftY: Int)

    private fun List<Int>.median() = if (isEmpty()) 0 else sorted()[size / 2]

    /** The area of a character, with room for moving the shapes around */
    private fun sampleCell(image: GrayImage, grid: Homography, scale: Float, index: Int): FloatArray {
        val row = index / RescuePassword.COLUMNS
        val column = index % RescuePassword.COLUMNS
        val left = column * CELL_WIDTH + GLYPH_X
        val top = lineY(column / GROUP_SIZE, row) + GLYPH_Y
        return FloatArray(CELL_SAMPLES_X * CELL_SAMPLES_Y) {
            val x = left + (it % CELL_SAMPLES_X - MAX_SHIFT - MARGIN + 0.5f) / SAMPLES_PER_PIXEL - 0.5f
            val y = top + (it / CELL_SAMPLES_X - MAX_SHIFT - MARGIN + 0.5f) / SAMPLES_PER_PIXEL - 0.5f
            image.sample((grid.x(x, y) + 0.5f) * scale - 0.5f, (grid.y(x, y) + 0.5f) * scale - 0.5f)
        }
    }

    /** Compares a cell to all shapes. Returns the characters, the most similar one first. */
    private fun compare(cell: FloatArray, centerX: Int, centerY: Int, range: Int, step: Int): List<Candidate> {
        val best = arrayOfNulls<Candidate>(templates.size)
        for (shiftY in max(-MAX_SHIFT, centerY - range)..min(MAX_SHIFT, centerY + range) step step) {
            for (shiftX in max(-MAX_SHIFT, centerX - range)..min(MAX_SHIFT, centerX + range) step step) {
                val offset = (shiftY + MAX_SHIFT) * CELL_SAMPLES_X + shiftX + MAX_SHIFT
                var sum = 0f
                var squares = 0f
                for (y in 0 until TEMPLATE_HEIGHT) {
                    var i = offset + y * CELL_SAMPLES_X
                    repeat(TEMPLATE_WIDTH) {
                        val value = cell[i++]
                        sum += value
                        squares += value * value
                    }
                }
                val deviation = sqrt((squares - sum * sum / TEMPLATE_SIZE).coerceAtLeast(1e-9f))
                templates.forEachIndexed { index, template ->
                    var product = 0f
                    var t = 0
                    for (y in 0 until TEMPLATE_HEIGHT) {
                        var i = offset + y * CELL_SAMPLES_X
                        repeat(TEMPLATE_WIDTH) { product += cell[i++] * template.shape[t++] }
                    }
                    val similarity = product / deviation
                    if (similarity > (best[index]?.similarity ?: -2f)) best[index] = Candidate(template.character, similarity, shiftX, shiftY)
                }
            }
        }
        return best.map { it!! }.sortedByDescending { it.similarity }
    }

    /**
     * Replaces the character that the reader was the least sure about, if that makes the password valid. One in 256 wrong passwords is valid by chance, so this only trusts a correction if it's
     * for a character that could really be either of two, and if there's no other correction like that.
     */
    private fun correct(text: CharArray, candidates: List<List<Candidate>>): RescuePassword? {
        val corrections = candidates.flatMapIndexed { index, options ->
            options.drop(1).filter { options.first().similarity - it.similarity < MAX_CORRECTION_COST }.map { index to it.character }
        }
        if (corrections.size > MAX_CORRECTIONS) return null
        return corrections.mapNotNull { (index, character) -> RescuePassword.parse(String(text.copyOf().also { it[index] = character })) }.singleOrNull()
    }

    /** A character's shape with soft edges. Its average is 0 and its length is 1, so multiplying it with a picture tells how similar they are. */
    private class Template(val character: Char, val shape: FloatArray)

    private val templates = RescuePassword.ALPHABET.map { character ->
        val glyph = PasswordFont.glyphs.getValue(character)
        val shape = FloatArray(TEMPLATE_SIZE) { index ->
            val x = (index % TEMPLATE_WIDTH - MARGIN + 0.5f) / SAMPLES_PER_PIXEL - 0.5f
            val y = (index / TEMPLATE_WIDTH - MARGIN + 0.5f) / SAMPLES_PER_PIXEL - 0.5f
            var value = 0f
            for (i in glyph.indices) {
                if (!glyph[i]) continue
                val dx = x - i % PasswordFont.GLYPH_WIDTH
                val dy = y - i / PasswordFont.GLYPH_WIDTH
                value += exp(-(dx * dx + dy * dy) / (2 * BLUR * BLUR))
            }
            min(value, 1.4f)
        }
        val average = shape.average().toFloat()
        val length = sqrt(shape.sumOf { ((it - average) * (it - average)).toDouble() }).toFloat()
        Template(character, FloatArray(TEMPLATE_SIZE) { (shape[it] - average) / length })
    }

    // endregion

    /** Where a point of the password screen is in a picture. (0, 0) is the start of the first line, in the console's pixels. */
    private class Homography(private val h: FloatArray) {

        var score = 0f

        private fun w(x: Float, y: Float) = h[6] * x + h[7] * y + 1

        fun x(x: Float, y: Float) = (h[0] * x + h[1] * y + h[2]) / w(x, y)

        fun y(x: Float, y: Float) = (h[3] * x + h[4] * y + h[5]) / w(x, y)

        /** The size of one of the console's pixels */
        fun unit() = hypot(x(TEXT_WIDTH, ROW_HEIGHT) - x(0f, ROW_HEIGHT), y(TEXT_WIDTH, ROW_HEIGHT) - y(0f, ROW_HEIGHT)) / TEXT_WIDTH

        /** Finds the best match for many points. For each one, either the horizontal or the vertical position in the picture is known. */
        class Fit(private val size: Float) {
            private val normal = Array(8) { DoubleArray(9) }

            fun addHorizontal(x: Float, y: Float, px: Float, weight: Float) = add(x, y, px, weight, 0)

            fun addVertical(x: Float, y: Float, py: Float, weight: Float) = add(x, y, py, weight, 3)

            private fun add(x: Float, y: Float, position: Float, weight: Float, first: Int) {
                val u = x / TEXT_WIDTH.toDouble()
                val v = y / TEXT_WIDTH.toDouble()
                val p = position / size.toDouble()
                val equation = DoubleArray(9)
                equation[first] = u
                equation[first + 1] = v
                equation[first + 2] = 1.0
                equation[6] = -p * u
                equation[7] = -p * v
                equation[8] = p
                for (i in 0 until 8) for (j in 0 until 9) normal[i][j] += equation[i] * equation[j] * weight
            }

            fun solve(): Homography? {
                val m = normal
                // Photos have little perspective. This keeps it at 0 unless the lines show it clearly
                m[6][6] += 1e-4
                m[7][7] += 1e-4
                for (column in 0 until 8) {
                    val pivot = (column until 8).maxBy { abs(m[it][column]) }
                    if (abs(m[pivot][column]) < 1e-10) return null
                    m[column] = m[pivot].also { m[pivot] = m[column] }
                    for (row in 0 until 8) {
                        if (row == column) continue
                        val factor = m[row][column] / m[column][column]
                        for (i in column until 9) m[row][i] -= factor * m[column][i]
                    }
                }
                val s = DoubleArray(8) { m[it][8] / m[it][it] }
                return Homography(FloatArray(8) {
                    when (it) {
                        2, 5 -> s[it] * size
                        6, 7 -> s[it] / TEXT_WIDTH
                        else -> s[it] * size / TEXT_WIDTH
                    }.toFloat()
                })
            }
        }

        companion object {
            /** Without perspective, from two lines of the same group */
            fun fromSegments(upper: Segment, lower: Segment, group: Int, upperRow: Int, lowerRow: Int): Homography? {
                val rows = (lowerRow - upperRow) * ROW_HEIGHT
                val ax = ((upper.x1 - upper.x0) + (lower.x1 - lower.x0)) / 2 / GROUP_WIDTH
                val ay = ((upper.y1 - upper.y0) + (lower.y1 - lower.y0)) / 2 / GROUP_WIDTH
                val bx = ((lower.x0 - upper.x0) + (lower.x1 - upper.x1)) / 2 / rows
                val by = ((lower.y0 - upper.y0) + (lower.y1 - upper.y1)) / 2 / rows
                val x = (group + 0.5f) * GROUP_WIDTH
                val y = (lineY(group, upperRow) + lineY(group, lowerRow)) / 2
                val px = (upper.x0 + upper.x1 + lower.x0 + lower.x1) / 4
                val py = (upper.y0 + upper.y1 + lower.y0 + lower.y1) / 4
                return Homography(floatArrayOf(ax, bx, px - ax * x - bx * y, ay, by, py - ay * x - by * y, 0f, 0f))
            }
        }
    }

    private companion object {
        // The password screen, in the console's pixels
        const val SCREEN_WIDTH = 256
        const val GROUP_SIZE = 6
        const val CELL_WIDTH = 13f
        const val GROUP_WIDTH = GROUP_SIZE * CELL_WIDTH
        const val TEXT_WIDTH = 3 * GROUP_WIDTH
        const val ROW_HEIGHT = 15f
        // Where the shapes of [PasswordFont] are, from the start of their cell and from the line below them
        const val GLYPH_X = 2f
        const val GLYPH_Y = -11f

        fun lineY(group: Int, row: Int) = row * ROW_HEIGHT + if (group == 1) 2f else 0f

        // Finding the lines
        val FILL_FACTORS = floatArrayOf(0.95f, 0.65f, 0.45f, 0.31f, 0.21f)
        const val SEARCH_UNIT = 2.7f
        const val RIDGE_DISTANCE = 5
        const val MIN_CONTRAST = 0.10f
        const val MIN_SEGMENT_LENGTH = 100
        const val MAX_GAP = 4
        const val MAX_SLOPE = 0.36f
        const val MAX_SEGMENTS = 150
        const val MIN_LINE_SCORE = 0.6f
        const val END_SEARCH_STEP = 0.25f

        // Reading the characters
        const val SAMPLES_PER_PIXEL = 3
        const val SAMPLING_UNIT = 4.5f
        const val BLUR = 0.55f
        const val MARGIN = 2
        const val MAX_SHIFT = 4
        const val TEMPLATE_WIDTH = PasswordFont.GLYPH_WIDTH * SAMPLES_PER_PIXEL + 2 * MARGIN
        const val TEMPLATE_HEIGHT = PasswordFont.GLYPH_HEIGHT * SAMPLES_PER_PIXEL + 2 * MARGIN - 1
        const val TEMPLATE_SIZE = TEMPLATE_WIDTH * TEMPLATE_HEIGHT
        const val CELL_SAMPLES_X = TEMPLATE_WIDTH + 2 * MAX_SHIFT
        const val CELL_SAMPLES_Y = TEMPLATE_HEIGHT + 2 * MAX_SHIFT
        const val MAX_CORRECTION_COST = 0.06f
        const val MAX_CORRECTIONS = 6
    }
}

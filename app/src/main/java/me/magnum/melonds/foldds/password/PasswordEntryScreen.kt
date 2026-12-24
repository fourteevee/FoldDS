package me.magnum.melonds.foldds.password

/** The screen where Pokémon Mystery Dungeon: Explorers of Sky asks for a Friend Rescue password, on the touch screen. All positions are in the console's pixels. */
object PasswordEntryScreen {

    const val WIDTH = 256
    const val HEIGHT = 192

    /** Marks a position that has no character yet */
    const val EMPTY = ' '
    /** Marks a position that has something else, or that is covered by the game's cursor */
    const val UNREADABLE = '?'

    // The game's keyboard, without the column on the left which has other keys
    private val KEYS = listOf("abcdefghijklm", "nopqrstuvwxyz", "ABCDEFGHIJKLM", "NOPQRSTUVWXYZ", "0123456789@.&", "-_#$%:;*+<=>")
    private const val FIRST_KEY_X = 57
    private const val FIRST_KEY_Y = 105
    private const val KEY_WIDTH = 15
    private const val KEY_HEIGHT = 13
    // Where the shape of a character starts, from the middle of its key
    private const val KEY_GLYPH_X = -6
    private const val KEY_GLYPH_Y = -5
    private const val MIN_VISIBLE_KEYS = 28

    // The entered password
    private const val LINE_X = 10
    private const val LINE_Y = 43
    private const val CELL_WIDTH = 13
    private const val ROW_HEIGHT = 15
    private const val GROUP_SIZE = 6
    private const val MAX_SHIFT = 2
    private const val MAX_WRONG_PIXELS = 3

    private const val BRIGHT = 0.6f

    /**
     * The taps that enter a password. The first one selects the first character of the entry, after which the password replaces anything that was there, no matter if the keyboard is set to
     * insert or to overwrite.
     *
     * @return the X and Y of each tap, one after the other
     */
    fun getTaps(password: String): IntArray {
        val firstCell = listOf(LINE_X + CELL_WIDTH / 2, LINE_Y - 6)
        return (firstCell + password.flatMap { character ->
            val (x, y) = getKey(character)
            listOf(x, y)
        }).toIntArray()
    }

    /** The middle of a key */
    fun getKey(character: Char): Pair<Int, Int> {
        val row = KEYS.indexOfFirst { character in it }
        require(row >= 0) { "The keyboard doesn't have this character" }
        return FIRST_KEY_X + KEYS[row].indexOf(character) * KEY_WIDTH to FIRST_KEY_Y + row * KEY_HEIGHT
    }

    /**
     * Reads what was entered so far.
     *
     * @param screen the touch screen
     * @return one character for each position, which can be [EMPTY] or [UNREADABLE]. Null if the password screen isn't open
     */
    fun read(screen: GrayImage): String? {
        if (screen.width != WIDTH || screen.height != HEIGHT) return null
        val visibleKeys = RescuePassword.ALPHABET.count { character ->
            val (x, y) = getKey(character)
            countWrongPixels(screen, PasswordFont.glyphs.getValue(character), x + KEY_GLYPH_X, y + KEY_GLYPH_Y) <= MAX_WRONG_PIXELS
        }
        if (visibleKeys < MIN_VISIBLE_KEYS || !hasLines(screen)) return null
        return String(CharArray(RescuePassword.LENGTH) { readCell(screen, it) })
    }

    private fun hasLines(screen: GrayImage): Boolean {
        for (row in 0 until 3) {
            for (column in 0 until RescuePassword.COLUMNS) {
                val x = LINE_X + column * CELL_WIDTH + CELL_WIDTH / 2
                val y = getLineY(row, column)
                if (screen[x, y] < BRIGHT || screen[x, y + 1] > BRIGHT) return false
            }
        }
        return true
    }

    private fun getLineY(row: Int, column: Int) = LINE_Y + row * ROW_HEIGHT + if (column / GROUP_SIZE == 1) 2 else 0

    private fun readCell(screen: GrayImage, index: Int): Char {
        val row = index / RescuePassword.COLUMNS
        val column = index % RescuePassword.COLUMNS
        val left = LINE_X + column * CELL_WIDTH
        val top = getLineY(row, column) - 12
        val isEmpty = (top until top + 11).all { y -> (left until left + CELL_WIDTH).all { x -> screen[x, y] < BRIGHT } }
        if (isEmpty) return EMPTY

        var best = UNREADABLE
        var bestWrongPixels = MAX_WRONG_PIXELS + 1
        for ((character, glyph) in PasswordFont.glyphs) {
            for (shiftY in -MAX_SHIFT..MAX_SHIFT) {
                for (shiftX in -MAX_SHIFT..MAX_SHIFT) {
                    val wrongPixels = countWrongPixels(screen, glyph, left + 2 + shiftX, top + 1 + shiftY)
                    if (wrongPixels < bestWrongPixels) {
                        bestWrongPixels = wrongPixels
                        best = character
                    }
                }
            }
        }
        return best
    }

    private fun countWrongPixels(screen: GrayImage, glyph: BooleanArray, left: Int, top: Int): Int {
        return glyph.indices.count {
            val isLit = screen[left + it % PasswordFont.GLYPH_WIDTH, top + it / PasswordFont.GLYPH_WIDTH] > BRIGHT
            isLit != glyph[it]
        }
    }
}

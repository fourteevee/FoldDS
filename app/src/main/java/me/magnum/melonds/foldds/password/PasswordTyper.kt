package me.magnum.melonds.foldds.password

import kotlinx.coroutines.delay

/** Enters passwords with the game's own keyboard, and checks on the screen that the game got every character. */
class PasswordTyper(private val game: Game) {

    interface Game {
        /** Returns the current picture of the touch screen, or null if there's no game */
        suspend fun captureTouchScreen(): GrayImage?

        /** Returns when all taps are done */
        suspend fun tapTouchScreen(coordinates: IntArray, holdFrames: Int, gapFrames: Int)
    }

    enum class Result {
        TYPED,
        /** The game isn't asking for a password */
        SCREEN_NOT_OPEN,
        /** The game didn't react to the taps. It has an option to turn off the touch screen */
        TAPS_IGNORED,
        FAILED,
    }

    /** Takes about a second if it isn't, because the game may still be drawing it */
    suspend fun isScreenOpen() = awaitScreen(OPEN_CHECKS) != null

    suspend fun type(password: String): Result {
        val before = awaitScreen() ?: return Result.SCREEN_NOT_OPEN
        var after = before
        // The game needs to see the screen being released, and ignores it for some frames after each character
        for ((holdFrames, gapFrames) in SPEEDS) {
            game.tapTouchScreen(PasswordEntryScreen.getTaps(password), holdFrames, gapFrames)
            after = awaitScreen() ?: return Result.FAILED
            if (matches(after, password)) return Result.TYPED
            if (after == before) return Result.TAPS_IGNORED
        }
        return Result.FAILED
    }

    /** The picture is black while the game wakes up, which happens if the phone was folded in the meantime */
    private suspend fun awaitScreen(checks: Int = SCREEN_CHECKS): String? {
        repeat(checks) {
            readScreen()?.let { return it }
            delay(SCREEN_CHECK_INTERVAL_MS)
        }
        return readScreen()
    }

    private suspend fun readScreen() = game.captureTouchScreen()?.let { PasswordEntryScreen.read(it) }

    /** The game's cursor may cover a character */
    private fun matches(entered: String, password: String): Boolean {
        val differences = entered.indices.filter { entered[it] != password[it] }
        return differences.size <= 1 && differences.all { entered[it] == PasswordEntryScreen.UNREADABLE }
    }

    private companion object {
        val SPEEDS = listOf(4 to 8, 6 to 14, 10 to 20)
        const val SCREEN_CHECKS = 20
        const val OPEN_CHECKS = 8
        const val SCREEN_CHECK_INTERVAL_MS = 100L
    }
}

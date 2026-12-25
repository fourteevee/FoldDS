package me.magnum.melonds.ui.emulator.rom

import me.magnum.melonds.R
import me.magnum.melonds.ui.emulator.PauseMenuOption

enum class RomPauseMenuOption(override val textResource: Int) : PauseMenuOption {
    SAVE_STATE(R.string.save_state),
    LOAD_STATE(R.string.load_state),
    SCAN_PASSWORD(R.string.password_from_photo),
    REWIND(R.string.rewind),
    FAST_FORWARD(R.string.fast_forward_turn_on),
    RESOLUTION(R.string.resolution),
    CHEATS(R.string.cheats),
    VIEW_ACHIEVEMENTS(R.string.achievements),
    ROTATION(R.string.rotation),
    CONSOLE_STYLE(R.string.console_style),
    SETTINGS(R.string.settings),
    RESET(R.string.reset),
    EXIT(R.string.exit)
}

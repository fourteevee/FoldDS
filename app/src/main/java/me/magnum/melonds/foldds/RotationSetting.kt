package me.magnum.melonds.foldds

import android.content.SharedPreferences
import androidx.annotation.StringRes
import androidx.core.content.edit
import me.magnum.melonds.R
import javax.inject.Inject

/** How the console ends up sideways on displays that apps can't rotate. */
class RotationSetting @Inject constructor(private val preferences: SharedPreferences) {

    enum class Rotation(@StringRes val label: Int) {
        /** The app turns the console to match how the phone is held. */
        AUTOMATIC(R.string.rotation_automatic),
        TURNED_RIGHT(R.string.rotation_right),
        TURNED_LEFT(R.string.rotation_left),
        /** The app doesn't turn anything, only the phone's auto-rotate does. */
        SYSTEM(R.string.rotation_system),
    }

    var current: Rotation
        get() = Rotation.entries.find { it.name == preferences.getString(KEY_ROTATION, null) } ?: Rotation.AUTOMATIC
        set(value) = preferences.edit { putString(KEY_ROTATION, value.name) }

    private companion object {
        const val KEY_ROTATION = "console_rotation"
    }
}

package me.magnum.melonds.foldds.password

import android.content.SharedPreferences
import androidx.core.content.edit
import javax.inject.Inject

/** The note that explains "Password from a photo". It's only shown the first time. */
class PasswordGuide @Inject constructor(private val preferences: SharedPreferences) {

    var wasRead: Boolean
        get() = preferences.getBoolean(KEY_WAS_READ, false)
        set(value) = preferences.edit { putBoolean(KEY_WAS_READ, value) }

    private companion object {
        const val KEY_WAS_READ = "password_guide_read"
    }
}

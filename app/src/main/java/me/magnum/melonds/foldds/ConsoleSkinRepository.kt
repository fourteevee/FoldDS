package me.magnum.melonds.foldds

import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ConsoleSkinRepository @Inject constructor(private val preferences: SharedPreferences) {

    private val _skin = MutableStateFlow(ConsoleSkin.deserialize(preferences.getString(KEY_SKIN, null)))
    val skin = _skin.asStateFlow()

    fun setSkin(skin: ConsoleSkin) {
        _skin.value = skin
        preferences.edit { putString(KEY_SKIN, skin.serialize()) }
    }

    private companion object {
        const val KEY_SKIN = "console_skin"
    }
}

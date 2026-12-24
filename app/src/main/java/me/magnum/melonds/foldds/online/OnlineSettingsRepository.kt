package me.magnum.melonds.foldds.online

import android.content.SharedPreferences
import androidx.core.content.edit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OnlineSettingsRepository @Inject constructor(private val preferences: SharedPreferences) {

    var server: OnlineServer
        get() = preferences.getString(KEY_SERVER, null).let { name -> OnlineServer.entries.find { it.name == name } } ?: OnlineServer.AUTOMATIC
        set(value) = preferences.edit { putString(KEY_SERVER, value.name) }

    var customAddress: String
        get() = preferences.getString(KEY_CUSTOM_ADDRESS, null).orEmpty()
        set(value) = preferences.edit { putString(KEY_CUSTOM_ADDRESS, value) }

    /** Returns the address of the name server for a game, or null to use the phone's */
    fun getNameServer(gameCode: String): Int? {
        val address = when (val server = server) {
            OnlineServer.AUTOMATIC -> OnlineServer.forGame(gameCode).address
            OnlineServer.CUSTOM -> customAddress
            else -> server.address
        }
        return address?.let(Ipv4::parse)
    }

    private companion object {
        const val KEY_SERVER = "online_server"
        const val KEY_CUSTOM_ADDRESS = "online_custom_address"
    }
}

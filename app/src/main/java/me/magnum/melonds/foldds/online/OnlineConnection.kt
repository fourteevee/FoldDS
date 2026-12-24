package me.magnum.melonds.foldds.online

import android.util.Log
import androidx.annotation.Keep
import javax.inject.Inject

/** Tells the emulator how to connect the console */
class OnlineConnection @Inject constructor(
    private val settings: OnlineSettingsRepository,
    private val localNetwork: LocalNetwork,
) {
    /**
     * Called by the emulator every time that a game connects to the access point.
     *
     * @param gameCode the four letters, starting at the lowest byte
     * @return the console's address, its netmask and the address of its name server. Each one can be 0 for the emulator's default
     */
    @Keep
    @Suppress("unused")
    fun getConfiguration(gameCode: Int): IntArray {
        val game = String(CharArray(4) { ((gameCode ushr (it * 8)) and 0xFF).toChar() })
        val address = runCatching { localNetwork.findAddress() }.onFailure { Log.w("OnlineConnection", "Could not find the phone's address", it) }.getOrNull()
        return intArrayOf(address?.address ?: 0, address?.netmask ?: 0, settings.getNameServer(game) ?: 0)
    }
}

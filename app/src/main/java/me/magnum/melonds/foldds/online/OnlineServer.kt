package me.magnum.melonds.foldds.online

import androidx.annotation.StringRes
import me.magnum.melonds.R

/** Nintendo closed the servers of the DS in 2014. Volunteers run these. A console uses one of them when it asks its [address] for names */
enum class OnlineServer(@StringRes val title: Int, @StringRes val description: Int, val address: String?) {
    AUTOMATIC(R.string.online_automatic, R.string.online_automatic_description, null),
    SKYTEMPLE(R.string.online_skytemple, R.string.online_skytemple_description, "91.107.226.151"),
    KAERU(R.string.online_kaeru, R.string.online_kaeru_description, "178.62.43.212"),
    WIILINK(R.string.online_wiilink, R.string.online_wiilink_description, "5.161.56.11"),
    YAWFC(R.string.online_yawfc, R.string.online_yawfc_description, "95.217.72.119"),
    CUSTOM(R.string.online_custom, R.string.online_custom_description, null),
    NONE(R.string.online_none, R.string.online_none_description, null);

    companion object {
        /** Pokémon Mystery Dungeon: Explorers of Sky, Time and Darkness. The last letter of a game code is only the region */
        private val EXPLORERS_GAMES = setOf("C2S", "YFT", "YFY")

        /** @param gameCode the code in the game's header, like "C2SE" */
        fun forGame(gameCode: String): OnlineServer {
            return if (gameCode.take(3) in EXPLORERS_GAMES) SKYTEMPLE else KAERU
        }
    }
}

package me.magnum.melonds.foldds.online

import java.net.Inet4Address

/** IPv4 addresses as numbers, which is how the emulator takes them. 0 is none */
object Ipv4 {
    fun parse(text: String): Int? {
        val parts = text.trim().split('.')
        if (parts.size != 4) return null
        return parts.fold(0) { address, part ->
            val value = part.takeIf { it.length in 1..3 && it.all { char -> char in '0'..'9' } }?.toInt()?.takeIf { it <= 255 } ?: return null
            (address shl 8) or value
        }.takeIf { it != 0 }
    }

    fun toInt(address: Inet4Address): Int {
        return address.address.fold(0) { result, byte -> (result shl 8) or (byte.toInt() and 0xFF) }
    }

    fun netmask(prefixLength: Int): Int {
        return if (prefixLength <= 0) 0 else -1 shl (32 - prefixLength.coerceAtMost(32))
    }
}

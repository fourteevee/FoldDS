package me.magnum.melonds.foldds.online

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.lang.reflect.Proxy
import java.net.Inet4Address
import java.net.InetAddress

class OnlineSettingsTest {

    private val stored = mutableMapOf<String, String?>()
    private val settings = OnlineSettingsRepository(createPreferences())

    private fun createPreferences(): SharedPreferences {
        val loader = javaClass.classLoader
        lateinit var editor: Any
        editor = Proxy.newProxyInstance(loader, arrayOf(SharedPreferences.Editor::class.java)) { _, method, arguments ->
            when (method.name) {
                "putString" -> editor.also { stored[arguments[0] as String] = arguments[1] as String? }
                "apply" -> null
                else -> throw UnsupportedOperationException(method.name)
            }
        }
        return Proxy.newProxyInstance(loader, arrayOf(SharedPreferences::class.java)) { _, method, arguments ->
            when (method.name) {
                "getString" -> stored[arguments[0] as String] ?: arguments[1]
                "edit" -> editor
                else -> throw UnsupportedOperationException(method.name)
            }
        } as SharedPreferences
    }

    @Test
    fun `reads addresses`() {
        assertEquals(0x0A00020F, Ipv4.parse("10.0.2.15"))
        assertEquals(-1, Ipv4.parse(" 255.255.255.255 "))
        listOf("", "1.2.3", "1.2.3.4.5", "1.2.3.256", "1.2.3.-4", "1.2.3.+4", "1.2..4", "a.b.c.d", "1.2.3.0004", "0.0.0.0", "example.com").forEach {
            assertNull(it, Ipv4.parse(it))
        }
        assertEquals(Ipv4.parse("192.168.1.200"), Ipv4.toInt(InetAddress.getByAddress(byteArrayOf(192.toByte(), 168.toByte(), 1, 200.toByte())) as Inet4Address))
    }

    @Test
    fun `calculates netmasks`() {
        assertEquals(0, Ipv4.netmask(0))
        assertEquals(Ipv4.parse("255.0.0.0"), Ipv4.netmask(8))
        assertEquals(Ipv4.parse("255.255.240.0"), Ipv4.netmask(20))
        assertEquals(Ipv4.parse("255.255.255.0"), Ipv4.netmask(24))
        assertEquals(-1, Ipv4.netmask(32))
    }

    @Test
    fun `every server has a valid address`() {
        OnlineServer.entries.mapNotNull { it.address }.forEach { assertNotNull(it, Ipv4.parse(it)) }
    }

    @Test
    fun `picks the server that knows the game`() {
        assertEquals(OnlineServer.AUTOMATIC, settings.server)
        listOf("C2SE", "C2SP", "YFTE", "YFYE").forEach { assertEquals(Ipv4.parse("91.107.226.151"), settings.getNameServer(it)) }
        listOf("ADAE", "####", "", "\u0000\u0000\u0000\u0000").forEach { assertEquals(Ipv4.parse("178.62.43.212"), settings.getNameServer(it)) }
    }

    @Test
    fun `uses the chosen server for every game`() {
        settings.server = OnlineServer.WIILINK
        listOf("C2SE", "ADAE").forEach { assertEquals(Ipv4.parse("5.161.56.11"), settings.getNameServer(it)) }
        settings.server = OnlineServer.NONE
        assertNull(settings.getNameServer("ADAE"))
    }

    @Test
    fun `uses the phone's name server until the other address is complete`() {
        settings.server = OnlineServer.CUSTOM
        assertNull(settings.getNameServer("ADAE"))
        settings.customAddress = "95.217.72"
        assertNull(settings.getNameServer("ADAE"))
        settings.customAddress = "95.217.72.119"
        assertEquals(Ipv4.parse("95.217.72.119"), settings.getNameServer("ADAE"))
    }

    @Test
    fun `ignores a server that doesn't exist anymore`() {
        stored["online_server"] = "SOMETHING"
        assertEquals(OnlineServer.AUTOMATIC, settings.server)
    }
}

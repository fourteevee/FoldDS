package me.magnum.melonds.foldds.password

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class RescuePasswordTest {

    // Made up for this test
    private val sos = "+4&=S18SC&@3XKT1-+TXH&T5S+J3@M66K&=0=-@6FHPW+-9K4913K&"
    private val aOk = "8+6XJK#C35&C=58H6FX-N&PJ94XJT52PT32JWTJJ634Q3M5%&3=5+%"
    private val thankYou = "Q#X#0MYS#+K0R016HS0#8&#X==T=9CT4Q=T=WQN-3-%W6MP9&1Q6FC"

    @Test
    fun `understands all kinds of passwords`() {
        val expected = listOf(Triple(sos, RescuePassword.Kind.SOS, "Sample"), Triple(aOk, RescuePassword.Kind.A_OK, "FoldDS"), Triple(thankYou, RescuePassword.Kind.THANK_YOU, "Yellow"))
        expected.forEach { (text, kind, teamName) ->
            val password = RescuePassword.parse(text)
            assertNotNull(text, password)
            assertEquals(kind, password?.kind)
            assertEquals(teamName, password?.teamName)
            assertEquals(text, password?.text)
        }
    }

    @Test
    fun `only Explorers of Sky uses them`() {
        assertTrue(RescuePassword.isUsedBy("C2SE"))
        // Explorers of Time, and a game without a code
        assertFalse(RescuePassword.isUsedBy("YFTE"))
        assertFalse(RescuePassword.isUsedBy("####"))
    }

    @Test
    fun `ignores spaces and lower case`() {
        assertEquals(sos, RescuePassword.parse(sos.lowercase().chunked(6).joinToString(" \n"))?.text)
    }

    @Test
    fun `rejects almost all mistakes`() {
        var accepted = 0
        var total = 0
        listOf(sos, aOk, thankYou).forEach { text ->
            text.indices.forEach { index ->
                RescuePassword.ALPHABET.filter { it != text[index] }.forEach { character ->
                    total++
                    if (RescuePassword.parse(text.replaceRange(index, index + 1, character.toString())) != null) accepted++
                }
            }
        }
        assertTrue("$accepted of $total", accepted < total * 0.03)
        val random = Random(1)
        assertEquals(0, (0 until 2000).count { RescuePassword.parse(PasswordPictures.randomText(random)) != null })
    }

    @Test
    fun `rejects text that isn't a password`() {
        listOf("", sos.dropLast(1), sos + "4", sos.replace('4', 'A'), "A".repeat(54)).forEach { assertNull(it, RescuePassword.parse(it)) }
    }

    @Test
    fun `there is a shape for every character`() {
        assertEquals(RescuePassword.ALPHABET.toSet(), PasswordFont.glyphs.keys)
        assertEquals(RescuePassword.ALPHABET.length, PasswordFont.glyphs.values.map { it.toList() }.toSet().size)
    }
}

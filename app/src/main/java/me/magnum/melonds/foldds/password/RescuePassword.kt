package me.magnum.melonds.foldds.password

/**
 * The 54-character passwords that Pokémon Mystery Dungeon: Explorers of Sky uses for friend rescues. The format is described in the reverse engineering work of the pmd-sky-recomp project
 * (https://github.com/DarthMDev/pmd-sky-recomp, GPLv3).
 *
 * Each character stands for 5 bits. The characters are shuffled, and the bytes that they form are a checksum followed by the encrypted mail.
 */
class RescuePassword private constructor(val text: String, val kind: Kind, val teamName: String) {

    enum class Kind(val id: Int) {
        SOS(1),
        A_OK(4),
        THANK_YOU(5),
    }

    companion object {
        const val LENGTH = 54
        const val COLUMNS = 18
        const val ALPHABET = "&67NPR89F0+#STXY45MCHJ-K12=%3Q@W"

        /** The last letter of a game code is only the region */
        private const val EXPLORERS_OF_SKY = "C2S"

        private const val PAYLOAD_SIZE = 32
        private const val TEAM_NAME_SIZE = 10

        private val CHARACTER_ORDER = intArrayOf(
            13, 7, 25, 15, 4, 29, 42, 49, 8, 19, 45, 24, 14, 26, 27, 41, 1, 32, 33, 34, 17, 51, 38, 0, 53, 10, 43,
            31, 18, 35, 44, 23, 39, 16, 28, 48, 11, 2, 36, 9, 50, 5, 40, 52, 46, 3, 30, 12, 37, 20, 47, 22, 6, 21,
        )

        private const val ENCRYPTION_TABLE =
            "2E753F99096CBC617C2A964AF46D29FA90149D336FCB493C48807B4667011759B8FA70C0447848FB268081FCFD6170C7FEA870286C9C07A4CB3F70A38CD6FFB0" +
            "7A3A3554E99A3B611641E9A390A3E9EE0EFADC9BD6FB24B5419A20BAB3517A363E600E3D02B034576981EB67F3EB8C4793CE2AAF35F47487502C3968BB471A02" +
            "A393642E8CADB1C461045FBD59211CE70E29269770A9CD18A37B747096DEA672DD1393AA906CA7B5762FA87AC88106BB8575110CD2D1C9F88170EEC871533DAF" +
            "76CB0DC15628E83C61644BB8EF3B4109720750ADF32E5C43FFC3B3327A3E9CA3C2AB106099FB088A90578A7F6190218855E8FC4B0D4A7A48C9B0C7A6D0047E05"

        private val encryptionTable = IntArray(256) { ENCRYPTION_TABLE.substring(it * 2, it * 2 + 2).toInt(16) }

        /** @param gameCode the code in the game's header, like "C2SE" */
        fun isUsedBy(gameCode: String) = gameCode.startsWith(EXPLORERS_OF_SKY)

        /** Returns the password's contents, or null if the game would reject it. [text] may contain spaces and line breaks. */
        fun parse(text: String): RescuePassword? {
            val password = clean(text)
            if (password.length != LENGTH) return null

            val bits = BooleanArray(LENGTH * 5)
            CHARACTER_ORDER.forEachIndexed { index, position ->
                val value = ALPHABET.indexOf(password[position])
                if (value < 0) return null
                repeat(5) { bits[index * 5 + it] = (value shr it) and 1 != 0 }
            }
            fun read(from: Int, count: Int) = (0 until count).sumOf { if (bits[from + it]) 1 shl it else 0 }

            val checksum = read(0, 8)
            val period = (checksum and 15) + (checksum shr 4) + 8
            val step = if (checksum and 1 != 0) 1 else -1
            val payload = IntArray(PAYLOAD_SIZE) { (read(8 + it * 8, 8) - encryptionTable[(checksum + it % period * step) and 0xFF]) and 0xFF }
            if ((payload.sum() + (1..PAYLOAD_SIZE).sum()) and 0xFF != checksum) return null

            // The checksum is short. These don't have to be right for the game, but they always are in real passwords
            val unusedBits = read(8 + PAYLOAD_SIZE * 8, 6)
            val kind = Kind.entries.find { it.id == payload[0] and 15 }
            if (unusedBits != 0 || kind == null) return null

            fun payloadByte(bit: Int) = ((payload[bit / 8] or ((payload.getOrNull(bit / 8 + 1) ?: 0) shl 8)) shr (bit % 8)) and 0xFF
            // The kind, dungeon and floor are followed by the dungeon's seed in requests, and then by the mail's number and the revives that are left
            val nameStart = 4 + 7 + 7 + (if (kind == Kind.SOS) 24 else 0) + 64 + 4
            val name = (0 until TEAM_NAME_SIZE).map { payloadByte(nameStart + it * 8) }.takeWhile { it != 0 }
            if (name.any { it < 0x20 }) return null

            return RescuePassword(password, kind, name.map { if (it < 0x7F) it.toChar() else '?' }.joinToString(""))
        }

        /** Removes spaces and line breaks. The game has no lower case letters in its passwords. */
        fun clean(text: String) = text.filterNot { it.isWhitespace() }.uppercase()

        /** The password like the game shows it: three lines of three groups */
        fun format(text: String) = text.chunked(COLUMNS).joinToString("\n") { line -> line.chunked(COLUMNS / 3).joinToString(" ") }
    }
}

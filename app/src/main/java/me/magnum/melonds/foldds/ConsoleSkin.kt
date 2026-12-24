package me.magnum.melonds.foldds

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

enum class ConsoleModel(val displayName: String) {
    ORIGINAL("Original DS"),
    LITE("DS Lite"),
    DSI("DSi"),
}

enum class InteriorStyle(val displayName: String) {
    MATCHING("Same as lid"),
    BLACK("Black"),
    WHITE("White"),
}

/**
 * How the console looks. [lidColor] is an opaque ARGB color and can be anything. Every other color is derived from it and from the [interior] style.
 */
data class ConsoleSkin(
    val model: ConsoleModel,
    val lidColor: Int,
    val interior: InteriorStyle,
) {

    val bodyColor: Int get() = when (interior) {
        InteriorStyle.MATCHING -> lidColor
        InteriorStyle.BLACK -> 0xFF202124.toInt()
        InteriorStyle.WHITE -> 0xFFEFEFED.toInt()
    }

    /** Buttons are a touch away from the body, so that they are visible on every color. */
    val buttonColor: Int get() = if (luminance(bodyColor) > 0.35f) mix(bodyColor, WHITE, 0.45f) else mix(bodyColor, WHITE, 0.10f)

    val labelColor: Int get() = labelOn(bodyColor)

    fun serialize() = "${model.name}|${"%08X".format(lidColor)}|${interior.name}"

    companion object {
        const val WHITE = 0xFFFFFFFF.toInt()
        const val BLACK = 0xFF000000.toInt()

        val DEFAULT = ConsoleSkin(ConsoleModel.LITE, 0xFF23449B.toInt(), InteriorStyle.BLACK)

        /** Unknown or damaged values fall back to [DEFAULT], so that a bad preference can never prevent a game from starting. */
        fun deserialize(value: String?): ConsoleSkin {
            val parts = value?.split('|')?.takeIf { it.size == 3 } ?: return DEFAULT
            val model = ConsoleModel.entries.firstOrNull { it.name == parts[0] } ?: return DEFAULT
            val color = parts[1].toLongOrNull(16)?.toInt() ?: return DEFAULT
            val interior = InteriorStyle.entries.firstOrNull { it.name == parts[2] } ?: return DEFAULT
            return ConsoleSkin(model, color or BLACK, interior)
        }

        fun mix(from: Int, to: Int, amount: Float): Int {
            fun channel(shift: Int): Int {
                val a = (from ushr shift) and 0xFF
                val b = (to ushr shift) and 0xFF
                return (a + (b - a) * amount).roundToInt().coerceIn(0, 255)
            }
            return BLACK or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
        }

        fun withAlpha(color: Int, alpha: Float) = (color and 0x00FFFFFF) or ((alpha * 255).roundToInt().coerceIn(0, 255) shl 24)

        /** Relative luminance, as defined by WCAG. */
        fun luminance(color: Int): Float {
            fun linear(shift: Int): Float {
                val c = ((color ushr shift) and 0xFF) / 255f
                return if (c <= 0.03928f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)
            }
            return 0.2126f * linear(16) + 0.7152f * linear(8) + 0.0722f * linear(0)
        }

        /** Tint of [background] that is readable on top of it. */
        fun labelOn(background: Int): Int {
            // Black and white have the same contrast against a luminance of about 0.18
            val target = if (luminance(background) > 0.18f) BLACK else WHITE
            return listOf(0.66f, 0.75f, 0.85f).map { mix(background, target, it) }.firstOrNull { contrast(it, background) >= 4f } ?: target
        }

        fun contrast(a: Int, b: Int): Float {
            val la = luminance(a)
            val lb = luminance(b)
            return (max(la, lb) + 0.05f) / (min(la, lb) + 0.05f)
        }
    }
}

data class ConsoleColorPreset(val name: String, val lidColor: Int, val interior: InteriorStyle)

/** Colors inspired by the ones each model was sold in. */
object ConsoleColorPresets {
    private fun preset(name: String, rgb: Long, interior: InteriorStyle) = ConsoleColorPreset(name, (0xFF000000 or rgb).toInt(), interior)

    fun forModel(model: ConsoleModel): List<ConsoleColorPreset> = when (model) {
        ConsoleModel.ORIGINAL -> listOf(
            preset("Titanium", 0xA9ADB3, InteriorStyle.MATCHING),
            preset("Pure White", 0xECEDEC, InteriorStyle.WHITE),
            preset("Graphite", 0x3B3D42, InteriorStyle.BLACK),
            preset("Electric Blue", 0x1F55BE, InteriorStyle.BLACK),
            preset("Hot Red", 0xBE1E2A, InteriorStyle.BLACK),
            preset("Turquoise", 0x8DB9CF, InteriorStyle.MATCHING),
            preset("Candy Pink", 0xE4A8BE, InteriorStyle.MATCHING),
            preset("Yellow", 0xF7E9A8, InteriorStyle.MATCHING),
        )
        ConsoleModel.LITE -> listOf(
            preset("Polar White", 0xF3F4F4, InteriorStyle.WHITE),
            preset("Onyx", 0x1B1B1E, InteriorStyle.BLACK),
            preset("Cobalt / Black", 0x23449B, InteriorStyle.BLACK),
            preset("Crimson / Black", 0x8F1A2C, InteriorStyle.BLACK),
            preset("Coral Pink", 0xF1B3BF, InteriorStyle.MATCHING),
            preset("Ice Blue", 0xBCDDE6, InteriorStyle.MATCHING),
            preset("Metallic Rose", 0xD6A7A0, InteriorStyle.MATCHING),
            preset("Gloss Silver", 0xB8BBC0, InteriorStyle.MATCHING),
            preset("Navy", 0x1F2A50, InteriorStyle.MATCHING),
            preset("Lime / Black", 0xA3C83B, InteriorStyle.BLACK),
            preset("Yellow", 0xF7E9A8, InteriorStyle.MATCHING),
        )
        ConsoleModel.DSI -> listOf(
            preset("Matte Black", 0x27272A, InteriorStyle.BLACK),
            preset("Matte White", 0xE8E8E5, InteriorStyle.WHITE),
            preset("Blue", 0x3E7CAE, InteriorStyle.BLACK),
            preset("Light Blue", 0xA5CFDF, InteriorStyle.WHITE),
            preset("Pink", 0xE58DAC, InteriorStyle.WHITE),
            preset("Red", 0xA4172B, InteriorStyle.BLACK),
            preset("Lime Green", 0xA9CC4A, InteriorStyle.WHITE),
            preset("Yellow", 0xF7E9A8, InteriorStyle.WHITE),
        )
    }
}

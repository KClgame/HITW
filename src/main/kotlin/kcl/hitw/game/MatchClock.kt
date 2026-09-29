package kcl.hitw.game

import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor

/**
 * MCC Island countdown drawn in the boss-bar title.
 *
 * The pack's white boss-bar sprite is fully transparent. The gray plate is
 * `mcc:boss_bar` U+E43F (`background/35.png`): a 128×26 image drawn at height
 * 13. Minecraft's advance is the opaque columns plus one, times 13/26: 36px.
 * The gray ink itself is 35px. Digits are Pinch at size 7 (`mcc:hud_offset_3`),
 * centered on that ink.
 */
object MatchClock {
	private val plateFont = Key.key("mcc", "boss_bar")
	private val digitFont = Key.key("mcc", "hud_offset_3")
	private val paddingFont = Key.key("minecraft", "padding")

	private const val plate = "\uE43F"

	/** Rendered advance of U+E43F, in half-pixels. (71 opaque columns + 1) × 0.5 = 36px. */
	private const val plateHalves = 72

	/** Solid gray ink, in half-pixels. Source x 0..69 at ½ scale = 35px. */
	private const val visibleHalves = 70

	fun title(remainingSeconds: Int): Component {
		val safe = remainingSeconds.coerceAtLeast(0)
		val label = "%02d:%02d".format(safe / 60, safe % 60)
		val textHalves = label.sumOf { halves(it) }
		val left = (visibleHalves - textHalves) / 2
		val tail = visibleHalves - left - textHalves
		return Component.text(plate).font(plateFont)
			.append(shift(left - plateHalves))
			.append(Component.text(label).font(digitFont).color(NamedTextColor.WHITE))
			.append(shift(tail))
	}

	/** Pinch size 7, in half-pixels: '1' is 4px, ':' is 2px, every other digit is 5px. */
	private fun halves(ch: Char): Int = when (ch) {
		'1' -> 8
		':' -> 4
		else -> 10
	}

	private fun shift(halves: Int): Component {
		if (halves == 0) return Component.empty()
		var left = kotlin.math.abs(halves)
		val chars = if (halves < 0) NEGATIVE else POSITIVE
		val out = StringBuilder()
		for (i in STEPS.indices) {
			while (left >= STEPS[i]) {
				out.append(chars[i])
				left -= STEPS[i]
			}
		}
		return Component.text(out.toString()).font(paddingFont)
	}

	private val STEPS = intArrayOf(
		1000, 800, 600, 400, 200, 180, 160, 140, 120, 100,
		80, 60, 40, 20, 18, 16, 14, 12, 10, 8, 6, 4, 2, 1
	)
	private val POSITIVE = charArrayOf(
		'\uE017', '\uE016', '\uE015', '\uE014', '\uE013', '\uE012', '\uE011', '\uE010', '\uE00F', '\uE00E',
		'\uE00D', '\uE00C', '\uE00B', '\uE00A', '\uE009', '\uE008', '\uE007', '\uE006', '\uE005', '\uE004',
		'\uE003', '\uE002', '\uE001', '\uE000'
	)
	private val NEGATIVE = charArrayOf(
		'\uE02F', '\uE02E', '\uE02D', '\uE02C', '\uE02B', '\uE02A', '\uE029', '\uE028', '\uE027', '\uE026',
		'\uE025', '\uE024', '\uE023', '\uE022', '\uE021', '\uE020', '\uE01F', '\uE01E', '\uE01D', '\uE01C',
		'\uE01B', '\uE01A', '\uE019', '\uE018'
	)
}

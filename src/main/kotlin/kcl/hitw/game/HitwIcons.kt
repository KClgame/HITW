package kcl.hitw.game

import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor

/**
 * Chat glyphs from the installed MCCI pack, font `mcc:icon`.
 *
 * Code points are from MCCI261211 `assets/mcc/font/icon.json` (ascent 7).
 *
 * | Char   | File                                      |
 * | U+E15C | game_icons/game_hole_in_the_wall_small.png |
 * | U+E3BA | tick_small.png                            |
 * | U+E40E | warning_orange.png                        |
 * | U+E411 | warning_red.png                           |
 * | U+E309 | skull_small.png                           |
 * | U+E300 | score_point.png                           |
 */
object HitwIcons {
	val FONT: Key = Key.key("mcc", "icon")

	const val HITW: String = "\uE15C"
	const val TICK: String = "\uE3BA"
	const val WARNING: String = "\uE411"
	const val WARNING_ORANGE: String = "\uE40E"
	const val SKULL: String = "\uE309"
	const val POINTS: String = "\uE300"
	/** `crown/8.png`, ascent 7. U+E08A is the big crown. */
	const val CROWN: String = "\uE089"

	fun glyph(char: String, color: TextColor = NamedTextColor.WHITE): Component =
		Component.text(char).font(FONT).color(color)
}

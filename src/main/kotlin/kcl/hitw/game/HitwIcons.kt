package kcl.hitw.game

import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor

/**
 * Chat glyphs from the installed MCCI pack, font `mcc:icon`.
 *
 * | Char   | File                                      |
 * | U+E159 | game_icons/game_hole_in_the_wall_small.png |
 * | U+E3B3 | tick_small.png                            |
 * | U+E40A | warning_red.png                           |
 * | U+E306 | skull_small.png                           |
 * | U+E2FD | score_point.png                           |
 */
object HitwIcons {
	val FONT: Key = Key.key("mcc", "icon")

	const val HITW: String = "\uE159"
	const val TICK: String = "\uE3B3"
	const val WARNING: String = "\uE40A"
	const val SKULL: String = "\uE306"
	const val POINTS: String = "\uE2FD"

	fun glyph(char: String): Component =
		Component.text(char).font(FONT).color(NamedTextColor.WHITE)
}

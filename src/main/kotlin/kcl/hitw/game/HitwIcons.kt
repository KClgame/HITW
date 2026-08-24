package kcl.hitw.game

import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor

/**
 * HITW private-use glyphs in font `hitw:icon` (server resource pack).
 *
 * | Char   | Glyph   |
 * | U+E000 | HITW    |
 * | U+E001 | tick    |
 * | U+E002 | warning |
 * | U+E003 | skull   |
 * | U+E004 | points  |
 */
object HitwIcons {
	val FONT: Key = Key.key("hitw", "icon")

	const val HITW: String = "\uE000"
	const val TICK: String = "\uE001"
	const val WARNING: String = "\uE002"
	const val SKULL: String = "\uE003"
	const val POINTS: String = "\uE004"

	fun glyph(char: String): Component =
		Component.text(char).font(FONT).color(NamedTextColor.WHITE)
}

package kcl.hitw.game

/** Plus badge. Separate from [PlayerRank], drawn after the player name. Uses the simple glyphs. */
enum class PlayerPlus(val id: String, val glyph: String) {
	PLUS_1("plus_1", "\uE2F2"),
	PLUS_2("plus_2", "\uE2F4"),
	PLUS_3("plus_3", "\uE2F6"),
	;

	companion object {
		fun parse(raw: String): PlayerPlus? {
			val key = raw.trim().replace("-", "_").replace(' ', '_')
			val normalized = when (key.lowercase()) {
				"plus_1_simple" -> "plus_1"
				"plus_2_simple" -> "plus_2"
				"plus_3_simple" -> "plus_3"
				else -> key
			}
			return entries.find { it.id.equals(normalized, true) }
		}
	}
}

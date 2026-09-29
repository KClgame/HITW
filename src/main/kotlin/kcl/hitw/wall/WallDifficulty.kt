package kcl.hitw.wall

enum class WallDifficulty {
	EASY, MEDIUM, DIFFICULT, EXTREME;

	val id: String get() = name.lowercase()

	companion object {
		fun parse(raw: String): WallDifficulty? {
			if (raw.equals("hard", ignoreCase = true)) return DIFFICULT
			return entries.find { it.id.equals(raw, ignoreCase = true) }
		}
	}
}

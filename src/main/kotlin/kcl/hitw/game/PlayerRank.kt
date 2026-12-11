package kcl.hitw.game

/** Privilege badge from `mcc:icon` `ranks_short`. It belongs to the player, not the match place. */
enum class PlayerRank(val id: String, val glyph: String) {
	BASIC("basic", "\uE2ED"),
	CONTESTANT("contestant", "\uE2EE"),
	MOD("mod", "\uE2EF"),
	NOXCREW("noxcrew", "\uE2F0"),
	RANK_1("rank_1", "\uE2F7"),
	RANK_2("rank_2", "\uE2F8"),
	RANK_3("rank_3", "\uE2F9"),
	RANK_4("rank_4", "\uE2FA"),
	VIP("vip", "\uE2FB"),
	;

	companion object {
		fun parse(raw: String): PlayerRank? {
			val key = raw.trim().replace('-', '_').replace(' ', '_')
			return entries.find { it.id.equals(key, true) }
		}
	}
}

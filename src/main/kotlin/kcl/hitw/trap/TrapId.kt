package kcl.hitw.trap

enum class TrapCategory {
	EFFECT,
	ITEM,
	AGGRESSIVE,
	ENVIRONMENT,
	FRIENDLY,
}

/**
 * One trap kind. [maps] null means every map. Names in [maps] are the only
 * maps that can roll it. dojo is listed for later; this plugin does not ship that map.
 */
enum class TrapId(
	val category: TrapCategory,
	val title: String,
	val maps: Set<String>?,
	slug: String = "",
	val aliases: Set<String> = emptySet(),
) {
	SPRINGY_SHOES(TrapCategory.EFFECT, "Springy Shoes", null),
	SUPER_SPEED(TrapCategory.EFFECT, "Super Speed", null),
	SLOW_FALLING(TrapCategory.EFFECT, "Low Gravity", null, "low_gravity", setOf("slow_falling")),
	LEG_DAY(TrapCategory.EFFECT, "Leg Day", null),

	SNOWBALL_FIGHT(TrapCategory.ITEM, "Snowball Fight", null),
	HOT_POTATO(TrapCategory.ITEM, "Hot Potato", null),
	FISHING_ROD(TrapCategory.ITEM, "Fishing Rod", null),
	LEVI_DART(TrapCategory.ITEM, "Levitation Dart", null),
	COBWEB(TrapCategory.ITEM, "Cobwebs", null, "cobwebs", setOf("cobweb")),
	BLAST_OFF(TrapCategory.ITEM, "Blast-Off", null),
	ONE_PUNCH(TrapCategory.ITEM, "One Punch", null),

	PILLAGERS(TrapCategory.AGGRESSIVE, "Pillagers", null),
	SO_LONELY(TrapCategory.AGGRESSIVE, "So Lonely", null),
	CREEPY_CRAWLIES(TrapCategory.AGGRESSIVE, "Creepy Crawlies", null),
	REVENGE(TrapCategory.AGGRESSIVE, "Revenge", null),
	MUMMY(TrapCategory.AGGRESSIVE, "Mummy?", setOf("beach", "classic", "fishbowl", "dojo")),
	FEELING_HOT(TrapCategory.AGGRESSIVE, "Feeling Hot", null),
	HOGLIN(TrapCategory.AGGRESSIVE, "Hoglins", setOf("beach", "classic", "dojo"), "hoglins", setOf("hoglin")),

	MATRIX(TrapCategory.ENVIRONMENT, "Matrix", null),
	SANDFALL(TrapCategory.ENVIRONMENT, "Sandfall", null, aliases = setOf("falling_sand")),
	CHICKEN_TORNADO(TrapCategory.ENVIRONMENT, "Chicken Storm", null, "chicken_storm", setOf("chicken_tornado")),
	EGGS(TrapCategory.ENVIRONMENT, "Eggs", null),
	ARROW_STORM(TrapCategory.ENVIRONMENT, "Arrow Storm", null),
	HOT_COAL(TrapCategory.ENVIRONMENT, "Hot Coal", setOf("classic", "dojo")),
	STICKY_SHOES(TrapCategory.ENVIRONMENT, "Sticky Shoes", setOf("classic", "dojo")),

	SWIMMY_FISH(TrapCategory.FRIENDLY, "Swimmy Fish", null),
	HMM(TrapCategory.FRIENDLY, "Hmm!", null),
	JACK_SNOW(TrapCategory.FRIENDLY, "Jack Frost", null, "jack_frost", setOf("jack_snow")),
	;

	/** Name used by `/hitw trap`. Old ids stay in [aliases]. The enum constant itself is what PDC stores. */
	val commandName: String = slug.ifEmpty { name.lowercase() }

	fun allowedOn(mapId: String): Boolean = maps == null || mapId.lowercase() in maps

	companion object {
		fun parse(raw: String): TrapId? {
			val trimmed = raw.trim()
			val key = trimmed.replace('-', '_').replace(' ', '_').lowercase()
			return entries.find { id ->
				id.commandName == key ||
					id.name.equals(key, true) ||
					id.aliases.any { it.equals(key, true) } ||
					id.title.equals(trimmed, true)
			}
		}

		fun pool(category: TrapCategory, mapId: String): List<TrapId> =
			entries.filter { it.category == category && it.allowedOn(mapId) }
	}
}

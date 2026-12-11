package kcl.hitw.game

import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.ShadowColor
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.title.Title
import org.bukkit.entity.Player
import java.time.Duration

object RoundEnd {
	private val MCC_ICON = Key.key("mcc", "icon")
	private val VANILLA = Key.key("minecraft", "default")
	private val PADDING = Key.key("minecraft", "padding")
	private val AQUA = TextColor.color(0x55FFFF)
	private val LIME = TextColor.color(0x55FF55)
	private val GRAY = TextColor.color(0xAAAAAA)
	/** Death chat, except the player name and the +score digits. */
	private val DEATH_GRAY = TextColor.color(0xA8B0B0)
	private val RED = TextColor.color(0xFF5555)
	private val WHITE = NamedTextColor.WHITE
	private val ELIMINATED_RED = TextColor.color(0xFC5454)
	private val VICTORY_GREEN = TextColor.color(0x4AE258)
	private val SURVIVOR = TextColor.color(0x61E8EA)

	/** MCCI261211 `mcc:icon` breakdown.png (`U+E01F`). U+E01E is padding, not the arrow. */
	private const val ARROW = "\uE01F"
	/**
	 * MCCI `minecraft:padding` (invisible): U+E00B +20px, U+E002 +2px, U+E01E -6px = 16px indent.
	 */
	private const val STAT_INDENT = "\uE00B\uE002\uE01E"

	private fun hitwIcon(): Component = HitwIcons.glyph(HitwIcons.HITW)

	private fun text(value: String, color: TextColor): Component =
		Component.text(value).font(VANILLA).color(color)

	/** Same drop shadow the client uses when a component does not set one: RGB × 0.25. */
	private fun defaultShadow(color: TextColor): ShadowColor = ShadowColor.shadowColor(
		(color.red() * 0.25).toInt(),
		(color.green() * 0.25).toInt(),
		(color.blue() * 0.25).toInt(),
		0xFF
	)

	private fun gap(): Component = Component.space().font(VANILLA)

	/** `[icon]` using vanilla brackets so the glyph sits between them. */
	private fun wrappedIcon(bracketColor: TextColor): Component =
		text("[", bracketColor)
			.append(hitwIcon())
			.append(text("]", bracketColor))

	fun survivedLine(): Component =
		wrappedIcon(AQUA)
			.append(gap())
			.append(text("You survived the round!", LIME))
			.append(gap())
			.append(text("[", GRAY))
			.append(text("+70", NamedTextColor.WHITE))
			.append(HitwIcons.glyph(HitwIcons.POINTS))
			.append(text("]", GRAY))

	fun standByLine(): Component =
		wrappedIcon(AQUA)
			.append(gap())
			.append(text("Stand by for the game to begin...", AQUA))

	fun gameStartedLine(): Component =
		wrappedIcon(AQUA)
			.append(gap())
			.append(text("Game Started!", AQUA))

	fun gameOverLine(): Component =
		wrappedIcon(AQUA)
			.append(gap())
			.append(text("Game Over!", AQUA))

	fun winnersLine(winners: List<Player>): Component {
		var line = wrappedIcon(LIME)
			.append(gap())
			.append(text("Game Winner(s): ", LIME))
		if (winners.isEmpty()) {
			return line.append(text("None", WHITE))
		}
		winners.forEachIndexed { index, player ->
			if (index > 0) {
				line = line.append(text(" and ", LIME))
			}
			line = line.append(text(player.name, WHITE))
		}
		return line
	}

	/**
	 * Personal recap for players who lasted until the timed clock ran out.
	 */
	fun tiedCard(
		playerName: String,
		finishedSeconds: Int,
		dodged: Int,
		traps: Int,
		outlived: Int
	): List<Component> = listOf(
		text("[", LIME)
			.append(HitwIcons.glyph(HitwIcons.TICK))
			.append(text("]", LIME))
			.append(gap())
			.append(text(playerName, WHITE))
			.append(text(", you survived the walls!", LIME))
	) + recapStats(finishedSeconds, dodged, traps, outlived)

	enum class EndTitle { ELIMINATED, GAME_OVER, VICTORY }

	/**
	 * Shown for 5s with no fade. Eliminated and Game over use #FC5454.
	 * Victory uses #4AE258. The place is white; survivor! is #61E8EA.
	 */
	fun resultTitle(kind: EndTitle, place: Int): Title {
		val (heading, color) = when (kind) {
			EndTitle.ELIMINATED -> "Eliminated" to ELIMINATED_RED
			EndTitle.GAME_OVER -> "Game over!" to ELIMINATED_RED
			EndTitle.VICTORY -> "Victory!" to VICTORY_GREEN
		}
		val title = text(heading, color)
			.decorate(TextDecoration.BOLD)
			.shadowColor(defaultShadow(color))
		val subtitle = text(ordinal(place), WHITE)
			.shadowColor(defaultShadow(WHITE))
			.append(gap())
			.append(text("survivor!", SURVIVOR).shadowColor(defaultShadow(SURVIVOR)))
		return Title.title(title, subtitle, RESULT_TIMES)
	}

	/** Points everyone except the dead player earns from that death. */
	const val DEATH_SCORE: Int = 40

	/**
	 * Privilege badge, crown, and name. One piece so the death line can move it later.
	 * [nameColor] stays white until a config supplies another color.
	 */
	fun playerTag(
		name: String,
		rank: PlayerRank,
		plus: PlayerPlus? = null,
		nameColor: TextColor = WHITE,
		iconColor: TextColor = WHITE,
	): Component {
		var tag = HitwIcons.glyph(rank.glyph, iconColor)
			.append(gap())
			.append(HitwIcons.glyph(HitwIcons.CROWN, iconColor))
			.append(gap())
			.append(text(name, nameColor))
		if (plus != null) {
			tag = tag.append(gap()).append(HitwIcons.glyph(plus.glyph, iconColor))
		}
		return tag
	}

	/** `[skull] <player> is at an all slime low.` plus `[+40 score]` when [showScore] is set. */
	fun deathLine(
		name: String,
		rank: PlayerRank,
		plus: PlayerPlus? = null,
		nameColor: TextColor = WHITE,
		showScore: Boolean = true,
	): Component {
		var line = text("[", DEATH_GRAY)
			.append(HitwIcons.glyph(HitwIcons.SKULL, DEATH_GRAY))
			.append(text("] ", DEATH_GRAY))
			.append(playerTag(name, rank, plus, nameColor, DEATH_GRAY))
			.append(text(" is at an all slime low.", DEATH_GRAY))
		if (showScore) {
			line = line
				.append(text("[", DEATH_GRAY))
				.append(text("+$DEATH_SCORE", WHITE))
				.append(HitwIcons.glyph(HitwIcons.POINTS, DEATH_GRAY))
				.append(text("]", DEATH_GRAY))
		}
		return line
	}

	/** Death before the timed clock runs out. Place is 1st/2nd/3rd… */
	fun eliminatedCard(
		playerName: String,
		place: Int,
		finishedSeconds: Int,
		dodged: Int,
		traps: Int,
		outlived: Int
	): List<Component> = listOf(
		text("[", RED)
			.append(HitwIcons.glyph(HitwIcons.SKULL))
			.append(text("]", RED))
			.append(gap())
			.append(text(playerName, WHITE))
			.append(text(", You were eliminated in ", RED))
			.append(text(ordinal(place), WHITE))
	) + recapStats(finishedSeconds, dodged, traps, outlived)

	fun ordinal(place: Int): String {
		val n = place.coerceAtLeast(1)
		val mod100 = n % 100
		val suffix = when {
			mod100 in 11..13 -> "th"
			n % 10 == 1 -> "st"
			n % 10 == 2 -> "nd"
			n % 10 == 3 -> "rd"
			else -> "th"
		}
		return "$n$suffix"
	}

	private fun recapStats(finishedSeconds: Int, dodged: Int, traps: Int, outlived: Int): List<Component> = listOf(
		recapLine("Finished in", formatMatchTime(finishedSeconds), unit = null),
		recapLine("Dodged", dodged.coerceAtLeast(0).toString(), "walls"),
		recapLine("Survived", traps.coerceAtLeast(0).toString(), "traps"),
		recapLine("Outlived", outlived.coerceAtLeast(0).toString(), "players"),
	)

	private fun formatMatchTime(seconds: Int): String {
		val safe = seconds.coerceAtLeast(0)
		return "${safe / 60}m ${safe % 60}s"
	}

	/** Padding indent + MCCI breakdown arrow (PNG is already pale gray; do not re-tint). */
	private fun recapLine(label: String, value: String, unit: String?): Component {
		var line = Component.text(STAT_INDENT).font(PADDING)
			.append(Component.text(ARROW).font(MCC_ICON).color(WHITE))
			.append(gap())
			.append(text("$label ", GRAY))
			.append(text(value, WHITE))
		if (unit != null) {
			line = line.append(text(" $unit", GRAY))
		}
		return line.append(text(".", WHITE))
	}

	private val RESULT_TIMES: Title.Times = Title.Times.times(
		Duration.ZERO,
		Duration.ofSeconds(5),
		Duration.ZERO
	)
}

package kcl.hitw.game

import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor
import org.bukkit.entity.Player

object RoundEnd {
	private val MCC_ICON = Key.key("mcc", "icon")
	private val VANILLA = Key.key("minecraft", "default")
	private val PADDING = Key.key("minecraft", "padding")
	private val AQUA = TextColor.color(0x55FFFF)
	private val LIME = TextColor.color(0x55FF55)
	private val GRAY = TextColor.color(0xAAAAAA)
	private val RED = TextColor.color(0xFF5555)
	private val WHITE = NamedTextColor.WHITE

	/** MCCI `mcc:icon` — HITW small, score_point (same art as session settings score.png). */
	private const val HITW = "\uE151"
	private const val SCORE = "\uE2F4"
	/** MCCI `mcc:icon` tick_small.png, chat-aligned (ascent 7). */
	private const val TICK_SMALL = "\uE3A9"
	/** MCCI `mcc:icon` skull_small.png (`U+E2FC`). */
	private const val SKULL_SMALL = "\uE2FC"
	/** MCCI `mcc:icon` breakdown.png (`U+E01E` in `assets/mcc/font/icon.json`). */
	private const val ARROW = "\uE01E"
	/**
	 * MCCI `minecraft:padding` (invisible): U+E00B +20px, U+E002 +2px, U+E01E -6px = 16px indent.
	 */
	private const val STAT_INDENT = "\uE00B\uE002\uE01E"

	private fun mccIcon(char: String): Component =
		Component.text(char).font(MCC_ICON).color(NamedTextColor.WHITE)

	private fun hitwIcon(): Component = mccIcon(HITW)

	private fun text(value: String, color: TextColor): Component =
		Component.text(value).font(VANILLA).color(color)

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
			.append(mccIcon(SCORE))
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
			.append(Component.text(TICK_SMALL).font(MCC_ICON).color(WHITE))
			.append(text("]", LIME))
			.append(gap())
			.append(text(playerName, WHITE))
			.append(text(", you survived the walls!", LIME))
	) + recapStats(finishedSeconds, dodged, traps, outlived)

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
			.append(Component.text(SKULL_SMALL).font(MCC_ICON).color(WHITE))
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
}

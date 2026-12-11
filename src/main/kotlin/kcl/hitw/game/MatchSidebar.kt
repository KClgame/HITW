package kcl.hitw.game

import kcl.hitw.HITWplugin
import io.papermc.paper.scoreboard.numbers.NumberFormat
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Bukkit
import org.bukkit.scoreboard.Criteria
import org.bukkit.scoreboard.DisplaySlot
import org.bukkit.scoreboard.Objective
import org.bukkit.scoreboard.Score
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

/**
 * MCC Island sidebar. One board per player so the personal row can show that
 * viewer's own name. Red scores are blanked with [NumberFormat.blank].
 *
 * Widths are Pinch (`mcc:hud`) half-pixels. Lines are padded to one target so
 * the client-left entries share a right edge and the centered rows sit in the
 * same box as the title.
 */
internal class MatchSidebar(
	private val plugin: HITWplugin,
	private val state: () -> SidebarState,
) {
	private val boards = HashMap<UUID, Board>()
	private var task: org.bukkit.scheduler.BukkitTask? = null
	private var visible: Boolean = false

	fun show() {
		hide()
		visible = true
		refresh()
		task = plugin.server.scheduler.runTaskTimer(plugin, Runnable { refresh() }, 20L, 20L)
	}

	fun hide() {
		visible = false
		task?.cancel()
		task = null
		val main = Bukkit.getScoreboardManager().mainScoreboard
		boards.keys.mapNotNull { Bukkit.getPlayer(it) }.forEach { it.scoreboard = main }
		boards.clear()
	}

	fun refresh() {
		if (!visible) return
		val now = SidebarState.clock.format(ZonedDateTime.now(SHANGHAI))
		val snap = state()
		val shared = sharedWidth(snap, now)
		val online = Bukkit.getOnlinePlayers()
		boards.keys.retainAll(online.map { it.uniqueId }.toSet())
		for (player in online) {
			val place = snap.places[player.uniqueId]
			val score = snap.scores[player.uniqueId] ?: 0
			val rank = plugin.hitwConfig.playerRank(player.uniqueId).glyph
			val plus = plugin.hitwConfig.playerPlus(player.uniqueId)?.glyph
			val target = maxOf(shared, personalMin(player.name, place, score, plus != null)) + EXTRA_NAME_DOTS * VANILLA_DOT
			val board = boards.getOrPut(player.uniqueId) { create(player) }
			apply(board, snap, player.name, place, score, rank, plus, now, target)
		}
	}

	private fun create(player: org.bukkit.entity.Player): Board {
		val manager = Bukkit.getScoreboardManager()
		val board = manager.newScoreboard
		val objective = board.registerNewObjective("hitw", Criteria.DUMMY, title())
		objective.numberFormat(NumberFormat.blank())
		objective.displaySlot = DisplaySlot.SIDEBAR
		val scores = Array(ROWS) { index ->
			val row = objective.getScore("r$index")
			row.score = ROWS - index
			row.numberFormat(NumberFormat.blank())
			row
		}
		player.scoreboard = board
		return Board(objective, scores)
	}

	private fun apply(
		board: Board,
		snap: SidebarState,
		name: String,
		place: Int?,
		score: Int,
		rank: String,
		plus: String?,
		now: String,
		target: Int,
	) {
		board.objective.displayName(title())
		val rows = arrayOf(
			left(target, hud("MAP:", AQUA), hud(" ${snap.mapId}", WHITE)),
			left(
				target,
				hud("PLAYERS REMAINING:", LIME),
				hud(" ${snap.alive}/${snap.cap}", WHITE),
			),
			left(
				target,
				hud("TRAP FREQUENCY:", TRAP),
				hud(" ${snap.trapSeconds}s", WHITE),
			),
			left(
				target,
				hud("WALL DIFFICULTY:", WALL),
				hud(" ${snap.difficulty}", WHITE),
			),
			left(
				target,
				hud("WALL SPEED:", WALL),
				hud(" ${snap.speed}", WHITE),
			),
			blank(target),
			left(target, hud("PERSONAL SCORE:", SCORE_COLOR)),
			personal(name, place, score, rank, plus, target),
			blank(target),
			centered(
				boardWidth(target),
				hud("PLAY.", WHITE),
				hud("MCCISLAND", OLIVE),
				hud(".NET", WHITE),
			),
			centered(boardWidth(target), hud(now, GRAY)),
		)
		for (i in rows.indices) {
			board.rows[i].customName(rows[i])
		}
	}

	private fun title(): Component =
		root()
			.append(hud(TITLE_SPACES, WHITE))
			.append(hud("MCCI:", OLIVE))
			.append(hud(" HOLE IN THE WALL", WHITE))
			.append(shift(RIGHT_HALVES))

	private fun left(content: Int, vararg parts: Component): Component {
		var line = root().append(hud(LEFT_SPACES, WHITE))
		var used = 0
		for (part in parts) {
			line = line.append(part)
			used += textHalves(part)
		}
		return line.append(shift((content - used).coerceAtLeast(0) + RIGHT_HALVES))
	}

	private fun blank(content: Int): Component =
		root().append(hud(LEFT_SPACES, WHITE)).append(shift(content + RIGHT_HALVES))

	/** Glyphs sit on the same center the client uses for the title, inside the full sidebar width. */
	private fun centered(board: Int, vararg parts: Component): Component {
		val used = parts.sumOf { textHalves(it) }
		val leftPad = (board / 2 - used / 2).coerceAtLeast(0)
		val rightPad = (board - leftPad - used).coerceAtLeast(0)
		var line = root().append(shift(leftPad))
		for (part in parts) line = line.append(part)
		return line.append(shift(rightPad))
	}

	private fun boardWidth(target: Int): Int = maxOf(
		width(TITLE_SPACES) + width("MCCI: HOLE IN THE WALL") + RIGHT_HALVES,
		width(LEFT_SPACES) + target + RIGHT_HALVES,
	)

	private fun personal(name: String, place: Int?, score: Int, rankGlyph: String, plusGlyph: String?, target: Int): Component {
		val scoreText = score.toString()
		val rank = place?.let { RoundEnd.ordinal(it) }
		val cluster = personalCluster(rank, scoreText)
		val badges = BADGE_HALVES * 2
		val gap = (target - badges - ICON_GAPS - vanillaWidth(name) - cluster).coerceAtLeast(0)
		var line = root()
			.append(vanilla(LEFT_SPACES, WHITE))
			.append(icon(rankGlyph))
			.append(shift(HALF_SPACE))
			.append(icon(CROWN_ICON))
			.append(shift(HALF_SPACE))
			.append(vanilla(name, WHITE))
		if (plusGlyph != null) {
			line = line.append(shift(HALF_SPACE)).append(icon(plusGlyph))
		}
		val dots = gap / VANILLA_DOT
		if (dots > 0) line = line.append(vanilla(".".repeat(dots), GRAY))
		val rem = gap % VANILLA_DOT
		if (rem > 0) line = line.append(shift(rem))
		if (rank != null) line = line.append(vanilla(rank, WHITE)).append(vanilla("..", GRAY))
		return line
			.append(vanilla(scoreText, SCORE_COLOR))
			.append(scorePoint())
			.append(shift(RIGHT_HALVES))
	}

	private fun personalMin(name: String, place: Int?, score: Int, hasPlus: Boolean): Int {
		val rank = place?.let { RoundEnd.ordinal(it) }
		val plus = if (hasPlus) HALF_SPACE + BADGE_HALVES else 0
		return BADGE_HALVES * 2 + ICON_GAPS + vanillaWidth(name) + plus + personalCluster(rank, score.toString())
	}

	private fun personalCluster(rank: String?, scoreText: String): Int =
		(rank?.let { vanillaWidth(it) + vanillaWidth("..") } ?: 0) + vanillaWidth(scoreText) + ICON_HALVES

	private fun sharedWidth(snap: SidebarState, now: String): Int = maxOf(
		width("MCCI: HOLE IN THE WALL"),
		width("MAP: ${snap.mapId}"),
		width("PLAYERS REMAINING: ${snap.alive}/${snap.cap}"),
		width("TRAP FREQUENCY: ${snap.trapSeconds}s"),
		width("WALL DIFFICULTY: ${snap.difficulty}"),
		width("WALL SPEED: ${snap.speed}"),
		width("PERSONAL SCORE:"),
		width("PLAY.MCCISLAND.NET"),
		width(now),
	)

	/** Pinch size 7, in half-pixels. Space in `mcc:hud` is the 4px override. */
	private fun width(text: String): Int = text.sumOf { ch ->
		when (ch) {
			' ' -> 8
			'i', 'j', 'l', ':', '.' -> 4
			'c', 'e', 'f', 'r', 's', 't', '1' -> 8
			'E', 'F', 'K', 'L',
			'a', 'b', 'd', 'g', 'h', 'k', 'n', 'o', 'p', 'q', 'u', 'x', 'y', 'z',
			'0', '2', '3', '4', '5', '6', '7', '8', '9', '_', '-' -> 10
			else -> 12
		}
	}

	private fun textHalves(part: Component): Int {
		val plain = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(part)
		return width(plain)
	}

	private fun hud(text: String, color: TextColor): Component =
		Component.text(text).font(HUD).color(color).decoration(TextDecoration.ITALIC, false)

	private fun vanilla(text: String, color: TextColor): Component =
		Component.text(text).font(VANILLA).color(color).decoration(TextDecoration.ITALIC, false)

	/** Vanilla `minecraft:default` ascii.png at height 8, in half-pixels. Space is the 4px override. */
	private fun vanillaWidth(text: String): Int = text.sumOf { ch ->
		when (ch) {
			' ' -> VANILLA_SPACE
			'.', '!', ',', ':', ';', 'i', '|' -> VANILLA_DOT
			'`', 'l' -> 6
			'"', '(', ')', '*', 'I', '[', ']', 't', '{', '}' -> 8
			'<', '>', 'f', 'k' -> 10
			'@', '~' -> 14
			else -> 12
		}
	}

	private fun scorePoint(): Component = icon(SCORE_POINT)

	private fun icon(glyph: String): Component =
		Component.text(glyph).font(ICON).color(WHITE).decoration(TextDecoration.ITALIC, false)

	private fun root(): Component =
		Component.empty().font(HUD).decoration(TextDecoration.ITALIC, false)

	private fun shift(halves: Int): Component {
		if (halves <= 0) return Component.empty()
		var left = halves
		val out = StringBuilder()
		for (i in STEPS.indices) {
			while (left >= STEPS[i]) {
				out.append(POSITIVE[i])
				left -= STEPS[i]
			}
		}
		return Component.text(out.toString()).font(PADDING).decoration(TextDecoration.ITALIC, false)
	}

	private class Board(
		val objective: Objective,
		val rows: Array<Score>,
	)

	private companion object {
		const val ROWS = 11
		const val VANILLA_SPACE = 8
		const val VANILLA_DOT = 4
		/** 2px, half of a 4px space. Sits between the rank icon, the crown, and the name. */
		const val HALF_SPACE = VANILLA_SPACE / 2
		const val ICON_GAPS = HALF_SPACE * 2
		/** Gray dots after the player name, added on top of the run that fills the row. */
		const val EXTRA_NAME_DOTS = 10
		/** `mcc:icon` U+E300 `score_point.png`: (14 occupied columns + 1) × 0.5 = 7.5px. */
		const val ICON_HALVES = 15
		const val SCORE_POINT = "\uE300"
		/** Privilege badge and `crown/8.png` (U+E089): 16×16 at height 8, advance 8.5px. */
		const val BADGE_HALVES = 17
		const val CROWN_ICON = "\uE089"

		val HUD: Key = Key.key("mcc", "hud")
		val VANILLA: Key = Key.key("minecraft", "default")
		val ICON: Key = Key.key("mcc", "icon")
		val PADDING: Key = Key.key("minecraft", "padding")
		val SHANGHAI: ZoneId = ZoneId.of("Asia/Shanghai")

		val OLIVE: TextColor = TextColor.color(0xFFE600)
		/** Two spaces. In `mcc:hud` and vanilla ascii that is 8px, so the columns line up. */
		const val LEFT_SPACES = "  "
		/** Title only: two extra spaces in front of MCCI. */
		const val TITLE_SPACES = "    "
		/** 8px right inset via `minecraft:padding`. U+2003 is missing in Pinch and draws a white box. */
		const val RIGHT_HALVES = 16
		val AQUA: TextColor = TextColor.color(0x55FFFF)
		val LIME: TextColor = TextColor.color(0x55FF55)
		val TRAP: TextColor = TextColor.color(0xDC9A1A)
		val WALL: TextColor = TextColor.color(0xC5999C)
		val SCORE_COLOR: TextColor = TextColor.color(0xFFF579)
		val GRAY: TextColor = TextColor.color(0xAAAAAA)
		val WHITE: TextColor = TextColor.color(0xFFFFFF)

		val STEPS = intArrayOf(
			1000, 800, 600, 400, 200, 180, 160, 140, 120, 100,
			80, 60, 40, 20, 18, 16, 14, 12, 10, 8, 6, 4, 2, 1
		)
		val POSITIVE = charArrayOf(
			'\uE017', '\uE016', '\uE015', '\uE014', '\uE013', '\uE012', '\uE011', '\uE010', '\uE00F', '\uE00E',
			'\uE00D', '\uE00C', '\uE00B', '\uE00A', '\uE009', '\uE008', '\uE007', '\uE006', '\uE005', '\uE004',
			'\uE003', '\uE002', '\uE001', '\uE000'
		)
	}
}

internal data class SidebarState(
	val mapId: String,
	val alive: Int,
	val cap: Int,
	val trapSeconds: Int,
	val difficulty: String,
	val speed: String,
	val places: Map<UUID, Int>,
	val scores: Map<UUID, Int>,
) {
	companion object {
		val clock: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm dd.MM.yy")
	}
}

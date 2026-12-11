package kcl.hitw.game

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.title.Title
import org.bukkit.Bukkit
import org.bukkit.SoundCategory
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.scheduler.BukkitTask
import java.time.Duration

/**
 * MCC Island-style intro. Times match soundlog relative to gameentry:
 * 0.000 entry, 7.133 first tick+intro, 1s ticks 10→1, GO at 17.203.
 */
class Opening(
	private val plugin: JavaPlugin,
	private val onGo: () -> Unit,
	private val onTitle: () -> Unit = {}
) {
	private val tasks = ArrayList<BukkitTask>()

	fun start() {
		cancel()
		at(0) {
			play("mcc:games.global.gameentry", SoundCategory.PLAYERS, 0.8f)
			showNameTitle()
			onTitle()
			Bukkit.getOnlinePlayers().forEach { it.sendMessage(RoundEnd.standByLine()) }
		}
		at(100) { clearTitles() }
		// Soundlog vs gameentry: 10 at 7.133s, then ~1.000s each, GO at 17.203s.
		COUNTDOWN.forEach { (ticks, n) ->
			at(ticks) {
				if (n == 10) playIntro()
				showCountdown(n)
				playTick(normal = true)
				if (n in 1..3) {
					play("mcc:games.global.countdown.123", SoundCategory.PLAYERS, 1.0f)
				}
			}
		}
		at(GO_TICK) {
			clearTitles()
			play("mcc:games.global.timer.tick.high", SoundCategory.PLAYERS, 1.0f)
			play("mcc:games.global.countdown.go", SoundCategory.PLAYERS, 1.0f)
			onGo()
		}
	}

	fun cancel() {
		tasks.forEach { it.cancel() }
		tasks.clear()
		clearTitles()
		Bukkit.getOnlinePlayers().forEach { it.stopSound(INTRO, SoundCategory.UI) }
	}

	private fun at(ticks: Long, action: () -> Unit) {
		tasks += plugin.server.scheduler.runTaskLater(plugin, Runnable(action), ticks)
	}

	private fun play(id: String, category: SoundCategory, volume: Float) {
		Bukkit.getOnlinePlayers().forEach { player ->
			player.playSound(player.location, id, category, volume, 1.0f)
		}
	}

	/** Stereo intro bed. UI at the eyes, same reason as the win sting. */
	private fun playIntro() {
		Bukkit.getOnlinePlayers().forEach { player ->
			player.playSound(player.eyeLocation, INTRO, SoundCategory.UI, 1.0f, 1.0f)
		}
	}

	private fun playTick(normal: Boolean) {
		val id = if (normal) "mcc:games.global.timer.tick.normal" else "mcc:games.global.timer.tick.high"
		play(id, SoundCategory.PLAYERS, 1.0f)
	}

	private fun showNameTitle() {
		val title = Component.text("Hole in the Wall")
			.color(NamedTextColor.YELLOW)
			.decoration(TextDecoration.BOLD, false)
		val times = Title.Times.times(Duration.ZERO, Duration.ofSeconds(5), Duration.ZERO)
		show(title, Component.empty(), times)
	}

	private fun showCountdown(n: Int) {
		val color = when (n) {
			3 -> NamedTextColor.RED
			2 -> NamedTextColor.YELLOW
			1 -> NamedTextColor.GREEN
			else -> NamedTextColor.WHITE
		}
		val bold = n in 1..10
		val heading = Component.text("Starting in")
			.color(NamedTextColor.AQUA)
			.decoration(TextDecoration.BOLD, false)
		val number = Component.text("▸$n◂")
			.color(color)
			.decoration(TextDecoration.BOLD, bold)
		val times = Title.Times.times(Duration.ZERO, Duration.ofMillis(1200), Duration.ZERO)
		show(heading, number, times)
	}

	private fun show(title: Component, subtitle: Component, times: Title.Times) {
		val packet = Title.title(title, subtitle, times)
		Bukkit.getOnlinePlayers().forEach { it.showTitle(packet) }
	}

	private fun clearTitles() {
		Bukkit.getOnlinePlayers().forEach { it.clearTitle() }
	}

	companion object {
		/** Ticks from gameentry. 10→1 are 1.000s apart; GO is 1.074s after 1. */
		private val COUNTDOWN = listOf(
			143L to 10,
			163L to 9,
			183L to 8,
			203L to 7,
			223L to 6,
			243L to 5,
			263L to 4,
			283L to 3,
			303L to 2,
			323L to 1,
		)
		private const val GO_TICK = 344L
		private const val INTRO = "mcc:music.global.gameintro"
	}
}

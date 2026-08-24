package kcl.hitw.game

import net.kyori.adventure.key.Key
import net.kyori.adventure.sound.Sound
import net.kyori.adventure.sound.SoundStop
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.scheduler.BukkitTask

/**
 * MCC Island HITW cues. Event IDs match `mcc/sounds.json`.
 * Overtime intro is 3.000s then the 24.000s loop until the match ends.
 *
 * Win sting and game-end bed are different [Sound.Source]s so they mix
 * instead of replacing each other (never use MUSIC; that slot is exclusive).
 */
class MatchSounds(private val plugin: JavaPlugin) {
	private var overtimeTask: BukkitTask? = null
	private var overtimeStarted: Boolean = false
	private var looping: Boolean = false

	fun shrinkWarn() = play(SHRINK_WARN, Sound.Source.PLAYER)

	fun speedIncrease() = play(SPEED, Sound.Source.PLAYER)

	fun difficultyIncrease() = play(DIFFICULTY, Sound.Source.PLAYER)

	fun tick() = play(TICK, Sound.Source.PLAYER)

	fun roundEnd() = play(ROUND_END, Sound.Source.PLAYER)

	fun objectiveEliminated(player: Player) {
		player.playSound(Sound.sound(Key.key(OBJECTIVE_ELIM), Sound.Source.PLAYER, 1.0f, 1.0f))
		player.playSound(Sound.sound(Key.key(TEAM_ELIM), Sound.Source.PLAYER, 1.0f, 1.0f))
	}

	fun earlyElimination(player: Player) {
		player.playSound(Sound.sound(Key.key(EARLY_ELIM), Sound.Source.PLAYER, 1.0f, 1.0f))
	}

	/** Always the end bed; win sting stacks on top for a timed survive/tie. */
	fun gameEnded(playWin: Boolean) {
		stopOvertime()
		play(END, Sound.Source.RECORD)
		if (playWin) {
			play(WIN, Sound.Source.VOICE)
		}
	}

	/** Call each play-second with time already incremented. Timed mode only. */
	fun onTimedSecond(elapsed: Int, timedSeconds: Int) {
		val remaining = timedSeconds - elapsed
		if (remaining == 30) {
			startOvertime()
		}
		if (remaining in 1..10) {
			tick()
		}
	}

	fun startOvertime() {
		if (overtimeStarted) return
		overtimeStarted = true
		looping = false
		overtimeTask?.cancel()
		play(OVERTIME_INTRO, Sound.Source.VOICE)
		overtimeTask = plugin.server.scheduler.runTaskLater(plugin, Runnable {
			if (!overtimeStarted) return@Runnable
			beginLoop()
		}, INTRO_TICKS)
	}

	fun stopOvertime() {
		overtimeStarted = false
		looping = false
		overtimeTask?.cancel()
		overtimeTask = null
		stop(OVERTIME_INTRO)
		stop(OVERTIME_LOOP)
	}

	fun cancel() {
		stopOvertime()
		stop(WIN)
		stop(END)
	}

	private fun beginLoop() {
		looping = true
		playLoop()
	}

	private fun playLoop() {
		if (!looping) return
		stop(OVERTIME_INTRO)
		play(OVERTIME_LOOP, Sound.Source.VOICE)
		overtimeTask = plugin.server.scheduler.runTaskLater(plugin, Runnable {
			playLoop()
		}, LOOP_TICKS)
	}

	private fun play(id: String, source: Sound.Source) {
		val sound = Sound.sound(Key.key(id), source, 1.0f, 1.0f)
		Bukkit.getOnlinePlayers().forEach { player ->
			player.playSound(sound)
		}
	}

	private fun stop(id: String) {
		val halt = SoundStop.named(Key.key(id))
		Bukkit.getOnlinePlayers().forEach { player ->
			player.stopSound(halt)
		}
	}

	companion object {
		const val SHRINK_WARN = "mcc:games.global.timer.warn"
		const val SPEED = "mcc:games.global.speed_increase"
		const val DIFFICULTY = "mcc:games.global.difficulty_increase"
		const val TICK = "mcc:games.global.timer.tick.normal"
		const val ROUND_END = "mcc:games.global.timer.round_end"
		const val EARLY_ELIM = "mcc:games.global.early_elimination"
		const val OBJECTIVE_ELIM = "mcc:games.global.objective.eliminated"
		const val TEAM_ELIM = "mcc:games.global.objective.team_eliminated"
		const val WIN = "mcc:music.global.game_win"
		const val END = "mcc:music.global.gameendmusic"
		const val OVERTIME_INTRO = "mcc:music.global.overtime_intro_music"
		const val OVERTIME_LOOP = "mcc:music.global.overtime_loop_music"
		private const val INTRO_TICKS = 60L
		private const val LOOP_TICKS = 480L
	}
}

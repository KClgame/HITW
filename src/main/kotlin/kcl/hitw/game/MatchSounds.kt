package kcl.hitw.game

import net.kyori.adventure.key.Key
import net.kyori.adventure.sound.Sound
import net.kyori.adventure.sound.SoundStop
import org.bukkit.Bukkit
import org.bukkit.SoundCategory
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.scheduler.BukkitTask

/**
 * MCC Island HITW cues. Event IDs match `mcc/sounds.json` in MCCI261211.
 * Overtime intro is 3.000s then the 24.000s loop until the match ends.
 *
 * [WIN] is the stereo file `music.global.game_win.ogg`. The server sound
 * packet is always positional, so the sting is played at each winner's eyes
 * on [SoundCategory.UI] (that slider stays up; VOICE is often muted, and
 * MUSIC replaces whatever is already in the music slot). It starts one tick
 * after the overtime loop is stopped. The end bed stays on RECORDS for everyone.
 */
class MatchSounds(private val plugin: JavaPlugin) {
	private var overtimeTask: BukkitTask? = null
	private var winTask: BukkitTask? = null
	private var overtimeStarted: Boolean = false
	private var looping: Boolean = false

	fun shrinkWarn() = play(SHRINK_WARN, Sound.Source.PLAYER)

	fun speedIncrease() = play(SPEED, Sound.Source.PLAYER)

	fun difficultyIncrease() = play(DIFFICULTY, Sound.Source.PLAYER)

	fun tick() = play(TICK, Sound.Source.PLAYER)

	fun roundEnd() = play(ROUND_END, Sound.Source.PLAYER)

	fun objectiveEliminated(player: Player) {
		player.playSound(Sound.sound(Key.key(OBJECTIVE_ELIM), Sound.Source.PLAYER, 1.0f, 1.0f))
	}

	/** Plays with the post-respawn Eliminated / Game over title. */
	fun smallSuccess(player: Player) {
		player.playSound(Sound.sound(Key.key(SMALL_SUCCESS), Sound.Source.PLAYER, 1.0f, 1.0f))
	}

	/** End bed for everyone. [winners] hear [WIN] one tick later. */
	fun gameEnded(winners: Collection<Player> = emptyList()) {
		stopOvertime()
		play(END, Sound.Source.RECORD)
		playWin(winners)
	}

	/** Victory sting only. Does not stop overtime or start the end bed. */
	fun playWin(winners: Collection<Player>) {
		winTask?.cancel()
		val ids = winners.map { it.uniqueId }
		if (ids.isEmpty()) {
			winTask = null
			return
		}
		winTask = plugin.server.scheduler.runTaskLater(plugin, Runnable {
			winTask = null
			for (id in ids) {
				val player = Bukkit.getPlayer(id) ?: continue
				if (!player.isOnline) continue
				player.playSound(player.eyeLocation, WIN, SoundCategory.UI, 1.0f, 1.0f)
			}
		}, 1L)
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
		winTask?.cancel()
		winTask = null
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
		const val OBJECTIVE_ELIM = "mcc:games.global.objective.eliminated"
		const val SMALL_SUCCESS = "mcc:music.global.game_small_success"
		const val WIN = "mcc:music.global.game_win"
		const val END = "mcc:music.global.gameendmusic"
		const val OVERTIME_INTRO = "mcc:music.global.overtime_intro_music"
		const val OVERTIME_LOOP = "mcc:music.global.overtime_loop_music"
		private const val INTRO_TICKS = 60L
		private const val LOOP_TICKS = 480L
	}
}

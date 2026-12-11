package kcl.hitw.trap

import kcl.hitw.game.HitwIcons
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.ShadowColor
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.title.Title
import net.kyori.adventure.title.TitlePart
import org.bukkit.Bukkit
import org.bukkit.SoundCategory
import java.time.Duration

object TrapMessages {
	private val NAME = TextColor.color(0xFCA600)
	private val LABEL = TextColor.color(0xF27500)
	private val SCRAMBLE_COLOR = TextColor.color(0xAAAAAA)
	private val NAME_SHADOW = shadowOf(NAME)
	private val SCRAMBLE_SHADOW = shadowOf(SCRAMBLE_COLOR)

	const val SCRABBLE: String = "mcc:games.global.scrabble"
	const val REVEAL: String = "mcc:games.global.difficulty_increase"

	/** Six characters. The client draws these with the vanilla obfuscated style. */
	const val SCRAMBLE: String = "XXXXXX"

	/**
	 * One subtitle for the whole reveal: fade in 1s, stay through the name, fade out 0.5s.
	 * The name is swapped in later with [replaceReveal], so the line never clears in between.
	 */
	fun startReveal() {
		showSubtitle(SCRAMBLE, 1000, 1500, 500, obfuscated = true)
	}

	/** Swap the subtitle text only. A second title packet lets the scramble expire first. */
	fun replaceReveal(text: String, obfuscated: Boolean) {
		val line = line(text, obfuscated)
		Bukkit.getOnlinePlayers().forEach { it.sendTitlePart(TitlePart.SUBTITLE, line) }
	}

	private fun showSubtitle(
		text: String,
		fadeInMs: Long,
		stayMs: Long,
		fadeOutMs: Long,
		obfuscated: Boolean,
	) {
		val times = Title.Times.times(
			Duration.ofMillis(fadeInMs),
			Duration.ofMillis(stayMs),
			Duration.ofMillis(fadeOutMs),
		)
		val title = Title.title(Component.empty(), line(text, obfuscated), times)
		Bukkit.getOnlinePlayers().forEach { it.showTitle(title) }
	}

	private fun line(text: String, obfuscated: Boolean): Component {
		val color = if (obfuscated) SCRAMBLE_COLOR else NAME
		val shadow = if (obfuscated) SCRAMBLE_SHADOW else NAME_SHADOW
		val line = Component.text(text).color(color).shadowColor(shadow)
		return if (obfuscated) line.decorate(TextDecoration.OBFUSCATED) else line
	}

	fun play(sound: String) {
		Bukkit.getOnlinePlayers().forEach { player ->
			player.playSound(player.location, sound, SoundCategory.MASTER, 1.0f, 1.0f)
		}
	}

	private fun shadowOf(color: TextColor): ShadowColor = ShadowColor.shadowColor(
		(color.red() * 0.25).toInt(),
		(color.green() * 0.25).toInt(),
		(color.blue() * 0.25).toInt(),
		255,
	)

	fun activated(id: TrapId): Component {
		val icon = Component.text(HitwIcons.WARNING_ORANGE).font(HitwIcons.FONT).color(LABEL)
		return Component.text("[", LABEL)
			.append(icon)
			.append(Component.text("] Trap activated: ", LABEL))
			.append(Component.text("(${id.title})", NAME))
	}
}

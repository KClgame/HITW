package kcl.hitw.game

import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor

object Warnings {
	private val MCC_ICON = Key.key("mcc", "icon")
	private val VANILLA = Key.key("minecraft", "default")
	private val RED = TextColor.color(0xFF5555)

	/** MCCI `mcc:icon` warning_red.png */
	private const val WARNING = "\uE400"

	fun speedIncreased(): Component = line("Wall speed increased!")

	fun difficultyIncreased(): Component = line("Wall difficulty increased!")

	fun platformShrinking(): Component = line("Platform shrinking!")

	private fun line(message: String): Component =
		text("[", RED)
			.append(Component.text(WARNING).font(MCC_ICON).color(NamedTextColor.WHITE))
			.append(text("]", RED))
			.append(Component.space().font(VANILLA))
			.append(text(message, RED))

	private fun text(value: String, color: TextColor): Component =
		Component.text(value).font(VANILLA).color(color)
}

package kcl.hitw.game

import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextColor

object Warnings {
	private val VANILLA = Key.key("minecraft", "default")
	private val RED = TextColor.color(0xFF5555)

	fun speedIncreased(): Component = line("Wall speed increased!")

	fun difficultyIncreased(): Component = line("Wall difficulty increased!")

	fun platformShrinking(): Component = line("Platform shrinking!")

	private fun line(message: String): Component =
		text("[", RED)
			.append(HitwIcons.glyph(HitwIcons.WARNING))
			.append(text("]", RED))
			.append(Component.space().font(VANILLA))
			.append(text(message, RED))

	private fun text(value: String, color: TextColor): Component =
		Component.text(value).font(VANILLA).color(color)
}

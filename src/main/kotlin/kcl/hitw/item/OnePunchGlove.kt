package kcl.hitw.item

import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.DyedItemColor
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Color
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin

/** Special item that allows a player to punch other players during a match. */
object OnePunchGlove {
	private const val MARK: Byte = 1
	private val MODEL: NamespacedKey = NamespacedKey.fromString(
		"mcc:island_cosmetics/accessory_special/hitw_sumo_boxing_glove"
	)!!

	fun create(plugin: Plugin): ItemStack {
		val item = ItemStack(Material.LEATHER)
		val meta = item.itemMeta
		meta.displayName(
			Component.text("One-Punch Glove", NamedTextColor.GOLD)
				.decoration(TextDecoration.ITALIC, false)
		)
		meta.lore(
			listOf(
				Component.text("Lets you punch other players.", NamedTextColor.GRAY)
					.decoration(TextDecoration.ITALIC, false)
			)
		)
		meta.setItemModel(MODEL)
		meta.setEnchantmentGlintOverride(false)
		meta.setMaxStackSize(1)
		meta.persistentDataContainer.set(key(plugin), PersistentDataType.BYTE, MARK)
		item.itemMeta = meta
		tint(item)
		return item
	}

	/** The item model tints from the dyed-color component. Call this after the last itemMeta write. */
	fun tint(item: ItemStack) {
		item.setData(DataComponentTypes.DYED_COLOR, DyedItemColor.dyedItemColor(Color.fromRGB(0xFF0000)))
	}

	fun owns(plugin: Plugin, player: Player): Boolean {
		if (isGlove(plugin, player.inventory.itemInOffHand)) return true
		return player.inventory.contents.any { isGlove(plugin, it) }
	}

	private fun isGlove(plugin: Plugin, stack: ItemStack?): Boolean {
		if (stack == null || stack.type.isAir) return false
		val mark = stack.itemMeta.persistentDataContainer.get(key(plugin), PersistentDataType.BYTE)
		return mark == MARK
	}

	private fun key(plugin: Plugin) = NamespacedKey(plugin, "one_punch_glove")
}

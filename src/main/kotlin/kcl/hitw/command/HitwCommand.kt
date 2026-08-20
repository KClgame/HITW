package kcl.hitw.command

import kcl.hitw.HITWplugin
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.command.TabCompleter
import org.bukkit.entity.Player

class HitwCommand(private val plugin: HITWplugin) : CommandExecutor, TabCompleter {
	override fun onCommand(sender: CommandSender, command: Command, label: String, args: Array<out String>): Boolean {
		if (!sender.hasPermission("hitw.admin")) {
			sender.sendMessage("No permission.")
			return true
		}
		when (args.firstOrNull()?.lowercase()) {
			null, "help" -> sender.sendMessage("/hitw setorigin [x y z] | start [infinite|timed] | stop | pause | resume | reload | status | clear")
			"setorigin" -> setOrigin(sender, args)
			"clear" -> {
				plugin.session.clearField()
				sender.sendMessage("Cleared HITW blocks around the arena.")
			}
			"start" -> {
				val timed = args.getOrNull(1)?.equals("timed", true) == true || plugin.hitwConfig.timedMode
				plugin.session.start(timed)
				sender.sendMessage(plugin.session.statusLine())
			}
			"stop" -> plugin.session.stop()
			"pause" -> plugin.session.pause()
			"resume" -> plugin.session.resume()
			"reload" -> {
				plugin.reloadHitw()
				sender.sendMessage("Config and structures reloaded. Walls: ${plugin.structures.wallIds()}")
			}
			"status" -> sender.sendMessage(plugin.session.statusLine())
			else -> sender.sendMessage("Unknown subcommand.")
		}
		return true
	}

	private fun setOrigin(sender: CommandSender, args: Array<out String>) {
		val x: Int
		val y: Int
		val z: Int
		if (args.size >= 4) {
			x = args[1].toIntOrNull() ?: run {
				sender.sendMessage("Invalid x.")
				return
			}
			y = args[2].toIntOrNull() ?: run {
				sender.sendMessage("Invalid y.")
				return
			}
			z = args[3].toIntOrNull() ?: run {
				sender.sendMessage("Invalid z.")
				return
			}
			val world = if (sender is Player) sender.world else plugin.hitwConfig.world()
			if (world == null) {
				sender.sendMessage("No world. Join the server or set arena.world in config.")
				return
			}
			plugin.hitwConfig.saveOrigin(world, x, y, z)
			sender.sendMessage("Arena origin set to ${world.name} $x $y $z")
			return
		}
		if (sender !is Player) {
			sender.sendMessage("Console must use /hitw setorigin <x> <y> <z>")
			return
		}
		val loc = sender.location
		val ox = loc.blockX
		val oy = loc.blockY - 1
		val oz = loc.blockZ
		plugin.hitwConfig.saveOrigin(sender.world, ox, oy, oz)
		sender.sendMessage("Arena origin set to ${sender.world.name} $ox $oy $oz (player x/z, y-1).")
	}

	override fun onTabComplete(sender: CommandSender, command: Command, alias: String, args: Array<out String>): List<String> {
		if (args.size == 1) {
			return listOf("setorigin", "start", "stop", "pause", "resume", "reload", "status", "clear", "help")
				.filter { it.startsWith(args[0].lowercase()) }
		}
		if (args.size == 2 && args[0].equals("start", true)) {
			return listOf("infinite", "timed").filter { it.startsWith(args[1].lowercase()) }
		}
		return emptyList()
	}
}

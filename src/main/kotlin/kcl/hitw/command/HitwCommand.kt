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
			null, "help" -> sender.sendMessage("/hitw setorigin | start [infinite|timed] | stop | pause | resume | reload | status")
			"setorigin" -> {
				if (sender !is Player) {
					sender.sendMessage("Players only.")
					return true
				}
				val block = sender.location.block
				plugin.hitwConfig.saveOrigin(sender.world, block.x, block.y, block.z)
				sender.sendMessage("Arena origin set to ${sender.world.name} ${block.x} ${block.y} ${block.z} (min corner of 12x12).")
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

	override fun onTabComplete(sender: CommandSender, command: Command, alias: String, args: Array<out String>): List<String> {
		if (args.size == 1) {
			return listOf("setorigin", "start", "stop", "pause", "resume", "reload", "status", "help")
				.filter { it.startsWith(args[0].lowercase()) }
		}
		if (args.size == 2 && args[0].equals("start", true)) {
			return listOf("infinite", "timed").filter { it.startsWith(args[1].lowercase()) }
		}
		return emptyList()
	}
}

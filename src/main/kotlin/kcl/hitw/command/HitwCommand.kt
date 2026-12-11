package kcl.hitw.command

import kcl.hitw.HITWplugin
import kcl.hitw.game.PlayerPlus
import kcl.hitw.game.PlayerRank
import kcl.hitw.item.OnePunchGlove
import kcl.hitw.trap.TrapId
import kcl.hitw.trap.giveKitBow
import kcl.hitw.trap.giveKitPotato
import kcl.hitw.trap.spawnEntryShot
import kcl.hitw.trap.spawnKitFireball
import kcl.hitw.trap.TrapItems
import kcl.hitw.trap.spawnMatrixShot
import org.bukkit.Bukkit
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
			null, "help" -> sender.sendMessage(
				"/hitw map <name> | maps | profile [name] | setorigin [x y z] | death [add|list|remove|clear] | fall [blocks] | glove [player] | rank <player> <privilege> | plus <player> <plus_1|plus_2|plus_3|clear> | start [infinite|timed] | stop | pause | resume | reload | status | clear | trap | kit | matrix | blast | tune [key] [value] | test [id]"
			)
			"setorigin" -> setOrigin(sender, args)
			"maps" -> listMaps(sender)
			"map" -> selectMap(sender, args.getOrNull(1))
			"profile" -> selectProfile(sender, args.getOrNull(1))
			"clear" -> {
				plugin.session.clearField()
				sender.sendMessage("Cleared HITW blocks around the arena.")
			}
			"start" -> {
				val timed = when {
					args.getOrNull(1)?.equals("infinite", true) == true -> false
					args.getOrNull(1)?.equals("timed", true) == true -> true
					else -> plugin.hitwConfig.timedMode
				}
				if (!plugin.session.start(timed)) {
					sender.sendMessage("HITW failed to start. Check the server log.")
					return true
				}
			}
			"stop" -> plugin.session.stop()
			"pause" -> plugin.session.pause()
			"resume" -> plugin.session.resume()
			"reload" -> {
				plugin.reloadHitw()
				sender.sendMessage("Config and structures reloaded. Map: ${plugin.hitwConfig.mapId} profile: ${plugin.hitwConfig.profileId}")
				listMaps(sender)
			}
			"status" -> sender.sendMessage(plugin.session.statusLine())
			"fall" -> setFall(sender, args.getOrNull(1))
			"glove" -> giveGlove(sender, args.getOrNull(1))
			"rank" -> setRank(sender, args)
			"plus" -> setPlus(sender, args)
			"death" -> handleDeath(sender, args)
			"trap" -> handleTrap(sender, args)
			"kit" -> giveKit(sender, args.getOrNull(1))
			"matrix" -> shootMatrix(sender)
			"blast" -> giveBlast(sender)
			"tune" -> tune(sender, args.getOrNull(1), args.getOrNull(2))
			"test" -> runTest(sender, args.getOrNull(1))
			else -> sender.sendMessage("Unknown subcommand.")
		}
		return true
	}

	private fun setRank(sender: CommandSender, args: Array<out String>) {
		val name = args.getOrNull(1)
		if (name.isNullOrBlank()) {
			sender.sendMessage("Usage: /hitw rank <player> <${PlayerRank.entries.joinToString("|") { it.id }}>")
			return
		}
		val online = Bukkit.getPlayerExact(name)
		val id = online?.uniqueId ?: Bukkit.getOfflinePlayer(name).uniqueId
		val raw = args.getOrNull(2)
		if (raw.isNullOrBlank()) {
			sender.sendMessage("$name privilege: ${plugin.hitwConfig.playerRank(id).id}")
			return
		}
		val rank = PlayerRank.parse(raw)
		if (rank == null) {
			if (PlayerPlus.parse(raw) != null) {
				sender.sendMessage("Plus badges use /hitw plus <player> <plus_1|plus_2|plus_3>.")
			} else {
				sender.sendMessage("Unknown privilege '$raw'.")
			}
			return
		}
		plugin.hitwConfig.savePlayerRank(id, rank)
		sender.sendMessage("$name privilege set to ${rank.id}.")
	}

	private fun setPlus(sender: CommandSender, args: Array<out String>) {
		val name = args.getOrNull(1)
		if (name.isNullOrBlank()) {
			sender.sendMessage("Usage: /hitw plus <player> <plus_1|plus_2|plus_3|clear>")
			return
		}
		val online = Bukkit.getPlayerExact(name)
		val id = online?.uniqueId ?: Bukkit.getOfflinePlayer(name).uniqueId
		val raw = args.getOrNull(2)
		if (raw.isNullOrBlank()) {
			val current = plugin.hitwConfig.playerPlus(id)?.id ?: "none"
			sender.sendMessage("$name plus: $current")
			return
		}
		if (raw.equals("clear", true) || raw.equals("none", true)) {
			plugin.hitwConfig.savePlayerPlus(id, null)
			sender.sendMessage("$name plus cleared.")
			return
		}
		val plus = PlayerPlus.parse(raw)
		if (plus == null) {
			sender.sendMessage("Unknown plus '$raw'.")
			return
		}
		plugin.hitwConfig.savePlayerPlus(id, plus)
		sender.sendMessage("$name plus set to ${plus.id}.")
	}

	private fun giveGlove(sender: CommandSender, name: String?) {
		val target = when {
			name.isNullOrBlank() && sender is Player -> sender
			name.isNullOrBlank() -> {
				sender.sendMessage("Usage: /hitw glove <player>")
				return
			}
			else -> Bukkit.getPlayerExact(name)
		}
		if (target == null) {
			sender.sendMessage("Player not online.")
			return
		}
		val leftover = target.inventory.addItem(OnePunchGlove.create(plugin))
		if (leftover.isNotEmpty()) {
			sender.sendMessage("${target.name}'s inventory is full.")
			return
		}
		sender.sendMessage("Gave One-Punch Glove to ${target.name}.")
	}

	private fun handleDeath(sender: CommandSender, args: Array<out String>) {
		val cfg = plugin.hitwConfig
		when (args.getOrNull(1)?.lowercase()) {
			null, "list" -> {
				val points = cfg.deathSpawnsFor()
				sender.sendMessage("Map ${cfg.mapId} death teleports (relative to origin, used in order):")
				if (points.isEmpty()) {
					sender.sendMessage("  (none — stand at the spot and /hitw death add)")
					return
				}
				points.forEachIndexed { i, p ->
					sender.sendMessage("  [$i] ${p.x} ${p.y} ${p.z}  ->  ${cfg.originX + p.x + 0.5} ${cfg.originY + p.y} ${cfg.originZ + p.z + 0.5}")
				}
			}
			"add" -> {
				if (sender !is Player) {
					sender.sendMessage("Stand at the death teleport and /hitw death add")
					return
				}
				val x = sender.location.blockX - cfg.originX
				val y = sender.location.blockY - cfg.originY
				val z = sender.location.blockZ - cfg.originZ
				cfg.addDeathSpawn(x, y, z)
				val index = cfg.deathSpawnsFor().lastIndex
				sender.sendMessage("Added death teleport [$index] ($x, $y, $z). World: ${cfg.originX + x + 0.5} ${cfg.originY + y} ${cfg.originZ + z + 0.5}")
			}
			"remove" -> {
				val index = args.getOrNull(2)?.toIntOrNull()
				if (index == null) {
					sender.sendMessage("Usage: /hitw death remove <index>")
					return
				}
				if (cfg.removeDeathSpawn(index)) {
					sender.sendMessage("Removed death teleport [$index].")
				} else {
					sender.sendMessage("No death teleport at index $index.")
				}
			}
			"clear" -> {
				cfg.clearDeathSpawns()
				sender.sendMessage("Cleared all death teleports for ${cfg.mapId}.")
			}
			else -> sender.sendMessage("Usage: /hitw death <add|list|remove|clear>")
		}
	}

	private fun setFall(sender: CommandSender, raw: String?) {
		if (raw.isNullOrBlank()) {
			sender.sendMessage("Death fall: ${plugin.hitwConfig.deathFallBlocks} blocks below platform. /hitw fall <blocks>")
			return
		}
		val blocks = raw.toIntOrNull()
		if (blocks == null || blocks < 1) {
			sender.sendMessage("Need a number >= 1.")
			return
		}
		plugin.hitwConfig.saveDeathFallBlocks(blocks)
		sender.sendMessage("Death fall for ${plugin.hitwConfig.mapId}: $blocks blocks below the platform.")
	}

	private fun listMaps(sender: CommandSender) {
		val maps = plugin.structures.mapIds()
		if (maps.isEmpty()) {
			sender.sendMessage("No maps loaded. Put (map)_(difficulty)_(number).nbt in plugins/Hitw/walls/")
			return
		}
		sender.sendMessage("Current map: ${plugin.hitwConfig.mapId}")
		maps.forEach { id ->
			val mark = if (id == plugin.hitwConfig.mapId) "*" else " "
			sender.sendMessage("$mark ${plugin.structures.mapLine(id)}")
		}
	}

	private fun selectProfile(sender: CommandSender, name: String?) {
		val ids = plugin.hitwConfig.profileIds()
		if (name.isNullOrBlank()) {
			sender.sendMessage("Current profile: ${plugin.hitwConfig.profileId}")
			ids.forEach { id ->
				val mark = if (id == plugin.hitwConfig.profileId) "*" else " "
				sender.sendMessage("$mark $id")
			}
			return
		}
		if (plugin.session.inMatchRules()) {
			sender.sendMessage("Stop the match before changing profile.")
			return
		}
		val id = ids.find { it.equals(name, ignoreCase = true) }
		if (id == null) {
			sender.sendMessage("Unknown profile '$name'. /hitw profile")
			return
		}
		if (!plugin.hitwConfig.saveProfile(id)) {
			sender.sendMessage("Failed to set profile '$name'.")
			return
		}
		val cfg = plugin.hitwConfig
		sender.sendMessage("Profile set to $id (speed ${cfg.speedStart} timed ${cfg.timedSeconds}s)")
	}

	private fun selectMap(sender: CommandSender, name: String?) {
		if (name.isNullOrBlank()) {
			sender.sendMessage("Current map: ${plugin.hitwConfig.mapId}")
			return
		}
		if (plugin.session.inMatchRules()) {
			sender.sendMessage("Stop the match before changing maps.")
			return
		}
		val id = plugin.structures.mapIds().find { it.equals(name, ignoreCase = true) }
		if (id == null) {
			sender.sendMessage("Unknown map '$name'. /hitw maps")
			return
		}
		plugin.hitwConfig.saveMap(id)
		sender.sendMessage("Map set to $id")
		if (plugin.session.placePreviewPlatform()) {
			sender.sendMessage("Placed ${id}_0 at arena origin.")
		} else {
			sender.sendMessage("No platform ${id}_0.nbt (setorigin still saved).")
		}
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
			placeInitialPlatform(sender)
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
		placeInitialPlatform(sender)
	}

	private val tests: LinkedHashMap<String, TestItem> = linkedMapOf(
		"end_tied" to TestItem("Scoring + game-over: survived the round / Winner(s) / Game Over") { sender ->
			val winners = plugin.server.onlinePlayers.toList().ifEmpty {
				sender.sendMessage("No online players to use as winners.")
				return@TestItem
			}
			plugin.session.broadcastScoring(winners)
			plugin.session.broadcastGameOver(winners)
			sender.sendMessage("Played scoring + game-over (${winners.size} winner(s)). Match was not stopped.")
		},
		"tied" to TestItem("Victory title + recap: tick + stats (5s after a real time-up)") { sender ->
			if (sender !is Player) {
				sender.sendMessage("Run /hitw test tied in-game.")
				return@TestItem
			}
			plugin.session.playTiedTest(sender)
			sender.sendMessage("Played tied recap. Match was not stopped.")
		},
		"elim" to TestItem("Eliminated title + death recap: skull + eliminated in 2nd / stats") { sender ->
			if (sender !is Player) {
				sender.sendMessage("Run /hitw test elim in-game.")
				return@TestItem
			}
			plugin.session.playEliminatedTest(sender)
			sender.sendMessage("Played elim recap (2nd). Match was not stopped.")
		},
		"endclear" to TestItem("Game-over chat and clear the arena") { sender ->
			val winners = plugin.server.onlinePlayers.toList()
			plugin.session.broadcastGameOver(winners)
			plugin.session.clearField()
			sender.sendMessage("Played game-over broadcast and cleared the arena.")
		},
		"shrink" to TestItem("Shrink flash 0 → 1 (needs classic_1_t.nbt)") { sender ->
			plugin.session.playShrinkFlash(1)
			sender.sendMessage("Playing shrink animation 0→1 (classic_1_t ↔ classic_0, then classic_1).")
		},
		"warn" to TestItem("Warning chat + SFX: speed / difficulty / shrinking") { sender ->
			plugin.session.playWarnTest()
			sender.sendMessage("Played warning broadcasts and sounds.")
		},
		"intro" to TestItem("MCC intro: title, countdown, sounds, 0_t barriers, Game Started") { sender ->
			plugin.session.playIntroTest()
			sender.sendMessage("Playing intro (~17s). Put classic_0_t.nbt in platforms for barriers.")
		},
	)

	private fun tune(sender: CommandSender, key: String?, value: String?) {
		plugin.session.traps.tune(key, value).lineSequence().forEach { sender.sendMessage(it) }
	}

	private fun giveBlast(sender: CommandSender) {
		if (sender !is Player) {
			sender.sendMessage("Run /hitw blast in-game.")
			return
		}
		TrapItems.give(sender, TrapItems.blastOff(plugin))
		sender.sendMessage("Blast-off crossbow. One shot, then it breaks. Recoil is blast.recoil, blast knockback is blast.knockback.")
	}

	private fun shootMatrix(sender: CommandSender) {
		if (sender !is Player) {
			sender.sendMessage("Run /hitw matrix in-game.")
			return
		}
		spawnMatrixShot(plugin, sender)
		sender.sendMessage("Ghast fireball from your eyes along your look, speed 0.2.")
	}

	private fun giveKit(sender: CommandSender, which: String?) {
		if (sender !is Player) {
			sender.sendMessage("Run /hitw kit in-game.")
			return
		}
		when (which?.lowercase()) {
			null, "help" -> sender.sendMessage("Usage: /hitw kit <potato|blast|levi|chicken|arrow|egg|fireball>")
			"potato", "hotpotato", "hot_potato" -> {
				giveKitPotato(plugin, sender)
				sender.sendMessage("Hot potato. Init sound each second, explosion at 15s for you only. Cannot be eaten.")
			}
			"blast", "blastoff", "blast-off" -> {
				giveKitBow(plugin, sender, blast = true)
				sender.sendMessage("Blast-off crossbow. One shot, then it breaks.")
			}
			"levi", "levidart", "levi-dart", "levi_dart" -> {
				giveKitBow(plugin, sender, blast = false)
				sender.sendMessage("Levi dart crossbow.")
			}
			"chicken" -> {
				spawnEntryShot(plugin, sender, TrapId.CHICKEN_TORNADO)
				sender.sendMessage("Chicken entry speed: perimeter.speed. It is not held after that.")
			}
			"arrow" -> {
				spawnEntryShot(plugin, sender, TrapId.ARROW_STORM)
				sender.sendMessage("Arrow entry speed: perimeter.speed. It is not held after that.")
			}
			"egg" -> {
				spawnEntryShot(plugin, sender, TrapId.EGGS)
				sender.sendMessage("Egg entry speed: perimeter.speed. It is not held after that.")
			}
			"fireball", "ghast" -> {
				spawnKitFireball(plugin, sender)
				sender.sendMessage("Ghast fireball keeps matrix.speed, does not break blocks, and deals 0.01 to players. A slap turns it without changing speed.")
			}
			else -> sender.sendMessage("Unknown kit '$which'. /hitw kit")
		}
	}

	private fun handleTrap(sender: CommandSender, args: Array<out String>) {
		when (args.getOrNull(1)?.lowercase()) {
			"standby" -> sender.sendMessage(plugin.session.enterStandby())
			"continue" -> sender.sendMessage(plugin.session.continueMatch())
			"pause" -> plugin.session.pause()
			"resume" -> plugin.session.resume()
			"fire" -> {
				val name = args.getOrNull(2)
				if (name.isNullOrBlank()) {
					sender.sendMessage("Usage: /hitw trap fire <id>")
					return
				}
				sender.sendMessage(plugin.session.traps.fire(name))
			}
			"roster" -> plugin.session.traps.rosterLines().forEach { sender.sendMessage(it) }
			"list" -> handleTrapList(sender, args)
			"tune" -> {
				val text = plugin.session.traps.tune(args.getOrNull(2), args.getOrNull(3))
				text.lineSequence().forEach { sender.sendMessage(it) }
			}
			else -> sender.sendMessage("Usage: /hitw trap <standby|continue|pause|resume|fire|roster|list|tune>")
		}
	}

	private fun handleTrapList(sender: CommandSender, args: Array<out String>) {
		val traps = plugin.session.traps
		when (args.getOrNull(2)?.lowercase()) {
			null -> traps.nextListLines().forEach { sender.sendMessage(it) }
			"clear" -> sender.sendMessage(traps.clearNextList())
			"add" -> sender.sendMessage(traps.setNextList(args.drop(3), append = true))
			else -> sender.sendMessage(traps.setNextList(args.drop(2), append = false))
		}
	}

	private fun runTest(sender: CommandSender, id: String?) {
		if (id.isNullOrBlank()) {
			sender.sendMessage("Usage: /hitw test <id>")
			tests.forEach { (key, item) ->
				sender.sendMessage("  $key — ${item.description}")
			}
			return
		}
		val item = tests.entries.find { it.key.equals(id, ignoreCase = true) }?.value
		if (item == null) {
			sender.sendMessage("Unknown test '$id'. /hitw test")
			return
		}
		item.run(sender)
	}

	private data class TestItem(val description: String, val run: (CommandSender) -> Unit)

	private fun placeInitialPlatform(sender: CommandSender) {
		if (plugin.session.placePreviewPlatform()) {
			sender.sendMessage("Placed ${plugin.hitwConfig.mapId}_0 at origin.")
		} else {
			sender.sendMessage("No platform ${plugin.hitwConfig.mapId}_0.nbt in plugins/Hitw/platforms/")
		}
	}

	override fun onTabComplete(sender: CommandSender, command: Command, alias: String, args: Array<out String>): List<String> {
		if (args.size == 1) {
			return listOf("setorigin", "map", "maps", "profile", "death", "fall", "glove", "rank", "plus", "start", "stop", "pause", "resume", "reload", "status", "clear", "trap", "kit", "matrix", "blast", "tune", "test", "help")
				.filter { it.startsWith(args[0].lowercase()) }
		}
		if (args.size == 3 && args[0].equals("plus", true)) {
			return (PlayerPlus.entries.map { it.id } + "clear").filter { it.startsWith(args[2].lowercase()) }
		}
		if (args.size == 3 && args[0].equals("rank", true)) {
			return PlayerRank.entries.map { it.id }.filter { it.startsWith(args[2].lowercase()) }
		}
		if (args.size == 2 && args[0].equals("start", true)) {
			return listOf("infinite", "timed").filter { it.startsWith(args[1].lowercase()) }
		}
		if (args.size == 2 && args[0].equals("map", true)) {
			return plugin.structures.mapIds().filter { it.startsWith(args[1].lowercase()) }
		}
		if (args.size == 2 && args[0].equals("profile", true)) {
			return plugin.hitwConfig.profileIds().filter { it.startsWith(args[1].lowercase()) }
		}
		if (args.size == 2 && args[0].equals("kit", true)) {
			return listOf("potato", "blast", "levi", "chicken", "arrow", "egg", "fireball")
				.filter { it.startsWith(args[1].lowercase()) }
		}
		if (args.size == 2 && args[0].equals("tune", true)) {
			return kcl.hitw.trap.TrapTuning.keys().filter { it.startsWith(args[1].lowercase()) }
		}
		if (args.size == 2 && args[0].equals("trap", true)) {
			return listOf("standby", "continue", "pause", "resume", "fire", "roster", "list", "tune")
				.filter { it.startsWith(args[1].lowercase()) }
		}
		if (args.size >= 3 && args[0].equals("trap", true) && args[1].equals("list", true)) {
			val partial = args.last().lowercase()
			val ids = plugin.session.traps.ids()
			if (args.size == 3) {
				return (listOf("clear", "add") + ids).filter { it.startsWith(partial) }
			}
			return ids.filter { it.startsWith(partial) }
		}
		if (args.size == 3 && args[0].equals("trap", true) && args[1].equals("fire", true)) {
			return plugin.session.traps.ids().filter { it.startsWith(args[2].lowercase()) }
		}
		if (args.size == 3 && args[0].equals("trap", true) && args[1].equals("tune", true)) {
			return kcl.hitw.trap.TrapTuning.keys().filter { it.startsWith(args[2].lowercase()) }
		}
		if (args.size == 2 && args[0].equals("test", true)) {
			return tests.keys.filter { it.startsWith(args[1].lowercase()) }
		}
		if (args.size == 2 && args[0].equals("glove", true)) {
			return Bukkit.getOnlinePlayers().map { it.name }.filter { it.startsWith(args[1], true) }
		}
		if (args.size == 2 && args[0].equals("death", true)) {
			return listOf("add", "list", "remove", "clear").filter { it.startsWith(args[1].lowercase()) }
		}
		return emptyList()
	}
}

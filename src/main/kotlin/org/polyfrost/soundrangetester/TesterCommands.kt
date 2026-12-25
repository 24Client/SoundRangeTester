package org.polyfrost.soundrangetester

import net.minecraft.server.command.AbstractCommand
import net.minecraft.server.command.exception.CommandException
import net.minecraft.server.command.exception.IncorrectUsageException
import net.minecraft.server.command.handler.CommandRegistry
import net.minecraft.server.command.source.CommandSource
import net.minecraft.text.LiteralText
import net.minecraft.util.math.BlockPos

object TesterCommands {
    @JvmStatic
    fun registerAll(registry: CommandRegistry) {
        registry.register(NextCommand())
        registry.register(SetDistanceCommand())
        registry.register(MainTesterCommand())
    }

    private class NextCommand : AbstractCommand() {
        override fun getName(): String = "next"

        override fun getUsage(source: CommandSource): String = "/next"

        override fun getRequiredPermissionLevel(): Int = 0

        override fun canUse(source: CommandSource): Boolean = true

        @Throws(CommandException::class)
        override fun run(source: CommandSource, args: Array<String>) {
            val player = asPlayer(source)
            SoundRangeTesterSession.nextScenario(player)
        }
    }

    private class SetDistanceCommand : AbstractCommand() {
        override fun getName(): String = "setdistance"

        override fun getAliases(): List<String> = listOf("sd")

        override fun getUsage(source: CommandSource): String = "/setdistance <blocks>"

        override fun getRequiredPermissionLevel(): Int = 0

        override fun canUse(source: CommandSource): Boolean = true

        @Throws(CommandException::class)
        override fun run(source: CommandSource, args: Array<String>) {
            if (args.isEmpty()) {
                throw IncorrectUsageException("/setdistance <blocks> (e.g. /setdistance 16)")
            }
            val player = asPlayer(source)
            val blocks = parseInt(args[0], TesterPresets.MIN_DISTANCE, TesterPresets.MAX_DISTANCE)
            SoundRangeTesterSession.setDistance(player, blocks)
        }

        override fun getSuggestions(source: CommandSource, args: Array<String>, pos: BlockPos?): List<String> {
            return if (args.size == 1) {
                suggestMatching(args, *TesterPresets.DISTANCE_PRESETS.map { it.toString() }.toTypedArray())
            } else {
                emptyList()
            }
        }
    }

    private class MainTesterCommand : AbstractCommand() {
        override fun getName(): String = "soundrangetest"

        override fun getAliases(): List<String> = listOf("srt", "soundtest", "soundrangetester")

        override fun getUsage(source: CommandSource): String =
            "/soundrangetest [start|menu|next|stop|above|level|below|wall|pause|preset <name>]"

        override fun getRequiredPermissionLevel(): Int = 0

        override fun canUse(source: CommandSource): Boolean = true

        @Throws(CommandException::class)
        override fun run(source: CommandSource, args: Array<String>) {
            val player = asPlayer(source)
            if (args.isEmpty() || args[0].equals("start", ignoreCase = true)) {
                SoundRangeTesterSession.startArena(player)
                return
            }

            when (args[0].lowercase()) {
                "menu", "gui" -> SoundRangeTesterSession.openGui(player)
                "next" -> SoundRangeTesterSession.nextScenario(player)
                "stop", "clear" -> SoundRangeTesterSession.stopArena(player)
                "above" -> SoundRangeTesterSession.setElevation(player, ElevationMode.ABOVE)
                "level" -> SoundRangeTesterSession.setElevation(player, ElevationMode.LEVEL)
                "below" -> SoundRangeTesterSession.setElevation(player, ElevationMode.BELOW)
                "wall" -> SoundRangeTesterSession.toggleWall(player)
                "pause" -> SoundRangeTesterSession.togglePause(player)
                "preset", "scenario" -> {
                    val found = if (args.size >= 2) TestScenario.byId(args[1]) else null
                    if (found == null) {
                        val names = TestScenario.entries.joinToString(", ") { it.id }
                        player.sendMessage(LiteralText("§cUnknown scenario. Available: §f$names"))
                    } else {
                        SoundRangeTesterSession.setScenario(player, found)
                    }
                }
                else -> player.sendMessage(LiteralText("§eUsage: §f${getUsage(source)}"))
            }
        }

        override fun getSuggestions(source: CommandSource, args: Array<String>, pos: BlockPos?): List<String> {
            return when (args.size) {
                1 -> suggestMatching(args, "start", "menu", "next", "stop", "above", "level", "below", "wall", "pause", "preset")
                2 -> if (args[0].equals("preset", ignoreCase = true) || args[0].equals("scenario", ignoreCase = true)) {
                    suggestMatching(args, *TestScenario.entries.map { it.id }.toTypedArray())
                } else {
                    emptyList()
                }
                else -> emptyList()
            }
        }
    }
}

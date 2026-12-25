package org.polyfrost.soundrangetester

import net.minecraft.block.Blocks
import net.minecraft.inventory.SimpleInventory
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.item.Items
import net.minecraft.nbt.NbtCompound
import net.minecraft.nbt.NbtList
import net.minecraft.nbt.NbtString
import net.minecraft.server.entity.living.player.ServerPlayerEntity

class TesterGuiInventory(title: String) : SimpleInventory(title, true, 54)

object TesterItems {
    const val NBT_ACTION_KEY = "srt_action"

    const val ACTION_MENU = "menu"
    const val ACTION_NEXT = "next"
    const val ACTION_ABOVE = "above"
    const val ACTION_LEVEL = "level"
    const val ACTION_BELOW = "below"
    const val ACTION_WALL = "wall"
    const val ACTION_CYCLE_DIST = "cycle_dist"
    const val ACTION_PAUSE = "pause"

    private const val SLOT_ABOVE = 29
    private const val SLOT_LEVEL = 30
    private const val SLOT_BELOW = 31
    private const val SLOT_WALL = 32
    private const val SLOT_PAUSE = 33
    private const val DIST_ROW_START = 45

    fun giveHotbarKit(player: ServerPlayerEntity, wallEnabled: Boolean, paused: Boolean, distance: Int) {
        val inv = player.inventory
        inv.setItem(
            0,
            makeControlItem(
                ItemStack(Items.COMPASS),
                "§b§lScenarios Menu §7(Right Click)",
                listOf("§7Open the chest GUI to pick any", "§7scenario or preset distance."),
                ACTION_MENU,
            ),
        )
        inv.setItem(
            1,
            makeControlItem(
                ItemStack(Items.EMERALD),
                "§a§lNext Scenario §7(/next)",
                listOf("§7Right-click to jump to the", "§7next testing scenario."),
                ACTION_NEXT,
            ),
        )
        inv.setItem(
            2,
            makeControlItem(
                ItemStack(Items.FEATHER),
                "§e§lSet NPC Above §7(+6 blocks)",
                listOf("§7Moves the NPC above you with", "§7a solid ceiling/floor in between."),
                ACTION_ABOVE,
            ),
        )
        inv.setItem(
            3,
            makeControlItem(
                ItemStack(Items.IRON_INGOT),
                "§f§lSet NPC Level §7(0 blocks)",
                listOf("§7Places the NPC level with you", "§7along the wool bridge."),
                ACTION_LEVEL,
            ),
        )
        inv.setItem(
            4,
            makeControlItem(
                ItemStack(Item.byBlock(Blocks.ANVIL)),
                "§6§lSet NPC Below §7(-6 blocks)",
                listOf("§7Moves the NPC below your", "§7stone floor to test occlusion."),
                ACTION_BELOW,
            ),
        )
        inv.setItem(
            5,
            makeControlItem(
                ItemStack(Item.byBlock(Blocks.BRICKS)),
                if (wallEnabled) "§c§lBase Wall: §aON §7(Right Click)" else "§c§lBase Wall: §cOFF §7(Right Click)",
                listOf("§7Toggles a solid wool/wood/endstone wall", "§7between you and the bridge."),
                ACTION_WALL,
            ),
        )
        inv.setItem(
            6,
            makeControlItem(
                ItemStack(Items.CLOCK),
                "§d§lDistance: §f${distance}b §7(Right Click)",
                listOf("§7Cycles preset distances, or use", "§e/setdistance <blocks>§7."),
                ACTION_CYCLE_DIST,
            ),
        )
        inv.setItem(
            7,
            makeControlItem(
                ItemStack(Item.byBlock(Blocks.REDSTONE_TORCH)),
                if (paused) "§e§lStatus: §cPAUSED §7(Right Click)" else "§e§lStatus: §aRUNNING §7(Right Click)",
                listOf("§7Pause or resume the current scenario."),
                ACTION_PAUSE,
            ),
        )
        player.playerMenu.updateListeners()
    }

    fun openScenariosGui(
        player: ServerPlayerEntity,
        currentScenario: TestScenario,
        distance: Int,
        elevation: ElevationMode,
        wallEnabled: Boolean,
        paused: Boolean,
    ) {
        val inv = TesterGuiInventory("SoundRange Tester (${distance}b | ${elevation.displayName})")

        // Glass border filler
        val filler = makeDisplayItem(ItemStack(Item.byBlock(Blocks.STAINED_GLASS_PANE), 1, 7), " ", emptyList())
        for (i in 0 until 54) {
            inv.setItem(i, filler.copy())
        }

        // Scenario icons
        for (scenario in TestScenario.entries) {
            val active = scenario == currentScenario
            val icon = scenarioIcon(scenario)
            val title = if (active) "§a§l▶ ${scenario.displayName} §2[ACTIVE]" else "§b${scenario.displayName}"
            val lore = mutableListOf(
                "§7${scenario.description}",
                "",
                if (active) "§aCurrently running!" else "§eClick to start this scenario.",
            )
            inv.setItem(scenario.guiSlot, makeDisplayItem(icon, title, lore))
        }

        // Elevation & Wall toggles row
        inv.setItem(
            SLOT_ABOVE,
            makeDisplayItem(
                ItemStack(Items.FEATHER),
                if (elevation == ElevationMode.ABOVE) "§a§lElevation: Above (+6) [ACTIVE]" else "§eSet Elevation: Above (+6)",
                listOf("§7NPC plays above a solid ceiling/floor."),
            ),
        )
        inv.setItem(
            SLOT_LEVEL,
            makeDisplayItem(
                ItemStack(Items.IRON_INGOT),
                if (elevation == ElevationMode.LEVEL) "§a§lElevation: Level (0) [ACTIVE]" else "§fSet Elevation: Level (0)",
                listOf("§7NPC plays level with you on the bridge."),
            ),
        )
        inv.setItem(
            SLOT_BELOW,
            makeDisplayItem(
                ItemStack(Item.byBlock(Blocks.ANVIL)),
                if (elevation == ElevationMode.BELOW) "§a§lElevation: Below (-6) [ACTIVE]" else "§6Set Elevation: Below (-6)",
                listOf("§7NPC plays below your stone floor."),
            ),
        )
        inv.setItem(
            SLOT_WALL,
            makeDisplayItem(
                ItemStack(Item.byBlock(Blocks.BRICKS)),
                if (wallEnabled) "§a§lBase Wall: ON" else "§c§lBase Wall: OFF",
                listOf("§7Click to toggle solid base wall", "§7between you and the bridge."),
            ),
        )
        inv.setItem(
            SLOT_PAUSE,
            makeDisplayItem(
                ItemStack(Item.byBlock(Blocks.REDSTONE_TORCH)),
                if (paused) "§c§lPaused §7(Click to Resume)" else "§a§lRunning §7(Click to Pause)",
                listOf("§7Toggle scenario playback."),
            ),
        )

        // Bottom row: 9 one-click distance presets
        for ((idx, presetDist) in TesterPresets.DISTANCE_PRESETS.withIndex()) {
            val active = presetDist == distance
            val stack = if (active) ItemStack(Items.EMERALD) else ItemStack(Item.byBlock(Blocks.WOOL), 1, distanceWoolColor(presetDist))
            val title = if (active) "§a§lDistance: ${presetDist} blocks [ACTIVE]" else "§eSet Distance: ${presetDist} blocks"
            val note = when (presetDist) {
                4 -> "§7Right next to you (crystal clear)"
                10 -> "§7Close approach"
                16 -> "§7Vanilla 16-block server sound cutoff"
                24 -> "§7Mid wool bridge"
                32 -> "§7Far wool bridge"
                50 -> "§7Neighboring island"
                80 -> "§7Mid / across void (beyond 64b explosion packet)"
                120 -> "§7Far across the map"
                else -> "§7Opposite corner of map"
            }
            inv.setItem(DIST_ROW_START + idx, makeDisplayItem(stack, title, listOf(note, "§7Or type §f/setdistance <blocks>")))
        }

        player.openChestMenu(inv)
    }

    fun handleGuiClick(player: ServerPlayerEntity, slot: Int) {
        val scenario = TestScenario.byGuiSlot(slot)
        if (scenario != null) {
            SoundRangeTesterSession.setScenario(player, scenario)
            player.closeMenu()
            return
        }

        when (slot) {
            SLOT_ABOVE -> {
                SoundRangeTesterSession.setElevation(player, ElevationMode.ABOVE)
                player.closeMenu()
            }
            SLOT_LEVEL -> {
                SoundRangeTesterSession.setElevation(player, ElevationMode.LEVEL)
                player.closeMenu()
            }
            SLOT_BELOW -> {
                SoundRangeTesterSession.setElevation(player, ElevationMode.BELOW)
                player.closeMenu()
            }
            SLOT_WALL -> {
                SoundRangeTesterSession.toggleWall(player)
                player.closeMenu()
            }
            SLOT_PAUSE -> {
                SoundRangeTesterSession.togglePause(player)
                player.closeMenu()
            }
            in DIST_ROW_START until (DIST_ROW_START + TesterPresets.DISTANCE_PRESETS.size) -> {
                val dist = TesterPresets.DISTANCE_PRESETS[slot - DIST_ROW_START]
                SoundRangeTesterSession.setDistance(player, dist)
                player.closeMenu()
            }
        }
    }

    fun getAction(stack: ItemStack?): String? {
        if (stack == null || !stack.hasNbt()) return null
        val nbt = stack.nbt ?: return null
        return if (nbt.contains(NBT_ACTION_KEY)) nbt.getString(NBT_ACTION_KEY) else null
    }

    private fun scenarioIcon(scenario: TestScenario): ItemStack = when (scenario) {
        TestScenario.WALK_SPRINT_JUMP -> ItemStack(Item.byBlock(Blocks.WOOL))
        TestScenario.BRIDGE_AND_MINE -> ItemStack(Item.byBlock(Blocks.PLANKS))
        TestScenario.NPC_PVP -> ItemStack(Items.IRON_SWORD)
        TestScenario.TNT_BLAST -> ItemStack(Item.byBlock(Blocks.TNT))
        TestScenario.FIREBALL_THROW -> ItemStack(Items.FIRE_CHARGE)
        TestScenario.ENDER_PEARL -> ItemStack(Items.ENDER_PEARL)
        TestScenario.BOW_DUEL -> ItemStack(Items.BOW)
        TestScenario.CONSUMABLES_UTILITY -> ItemStack(Items.GOLDEN_APPLE)
        TestScenario.BRIDGE_RUSH -> ItemStack(Items.GOLDEN_BOOTS)
        TestScenario.BED_DEFENSE_BREAK -> ItemStack(Items.BED)
        TestScenario.PROJECTILE_FLYBY -> ItemStack(Items.ARROW)
    }

    private fun distanceWoolColor(dist: Int): Int = when {
        dist <= 10 -> 5 // Lime
        dist == 16 -> 4 // Yellow
        dist <= 32 -> 1 // Orange
        dist <= 50 -> 14 // Red
        dist <= 80 -> 11 // Blue
        dist <= 120 -> 10 // Purple
        else -> 15 // Black
    }

    private fun makeControlItem(stack: ItemStack, name: String, lore: List<String>, action: String): ItemStack {
        val result = makeDisplayItem(stack, name, lore)
        val nbt = result.nbt ?: NbtCompound().also { result.nbt = it }
        nbt.putString(NBT_ACTION_KEY, action)
        return result
    }

    private fun makeDisplayItem(stack: ItemStack, name: String, lore: List<String>): ItemStack {
        stack.setHoverName(name)
        val nbt = stack.nbt ?: NbtCompound().also { stack.nbt = it }
        val display = if (nbt.contains("display")) nbt.getCompound("display") else NbtCompound()
        display.putString("Name", name)
        if (lore.isNotEmpty()) {
            val loreList = NbtList()
            for (line in lore) {
                loreList.addElement(NbtString(line))
            }
            display.put("Lore", loreList)
        }
        nbt.put("display", display)
        return stack
    }
}

package org.polyfrost.soundrangetester

import net.minecraft.block.Blocks
import net.minecraft.block.state.BlockState
import net.minecraft.server.world.ServerWorld
import net.minecraft.util.math.BlockPos

/**
 * Builds and maintains a clean sky testing arena at Y=180 with:
 * - A 5x5 observation platform for the tester
 * - A long 3-wide wool bridge along +Z with colored wool distance markers
 * - Optional front base occlusion wall (for level A/B occlusion testing)
 * - Solid ceiling/upper walkway (+6Y) and lower walkway (-6Y) for vertical + floor occlusion testing
 */
class ArenaBuilder(
    val originX: Int,
    val originY: Int,
    val originZ: Int,
) {
    private val temporaryBlocks = LinkedHashSet<BlockPos>()
    private val placedArenaBlocks = LinkedHashSet<BlockPos>()

    fun buildBaseArena(world: ServerWorld) {
        clearAll(world)

        val stone = Blocks.STONE.defaultState()
        val quartz = Blocks.QUARTZ_BLOCK.defaultState()
        val glowstone = Blocks.GLOWSTONE.defaultState()
        val whiteWool = Blocks.WOOL.defaultState()

        // 5x5 observation platform at originY (gives solid floor when testing BELOW mode)
        for (dx in -2..2) {
            for (dz in -2..2) {
                val isCorner = (dx == -2 || dx == 2) && (dz == -2 || dz == 2)
                val isEdge = dx == -2 || dx == 2 || dz == -2 || dz == 2
                val state = when {
                    isCorner -> glowstone
                    isEdge -> quartz
                    else -> stone
                }
                setArenaBlock(world, BlockPos(originX + dx, originY, originZ + dz), state)
            }
        }

        // Long 3-wide wool bridge along +Z out to 195 blocks with distance markers at 16, 32, 50, 80, 120, 180
        for (dz in 3..195) {
            val stripeMeta = when (dz) {
                16 -> 4 // Yellow wool at vanilla 16-block cutoff
                32 -> 1 // Orange wool at 32 blocks
                50 -> 14 // Red wool at 50 blocks
                80 -> 11 // Blue wool at 80 blocks
                120 -> 10 // Purple wool at 120 blocks
                180 -> 15 // Black wool at 180 blocks
                else -> 0 // White wool
            }
            @Suppress("DEPRECATION")
            val state = if (stripeMeta == 0) whiteWool else Blocks.WOOL.getStateFromMetadata(stripeMeta)
            for (dx in -1..1) {
                setArenaBlock(world, BlockPos(originX + dx, originY, originZ + dz), state)
            }
        }
    }

    fun updateOcclusionAndElevation(
        world: ServerWorld,
        elevation: ElevationMode,
        wallEnabled: Boolean,
        distance: Int,
    ) {
        // Clear previous temporary wall/upper/lower pads first
        clearTemporaryBlocks(world)

        val wool = Blocks.WOOL.defaultState()
        val planks = Blocks.PLANKS.defaultState()
        val endstone = Blocks.END_STONE.defaultState()

        // 1. Optional front base wall (Level occlusion test: inside base vs open void bridge)
        if (wallEnabled) {
            for (dx in -2..2) {
                for (dy in 1..4) {
                    val state = when (dy) {
                        1 -> endstone
                        2 -> planks
                        else -> wool
                    }
                    setTempBlock(world, BlockPos(originX + dx, originY + dy, originZ + 3), state)
                }
            }
        }

        // 2. Active NPC pad around the target distance & elevation
        val targetZ = originZ + distance
        val targetY = originY + elevation.yOffset

        // Build a generous 9x9 wool activity platform at the NPC's test coordinates so strafing/PvP/building fits cleanly
        for (dx in -5..5) {
            for (dz in -4..4) {
                val pos = BlockPos(originX + dx, targetY, targetZ + dz)
                if (pos !in placedArenaBlocks) {
                    setTempBlock(world, pos, wool)
                }
            }
        }

        // 3. For ABOVE mode: add a solid ceiling/floor slab between the player and the upper NPC
        if (elevation == ElevationMode.ABOVE) {
            for (dx in -3..3) {
                for (dz in -2..6) {
                    setTempBlock(world, BlockPos(originX + dx, originY + 5, originZ + dz), planks)
                }
            }
            // Connect upper walkway to target distance
            val maxZ = distance.coerceAtMost(195)
            for (dz in -1..maxZ) {
                for (dx in -1..1) {
                    setTempBlock(world, BlockPos(originX + dx, originY + 6, originZ + dz), wool)
                }
            }
        }

        // 4. For BELOW mode: connect lower wool walkway directly beneath the player's solid stone floor
        if (elevation == ElevationMode.BELOW) {
            // Extra floor coverage directly over the lower walkway near the player
            for (dx in -3..3) {
                for (dz in -2..6) {
                    val pos = BlockPos(originX + dx, originY, originZ + dz)
                    if (pos !in placedArenaBlocks) {
                        setTempBlock(world, pos, planks)
                    }
                }
            }
            val maxZ = distance.coerceAtMost(195)
            for (dz in -1..maxZ) {
                for (dx in -1..1) {
                    setTempBlock(world, BlockPos(originX + dx, originY - 6, originZ + dz), wool)
                }
            }
        }
    }

    fun placeTransientBlock(world: ServerWorld, pos: BlockPos, state: BlockState) {
        if (pos !in placedArenaBlocks) {
            temporaryBlocks.add(pos)
        }
        world.setBlockState(pos, state)
    }

    fun breakTransientBlock(world: ServerWorld, pos: BlockPos) {
        world.setBlockState(pos, Blocks.AIR.defaultState())
    }

    fun clearTemporaryBlocks(world: ServerWorld) {
        for (pos in temporaryBlocks) {
            if (pos !in placedArenaBlocks) {
                world.setBlockState(pos, Blocks.AIR.defaultState())
            }
        }
        temporaryBlocks.clear()
    }

    fun clearAll(world: ServerWorld) {
        clearTemporaryBlocks(world)
        for (pos in placedArenaBlocks) {
            world.setBlockState(pos, Blocks.AIR.defaultState())
        }
        placedArenaBlocks.clear()
    }

    private fun setArenaBlock(world: ServerWorld, pos: BlockPos, state: BlockState) {
        placedArenaBlocks.add(pos)
        world.setBlockState(pos, state)
    }

    private fun setTempBlock(world: ServerWorld, pos: BlockPos, state: BlockState) {
        if (pos !in placedArenaBlocks) {
            temporaryBlocks.add(pos)
            world.setBlockState(pos, state)
        }
    }
}

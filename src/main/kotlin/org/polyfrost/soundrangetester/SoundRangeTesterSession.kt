package org.polyfrost.soundrangetester

import net.minecraft.block.Blocks
import net.minecraft.entity.Entity
import net.minecraft.entity.PrimedTntEntity
import net.minecraft.entity.particle.ParticleType
import net.minecraft.entity.projectile.ArrowEntity
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.item.Items
import net.minecraft.network.packet.s2c.play.AddEntityS2CPacket
import net.minecraft.network.packet.s2c.play.ChatMessageS2CPacket
import net.minecraft.network.packet.s2c.play.EntityTeleportS2CPacket
import net.minecraft.network.packet.s2c.play.ExplosionS2CPacket
import net.minecraft.network.packet.s2c.play.ParticleS2CPacket
import net.minecraft.network.packet.s2c.play.RemoveEntitiesS2CPacket
import net.minecraft.network.packet.s2c.play.SoundEventS2CPacket
import net.minecraft.server.MinecraftServer
import net.minecraft.server.entity.living.player.ServerPlayerEntity
import net.minecraft.server.world.ServerWorld
import net.minecraft.text.LiteralText
import net.minecraft.util.math.BlockPos
import java.util.UUID
import java.util.concurrent.ThreadLocalRandom
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin

object SoundRangeTesterSession {
    private const val ARENA_Y = 180
    private const val NPC_A_ID = 900001
    private const val NPC_B_ID = 900002
    private const val PROJ_ID = 900100
    private const val ACTION_COOLDOWN_MS = 180L

    private var active = false
    private var paused = false
    private var ownerUuid: UUID? = null
    private var arena: ArenaBuilder? = null
    private var scenario: TestScenario = TestScenario.WALK_SPRINT_JUMP
    private var elevation: ElevationMode = ElevationMode.LEVEL
    private var distance: Int = TesterPresets.DEFAULT_DISTANCE
    private var wallEnabled: Boolean = false

    private var npcA: FakeNpc? = null
    private var npcB: FakeNpc? = null
    private var activeProjectileId: Int = 0
    private var scenarioTick: Int = 0
    private var actionBarTick: Int = 0
    private var lastHotbarClickMs: Long = 0L

    @JvmStatic
    fun startArena(player: ServerPlayerEntity) {
        val server = player.server ?: return
        if (!server.isSingleplayer) {
            sendChat(player, "§cSoundRangeTester only runs in Singleplayer worlds.")
            return
        }

        val world = player.serverWorld
        stopInternal(player, world, clearBlocks = true)

        val originX = floor(player.x).toInt()
        val originZ = floor(player.z).toInt()
        val builder = ArenaBuilder(originX, ARENA_Y, originZ)
        builder.buildBaseArena(world)
        arena = builder

        ownerUuid = player.uuid
        active = true
        paused = false
        scenario = TestScenario.WALK_SPRINT_JUMP
        elevation = ElevationMode.LEVEL
        distance = TesterPresets.DEFAULT_DISTANCE
        wallEnabled = false

        // Clear rain & set daytime for a clean, quiet testing backdrop
        world.data.isRaining = false
        world.data.isThundering = false
        world.timeOfDay = 6000L

        // Teleport tester onto the center of the observation platform facing +Z down the wool bridge
        player.networkHandler.teleport(originX + 0.5, ARENA_Y + 1.0, originZ + 0.5, 0f, 0f)
        player.fallDistance = 0f

        rebuildScenario(player, world)
        refreshHotbar(player)

        sendChat(player, "§a§lSoundRange Tester ready! §7You are on the sky platform facing the wool bridge.")
        sendChat(player, "§7Use your §bHotbar items§7, §e/next§7, or §e/setdistance <blocks>§7. Spin in place to test binaural left/right.")
    }

    @JvmStatic
    fun stopArena(player: ServerPlayerEntity) {
        val world = player.serverWorld
        stopInternal(player, world, clearBlocks = true)
        sendChat(player, "§eSoundRange Tester stopped and arena cleaned up.")
    }

    @JvmStatic
    fun nextScenario(player: ServerPlayerEntity) {
        if (!ensureActive(player)) return
        setScenario(player, scenario.next())
    }

    @JvmStatic
    fun setScenario(player: ServerPlayerEntity, next: TestScenario) {
        if (!ensureActive(player)) return
        scenario = next
        paused = false
        rebuildScenario(player, player.serverWorld)
        refreshHotbar(player)
        sendChat(player, "§b[Scenario] §f${scenario.displayName} §7(${distance}b, ${elevation.displayName})")
    }

    @JvmStatic
    fun setDistance(player: ServerPlayerEntity, blocks: Int) {
        if (!ensureActive(player)) return
        distance = TesterPresets.clampDistance(blocks)
        rebuildScenario(player, player.serverWorld)
        refreshHotbar(player)
        sendChat(player, "§e[Distance] §f${distance} blocks §7(${scenario.displayName}, ${elevation.displayName})")
    }

    @JvmStatic
    fun cycleDistance(player: ServerPlayerEntity) {
        if (!ensureActive(player)) return
        setDistance(player, TesterPresets.nextDistancePreset(distance))
    }

    @JvmStatic
    fun setElevation(player: ServerPlayerEntity, mode: ElevationMode) {
        if (!ensureActive(player)) return
        elevation = mode
        rebuildScenario(player, player.serverWorld)
        refreshHotbar(player)
        sendChat(player, "§6[Elevation] §f${mode.displayName} §7(distance ${distance}b)")
    }

    @JvmStatic
    fun toggleWall(player: ServerPlayerEntity) {
        if (!ensureActive(player)) return
        wallEnabled = !wallEnabled
        rebuildScenario(player, player.serverWorld)
        refreshHotbar(player)
        val label = if (wallEnabled) "§aON (Occluded Base Wall)" else "§cOFF (Open Void Bridge)"
        sendChat(player, "§c[Base Wall] $label")
    }

    @JvmStatic
    fun togglePause(player: ServerPlayerEntity) {
        if (!ensureActive(player)) return
        paused = !paused
        refreshHotbar(player)
        sendChat(player, if (paused) "§e[Tester] §cPaused." else "§e[Tester] §aResumed.")
    }

    @JvmStatic
    fun openGui(player: ServerPlayerEntity) {
        if (!ensureActive(player)) return
        TesterItems.openScenariosGui(player, scenario, distance, elevation, wallEnabled, paused)
    }

    @JvmStatic
    fun handleHotbarAction(player: ServerPlayerEntity, action: String) {
        val now = System.currentTimeMillis()
        if (now - lastHotbarClickMs < ACTION_COOLDOWN_MS) return
        lastHotbarClickMs = now

        when (action) {
            TesterItems.ACTION_MENU -> openGui(player)
            TesterItems.ACTION_NEXT -> nextScenario(player)
            TesterItems.ACTION_ABOVE -> setElevation(player, ElevationMode.ABOVE)
            TesterItems.ACTION_LEVEL -> setElevation(player, ElevationMode.LEVEL)
            TesterItems.ACTION_BELOW -> setElevation(player, ElevationMode.BELOW)
            TesterItems.ACTION_WALL -> toggleWall(player)
            TesterItems.ACTION_CYCLE_DIST -> cycleDistance(player)
            TesterItems.ACTION_PAUSE -> togglePause(player)
        }
    }

    @JvmStatic
    fun onServerTick(server: MinecraftServer) {
        if (!active || !server.isSingleplayer) return
        val uuid = ownerUuid ?: return
        val player = server.playerManager.get(uuid) ?: return
        val world = player.serverWorld
        val currentArena = arena ?: return

        actionBarTick++
        if (actionBarTick % 20 == 0) {
            sendActionBar(player)
        }

        if (paused) return

        scenarioTick++
        val baseX = currentArena.originX + 0.5
        val baseY = (currentArena.originY + elevation.yOffset + 1).toDouble()
        val baseZ = currentArena.originZ + 0.5 + distance

        when (scenario) {
            TestScenario.WALK_SPRINT_JUMP -> tickWalkSprintJump(player, baseX, baseY, baseZ)
            TestScenario.BRIDGE_AND_MINE -> tickBridgeAndMine(player, world, currentArena, baseX, baseY, baseZ)
            TestScenario.NPC_PVP -> tickNpcPvp(player, baseX, baseY, baseZ)
            TestScenario.TNT_BLAST -> tickTntBlast(player, world, baseX, baseY, baseZ)
            TestScenario.FIREBALL_THROW -> tickFireballThrow(player, world, baseX, baseY, baseZ)
            TestScenario.ENDER_PEARL -> tickEnderPearl(player, world, baseX, baseY, baseZ)
            TestScenario.BOW_DUEL -> tickBowDuel(player, world, baseX, baseY, baseZ)
            TestScenario.CONSUMABLES_UTILITY -> tickConsumablesUtility(player, baseX, baseY, baseZ)
            TestScenario.BRIDGE_RUSH -> tickBridgeRush(player, world, currentArena, baseX, baseY)
            TestScenario.BED_DEFENSE_BREAK -> tickBedDefenseBreak(player, world, currentArena, baseX, baseY, baseZ)
            TestScenario.PROJECTILE_FLYBY -> tickProjectileFlyby(player, world, currentArena)
        }
    }

    @JvmStatic
    fun onServerStop() {
        active = false
        paused = false
        ownerUuid = null
        arena = null
        npcA = null
        npcB = null
        activeProjectileId = 0
    }

    private fun ensureActive(player: ServerPlayerEntity): Boolean {
        if (player.server == null || !player.server.isSingleplayer) {
            sendChat(player, "§cSoundRangeTester only works in Singleplayer.")
            return false
        }
        if (!active || arena == null) {
            startArena(player)
        }
        return active && arena != null
    }

    private fun rebuildScenario(player: ServerPlayerEntity, world: ServerWorld) {
        despawnActors(player)
        val currentArena = arena ?: return
        currentArena.updateOcclusionAndElevation(world, elevation, wallEnabled, distance)
        scenarioTick = 0

        val baseX = currentArena.originX + 0.5
        val baseY = (currentArena.originY + elevation.yOffset + 1).toDouble()
        val baseZ = currentArena.originZ + 0.5 + distance

        when (scenario) {
            TestScenario.WALK_SPRINT_JUMP -> {
                npcA = FakeNpc(world, NPC_A_ID, "Runner", baseX, baseY, baseZ).also {
                    it.spawn(player, ItemStack(Item.byBlock(Blocks.WOOL)))
                }
            }
            TestScenario.BRIDGE_AND_MINE -> {
                npcA = FakeNpc(world, NPC_A_ID, "Builder", baseX, baseY, baseZ).also {
                    it.spawn(player, ItemStack(Item.byBlock(Blocks.WOOL)))
                }
            }
            TestScenario.NPC_PVP -> {
                npcA = FakeNpc(world, NPC_A_ID, "PvP_Red", baseX - 1.5, baseY, baseZ).also {
                    it.spawn(player, ItemStack(Items.IRON_SWORD))
                }
                npcB = FakeNpc(world, NPC_B_ID, "PvP_Blue", baseX + 1.5, baseY, baseZ).also {
                    it.spawn(player, ItemStack(Items.DIAMOND_SWORD))
                }
            }
            TestScenario.TNT_BLAST -> {
                npcA = FakeNpc(world, NPC_A_ID, "Demo", baseX - 2.0, baseY, baseZ).also {
                    it.spawn(player, ItemStack(Item.byBlock(Blocks.TNT)))
                }
            }
            TestScenario.FIREBALL_THROW -> {
                npcA = FakeNpc(world, NPC_A_ID, "Pyro", baseX - 3.5, baseY, baseZ).also {
                    it.spawn(player, ItemStack(Items.FIRE_CHARGE))
                }
            }
            TestScenario.ENDER_PEARL -> {
                npcA = FakeNpc(world, NPC_A_ID, "Pearler", baseX, baseY, baseZ).also {
                    it.spawn(player, ItemStack(Items.ENDER_PEARL))
                }
            }
            TestScenario.BOW_DUEL -> {
                npcA = FakeNpc(world, NPC_A_ID, "Archer", baseX - 3.5, baseY, baseZ).also {
                    it.spawn(player, ItemStack(Items.BOW))
                }
                npcB = FakeNpc(world, NPC_B_ID, "Target", baseX + 3.5, baseY, baseZ).also {
                    it.spawn(player, ItemStack(Items.IRON_SWORD))
                }
            }
            TestScenario.CONSUMABLES_UTILITY -> {
                npcA = FakeNpc(world, NPC_A_ID, "Utility", baseX, baseY, baseZ).also {
                    it.spawn(player, ItemStack(Items.GOLDEN_APPLE))
                }
            }
            TestScenario.BRIDGE_RUSH -> {
                npcA = FakeNpc(world, NPC_A_ID, "Rusher", baseX, baseY, baseZ).also {
                    it.spawn(player, ItemStack(Item.byBlock(Blocks.WOOL)))
                }
            }
            TestScenario.BED_DEFENSE_BREAK -> {
                npcA = FakeNpc(world, NPC_A_ID, "Breaker", baseX, baseY, baseZ).also {
                    it.spawn(player, ItemStack(Items.IRON_SWORD))
                }
            }
            TestScenario.PROJECTILE_FLYBY -> {
                // Projectiles fly directly past the player's platform for Doppler & flight audio testing
            }
        }
        sendActionBar(player)
    }

    private fun tickWalkSprintJump(player: ServerPlayerEntity, baseX: Double, baseY: Double, baseZ: Double) {
        val npc = npcA ?: return
        val phase = scenarioTick % 160
        // 0..79: smooth sprint back and forth; 80..159: sprint-jumping back and forth
        val angle = (scenarioTick * 0.085)
        val offsetX = sin(angle) * 4.2
        val facingYaw = if (cos(angle) >= 0.0) -90f else 90f

        var offsetY = 0.0
        var onGround = true
        if (phase >= 80) {
            val jumpCycle = phase % 14
            if (jumpCycle in 1..10) {
                val u = jumpCycle / 11.0
                offsetY = sin(u * PI) * 1.22
                onGround = false
            }
        }

        npc.moveTo(player, baseX + offsetX, baseY + offsetY, baseZ, facingYaw, 0f, onGround)
    }

    private fun tickBridgeAndMine(
        player: ServerPlayerEntity,
        world: ServerWorld,
        currentArena: ArenaBuilder,
        baseX: Double,
        baseY: Double,
        baseZ: Double,
    ) {
        val npc = npcA ?: return
        val angle = scenarioTick * 0.06
        val offsetX = sin(angle) * 2.5
        val yaw = if (cos(angle) >= 0.0) -90f else 90f
        npc.moveTo(player, baseX + offsetX, baseY, baseZ, yaw, 20f, true)

        val bx = floor(baseX + offsetX).toInt()
        val by = floor(baseY).toInt()
        val bz = floor(baseZ - 1.0).toInt()
        val targetPos = BlockPos(bx, by, bz)

        val cycle = scenarioTick % 30
        val materialIdx = (scenarioTick / 30) % 3
        val block = when (materialIdx) {
            0 -> Blocks.WOOL
            1 -> Blocks.PLANKS
            else -> Blocks.END_STONE
        }

        if (cycle == 5) {
            npc.setHeldItem(player, ItemStack(Item.byBlock(block)))
            npc.swingArm(player)
            currentArena.placeTransientBlock(world, targetPos, block.defaultState())
            FakeNpc.sendServerRadiusSound(
                player,
                block.sounds.placeSound,
                bx + 0.5,
                by + 0.5,
                bz + 0.5,
                1.0f,
                block.sounds.pitch * 0.8f,
            )
        } else if (cycle == 19) {
            npc.swingArm(player)
            currentArena.breakTransientBlock(world, targetPos)
            FakeNpc.sendServerRadiusSound(
                player,
                block.sounds.breakSound,
                bx + 0.5,
                by + 0.5,
                bz + 0.5,
                1.0f,
                block.sounds.pitch * 0.8f,
            )
        }
    }

    private fun tickNpcPvp(player: ServerPlayerEntity, baseX: Double, baseY: Double, baseZ: Double) {
        val a = npcA ?: return
        val b = npcB ?: return

        val orbit = scenarioTick * 0.09
        val radius = 1.6 + sin(scenarioTick * 0.17) * 0.5
        val ax = baseX + cos(orbit) * radius
        val az = baseZ + sin(orbit) * radius
        val bx = baseX - cos(orbit) * radius
        val bz = baseZ - sin(orbit) * radius

        val jumpA = scenarioTick % 26
        val ayOff = if (jumpA in 1..9) sin((jumpA / 10.0) * PI) * 1.15 else 0.0
        val jumpB = (scenarioTick + 13) % 26
        val byOff = if (jumpB in 1..9) sin((jumpB / 10.0) * PI) * 1.15 else 0.0

        a.moveTo(player, ax, baseY + ayOff, az, ((orbit * 180.0 / PI).toFloat() + 90f), 0f, ayOff == 0.0)
        b.moveTo(player, bx, baseY + byOff, bz, ((orbit * 180.0 / PI).toFloat() - 90f), 0f, byOff == 0.0)

        val beat = scenarioTick % 24
        if (beat == 4) {
            a.swingArm(player)
            b.triggerHurt(player)
        } else if (beat == 16) {
            b.swingArm(player)
            a.triggerHurt(player)
        }
    }

    private fun tickTntBlast(
        player: ServerPlayerEntity,
        world: ServerWorld,
        baseX: Double,
        baseY: Double,
        baseZ: Double,
    ) {
        val npc = npcA ?: return
        val cycle = scenarioTick % 90

        if (cycle == 1) {
            npc.swingArm(player)
            spawnVisualEntity(player, PrimedTntEntity(world, baseX, baseY + 0.5, baseZ, null), 50)
            FakeNpc.sendServerRadiusSound(player, "game.tnt.primed", baseX, baseY + 0.5, baseZ, 1.0f, 1.0f)
        } else if (cycle in 2..59 && activeProjectileId != 0) {
            // Slight bounce on fuse
            val hop = if (cycle < 10) sin((cycle / 10.0) * PI) * 0.5 else 0.0
            moveVisualEntity(player, activeProjectileId, baseX, baseY + hop, baseZ, hop == 0.0)
        } else if (cycle == 60) {
            removeVisualEntity(player)
            triggerRealisticExplosion(player, baseX, baseY + 0.5, baseZ)
        }
    }

    private fun tickFireballThrow(
        player: ServerPlayerEntity,
        world: ServerWorld,
        baseX: Double,
        baseY: Double,
        baseZ: Double,
    ) {
        val npc = npcA ?: return
        val cycle = scenarioTick % 75
        val startX = baseX - 3.5
        val endX = baseX + 4.5
        val flyY = baseY + 1.4

        if (cycle == 1) {
            npc.swingArm(player)
            val fb = ArrowEntity(world, startX, flyY, baseZ)
            fb.velocityX = 0.15
            spawnVisualEntity(player, fb, 63, data = 1)
            FakeNpc.sendServerRadiusSound(player, "mob.ghast.fireball", startX, flyY, baseZ, 1.0f, 0.95f)
        } else if (cycle in 2..22 && activeProjectileId != 0) {
            val u = (cycle - 1) / 21.0
            val curX = startX + (endX - startX) * u
            moveVisualEntity(player, activeProjectileId, curX, flyY - u * 0.6, baseZ, false)
            player.networkHandler.sendPacket(
                ParticleS2CPacket(ParticleType.SMOKE_NORMAL, true, curX.toFloat(), (flyY - u * 0.6).toFloat(), baseZ.toFloat(), 0f, 0f, 0f, 0f, 2),
            )
        } else if (cycle == 23) {
            removeVisualEntity(player)
            triggerRealisticExplosion(player, endX, baseY + 0.8, baseZ)
        }
    }

    private fun tickEnderPearl(
        player: ServerPlayerEntity,
        world: ServerWorld,
        baseX: Double,
        baseY: Double,
        baseZ: Double,
    ) {
        val npc = npcA ?: return
        val cycle = scenarioTick % 70
        val startX = baseX - 4.0
        val landX = baseX

        if (cycle == 1) {
            npc.moveTo(player, startX, baseY, baseZ, -90f, -15f, true, emitServerStepSound = false)
            npc.swingArm(player)
            spawnVisualEntity(player, ArrowEntity(world, startX, baseY + 1.5, baseZ), 65)
            FakeNpc.sendServerRadiusSound(player, "random.bow", startX, baseY + 1.5, baseZ, 0.5f, 0.4f)
        } else if (cycle in 2..18 && activeProjectileId != 0) {
            val u = (cycle - 1) / 17.0
            val curX = startX + (landX - startX) * u
            val curY = baseY + 1.5 + sin(u * PI) * 2.4 - u * 0.8
            moveVisualEntity(player, activeProjectileId, curX, curY, baseZ, false)
        } else if (cycle == 19) {
            removeVisualEntity(player)
            npc.moveTo(player, landX, baseY, baseZ, 180f, 0f, true, emitServerStepSound = false)
            // Hypixel BedWars broadcasts ender pearl landings across the entire map at the landing coordinates
            player.networkHandler.sendPacket(SoundEventS2CPacket("mob.endermen.portal", landX, baseY + 0.8, baseZ, 10.0f, 1.0f))
            player.networkHandler.sendPacket(
                ParticleS2CPacket(ParticleType.PORTAL, true, landX.toFloat(), (baseY + 1.0).toFloat(), baseZ.toFloat(), 0.5f, 0.7f, 0.5f, 0.1f, 24),
            )
        }
    }

    private fun tickBowDuel(
        player: ServerPlayerEntity,
        world: ServerWorld,
        baseX: Double,
        baseY: Double,
        baseZ: Double,
    ) {
        val archer = npcA ?: return
        val target = npcB ?: return
        val cycle = scenarioTick % 55
        val sx = baseX - 3.5
        val tx = baseX + 3.5
        val fy = baseY + 1.45

        // Gentle strafing on target
        val targetZ = baseZ + sin(scenarioTick * 0.08) * 1.2
        target.moveTo(player, tx, baseY, targetZ, 90f, 0f, true)

        if (cycle == 18) {
            archer.swingArm(player)
            spawnVisualEntity(player, ArrowEntity(world, sx, fy, baseZ), 60)
            FakeNpc.sendServerRadiusSound(player, "random.bow", sx, fy, baseZ, 1.0f, 1.0f)
        } else if (cycle in 19..26 && activeProjectileId != 0) {
            val u = (cycle - 18) / 8.0
            val curX = sx + (tx - sx) * u
            val curZ = baseZ + (targetZ - baseZ) * u
            moveVisualEntity(player, activeProjectileId, curX, fy, curZ, false)
        } else if (cycle == 27) {
            removeVisualEntity(player)
            FakeNpc.sendServerRadiusSound(player, "random.bowhit", tx, fy, targetZ, 1.0f, 1.15f)
            target.triggerHurt(player)
        }
    }

    private fun tickConsumablesUtility(player: ServerPlayerEntity, baseX: Double, baseY: Double, baseZ: Double) {
        val npc = npcA ?: return
        val cycle = scenarioTick % 120
        when (cycle) {
            5 -> {
                npc.setHeldItem(player, ItemStack(Items.POTION))
                FakeNpc.sendServerRadiusSound(player, "random.drink", baseX, baseY + 1.4, baseZ, 0.8f, 1.0f)
            }
            15 -> FakeNpc.sendServerRadiusSound(player, "random.drink", baseX, baseY + 1.4, baseZ, 0.8f, 0.95f)
            25 -> FakeNpc.sendServerRadiusSound(player, "random.burp", baseX, baseY + 1.4, baseZ, 0.8f, 1.0f)
            42 -> {
                npc.setHeldItem(player, ItemStack(Items.GOLDEN_APPLE))
                FakeNpc.sendServerRadiusSound(player, "random.eat", baseX, baseY + 1.4, baseZ, 0.8f, 1.0f)
            }
            52 -> FakeNpc.sendServerRadiusSound(player, "random.eat", baseX, baseY + 1.4, baseZ, 0.8f, 0.92f)
            62 -> FakeNpc.sendServerRadiusSound(player, "random.burp", baseX, baseY + 1.4, baseZ, 0.8f, 1.0f)
            80 -> {
                npc.swingArm(player)
                FakeNpc.sendServerRadiusSound(player, "random.chestopen", baseX, baseY + 0.8, baseZ, 0.8f, 1.0f)
            }
            95 -> FakeNpc.sendServerRadiusSound(player, "random.chestclosed", baseX, baseY + 0.8, baseZ, 0.8f, 1.0f)
            108 -> {
                npc.swingArm(player)
                FakeNpc.sendServerRadiusSound(player, "random.splash", baseX, baseY + 0.5, baseZ, 1.0f, 1.0f)
            }
        }
    }

    private fun tickBridgeRush(
        player: ServerPlayerEntity,
        world: ServerWorld,
        currentArena: ArenaBuilder,
        baseX: Double,
        baseY: Double,
    ) {
        val npc = npcA ?: return
        val startDist = max(distance, 10)
        val endDist = 3.5
        val rushSpeed = 0.28 // ~5.6 blocks/sec (sprint-jump speed!)
        val totalTicks = ((startDist - endDist) / rushSpeed).toInt().coerceAtLeast(25)
        val loopLen = totalTicks + 30
        val t = scenarioTick % loopLen

        if (t == 0) {
            npc.moveTo(player, baseX, baseY, currentArena.originZ + 0.5 + startDist, 180f, 0f, true, emitServerStepSound = false)
            return
        }
        if (t > totalTicks) {
            return
        }

        val curDist = startDist - t * rushSpeed
        val curZ = currentArena.originZ + 0.5 + curDist
        val jumpPhase = t % 12
        val yOff = if (jumpPhase in 1..9) sin((jumpPhase / 10.0) * PI) * 1.2 else 0.0
        val onGround = yOff == 0.0

        npc.moveTo(player, baseX, baseY + yOff, curZ, 180f, 0f, onGround)

        // Occasionally place a wool block to mimic rush-bridging
        if (t % 9 == 0) {
            npc.swingArm(player)
            val pos = BlockPos(floor(baseX + 1.0).toInt(), floor(baseY).toInt(), floor(curZ).toInt())
            currentArena.placeTransientBlock(world, pos, Blocks.WOOL.defaultState())
            FakeNpc.sendServerRadiusSound(player, Blocks.WOOL.sounds.placeSound, pos.x + 0.5, pos.y + 0.5, pos.z + 0.5, 1.0f, 0.8f)
        } else if (t % 9 == 5) {
            val pos = BlockPos(floor(baseX + 1.0).toInt(), floor(baseY).toInt(), floor(curZ + 1.0).toInt())
            currentArena.breakTransientBlock(world, pos)
        }
    }

    private fun tickBedDefenseBreak(
        player: ServerPlayerEntity,
        world: ServerWorld,
        currentArena: ArenaBuilder,
        baseX: Double,
        baseY: Double,
        baseZ: Double,
    ) {
        val npc = npcA ?: return
        val bx = floor(baseX).toInt()
        val by = floor(baseY).toInt()
        val bz = floor(baseZ - 1.5).toInt()
        val pos = BlockPos(bx, by, bz)
        val cycle = scenarioTick % 100

        when (cycle) {
            5 -> {
                currentArena.placeTransientBlock(world, pos, Blocks.GLASS.defaultState())
            }
            20 -> {
                npc.swingArm(player)
                currentArena.breakTransientBlock(world, pos)
                FakeNpc.sendServerRadiusSound(player, "random.glass", bx + 0.5, by + 0.5, bz + 0.5, 1.0f, 1.0f)
            }
            30 -> {
                currentArena.placeTransientBlock(world, pos, Blocks.END_STONE.defaultState())
            }
            45 -> {
                npc.swingArm(player)
                currentArena.breakTransientBlock(world, pos)
                FakeNpc.sendServerRadiusSound(player, Blocks.END_STONE.sounds.breakSound, bx + 0.5, by + 0.5, bz + 0.5, 1.0f, 0.8f)
            }
            55 -> {
                currentArena.placeTransientBlock(world, pos, Blocks.PLANKS.defaultState())
            }
            70 -> {
                npc.swingArm(player)
                currentArena.breakTransientBlock(world, pos)
                FakeNpc.sendServerRadiusSound(player, Blocks.PLANKS.sounds.breakSound, bx + 0.5, by + 0.5, bz + 0.5, 1.0f, 0.8f)
            }
            82 -> {
                npc.swingArm(player)
                player.networkHandler.sendPacket(SoundEventS2CPacket("mob.enderdragon.growl", bx + 0.5, by + 1.0, bz + 0.5, 10.0f, 1.0f))
            }
        }
    }

    private fun tickProjectileFlyby(player: ServerPlayerEntity, world: ServerWorld, currentArena: ArenaBuilder) {
        val px = currentArena.originX + 0.5
        val py = currentArena.originY + 2.2
        val pz = currentArena.originZ + 0.5
        val span = max(distance, 36).toDouble()
        val cycle = scenarioTick % 260

        when {
            // 1. Arrow near-miss flyby (60 m/s passing 2 blocks to your right)
            cycle == 1 -> {
                spawnVisualEntity(player, ArrowEntity(world, px + 2.0, py, pz + span), 60)
            }
            cycle in 2..36 && activeProjectileId != 0 -> {
                val u = (cycle - 1) / 35.0
                val curZ = (pz + span) - u * (span * 1.9)
                moveVisualEntity(player, activeProjectileId, px + 2.0, py, curZ, false)
            }
            cycle == 37 -> removeVisualEntity(player)

            // 2. Fireball flyby (24 m/s passing 3 blocks to your left)
            cycle == 55 -> {
                val fb = ArrowEntity(world, px - 3.0, py + 0.5, pz + span)
                fb.velocityZ = -0.15
                spawnVisualEntity(player, fb, 63, data = 1)
            }
            cycle in 56..118 && activeProjectileId != 0 -> {
                val u = (cycle - 55) / 63.0
                val curZ = (pz + span) - u * (span * 1.8)
                moveVisualEntity(player, activeProjectileId, px - 3.0, py + 0.5, curZ, false)
                player.networkHandler.sendPacket(
                    ParticleS2CPacket(ParticleType.SMOKE_NORMAL, true, (px - 3.0).toFloat(), (py + 0.5).toFloat(), curZ.toFloat(), 0f, 0f, 0f, 0f, 2),
                )
            }
            cycle == 119 -> removeVisualEntity(player)

            // 3. Ender Pearl flyby arcing overhead right past you
            cycle == 135 -> {
                spawnVisualEntity(player, ArrowEntity(world, px + 2.2, py + 1.5, pz + span), 65)
            }
            cycle in 136..182 && activeProjectileId != 0 -> {
                val u = (cycle - 135) / 47.0
                val curZ = (pz + span) - u * (span * 1.8)
                val arcY = py + 1.0 + sin(u * PI) * 4.5
                moveVisualEntity(player, activeProjectileId, px + 2.2, arcY, curZ, false)
            }
            cycle == 183 -> {
                removeVisualEntity(player)
                val landZ = pz - span * 0.8
                player.networkHandler.sendPacket(SoundEventS2CPacket("mob.endermen.portal", px + 2.2, py, landZ, 10.0f, 1.0f))
            }

            // 4. Sky-dropped Primed TNT falling straight from Y+34 down past you
            cycle == 200 -> {
                spawnVisualEntity(player, PrimedTntEntity(world, px, currentArena.originY + 34.0, pz + 3.0, null), 50)
            }
            cycle in 201..232 && activeProjectileId != 0 -> {
                val t = (cycle - 200) / 32.0
                // Realistic gravity acceleration (y drops quadratically!)
                val curY = (currentArena.originY + 34.0) - (t * t) * 32.5
                moveVisualEntity(player, activeProjectileId, px, curY, pz + 3.0, false)
            }
            cycle == 233 -> {
                removeVisualEntity(player)
                triggerRealisticExplosion(player, px, currentArena.originY + 1.5, pz + 3.0)
            }
        }
    }

    private fun triggerRealisticExplosion(player: ServerPlayerEntity, x: Double, y: Double, z: Double) {
        val distSq = player.squaredDistanceTo(x, y, z)
        if (distSq <= 64.0 * 64.0) {
            // Match vanilla ServerWorld.explode: send both ExplosionS2CPacket (particles, empty block list)
            // and SoundEventS2CPacket("random.explode", volume=4.0f) within 64 blocks.
            val rand = ThreadLocalRandom.current()
            val pitch = (1.0f + (rand.nextFloat() - rand.nextFloat()) * 0.2f) * 0.7f
            player.networkHandler.sendPacket(SoundEventS2CPacket("random.explode", x, y, z, 4.0f, pitch))
            player.networkHandler.sendPacket(ExplosionS2CPacket(x, y, z, 4.0f, emptyList(), null))
        } else {
            // Beyond 64 blocks: vanilla doesn't send ExplosionS2CPacket — send huge explosion particle so SoundRange's DistantExplosionTracker is tested!
            player.networkHandler.sendPacket(
                ParticleS2CPacket(ParticleType.EXPLOSION_HUGE, true, x.toFloat(), y.toFloat(), z.toFloat(), 0f, 0f, 0f, 0f, 1),
            )
        }
    }

    private fun spawnVisualEntity(player: ServerPlayerEntity, entity: Entity, typeId: Int, data: Int = 0) {
        removeVisualEntity(player)
        entity.networkId = PROJ_ID
        activeProjectileId = PROJ_ID
        player.networkHandler.sendPacket(AddEntityS2CPacket(entity, typeId, data))
    }

    private fun moveVisualEntity(player: ServerPlayerEntity, id: Int, x: Double, y: Double, z: Double, onGround: Boolean) {
        player.networkHandler.sendPacket(
            EntityTeleportS2CPacket(
                id,
                floor(x * 32.0).toInt(),
                floor(y * 32.0).toInt(),
                floor(z * 32.0).toInt(),
                0,
                0,
                onGround,
            ),
        )
    }

    private fun removeVisualEntity(player: ServerPlayerEntity) {
        if (activeProjectileId != 0) {
            player.networkHandler.sendPacket(RemoveEntitiesS2CPacket(activeProjectileId))
            activeProjectileId = 0
        }
    }

    private fun despawnActors(player: ServerPlayerEntity) {
        npcA?.despawn(player)
        npcB?.despawn(player)
        npcA = null
        npcB = null
        removeVisualEntity(player)
    }

    private fun stopInternal(player: ServerPlayerEntity, world: ServerWorld, clearBlocks: Boolean) {
        despawnActors(player)
        if (clearBlocks) {
            arena?.clearAll(world)
        }
        active = false
        paused = false
        arena = null
    }

    private fun refreshHotbar(player: ServerPlayerEntity) {
        TesterItems.giveHotbarKit(player, wallEnabled, paused, distance)
    }

    private fun sendActionBar(player: ServerPlayerEntity) {
        val wallTag = if (wallEnabled) "§aON" else "§cOFF"
        val statusTag = if (paused) " §c[PAUSED]" else ""
        val text = "§b${scenario.displayName} §8| §eDist: §f${distance}b §8| §6${elevation.displayName} §8| §7Wall: $wallTag$statusTag"
        player.networkHandler.sendPacket(ChatMessageS2CPacket(LiteralText(text), 2.toByte()))
    }

    private fun sendChat(player: ServerPlayerEntity, msg: String) {
        player.sendMessage(LiteralText(msg))
    }
}

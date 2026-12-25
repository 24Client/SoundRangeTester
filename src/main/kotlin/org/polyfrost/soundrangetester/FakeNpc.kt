package org.polyfrost.soundrangetester

import com.mojang.authlib.GameProfile
import net.minecraft.block.Blocks
import net.minecraft.entity.living.player.PlayerEntity
import net.minecraft.item.ItemStack
import net.minecraft.network.packet.s2c.play.AddPlayerS2CPacket
import net.minecraft.network.packet.s2c.play.EntityAnimationS2CPacket
import net.minecraft.network.packet.s2c.play.EntityEquipmentS2CPacket
import net.minecraft.network.packet.s2c.play.EntityEventS2CPacket
import net.minecraft.network.packet.s2c.play.EntityHeadAnglesS2CPacket
import net.minecraft.network.packet.s2c.play.EntityTeleportS2CPacket
import net.minecraft.network.packet.s2c.play.PlayerInfoS2CPacket
import net.minecraft.network.packet.s2c.play.RemoveEntitiesS2CPacket
import net.minecraft.network.packet.s2c.play.SoundEventS2CPacket
import net.minecraft.server.entity.living.player.ServerPlayerEntity
import net.minecraft.text.LiteralText
import net.minecraft.util.math.BlockPos
import net.minecraft.world.World
import net.minecraft.world.WorldSettings
import org.polyfrost.soundrangetester.mixin.Accessor_PlayerInfoS2CPacket
import java.util.UUID
import java.util.concurrent.ThreadLocalRandom
import kotlin.math.floor
import kotlin.math.hypot

/**
 * Lightweight infinite-health virtual player actor sent over real multiplayer S2C packets
 * so the client sees a genuine RemoteClientPlayerEntity listed in the online player tab list.
 */
class FakeNpc(
    world: World,
    val entityId: Int,
    name: String,
    startX: Double,
    startY: Double,
    startZ: Double,
) {
    val profile = GameProfile(UUID.randomUUID(), name)
    private val carrier: PlayerEntity = object : PlayerEntity(world, profile) {
        override fun isSpectator(): Boolean = false
    }

    var x: Double = startX
        private set
    var y: Double = startY
        private set
    var z: Double = startZ
        private set
    var yaw: Float = 180f
        private set
    var pitch: Float = 0f
        private set
    var onGround: Boolean = true
        private set

    private var stepAccum = 0.0
    private var wasAirborne = false
    private var spawned = false

    init {
        carrier.networkId = entityId
        carrier.setPosition(startX, startY, startZ)
        carrier.yaw = yaw
        carrier.pitch = pitch
        carrier.onGround = true
    }

    fun spawn(viewer: ServerPlayerEntity, heldItem: ItemStack? = null) {
        if (spawned) despawn(viewer)

        // Add to client tab list so multiplayer player checks (like SoundRange's online player filter) pass
        val infoPacket = PlayerInfoS2CPacket()
        val acc = infoPacket as Accessor_PlayerInfoS2CPacket
        acc.`soundrangetester$setAction`(PlayerInfoS2CPacket.Action.ADD_PLAYER)
        acc.`soundrangetester$getEntries`().add(
            infoPacket.Entry(profile, 20, WorldSettings.GameMode.SURVIVAL, LiteralText(profile.name)),
        )
        viewer.networkHandler.sendPacket(infoPacket)

        syncCarrier()
        viewer.networkHandler.sendPacket(AddPlayerS2CPacket(carrier))
        viewer.networkHandler.sendPacket(EntityHeadAnglesS2CPacket(carrier, toAngleByte(yaw)))

        if (heldItem != null) {
            setHeldItem(viewer, heldItem)
        }
        spawned = true
    }

    fun setHeldItem(viewer: ServerPlayerEntity, item: ItemStack?) {
        viewer.networkHandler.sendPacket(EntityEquipmentS2CPacket(entityId, 0, item))
    }

    fun moveTo(
        viewer: ServerPlayerEntity,
        newX: Double,
        newY: Double,
        newZ: Double,
        newYaw: Float,
        newPitch: Float,
        newOnGround: Boolean,
        emitServerStepSound: Boolean = true,
    ) {
        val dx = newX - x
        val dz = newZ - z
        val horizDist = hypot(dx, dz)

        val landed = wasAirborne && newOnGround
        wasAirborne = !newOnGround

        x = newX
        y = newY
        z = newZ
        yaw = newYaw
        pitch = newPitch
        onGround = newOnGround
        syncCarrier()

        val tpPacket = EntityTeleportS2CPacket(
            entityId,
            floor(x * 32.0).toInt(),
            floor(y * 32.0).toInt(),
            floor(z * 32.0).toInt(),
            toAngleByte(yaw),
            toAngleByte(pitch),
            onGround,
        )
        viewer.networkHandler.sendPacket(tpPacket)
        viewer.networkHandler.sendPacket(EntityHeadAnglesS2CPacket(carrier, toAngleByte(yaw)))

        // Replicate vanilla/Hypixel 16-block server sound radius for footsteps:
        // <= 16 blocks: server sends step.* packet. > 16 blocks: server sends NOTHING (tests SoundRange synthesis!).
        if (emitServerStepSound && onGround) {
            var shouldStep = landed
            if (!shouldStep && horizDist > 0.01 && horizDist < 4.0) {
                stepAccum += horizDist
                if (stepAccum >= 1.67) {
                    stepAccum %= 1.67
                    shouldStep = true
                }
            } else if (landed) {
                stepAccum = 0.0
            }

            if (shouldStep) {
                val block = viewer.world.getBlockState(BlockPos(floor(x).toInt(), floor(y - 0.2).toInt(), floor(z).toInt())).block
                val soundName = if (block !== Blocks.AIR && block.sounds != null) block.sounds.stepSound else "step.cloth"
                val pitchJitter = 0.95f + ThreadLocalRandom.current().nextFloat() * 0.1f
                sendServerRadiusSound(viewer, soundName, x, y, z, 0.15f, pitchJitter)
            }
        }
    }

    fun swingArm(viewer: ServerPlayerEntity) {
        viewer.networkHandler.sendPacket(EntityAnimationS2CPacket(carrier, 0))
    }

    fun triggerHurt(viewer: ServerPlayerEntity) {
        // Real servers always send EntityEvent(2) within tracking range (~64b), but hurt sound only within 16b.
        viewer.networkHandler.sendPacket(EntityEventS2CPacket(carrier, 2.toByte()))
        val pitchJitter = 0.9f + ThreadLocalRandom.current().nextFloat() * 0.2f
        sendServerRadiusSound(viewer, "game.player.hurt", x, y + 0.9, z, 1.0f, pitchJitter)
    }

    fun despawn(viewer: ServerPlayerEntity) {
        if (!spawned) return
        viewer.networkHandler.sendPacket(RemoveEntitiesS2CPacket(entityId))

        val removeInfo = PlayerInfoS2CPacket()
        val acc = removeInfo as Accessor_PlayerInfoS2CPacket
        acc.`soundrangetester$setAction`(PlayerInfoS2CPacket.Action.REMOVE_PLAYER)
        acc.`soundrangetester$getEntries`().add(
            removeInfo.Entry(profile, 0, WorldSettings.GameMode.SURVIVAL, null),
        )
        viewer.networkHandler.sendPacket(removeInfo)
        spawned = false
    }

    private fun syncCarrier() {
        carrier.setPosition(x, y, z)
        carrier.yaw = yaw
        carrier.pitch = pitch
        carrier.onGround = onGround
    }

    companion object {
        private fun toAngleByte(degrees: Float): Byte = ((degrees * 256.0f / 360.0f).toInt() and 0xFF).toByte()

        /**
         * Sends SoundEventS2CPacket using vanilla Minecraft 1.8.9 server's exact broadcast radius rule:
         * radius = volume > 1.0 ? 16.0 * volume : 16.0.
         */
        @JvmStatic
        fun sendServerRadiusSound(
            viewer: ServerPlayerEntity,
            soundName: String,
            sx: Double,
            sy: Double,
            sz: Double,
            volume: Float,
            pitch: Float,
        ) {
            val radius = if (volume > 1.0f) 16.0 * volume else 16.0
            val distSq = viewer.squaredDistanceTo(sx, sy, sz)
            if (distSq <= radius * radius) {
                viewer.networkHandler.sendPacket(SoundEventS2CPacket(soundName, sx, sy, sz, volume, pitch))
            }
        }
    }
}

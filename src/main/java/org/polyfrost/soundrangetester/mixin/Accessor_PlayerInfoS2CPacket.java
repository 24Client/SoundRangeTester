package org.polyfrost.soundrangetester.mixin;

import net.minecraft.network.packet.s2c.play.PlayerInfoS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

@Mixin(PlayerInfoS2CPacket.class)
public interface Accessor_PlayerInfoS2CPacket {
    @Accessor("action")
    void soundrangetester$setAction(PlayerInfoS2CPacket.Action action);

    @Accessor("entries")
    List<PlayerInfoS2CPacket.Entry> soundrangetester$getEntries();
}

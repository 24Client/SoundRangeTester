package org.polyfrost.soundrangetester.mixin;

import net.minecraft.server.MinecraftServer;
import org.polyfrost.soundrangetester.SoundRangeTesterSession;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftServer.class)
public abstract class Mixin_MinecraftServer {
    @Inject(method = "tick", at = @At("TAIL"))
    private void soundrangetester$onServerTick(CallbackInfo ci) {
        SoundRangeTesterSession.onServerTick((MinecraftServer) (Object) this);
    }

    @Inject(method = "stop", at = @At("HEAD"))
    private void soundrangetester$onServerStop(CallbackInfo ci) {
        SoundRangeTesterSession.onServerStop();
    }
}

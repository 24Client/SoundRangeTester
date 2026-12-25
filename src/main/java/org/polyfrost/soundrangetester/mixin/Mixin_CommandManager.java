package org.polyfrost.soundrangetester.mixin;

import net.minecraft.server.command.handler.CommandManager;
import org.polyfrost.soundrangetester.TesterCommands;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CommandManager.class)
public abstract class Mixin_CommandManager {
    @Inject(method = "<init>", at = @At("TAIL"))
    private void soundrangetester$registerCommands(CallbackInfo ci) {
        TesterCommands.registerAll((CommandManager) (Object) this);
    }
}

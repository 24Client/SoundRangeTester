package org.polyfrost.soundrangetester.mixin;

import net.minecraft.inventory.menu.ChestMenu;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.c2s.play.InventoryMenuClickSlotC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerUseC2SPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.entity.living.player.ServerPlayerEntity;
import net.minecraft.server.network.handler.ServerPlayNetworkHandler;
import org.polyfrost.soundrangetester.SoundRangeTesterSession;
import org.polyfrost.soundrangetester.TesterGuiInventory;
import org.polyfrost.soundrangetester.TesterItems;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayNetworkHandler.class)
public abstract class Mixin_ServerPlayNetworkHandler {
    @Shadow
    @Final
    private MinecraftServer server;

    @Shadow
    public ServerPlayerEntity player;

    @Inject(
        method = "handlePlayerUse",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/network/PacketUtils;ensureOnSameThread(Lnet/minecraft/network/packet/Packet;Lnet/minecraft/network/handler/PacketHandler;Lnet/minecraft/util/BlockableEventLoop;)V",
            shift = At.Shift.AFTER
        ),
        cancellable = true
    )
    private void soundrangetester$onPlayerUse(PlayerUseC2SPacket packet, CallbackInfo ci) {
        if (!this.server.isSingleplayer()) {
            return;
        }
        ItemStack held = this.player.inventory.getSelectedItem();
        String action = TesterItems.INSTANCE.getAction(held);
        if (action != null) {
            SoundRangeTesterSession.handleHotbarAction(this.player, action);
            this.player.playerMenu.updateListeners();
            ci.cancel();
        }
    }

    @Inject(
        method = "handleInventoryMenuClickSlot",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/network/PacketUtils;ensureOnSameThread(Lnet/minecraft/network/packet/Packet;Lnet/minecraft/network/handler/PacketHandler;Lnet/minecraft/util/BlockableEventLoop;)V",
            shift = At.Shift.AFTER
        ),
        cancellable = true
    )
    private void soundrangetester$onMenuClickSlot(InventoryMenuClickSlotC2SPacket packet, CallbackInfo ci) {
        if (!this.server.isSingleplayer()) {
            return;
        }
        if (this.player.menu instanceof ChestMenu) {
            ChestMenu chestMenu = (ChestMenu) this.player.menu;
            if (chestMenu.getChest() instanceof TesterGuiInventory) {
                ci.cancel();
                TesterItems.INSTANCE.handleGuiClick(this.player, packet.getSlot());
                this.player.playerMenu.updateListeners();
            }
        }
    }
}

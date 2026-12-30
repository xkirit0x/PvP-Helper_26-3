package de.pvphelper.mixin;

import de.pvphelper.Config;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MultiPlayerGameMode.class)
public class DropMixin {
    @Inject(method = "dropItem", at = @At("HEAD"), cancellable = true)
    private void pvphelper$drop(LocalPlayer player, boolean all, CallbackInfo ci) {
        if (Config.isLocked(player.getInventory().getSelectedItem())) ci.cancel();
    }
}

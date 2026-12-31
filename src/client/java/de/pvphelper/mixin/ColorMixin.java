package de.pvphelper.mixin;

import de.pvphelper.ColorFilter;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public class ColorMixin {
    @Inject(method = "renderLevel", at = @At("TAIL"), require = 0)
    private void pvphelper$colors(CallbackInfo ci) {
        ColorFilter.apply(((GameRenderer) (Object) this).mainRenderTarget());
    }
}

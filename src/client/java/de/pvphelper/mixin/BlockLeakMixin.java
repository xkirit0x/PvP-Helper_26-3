package de.pvphelper.mixin;

import de.pvphelper.Config;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Drehung und Versatz von Blöcken hängen an der Position und können sie verraten. */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockLeakMixin {
    @Shadow
    public abstract Block getBlock();

    @Inject(method = "getSeed", at = @At("HEAD"), cancellable = true, require = 0)
    private void pvphelper$seed(CallbackInfoReturnable<Long> cir) {
        if (Config.INSTANCE.noRotation) cir.setReturnValue(42L);
    }

    @Inject(method = "getOffset", at = @At("HEAD"), cancellable = true, require = 0)
    private void pvphelper$offset(CallbackInfoReturnable<Vec3> cir) {
        if (!Config.INSTANCE.noOffset) return;
        // Bambus und Tropfsteine haben eine Hitbox, die zum Server passen muss
        String id = BuiltInRegistries.BLOCK.getKey(getBlock()).getPath();
        if (id.contains("bamboo") || id.contains("dripstone") || id.contains("spike")) return;
        cir.setReturnValue(Vec3.ZERO);
    }
}

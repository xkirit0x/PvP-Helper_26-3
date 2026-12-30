package de.pvphelper.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import de.pvphelper.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
public class ShieldMixin {
    @Inject(method = "submitArmWithItem", at = @At("HEAD"))
    private void pvphelper$push(PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState handState,
                                float frame, float xRot, InteractionHand hand, float attack, ItemStack stack,
                                float height, PoseStack pose, SubmitNodeCollector collector, int light,
                                CallbackInfo ci) {
        pose.pushPose();
        var player = Minecraft.getInstance().player;
        if (player == null || !stack.is(Items.SHIELD)) return;
        HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        float x = arm == HumanoidArm.RIGHT ? 0.56f : -0.56f;
        float size = Config.INSTANCE.shieldSize;
        pose.translate(x, -0.52f, -0.72f);
        pose.scale(size, size, size);
        pose.translate(-x, 0.52f, 0.72f);
    }

    @Inject(method = "submitArmWithItem", at = @At("RETURN"))
    private void pvphelper$pop(PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState handState,
                               float frame, float xRot, InteractionHand hand, float attack, ItemStack stack,
                               float height, PoseStack pose, SubmitNodeCollector collector, int light,
                               CallbackInfo ci) {
        pose.popPose();
    }
}

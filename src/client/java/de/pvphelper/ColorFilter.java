package de.pvphelper;

import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.resources.Identifier;
import org.joml.Vector4f;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Optional;

/** Sättigung, Kontrast, Helligkeit und Farbton für das Spielbild (nicht für das HUD). */
public class ColorFilter {
    private static RenderPipeline pipeline;
    private static RenderTarget temp;
    private static GpuBuffer settings, neutral;
    private static float[] uploaded;
    private static boolean broken;

    public static void apply(RenderTarget main) {
        Config c = Config.INSTANCE;
        boolean unchanged = c.saturation == 1f && c.contrast == 1f && c.brightness == 1f && c.hue == 0f;
        if (broken || !c.colors || unchanged || main == null) return;
        try {
            if (pipeline == null) {
                pipeline = RenderPipeline.builder()
                        .withLocation(Identifier.fromNamespaceAndPath("pvphelper", "pipeline/color"))
                        .withVertexShader(Identifier.withDefaultNamespace("core/screenquad"))
                        .withFragmentShader(Identifier.fromNamespaceAndPath("pvphelper", "post/color"))
                        .withBindGroupLayout(BindGroupLayout.builder().withUniform("InSampler", UniformType.COMBINED_IMAGE_SAMPLER)
                                .withUniform("ColorConfig", UniformType.UNIFORM_BUFFER).build())
                        .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
                        .withColorTargetState(ColorTargetState.DEFAULT)
                        .withDepthStencilState(Optional.empty())
                        .build();
                neutral = buffer(1f, 1f, 1f, 0f);
            }
            if (temp == null || temp.width != main.width || temp.height != main.height) {
                if (temp != null) temp.destroyBuffers();
                temp = new TextureTarget("pvphelper color", main.width, main.height,
                        main.getColorTexture().getFormat(), null);
            }
            float[] values = {c.saturation, c.contrast, c.brightness, (float) Math.toRadians(c.hue)};
            if (!java.util.Arrays.equals(values, uploaded)) {
                if (settings != null) settings.close();
                settings = buffer(values[0], values[1], values[2], values[3]);
                uploaded = values;
            }
            pass(main, temp, settings);
            pass(temp, main, neutral);
        } catch (Exception e) {
            broken = true;
            e.printStackTrace();
        }
    }

    private static GpuBuffer buffer(float a, float b, float c, float d) {
        ByteBuffer data = ByteBuffer.allocateDirect(16).order(ByteOrder.nativeOrder());
        data.putFloat(a).putFloat(b).putFloat(c).putFloat(d).flip();
        return RenderSystem.getDevice().createBuffer(() -> "pvphelper color", GpuBuffer.USAGE_UNIFORM, data);
    }

    private static void pass(RenderTarget from, RenderTarget to, GpuBuffer values) {
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder()
                .createRenderPass(() -> "pvphelper color", to.getColorTextureView(), Optional.empty())) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline));
            pass.setUniform("InSampler", from.getColorTextureView(),
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
            pass.setUniform("ColorConfig", values);
            pass.draw(3, 1, 0, 0);
        }
    }
}

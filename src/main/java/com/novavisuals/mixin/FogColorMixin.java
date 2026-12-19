package com.novavisuals.mixin;

import com.novavisuals.Feature;
import com.novavisuals.SkyGrade;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FogRenderer.class)
public class FogColorMixin {
    @Inject(method = "computeFogColor", at = @At("RETURN"))
    private void novavisuals$fogColor(CallbackInfoReturnable<Vector4f> cir) {
        float[] c = Feature.PINK_FOG.enabled ? new float[]{0.55f, 0.35f, 0.85f} : SkyGrade.fog();
        if (c != null) cir.getReturnValue().set(c[0], c[1], c[2], cir.getReturnValue().w);
    }
}

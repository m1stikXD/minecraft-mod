package com.novavisuals.mixin;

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
        float[] c = SkyGrade.fog();
        if (c != null) cir.getReturnValue().set(c[0], c[1], c[2], cir.getReturnValue().w);
    }
}

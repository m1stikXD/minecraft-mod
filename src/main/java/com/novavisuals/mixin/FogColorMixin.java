package com.novavisuals.mixin;

import com.novavisuals.Feature;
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
        if (Feature.PINK_FOG.enabled) {
            cir.getReturnValue().set(0.55f, 0.35f, 0.85f, cir.getReturnValue().w);
        }
    }
}

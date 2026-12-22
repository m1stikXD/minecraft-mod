package com.novavisuals.mixin;

import com.novavisuals.FreeLook;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Подменяет углы камеры на свободные, пока зажат Alt. */
@Mixin(Camera.class)
public abstract class FreeLookCameraMixin {
    @ModifyVariable(method = "setRotation", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
    private float novavisuals$yaw(float y) {
        return FreeLook.active ? FreeLook.yaw : y;
    }

    @ModifyVariable(method = "setRotation", at = @At("HEAD"), argsOnly = true, ordinal = 1, require = 0)
    private float novavisuals$pitch(float x) {
        return FreeLook.active ? FreeLook.pitch : x;
    }
}

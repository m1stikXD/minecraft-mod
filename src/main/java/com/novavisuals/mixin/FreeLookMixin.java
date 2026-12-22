package com.novavisuals.mixin;

import com.novavisuals.FreeLook;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Пока включён свободный обзор, мышь крутит камеру, а не игрока. require = 0: при несовпадении версии игра не падает. */
@Mixin(Entity.class)
public abstract class FreeLookMixin {
    @Inject(method = "turn", at = @At("HEAD"), cancellable = true, require = 0)
    private void novavisuals$freelook(double yRot, double xRot, CallbackInfo ci) {
        if (FreeLook.active && (Object) this == Minecraft.getInstance().player) {
            FreeLook.turn(yRot, xRot);
            ci.cancel();
        }
    }
}

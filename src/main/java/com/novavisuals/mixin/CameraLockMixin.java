package com.novavisuals.mixin;

import com.novavisuals.CameraLock;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Пока камера зафиксирована, движение мыши не поворачивает обзор. require = 0: при несовпадении версии игра не падает. */
@Mixin(MouseHandler.class)
public class CameraLockMixin {
    @Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true, require = 0)
    private void novavisuals$lock(CallbackInfo ci) {
        if (CameraLock.locked) ci.cancel();
    }
}

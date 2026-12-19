package com.novavisuals.mixin;

import com.novavisuals.Feature;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientLevel.ClientLevelData.class)
public class DayTimeMixin {
    @Inject(method = "getDayTime", at = @At("RETURN"), cancellable = true)
    private void novavisuals$alwaysDay(CallbackInfoReturnable<Long> cir) {
        if (Feature.ALWAYS_DAY.enabled) cir.setReturnValue(6000L);
        else if (Feature.ALWAYS_NIGHT.enabled) cir.setReturnValue(18000L);
    }
}

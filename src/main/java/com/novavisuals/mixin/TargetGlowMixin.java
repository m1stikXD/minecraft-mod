package com.novavisuals.mixin;

import com.novavisuals.Feature;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public class TargetGlowMixin {
    @Inject(method = "isCurrentlyGlowing", at = @At("RETURN"), cancellable = true)
    private void novavisuals$glowTarget(CallbackInfoReturnable<Boolean> cir) {
        if (!Feature.TARGET_GLOW.enabled || cir.getReturnValueZ()) return;
        Entity self = (Entity) (Object) this;
        if (!self.level().isClientSide() || !(self instanceof LivingEntity)) return;
        if (Minecraft.getInstance().hitResult instanceof EntityHitResult hit && hit.getEntity() == self) {
            cir.setReturnValue(true);
        }
    }
}

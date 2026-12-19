package com.novavisuals.mixin;

import com.novavisuals.Feature;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public class TargetGlowMixin {
    @Inject(method = "isCurrentlyGlowing", at = @At("RETURN"), cancellable = true)
    private void novavisuals$glowTarget(CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) return;
        Entity self = (Entity) (Object) this;
        if (!self.level().isClientSide()) return;
        Minecraft mc = Minecraft.getInstance();
        if (Feature.ITEM_GLOW.enabled && self instanceof ItemEntity && mc.player != null
                && mc.player.distanceToSqr(self) < 24 * 24 && mc.player.hasLineOfSight(self)) {
            cir.setReturnValue(true);
            return;
        }
        if (Feature.TARGET_GLOW.enabled && self instanceof LivingEntity
                && mc.hitResult instanceof EntityHitResult hit && hit.getEntity() == self) {
            cir.setReturnValue(true);
        }
    }
}

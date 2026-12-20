package com.novavisuals.mixin;

import com.novavisuals.Feature;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderDispatcher.class)
public class EntityRenderDispatcherMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private <E extends Entity> void novavisuals$cull(E entity, Frustum frustum, double camX, double camY,
                                                      double camZ, CallbackInfoReturnable<Boolean> cir) {
        double dx = entity.getX() - camX, dy = entity.getY() - camY, dz = entity.getZ() - camZ;
        double d2 = dx * dx + dy * dy + dz * dz;
        if (Feature.OPT_CRYSTALS.enabled && entity instanceof EndCrystal && d2 > 32 * 32) {
            cir.setReturnValue(false);
        } else if (Feature.OPT_FAR_ITEMS.enabled && (entity instanceof ItemEntity || entity instanceof ExperienceOrb)
                && d2 > 24 * 24) {
            cir.setReturnValue(false);
        }
    }
}

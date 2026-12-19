package com.novavisuals.mixin;

import com.novavisuals.Feature;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SoundManager.class)
public class SoundManagerMixin {
    @Inject(method = "play", at = @At("HEAD"), cancellable = true)
    private void novavisuals$muteVanillaHits(SoundInstance sound,
                                              CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
        if (Feature.MUTE_VANILLA_HITS.enabled && sound.getIdentifier().getPath().startsWith("entity.player.attack.")) {
            cir.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
        }
    }
}

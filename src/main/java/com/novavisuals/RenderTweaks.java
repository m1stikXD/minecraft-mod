package com.novavisuals;

import net.minecraft.client.Minecraft;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

/** Рендер и камера: каждая настройка запоминает прежнее значение и возвращает его при выключении. */
public final class RenderTweaks {
    private static boolean addedNight, bobSaved, fovSaved, bobOrig;
    private static double fovOrig;

    public static void tick(Minecraft mc) {
        if (mc.player == null || mc.options == null) return;

        // яркость: локальный эффект ночного зрения (на сервер не отправляется)
        if (Feature.FULLBRIGHT.enabled) {
            if (!mc.player.hasEffect(MobEffects.NIGHT_VISION)) {
                mc.player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, MobEffectInstance.INFINITE_DURATION,
                        0, false, false, false));
                addedNight = true;
            }
        } else if (addedNight) {
            mc.player.removeEffect(MobEffects.NIGHT_VISION);
            addedNight = false;
        }

        var bob = mc.options.bobView();
        if (Feature.NO_BOB.enabled) {
            if (!bobSaved) {
                bobOrig = bob.get();
                bobSaved = true;
            }
            if (bob.get()) bob.set(false);
        } else if (bobSaved) {
            bob.set(bobOrig);
            bobSaved = false;
        }

        var fx = mc.options.fovEffectScale();
        if (Feature.NO_FOV_FX.enabled) {
            if (!fovSaved) {
                fovOrig = fx.get();
                fovSaved = true;
            }
            if (fx.get() != 0.0) fx.set(0.0);
        } else if (fovSaved) {
            fx.set(fovOrig);
            fovSaved = false;
        }
    }
}

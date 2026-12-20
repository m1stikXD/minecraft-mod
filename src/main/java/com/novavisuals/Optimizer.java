package com.novavisuals;

import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.server.level.ParticleStatus;

/** Включает «лёгкие» настройки игры и возвращает прежние при выключении. */
public final class Optimizer {
    private static final class Saved<T> {
        boolean applied;
        T original;

        void update(boolean on, OptionInstance<T> option, T value) {
            if (on) {
                if (!applied) {
                    original = option.get();
                    applied = true;
                }
                if (!value.equals(option.get())) option.set(value);
            } else if (applied) {
                option.set(original);
                applied = false;
            }
        }
    }

    private static final Saved<ParticleStatus> PARTICLES = new Saved<>();
    private static final Saved<Boolean> SHADOWS = new Saved<>();
    private static final Saved<CloudStatus> CLOUDS = new Saved<>();

    public static void tick(Minecraft mc) {
        PARTICLES.update(Feature.OPT_PARTICLES.enabled, mc.options.particles(), ParticleStatus.MINIMAL);
        SHADOWS.update(Feature.OPT_SHADOWS.enabled, mc.options.entityShadows(), Boolean.FALSE);
        CLOUDS.update(Feature.OPT_CLOUDS.enabled, mc.options.cloudStatus(), CloudStatus.OFF);
    }
}

package com.novavisuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;

import java.util.concurrent.ThreadLocalRandom;

/** Эффекты убийства. Всё рисуется только на экране игрока, на сервер ничего не отправляется. */
public final class KillEffects {
    public static boolean anyEnabled() {
        return Feature.KILL_SOUL.enabled || Feature.KILL_LIGHTNING.enabled || Feature.KILL_FIREWORK.enabled
                || Feature.KILL_TOTEM.enabled || Feature.KILL_PORTAL.enabled || Feature.KILL_CONFETTI.enabled;
    }

    public static void onKill(Minecraft mc, LivingEntity t) {
        ClientLevel level = mc.level;
        if (level == null) return;
        double x = t.getX(), y = t.getY() + t.getBbHeight() / 2, z = t.getZ();
        ThreadLocalRandom r = ThreadLocalRandom.current();

        if (Feature.KILL_SOUL.enabled) {
            for (int i = 0; i < 24; i++) {
                level.addParticle(i % 3 == 0 ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.SOUL,
                        x + r.nextDouble(-0.4, 0.4), y - 0.4 + r.nextDouble(0.6), z + r.nextDouble(-0.4, 0.4),
                        r.nextDouble(-0.02, 0.02), 0.07 + r.nextDouble(0.05), r.nextDouble(-0.02, 0.02));
            }
        }
        if (Feature.KILL_LIGHTNING.enabled) {
            LightningBolt bolt = new LightningBolt(EntityType.LIGHTNING_BOLT, level);
            bolt.setPos(x, t.getY(), z);
            bolt.setVisualOnly(true);
            level.addEntity(bolt);
        }
        if (Feature.KILL_FIREWORK.enabled) {
            for (int i = 0; i < 70; i++) {
                double[] d = sphere(r);
                level.addParticle(ParticleTypes.FIREWORK, x, y, z, d[0] * 0.3, d[1] * 0.3, d[2] * 0.3);
            }
            sound(level, SoundEvents.FIREWORK_ROCKET_BLAST, x, y, z);
        }
        if (Feature.KILL_TOTEM.enabled) {
            for (int i = 0; i < 45; i++) {
                level.addParticle(ParticleTypes.TOTEM_OF_UNDYING, x, y, z,
                        r.nextDouble(-0.5, 0.5), r.nextDouble(-0.1, 0.7), r.nextDouble(-0.5, 0.5));
            }
            sound(level, SoundEvents.TOTEM_USE, x, y, z);
        }
        if (Feature.KILL_PORTAL.enabled) {
            for (int i = 0; i < 60; i++) {
                level.addParticle(ParticleTypes.PORTAL, x + r.nextDouble(-0.3, 0.3), y + r.nextDouble(-0.5, 0.5),
                        z + r.nextDouble(-0.3, 0.3), r.nextDouble(-1, 1), r.nextDouble(-1, 1), r.nextDouble(-1, 1));
            }
            sound(level, SoundEvents.ENDERMAN_TELEPORT, x, y, z);
        }
        if (Feature.KILL_CONFETTI.enabled) {
            for (int i = 0; i < 70; i++) {
                int color = java.awt.Color.HSBtoRGB(r.nextFloat(), 0.85f, 1f) & 0xFFFFFF;
                double[] d = sphere(r);
                level.addParticle(new DustParticleOptions(color, 1.2f), x, y, z,
                        d[0] * 0.25, d[1] * 0.25 + 0.1, d[2] * 0.25);
            }
        }
    }

    private static double[] sphere(ThreadLocalRandom r) {
        double a = r.nextDouble(Math.PI * 2), c = r.nextDouble(-1, 1), s = Math.sqrt(1 - c * c);
        return new double[]{Math.cos(a) * s, c, Math.sin(a) * s};
    }

    private static void sound(ClientLevel level, SoundEvent e, double x, double y, double z) {
        level.playLocalSound(x, y, z, e, SoundSource.PLAYERS, 1.0f, 1.0f, false);
    }
}

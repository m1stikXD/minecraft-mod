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

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** Эффекты убийства. Всё рисуется только на экране игрока, на сервер ничего не отправляется. */
public final class KillEffects {
    /** Многокадровые анимации: тип 0 спираль, 1 кольца, 2 метеор, 3 нимб. */
    private static final class Anim {
        final int type, duration;
        final double x, y, z, height;
        double dx, dz, rx, rz; // направление от жертвы к игроку и «право» относительно него
        int age;

        Anim(int type, int duration, LivingEntity t) {
            this.type = type;
            this.duration = duration;
            this.x = t.getX();
            this.y = t.getY();
            this.z = t.getZ();
            this.height = t.getBbHeight();
            var p = Minecraft.getInstance().player;
            if (p != null) {
                double ddx = p.getX() - x, ddz = p.getZ() - z, len = Math.max(1e-4, Math.hypot(ddx, ddz));
                dx = ddx / len;
                dz = ddz / len;
            } else {
                dx = 0;
                dz = 1;
            }
            rx = -dz;
            rz = dx;
        }
    }

    private static final List<Anim> ANIMS = new ArrayList<>();

    public static void tick(Minecraft mc) {
        ClientLevel level = mc.level;
        if (level == null) {
            ANIMS.clear();
            return;
        }
        Iterator<Anim> it = ANIMS.iterator();
        while (it.hasNext()) {
            Anim a = it.next();
            a.age++;
            switch (a.type) {
                case 0 -> { // спираль
                    for (int strand = 0; strand < 2; strand++) {
                        for (int k = 0; k < 3; k++) {
                            double ang = (a.age - k * 0.35) * 0.45 + strand * Math.PI;
                            double r = 0.9 - a.age * 0.015;
                            level.addAlwaysVisibleParticle(ParticleTypes.END_ROD, a.x + Math.cos(ang) * r,
                                    a.y + (a.age - k * 0.35) * 0.09, a.z + Math.sin(ang) * r, 0, 0.01, 0);
                        }
                    }
                }
                case 1 -> { // кольца
                    for (int start = 0; start <= 16; start += 8) {
                        int n = a.age - start;
                        if (n < 0 || n >= 14) continue;
                        double r = 0.3 + n * 0.18;
                        for (int i = 0; i < 28; i++) {
                            double ang = Math.PI * 2 * i / 28;
                            level.addAlwaysVisibleParticle(ParticleTypes.ELECTRIC_SPARK, a.x + Math.cos(ang) * r, a.y + 0.1,
                                    a.z + Math.sin(ang) * r, 0, 0.02, 0);
                        }
                    }
                }
                case 2 -> { // метеор
                    if (a.age <= 9) {
                        double py = a.y + 10 - a.age * (10.0 / 9);
                        for (int i = 0; i < 6; i++) {
                            level.addAlwaysVisibleParticle(i % 2 == 0 ? ParticleTypes.FLAME : ParticleTypes.LARGE_SMOKE,
                                    a.x + (Math.random() - 0.5) * 0.5, py + i * 0.25,
                                    a.z + (Math.random() - 0.5) * 0.5, 0, 0.05, 0);
                        }
                    }
                    if (a.age == 9) {
                        level.addAlwaysVisibleParticle(ParticleTypes.EXPLOSION_EMITTER, a.x, a.y + 0.5, a.z, 0, 0, 0);
                        level.playLocalSound(a.x, a.y, a.z, SoundEvents.GENERIC_EXPLODE.value(),
                                SoundSource.PLAYERS, 1.0f, 1.0f, false);
                    }
                }
                case 3 -> { // нимб
                    double cy = a.y + a.height + 0.35 + Math.sin(a.age * 0.15) * 0.06 + a.age * 0.008;
                    for (int k = 0; k < 6; k++) {
                        double ang = a.age * 0.35 + k * Math.PI * 2 / 6;
                        level.addAlwaysVisibleParticle(new DustParticleOptions(0xFFD700, 1.0f),
                                a.x + Math.cos(ang) * 0.4, cy, a.z + Math.sin(ang) * 0.4, 0, 0, 0);
                    }
                }
                case 4 -> { // крылья
                    if (a.age % 2 == 0) {
                        double flap = 0.75 + 0.25 * Math.sin(a.age * 0.45);
                        for (int side = -1; side <= 1; side += 2) {
                            for (int i = 0; i <= 9; i++) {
                                double u = i / 9.0;
                                double lat = side * (0.25 + u * 1.2 * flap);
                                double up = a.height * 0.55 + Math.sin(u * Math.PI) * 0.75 - u * 0.35;
                                level.addAlwaysVisibleParticle(ParticleTypes.END_ROD,
                                        a.x + a.rx * lat - a.dx * 0.3, a.y + up, a.z + a.rz * lat - a.dz * 0.3, 0, 0, 0);
                            }
                        }
                    }
                }
                case 5 -> { // торнадо
                    for (int k = 0; k < 7; k++) {
                        double ang = a.age * 0.7 + k * 0.9;
                        double r = 0.25 + k * 0.16 * Math.min(1, a.age / 8.0);
                        level.addAlwaysVisibleParticle(ParticleTypes.CLOUD, a.x + Math.cos(ang) * r,
                                a.y + k * 0.35 + a.age * 0.03, a.z + Math.sin(ang) * r, 0, 0.02, 0);
                    }
                }
                case 7 -> { // сакура
                    for (int k = 0; k < 3; k++) {
                        level.addAlwaysVisibleParticle(ParticleTypes.CHERRY_LEAVES,
                                a.x + (Math.random() - 0.5) * 3, a.y + 2.5 + Math.random() * 1.2,
                                a.z + (Math.random() - 0.5) * 3, 0, -0.02, 0);
                    }
                }
                default -> {
                }
            }
            if (a.age >= a.duration) it.remove();
        }
    }

    public static boolean anyEnabled() {
        return Feature.KILL_NOTICE.enabled || Feature.KILL_SOUL.enabled || Feature.KILL_LIGHTNING.enabled || Feature.KILL_FIREWORK.enabled
                || Feature.KILL_SPIRAL.enabled || Feature.KILL_RINGS.enabled
                || Feature.KILL_WINGS.enabled || Feature.KILL_TORNADO.enabled || Feature.KILL_HEARTS.enabled
                || Feature.KILL_SAKURA.enabled
                || Feature.KILL_METEOR.enabled || Feature.KILL_NIMBUS.enabled || Feature.KILL_TOTEM.enabled || Feature.KILL_PORTAL.enabled || Feature.KILL_CONFETTI.enabled;
    }

    public static void onKill(Minecraft mc, LivingEntity t) {
        ClientLevel level = mc.level;
        if (level == null) return;
        if (Feature.KILL_NOTICE.enabled && mc.player != null) {
            mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal(
                    "§a[Nova] убийство засчитано: " + t.getName().getString()), false);
        }
        double x = t.getX(), y = t.getY() + t.getBbHeight() / 2, z = t.getZ();
        ThreadLocalRandom r = ThreadLocalRandom.current();

        if (Feature.KILL_SPIRAL.enabled) ANIMS.add(new Anim(0, 24, t));
        if (Feature.KILL_RINGS.enabled) ANIMS.add(new Anim(1, 32, t));
        if (Feature.KILL_METEOR.enabled) ANIMS.add(new Anim(2, 10, t));
        if (Feature.KILL_NIMBUS.enabled) ANIMS.add(new Anim(3, 60, t));
        if (Feature.KILL_WINGS.enabled) ANIMS.add(new Anim(4, 36, t));
        if (Feature.KILL_TORNADO.enabled) ANIMS.add(new Anim(5, 40, t));
        if (Feature.KILL_SAKURA.enabled) ANIMS.add(new Anim(7, 60, t));
        if (Feature.KILL_HEARTS.enabled) {
            for (int i = 0; i < 18; i++) {
                level.addAlwaysVisibleParticle(ParticleTypes.HEART, x + r.nextDouble(-0.5, 0.5),
                        y + r.nextDouble(-0.3, 0.6), z + r.nextDouble(-0.5, 0.5),
                        r.nextDouble(-0.05, 0.05), 0.08 + r.nextDouble(0.06), r.nextDouble(-0.05, 0.05));
            }
        }
        if (Feature.KILL_SOUL.enabled) {
            for (int i = 0; i < 24; i++) {
                level.addAlwaysVisibleParticle(i % 3 == 0 ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.SOUL,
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
                level.addAlwaysVisibleParticle(ParticleTypes.FIREWORK, x, y, z, d[0] * 0.3, d[1] * 0.3, d[2] * 0.3);
            }
            sound(level, SoundEvents.FIREWORK_ROCKET_BLAST, x, y, z);
        }
        if (Feature.KILL_TOTEM.enabled) {
            for (int i = 0; i < 45; i++) {
                level.addAlwaysVisibleParticle(ParticleTypes.TOTEM_OF_UNDYING, x, y, z,
                        r.nextDouble(-0.5, 0.5), r.nextDouble(-0.1, 0.7), r.nextDouble(-0.5, 0.5));
            }
            sound(level, SoundEvents.TOTEM_USE, x, y, z);
        }
        if (Feature.KILL_PORTAL.enabled) {
            for (int i = 0; i < 60; i++) {
                level.addAlwaysVisibleParticle(ParticleTypes.PORTAL, x + r.nextDouble(-0.3, 0.3), y + r.nextDouble(-0.5, 0.5),
                        z + r.nextDouble(-0.3, 0.3), r.nextDouble(-1, 1), r.nextDouble(-1, 1), r.nextDouble(-1, 1));
            }
            sound(level, SoundEvents.ENDERMAN_TELEPORT, x, y, z);
        }
        if (Feature.KILL_CONFETTI.enabled) {
            for (int i = 0; i < 70; i++) {
                int color = java.awt.Color.HSBtoRGB(r.nextFloat(), 0.85f, 1f) & 0xFFFFFF;
                double[] d = sphere(r);
                level.addAlwaysVisibleParticle(new DustParticleOptions(color, 1.2f), x, y, z,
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

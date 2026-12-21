package com.novavisuals;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;

import java.util.Properties;

/** Эмоции: красивые частицы вокруг игрока, которые следуют за ним при движении. Только визуальный эффект у тебя на экране. */
public final class Emotes {
    public enum Emote {
        HEARTS("Сердечки", ParticleTypes.HEART, 0),
        NOTES("Ноты", ParticleTypes.NOTE, 0),
        JOY("Радость", ParticleTypes.HAPPY_VILLAGER, 1),
        STARS("Звёзды", ParticleTypes.END_ROD, 2),
        SNOW("Снежинки", ParticleTypes.SNOWFLAKE, 1),
        FIRE("Огоньки", ParticleTypes.FLAME, 2),
        SPARKS("Искры", ParticleTypes.ELECTRIC_SPARK, 0),
        CLOUDS("Облачка", ParticleTypes.CLOUD, 1);

        public final String title;
        final ParticleOptions particle;
        final int pattern; // 0 — взлёт вокруг тела, 1 — падает сверху, 2 — кольцо над головой

        Emote(String title, ParticleOptions particle, int pattern) {
            this.title = title;
            this.particle = particle;
            this.pattern = pattern;
        }
    }

    public static int selected = 0;
    private static Emote active;
    private static int left;
    private static int age;

    public static Emote selectedEmote() {
        return Emote.values()[Math.floorMod(selected, Emote.values().length)];
    }

    public static void cycle(int d) {
        selected = Math.floorMod(selected + d, Emote.values().length);
    }

    public static void play(Emote e) {
        active = e;
        left = 70;
        age = 0;
    }

    public static void tick(Minecraft mc) {
        if (active == null || mc.player == null || mc.level == null) {
            active = null;
            return;
        }
        if (--left <= 0) {
            active = null;
            return;
        }
        age++;
        var p = mc.player;
        double x = p.getX(), y = p.getY(), z = p.getZ(), h = p.getBbHeight();
        var r = mc.level.random;
        for (int i = 0; i < 2; i++) {
            switch (active.pattern) {
                case 0 -> mc.level.addAlwaysVisibleParticle(active.particle,
                        x + r.nextDouble() * 1.2 - 0.6, y + 0.4 + r.nextDouble() * h * 0.7, z + r.nextDouble() * 1.2 - 0.6,
                        0, 0.06, 0);
                case 1 -> mc.level.addAlwaysVisibleParticle(active.particle,
                        x + r.nextDouble() * 1.6 - 0.8, y + h + 0.6, z + r.nextDouble() * 1.6 - 0.8,
                        0, -0.03, 0);
                default -> {
                    double a = age * 0.45 + i * Math.PI;
                    mc.level.addAlwaysVisibleParticle(active.particle,
                            x + Math.cos(a) * 0.7, y + h + 0.35, z + Math.sin(a) * 0.7, 0, 0.01, 0);
                }
            }
        }
    }

    public static void load(Properties p) {
        try {
            selected = Integer.parseInt(p.getProperty("EMOTE", "0"));
        } catch (NumberFormatException ignored) {
        }
    }

    public static void save(Properties p) {
        p.setProperty("EMOTE", String.valueOf(selected));
    }
}

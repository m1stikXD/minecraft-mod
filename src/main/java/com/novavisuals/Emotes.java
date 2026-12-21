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
        CLOUDS("Облачка", ParticleTypes.CLOUD, 1),
        DANCE("Танец", 1, 140, ParticleTypes.NOTE, 0),
        WAVE("Помахать рукой", 2, 80, null, 0),
        CHEER("Ура!", 3, 90, ParticleTypes.HAPPY_VILLAGER, 0),
        CLAP("Аплодисменты", 4, 90, null, 0),
        BOW("Поклон", 5, 60, null, 0),
        DISCO("Диско", 6, 140, ParticleTypes.END_ROD, 2);

        public final String title;
        final ParticleOptions particle;
        final int pattern; // 0 — взлёт вокруг тела, 1 — падает сверху, 2 — кольцо над головой
        public final int pose;    // 0 — только частицы, >0 — настоящая анимация модели игрока
        final int duration;

        Emote(String title, ParticleOptions particle, int pattern) {
            this(title, 0, 70, particle, pattern);
        }

        Emote(String title, int pose, int duration, ParticleOptions particle, int pattern) {
            this.title = title;
            this.pose = pose;
            this.duration = duration;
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

    private static int total;
    private static float startAge = Float.NaN;
    private static net.minecraft.client.CameraType prevCam;

    public static Emote active() {
        return active;
    }

    /** Сила анимации 0..1 (плавное появление и затухание). */
    public static float weight() {
        if (active == null || active.pose == 0) return 0;
        return Math.min(1f, Math.min(age / 6f, left / 6f));
    }

    /** Время анимации в тиках, отсчитывается от первого кадра модели. */
    public static float time(float ageInTicks) {
        if (Float.isNaN(startAge)) startAge = ageInTicks;
        return ageInTicks - startAge;
    }

    public static void play(Emote e) {
        active = e;
        left = e.duration;
        total = e.duration;
        age = 0;
        startAge = Float.NaN;
        if (e.pose > 0) {
            var mc = Minecraft.getInstance();
            if (mc.options.getCameraType() == net.minecraft.client.CameraType.FIRST_PERSON) {
                prevCam = net.minecraft.client.CameraType.FIRST_PERSON;
                mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
            }
        }
    }

    private static void restoreCamera(Minecraft mc) {
        if (prevCam != null) {
            if (mc.options.getCameraType() == net.minecraft.client.CameraType.THIRD_PERSON_FRONT) {
                mc.options.setCameraType(prevCam);
            }
            prevCam = null;
        }
    }

    public static void tick(Minecraft mc) {
        if (active == null || mc.player == null || mc.level == null) {
            active = null;
            restoreCamera(mc);
            return;
        }
        if (--left <= 0) {
            active = null;
            restoreCamera(mc);
            return;
        }
        age++;
        if (active.particle == null || (active.pose > 0 && age % 3 != 0)) return;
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

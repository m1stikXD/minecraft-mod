package com.novavisuals;

import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.stream.Stream;

/** Эмоция, собранная в редакторе: набор поз (кадров), между которыми модель плавно переходит. Поворот в градусах. */
public final class CustomEmote {
    public static final String[] PARTS = {"Голова", "Тело", "Правая рука", "Левая рука", "Правая нога", "Левая нога"};

    public String name;
    public int speed = 12;   // тиков на переход между кадрами
    public int repeat = 3;   // сколько раз проиграть цикл кадров
    public final List<float[]> frames = new ArrayList<>(); // 6 частей * 3 оси (x, y, z)

    public CustomEmote(String name) {
        this.name = name;
        frames.add(new float[18]);
    }

    public int duration() {
        return Math.max(10, frames.size() * speed * repeat);
    }

    /** Поза в радианах для момента t (в тиках). Кадры идут по кругу, переход сглажен. */
    public float[] pose(float t) {
        int n = frames.size();
        float pos = (t / speed) % n;
        int a = (int) Math.floor(pos);
        float f = pos - a;
        f = f * f * (3 - 2 * f);
        float[] p = frames.get(a % n), q = frames.get((a + 1) % n);
        float[] out = new float[18];
        for (int i = 0; i < 18; i++) out[i] = (float) Math.toRadians(p[i] + (q[i] - p[i]) * f);
        return out;
    }

    public static Path dir() {
        Path p = Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve("novavisuals").resolve("emotes");
        try {
            Files.createDirectories(p);
        } catch (IOException ignored) {
        }
        return p;
    }

    public static List<CustomEmote> loadAll() {
        List<CustomEmote> out = new ArrayList<>();
        try (Stream<Path> s = Files.list(dir())) {
            s.filter(p -> p.getFileName().toString().endsWith(".properties")).sorted().forEach(p -> {
                CustomEmote e = load(p);
                if (e != null) out.add(e);
            });
        } catch (IOException ignored) {
        }
        return out;
    }

    private static CustomEmote load(Path p) {
        try (Reader r = Files.newBufferedReader(p)) {
            Properties pr = new Properties();
            pr.load(r);
            String fn = p.getFileName().toString();
            CustomEmote e = new CustomEmote(pr.getProperty("name", fn.substring(0, fn.length() - 11)));
            e.speed = Math.max(2, Math.min(60, Integer.parseInt(pr.getProperty("speed", "12"))));
            e.repeat = Math.max(1, Math.min(20, Integer.parseInt(pr.getProperty("repeat", "3"))));
            int n = Math.max(1, Math.min(32, Integer.parseInt(pr.getProperty("frames", "1"))));
            e.frames.clear();
            for (int i = 0; i < n; i++) {
                float[] f = new float[18];
                String[] v = pr.getProperty("f" + i, "").split(",");
                for (int k = 0; k < 18 && k < v.length; k++) f[k] = Float.parseFloat(v[k].trim());
                e.frames.add(f);
            }
            return e;
        } catch (Exception ex) {
            return null;
        }
    }

    public static String fileName(String name) {
        return name.replaceAll("[^\\p{L}\\p{N} _-]", "_").trim();
    }

    public void save() {
        Properties pr = new Properties();
        pr.setProperty("name", name);
        pr.setProperty("speed", String.valueOf(speed));
        pr.setProperty("repeat", String.valueOf(repeat));
        pr.setProperty("frames", String.valueOf(frames.size()));
        for (int i = 0; i < frames.size(); i++) {
            StringBuilder sb = new StringBuilder();
            for (float v : frames.get(i)) sb.append(Math.round(v)).append(',');
            pr.setProperty("f" + i, sb.toString());
        }
        try (Writer w = Files.newBufferedWriter(dir().resolve(fileName(name) + ".properties"))) {
            pr.store(w, "Nova Visuals emote");
        } catch (IOException ignored) {
        }
    }

    public void delete() {
        try {
            Files.deleteIfExists(dir().resolve(fileName(name) + ".properties"));
        } catch (IOException ignored) {
        }
    }
}

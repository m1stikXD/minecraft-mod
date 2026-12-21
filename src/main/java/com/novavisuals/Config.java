package com.novavisuals;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public final class Config {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("novavisuals.properties");

    public static void load() {
        if (!Files.exists(FILE)) return;
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(FILE)) {
            p.load(r);
        } catch (IOException e) {
            return;
        }
        apply(p);
    }

    /** Применяет набор настроек (из файла или профиля). */
    public static void apply(Properties p) {
        for (Feature f : Feature.values()) {
            f.enabled = Boolean.parseBoolean(p.getProperty(f.name(), String.valueOf(f.enabled)));
        }
        HudLayout.load(p);
        Theme.load(p);
        SoundSettings.load(p);
        try {
            SkyGrade.setIndex(Integer.parseInt(p.getProperty("SKY_INDEX", String.valueOf(SkyGrade.colorIndex))));
        } catch (NumberFormatException ignored) {
        }
    }

    /** Текущие настройки одним набором. */
    public static Properties snapshot() {
        Properties p = new Properties();
        for (Feature f : Feature.values()) p.setProperty(f.name(), String.valueOf(f.enabled));
        HudLayout.save(p);
        Theme.save(p);
        SoundSettings.save(p);
        p.setProperty("SKY_INDEX", String.valueOf(SkyGrade.colorIndex));
        return p;
    }

    public static void save() {
        try (Writer w = Files.newBufferedWriter(FILE)) {
            snapshot().store(w, "Nova Visuals");
        } catch (IOException ignored) {
        }
    }
}

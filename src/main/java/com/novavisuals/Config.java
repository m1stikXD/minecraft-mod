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
        for (Feature f : Feature.values()) {
            f.enabled = Boolean.parseBoolean(p.getProperty(f.name(), String.valueOf(f.enabled)));
        }
        HudLayout.load(p);
        SoundSettings.load(p);
        try {
            SkyGrade.setIndex(Integer.parseInt(p.getProperty("SKY_INDEX", "0")));
        } catch (NumberFormatException ignored) {
        }
    }

    public static void save() {
        Properties p = new Properties();
        for (Feature f : Feature.values()) p.setProperty(f.name(), String.valueOf(f.enabled));
        HudLayout.save(p);
        SoundSettings.save(p);
        p.setProperty("SKY_INDEX", String.valueOf(SkyGrade.colorIndex));
        try (Writer w = Files.newBufferedWriter(FILE)) {
            p.store(w, "Nova Visuals");
        } catch (IOException ignored) {
        }
    }
}

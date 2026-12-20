package com.novavisuals;

import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.repository.PackRepository;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Свои звуки: .ogg кладутся в папку config/novavisuals/sounds. Кнопка «Применить» копирует их
 * в ресурспак resourcepacks/NovaSounds, включает его и перезагружает ресурсы.
 */
public final class CustomSounds {
    public static final String PACK = "NovaSounds";
    private static final List<String> NAMES = new ArrayList<>();
    private static final List<Path> FILES = new ArrayList<>();
    private static boolean scanned;

    public static Path folder() {
        Path p = Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve("novavisuals").resolve("sounds");
        try {
            Files.createDirectories(p);
        } catch (IOException ignored) {
        }
        return p;
    }

    public static synchronized List<String> names() {
        if (!scanned) scan();
        return NAMES;
    }

    public static synchronized void scan() {
        scanned = true;
        NAMES.clear();
        FILES.clear();
        try (Stream<Path> s = Files.list(folder())) {
            List<Path> files = s.filter(f -> f.getFileName().toString().toLowerCase().endsWith(".ogg"))
                    .sorted().toList();
            for (Path f : files) {
                String stem = f.getFileName().toString();
                stem = stem.substring(0, stem.length() - 4).toLowerCase().replaceAll("[^a-z0-9_]", "_");
                if (stem.isEmpty()) stem = "sound";
                String key = stem;
                int n = 2;
                while (NAMES.contains(key)) key = stem + "_" + n++;
                NAMES.add(key);
                FILES.add(f);
            }
        } catch (IOException ignored) {
        }
    }

    /** Копирует звуки в ресурспак, включает его и перезагружает ресурсы. Возвращает число звуков. */
    public static synchronized int apply() throws IOException {
        scan();
        Minecraft mc = Minecraft.getInstance();
        Path pack = mc.gameDirectory.toPath().resolve("resourcepacks").resolve(PACK);
        Path dir = pack.resolve("assets").resolve("novavisuals").resolve("sounds").resolve("custom");
        if (Files.isDirectory(dir)) {
            try (Stream<Path> old = Files.list(dir)) {
                for (Path f : old.toList()) Files.deleteIfExists(f);
            }
        }
        Files.createDirectories(dir);
        StringBuilder json = new StringBuilder("{");
        for (int i = 0; i < NAMES.size(); i++) {
            Files.copy(FILES.get(i), dir.resolve(NAMES.get(i) + ".ogg"), StandardCopyOption.REPLACE_EXISTING);
            if (i > 0) json.append(',');
            json.append("\"custom_").append(NAMES.get(i)).append("\":{\"sounds\":[{\"name\":\"novavisuals:custom/")
                    .append(NAMES.get(i)).append("\"}]}");
        }
        json.append('}');
        Files.writeString(pack.resolve("assets").resolve("novavisuals").resolve("sounds.json"), json.toString(),
                StandardCharsets.UTF_8);
        Files.writeString(pack.resolve("pack.mcmeta"),
                "{\"pack\":{\"description\":\"Nova Visuals: свои звуки\",\"pack_format\":75,"
                        + "\"supported_formats\":[34,99]}}", StandardCharsets.UTF_8);

        mc.execute(() -> {
            PackRepository repo = mc.getResourcePackRepository();
            repo.reload();
            List<String> selected = new ArrayList<>(repo.getSelectedIds());
            String id = "file/" + PACK;
            if (!selected.contains(id)) selected.add(id);
            repo.setSelected(selected);
            mc.options.updateResourcePacks(repo);
            mc.reloadResourcePacks();
        });
        return NAMES.size();
    }
}

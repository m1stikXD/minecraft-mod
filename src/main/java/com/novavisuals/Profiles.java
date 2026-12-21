package com.novavisuals;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.stream.Stream;

/** Профили настроек: все переключатели, HUD, звуки, небо и тема под именем. Файлы лежат в config/novavisuals/profiles. */
public final class Profiles {
    private static int selected;

    public static Path dir() {
        Path p = Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve("novavisuals").resolve("profiles");
        try {
            Files.createDirectories(p);
        } catch (IOException ignored) {
        }
        return p;
    }

    public static List<String> names() {
        List<String> out = new ArrayList<>();
        try (Stream<Path> s = Files.list(dir())) {
            s.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".properties"))
                    .map(n -> n.substring(0, n.length() - ".properties".length())).sorted().forEach(out::add);
        } catch (IOException ignored) {
        }
        return out;
    }

    public static String selectedName() {
        List<String> n = names();
        if (n.isEmpty()) return "нет профилей";
        selected = Math.floorMod(selected, n.size());
        return n.get(selected);
    }

    public static void cycleSelected(int d) {
        List<String> n = names();
        if (!n.isEmpty()) selected = Math.floorMod(selected + d, n.size());
    }

    public static String uniqueName() {
        List<String> n = names();
        int i = n.size() + 1;
        while (n.contains("Профиль " + i)) i++;
        return "Профиль " + i;
    }

    public static boolean save(String name) {
        Properties p = Config.snapshot();
        try (Writer w = Files.newBufferedWriter(dir().resolve(name + ".properties"))) {
            p.store(w, "Nova Visuals profile");
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    public static boolean load(String name) {
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(dir().resolve(name + ".properties"))) {
            p.load(r);
        } catch (IOException e) {
            return false;
        }
        Config.apply(p);
        Config.save();
        return true;
    }

    public static boolean delete(String name) {
        try {
            return Files.deleteIfExists(dir().resolve(name + ".properties"));
        } catch (IOException e) {
            return false;
        }
    }

    /** Переключение на следующий профиль (горячая клавиша). */
    public static void cycleAndLoad(int d) {
        List<String> n = names();
        Minecraft mc = Minecraft.getInstance();
        if (n.isEmpty()) {
            say(mc, "§c[Nova] профилей нет. Создай профиль во вкладке «Профили».");
            return;
        }
        selected = Math.floorMod(selected + d, n.size());
        if (load(n.get(selected))) say(mc, "§a[Nova] профиль: " + n.get(selected));
    }

    public static void say(Minecraft mc, String text) {
        if (mc.player != null) mc.player.displayClientMessage(Component.literal(text), false);
    }
}

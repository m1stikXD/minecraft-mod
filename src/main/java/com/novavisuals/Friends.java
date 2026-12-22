package com.novavisuals;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** Друзья и группы. Хранятся у тебя в config/novavisuals/friends.properties, никуда не отправляются. */
public final class Friends {
    /** Цвета групп: название, RGB для экрана, код цвета для текста. */
    public static final String[] COLOR_NAMES = {"Зелёный", "Голубой", "Красный", "Жёлтый", "Розовый", "Оранжевый", "Синий", "Белый"};
    public static final int[] COLORS = {0xFF55FF55, 0xFF55FFFF, 0xFFFF5555, 0xFFFFFF55, 0xFFFF55FF, 0xFFFFAA00, 0xFF5555FF, 0xFFFFFFFF};
    public static final String[] CODES = {"§a", "§b", "§c", "§e", "§d", "§6", "§9", "§f"};

    public static final class Group {
        public String name;
        public int color;

        Group(String name, int color) {
            this.name = name;
            this.color = Math.floorMod(color, COLORS.length);
        }
    }

    public static final List<Group> groups = new ArrayList<>();
    /** ник (как введён) -> имя группы */
    public static final Map<String, String> friends = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    private static boolean loaded;
    private static Set<String> lastOnline;
    private static long lastCheck;

    private static Path file() {
        Path p = Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve("novavisuals");
        try {
            Files.createDirectories(p);
        } catch (IOException ignored) {
        }
        return p.resolve("friends.properties");
    }

    public static void ensure() {
        if (loaded) return;
        loaded = true;
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(file())) {
            p.load(r);
        } catch (IOException ignored) {
        }
        for (int i = 0; i < 64; i++) {
            String g = p.getProperty("group." + i);
            if (g == null) break;
            String[] a = g.split("\\|");
            try {
                groups.add(new Group(a[0], a.length > 1 ? Integer.parseInt(a[1]) : 0));
            } catch (NumberFormatException ignored) {
            }
        }
        if (groups.isEmpty()) {
            groups.add(new Group("Друзья", 0));
            groups.add(new Group("Команда", 1));
            groups.add(new Group("Важные", 3));
        }
        for (String k : p.stringPropertyNames()) {
            if (k.startsWith("friend.")) friends.put(k.substring(7), p.getProperty(k));
        }
    }

    public static void save() {
        Properties p = new Properties();
        for (int i = 0; i < groups.size(); i++) p.setProperty("group." + i, groups.get(i).name + "|" + groups.get(i).color);
        friends.forEach((n, g) -> p.setProperty("friend." + n, g));
        try (Writer w = Files.newBufferedWriter(file())) {
            p.store(w, "Nova Visuals friends");
        } catch (IOException ignored) {
        }
    }

    public static Group group(String name) {
        ensure();
        for (Group g : groups) if (g.name.equals(name)) return g;
        return groups.isEmpty() ? null : groups.get(0);
    }

    public static boolean isFriend(String nick) {
        ensure();
        return friends.containsKey(nick);
    }

    public static void add(String nick, String group) {
        ensure();
        nick = nick.trim();
        if (nick.isEmpty() || nick.length() > 16 || !nick.matches("[A-Za-z0-9_]+")) return;
        friends.put(nick, group);
        save();
    }

    public static void remove(String nick) {
        friends.remove(nick);
        Presence.unfriend(nick);
        save();
    }

    public static void addGroup(String name) {
        ensure();
        name = name.trim();
        if (name.isEmpty() || name.length() > 16) return;
        for (Group g : groups) if (g.name.equalsIgnoreCase(name)) return;
        groups.add(new Group(name, groups.size()));
        save();
    }

    public static void removeGroup(Group g) {
        if (groups.size() <= 1) return;
        groups.remove(g);
        String fallback = groups.get(0).name;
        friends.replaceAll((n, gn) -> gn.equals(g.name) ? fallback : gn);
        save();
    }

    /** Ники игроков, которые сейчас на сервере. */
    public static List<String> online(Minecraft mc) {
        List<String> out = new ArrayList<>();
        if (mc.getConnection() == null) return out;
        for (var info : mc.getConnection().getOnlinePlayers()) out.add(info.getProfile().name());
        out.sort(String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    /** Друзья на сервере прямо сейчас, с цветом группы для текста. */
    public static List<String> onlineFriendsColored(Minecraft mc) {
        ensure();
        List<String> out = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>(online(mc));
        for (var e : Presence.friendInfo.entrySet()) if (!e.getValue().status().equals("offline")) seen.add(e.getKey());
        for (String n : seen) {
            String g = friends.get(n);
            if (g != null && !n.equalsIgnoreCase(mc.player.getGameProfile().name())) {
                out.add(CODES[group(g).color] + n + "§r");
            }
        }
        return out;
    }

    /** Раз в секунду смотрит, кто зашёл: пишет над хотбаром, если друг появился на сервере. */
    public static void tick(Minecraft mc) {
        Presence.ensure();
        if (mc.player == null || mc.level == null) {
            lastOnline = null;
            Presence.activity = "В меню";
            return;
        }
        Presence.activity = mc.getCurrentServer() != null ? "На сервере " + mc.getCurrentServer().ip : "Одиночная игра";
        long t = mc.level.getGameTime();
        if (t - lastCheck < 20) return;
        lastCheck = t;
        Set<String> now = new HashSet<>(online(mc));
        if (lastOnline != null && Feature.FRIENDS_ALERT.enabled && !Status.quiet()) {
            ensure();
            for (String n : now) {
                if (!lastOnline.contains(n) && friends.containsKey(n)) {
                    mc.player.displayClientMessage(Component.literal(CODES[group(friends.get(n)).color] + "[Nova] друг " + n + " на сервере"), true);
                }
            }
        }
        lastOnline = now;
    }
}

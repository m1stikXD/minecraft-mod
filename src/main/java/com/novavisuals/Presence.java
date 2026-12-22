package com.novavisuals;

import net.minecraft.client.Minecraft;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Связь с сервером статусов (Nova Presence): шлёт твой статус и список друзей, получает статусы друзей. */
public final class Presence {
    public record Info(String status, String activity) {
    }

    public static volatile String url = "", key = "";
    private static String token = "";
    public static volatile boolean connected;
    public static volatile String message = "Сервер не указан";
    public static volatile String activity = "В меню";
    public static final Map<String, Info> friendInfo = new ConcurrentHashMap<>();
    /** Подтверждённые друзья, входящие заявки и исходящие (ждут ответа) по данным сервера. */
    public static final Set<String> linked = ConcurrentHashMap.newKeySet();
    public static final List<String> incoming = new java.util.concurrent.CopyOnWriteArrayList<>();
    public static final Set<String> outgoing = ConcurrentHashMap.newKeySet();
    private static final Set<String> seenRequests = new HashSet<>();
    private static volatile boolean running, loaded;
    private static Thread thread;

    private static Path file() {
        Path p = Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve("novavisuals");
        try {
            Files.createDirectories(p);
        } catch (IOException ignored) {
        }
        return p.resolve("presence.properties");
    }

    public static void ensure() {
        if (loaded) return;
        loaded = true;
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(file())) {
            p.load(r);
        } catch (IOException ignored) {
        }
        url = p.getProperty("url", "");
        key = p.getProperty("key", "");
        token = p.getProperty("token", "");
        try {
            Status.current = Status.valueOf(p.getProperty("status", "ONLINE"));
        } catch (IllegalArgumentException ignored) {
        }
        if (token.length() < 16) {
            byte[] b = new byte[24];
            new SecureRandom().nextBytes(b);
            token = HexFormat.of().formatHex(b);
            save();
        }
        if (!url.isEmpty()) start();
    }

    public static void save() {
        Properties p = new Properties();
        p.setProperty("url", url);
        p.setProperty("key", key);
        p.setProperty("token", token);
        p.setProperty("status", Status.current.name());
        try (Writer w = Files.newBufferedWriter(file())) {
            p.store(w, "Nova Visuals presence");
        } catch (IOException ignored) {
        }
    }

    public static void connect(String u, String k) {
        ensure();
        u = u.trim();
        if (!u.isEmpty() && !u.matches("^https?://.*")) u = "http://" + u;
        while (u.endsWith("/")) u = u.substring(0, u.length() - 1);
        url = u;
        key = k.trim();
        save();
        if (url.isEmpty()) {
            disconnect();
        } else {
            message = "Подключаюсь…";
            start();
        }
    }

    public static void disconnect() {
        running = false;
        connected = false;
        url = "";
        friendInfo.clear();
        message = "Сервер не указан";
        save();
    }

    public static void setStatus(Status s) {
        Status.current = s;
        save();
        if (running) {
            Thread t = new Thread(Presence::syncOnce, "nova-presence-now");
            t.setDaemon(true);
            t.start();
        }
    }

    private static synchronized void start() {
        if (running) return;
        running = true;
        thread = new Thread(() -> {
            while (running) {
                syncOnce();
                if (connected) DirectChat.poll();
                try {
                    Thread.sleep(3000);
                } catch (InterruptedException e) {
                    return;
                }
            }
        }, "nova-presence");
        thread.setDaemon(true);
        thread.start();
    }

    private static void syncOnce() {
        if (url.isEmpty()) return;
        try {
            var mc = Minecraft.getInstance();
            String nick = mc.getUser().getName();
            String body = "nick=" + enc(nick) + "&token=" + enc(token) + "&status=" + Status.current.wire
                    + "&activity=" + enc(activity);
            HttpURLConnection c = (HttpURLConnection) URI.create(url + "/sync").toURL().openConnection();
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setConnectTimeout(5000);
            c.setReadTimeout(5000);
            if (!key.isEmpty()) c.setRequestProperty("X-Key", key);
            c.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8));
            int code = c.getResponseCode();
            String resp = new String((code < 400 ? c.getInputStream() : c.getErrorStream()).readAllBytes(), StandardCharsets.UTF_8);
            if (code != 200) {
                connected = false;
                message = "Сервер: " + resp.trim();
                return;
            }
            Map<String, Info> now = new HashMap<>();
            List<String> in = new ArrayList<>();
            Set<String> out = new HashSet<>();
            for (String line : resp.split("\n")) {
                String[] a = line.split("\t", -1);
                if (a.length < 2) continue;
                switch (a[0]) {
                    case "F" -> now.put(a[1], new Info(a.length > 2 ? a[2] : "offline", a.length > 3 ? a[3] : ""));
                    case "R" -> in.add(a[1]);
                    case "O" -> out.add(a[1]);
                    default -> {
                    }
                }
            }
            Presence.onUpdate(now);
            friendInfo.clear();
            friendInfo.putAll(now);
            linked.clear();
            linked.addAll(now.keySet());
            outgoing.clear();
            outgoing.addAll(out);
            incoming.clear();
            incoming.addAll(in);
            announceRequests(in);
            var mc2 = Minecraft.getInstance();
            mc2.execute(() -> {
                Friends.ensure();
                boolean changed = false;
                for (String n : now.keySet()) {
                    if (!Friends.friends.containsKey(n)) {
                        Friends.friends.put(n, Friends.groups.get(0).name);
                        changed = true;
                    }
                }
                if (changed) Friends.save();
            });
            connected = true;
            message = "Подключено";
        } catch (Exception e) {
            connected = false;
            message = "Нет связи с сервером";
        }
    }

    private static final Set<String> wasOnline = new HashSet<>();
    private static boolean firstUpdate = true;

    /** Друг стал онлайн: уведомляем (если не «Не беспокоить»). Первый ответ после подключения только запоминаем. */
    private static void onUpdate(Map<String, Info> now) {
        var mc = Minecraft.getInstance();
        for (var e : now.entrySet()) {
            boolean on = !e.getValue().status().equals("offline");
            if (on && !wasOnline.contains(e.getKey()) && !firstUpdate && Feature.FRIENDS_ALERT.enabled && !Status.quiet()) {
                final String n = e.getKey();
                mc.execute(() -> {
                    if (mc.player != null) mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal("§a[Nova] друг " + n + " в сети"), true);
                });
            }
            if (on) wasOnline.add(e.getKey());
            else wasOnline.remove(e.getKey());
        }
        firstUpdate = false;
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private static void announceRequests(List<String> in) {
        var mc = Minecraft.getInstance();
        for (String n : in) {
            if (seenRequests.add(n) && Feature.FRIENDS_ALERT.enabled && !Status.quiet()) {
                mc.execute(() -> {
                    if (mc.player != null) mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal("§e[Nova] заявка в друзья от " + n), true);
                });
            }
        }
        seenRequests.retainAll(in);
    }

    private static String[] call(String path, String body) {
        try {
            HttpURLConnection c = (HttpURLConnection) URI.create(url + path).toURL().openConnection();
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setConnectTimeout(5000);
            c.setReadTimeout(8000);
            if (!key.isEmpty()) c.setRequestProperty("X-Key", key);
            c.getOutputStream().write(("nick=" + enc(nick()) + "&token=" + enc(token) + "&" + body).getBytes(StandardCharsets.UTF_8));
            int code = c.getResponseCode();
            String r = new String((code < 400 ? c.getInputStream() : c.getErrorStream()).readAllBytes(), StandardCharsets.UTF_8).trim();
            return new String[]{String.valueOf(code), r};
        } catch (Exception e) {
            return new String[]{"0", "нет связи с сервером"};
        }
    }

    private static void async(Runnable r) {
        Thread t = new Thread(r, "nova-presence-act");
        t.setDaemon(true);
        t.start();
    }

    /** Отправить заявку в друзья. done получает текст результата (в потоке игры). */
    public static void sendRequest(String to, java.util.function.Consumer<String> done) {
        var mc = Minecraft.getInstance();
        async(() -> {
            String[] r = call("/req", "to=" + enc(to));
            String msg;
            if (r[0].equals("200")) {
                msg = r[1].equals("accepted") ? to + " уже ждал(а) твою заявку, вы теперь друзья" : "Заявка отправлена игроку " + to;
                mc.execute(() -> {
                    Friends.ensure();
                    if (!Friends.friends.containsKey(to)) Friends.friends.put(to, Friends.groups.get(0).name);
                    Friends.save();
                });
                if (!r[1].equals("accepted")) outgoing.add(to);
            } else {
                msg = "Не получилось: " + r[1];
            }
            mc.execute(() -> done.accept(msg));
        });
    }

    public static void respond(String from, boolean accept) {
        incoming.remove(from);
        async(() -> {
            call("/resp", "from=" + enc(from) + "&accept=" + (accept ? "1" : "0"));
            syncOnce();
        });
    }

    /** Убрать из друзей на сервере или отозвать свою заявку. */
    public static void unfriend(String who) {
        if (!connected) return;
        linked.remove(who);
        outgoing.remove(who);
        friendInfo.remove(who);
        async(() -> call("/unfriend", "who=" + enc(who)));
    }

    public static String token() {
        return token;
    }

    public static String nick() {
        return Minecraft.getInstance().getUser().getName();
    }

    public static Info info(String nick) {
        Info i = friendInfo.get(nick);
        return i == null ? new Info("offline", "") : i;
    }
}

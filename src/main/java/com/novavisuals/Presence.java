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
            StringBuilder fr = new StringBuilder();
            for (String n : Friends.friends.keySet()) fr.append(fr.length() > 0 ? "," : "").append(n);
            String body = "nick=" + enc(nick) + "&token=" + enc(token) + "&status=" + Status.current.wire
                    + "&activity=" + enc(activity) + "&friends=" + enc(fr.toString());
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
            for (String line : resp.split("\n")) {
                String[] a = line.split("\t", -1);
                if (a.length >= 2) now.put(a[0], new Info(a[1], a.length > 2 ? a[2] : ""));
            }
            Presence.onUpdate(now);
            friendInfo.clear();
            friendInfo.putAll(now);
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

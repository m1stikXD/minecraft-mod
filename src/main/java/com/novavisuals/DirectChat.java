package com.novavisuals;

import net.minecraft.client.Minecraft;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/** Личные сообщения и файлы между друзьями через сервер статусов. История лежит у тебя в config/novavisuals/chats. */
public final class DirectChat {
    public record Line(long time, boolean mine, String text, String fileId, String fileName, long fileSize, boolean system) {
    }

    public static final long MAX_FILE = 8L * 1024 * 1024;
    private static final Map<String, List<Line>> chats = new ConcurrentHashMap<>();
    public static final Map<String, Integer> unread = new ConcurrentHashMap<>();
    private static long lastId;
    private static boolean loadedId;

    private static Path dir() {
        Path p = Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve("novavisuals").resolve("chats");
        try {
            Files.createDirectories(p);
        } catch (IOException ignored) {
        }
        return p;
    }

    public static Path receivedDir() {
        Path p = Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve("novavisuals").resolve("received");
        try {
            Files.createDirectories(p);
        } catch (IOException ignored) {
        }
        return p;
    }

    private static String safe(String nick) {
        return nick.replaceAll("[^A-Za-z0-9_]", "_").toLowerCase();
    }

    public static List<Line> lines(String nick) {
        return chats.computeIfAbsent(nick.toLowerCase(), k -> {
            List<Line> l = new CopyOnWriteArrayList<>();
            Path f = dir().resolve(safe(nick) + ".txt");
            if (Files.exists(f)) {
                try {
                    List<String> all = Files.readAllLines(f);
                    for (String s : all.subList(Math.max(0, all.size() - 300), all.size())) {
                        String[] a = s.split("\t", -1);
                        if (a.length < 6) continue;
                        l.add(new Line(Long.parseLong(a[0]), a[1].equals("1"), URLDecoder.decode(a[2], StandardCharsets.UTF_8), a[3],
                                URLDecoder.decode(a[4], StandardCharsets.UTF_8), Long.parseLong(a[5]), false));
                    }
                } catch (Exception ignored) {
                }
            }
            return l;
        });
    }

    private static void add(String nick, Line line) {
        List<Line> l = lines(nick);
        l.add(line);
        if (line.system()) return;
        try (Writer w = Files.newBufferedWriter(dir().resolve(safe(nick) + ".txt"), StandardCharsets.UTF_8,
                java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND)) {
            w.write(line.time() + "\t" + (line.mine() ? "1" : "0") + "\t" + URLEncoder.encode(line.text(), StandardCharsets.UTF_8) + "\t"
                    + line.fileId() + "\t" + URLEncoder.encode(line.fileName(), StandardCharsets.UTF_8) + "\t" + line.fileSize() + "\n");
        } catch (IOException ignored) {
        }
    }

    private static void sys(String nick, String text) {
        add(nick, new Line(System.currentTimeMillis(), false, text, "", "", 0, true));
    }

    private static void async(Runnable r) {
        Thread t = new Thread(r, "nova-chat");
        t.setDaemon(true);
        t.start();
    }

    private static HttpURLConnection open(String path) throws IOException {
        HttpURLConnection c = (HttpURLConnection) URI.create(Presence.url + path).toURL().openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(20000);
        if (!Presence.key.isEmpty()) c.setRequestProperty("X-Key", Presence.key);
        return c;
    }

    private static String readAll(HttpURLConnection c) throws IOException {
        int code = c.getResponseCode();
        return new String((code < 400 ? c.getInputStream() : c.getErrorStream()).readAllBytes(), StandardCharsets.UTF_8);
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    public static void send(String to, String text) {
        text = text.trim();
        if (text.isEmpty()) return;
        if (!Presence.connected) {
            sys(to, "Нет связи с сервером статусов.");
            return;
        }
        final String t = text;
        add(to, new Line(System.currentTimeMillis(), true, t, "", "", 0, false));
        async(() -> {
            try {
                HttpURLConnection c = open("/msg");
                c.setRequestMethod("POST");
                c.setDoOutput(true);
                c.getOutputStream().write(("nick=" + enc(Presence.nick()) + "&token=" + enc(Presence.token()) + "&to=" + enc(to) + "&text=" + enc(t)).getBytes(StandardCharsets.UTF_8));
                int code = c.getResponseCode();
                String r = readAll(c);
                if (code != 200) sys(to, "Не доставлено: " + r.trim());
            } catch (Exception e) {
                sys(to, "Не доставлено: нет связи с сервером.");
            }
        });
    }

    public static void sendFile(String to, Path file) {
        if (!Presence.connected) {
            sys(to, "Нет связи с сервером статусов.");
            return;
        }
        async(() -> {
            try {
                long size = Files.size(file);
                if (!Files.isRegularFile(file)) throw new IOException("это не файл");
                if (size > MAX_FILE || size == 0) {
                    sys(to, "Файл «" + file.getFileName() + "» не отправлен: можно от 1 байта до 8 МБ.");
                    return;
                }
                byte[] data = Files.readAllBytes(file);
                String name = file.getFileName().toString();
                HttpURLConnection c = open("/upload");
                c.setRequestMethod("POST");
                c.setDoOutput(true);
                c.setFixedLengthStreamingMode(data.length);
                c.setRequestProperty("X-Nick", enc(Presence.nick()));
                c.setRequestProperty("X-Token", enc(Presence.token()));
                c.setRequestProperty("X-To", enc(to));
                c.setRequestProperty("X-Name", enc(name));
                c.setRequestProperty("X-Text", enc(""));
                c.getOutputStream().write(data);
                int code = c.getResponseCode();
                String r = readAll(c);
                if (code == 200) add(to, new Line(System.currentTimeMillis(), true, "", "", name, size, false));
                else sys(to, "Файл не отправлен: " + r.trim());
            } catch (Exception e) {
                sys(to, "Файл не отправлен: " + e.getMessage());
            }
        });
    }

    /** Скачивает файл из сообщения в config/novavisuals/received/<ник>/. */
    public static void download(String from, Line l) {
        async(() -> {
            try {
                HttpURLConnection c = open("/file");
                c.setRequestProperty("X-Nick", enc(Presence.nick()));
                c.setRequestProperty("X-Token", enc(Presence.token()));
                c.setRequestProperty("X-Id", enc(l.fileId()));
                int code = c.getResponseCode();
                if (code != 200) {
                    sys(from, "Не скачать: " + readAll(c).trim());
                    return;
                }
                Path d = receivedDir().resolve(safe(from));
                Files.createDirectories(d);
                String n = l.fileName().replaceAll("[\\\\/:*?\"<>|]", "_");
                Path out = d.resolve(n);
                for (int i = 1; Files.exists(out); i++) out = d.resolve(i + "_" + n);
                Files.write(out, c.getInputStream().readAllBytes());
                sys(from, "Файл сохранён: config/novavisuals/received/" + safe(from) + "/" + out.getFileName());
            } catch (Exception e) {
                sys(from, "Не скачать: " + e.getMessage());
            }
        });
    }

    /** Опрос входящих. Вызывается из потока связи с сервером. */
    public static void poll() {
        try {
            if (!loadedId) {
                loadedId = true;
                Path f = dir().resolve("_last.txt");
                if (Files.exists(f)) lastId = Long.parseLong(Files.readString(f).trim());
            }
            HttpURLConnection c = open("/inbox");
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.getOutputStream().write(("nick=" + enc(Presence.nick()) + "&token=" + enc(Presence.token()) + "&after=" + lastId).getBytes(StandardCharsets.UTF_8));
            if (c.getResponseCode() != 200) return;
            String resp = readAll(c);
            long max = lastId;
            var mc = Minecraft.getInstance();
            for (String line : resp.split("\n")) {
                String[] a = line.split("\t", -1);
                if (a.length < 7) continue;
                long id = Long.parseLong(a[0]);
                max = Math.max(max, id);
                String from = a[1];
                String text = URLDecoder.decode(a[3], StandardCharsets.UTF_8);
                String fname = URLDecoder.decode(a[5], StandardCharsets.UTF_8);
                add(from, new Line(Long.parseLong(a[2]), false, text, a[4], fname, Long.parseLong(a[6]), false));
                if (!(mc.screen instanceof DirectChatScreen s && s.with(from))) {
                    unread.merge(from, 1, Integer::sum);
                    if (!Status.quiet()) {
                        String what = a[4].isEmpty() ? "сообщение" : "файл";
                        mc.execute(() -> {
                            if (mc.player != null) mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal("§b[Nova] " + what + " от " + from), true);
                        });
                    }
                }
            }
            if (max != lastId) {
                lastId = max;
                Files.writeString(dir().resolve("_last.txt"), String.valueOf(lastId));
            }
        } catch (Exception ignored) {
        }
    }

    public static int unreadTotal() {
        int n = 0;
        for (int v : unread.values()) n += v;
        return n;
    }
}

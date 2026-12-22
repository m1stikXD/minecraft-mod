import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.*;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Nova Presence: маленький сервер статусов для мода Nova Visuals.
 * Запуск: java -jar novapresence.jar --port 8787 --key ПАРОЛЬ
 * Хранит только ники, статусы и списки друзей в памяти; секреты ников лежат в tokens.properties.
 * Статус игрока видит только тот, кого он сам добавил в друзья.
 */
public final class NovaPresence {
    static final class User {
        String nick, token, status = "online", activity = "";
        long last;
        Set<String> friends = new HashSet<>();
    }

    static final Map<String, User> users = new ConcurrentHashMap<>();
    static final Properties tokens = new Properties();
    static Path tokenFile = Paths.get("tokens.properties");
    static String key = "";

    public static void main(String[] args) throws Exception {
        int port = 8787;
        for (int i = 0; i < args.length - 1; i++) {
            if (args[i].equals("--port")) port = Integer.parseInt(args[i + 1]);
            if (args[i].equals("--key")) key = args[i + 1];
        }
        if (Files.exists(tokenFile)) try (Reader r = Files.newBufferedReader(tokenFile)) { tokens.load(r); }
        HttpServer s = HttpServer.create(new InetSocketAddress(port), 0);
        s.createContext("/ping", ex -> send(ex, 200, "ok"));
        s.createContext("/sync", NovaPresence::sync);
        s.setExecutor(java.util.concurrent.Executors.newFixedThreadPool(8));
        s.start();
        System.out.println("Nova Presence запущен на порту " + port + (key.isEmpty() ? " (без пароля!)" : ""));
    }

    static void send(HttpExchange ex, int code, String body) throws IOException {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
        ex.sendResponseHeaders(code, b.length);
        try (OutputStream o = ex.getResponseBody()) { o.write(b); }
    }

    static Map<String, String> form(String body) {
        Map<String, String> m = new HashMap<>();
        for (String kv : body.split("&")) {
            String[] a = kv.split("=", 2);
            if (a.length == 2) m.put(a[0], URLDecoder.decode(a[1], StandardCharsets.UTF_8));
        }
        return m;
    }

    static String clean(String s, int max) {
        s = s.replaceAll("[\\t\\r\\n]", " ");
        return s.length() > max ? s.substring(0, max) : s;
    }

    static void sync(HttpExchange ex) throws IOException {
        try {
            if (!key.isEmpty() && !key.equals(ex.getRequestHeaders().getFirst("X-Key"))) { send(ex, 401, "неверный ключ сервера"); return; }
            Map<String, String> f = form(new String(ex.getRequestBody().readNBytes(65536), StandardCharsets.UTF_8));
            String nick = f.getOrDefault("nick", ""), token = f.getOrDefault("token", "");
            if (!nick.matches("[A-Za-z0-9_]{1,16}") || token.length() < 16 || token.length() > 64) { send(ex, 400, "плохой запрос"); return; }
            String id = nick.toLowerCase();
            synchronized (tokens) {
                String have = tokens.getProperty(id);
                if (have == null) {
                    tokens.setProperty(id, token);
                    try (Writer w = Files.newBufferedWriter(tokenFile)) { tokens.store(w, "nick secrets"); }
                } else if (!have.equals(token)) {
                    send(ex, 403, "ник занят другим игроком");
                    return;
                }
            }
            User u = users.computeIfAbsent(id, k -> new User());
            u.nick = nick;
            u.token = token;
            String st = f.getOrDefault("status", "online");
            u.status = st.equals("dnd") || st.equals("invisible") ? st : "online";
            u.activity = clean(f.getOrDefault("activity", ""), 60);
            u.last = System.currentTimeMillis();
            Set<String> fr = new LinkedHashSet<>();
            for (String n : f.getOrDefault("friends", "").split(",")) {
                if (n.matches("[A-Za-z0-9_]{1,16}") && fr.size() < 200) fr.add(n);
            }
            Set<String> lower = new HashSet<>();
            for (String n : fr) lower.add(n.toLowerCase());
            u.friends = lower;

            StringBuilder out = new StringBuilder();
            long now = System.currentTimeMillis();
            for (String n : fr) {
                User o = users.get(n.toLowerCase());
                boolean see = o != null && now - o.last < 30_000 && !o.status.equals("invisible") && o.friends.contains(id);
                out.append(n).append('\t').append(see ? o.status : "offline").append('\t').append(see ? o.activity : "").append('\n');
            }
            send(ex, 200, out.toString());
        } catch (Exception e) {
            send(ex, 500, "ошибка сервера");
        }
    }
}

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

    static final class Msg {
        long id, time;
        String from, to, text = "", fileId = "", fileName = "";
        long fileSize;
    }

    static final List<Msg> msgs = Collections.synchronizedList(new ArrayList<>());
    static final java.util.concurrent.atomic.AtomicLong ids = new java.util.concurrent.atomic.AtomicLong(1);
    static final Path filesDir = Paths.get("nova-files");
    static final long MAX_FILE = 8L * 1024 * 1024;
    static final long KEEP_MS = 24L * 3600 * 1000;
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
        s.createContext("/msg", NovaPresence::msg);
        s.createContext("/upload", NovaPresence::upload);
        s.createContext("/inbox", NovaPresence::inbox);
        s.createContext("/file", NovaPresence::file);
        Files.createDirectories(filesDir);
        try (var st = Files.list(filesDir)) { st.forEach(p -> p.toFile().delete()); }
        var cleaner = java.util.concurrent.Executors.newSingleThreadScheduledExecutor(r -> { Thread t = new Thread(r); t.setDaemon(true); return t; });
        cleaner.scheduleAtFixedRate(NovaPresence::cleanup, 10, 10, java.util.concurrent.TimeUnit.MINUTES);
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

    static void cleanup() {
        long now = System.currentTimeMillis();
        synchronized (msgs) {
            msgs.removeIf(m -> {
                boolean old = now - m.time > KEEP_MS;
                if (old && !m.fileId.isEmpty()) new File(filesDir.toFile(), m.fileId).delete();
                return old;
            });
        }
    }

    /** Проверяет ключ сервера и секрет ника; при ошибке сам отвечает и возвращает null. */
    static User auth(HttpExchange ex, String nick, String token) throws IOException {
        if (!key.isEmpty() && !key.equals(ex.getRequestHeaders().getFirst("X-Key"))) { send(ex, 401, "неверный ключ сервера"); return null; }
        String have = nick == null ? null : tokens.getProperty(nick.toLowerCase());
        if (have == null || !have.equals(token)) { send(ex, 403, "сначала подключись к серверу"); return null; }
        return users.computeIfAbsent(nick.toLowerCase(), k -> { User u = new User(); u.nick = nick; return u; });
    }

    /** Можно ли писать from -> to: получатель должен был сам добавить отправителя в друзья. */
    static String canSend(String from, String to) {
        if (!to.matches("[A-Za-z0-9_]{1,16}") || from.equalsIgnoreCase(to)) return "плохой получатель";
        User r = users.get(to.toLowerCase());
        if (r == null || !r.friends.contains(from.toLowerCase())) return "игрок не добавил тебя в друзья";
        long pending = 0;
        synchronized (msgs) { for (Msg m : msgs) if (m.to.equalsIgnoreCase(to)) pending++; }
        if (pending > 500) return "у получателя слишком много непрочитанных";
        return null;
    }

    static void msg(HttpExchange ex) throws IOException {
        try {
            Map<String, String> f = form(new String(ex.getRequestBody().readNBytes(8192), StandardCharsets.UTF_8));
            String nick = f.getOrDefault("nick", "");
            if (auth(ex, nick, f.getOrDefault("token", "")) == null) return;
            String to = f.getOrDefault("to", ""), text = clean(f.getOrDefault("text", ""), 500);
            String err = canSend(nick, to);
            if (err != null) { send(ex, 409, err); return; }
            if (text.isBlank()) { send(ex, 400, "пустое сообщение"); return; }
            Msg m = new Msg();
            m.id = ids.getAndIncrement(); m.time = System.currentTimeMillis(); m.from = nick; m.to = to; m.text = text;
            msgs.add(m);
            send(ex, 200, "ok");
        } catch (Exception e) { send(ex, 500, "ошибка сервера"); }
    }

    static String hdr(HttpExchange ex, String name) {
        String v = ex.getRequestHeaders().getFirst(name);
        return v == null ? "" : URLDecoder.decode(v, StandardCharsets.UTF_8);
    }

    static void upload(HttpExchange ex) throws IOException {
        try {
            String nick = hdr(ex, "X-Nick");
            if (auth(ex, nick, hdr(ex, "X-Token")) == null) return;
            String to = hdr(ex, "X-To");
            String err = canSend(nick, to);
            if (err != null) { send(ex, 409, err); return; }
            byte[] data = ex.getRequestBody().readNBytes((int) MAX_FILE + 1);
            if (data.length > MAX_FILE) { send(ex, 413, "файл больше 8 МБ"); return; }
            if (data.length == 0) { send(ex, 400, "пустой файл"); return; }
            Msg m = new Msg();
            m.id = ids.getAndIncrement(); m.time = System.currentTimeMillis(); m.from = nick; m.to = to;
            m.text = clean(hdr(ex, "X-Text"), 200);
            m.fileName = clean(hdr(ex, "X-Name").replaceAll("[\\\\/:*?\"<>|]", "_"), 80);
            if (m.fileName.isBlank()) m.fileName = "file";
            m.fileId = Long.toHexString(new java.security.SecureRandom().nextLong()) + m.id;
            m.fileSize = data.length;
            Files.write(filesDir.resolve(m.fileId), data);
            msgs.add(m);
            send(ex, 200, "ok");
        } catch (Exception e) { send(ex, 500, "ошибка сервера"); }
    }

    static void inbox(HttpExchange ex) throws IOException {
        try {
            Map<String, String> f = form(new String(ex.getRequestBody().readNBytes(4096), StandardCharsets.UTF_8));
            String nick = f.getOrDefault("nick", "");
            if (auth(ex, nick, f.getOrDefault("token", "")) == null) return;
            long after = Long.parseLong(f.getOrDefault("after", "0"));
            StringBuilder out = new StringBuilder();
            int n = 0;
            synchronized (msgs) {
                for (Msg m : msgs) {
                    if (m.id > after && m.to.equalsIgnoreCase(nick) && n++ < 100) {
                        out.append(m.id).append('\t').append(m.from).append('\t').append(m.time).append('\t')
                                .append(URLEncoder.encode(m.text, StandardCharsets.UTF_8)).append('\t').append(m.fileId).append('\t')
                                .append(URLEncoder.encode(m.fileName, StandardCharsets.UTF_8)).append('\t').append(m.fileSize).append('\n');
                    }
                }
            }
            send(ex, 200, out.toString());
        } catch (Exception e) { send(ex, 500, "ошибка сервера"); }
    }

    static void file(HttpExchange ex) throws IOException {
        try {
            String nick = hdr(ex, "X-Nick");
            if (auth(ex, nick, hdr(ex, "X-Token")) == null) return;
            String id = hdr(ex, "X-Id");
            Msg found = null;
            synchronized (msgs) { for (Msg m : msgs) if (!id.isEmpty() && m.fileId.equals(id)) found = m; }
            if (found == null || !(found.to.equalsIgnoreCase(nick) || found.from.equalsIgnoreCase(nick))) { send(ex, 404, "файла нет (хранится 24 часа)"); return; }
            byte[] b = Files.readAllBytes(filesDir.resolve(found.fileId));
            ex.getResponseHeaders().set("Content-Type", "application/octet-stream");
            ex.sendResponseHeaders(200, b.length);
            try (OutputStream o = ex.getResponseBody()) { o.write(b); }
        } catch (Exception e) { send(ex, 500, "ошибка сервера"); }
    }
}

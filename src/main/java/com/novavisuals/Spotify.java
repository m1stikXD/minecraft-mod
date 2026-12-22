package com.novavisuals;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Properties;

/**
 * Пульт для твоего приложения Spotify (Web API): что играет, пауза, следующий, громкость.
 * Музыка играет в самом Spotify, мод её не скачивает. Нужен свой Client ID (бесплатно в Spotify Developer Dashboard).
 */
public final class Spotify {
    public static final int PORT = 38917;
    public static final String REDIRECT = "http://127.0.0.1:" + PORT + "/callback";
    public static volatile String clientId = "";
    private static String refresh = "", access = "";
    private static long expires;
    public static volatile boolean connected;
    public static volatile String status = "Не подключено";
    public static volatile String title = "", artist = "";
    public static volatile boolean isPlaying;
    public static volatile long progress, duration;
    public static volatile int volume = -1;
    private static volatile boolean polling, loggingIn;

    private static Path file() {
        Path p = Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve("novavisuals");
        try {
            Files.createDirectories(p);
        } catch (IOException ignored) {
        }
        return p.resolve("spotify.properties");
    }

    public static void load() {
        try (Reader r = Files.newBufferedReader(file())) {
            Properties p = new Properties();
            p.load(r);
            clientId = p.getProperty("clientId", "");
            refresh = p.getProperty("refresh", "");
        } catch (IOException ignored) {
        }
        if (!refresh.isEmpty() && !clientId.isEmpty() && !connected) startPolling();
    }

    public static void save() {
        Properties p = new Properties();
        p.setProperty("clientId", clientId);
        p.setProperty("refresh", refresh);
        try (Writer w = Files.newBufferedWriter(file())) {
            p.store(w, "Nova Visuals Spotify");
        } catch (IOException ignored) {
        }
    }

    public static void logout() {
        connected = false;
        polling = false;
        refresh = "";
        access = "";
        title = artist = "";
        isPlaying = false;
        status = "Не подключено";
        save();
    }

    // ---------- вход (PKCE, локальная страница возврата) ----------
    public static void login(String id) {
        if (loggingIn) return;
        clientId = id.trim();
        if (clientId.isEmpty()) {
            status = "Впиши Client ID";
            return;
        }
        save();
        loggingIn = true;
        status = "Открыл браузер, подтверди вход…";
        Thread t = new Thread(() -> {
            try (ServerSocket ss = new ServerSocket(PORT, 1, InetAddress.getByName("127.0.0.1"))) {
                ss.setSoTimeout(180_000);
                byte[] rnd = new byte[48];
                new SecureRandom().nextBytes(rnd);
                String verifier = Base64.getUrlEncoder().withoutPadding().encodeToString(rnd);
                String challenge = Base64.getUrlEncoder().withoutPadding()
                        .encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
                String state = Long.toHexString(new SecureRandom().nextLong());
                String url = "https://accounts.spotify.com/authorize?response_type=code&client_id=" + enc(clientId)
                        + "&redirect_uri=" + enc(REDIRECT) + "&code_challenge_method=S256&code_challenge=" + challenge
                        + "&state=" + state + "&scope=" + enc("user-read-playback-state user-modify-playback-state user-read-currently-playing");
                net.minecraft.util.Util.getPlatform().openUri(url);
                String code = null;
                try (Socket s = ss.accept()) {
                    BufferedReader br = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                    String line = br.readLine();
                    String query = line != null && line.contains("?") ? line.substring(line.indexOf('?') + 1, line.lastIndexOf(' ')) : "";
                    String gotState = null;
                    for (String kv : query.split("&")) {
                        String[] a = kv.split("=", 2);
                        if (a.length < 2) continue;
                        String v = URLDecoder.decode(a[1], StandardCharsets.UTF_8);
                        if (a[0].equals("code")) code = v;
                        if (a[0].equals("state")) gotState = v;
                    }
                    if (!state.equals(gotState)) code = null;
                    String body = "<html><meta charset=utf-8><body style='font-family:sans-serif;background:#101018;color:#fff;text-align:center;padding-top:80px'>"
                            + (code != null ? "<h2>Готово, можно вернуться в игру</h2>" : "<h2>Вход не удался</h2>") + "</body></html>";
                    byte[] b = body.getBytes(StandardCharsets.UTF_8);
                    OutputStream os = s.getOutputStream();
                    os.write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: " + b.length + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                    os.write(b);
                    os.flush();
                }
                if (code == null) throw new IOException("вход отменён");
                JsonObject o = token("grant_type=authorization_code&code=" + enc(code) + "&redirect_uri=" + enc(REDIRECT)
                        + "&client_id=" + enc(clientId) + "&code_verifier=" + enc(verifier));
                apply(o);
                save();
                startPolling();
            } catch (java.net.BindException e) {
                status = "Порт " + PORT + " занят другой программой";
            } catch (java.net.SocketTimeoutException e) {
                status = "Время на вход вышло";
            } catch (Exception e) {
                status = "Ошибка входа: " + e.getMessage();
            } finally {
                loggingIn = false;
            }
        }, "nova-spotify-login");
        t.setDaemon(true);
        t.start();
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private static JsonObject token(String form) throws IOException {
        HttpURLConnection c = (HttpURLConnection) URI.create("https://accounts.spotify.com/api/token").toURL().openConnection();
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setConnectTimeout(10000);
        c.setReadTimeout(10000);
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
        c.getOutputStream().write(form.getBytes(StandardCharsets.UTF_8));
        int code = c.getResponseCode();
        InputStream is = code < 400 ? c.getInputStream() : c.getErrorStream();
        String body = new String(is.readAllBytes(), StandardCharsets.UTF_8);
        if (code >= 400) throw new IOException("Spotify ответил " + code + " (проверь Client ID и Redirect URI)");
        return JsonParser.parseString(body).getAsJsonObject();
    }

    private static void apply(JsonObject o) {
        access = o.get("access_token").getAsString();
        expires = System.currentTimeMillis() + o.get("expires_in").getAsLong() * 1000 - 30_000;
        if (o.has("refresh_token")) refresh = o.get("refresh_token").getAsString();
    }

    private static boolean ensureToken() {
        try {
            if (System.currentTimeMillis() < expires && !access.isEmpty()) return true;
            if (refresh.isEmpty()) return false;
            apply(token("grant_type=refresh_token&refresh_token=" + enc(refresh) + "&client_id=" + enc(clientId)));
            save();
            return true;
        } catch (Exception e) {
            status = "Нужно войти заново: " + e.getMessage();
            connected = false;
            return false;
        }
    }

    // ---------- запросы ----------
    private static int call(String method, String path, StringBuilder out) {
        try {
            if (!ensureToken()) return -1;
            HttpURLConnection c = (HttpURLConnection) URI.create("https://api.spotify.com/v1" + path).toURL().openConnection();
            c.setRequestMethod(method);
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setRequestProperty("Authorization", "Bearer " + access);
            if (!method.equals("GET")) {
                c.setDoOutput(true);
                c.setFixedLengthStreamingMode(0);
            }
            int code = c.getResponseCode();
            if (out != null && code == 200) out.append(new String(c.getInputStream().readAllBytes(), StandardCharsets.UTF_8));
            return code;
        } catch (Exception e) {
            return -2;
        }
    }

    private static void startPolling() {
        if (polling) return;
        polling = true;
        connected = true;
        Thread t = new Thread(() -> {
            while (polling) {
                refreshState();
                try {
                    Thread.sleep(2000);
                } catch (InterruptedException e) {
                    return;
                }
            }
        }, "nova-spotify");
        t.setDaemon(true);
        t.start();
    }

    private static void refreshState() {
        StringBuilder sb = new StringBuilder();
        int code = call("GET", "/me/player", sb);
        switch (code) {
            case 200 -> {
                try {
                    JsonObject o = JsonParser.parseString(sb.toString()).getAsJsonObject();
                    isPlaying = o.get("is_playing").getAsBoolean();
                    progress = o.has("progress_ms") && !o.get("progress_ms").isJsonNull() ? o.get("progress_ms").getAsLong() : 0;
                    if (o.has("device") && !o.get("device").isJsonNull()) {
                        var v = o.getAsJsonObject("device").get("volume_percent");
                        volume = v == null || v.isJsonNull() ? -1 : v.getAsInt();
                    }
                    if (o.has("item") && !o.get("item").isJsonNull()) {
                        JsonObject it = o.getAsJsonObject("item");
                        title = it.get("name").getAsString();
                        duration = it.get("duration_ms").getAsLong();
                        StringBuilder a = new StringBuilder();
                        if (it.has("artists")) {
                            JsonArray arr = it.getAsJsonArray("artists");
                            for (int i = 0; i < arr.size(); i++) a.append(i > 0 ? ", " : "").append(arr.get(i).getAsJsonObject().get("name").getAsString());
                        }
                        artist = a.toString();
                    }
                    status = "Подключено";
                } catch (Exception e) {
                    status = "Не разобрал ответ Spotify";
                }
            }
            case 204 -> {
                title = artist = "";
                isPlaying = false;
                status = "Подключено, но Spotify сейчас не запущен. Открой приложение и включи любой трек";
            }
            case 401 -> access = "";
            case 403 -> status = "Spotify запрещает управление (нужен Premium)";
            case 429 -> {
                try {
                    Thread.sleep(5000);
                } catch (InterruptedException ignored) {
                }
            }
            default -> {
            }
        }
    }

    private static void async(String method, String path) {
        Thread t = new Thread(() -> {
            int c = call(method, path, null);
            if (c == 403) status = "Spotify запрещает управление (нужен Premium)";
            else if (c == 404) status = "Нет активного устройства Spotify";
            else refreshState();
        }, "nova-spotify-cmd");
        t.setDaemon(true);
        t.start();
    }

    public static void toggle() {
        async("PUT", isPlaying ? "/me/player/pause" : "/me/player/play");
    }

    public static void next() {
        async("POST", "/me/player/next");
    }

    public static void previous() {
        async("POST", "/me/player/previous");
    }

    public static void setVolume(int pct) {
        volume = Math.max(0, Math.min(100, pct));
        async("PUT", "/me/player/volume?volume_percent=" + volume);
    }
}

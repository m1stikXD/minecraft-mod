package nova.launcher;

import com.google.gson.JsonObject;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.UUID;

/** Вход через Ely.by (протокол Yggdrasil, игра подключается к нему через authlib-injector). */
final class Ely {
    static final String AUTH = "https://authserver.ely.by/auth/";
    static final String INJECTOR_META = "https://authserver.ely.by/api/authlib-injector";

    static Config.Account login(String user, String password) throws Exception {
        JsonObject b = new JsonObject();
        b.addProperty("username", user);
        b.addProperty("password", password);
        b.addProperty("clientToken", UUID.randomUUID().toString().replace("-", ""));
        b.addProperty("requestUser", true);
        JsonObject r = call("authenticate", b);
        Config.Account a = new Config.Account();
        a.type = "ely";
        a.mcToken = r.get("accessToken").getAsString();
        a.clientToken = r.get("clientToken").getAsString();
        JsonObject p = r.getAsJsonObject("selectedProfile");
        if (p == null) throw new IOException("На аккаунте Ely.by нет игрового профиля.");
        a.uuid = p.get("id").getAsString();
        a.name = p.get("name").getAsString();
        a.mcExpires = Long.MAX_VALUE;
        return a;
    }

    static final int PORT = 8765;
    static final String REDIRECT = "http://localhost:" + PORT;
    private static final String TOKEN = "https://account.ely.by/api/oauth2/v1/token";
    private static final String SCOPE = "account_info minecraft_server_session offline_access";

    /** Вход через сайт Ely.by (OAuth2): открывается браузер, где ты уже авторизован. */
    static Config.Account loginBrowser(String clientId, String secret, Consumer<String> openUrl) throws Exception {
        HttpServer server;
        try {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), PORT), 0);
        } catch (IOException e) {
            throw new IOException("Порт " + PORT + " занят. Закрой программу, которая его использует.");
        }
        CompletableFuture<String> code = new CompletableFuture<>();
        server.createContext("/", ex -> {
            Map<String, String> q = new HashMap<>();
            String raw = ex.getRequestURI().getRawQuery();
            if (raw != null) for (String kv : raw.split("&")) {
                int i = kv.indexOf('=');
                if (i > 0) q.put(URLDecoder.decode(kv.substring(0, i), StandardCharsets.UTF_8),
                        URLDecoder.decode(kv.substring(i + 1), StandardCharsets.UTF_8));
            }
            String text = q.containsKey("code") ? "Вход выполнен. Эту вкладку можно закрыть."
                    : q.containsKey("error") ? "Ошибка входа: " + q.getOrDefault("error_description", q.get("error"))
                    : "Ожидание входа...";
            byte[] page = ("<html><head><meta charset=utf-8></head><body style='font-family:sans-serif;"
                    + "background:#111;color:#eee;text-align:center;padding-top:80px'><h2>"
                    + text.replace("<", "&lt;") + "</h2></body></html>").getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "text/html; charset=utf-8");
            ex.sendResponseHeaders(200, page.length);
            try (OutputStream o = ex.getResponseBody()) {
                o.write(page);
            }
            if (q.containsKey("code")) code.complete(q.get("code"));
            else if (q.containsKey("error"))
                code.completeExceptionally(new IOException(q.getOrDefault("error_description", q.get("error"))));
        });
        server.start();
        try {
            openUrl.accept("https://account.ely.by/oauth2/v1?client_id=" + Http.enc(clientId)
                    + "&redirect_uri=" + Http.enc(REDIRECT) + "&response_type=code&scope=" + Http.enc(SCOPE));
            String c = code.get(5, TimeUnit.MINUTES);
            JsonObject tok = Http.postForm(TOKEN, Map.of("client_id", clientId, "client_secret", secret,
                    "redirect_uri", REDIRECT, "grant_type", "authorization_code", "code", c));
            Config.Account a = new Config.Account();
            a.type = "ely";
            applyToken(a, tok);
            JsonObject info = Http.getJson("https://account.ely.by/api/account/v1/info",
                    "Authorization", "Bearer " + a.mcToken);
            a.uuid = info.get("uuid").getAsString().replace("-", "");
            a.name = info.get("username").getAsString();
            return a;
        } finally {
            server.stop(0);
        }
    }

    private static void applyToken(Config.Account a, JsonObject tok) {
        a.mcToken = tok.get("access_token").getAsString();
        if (tok.has("refresh_token")) a.refreshToken = tok.get("refresh_token").getAsString();
        long sec = tok.has("expires_in") ? tok.get("expires_in").getAsLong() : 3600;
        a.mcExpires = System.currentTimeMillis() + sec * 1000;
    }

    static void refresh(Config.Account a, String clientId, String secret) throws Exception {
        if (a.refreshToken != null && !a.refreshToken.isEmpty()) { // аккаунт, вошедший через сайт
            if (System.currentTimeMillis() < a.mcExpires - 60_000) return;
            JsonObject tok = Http.postForm(TOKEN, Map.of("client_id", clientId, "client_secret", secret,
                    "grant_type", "refresh_token", "refresh_token", a.refreshToken));
            applyToken(a, tok);
            return;
        }
        refresh(a);
    }

    static void refresh(Config.Account a) throws Exception {
        JsonObject b = new JsonObject();
        b.addProperty("accessToken", a.mcToken);
        b.addProperty("clientToken", a.clientToken);
        JsonObject r = call("refresh", b);
        a.mcToken = r.get("accessToken").getAsString();
        if (r.has("clientToken")) a.clientToken = r.get("clientToken").getAsString();
    }

    private static JsonObject call(String method, JsonObject body) throws Exception {
        try {
            return Http.postJson(AUTH + method, body);
        } catch (IOException e) {
            String m = String.valueOf(e.getMessage());
            if (m.toLowerCase().contains("two factor"))
                throw new IOException("Включена двухфакторная защита. Введи пароль в виде: пароль:код");
            if (m.contains("401") || m.contains("403"))
                throw new IOException("Ely.by: неверный логин или пароль.");
            throw e;
        }
    }
}

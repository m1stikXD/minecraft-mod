package nova.launcher;

import com.google.gson.JsonArray;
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

/** Вход через аккаунт Microsoft: браузер, затем Xbox Live, XSTS и Minecraft Services. */
final class Auth {
    private static final String SCOPE = "XboxLive.signin offline_access";
    private static final String TOKEN_URL = "https://login.live.com/oauth20_token.srf";

    static Config.Account login(String clientId, Consumer<String> openUrl) throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        CompletableFuture<String> code = new CompletableFuture<>();
        server.createContext("/", ex -> {
            Map<String, String> q = query(ex.getRequestURI());
            String text = q.containsKey("code") ? "Вход выполнен. Эту вкладку можно закрыть."
                    : q.containsKey("error") ? "Ошибка входа: " + q.getOrDefault("error_description", q.get("error"))
                    : "Ожидание входа...";
            byte[] page = ("<html><head><meta charset=utf-8></head><body style='font-family:sans-serif;"
                    + "background:#111;color:#eee;text-align:center;padding-top:80px'><h2>" + escape(text)
                    + "</h2></body></html>").getBytes(StandardCharsets.UTF_8);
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
            String redirect = "http://localhost:" + server.getAddress().getPort();
            openUrl.accept("https://login.live.com/oauth20_authorize.srf?client_id=" + Http.enc(clientId)
                    + "&response_type=code&redirect_uri=" + Http.enc(redirect)
                    + "&scope=" + Http.enc(SCOPE) + "&prompt=select_account");
            String c = code.get(5, TimeUnit.MINUTES);
            JsonObject tok = Http.postForm(TOKEN_URL, Map.of("client_id", clientId, "code", c,
                    "grant_type", "authorization_code", "redirect_uri", redirect, "scope", SCOPE));
            Config.Account a = new Config.Account();
            fill(a, tok);
            return a;
        } finally {
            server.stop(0);
        }
    }

    static void ensureFresh(String clientId, Config.Account a) throws Exception {
        if (System.currentTimeMillis() < a.mcExpires - 60_000) return;
        JsonObject tok = Http.postForm(TOKEN_URL, Map.of("client_id", clientId, "grant_type", "refresh_token",
                "refresh_token", a.refreshToken, "scope", SCOPE));
        fill(a, tok);
    }

    private static void fill(Config.Account a, JsonObject tok) throws Exception {
        String ms = tok.get("access_token").getAsString();
        if (tok.has("refresh_token")) a.refreshToken = tok.get("refresh_token").getAsString();

        JsonObject props = new JsonObject();
        props.addProperty("AuthMethod", "RPS");
        props.addProperty("SiteName", "user.auth.xboxlive.com");
        props.addProperty("RpsTicket", "d=" + ms);
        JsonObject body = new JsonObject();
        body.add("Properties", props);
        body.addProperty("RelyingParty", "http://auth.xboxlive.com");
        body.addProperty("TokenType", "JWT");
        JsonObject xbl = Http.postJson("https://user.auth.xboxlive.com/user/authenticate", body);
        String xblToken = xbl.get("Token").getAsString();
        String uhs = xbl.getAsJsonObject("DisplayClaims").getAsJsonArray("xui").get(0).getAsJsonObject()
                .get("uhs").getAsString();

        JsonObject xp = new JsonObject();
        xp.addProperty("SandboxId", "RETAIL");
        JsonArray tokens = new JsonArray();
        tokens.add(xblToken);
        xp.add("UserTokens", tokens);
        JsonObject xb = new JsonObject();
        xb.add("Properties", xp);
        xb.addProperty("RelyingParty", "rp://api.minecraftservices.com/");
        xb.addProperty("TokenType", "JWT");
        String xsts;
        try {
            xsts = Http.postJson("https://xsts.auth.xboxlive.com/xsts/authorize", xb).get("Token").getAsString();
        } catch (IOException e) {
            String m = String.valueOf(e.getMessage());
            if (m.contains("2148916233")) throw new IOException("У этого аккаунта Microsoft нет профиля Xbox. Создай его на xbox.com.");
            if (m.contains("2148916238")) throw new IOException("Детский аккаунт: нужно добавить его в семью Microsoft.");
            throw e;
        }

        JsonObject mc = new JsonObject();
        mc.addProperty("identityToken", "XBL3.0 x=" + uhs + ";" + xsts);
        JsonObject login = Http.postJson("https://api.minecraftservices.com/authentication/login_with_xbox", mc);
        a.mcToken = login.get("access_token").getAsString();
        a.mcExpires = System.currentTimeMillis() + login.get("expires_in").getAsLong() * 1000;

        try {
            JsonObject prof = Http.getJson("https://api.minecraftservices.com/minecraft/profile",
                    "Authorization", "Bearer " + a.mcToken);
            a.uuid = prof.get("id").getAsString();
            a.name = prof.get("name").getAsString();
        } catch (IOException e) {
            if (String.valueOf(e.getMessage()).contains("404"))
                throw new IOException("На этом аккаунте нет купленной Minecraft: Java Edition.");
            throw e;
        }
    }

    private static Map<String, String> query(URI uri) {
        Map<String, String> m = new HashMap<>();
        String q = uri.getRawQuery();
        if (q == null) return m;
        for (String part : q.split("&")) {
            int i = part.indexOf('=');
            if (i > 0) m.put(URLDecoder.decode(part.substring(0, i), StandardCharsets.UTF_8),
                    URLDecoder.decode(part.substring(i + 1), StandardCharsets.UTF_8));
        }
        return m;
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}

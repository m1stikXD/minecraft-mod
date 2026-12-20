package nova.launcher;

import com.google.gson.JsonObject;

import java.io.IOException;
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

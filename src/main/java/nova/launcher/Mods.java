package nova.launcher;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/** Поиск и установка модов с Modrinth и CurseForge. */
final class Mods {
    record Hit(String source, String id, String title, String desc, String url) {
    }

    static List<Hit> search(String source, String curseKey, String query, String mc, String loader) throws Exception {
        return source.equals("CurseForge") ? searchCurse(curseKey, query, mc, loader) : searchModrinth(query, mc, loader);
    }

    static void install(Hit h, String curseKey, String mc, String loader, Path mods, Consumer<String> log) throws Exception {
        Files.createDirectories(mods);
        if (h.source().equals("CurseForge")) installCurse(curseKey, h.id(), mc, loader, mods, log, new HashSet<>(), 0);
        else installModrinth(h.id(), mc, loader, mods, log, new HashSet<>(), 0);
    }

    // ---------- ресурспаки и шейдеры (Modrinth) ----------

    static List<Hit> searchPacks(String q, String mc, String type) throws Exception {
        String facets = "[[\"project_type:" + type + "\"],[\"versions:" + mc + "\"]]";
        JsonObject r = Http.getJson("https://api.modrinth.com/v2/search?limit=25&query=" + Http.enc(q)
                + "&facets=" + Http.enc(facets));
        List<Hit> out = new ArrayList<>();
        for (JsonElement e : r.getAsJsonArray("hits")) {
            JsonObject o = e.getAsJsonObject();
            out.add(new Hit("Modrinth", o.get("project_id").getAsString(), o.get("title").getAsString(),
                    o.get("description").getAsString(), "https://modrinth.com/" + type + "/" + o.get("slug").getAsString()));
        }
        return out;
    }

    static void installPack(Hit h, String mc, Path dir, Consumer<String> log) throws Exception {
        Files.createDirectories(dir);
        JsonArray vs = JsonParser.parseString(Http.get("https://api.modrinth.com/v2/project/" + h.id()
                + "/version?game_versions=" + Http.enc("[\"" + mc + "\"]"))).getAsJsonArray();
        if (vs.isEmpty()) throw new IOException("Нет версии для " + mc + ".");
        JsonObject file = null;
        for (JsonElement f : vs.get(0).getAsJsonObject().getAsJsonArray("files")) {
            JsonObject o = f.getAsJsonObject();
            if (file == null || o.get("primary").getAsBoolean()) file = o;
        }
        String name = file.get("filename").getAsString();
        log.accept("Скачиваю " + name + "...");
        Http.download(file.get("url").getAsString(), dir.resolve(name), file.getAsJsonObject("hashes").get("sha1").getAsString());
        log.accept("Готово: " + name);
    }

    // ---------- Modrinth ----------

    private static List<Hit> searchModrinth(String q, String mc, String loader) throws Exception {
        String facets = "[[\"project_type:mod\"],[\"versions:" + mc + "\"],[\"categories:" + loader + "\"]]";
        JsonObject r = Http.getJson("https://api.modrinth.com/v2/search?limit=25&query=" + Http.enc(q)
                + "&facets=" + Http.enc(facets));
        List<Hit> out = new ArrayList<>();
        for (JsonElement e : r.getAsJsonArray("hits")) {
            JsonObject o = e.getAsJsonObject();
            out.add(new Hit("Modrinth", o.get("project_id").getAsString(), o.get("title").getAsString(),
                    o.get("description").getAsString(), "https://modrinth.com/mod/" + o.get("slug").getAsString()));
        }
        return out;
    }

    private static void installModrinth(String project, String mc, String loader, Path mods, Consumer<String> log,
                                        Set<String> seen, int depth) throws Exception {
        if (!seen.add(project) || depth > 3) return;
        JsonArray vs = JsonParser.parseString(Http.get("https://api.modrinth.com/v2/project/" + project
                + "/version?game_versions=" + Http.enc("[\"" + mc + "\"]")
                + "&loaders=" + Http.enc("[\"" + loader + "\"]"))).getAsJsonArray();
        if (vs.isEmpty()) throw new IOException("Нет версии для " + mc + " (" + loader + ").");
        JsonObject v = vs.get(0).getAsJsonObject();
        JsonObject file = null;
        for (JsonElement f : v.getAsJsonArray("files")) {
            JsonObject o = f.getAsJsonObject();
            if (file == null || o.get("primary").getAsBoolean()) file = o;
        }
        String name = file.get("filename").getAsString();
        log.accept("Скачиваю " + name + "...");
        Http.download(file.get("url").getAsString(), mods.resolve(name), file.getAsJsonObject("hashes").get("sha1").getAsString());
        for (JsonElement d : v.getAsJsonArray("dependencies")) {
            JsonObject dep = d.getAsJsonObject();
            if (!dep.get("dependency_type").getAsString().equals("required") || dep.get("project_id").isJsonNull()) continue;
            String pid = dep.get("project_id").getAsString();
            if (pid.equals("P7dR8mSH")) continue; // Fabric API ставится отдельно
            try {
                installModrinth(pid, mc, loader, mods, log, seen, depth + 1);
            } catch (Exception ex) {
                log.accept("Не удалось поставить зависимость " + pid + ": " + ex.getMessage());
            }
        }
    }

    // ---------- CurseForge ----------

    private static int curseLoader(String loader) {
        return loader.equals("fabric") ? 4 : 6;
    }

    private static String[] curseHeaders(String key) throws IOException {
        if (key == null || key.isBlank())
            throw new IOException("Для CurseForge нужен API-ключ: получи его на console.curseforge.com и вставь в «Настройках».");
        return new String[]{"x-api-key", key, "Accept", "application/json"};
    }

    private static List<Hit> searchCurse(String key, String q, String mc, String loader) throws Exception {
        JsonObject r = Http.getJson("https://api.curseforge.com/v1/mods/search?gameId=432&classId=6&pageSize=25"
                + "&sortField=2&sortOrder=desc&gameVersion=" + Http.enc(mc) + "&modLoaderType=" + curseLoader(loader)
                + "&searchFilter=" + Http.enc(q), curseHeaders(key));
        List<Hit> out = new ArrayList<>();
        for (JsonElement e : r.getAsJsonArray("data")) {
            JsonObject o = e.getAsJsonObject();
            String url = o.has("links") && o.getAsJsonObject("links").has("websiteUrl")
                    ? o.getAsJsonObject("links").get("websiteUrl").getAsString() : "https://www.curseforge.com";
            out.add(new Hit("CurseForge", o.get("id").getAsString(), o.get("name").getAsString(),
                    o.get("summary").getAsString(), url));
        }
        return out;
    }

    private static void installCurse(String key, String modId, String mc, String loader, Path mods, Consumer<String> log,
                                     Set<String> seen, int depth) throws Exception {
        if (!seen.add(modId) || depth > 3) return;
        JsonObject r = Http.getJson("https://api.curseforge.com/v1/mods/" + modId + "/files?pageSize=1&gameVersion="
                + Http.enc(mc) + "&modLoaderType=" + curseLoader(loader), curseHeaders(key));
        JsonArray files = r.getAsJsonArray("data");
        if (files.isEmpty()) throw new IOException("Нет файла для " + mc + " (" + loader + ").");
        JsonObject f = files.get(0).getAsJsonObject();
        String name = f.get("fileName").getAsString();
        if (f.get("downloadUrl").isJsonNull()) {
            throw new IOException("Автор запретил скачивание в сторонних лаунчерах: " + name
                    + ". Скачай файл вручную на сайте CurseForge и положи в папку модов.");
        }
        log.accept("Скачиваю " + name + "...");
        Http.download(f.get("downloadUrl").getAsString(), mods.resolve(name), null);
        if (f.has("dependencies")) {
            for (JsonElement d : f.getAsJsonArray("dependencies")) {
                JsonObject dep = d.getAsJsonObject();
                if (dep.get("relationType").getAsInt() != 3) continue;
                try {
                    installCurse(key, dep.get("modId").getAsString(), mc, loader, mods, log, seen, depth + 1);
                } catch (Exception ex) {
                    log.accept("Не удалось поставить зависимость " + dep.get("modId").getAsString() + ": " + ex.getMessage());
                }
            }
        }
    }
}

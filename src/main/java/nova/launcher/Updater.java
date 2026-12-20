package nova.launcher;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;

/** Автообновление лаунчера: сверяет сборку с релизом launcher-latest и ставит новую поверх (Windows). */
final class Updater {
    static final String REPO = "m1stikXD/minecraft-mod";
    static final String PAGE = "https://github.com/" + REPO + "/releases/tag/launcher-latest";

    /** Идентификатор текущей сборки (его пишет CI в build.txt). Пусто, если запуск из исходников. */
    static String current() {
        try (InputStream in = Updater.class.getResourceAsStream("/build.txt")) {
            return in == null ? "" : new String(in.readAllBytes(), StandardCharsets.UTF_8).trim();
        } catch (Exception e) {
            return "";
        }
    }

    static JsonObject release() throws Exception {
        return Http.getJson("https://api.github.com/repos/" + REPO + "/releases/tags/launcher-latest",
                "Accept", "application/vnd.github+json");
    }

    /** Возвращает релиз, если он новее текущей сборки, иначе null. */
    static JsonObject check() {
        try {
            String cur = current();
            if (cur.isEmpty()) return null;
            JsonObject r = release();
            String remote = r.has("target_commitish") ? r.get("target_commitish").getAsString() : "";
            return remote.isEmpty() || remote.equals(cur) ? null : r;
        } catch (Exception e) {
            return null;
        }
    }

    static String assetUrl(JsonObject rel, String name) {
        JsonArray a = rel.getAsJsonArray("assets");
        for (JsonElement e : a) {
            JsonObject o = e.getAsJsonObject();
            if (o.get("name").getAsString().equals(name)) return o.get("browser_download_url").getAsString();
        }
        return null;
    }

    /** Корень установленного лаунчера (папка с NovaLauncher.exe) или null, если запуск не из сборки. */
    static Path appDir() {
        Path home = Path.of(System.getProperty("java.home"));
        Path dir = home.getParent();
        return dir != null && Files.exists(dir.resolve("NovaLauncher.exe")) ? dir : null;
    }

    /** Удаляет остатки обновления (архив, распакованную папку, скрипт). Вызывается при старте. */
    static void cleanup() {
        Path work = Config.ROOT.resolve("update");
        if (!Files.exists(work)) return;
        try (java.util.stream.Stream<Path> w = Files.walk(work)) {
            w.sorted(java.util.Comparator.reverseOrder()).forEach(f -> {
                try {
                    Files.deleteIfExists(f);
                } catch (Exception ignored) {
                }
            });
        } catch (Exception ignored) {
        }
    }

    static boolean canSelfUpdate() {
        return Game.os().equals("windows") && appDir() != null;
    }

    /** Скачивает архив, пишет скрипт, который после выхода распакует его поверх и запустит лаунчер. */
    static void apply(JsonObject rel, Consumer<String> log) throws Exception {
        String url = assetUrl(rel, "NovaLauncher-windows.zip");
        if (url == null) throw new Exception("В релизе нет архива для Windows.");
        Path work = Config.ROOT.resolve("update");
        Files.createDirectories(work);
        Path zip = work.resolve("NovaLauncher-windows.zip");
        Files.deleteIfExists(zip);
        log.accept("Скачиваю обновление лаунчера...");
        Http.download(url, zip, null);
        Path app = appDir();
        Path bat = work.resolve("update.bat");
        Path x = work.resolve("x");
        String s = "@echo off\r\n"
                + "ping -n 4 127.0.0.1 >nul\r\n"
                + "rmdir /s /q \"" + x + "\" 2>nul\r\n"
                + "powershell -NoProfile -Command \"Expand-Archive -Force -LiteralPath '" + zip + "' -DestinationPath '" + x + "'\"\r\n"
                + "if not exist \"" + x.resolve("NovaLauncher").resolve("NovaLauncher.exe") + "\" goto fail\r\n"
                // старая версия: убираем её библиотеки и рантайм, потом кладём новые
                + "rmdir /s /q \"" + app.resolve("app") + "\" 2>nul\r\n"
                + "rmdir /s /q \"" + app.resolve("runtime") + "\" 2>nul\r\n"
                + "xcopy /E /Y /I /Q \"" + x.resolve("NovaLauncher") + "\\*\" \"" + app + "\\\" >nul\r\n"
                + ":fail\r\n"
                // архив и временные файлы больше не нужны
                + "rmdir /s /q \"" + x + "\" 2>nul\r\n"
                + "del /f /q \"" + zip + "\" 2>nul\r\n"
                + "start \"\" \"" + app.resolve("NovaLauncher.exe") + "\"\r\n"
                + "(goto) 2>nul & del /f /q \"%~f0\"\r\n";
        Files.writeString(bat, s);
        log.accept("Перезапускаю лаунчер для обновления...");
        new ProcessBuilder("cmd", "/c", "start", "\"\"", "/min", bat.toString()).start();
        System.exit(0);
    }
}

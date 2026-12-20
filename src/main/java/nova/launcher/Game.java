package nova.launcher;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Установка версии Minecraft (с Fabric и модом) и сборка команды запуска. */
final class Game {
    static final String MIN_VERSION = "1.16.5";
    static final String MOD_VERSION = "1.21.11";
    static final String MOD_URL_FABRIC =
            "https://github.com/m1stikXD/minecraft-mod/releases/download/mod-1.21.11/novavisuals-1.21.11.jar";
    static final String MOD_URL_NEOFORGE =
            "https://github.com/m1stikXD/minecraft-mod/releases/download/mod-1.21.11-neoforge/novavisuals-1.21.11-neoforge.jar";

    /** Имя выбранной сборки; пусто — стандартная папка «версия-загрузчик». */
    static volatile String profileName = "";

    static Path instanceDir(String mc, String loader) {
        if (profileName != null && !profileName.isBlank())
            return Config.ROOT.resolve("instances").resolve("p-" + profileName.trim().replaceAll("[^\\p{L}\\p{N}_-]", "_"));
        return Config.ROOT.resolve("instances").resolve(mc + "-" + loader);
    }

    private final Path root = Config.ROOT;
    private final Consumer<String> log;

    Game(Consumer<String> log) {
        this.log = log;
    }

    static final class Spec {
        JsonObject json;
        String versionId;
        String mc;
        List<Path> classpath = new ArrayList<>();
        Path nativesDir;
        Path gameDir;
        String assetsIndex;
        String loggingArg = "";
    }

    // ---------- платформа ----------

    static String os() {
        String n = System.getProperty("os.name").toLowerCase();
        return n.contains("win") ? "windows" : n.contains("mac") ? "osx" : "linux";
    }

    private static boolean is64() {
        return System.getProperty("os.arch").contains("64");
    }

    private static boolean ruleMatches(JsonObject rule) {
        if (rule.has("os")) {
            JsonObject o = rule.getAsJsonObject("os");
            if (o.has("name") && !o.get("name").getAsString().equals(os())) return false;
            if (o.has("arch") && o.get("arch").getAsString().equals("x86") && is64()) return false;
        }
        if (rule.has("features")) {
            for (var e : rule.getAsJsonObject("features").entrySet()) {
                if (e.getValue().getAsBoolean()) return false;
            }
        }
        return true;
    }

    private static boolean allowed(JsonArray rules) {
        if (rules == null || rules.isEmpty()) return true;
        boolean ok = false;
        for (JsonElement el : rules) {
            JsonObject r = el.getAsJsonObject();
            if (ruleMatches(r)) ok = r.get("action").getAsString().equals("allow");
        }
        return ok;
    }

    // ---------- версии ----------

    private JsonObject manifest() throws Exception {
        Path f = root.resolve("version_manifest.json");
        try {
            String body = Http.get("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json");
            Files.createDirectories(root);
            Files.writeString(f, body);
        } catch (Exception e) {
            if (!Files.exists(f)) throw e;
        }
        return JsonParser.parseString(Files.readString(f)).getAsJsonObject();
    }

    /** Релизы от новых к старым, до MIN_VERSION включительно. */
    List<String> releases() throws Exception {
        List<String> out = new ArrayList<>();
        for (JsonElement e : manifest().getAsJsonArray("versions")) {
            JsonObject o = e.getAsJsonObject();
            if (!o.get("type").getAsString().equals("release")) continue;
            String id = o.get("id").getAsString();
            out.add(id);
            if (id.equals(MIN_VERSION)) break;
        }
        return out;
    }

    private JsonObject vanilla(String id) throws Exception {
        Path f = root.resolve("versions").resolve(id).resolve(id + ".json");
        if (!Files.exists(f)) {
            String url = null;
            for (JsonElement e : manifest().getAsJsonArray("versions")) {
                JsonObject o = e.getAsJsonObject();
                if (o.get("id").getAsString().equals(id)) url = o.get("url").getAsString();
            }
            if (url == null) throw new Exception("Версия не найдена: " + id);
            Http.download(url, f, null);
        }
        return JsonParser.parseString(Files.readString(f)).getAsJsonObject();
    }

    private JsonObject fabricProfile(String mc) throws Exception {
        JsonArray loaders = JsonParser.parseString(Http.get("https://meta.fabricmc.net/v2/versions/loader/" + mc))
                .getAsJsonArray();
        if (loaders.isEmpty()) throw new Exception("Для " + mc + " нет Fabric.");
        String ver = null;
        for (JsonElement e : loaders) {
            JsonObject l = e.getAsJsonObject().getAsJsonObject("loader");
            if (l.get("stable").getAsBoolean()) {
                ver = l.get("version").getAsString();
                break;
            }
        }
        if (ver == null) ver = loaders.get(0).getAsJsonObject().getAsJsonObject("loader").get("version").getAsString();
        String body = Http.get("https://meta.fabricmc.net/v2/versions/loader/" + mc + "/" + ver + "/profile/json");
        JsonObject p = JsonParser.parseString(body).getAsJsonObject();
        String id = p.get("id").getAsString();
        Path f = root.resolve("versions").resolve(id).resolve(id + ".json");
        Files.createDirectories(f.getParent());
        Files.writeString(f, body);
        return p;
    }

    /** Урезанная Java лаунчера может не содержать модулей, нужных игре (java.instrument для authlib и т.д.). */
    private static boolean hasModules(String java) {
        try {
            Process pr = new ProcessBuilder(java, "--list-modules").redirectErrorStream(true).start();
            String out = new String(pr.getInputStream().readAllBytes());
            pr.waitFor();
            for (String m : new String[]{"java.instrument", "java.management", "java.naming", "jdk.unsupported",
                    "java.xml", "jdk.zipfs", "jdk.crypto.ec"})
                if (!out.contains(m)) return false;
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static String javaName() {
        return os().equals("windows") ? "java.exe" : "java";
    }

    private static Path findJavaIn(Path dir) {
        if (!Files.isDirectory(dir)) return null;
        try (java.util.stream.Stream<Path> w = Files.walk(dir, 6)) {
            return w.filter(f -> f.getFileName().toString().equals(javaName())
                    && f.getParent() != null && f.getParent().getFileName().toString().equals("bin")
                    && Files.isRegularFile(f)).findFirst().orElse(null);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Ищет рабочую Java: путь из настроек, встроенная в лаунчер, ранее скачанная.
     * Если ничего нет (например, в сборке нет java.exe), скачивает Temurin JRE 21 в ~/.novalauncher/java.
     */
    static String resolveJava(String configured, Consumer<String> log) throws Exception {
        if (configured != null && !configured.isBlank()) {
            if (Files.isRegularFile(Path.of(configured))) return configured;
            log.accept("Java из настроек не найдена: " + configured + ". Ищу другую...");
        }
        Path bundled = Path.of(System.getProperty("java.home"), "bin", javaName());
        if (Files.isRegularFile(bundled)) {
            if (hasModules(bundled.toString())) return bundled.toString();
            log.accept("В Java лаунчера не хватает модулей для игры, использую полную Java.");
        }
        Path dir = Config.ROOT.resolve("java");
        Path found = findJavaIn(dir);
        if (found != null) return found.toString();

        log.accept("Java не найдена, скачиваю Java 21 (около 50 МБ), это один раз...");
        String arch = System.getProperty("os.arch").toLowerCase();
        arch = (arch.contains("aarch64") || arch.contains("arm64")) ? "aarch64" : "x64";
        String os = os().equals("windows") ? "windows" : os().equals("osx") ? "mac" : "linux";
        boolean zip = os.equals("windows");
        String url = "https://api.adoptium.net/v3/binary/latest/21/ga/" + os + "/" + arch
                + "/jre/hotspot/normal/eclipse";
        Path arc = Config.ROOT.resolve("java-download" + (zip ? ".zip" : ".tar.gz"));
        Files.deleteIfExists(arc);
        Http.download(url, arc, null);
        Files.createDirectories(dir);
        if (zip) {
            Path base = dir.toAbsolutePath().normalize();
            try (ZipFile z = new ZipFile(arc.toFile())) {
                java.util.Enumeration<? extends ZipEntry> en = z.entries();
                while (en.hasMoreElements()) {
                    ZipEntry e = en.nextElement();
                    Path out = base.resolve(e.getName()).normalize();
                    if (!out.startsWith(base)) continue;
                    if (e.isDirectory()) {
                        Files.createDirectories(out);
                    } else {
                        Files.createDirectories(out.getParent());
                        try (InputStream in = z.getInputStream(e)) {
                            Files.copy(in, out, StandardCopyOption.REPLACE_EXISTING);
                        }
                    }
                }
            }
        } else {
            Process pr = new ProcessBuilder("tar", "-xzf", arc.toString(), "-C", dir.toString())
                    .redirectErrorStream(true).start();
            pr.getInputStream().readAllBytes();
            if (pr.waitFor() != 0) throw new Exception("Не удалось распаковать Java (tar).");
        }
        Files.deleteIfExists(arc);
        found = findJavaIn(dir);
        if (found == null) throw new Exception("Java скачана, но java не найдена в архиве.");
        if (!os.equals("windows")) found.toFile().setExecutable(true);
        log.accept("Java установлена: " + found);
        return found.toString();
    }

    private static String defaultJava() {
        return Path.of(System.getProperty("java.home"), "bin", os().equals("windows") ? "java.exe" : "java").toString();
    }

    private JsonObject neoforgeProfile(String mc) throws Exception {
        String[] parts = mc.split("\\.");
        int minor = Integer.parseInt(parts[1]);
        int patch = parts.length > 2 ? Integer.parseInt(parts[2]) : 0;
        if (minor < 20 || (minor == 20 && patch < 2)) throw new Exception("NeoForge есть только для 1.20.2 и новее.");
        String prefix = minor + "." + patch + ".";
        String meta = Http.get("https://maven.neoforged.net/releases/net/neoforged/neoforge/maven-metadata.xml");
        Matcher m = Pattern.compile("<version>([^<]+)</version>").matcher(meta);
        List<String> all = new ArrayList<>();
        while (m.find()) if (m.group(1).startsWith(prefix)) all.add(m.group(1));
        if (all.isEmpty()) throw new Exception("Для " + mc + " нет NeoForge.");
        String chosen = all.get(all.size() - 1);
        for (int i = all.size() - 1; i >= 0; i--) {
            if (!all.get(i).contains("beta")) {
                chosen = all.get(i);
                break;
            }
        }
        String id = "neoforge-" + chosen;
        Path f = root.resolve("versions").resolve(id).resolve(id + ".json");
        if (!Files.exists(f)) {
            log.accept("Устанавливаю NeoForge " + chosen + " (первый раз это долго)...");
            Path inst = root.resolve("installers").resolve("neoforge-" + chosen + "-installer.jar");
            Http.download("https://maven.neoforged.net/releases/net/neoforged/neoforge/" + chosen
                    + "/neoforge-" + chosen + "-installer.jar", inst, null);
            Path profiles = root.resolve("launcher_profiles.json");
            if (!Files.exists(profiles)) Files.writeString(profiles, "{\"profiles\":{}}");
            Process p = new ProcessBuilder(defaultJava(), "-jar", inst.toString(), "--install-client", root.toString())
                    .redirectErrorStream(true).start();
            try (var r = new java.io.BufferedReader(new java.io.InputStreamReader(p.getInputStream()))) {
                String line;
                while ((line = r.readLine()) != null) log.accept(line);
            }
            if (p.waitFor() != 0 || !Files.exists(f)) throw new Exception("Установщик NeoForge завершился с ошибкой.");
        }
        return JsonParser.parseString(Files.readString(f)).getAsJsonObject();
    }

    private static JsonObject merge(JsonObject parent, JsonObject child) {
        JsonObject r = parent.deepCopy();
        for (var e : child.entrySet()) {
            switch (e.getKey()) {
                case "libraries" -> {
                    JsonArray libs = new JsonArray();
                    Set<String> seen = new HashSet<>();
                    for (JsonArray src : new JsonArray[]{child.getAsJsonArray("libraries"), parent.getAsJsonArray("libraries")}) {
                        for (JsonElement l : src) {
                            String[] n = l.getAsJsonObject().get("name").getAsString().split(":");
                            String key = n[0] + ":" + n[1] + (n.length > 3 ? ":" + n[3] : "");
                            if (seen.add(key)) libs.add(l);
                        }
                    }
                    r.add("libraries", libs);
                }
                case "arguments" -> {
                    JsonObject args = new JsonObject();
                    for (String k : new String[]{"jvm", "game"}) {
                        JsonArray a = new JsonArray();
                        if (parent.has("arguments") && parent.getAsJsonObject("arguments").has(k))
                            a.addAll(parent.getAsJsonObject("arguments").getAsJsonArray(k));
                        if (child.getAsJsonObject("arguments").has(k))
                            a.addAll(child.getAsJsonObject("arguments").getAsJsonArray(k));
                        args.add(k, a);
                    }
                    r.add("arguments", args);
                }
                default -> r.add(e.getKey(), e.getValue());
            }
        }
        return r;
    }

    // ---------- установка ----------

    Spec prepare(String mc, String loader, boolean mod) throws Exception {
        Spec s = new Spec();
        s.mc = mc;
        log.accept("Версия " + mc + (loader.equals("vanilla") ? "" : " + " + loader));
        JsonObject van = vanilla(mc);
        JsonObject v = van;
        s.versionId = mc;
        if (loader.equals("fabric")) {
            JsonObject fp = fabricProfile(mc);
            v = merge(van, fp);
            s.versionId = fp.get("id").getAsString();
        } else if (loader.equals("neoforge")) {
            JsonObject np = neoforgeProfile(mc);
            v = merge(van, np);
            s.versionId = np.get("id").getAsString();
        }
        s.json = v;

        Path clientJar = root.resolve("versions").resolve(mc).resolve(mc + ".jar");
        JsonObject client = van.getAsJsonObject("downloads").getAsJsonObject("client");
        log.accept("Скачиваю игру...");
        Http.download(client.get("url").getAsString(), clientJar, client.get("sha1").getAsString());

        s.nativesDir = root.resolve("natives").resolve(s.versionId);
        Files.createDirectories(s.nativesDir);
        log.accept("Скачиваю библиотеки...");
        for (JsonElement el : v.getAsJsonArray("libraries")) addLibrary(s, el.getAsJsonObject());
        s.classpath.add(clientJar);

        downloadAssets(s, v);

        if (v.has("logging")) {
            JsonObject lc = v.getAsJsonObject("logging").getAsJsonObject("client");
            JsonObject file = lc.getAsJsonObject("file");
            Path lp = root.resolve("assets").resolve("log_configs").resolve(file.get("id").getAsString());
            Http.download(file.get("url").getAsString(), lp, file.get("sha1").getAsString());
            s.loggingArg = lc.get("argument").getAsString().replace("${path}", lp.toString());
        }

        s.gameDir = instanceDir(mc, loader);
        Files.createDirectories(s.gameDir);
        if (!loader.equals("vanilla")) installMods(s, mc, loader, mod);
        return s;
    }

    private void addLibrary(Spec s, JsonObject lib) throws Exception {
        if (lib.has("rules") && !allowed(lib.getAsJsonArray("rules"))) return;
        JsonObject dl = lib.has("downloads") ? lib.getAsJsonObject("downloads") : null;

        if (lib.has("natives") && dl != null && dl.has("classifiers")) {
            JsonObject nat = lib.getAsJsonObject("natives");
            if (nat.has(os())) {
                String cls = nat.get(os()).getAsString().replace("${arch}", is64() ? "64" : "32");
                if (dl.getAsJsonObject("classifiers").has(cls)) {
                    Path p = fetch(dl.getAsJsonObject("classifiers").getAsJsonObject(cls));
                    List<String> exclude = new ArrayList<>();
                    if (lib.has("extract") && lib.getAsJsonObject("extract").has("exclude"))
                        for (JsonElement x : lib.getAsJsonObject("extract").getAsJsonArray("exclude")) exclude.add(x.getAsString());
                    extract(p, s.nativesDir, exclude);
                }
            }
        }
        if (dl != null && dl.has("artifact")) {
            s.classpath.add(fetch(dl.getAsJsonObject("artifact")));
        } else if (dl == null) {
            String[] n = lib.get("name").getAsString().split(":");
            String path = n[0].replace('.', '/') + "/" + n[1] + "/" + n[2] + "/" + n[1] + "-" + n[2]
                    + (n.length > 3 ? "-" + n[3] : "") + ".jar";
            String base = lib.has("url") ? lib.get("url").getAsString() : "https://libraries.minecraft.net/";
            if (!base.endsWith("/")) base += "/";
            Path dest = root.resolve("libraries").resolve(path);
            Http.download(base + path, dest, null);
            s.classpath.add(dest);
        }
    }

    private Path fetch(JsonObject art) throws Exception {
        Path dest = root.resolve("libraries").resolve(art.get("path").getAsString());
        if (art.get("url").getAsString().isEmpty()) return dest; // файл создаёт установщик NeoForge
        Http.download(art.get("url").getAsString(), dest, art.has("sha1") ? art.get("sha1").getAsString() : null);
        return dest;
    }

    private static void extract(Path jar, Path dir, List<String> exclude) throws Exception {
        try (ZipFile zf = new ZipFile(jar.toFile())) {
            var en = zf.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                String name = e.getName();
                if (e.isDirectory() || name.startsWith("META-INF")) continue;
                boolean skip = false;
                for (String x : exclude) if (name.startsWith(x)) skip = true;
                if (skip) continue;
                Path out = dir.resolve(name).normalize();
                if (!out.startsWith(dir)) continue;
                Files.createDirectories(out.getParent());
                try (InputStream in = zf.getInputStream(e)) {
                    Files.copy(in, out, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    private void downloadAssets(Spec s, JsonObject v) throws Exception {
        JsonObject ai = v.getAsJsonObject("assetIndex");
        s.assetsIndex = ai.get("id").getAsString();
        Path idx = root.resolve("assets").resolve("indexes").resolve(s.assetsIndex + ".json");
        Http.download(ai.get("url").getAsString(), idx, ai.get("sha1").getAsString());
        JsonObject objects = JsonParser.parseString(Files.readString(idx)).getAsJsonObject().getAsJsonObject("objects");
        log.accept("Проверяю ресурсы игры (" + objects.size() + " файлов)...");
        ExecutorService pool = Executors.newFixedThreadPool(16);
        try {
            List<Future<?>> fs = new ArrayList<>();
            for (var e : objects.entrySet()) {
                String hash = e.getValue().getAsJsonObject().get("hash").getAsString();
                String h2 = hash.substring(0, 2);
                Path dest = root.resolve("assets").resolve("objects").resolve(h2).resolve(hash);
                fs.add(pool.submit(() -> {
                    Http.download("https://resources.download.minecraft.net/" + h2 + "/" + hash, dest, null);
                    return null;
                }));
            }
            int done = 0;
            for (Future<?> f : fs) {
                f.get();
                if (++done % 500 == 0) log.accept("Ресурсы: " + done + " / " + fs.size());
            }
        } finally {
            pool.shutdown();
        }
    }

    private void installMods(Spec s, String mc, String loader, boolean mod) throws Exception {
        Path mods = s.gameDir.resolve("mods");
        Files.createDirectories(mods);
        if (loader.equals("fabric")) installFabricApi(mods, mc);
        Path novaJar = mods.resolve("novavisuals.jar");
        if (mod && mc.equals(MOD_VERSION)) {
            log.accept("Ставлю мод Nova Visuals...");
            Files.deleteIfExists(novaJar);
            Http.download(loader.equals("neoforge") ? MOD_URL_NEOFORGE : MOD_URL_FABRIC, novaJar, null);
        } else {
            Files.deleteIfExists(novaJar);
        }
    }

    private void installFabricApi(Path mods, String mc) {
        log.accept("Ставлю Fabric API...");
        try {
            String url = "https://api.modrinth.com/v2/project/fabric-api/version?game_versions="
                    + Http.enc("[\"" + mc + "\"]") + "&loaders=" + Http.enc("[\"fabric\"]");
            JsonArray vs = JsonParser.parseString(Http.get(url)).getAsJsonArray();
            if (vs.isEmpty()) {
                log.accept("Fabric API для " + mc + " не найден.");
            } else {
                JsonObject file = null;
                for (JsonElement f : vs.get(0).getAsJsonObject().getAsJsonArray("files")) {
                    JsonObject o = f.getAsJsonObject();
                    if (file == null || o.get("primary").getAsBoolean()) file = o;
                }
                String name = file.get("filename").getAsString();
                try (var st = Files.list(mods)) {
                    for (Path p : (Iterable<Path>) st::iterator) {
                        String fn = p.getFileName().toString();
                        if (fn.startsWith("fabric-api-") && !fn.equals(name)) Files.delete(p);
                    }
                }
                Http.download(file.get("url").getAsString(), mods.resolve(name),
                        file.getAsJsonObject("hashes").get("sha1").getAsString());
            }
        } catch (Exception e) {
            log.accept("Не удалось поставить Fabric API: " + e.getMessage());
        }
    }

    /** Агент authlib-injector нужен для входа через Ely.by. Скачивается один раз. */
    Path ensureAuthlib() throws Exception {
        Path jar = root.resolve("authlib-injector.jar");
        if (Files.exists(jar)) return jar;
        log.accept("Скачиваю authlib-injector...");
        JsonObject rel = Http.getJson("https://api.github.com/repos/yushijinhun/authlib-injector/releases/latest");
        for (JsonElement a : rel.getAsJsonArray("assets")) {
            JsonObject o = a.getAsJsonObject();
            if (o.get("name").getAsString().endsWith(".jar")) {
                Http.download(o.get("browser_download_url").getAsString(), jar, null);
                return jar;
            }
        }
        throw new Exception("Не нашёл authlib-injector в релизах.");
    }

    // ---------- запуск ----------

    List<String> command(Spec s, Config.Account acc, int ramMb, String javaPath, Path authlib) {
        JsonObject v = s.json;
        List<String> cp = new ArrayList<>();
        for (Path p : s.classpath) cp.add(p.toString());

        Map<String, String> vars = new HashMap<>();
        vars.put("auth_player_name", acc.name);
        vars.put("auth_uuid", acc.uuid);
        vars.put("auth_access_token", acc.mcToken);
        vars.put("auth_xuid", "");
        vars.put("clientid", "");
        vars.put("user_type", acc.type.equals("ely") ? "mojang" : "msa");
        vars.put("user_properties", "{}");
        vars.put("version_name", s.versionId);
        vars.put("version_type", "release");
        vars.put("game_directory", s.gameDir.toString());
        vars.put("assets_root", root.resolve("assets").toString());
        vars.put("assets_index_name", s.assetsIndex);
        vars.put("natives_directory", s.nativesDir.toString());
        vars.put("library_directory", root.resolve("libraries").toString());
        vars.put("classpath_separator", File.pathSeparator);
        vars.put("launcher_name", "NovaLauncher");
        vars.put("launcher_version", "0.1");
        vars.put("classpath", String.join(File.pathSeparator, cp));

        List<String> cmd = new ArrayList<>();
        String java = javaPath == null || javaPath.isBlank()
                ? Path.of(System.getProperty("java.home"), "bin", os().equals("windows") ? "java.exe" : "java").toString()
                : javaPath;
        cmd.add(java);
        cmd.add("-Xmx" + ramMb + "M");
        if (os().equals("osx")) cmd.add("-XstartOnFirstThread");
        if (authlib != null) cmd.add("-javaagent:" + authlib + "=" + Ely.INJECTOR_META);
        if (!s.loggingArg.isEmpty()) cmd.add(s.loggingArg);

        JsonObject args = v.getAsJsonObject("arguments");
        List<String> jvm = args != null && args.has("jvm") ? expand(args.getAsJsonArray("jvm"), vars) : new ArrayList<>();
        if (jvm.isEmpty()) {
            jvm.add("-Djava.library.path=" + s.nativesDir);
            jvm.add("-cp");
            jvm.add(vars.get("classpath"));
        }
        cmd.addAll(jvm);
        cmd.add(v.get("mainClass").getAsString());
        if (args != null && args.has("game")) cmd.addAll(expand(args.getAsJsonArray("game"), vars));
        else for (String a : v.get("minecraftArguments").getAsString().split(" ")) cmd.add(subst(a, vars));
        return cmd;
    }

    private static List<String> expand(JsonArray arr, Map<String, String> vars) {
        List<String> out = new ArrayList<>();
        for (JsonElement el : arr) {
            if (el.isJsonPrimitive()) {
                out.add(subst(el.getAsString(), vars));
                continue;
            }
            JsonObject o = el.getAsJsonObject();
            if (o.has("rules") && !allowed(o.getAsJsonArray("rules"))) continue;
            JsonElement val = o.get("value");
            if (val.isJsonArray()) for (JsonElement x : val.getAsJsonArray()) out.add(subst(x.getAsString(), vars));
            else out.add(subst(val.getAsString(), vars));
        }
        return out;
    }

    private static String subst(String s, Map<String, String> vars) {
        for (var e : vars.entrySet()) s = s.replace("${" + e.getKey() + "}", e.getValue());
        return s;
    }
}

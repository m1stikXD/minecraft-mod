package nova.launcher;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.Map;
import java.util.stream.Collectors;

final class Http {
    private static final HttpClient C = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(20)).build();

    static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private static HttpRequest.Builder req(String url, String... headers) {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofMinutes(2))
                .header("User-Agent", "NovaLauncher/0.1");
        for (int i = 0; i + 1 < headers.length; i += 2) b.header(headers[i], headers[i + 1]);
        return b;
    }

    private static String send(HttpRequest r) throws IOException, InterruptedException {
        HttpResponse<String> resp = C.send(r, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() / 100 != 2) {
            String body = resp.body();
            if (body.length() > 400) body = body.substring(0, 400);
            throw new IOException("HTTP " + resp.statusCode() + " " + r.uri().getHost() + " " + body);
        }
        return resp.body();
    }

    static String get(String url, String... headers) throws IOException, InterruptedException {
        return send(req(url, headers).GET().build());
    }

    static JsonObject getJson(String url, String... headers) throws IOException, InterruptedException {
        return JsonParser.parseString(get(url, headers)).getAsJsonObject();
    }

    static JsonObject postJson(String url, JsonObject body, String... headers) throws IOException, InterruptedException {
        HttpRequest r = req(url, headers).header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
        return JsonParser.parseString(send(r)).getAsJsonObject();
    }

    static JsonObject postForm(String url, Map<String, String> form) throws IOException, InterruptedException {
        String data = form.entrySet().stream().map(e -> enc(e.getKey()) + "=" + enc(e.getValue()))
                .collect(Collectors.joining("&"));
        HttpRequest r = req(url).header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(data)).build();
        return JsonParser.parseString(send(r)).getAsJsonObject();
    }

    static String sha1(Path p) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-1");
        try (var in = Files.newInputStream(p)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
        }
        StringBuilder sb = new StringBuilder();
        for (byte b : md.digest()) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    /** Скачивает файл, если его нет или хеш не совпал. Три попытки. */
    static void download(String url, Path dest, String sha1) throws Exception {
        if (Files.exists(dest) && (sha1 == null || sha1.equalsIgnoreCase(sha1(dest)))) return;
        Files.createDirectories(dest.getParent());
        Exception last = null;
        for (int attempt = 0; attempt < 3; attempt++) {
            Path tmp = dest.resolveSibling(dest.getFileName() + ".part");
            try {
                HttpResponse<Path> resp = C.send(req(url).GET().build(), HttpResponse.BodyHandlers.ofFile(tmp));
                if (resp.statusCode() / 100 != 2) throw new IOException("HTTP " + resp.statusCode() + " " + url);
                if (sha1 != null && !sha1.equalsIgnoreCase(sha1(tmp))) throw new IOException("Хеш не совпал: " + url);
                Files.move(tmp, dest, StandardCopyOption.REPLACE_EXISTING);
                return;
            } catch (Exception e) {
                last = e;
                Files.deleteIfExists(tmp);
            }
        }
        throw last;
    }
}

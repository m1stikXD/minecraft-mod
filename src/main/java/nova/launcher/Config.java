package nova.launcher;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

final class Config {
    static final Path ROOT = Path.of(System.getProperty("user.home"), ".novalauncher");
    private static final Path FILE = ROOT.resolve("config.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    static final class Profile {
        String name = "";
        String version = "";
        String loader = "fabric";
        boolean mod = true;
        int ramMb = 4096;

        @Override
        public String toString() {
            return name + (name.equals(Main.cfg.profile) ? "  ★" : "") + "  (" + version + ", " + loader + ")";
        }
    }

    static final class Account {
        String name = "";
        String uuid = "";
        String mcToken = "";
        long mcExpires;
        String refreshToken = "";
        String type = "msa";
        String clientToken = "";
    }

    String msaClientId = System.getenv("NOVA_MSA_CLIENT_ID") == null ? "" : System.getenv("NOVA_MSA_CLIENT_ID");
    String elyClientId = "";
    String elySecret = "";
    int ramMb = 4096;
    String javaPath = "";
    String version = "";
    boolean fabric = true;
    String loader = "fabric";
    String curseKey = "";
    boolean mod = true;
    boolean autoUpdate = true;
    String profile = "";
    List<Profile> profiles = new ArrayList<>();
    String theme = "dark";
    int accent = 0;
    int active = -1;
    List<Account> accounts = new ArrayList<>();

    static Config load() {
        try {
            if (Files.exists(FILE)) {
                Config c = GSON.fromJson(Files.readString(FILE), Config.class);
                if (c != null) return c;
            }
        } catch (Exception ignored) {
        }
        return new Config();
    }

    synchronized void save() {
        try {
            Files.createDirectories(ROOT);
            Files.writeString(FILE, GSON.toJson(this));
        } catch (Exception ignored) {
        }
    }
}

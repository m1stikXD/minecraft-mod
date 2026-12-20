package nova.launcher;

import com.formdev.flatlaf.FlatDarkLaf;

import javax.swing.*;
import java.awt.*;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.URI;
import java.util.List;

public final class Main {
    private static final Config cfg = Config.load();

    private static JFrame frame;
    private static JComboBox<String> accountBox;
    private static JComboBox<String> versionBox;
    private static JCheckBox fabricCheck;
    private static JCheckBox modCheck;
    private static JSpinner ramSpin;
    private static JButton playBtn;
    private static JTextArea logArea;
    private static boolean loading;

    public static void main(String[] args) {
        FlatDarkLaf.setup();
        SwingUtilities.invokeLater(Main::build);
    }

    private static void log(String s) {
        SwingUtilities.invokeLater(() -> {
            logArea.append(s + "\n");
            logArea.setCaretPosition(logArea.getDocument().getLength());
        });
    }

    private static void build() {
        frame = new JFrame("Nova Launcher");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

        accountBox = new JComboBox<>();
        JButton addBtn = new JButton("Добавить Microsoft");
        JButton delBtn = new JButton("Удалить");
        versionBox = new JComboBox<>();
        fabricCheck = new JCheckBox("Fabric", cfg.fabric);
        modCheck = new JCheckBox("Мод Nova Visuals", cfg.mod);
        ramSpin = new JSpinner(new SpinnerNumberModel(cfg.ramMb, 1024, 32768, 512));
        playBtn = new JButton("ИГРАТЬ");
        playBtn.setFont(playBtn.getFont().deriveFont(Font.BOLD, 18f));
        JButton settingsBtn = new JButton("Настройки");
        logArea = new JTextArea(12, 60);
        logArea.setEditable(false);

        JPanel top = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(4, 6, 4, 6);
        c.fill = GridBagConstraints.HORIZONTAL;
        c.gridx = 0; c.gridy = 0; top.add(new JLabel("Аккаунт"), c);
        c.gridx = 1; c.weightx = 1; top.add(accountBox, c);
        c.gridx = 2; c.weightx = 0; top.add(addBtn, c);
        c.gridx = 3; top.add(delBtn, c);
        c.gridx = 0; c.gridy = 1; top.add(new JLabel("Версия"), c);
        c.gridx = 1; c.weightx = 1; top.add(versionBox, c);
        c.gridx = 2; c.weightx = 0; top.add(fabricCheck, c);
        c.gridx = 3; top.add(modCheck, c);
        c.gridx = 0; c.gridy = 2; top.add(new JLabel("Память, МБ"), c);
        c.gridx = 1; c.weightx = 1; top.add(ramSpin, c);
        c.gridx = 2; c.gridwidth = 2; c.weightx = 0; top.add(settingsBtn, c);

        JPanel bottom = new JPanel(new BorderLayout(6, 6));
        bottom.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
        bottom.add(playBtn, BorderLayout.NORTH);
        bottom.add(new JScrollPane(logArea), BorderLayout.CENTER);

        frame.add(top, BorderLayout.NORTH);
        frame.add(bottom, BorderLayout.CENTER);
        frame.pack();
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);

        refreshAccounts();
        fabricCheck.addActionListener(e -> updateModBox());
        versionBox.addActionListener(e -> updateModBox());
        addBtn.addActionListener(e -> addAccount());
        delBtn.addActionListener(e -> deleteAccount());
        settingsBtn.addActionListener(e -> settings());
        playBtn.addActionListener(e -> play());
        accountBox.addActionListener(e -> {
            if (!loading) {
                cfg.active = accountBox.getSelectedIndex();
                cfg.save();
            }
        });

        new Thread(Main::loadVersions, "versions").start();
    }

    private static void updateModBox() {
        boolean can = fabricCheck.isSelected() && Game.MOD_VERSION.equals(versionBox.getSelectedItem());
        modCheck.setEnabled(can);
        modCheck.setToolTipText(can ? null : "Мод есть только для версии " + Game.MOD_VERSION + " с Fabric");
    }

    private static void loadVersions() {
        try {
            List<String> vs = new Game(Main::log).releases();
            SwingUtilities.invokeLater(() -> {
                versionBox.removeAllItems();
                for (String v : vs) versionBox.addItem(v);
                if (vs.contains(cfg.version)) versionBox.setSelectedItem(cfg.version);
                else if (vs.contains(Game.MOD_VERSION)) versionBox.setSelectedItem(Game.MOD_VERSION);
                updateModBox();
            });
        } catch (Exception e) {
            log("Не удалось получить список версий: " + e.getMessage());
        }
    }

    private static void refreshAccounts() {
        loading = true;
        accountBox.removeAllItems();
        for (Config.Account a : cfg.accounts) accountBox.addItem(a.name);
        if (cfg.active >= 0 && cfg.active < cfg.accounts.size()) accountBox.setSelectedIndex(cfg.active);
        loading = false;
    }

    private static void addAccount() {
        if (cfg.msaClientId.isBlank()) {
            JOptionPane.showMessageDialog(frame,
                    "Сначала укажи идентификатор приложения Azure в «Настройках».", "Нужен идентификатор",
                    JOptionPane.WARNING_MESSAGE);
            return;
        }
        log("Открываю браузер для входа в Microsoft...");
        new Thread(() -> {
            try {
                Config.Account a = Auth.login(cfg.msaClientId, url -> {
                    try {
                        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE))
                            Desktop.getDesktop().browse(URI.create(url));
                        else log("Открой эту ссылку в браузере:\n" + url);
                    } catch (Exception ex) {
                        log("Открой эту ссылку в браузере:\n" + url);
                    }
                });
                cfg.accounts.removeIf(x -> x.uuid.equals(a.uuid));
                cfg.accounts.add(a);
                cfg.active = cfg.accounts.size() - 1;
                cfg.save();
                SwingUtilities.invokeLater(Main::refreshAccounts);
                log("Аккаунт добавлен: " + a.name);
            } catch (Exception e) {
                log("Ошибка входа: " + e.getMessage());
            }
        }, "login").start();
    }

    private static void deleteAccount() {
        int i = accountBox.getSelectedIndex();
        if (i < 0) return;
        cfg.accounts.remove(i);
        cfg.active = cfg.accounts.isEmpty() ? -1 : 0;
        cfg.save();
        refreshAccounts();
    }

    private static void settings() {
        JTextField id = new JTextField(cfg.msaClientId, 36);
        JTextField java = new JTextField(cfg.javaPath, 36);
        JPanel p = new JPanel(new GridLayout(0, 1, 4, 4));
        p.add(new JLabel("Идентификатор приложения Azure (для входа в Microsoft)"));
        p.add(id);
        p.add(new JLabel("Путь к Java (пусто: та же, что у лаунчера)"));
        p.add(java);
        if (JOptionPane.showConfirmDialog(frame, p, "Настройки", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
            cfg.msaClientId = id.getText().trim();
            cfg.javaPath = java.getText().trim();
            cfg.save();
        }
    }

    private static void play() {
        int ai = accountBox.getSelectedIndex();
        String version = (String) versionBox.getSelectedItem();
        if (ai < 0) {
            JOptionPane.showMessageDialog(frame, "Сначала добавь аккаунт Microsoft.");
            return;
        }
        if (version == null) {
            JOptionPane.showMessageDialog(frame, "Список версий ещё не загружен.");
            return;
        }
        cfg.version = version;
        cfg.fabric = fabricCheck.isSelected();
        cfg.mod = modCheck.isSelected();
        cfg.ramMb = (Integer) ramSpin.getValue();
        cfg.save();
        playBtn.setEnabled(false);

        new Thread(() -> {
            try {
                Config.Account acc = cfg.accounts.get(ai);
                Auth.ensureFresh(cfg.msaClientId, acc);
                cfg.save();
                Game game = new Game(Main::log);
                Game.Spec spec = game.prepare(version, cfg.fabric, cfg.mod);
                List<String> cmd = game.command(spec, acc, cfg.ramMb, cfg.javaPath);
                log("Запускаю игру...");
                ProcessBuilder pb = new ProcessBuilder(cmd).directory(spec.gameDir.toFile()).redirectErrorStream(true);
                Process proc = pb.start();
                try (BufferedReader r = new BufferedReader(new InputStreamReader(proc.getInputStream()))) {
                    String line;
                    while ((line = r.readLine()) != null) log(line);
                }
                log("Игра закрыта, код " + proc.waitFor());
            } catch (Exception e) {
                log("Ошибка: " + e.getMessage());
            } finally {
                SwingUtilities.invokeLater(() -> playBtn.setEnabled(true));
            }
        }, "play").start();
    }
}

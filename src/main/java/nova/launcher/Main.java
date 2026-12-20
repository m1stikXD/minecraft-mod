package nova.launcher;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.FlatLightLaf;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.URI;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

public final class Main {
    static Color BG, SIDE, CARD, INPUT, MUTED, ACCENT;

    /** Цвета как у неба в моде. */
    private static final int[] PALETTE = {0x8B5CF6, 0xF472B6, 0xEF4444, 0xF59E0B, 0xFACC15,
            0x22C55E, 0x14B8A6, 0x38BDF8, 0x3B82F6, 0xF5F5F5};
    private static final String[] COLOR_NAMES = {"Фиолетовый", "Розовый", "Красный", "Оранжевый", "Жёлтый",
            "Зелёный", "Бирюзовый", "Голубой", "Синий", "Белый"};
    private static final String[] THEME_IDS = {"dark", "light", "black"};
    private static final String[] THEME_NAMES = {"Тёмная", "Светлая", "Чёрная"};
    private static String prevLog = "";
    private static Rectangle prevBounds;

    static final Config cfg = Config.load();

    static JFrame frame;
    private static CardLayout pages;
    private static JPanel pageHost;
    private static JComboBox<String> accountBox;
    private static DefaultListModel<String> accountModel;
    private static JList<String> accountList;
    static JComboBox<String> versionBox;
    static JComboBox<String> loaderBox;
    static final String[] LOADERS = {"vanilla", "fabric", "neoforge"};
    static JCheckBox modCheck;
    static JSpinner ramSpin;
    private static JButton playBtn;
    private static JTextArea logArea;
    private static boolean loading;

    public static void main(String[] args) {
        Game.profileName = cfg.profile;
        applyTheme();
        SwingUtilities.invokeLater(() -> build("play", true));
        new Thread(Updater::cleanup, "cleanup").start();
        if (cfg.autoUpdate) checkUpdate(false);
    }

    /** Проверка обновления лаунчера. manual=true: сообщить и «обновлений нет». */
    static void checkUpdate(boolean manual) {
        new Thread(() -> {
            com.google.gson.JsonObject rel = Updater.check();
            if (rel == null) {
                if (manual) log(Updater.current().isEmpty()
                        ? "Это сборка из исходников, обновления не проверяются."
                        : "У тебя последняя версия лаунчера.");
                return;
            }
            SwingUtilities.invokeLater(() -> {
                boolean self = Updater.canSelfUpdate();
                String text = self ? "Вышла новая версия лаунчера. Обновить сейчас? Лаунчер перезапустится."
                        : "Вышла новая версия лаунчера. Открыть страницу загрузки?";
                if (JOptionPane.showConfirmDialog(frame, text, "Обновление Nova Launcher",
                        JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
                new Thread(() -> {
                    try {
                        if (self) Updater.apply(rel, Main::log);
                        else if (Desktop.isDesktopSupported()) Desktop.getDesktop().browse(URI.create(Updater.PAGE));
                    } catch (Exception e) {
                        log("Не удалось обновить: " + e.getMessage() + ". Скачай новую версию вручную: " + Updater.PAGE);
                    }
                }, "update").start();
            });
        }, "check-update").start();
    }

    private static void applyTheme() {
        boolean light = cfg.theme.equals("light");
        boolean black = cfg.theme.equals("black");
        int rgb = PALETTE[Math.max(0, Math.min(PALETTE.length - 1, cfg.accent))];
        ACCENT = new Color(rgb);
        if (light) {
            BG = new Color(0xF3F3F8); SIDE = new Color(0xE4E4EE); CARD = Color.WHITE;
            INPUT = new Color(0xF3F3F8); MUTED = new Color(0x6B6B7A);
        } else if (black) {
            BG = new Color(0x000000); SIDE = new Color(0x070709); CARD = new Color(0x111114);
            INPUT = new Color(0x08080A); MUTED = new Color(0x8A8A9C);
        } else {
            BG = new Color(0x121218); SIDE = new Color(0x0C0C11); CARD = new Color(0x1B1B26);
            INPUT = new Color(0x0C0C11); MUTED = new Color(0x8A8A9C);
        }
        FlatLaf.setGlobalExtraDefaults(Map.of("@accentColor", String.format("#%06X", rgb)));
        if (light) FlatLightLaf.setup(); else FlatDarkLaf.setup();
        double lum = (0.299 * ((rgb >> 16) & 255) + 0.587 * ((rgb >> 8) & 255) + 0.114 * (rgb & 255)) / 255;
        UIManager.put("Button.default.foreground", lum > 0.6 ? new Color(0x16161C) : Color.WHITE);
        UIManager.put("Button.arc", 14);
        UIManager.put("Component.arc", 14);
        UIManager.put("TextComponent.arc", 14);
        UIManager.put("ScrollBar.thumbArc", 999);
        UIManager.put("Panel.background", BG);
        UIManager.put("TextArea.background", INPUT);
        UIManager.put("TextField.background", INPUT);
        UIManager.put("ComboBox.background", INPUT);
        UIManager.put("List.background", INPUT);
    }

    private static void rebuild(String page) {
        prevLog = logArea.getText();
        JFrame old = frame;
        prevBounds = old.getBounds();
        applyTheme();
        build(page, false);
        old.dispose();
    }

    static void log(String s) {
        SwingUtilities.invokeLater(() -> {
            logArea.append(s + "\n");
            logArea.setCaretPosition(logArea.getDocument().getLength());
        });
    }

    /** Скруглённая карточка. */
    static final class Round extends JPanel {
        private final int arc;
        private final Color fill;

        Round(LayoutManager l, int arc, Color fill) {
            super(l);
            this.arc = arc;
            this.fill = fill;
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(new Color(fill.getRed(), fill.getGreen(), fill.getBlue(), 232));
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), arc, arc);
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** Глаз из символов кода: зрачок следит за курсором, моргает, потом остаётся фоном. */
    private static final class Eye extends JComponent {
        static final float BACK_ALPHA = 0.30f;
        private static final String CODE = "{}()[];<>/=+*#&|!?:0123456789";
        private static final String OUTLINE = "/\\|-_~=";
        private static final int CW = 9, CH = 14;

        float alpha = BACK_ALPHA, target = BACK_ALPHA;
        boolean caption;
        private double px, py;
        private final long t0 = System.nanoTime();

        Eye() {
            setOpaque(true);
            setFont(new Font(Font.MONOSPACED, Font.BOLD, 12));
            new javax.swing.Timer(40, e -> tick()).start();
        }

        private double eyeW() {
            return Math.min(getWidth() * 0.42, getHeight() * 0.9);
        }

        private void tick() {
            if (!isShowing()) return;
            alpha += (target - alpha) * 0.12f;
            if (Math.abs(target - alpha) < 0.003f) alpha = target;
            try {
                Point p = MouseInfo.getPointerInfo().getLocation();
                SwingUtilities.convertPointFromScreen(p, this);
                double nx = Math.max(-1, Math.min(1, (p.x - getWidth() / 2.0) / (getWidth() * 0.5)));
                double ny = Math.max(-1, Math.min(1, (p.y - getHeight() / 2.0) / (getHeight() * 0.5)));
                double w = eyeW(), h = w * 0.46;
                px += (nx * w * 0.38 - px) * 0.25;
                py += (ny * h * 0.45 - py) * 0.25;
            } catch (Exception ignored) {
            }
            repaint();
        }

        private static int hash(int a, int b, long c) {
            long h = a * 73856093L ^ b * 19349663L ^ c * 83492791L;
            h ^= (h >>> 13);
            h *= 0x5bd1e995L;
            return (int) (h ^ (h >>> 15)) & 0x7fffffff;
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            int w = getWidth(), h = getHeight();
            g.setColor(BG);
            g.fillRect(0, 0, w, h);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setFont(getFont());

            double cx = w / 2.0, cy = h / 2.0;
            double W = eyeW();
            long ms = (System.nanoTime() - t0) / 1_000_000L;
            double f = (ms % 5200) / 260.0;
            double blink = f < 1 ? 1 - Math.sin(Math.PI * f) : 1;
            double H = W * 0.46 * Math.max(0.08, blink);
            double irisR = W * 0.46 * 0.82, pupilR = irisR * 0.42;
            long frame = ms / 120;
            float a0 = Math.max(0f, Math.min(1f, alpha));

            for (int r = 0; r < h / CH + 1; r++) {
                double y = r * CH + CH * 0.5;
                for (int c = 0; c < w / CW + 1; c++) {
                    double x = c * CW + CW * 0.5;
                    double dx = x - cx, dy = y - cy;
                    double ax = Math.abs(dx) / W;
                    if (ax > 1.02) continue;
                    double lid = H * (1 - ax * ax);
                    double edge = Math.abs(dy) - lid;
                    if (edge > CH) continue;

                    Color col;
                    float a;
                    char ch;
                    int hs = hash(c, r, 0);
                    if (Math.abs(edge) < CH * 0.55) {
                        col = ACCENT;
                        a = 0.95f;
                        ch = OUTLINE.charAt(hs % OUTLINE.length());
                    } else if (edge < 0) {
                        double ddx = dx - px, ddy = dy - py;
                        double d = Math.hypot(ddx, ddy);
                        ch = CODE.charAt(((hs + frame) % 23 == 0 ? hash(c, r, frame) : hs) % CODE.length());
                        if (d < pupilR) {
                            if (Math.hypot(ddx + pupilR * 0.35, ddy + pupilR * 0.4) < pupilR * 0.28) {
                                col = Color.WHITE;
                                a = 0.9f;
                            } else {
                                continue;
                            }
                        } else if (d < irisR) {
                            col = ACCENT;
                            a = (float) (0.5 + 0.45 * (d / irisR));
                        } else {
                            if (hs % 5 != 0) continue;
                            col = MUTED;
                            a = 0.4f;
                        }
                    } else {
                        continue;
                    }
                    g.setColor(new Color(col.getRed(), col.getGreen(), col.getBlue(),
                            Math.min(255, (int) (255 * a * a0))));
                    g.drawString(String.valueOf(ch), (int) (x - CW / 2.0), (int) (y + 4));
                }
            }
            if (caption) {
                g.setFont(getFont().deriveFont(Font.BOLD, 22f));
                g.setColor(new Color(ACCENT.getRed(), ACCENT.getGreen(), ACCENT.getBlue(), (int) (255 * a0)));
                String t = "N O V A   L A U N C H E R";
                g.drawString(t, (int) (cx - g.getFontMetrics().stringWidth(t) / 2.0), (int) (cy + W * 0.46 + 52));
            }
            g.dispose();
        }
    }

    static JLabel title(String text) {
        JLabel l = new JLabel(text);
        l.setFont(l.getFont().deriveFont(Font.BOLD, 20f));
        l.setBorder(BorderFactory.createEmptyBorder(0, 0, 10, 0));
        return l;
    }

    static JLabel muted(String text) {
        JLabel l = new JLabel(text);
        l.setForeground(MUTED);
        return l;
    }

    private static void build(String start, boolean intro) {
        frame = new JFrame("Nova Launcher");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.getContentPane().setBackground(BG);

        // ---- боковая панель ----
        JPanel side = new JPanel();
        side.setBackground(SIDE);
        side.setLayout(new BoxLayout(side, BoxLayout.Y_AXIS));
        side.setBorder(BorderFactory.createEmptyBorder(18, 12, 18, 12));
        side.setPreferredSize(new Dimension(170, 0));
        JLabel logo = new JLabel("NOVA");
        logo.setFont(logo.getFont().deriveFont(Font.BOLD, 26f));
        logo.setForeground(ACCENT);
        JLabel sub = muted("launcher");
        side.add(logo);
        side.add(sub);
        side.add(Box.createVerticalStrut(14));

        pages = new CardLayout();
        pageHost = new JPanel(pages);
        pageHost.setOpaque(false);
        pageHost.add(playPage(), "play");
        pageHost.add(accountsPage(), "accounts");
        pageHost.add(modsPage(), "mods");
        pageHost.add(settingsPage(), "settings");
        pageHost.add(Extra.profilesPage(), "profiles");
        pageHost.add(Extra.packsPage(), "packs");
        pageHost.add(Extra.skinsPage(), "skins");
        pageHost.add(Extra.shotsPage(), "shots");
        pageHost.add(Extra.newsPage(), "news");
        pageHost.add(Extra.diagPage(), "diag");
        pageHost.add(Extra.aboutPage(), "about");
        transparent(pageHost);

        ButtonGroup group = new ButtonGroup();
        String[][] nav = {{"Играть", "play"}, {"Сборки", "profiles"}, {"Моды", "mods"}, {"Ресурсы и шейдеры", "packs"},
                {"Аккаунты", "accounts"}, {"Скины", "skins"}, {"Скриншоты", "shots"}, {"Новости", "news"},
                {"Диагностика", "diag"}, {"Настройки", "settings"}, {"О лаунчере", "about"}};
        JPanel navBox = new JPanel();
        navBox.setOpaque(false);
        navBox.setLayout(new BoxLayout(navBox, BoxLayout.Y_AXIS));
        for (String[] n : nav) {
            JToggleButton b = new JToggleButton(n[0]);
            b.putClientProperty("JButton.buttonType", "toolBarButton");
            b.setAlignmentX(Component.LEFT_ALIGNMENT);
            b.setHorizontalAlignment(SwingConstants.LEFT);
            b.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));
            b.setFont(b.getFont().deriveFont(Font.BOLD, 13f));
            b.addActionListener(e -> pages.show(pageHost, n[1]));
            group.add(b);
            navBox.add(b);
            navBox.add(Box.createVerticalStrut(2));
            if (n[1].equals(start)) b.setSelected(true);
        }
        JScrollPane navScroll = new JScrollPane(navBox, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        navScroll.setBorder(BorderFactory.createEmptyBorder());
        navScroll.setOpaque(false);
        navScroll.getViewport().setOpaque(false);
        navScroll.setAlignmentX(Component.LEFT_ALIGNMENT);
        side.add(navScroll);

        pages.show(pageHost, start);
        Eye eye = new Eye();
        JPanel center = new JPanel(new LayoutManager() {
            public void addLayoutComponent(String n, Component c) { }
            public void removeLayoutComponent(Component c) { }
            public Dimension preferredLayoutSize(Container p) { return new Dimension(700, 520); }
            public Dimension minimumLayoutSize(Container p) { return new Dimension(400, 300); }
            public void layoutContainer(Container p) {
                for (Component c : p.getComponents()) c.setBounds(0, 0, p.getWidth(), p.getHeight());
            }
        }) {
            @Override
            public boolean isOptimizedDrawingEnabled() {
                return false; // дети перекрываются: глаз не должен перерисовываться поверх страниц
            }
        };
        center.add(pageHost); // первым: рисуется сверху
        center.add(eye);      // последним: задний план
        frame.add(side, BorderLayout.WEST);
        frame.add(center, BorderLayout.CENTER);
        if (intro) {
            side.setVisible(false);
            pageHost.setVisible(false);
            eye.alpha = 1f;
            eye.target = 1f;
            eye.caption = true;
            javax.swing.Timer t = new javax.swing.Timer(2600, e -> {
                side.setVisible(true);
                pageHost.setVisible(true);
                eye.caption = false;
                eye.target = Eye.BACK_ALPHA;
                frame.revalidate();
                frame.repaint();
            });
            t.setRepeats(false);
            t.start();
        }
        frame.setSize(900, 620);
        frame.setMinimumSize(new Dimension(760, 520));
        if (prevBounds != null) frame.setBounds(prevBounds);
        else frame.setLocationRelativeTo(null);
        frame.setVisible(true);

        logArea.setText(prevLog);
        refreshAccounts();
        new Thread(Main::loadVersions, "versions").start();
    }

    // ---- страница «Играть» ----
    private static JPanel playPage() {
        accountBox = new JComboBox<>();
        versionBox = new JComboBox<>();
        loaderBox = new JComboBox<>(new String[]{"Vanilla", "Fabric", "NeoForge"});
        for (int i = 0; i < LOADERS.length; i++) if (LOADERS[i].equals(cfg.loader)) loaderBox.setSelectedIndex(i);
        modCheck = new JCheckBox("Мод Nova Visuals", cfg.mod);
        ramSpin = new JSpinner(new SpinnerNumberModel(cfg.ramMb, 1024, 32768, 512));
        playBtn = new JButton("ИГРАТЬ");
        playBtn.putClientProperty("JButton.buttonType", "default");
        playBtn.setFont(playBtn.getFont().deriveFont(Font.BOLD, 20f));
        playBtn.setPreferredSize(new Dimension(0, 52));
        logArea = new JTextArea();
        logArea.setEditable(false);
        logArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));

        Round card = new Round(new GridBagLayout(), 20, CARD);
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(5, 4, 5, 4);
        c.fill = GridBagConstraints.HORIZONTAL;
        c.gridx = 0; c.gridy = 0; c.weightx = 0; card.add(muted("Аккаунт"), c);
        c.gridx = 1; c.weightx = 1; c.gridwidth = 2; card.add(accountBox, c);
        c.gridx = 0; c.gridy = 1; c.gridwidth = 1; c.weightx = 0; card.add(muted("Версия"), c);
        c.gridx = 1; c.weightx = 1; card.add(versionBox, c);
        c.gridx = 2; c.weightx = 0; card.add(loaderBox, c);
        c.gridx = 0; c.gridy = 2; card.add(muted("Память, МБ"), c);
        c.gridx = 1; c.weightx = 1; card.add(ramSpin, c);
        c.gridx = 2; c.weightx = 0; card.add(modCheck, c);

        JPanel page = new JPanel(new BorderLayout(0, 12));
        page.setOpaque(false);
        page.setBorder(BorderFactory.createEmptyBorder(20, 22, 20, 22));
        JPanel top = new JPanel(new BorderLayout(0, 10));
        top.setOpaque(false);
        top.add(title("Играть"), BorderLayout.NORTH);
        top.add(card, BorderLayout.CENTER);
        top.add(playBtn, BorderLayout.SOUTH);
        page.add(top, BorderLayout.NORTH);
        JScrollPane sp = new JScrollPane(logArea);
        sp.setBorder(BorderFactory.createEmptyBorder());
        page.add(sp, BorderLayout.CENTER);

        loaderBox.addActionListener(e -> updateModBox());
        versionBox.addActionListener(e -> updateModBox());
        playBtn.addActionListener(e -> play());
        accountBox.addActionListener(e -> {
            if (!loading) {
                cfg.active = accountBox.getSelectedIndex();
                cfg.save();
            }
        });
        return page;
    }

    // ---- страница «Моды» ----
    private static JPanel modsPage() {
        JComboBox<String> source = new JComboBox<>(new String[]{"Modrinth", "CurseForge"});
        JTextField query = new JTextField();
        query.putClientProperty("JTextField.placeholderText", "Название мода");
        JButton search = new JButton("Найти");
        search.putClientProperty("JButton.buttonType", "default");
        DefaultListModel<Mods.Hit> model = new DefaultListModel<>();
        JList<Mods.Hit> list = new JList<>(model);
        list.setFixedCellHeight(52);
        list.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean sel, boolean focus) {
                Mods.Hit h = (Mods.Hit) v;
                String d = h.desc().length() > 110 ? h.desc().substring(0, 110) + "…" : h.desc();
                JLabel lab = (JLabel) super.getListCellRendererComponent(l, "", i, sel, focus);
                lab.setText("<html><b>" + esc(h.title()) + "</b><br><span style='color:gray'>" + esc(d) + "</span></html>");
                return lab;
            }
        });
        JButton install = new JButton("Установить выбранный");
        JButton openDir = new JButton("Открыть папку модов");

        JPanel bar = new JPanel(new BorderLayout(8, 0));
        bar.setOpaque(false);
        bar.add(source, BorderLayout.WEST);
        bar.add(query, BorderLayout.CENTER);
        bar.add(search, BorderLayout.EAST);

        Round card = new Round(new BorderLayout(0, 10), 20, CARD);
        card.add(bar, BorderLayout.NORTH);
        card.add(new JScrollPane(list), BorderLayout.CENTER);
        card.add(muted("Моды ставятся для версии и загрузчика, выбранных на вкладке «Играть»."), BorderLayout.SOUTH);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        buttons.setOpaque(false);
        buttons.add(install);
        buttons.add(openDir);

        Runnable doSearch = () -> {
            String mc = (String) versionBox.getSelectedItem();
            String loader = LOADERS[loaderBox.getSelectedIndex()];
            if (mc == null || loader.equals("vanilla")) {
                JOptionPane.showMessageDialog(frame, "На вкладке «Играть» выбери версию и загрузчик Fabric или NeoForge.");
                return;
            }
            String src = (String) source.getSelectedItem();
            String q = query.getText().trim();
            log("Ищу «" + q + "» на " + src + "...");
            new Thread(() -> {
                try {
                    List<Mods.Hit> hits = Mods.search(src, cfg.curseKey, q, mc, loader);
                    SwingUtilities.invokeLater(() -> {
                        model.clear();
                        for (Mods.Hit h : hits) model.addElement(h);
                    });
                    log("Найдено: " + hits.size());
                } catch (Exception e) {
                    log("Ошибка поиска: " + e.getMessage());
                }
            }, "mods-search").start();
        };
        search.addActionListener(e -> doSearch.run());
        query.addActionListener(e -> doSearch.run());
        install.addActionListener(e -> {
            Mods.Hit h = list.getSelectedValue();
            String mc = (String) versionBox.getSelectedItem();
            String loader = LOADERS[loaderBox.getSelectedIndex()];
            if (h == null || mc == null || loader.equals("vanilla")) return;
            new Thread(() -> {
                try {
                    Mods.install(h, cfg.curseKey, mc, loader, Game.instanceDir(mc, loader).resolve("mods"), Main::log);
                    log("Готово: " + h.title());
                } catch (Exception ex) {
                    log("Ошибка установки: " + ex.getMessage());
                }
            }, "mods-install").start();
        });
        openDir.addActionListener(e -> {
            try {
                String mc = (String) versionBox.getSelectedItem();
                String loader = LOADERS[loaderBox.getSelectedIndex()];
                Path dir = Game.instanceDir(mc == null ? "" : mc, loader).resolve("mods");
                java.nio.file.Files.createDirectories(dir);
                Desktop.getDesktop().open(dir.toFile());
            } catch (Exception ex) {
                log("Не удалось открыть папку: " + ex.getMessage());
            }
        });

        JPanel page = new JPanel(new BorderLayout(0, 12));
        page.setOpaque(false);
        page.setBorder(BorderFactory.createEmptyBorder(20, 22, 20, 22));
        page.add(title("Моды"), BorderLayout.NORTH);
        page.add(card, BorderLayout.CENTER);
        page.add(buttons, BorderLayout.SOUTH);
        return page;
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    // ---- страница «Аккаунты» ----
    private static JPanel accountsPage() {
        accountModel = new DefaultListModel<>();
        accountList = new JList<>(accountModel);
        accountList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        accountList.setFixedCellHeight(34);
        JButton ms = new JButton("Добавить Microsoft");
        JButton ely = new JButton("Добавить Ely.by");
        JButton del = new JButton("Удалить");
        ms.putClientProperty("JButton.buttonType", "default");
        ms.addActionListener(e -> addMicrosoft());
        ely.addActionListener(e -> addEly());
        del.addActionListener(e -> deleteAccount());

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        buttons.setOpaque(false);
        buttons.add(ms);
        buttons.add(ely);
        buttons.add(del);

        Round card = new Round(new BorderLayout(0, 10), 20, CARD);
        card.add(new JScrollPane(accountList), BorderLayout.CENTER);
        card.add(muted("Вход через Ely.by работает только на серверах, которые его поддерживают."),
                BorderLayout.SOUTH);

        JPanel page = new JPanel(new BorderLayout(0, 12));
        page.setOpaque(false);
        page.setBorder(BorderFactory.createEmptyBorder(20, 22, 20, 22));
        page.add(title("Аккаунты"), BorderLayout.NORTH);
        page.add(card, BorderLayout.CENTER);
        page.add(buttons, BorderLayout.SOUTH);
        return page;
    }

    // ---- страница «Настройки» ----
    private static JPanel settingsPage() {
        JTextField id = new JTextField(cfg.msaClientId);
        JTextField java = new JTextField(cfg.javaPath);
        JTextField curse = new JTextField(cfg.curseKey);
        JButton save = new JButton("Сохранить");
        save.putClientProperty("JButton.buttonType", "default");
        save.addActionListener(e -> {
            cfg.msaClientId = id.getText().trim();
            cfg.javaPath = java.getText().trim();
            cfg.curseKey = curse.getText().trim();
            cfg.save();
            log("Настройки сохранены.");
        });

        Round card = new Round(new GridLayout(0, 1, 0, 6), 20, CARD);
        card.add(muted("Идентификатор приложения Azure (нужен для входа в Microsoft)"));
        card.add(id);
        card.add(muted("Путь к Java (пусто: встроенная в лаунчер)"));
        card.add(java);
        JButton fixJava = new JButton("Найти или скачать Java автоматически");
        fixJava.addActionListener(e -> {
            fixJava.setEnabled(false);
            new Thread(() -> {
                try {
                    String found = Game.resolveJava(java.getText().trim(), Main::log);
                    SwingUtilities.invokeLater(() -> java.setText(found));
                    log("Готово, Java: " + found + " (нажми «Сохранить»)");
                } catch (Exception ex) {
                    log("Не удалось найти Java: " + ex.getMessage());
                } finally {
                    SwingUtilities.invokeLater(() -> fixJava.setEnabled(true));
                }
            }, "fix-java").start();
        });
        card.add(fixJava);
        JCheckBox autoUpd = new JCheckBox("Проверять обновления лаунчера при запуске", cfg.autoUpdate);
        autoUpd.addActionListener(e -> {
            cfg.autoUpdate = autoUpd.isSelected();
            cfg.save();
        });
        JButton checkNow = new JButton("Проверить обновления сейчас");
        checkNow.addActionListener(e -> checkUpdate(true));
        card.add(autoUpd);
        card.add(checkNow);
        card.add(muted("API-ключ CurseForge (console.curseforge.com), нужен для поиска модов там"));
        card.add(curse);

        JComboBox<String> themeBox = new JComboBox<>(THEME_NAMES);
        for (int i = 0; i < THEME_IDS.length; i++) if (THEME_IDS[i].equals(cfg.theme)) themeBox.setSelectedIndex(i);
        themeBox.addActionListener(e -> {
            String t = THEME_IDS[themeBox.getSelectedIndex()];
            if (!t.equals(cfg.theme)) {
                cfg.msaClientId = id.getText().trim();
                cfg.javaPath = java.getText().trim();
                cfg.theme = t;
                cfg.save();
                rebuild("settings");
            }
        });
        JPanel dots = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        dots.setOpaque(false);
        for (int i = 0; i < PALETTE.length; i++) dots.add(new Dot(i, id, java));
        Round look = new Round(new GridLayout(0, 1, 0, 6), 20, CARD);
        look.add(muted("Тема"));
        look.add(themeBox);
        look.add(muted("Цвет акцента"));
        look.add(dots);

        JPanel wrap = new JPanel(new BorderLayout(0, 12));
        wrap.setOpaque(false);
        JPanel stack = new JPanel(new GridLayout(0, 1, 0, 12));
        stack.setOpaque(false);
        stack.add(card);
        stack.add(look);
        wrap.add(stack, BorderLayout.NORTH);
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        row.setOpaque(false);
        row.add(save);
        wrap.add(row, BorderLayout.CENTER);

        JPanel page = new JPanel(new BorderLayout(0, 12));
        page.setOpaque(false);
        page.setBorder(BorderFactory.createEmptyBorder(20, 22, 20, 22));
        page.add(title("Настройки"), BorderLayout.NORTH);
        page.add(wrap, BorderLayout.CENTER);
        return page;
    }

    private static void updateModBox() {
        boolean can = loaderBox.getSelectedIndex() > 0 && Game.MOD_VERSION.equals(versionBox.getSelectedItem());
        modCheck.setEnabled(can);
        modCheck.setToolTipText(can ? null : "Мод есть только для версии " + Game.MOD_VERSION + " с Fabric или NeoForge");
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

    /** Круглый переключатель цвета акцента. */
    private static final class Dot extends JComponent {
        private final int idx;

        Dot(int idx, JTextField id, JTextField java) {
            this.idx = idx;
            setPreferredSize(new Dimension(32, 32));
            setToolTipText(COLOR_NAMES[idx]);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    cfg.msaClientId = id.getText().trim();
                    cfg.javaPath = java.getText().trim();
                    cfg.accent = idx;
                    cfg.save();
                    rebuild("settings");
                }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(new Color(PALETTE[idx]));
            g2.fillOval(5, 5, 22, 22);
            if (cfg.accent == idx) {
                g2.setColor(UIManager.getColor("Label.foreground"));
                g2.setStroke(new BasicStroke(2f));
                g2.drawOval(2, 2, 27, 27);
            }
            g2.dispose();
        }
    }

    private static String label(Config.Account a) {
        return a.name + (a.type.equals("ely") ? "  ·  Ely.by" : "  ·  Microsoft");
    }

    private static void refreshAccounts() {
        loading = true;
        accountBox.removeAllItems();
        accountModel.clear();
        for (Config.Account a : cfg.accounts) {
            accountBox.addItem(label(a));
            accountModel.addElement(label(a));
        }
        if (cfg.active >= 0 && cfg.active < cfg.accounts.size()) accountBox.setSelectedIndex(cfg.active);
        loading = false;
    }

    private static void saveNewAccount(Config.Account a) {
        cfg.accounts.removeIf(x -> x.uuid.equals(a.uuid) && x.type.equals(a.type));
        cfg.accounts.add(a);
        cfg.active = cfg.accounts.size() - 1;
        cfg.save();
        SwingUtilities.invokeLater(Main::refreshAccounts);
        log("Аккаунт добавлен: " + a.name);
    }

    private static void addMicrosoft() {
        if (cfg.msaClientId.isBlank()) {
            JOptionPane.showMessageDialog(frame,
                    "Сначала укажи идентификатор приложения Azure в «Настройках».", "Нужен идентификатор",
                    JOptionPane.WARNING_MESSAGE);
            return;
        }
        log("Открываю браузер для входа в Microsoft...");
        new Thread(() -> {
            try {
                saveNewAccount(Auth.login(cfg.msaClientId, url -> {
                    try {
                        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE))
                            Desktop.getDesktop().browse(URI.create(url));
                        else log("Открой эту ссылку в браузере:\n" + url);
                    } catch (Exception ex) {
                        log("Открой эту ссылку в браузере:\n" + url);
                    }
                }));
            } catch (Exception e) {
                log("Ошибка входа: " + e.getMessage());
            }
        }, "login-ms").start();
    }

    /** Делает фоновые панели прозрачными, чтобы сквозь них был виден глаз (карточки остаются полупрозрачными). */
    private static void transparent(Container c) {
        for (Component ch : c.getComponents()) {
            if (ch instanceof JPanel || ch instanceof JScrollPane || ch instanceof JViewport) {
                if (!(ch instanceof Round)) ((JComponent) ch).setOpaque(false);
            }
            if (ch instanceof Container) transparent((Container) ch);
        }
    }

    static void openBrowser(String url) {
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE))
                Desktop.getDesktop().browse(URI.create(url));
            else log("Открой эту ссылку в браузере:\n" + url);
        } catch (Exception ex) {
            log("Открой эту ссылку в браузере:\n" + url);
        }
    }

    private static void addEly() {
        addElyPassword(); // как в лаунчере Ely.by: логин и пароль, без регистрации приложений
    }

    private static void addElyBrowser() {
        if (cfg.elyClientId.isEmpty() || cfg.elySecret.isEmpty()) {
            JTextField id = new JTextField(cfg.elyClientId, 28);
            JTextField sec = new JTextField(cfg.elySecret, 28);
            JPanel p = new JPanel(new GridLayout(0, 1, 4, 4));
            p.add(new JLabel("<html>Один раз создай приложение на account.ely.by/dev/applications<br>"
                    + "(тип «Веб-приложение»), Redirect URI: <b>" + Ely.REDIRECT + "</b></html>"));
            p.add(new JLabel("Client ID"));
            p.add(id);
            p.add(new JLabel("Client Secret"));
            p.add(sec);
            if (JOptionPane.showConfirmDialog(frame, p, "Приложение Ely.by", JOptionPane.OK_CANCEL_OPTION)
                    != JOptionPane.OK_OPTION) return;
            cfg.elyClientId = id.getText().trim();
            cfg.elySecret = sec.getText().trim();
            if (cfg.elyClientId.isEmpty() || cfg.elySecret.isEmpty()) return;
            cfg.save();
        }
        log("Открываю сайт Ely.by для входа...");
        new Thread(() -> {
            try {
                saveNewAccount(Ely.loginBrowser(cfg.elyClientId, cfg.elySecret, Main::openBrowser));
            } catch (Exception e) {
                log("Ошибка входа: " + e.getMessage());
            }
        }, "login-ely-web").start();
    }

    private static void addElyPassword() {
        JTextField user = new JTextField(24);
        JPasswordField pass = new JPasswordField(24);
        JPanel p = new JPanel(new GridLayout(0, 1, 4, 4));
        p.add(new JLabel("Логин или e-mail Ely.by"));
        p.add(user);
        p.add(new JLabel("Пароль (с двухфакторной защитой: пароль:код)"));
        p.add(pass);
        if (JOptionPane.showConfirmDialog(frame, p, "Вход через Ely.by", JOptionPane.OK_CANCEL_OPTION)
                != JOptionPane.OK_OPTION) return;
        String u = user.getText().trim();
        String pw = new String(pass.getPassword());
        log("Вхожу в Ely.by...");
        new Thread(() -> {
            try {
                saveNewAccount(Ely.login(u, pw));
            } catch (Exception e) {
                log("Ошибка входа: " + e.getMessage());
            }
        }, "login-ely").start();
    }

    private static void deleteAccount() {
        int i = accountList.getSelectedIndex();
        if (i < 0) return;
        cfg.accounts.remove(i);
        cfg.active = cfg.accounts.isEmpty() ? -1 : 0;
        cfg.save();
        refreshAccounts();
    }

    private static void play() {
        int ai = accountBox.getSelectedIndex();
        String version = (String) versionBox.getSelectedItem();
        if (ai < 0) {
            JOptionPane.showMessageDialog(frame, "Сначала добавь аккаунт на вкладке «Аккаунты».");
            return;
        }
        if (version == null) {
            JOptionPane.showMessageDialog(frame, "Список версий ещё не загружен.");
            return;
        }
        cfg.version = version;
        cfg.loader = LOADERS[loaderBox.getSelectedIndex()];
        cfg.mod = modCheck.isSelected();
        cfg.ramMb = (Integer) ramSpin.getValue();
        cfg.save();
        playBtn.setEnabled(false);

        new Thread(() -> {
            try {
                Config.Account acc = cfg.accounts.get(ai);
                Game game = new Game(Main::log);
                Path authlib = null;
                if (acc.type.equals("ely")) {
                    Ely.refresh(acc, cfg.elyClientId, cfg.elySecret);
                    authlib = game.ensureAuthlib();
                } else {
                    Auth.ensureFresh(cfg.msaClientId, acc);
                }
                cfg.save();
                Game.Spec spec = game.prepare(version, cfg.loader, cfg.mod);
                String javaExe = Game.resolveJava(cfg.javaPath, Main::log);
                List<String> cmd = game.command(spec, acc, cfg.ramMb, javaExe, authlib);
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

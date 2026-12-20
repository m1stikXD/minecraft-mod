package nova.launcher;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipFile;

/** Дополнительные страницы лаунчера: сборки, ресурсы, скины, скриншоты, новости, диагностика, о лаунчере. */
final class Extra {
    private Extra() {
    }

    // ---------- общие помощники ----------

    private static JPanel shell(String title, JComponent body) {
        JPanel page = new JPanel(new BorderLayout(0, 8));
        page.setOpaque(false);
        page.setBorder(BorderFactory.createEmptyBorder(20, 22, 20, 22));
        page.add(Main.title(title), BorderLayout.NORTH);
        page.add(body, BorderLayout.CENTER);
        return page;
    }

    private static JScrollPane scroll(JComponent c) {
        JScrollPane sp = new JScrollPane(c);
        sp.setBorder(BorderFactory.createEmptyBorder());
        return sp;
    }

    private static JTextArea output() {
        JTextArea t = new JTextArea();
        t.setEditable(false);
        t.setLineWrap(true);
        t.setWrapStyleWord(true);
        t.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        return t;
    }

    private static void append(JTextArea t, String s) {
        SwingUtilities.invokeLater(() -> {
            t.append(s + "\n");
            t.setCaretPosition(t.getDocument().getLength());
        });
    }

    private static void openPath(Path p) {
        try {
            Files.createDirectories(p.getParent() == null || Files.isDirectory(p) ? p : p.getParent());
            Desktop.getDesktop().open(p.toFile());
        } catch (Exception e) {
            Main.log("Не удалось открыть " + p + ": " + e.getMessage());
        }
    }

    private static Path instance() {
        String mc = (String) Main.versionBox.getSelectedItem();
        String loader = Main.LOADERS[Math.max(0, Main.loaderBox.getSelectedIndex())];
        return Game.instanceDir(mc == null ? "" : mc, loader);
    }

    private static String mcVersion() {
        String mc = (String) Main.versionBox.getSelectedItem();
        return mc == null ? "" : mc;
    }

    private static JPanel buttons(JComponent... bs) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        p.setOpaque(false);
        for (JComponent b : bs) p.add(b);
        return p;
    }

    // ---------- Сборки ----------

    static JPanel profilesPage() {
        DefaultListModel<Config.Profile> model = new DefaultListModel<>();
        JList<Config.Profile> list = new JList<>(model);
        JTextField name = new JTextField();
        JComboBox<String> ver = new JComboBox<>();
        ver.setEditable(true);
        JComboBox<String> loader = new JComboBox<>(new String[]{"Vanilla", "Fabric", "NeoForge"});
        JSpinner ram = new JSpinner(new SpinnerNumberModel(4096, 1024, 32768, 512));
        JCheckBox mod = new JCheckBox("Мод Nova Visuals", true);

        Runnable reload = () -> {
            model.clear();
            for (Config.Profile p : Main.cfg.profiles) model.addElement(p);
        };
        reload.run();

        ver.addPopupMenuListener(new javax.swing.event.PopupMenuListener() {
            public void popupMenuWillBecomeVisible(javax.swing.event.PopupMenuEvent e) {
                if (ver.getItemCount() == 0)
                    for (int i = 0; i < Main.versionBox.getItemCount(); i++) ver.addItem(Main.versionBox.getItemAt(i));
            }

            public void popupMenuWillBecomeInvisible(javax.swing.event.PopupMenuEvent e) { }

            public void popupMenuCanceled(javax.swing.event.PopupMenuEvent e) { }
        });

        list.addListSelectionListener(e -> {
            Config.Profile p = list.getSelectedValue();
            if (p == null) return;
            name.setText(p.name);
            ver.setSelectedItem(p.version);
            for (int i = 0; i < Main.LOADERS.length; i++) if (Main.LOADERS[i].equals(p.loader)) loader.setSelectedIndex(i);
            ram.setValue(p.ramMb);
            mod.setSelected(p.mod);
        });

        JButton save = new JButton("Сохранить");
        save.putClientProperty("JButton.buttonType", "default");
        save.addActionListener(e -> {
            String n = name.getText().trim();
            if (n.isEmpty()) {
                JOptionPane.showMessageDialog(Main.frame, "Введи название сборки.");
                return;
            }
            Config.Profile p = null;
            for (Config.Profile q : Main.cfg.profiles) if (q.name.equals(n)) p = q;
            if (p == null) {
                p = new Config.Profile();
                p.name = n;
                Main.cfg.profiles.add(p);
            }
            Object v = ver.getSelectedItem();
            p.version = v == null ? "" : v.toString().trim();
            p.loader = Main.LOADERS[loader.getSelectedIndex()];
            p.ramMb = (Integer) ram.getValue();
            p.mod = mod.isSelected();
            Main.cfg.save();
            reload.run();
        });
        JButton fresh = new JButton("Новая");
        fresh.addActionListener(e -> {
            list.clearSelection();
            name.setText("");
        });
        JButton del = new JButton("Удалить");
        del.addActionListener(e -> {
            Config.Profile p = list.getSelectedValue();
            if (p == null) return;
            if (JOptionPane.showConfirmDialog(Main.frame, "Удалить сборку «" + p.name + "» из списка? Папка игры останется на диске.",
                    "Удаление", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
            Main.cfg.profiles.remove(p);
            if (p.name.equals(Main.cfg.profile)) useProfile(null);
            Main.cfg.save();
            reload.run();
        });
        JButton use = new JButton("Выбрать для игры");
        use.addActionListener(e -> {
            Config.Profile p = list.getSelectedValue();
            if (p == null) return;
            useProfile(p);
            reload.run();
            Main.log("Выбрана сборка «" + p.name + "». Нажми «Играть».");
        });
        JButton none = new JButton("Без сборки");
        none.addActionListener(e -> {
            useProfile(null);
            reload.run();
        });
        JButton folder = new JButton("Папка");
        folder.addActionListener(e -> {
            Config.Profile p = list.getSelectedValue();
            if (p == null) return;
            String old = Game.profileName;
            Game.profileName = p.name;
            Path d = Game.instanceDir(p.version, p.loader);
            Game.profileName = old;
            openPath(d);
        });

        Main.Round card = new Main.Round(new GridBagLayout(), 20, Main.CARD);
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(4, 4, 4, 4);
        c.fill = GridBagConstraints.HORIZONTAL;
        c.gridx = 0; c.gridy = 0; c.weightx = 0; card.add(Main.muted("Название"), c);
        c.gridx = 1; c.weightx = 1; card.add(name, c);
        c.gridx = 0; c.gridy = 1; c.weightx = 0; card.add(Main.muted("Версия"), c);
        c.gridx = 1; c.weightx = 1; card.add(ver, c);
        c.gridx = 0; c.gridy = 2; c.weightx = 0; card.add(Main.muted("Загрузчик"), c);
        c.gridx = 1; c.weightx = 1; card.add(loader, c);
        c.gridx = 0; c.gridy = 3; c.weightx = 0; card.add(Main.muted("Память, МБ"), c);
        c.gridx = 1; c.weightx = 1; card.add(ram, c);
        c.gridx = 1; c.gridy = 4; card.add(mod, c);
        c.gridy = 5; card.add(buttons(save, fresh, del), c);
        c.gridy = 6; card.add(buttons(use, none, folder), c);

        JPanel body = new JPanel(new BorderLayout(10, 0));
        body.setOpaque(false);
        JScrollPane sp = scroll(list);
        sp.setPreferredSize(new Dimension(230, 0));
        body.add(sp, BorderLayout.WEST);
        JPanel right = new JPanel(new BorderLayout(0, 8));
        right.setOpaque(false);
        right.add(card, BorderLayout.NORTH);
        right.add(Main.muted("<html>Сборка — отдельная папка игры со своими модами, настройками и миром.<br>"
                + "★ — выбранная сборка. «Без сборки» возвращает стандартную папку «версия-загрузчик».</html>"), BorderLayout.CENTER);
        body.add(right, BorderLayout.CENTER);
        return shell("Сборки", body);
    }

    private static void useProfile(Config.Profile p) {
        Main.cfg.profile = p == null ? "" : p.name;
        Game.profileName = Main.cfg.profile;
        Main.cfg.save();
        if (p == null) return;
        Main.versionBox.setSelectedItem(p.version);
        for (int i = 0; i < Main.LOADERS.length; i++) if (Main.LOADERS[i].equals(p.loader)) Main.loaderBox.setSelectedIndex(i);
        Main.modCheck.setSelected(p.mod);
        Main.ramSpin.setValue(p.ramMb);
    }

    // ---------- Ресурспаки и шейдеры ----------

    static JPanel packsPage() {
        JComboBox<String> type = new JComboBox<>(new String[]{"Ресурспаки", "Шейдеры"});
        JTextField query = new JTextField();
        query.putClientProperty("JTextField.placeholderText", "Название");
        JButton search = new JButton("Найти");
        search.putClientProperty("JButton.buttonType", "default");
        DefaultListModel<Mods.Hit> found = new DefaultListModel<>();
        JList<Mods.Hit> foundList = new JList<>(found);
        DefaultListModel<String> have = new DefaultListModel<>();
        JList<String> haveList = new JList<>(have);
        JLabel hint = Main.muted("");

        java.util.function.Supplier<String> kind = () -> type.getSelectedIndex() == 0 ? "resourcepack" : "shader";
        java.util.function.Supplier<Path> dir = () -> instance().resolve(type.getSelectedIndex() == 0 ? "resourcepacks" : "shaderpacks");
        Runnable refreshHave = () -> {
            have.clear();
            try (Stream<Path> s = Files.isDirectory(dir.get()) ? Files.list(dir.get()) : Stream.<Path>empty()) {
                s.map(p -> p.getFileName().toString()).sorted().forEach(have::addElement);
            } catch (IOException ignored) {
            }
        };
        Runnable hintUpd = () -> hint.setText(type.getSelectedIndex() == 0
                ? "Ресурспак после установки включи в игре: Настройки → Ресурспаки."
                : "Шейдеры работают с модом Iris (поставь его во вкладке «Моды», загрузчик Fabric).");
        hintUpd.run();
        refreshHave.run();
        type.addActionListener(e -> {
            found.clear();
            hintUpd.run();
            refreshHave.run();
        });

        search.addActionListener(e -> {
            String mc = mcVersion();
            if (mc.isEmpty()) {
                JOptionPane.showMessageDialog(Main.frame, "Выбери версию игры на вкладке «Играть».");
                return;
            }
            search.setEnabled(false);
            new Thread(() -> {
                try {
                    List<Mods.Hit> hits = Mods.searchPacks(query.getText().trim(), mc, kind.get());
                    SwingUtilities.invokeLater(() -> {
                        found.clear();
                        hits.forEach(found::addElement);
                        if (hits.isEmpty()) Main.log("Ничего не найдено для " + mc + ".");
                    });
                } catch (Exception ex) {
                    Main.log("Ошибка поиска: " + ex.getMessage());
                } finally {
                    SwingUtilities.invokeLater(() -> search.setEnabled(true));
                }
            }, "packs-search").start();
        });
        query.addActionListener(e -> search.doClick());

        JButton install = new JButton("Установить");
        install.addActionListener(e -> {
            Mods.Hit h = foundList.getSelectedValue();
            if (h == null) return;
            Path d = dir.get();
            new Thread(() -> {
                try {
                    Mods.installPack(h, mcVersion(), d, Main::log);
                    SwingUtilities.invokeLater(refreshHave);
                } catch (Exception ex) {
                    Main.log("Ошибка установки: " + ex.getMessage());
                }
            }, "packs-install").start();
        });
        JButton open = new JButton("Папка");
        open.addActionListener(e -> openPath(dir.get()));
        JButton remove = new JButton("Удалить выбранное");
        remove.addActionListener(e -> {
            String f = haveList.getSelectedValue();
            if (f == null) return;
            try {
                Files.deleteIfExists(dir.get().resolve(f));
            } catch (IOException ex) {
                Main.log("Не удалось удалить: " + ex.getMessage());
            }
            refreshHave.run();
        });

        JPanel top = new JPanel(new BorderLayout(6, 0));
        top.setOpaque(false);
        top.add(type, BorderLayout.WEST);
        top.add(query, BorderLayout.CENTER);
        top.add(search, BorderLayout.EAST);

        JPanel mid = new JPanel(new GridLayout(1, 2, 10, 0));
        mid.setOpaque(false);
        JPanel l = new JPanel(new BorderLayout(0, 6));
        l.setOpaque(false);
        l.add(Main.muted("Найдено на Modrinth"), BorderLayout.NORTH);
        l.add(scroll(foundList), BorderLayout.CENTER);
        l.add(buttons(install), BorderLayout.SOUTH);
        JPanel r = new JPanel(new BorderLayout(0, 6));
        r.setOpaque(false);
        r.add(Main.muted("Установлено в этой сборке"), BorderLayout.NORTH);
        r.add(scroll(haveList), BorderLayout.CENTER);
        r.add(buttons(open, remove), BorderLayout.SOUTH);
        mid.add(l);
        mid.add(r);

        JPanel body = new JPanel(new BorderLayout(0, 8));
        body.setOpaque(false);
        body.add(top, BorderLayout.NORTH);
        body.add(mid, BorderLayout.CENTER);
        body.add(hint, BorderLayout.SOUTH);
        return shell("Ресурспаки и шейдеры", body);
    }

    // ---------- Скины ----------

    private static final class SkinView extends JComponent {
        private BufferedImage img;
        private String msg = "Скин ещё не загружен.";

        void set(BufferedImage i, String m) {
            img = i;
            msg = m;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            if (img == null) {
                g.setColor(Main.MUTED);
                g.drawString(msg, 10, 24);
                g.dispose();
                return;
            }
            int u = Math.max(2, Math.min(getHeight() / 34, getWidth() / 18));
            int ox = (getWidth() - 16 * u) / 2, oy = (getHeight() - 32 * u) / 2;
            boolean modern = img.getHeight() >= 64;
            part(g, ox, oy, u, 4, 0, 8, 8, 8, 8, false);        // голова
            part(g, ox, oy, u, 4, 0, 40, 8, 8, 8, false);       // шапка
            part(g, ox, oy, u, 4, 8, 20, 20, 8, 12, false);     // тело
            part(g, ox, oy, u, 0, 8, 44, 20, 4, 12, false);     // правая рука
            if (modern) part(g, ox, oy, u, 12, 8, 36, 52, 4, 12, false);
            else part(g, ox, oy, u, 12, 8, 44, 20, 4, 12, true);
            part(g, ox, oy, u, 4, 20, 4, 20, 4, 12, false);     // правая нога
            if (modern) part(g, ox, oy, u, 8, 20, 20, 52, 4, 12, false);
            else part(g, ox, oy, u, 8, 20, 4, 20, 4, 12, true);
            g.dispose();
        }

        private void part(Graphics2D g, int ox, int oy, int u, int dx, int dy, int sx, int sy, int w, int h, boolean flip) {
            if (sx + w > img.getWidth() || sy + h > img.getHeight()) return;
            int x1 = ox + dx * u, y1 = oy + dy * u, x2 = x1 + w * u, y2 = y1 + h * u;
            if (flip) g.drawImage(img, x2, y1, x1, y2, sx, sy, sx + w, sy + h, null);
            else g.drawImage(img, x1, y1, x2, y2, sx, sy, sx + w, sy + h, null);
        }
    }

    static JPanel skinsPage() {
        SkinView view = new SkinView();
        JLabel who = Main.muted("");
        Runnable load = () -> new Thread(() -> {
            int i = Main.cfg.active;
            if (i < 0 || i >= Main.cfg.accounts.size()) {
                SwingUtilities.invokeLater(() -> {
                    who.setText("Нет аккаунта");
                    view.set(null, "Добавь аккаунт на вкладке «Аккаунты».");
                });
                return;
            }
            Config.Account a = Main.cfg.accounts.get(i);
            SwingUtilities.invokeLater(() -> who.setText(a.name + (a.type.equals("ely") ? "  ·  Ely.by" : "  ·  Microsoft")));
            try {
                String url;
                if (a.type.equals("ely")) {
                    url = "https://skinsystem.ely.by/skins/" + Http.enc(a.name) + ".png";
                } else {
                    JsonObject p = Http.getJson("https://sessionserver.mojang.com/session/minecraft/profile/" + a.uuid.replace("-", ""));
                    String v = p.getAsJsonArray("properties").get(0).getAsJsonObject().get("value").getAsString();
                    JsonObject tex = JsonParser.parseString(new String(Base64.getDecoder().decode(v))).getAsJsonObject();
                    url = tex.getAsJsonObject("textures").getAsJsonObject("SKIN").get("url").getAsString();
                }
                Path tmp = Config.ROOT.resolve("skin-preview.png");
                Files.deleteIfExists(tmp);
                Http.download(url, tmp, null);
                BufferedImage img = ImageIO.read(tmp.toFile());
                SwingUtilities.invokeLater(() -> view.set(img, img == null ? "Не удалось прочитать скин." : ""));
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> view.set(null, "Скин не найден (" + ex.getMessage() + ")."));
            }
        }, "skin").start();

        JButton refresh = new JButton("Обновить");
        refresh.addActionListener(e -> load.run());
        JButton site = new JButton("Сменить скин на сайте");
        site.putClientProperty("JButton.buttonType", "default");
        site.addActionListener(e -> {
            int i = Main.cfg.active;
            boolean ely = i >= 0 && i < Main.cfg.accounts.size() && Main.cfg.accounts.get(i).type.equals("ely");
            Main.openBrowser(ely ? "https://ely.by/skins" : "https://www.minecraft.net/msaprofile/mygames/editskin");
        });
        JPanel side = new JPanel(new BorderLayout(0, 10));
        side.setOpaque(false);
        side.add(who, BorderLayout.NORTH);
        side.add(buttons(site, refresh), BorderLayout.SOUTH);
        side.add(Main.muted("<html>Смена скина и плаща идёт на сайте сервиса, лаунчер показывает текущий.<br>"
                + "После смены нажми «Обновить».</html>"), BorderLayout.CENTER);

        Main.Round card = new Main.Round(new BorderLayout(12, 0), 20, Main.CARD);
        card.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        view.setPreferredSize(new Dimension(220, 300));
        card.add(view, BorderLayout.WEST);
        card.add(side, BorderLayout.CENTER);
        JPanel page = shell("Скины", card);
        page.addComponentListener(new java.awt.event.ComponentAdapter() {
            boolean first = true;

            @Override
            public void componentShown(java.awt.event.ComponentEvent e) {
                load.run();
            }

            @Override
            public void componentResized(java.awt.event.ComponentEvent e) {
                if (first && page.isShowing()) {
                    first = false;
                    load.run();
                }
            }
        });
        return page;
    }

    // ---------- Скриншоты ----------

    static JPanel shotsPage() {
        DefaultListModel<Path> model = new DefaultListModel<>();
        JList<Path> list = new JList<>(model);
        list.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean s, boolean f) {
                Path p = (Path) v;
                String inst = p.getParent().getParent().getFileName().toString();
                return super.getListCellRendererComponent(l, inst + "  ·  " + p.getFileName(), i, s, f);
            }
        });
        JLabel preview = new JLabel("", SwingConstants.CENTER);
        preview.setForeground(Main.MUTED);

        Runnable reload = () -> {
            model.clear();
            Path inst = Config.ROOT.resolve("instances");
            List<Path> all = new ArrayList<>();
            if (Files.isDirectory(inst)) {
                try (Stream<Path> s = Files.walk(inst, 3)) {
                    s.filter(p -> p.getParent() != null && p.getParent().getFileName().toString().equals("screenshots")
                            && p.toString().toLowerCase().endsWith(".png")).forEach(all::add);
                } catch (IOException ignored) {
                }
            }
            all.sort(Comparator.comparingLong((Path p) -> p.toFile().lastModified()).reversed());
            all.forEach(model::addElement);
            preview.setIcon(null);
            preview.setText(all.isEmpty() ? "Скриншотов пока нет. Делай их в игре клавишей F2." : "");
        };
        reload.run();

        list.addListSelectionListener(e -> {
            Path p = list.getSelectedValue();
            if (p == null || e.getValueIsAdjusting()) return;
            new Thread(() -> {
                try {
                    BufferedImage img = ImageIO.read(p.toFile());
                    if (img == null) return;
                    int w = Math.max(200, preview.getWidth()), h = Math.max(150, preview.getHeight());
                    double k = Math.min((double) w / img.getWidth(), (double) h / img.getHeight());
                    Image sc = img.getScaledInstance((int) (img.getWidth() * k), (int) (img.getHeight() * k), Image.SCALE_SMOOTH);
                    SwingUtilities.invokeLater(() -> {
                        preview.setText("");
                        preview.setIcon(new ImageIcon(sc));
                    });
                } catch (IOException ignored) {
                }
            }, "shot").start();
        });

        JButton open = new JButton("Открыть");
        open.addActionListener(e -> {
            Path p = list.getSelectedValue();
            if (p != null) openPath(p);
        });
        JButton del = new JButton("Удалить");
        del.addActionListener(e -> {
            Path p = list.getSelectedValue();
            if (p == null) return;
            if (JOptionPane.showConfirmDialog(Main.frame, "Удалить " + p.getFileName() + "?", "Удаление",
                    JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
            try {
                Files.deleteIfExists(p);
            } catch (IOException ex) {
                Main.log("Не удалось удалить: " + ex.getMessage());
            }
            reload.run();
        });
        JButton folder = new JButton("Папка");
        folder.addActionListener(e -> {
            Path p = list.getSelectedValue();
            openPath(p != null ? p.getParent() : instance().resolve("screenshots"));
        });
        JButton refresh = new JButton("Обновить");
        refresh.addActionListener(e -> reload.run());

        JPanel body = new JPanel(new BorderLayout(10, 0));
        body.setOpaque(false);
        JScrollPane sp = scroll(list);
        sp.setPreferredSize(new Dimension(260, 0));
        body.add(sp, BorderLayout.WEST);
        body.add(preview, BorderLayout.CENTER);
        body.add(buttons(open, del, folder, refresh), BorderLayout.SOUTH);
        JPanel page = shell("Скриншоты", body);
        page.addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override
            public void componentShown(java.awt.event.ComponentEvent e) {
                reload.run();
            }
        });
        return page;
    }

    // ---------- Новости ----------

    static JPanel newsPage() {
        JTextArea out = output();
        JButton refresh = new JButton("Обновить");
        Runnable load = () -> new Thread(() -> {
            SwingUtilities.invokeLater(() -> out.setText("Загружаю...\n"));
            StringBuilder sb = new StringBuilder();
            String[][] src = {{"Лаунчер", "launcher"}, {"Мод Fabric", "visual-client-1.21.11"}, {"Мод NeoForge", "neoforge-1.21.11"}};
            for (String[] s : src) {
                sb.append("== ").append(s[0]).append(" ==\n");
                try {
                    JsonArray a = JsonParser.parseString(Http.get("https://api.github.com/repos/" + Updater.REPO
                            + "/commits?sha=" + s[1] + "&per_page=12", "Accept", "application/vnd.github+json")).getAsJsonArray();
                    for (JsonElement e : a) {
                        JsonObject c = e.getAsJsonObject().getAsJsonObject("commit");
                        String date = c.getAsJsonObject("author").get("date").getAsString();
                        String msg = c.get("message").getAsString().split("\n")[0];
                        sb.append(date, 0, 10).append("  ").append(msg).append('\n');
                    }
                } catch (Exception ex) {
                    sb.append("Не удалось загрузить: ").append(ex.getMessage()).append('\n');
                }
                sb.append('\n');
            }
            SwingUtilities.invokeLater(() -> {
                out.setText(sb.toString());
                out.setCaretPosition(0);
            });
        }, "news").start();
        refresh.addActionListener(e -> load.run());

        JPanel body = new JPanel(new BorderLayout(0, 8));
        body.setOpaque(false);
        body.add(scroll(out), BorderLayout.CENTER);
        body.add(buttons(refresh), BorderLayout.SOUTH);
        JPanel page = shell("Новости", body);
        page.addComponentListener(new java.awt.event.ComponentAdapter() {
            boolean done;

            @Override
            public void componentShown(java.awt.event.ComponentEvent e) {
                if (!done) {
                    done = true;
                    load.run();
                }
            }
        });
        return page;
    }

    // ---------- Диагностика ----------

    private static int status(String url) {
        try {
            HttpClient c = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
                    .connectTimeout(Duration.ofSeconds(8)).build();
            HttpResponse<Void> r = c.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(12))
                    .header("User-Agent", "NovaLauncher").GET().build(), HttpResponse.BodyHandlers.discarding());
            return r.statusCode();
        } catch (Exception e) {
            return -1;
        }
    }

    private static long size(Path p) {
        if (!Files.exists(p)) return 0;
        try (Stream<Path> s = Files.walk(p)) {
            return s.filter(Files::isRegularFile).mapToLong(f -> f.toFile().length()).sum();
        } catch (IOException e) {
            return 0;
        }
    }

    private static String mb(long b) {
        return String.format("%.1f МБ", b / 1048576.0);
    }

    private static void run(JButton b, Runnable r) {
        b.setEnabled(false);
        new Thread(() -> {
            try {
                r.run();
            } finally {
                SwingUtilities.invokeLater(() -> b.setEnabled(true));
            }
        }, "diag").start();
    }

    static JPanel diagPage() {
        JTextArea out = output();
        JButton net = new JButton("Сеть");
        net.addActionListener(e -> run(net, () -> {
            append(out, "— Проверка сети —");
            String[][] hosts = {{"Mojang", "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"},
                    {"Ely.by", "https://authserver.ely.by/api/authlib-injector"},
                    {"Modrinth", "https://api.modrinth.com/v2/"}, {"GitHub", "https://api.github.com/"},
                    {"Fabric", "https://meta.fabricmc.net/v2/versions/game"},
                    {"NeoForge", "https://maven.neoforged.net/releases/"}};
            for (String[] h : hosts) {
                int s = status(h[1]);
                append(out, (s >= 200 && s < 400 ? "OK     " : "ОШИБКА ") + h[0] + (s > 0 ? " (HTTP " + s + ")" : " (нет соединения)"));
            }
        }));
        JButton java = new JButton("Java");
        java.addActionListener(e -> run(java, () -> {
            append(out, "— Java —");
            try {
                String j = Game.resolveJava(Main.cfg.javaPath, s -> append(out, s));
                append(out, "Путь: " + j);
                Process pr = new ProcessBuilder(j, "-version").redirectErrorStream(true).start();
                append(out, new String(pr.getInputStream().readAllBytes()).trim());
            } catch (Exception ex) {
                append(out, "ОШИБКА: " + ex.getMessage());
            }
        }));
        JButton files = new JButton("Файлы игры");
        files.addActionListener(e -> run(files, () -> {
            append(out, "— Проверка файлов (jar-архивов) —");
            List<Path> bad = new ArrayList<>();
            int n = 0;
            for (String d : new String[]{"libraries", "versions"}) {
                Path dir = Config.ROOT.resolve(d);
                if (!Files.isDirectory(dir)) continue;
                try (Stream<Path> s = Files.walk(dir)) {
                    for (Path p : s.filter(f -> f.toString().endsWith(".jar")).toList()) {
                        n++;
                        try (ZipFile z = new ZipFile(p.toFile())) {
                            z.size();
                        } catch (Exception ex) {
                            bad.add(p);
                        }
                    }
                } catch (IOException ignored) {
                }
            }
            append(out, "Проверено файлов: " + n + ", повреждено: " + bad.size());
            if (!bad.isEmpty()) {
                int ans = JOptionPane.showConfirmDialog(Main.frame, "Найдено повреждённых файлов: " + bad.size()
                        + ". Удалить их? При запуске игры они скачаются заново.", "Диагностика", JOptionPane.YES_NO_OPTION);
                if (ans == JOptionPane.YES_OPTION) {
                    for (Path p : bad) {
                        try {
                            Files.deleteIfExists(p);
                            append(out, "Удалён: " + p.getFileName());
                        } catch (IOException ex) {
                            append(out, "Не удалось удалить: " + p.getFileName());
                        }
                    }
                }
            }
        }));
        JButton disk = new JButton("Занято места");
        disk.addActionListener(e -> run(disk, () -> {
            append(out, "— Данные лаунчера —");
            for (String d : new String[]{"instances", "libraries", "assets", "versions", "java"})
                append(out, d + ": " + mb(size(Config.ROOT.resolve(d))));
            try {
                append(out, "Свободно на диске: " + mb(Files.getFileStore(Config.ROOT.getParent()).getUsableSpace()));
            } catch (IOException ignored) {
            }
        }));
        JButton clear = new JButton("Очистить кэш");
        clear.addActionListener(e -> run(clear, () -> {
            append(out, "— Очистка —");
            long before = size(Config.ROOT);
            Updater.cleanup();
            try (Stream<Path> s = Files.walk(Config.ROOT)) {
                for (Path p : s.filter(f -> f.toString().endsWith(".part") || f.getFileName().toString().startsWith("java-download")).toList())
                    Files.deleteIfExists(p);
            } catch (IOException ignored) {
            }
            append(out, "Освобождено: " + mb(Math.max(0, before - size(Config.ROOT))));
        }));
        JButton dropJava = new JButton("Удалить скачанную Java");
        dropJava.addActionListener(e -> run(dropJava, () -> {
            Path j = Config.ROOT.resolve("java");
            try (Stream<Path> s = Files.exists(j) ? Files.walk(j) : Stream.<Path>empty()) {
                for (Path p : s.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
                append(out, "Скачанная Java удалена. При следующем запуске она скачается заново, если понадобится.");
            } catch (IOException ex) {
                append(out, "Не удалось удалить: " + ex.getMessage());
            }
        }));
        JButton all = new JButton("Проверить всё");
        all.putClientProperty("JButton.buttonType", "default");
        all.addActionListener(e -> {
            net.doClick();
            java.doClick();
            disk.doClick();
        });

        JPanel body = new JPanel(new BorderLayout(0, 8));
        body.setOpaque(false);
        body.add(scroll(out), BorderLayout.CENTER);
        JPanel bar = new JPanel(new GridLayout(2, 4, 6, 6));
        bar.setOpaque(false);
        for (JButton b : new JButton[]{all, net, java, files, disk, clear, dropJava}) bar.add(b);
        body.add(bar, BorderLayout.SOUTH);
        return shell("Диагностика", body);
    }

    // ---------- О лаунчере ----------

    static JPanel aboutPage() {
        String build = Updater.current();
        JTextArea t = output();
        t.setText("Nova Launcher\n\n"
                + "Сборка: " + (build.isEmpty() ? "из исходников" : build.substring(0, Math.min(8, build.length()))) + "\n"
                + "Система: " + System.getProperty("os.name") + " " + System.getProperty("os.arch") + "\n"
                + "Java лаунчера: " + System.getProperty("java.version") + "\n"
                + "Папка данных: " + Config.ROOT + "\n"
                + "Автообновление: " + (Main.cfg.autoUpdate ? "включено" : "выключено") + "\n");
        JButton upd = new JButton("Проверить обновление");
        upd.putClientProperty("JButton.buttonType", "default");
        upd.addActionListener(e -> Main.checkUpdate(true));
        JButton folder = new JButton("Папка лаунчера");
        folder.addActionListener(e -> openPath(Config.ROOT));
        JButton rel = new JButton("Страница на GitHub");
        rel.addActionListener(e -> Main.openBrowser(Updater.PAGE));

        Main.Round card = new Main.Round(new BorderLayout(0, 10), 20, Main.CARD);
        card.setBorder(BorderFactory.createEmptyBorder(14, 14, 14, 14));
        card.add(t, BorderLayout.CENTER);
        card.add(buttons(upd, folder, rel), BorderLayout.SOUTH);
        return shell("О лаунчере", card);
    }
}

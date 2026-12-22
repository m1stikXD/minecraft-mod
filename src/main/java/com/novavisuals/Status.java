package com.novavisuals;

import java.util.Properties;

/**
 * Статус мода: В сети, Не беспокоить, Невидимка. Другие игроки его не видят (общего сервера нет),
 * он меняет только то, что мод показывает и о чём уведомляет тебя.
 */
public enum Status {
    ONLINE("В сети", "§a", 0xFF55FF55, "Всё работает как обычно."),
    DND("Не беспокоить", "§c", 0xFFFF5555, "Без уведомлений: друзья онлайн, уведомления о входе друзей и строка «Что играет» скрыты."),
    INVISIBLE("Невидимка", "§7", 0xFF9090A0, "Мод прячет весь свой HUD и подписи (плашку, статистику, цели, брони, траекторию), как для скриншота или стрима. Визуальные эффекты в мире остаются.");

    public final String title, code, desc;
    public final int color;

    Status(String title, String code, int color, String desc) {
        this.title = title;
        this.code = code;
        this.color = color;
        this.desc = desc;
    }

    public static Status current = ONLINE;

    public static boolean quiet() {
        return current != ONLINE;
    }

    public static void load(Properties p) {
        try {
            current = valueOf(p.getProperty("STATUS", "ONLINE"));
        } catch (IllegalArgumentException e) {
            current = ONLINE;
        }
    }

    public static void save(Properties p) {
        p.setProperty("STATUS", current.name());
    }
}

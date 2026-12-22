package com.novavisuals;

/** Твой статус: его видят друзья через сервер статусов (если он подключён). «Не беспокоить» ещё и глушит уведомления мода. */
public enum Status {
    ONLINE("В сети", "online", 0xFF55FF55),
    DND("Не беспокоить", "dnd", 0xFFFF5555),
    INVISIBLE("Невидимка", "invisible", 0xFF9090A0);

    public final String title, wire;
    public final int color;

    Status(String title, String wire, int color) {
        this.title = title;
        this.wire = wire;
        this.color = color;
    }

    public static Status current = ONLINE;

    public static boolean quiet() {
        return current == DND;
    }
}

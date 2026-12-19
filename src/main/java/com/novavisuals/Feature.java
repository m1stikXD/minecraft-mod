package com.novavisuals;

public enum Feature {
    ARMOR_HUD("HUD брони", true),
    EFFECTS_HUD("HUD эффектов", true),
    TARGET_HUD("Информация о цели", true),
    INFO_HUD("FPS и координаты", true),
    HOTBAR_TARGET("Ник и HP цели над хотбаром", true),
    TARGET_GLOW("Подсветка цели в прицеле", true),
    INV_MOVE("Ходьба в инвентаре (одиночная)", false),
    HIT_PARTICLES("Частицы при ударе", true),
    JUMP_CIRCLES("Круги при прыжке", true),
    TRAILS("След за игроком", false),
    ALWAYS_DAY("Всегда день", false),
    PINK_FOG("Фиолетовый туман", false);

    public final String title;
    public boolean enabled;

    Feature(String title, boolean enabled) {
        this.title = title;
        this.enabled = enabled;
    }
}

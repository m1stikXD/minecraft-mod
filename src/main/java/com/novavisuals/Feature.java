package com.novavisuals;

public enum Feature {
    ARMOR_HUD("HUD брони", Category.HUD, true),
    EFFECTS_HUD("HUD эффектов", Category.HUD, true),
    TARGET_HUD("Информация о цели", Category.HUD, true),
    INFO_HUD("FPS и координаты", Category.HUD, true),
    HOTBAR_TARGET("Ник и HP над хотбаром", Category.HUD, true),
    TARGET_GLOW("Подсветка цели", Category.EFFECTS, true),
    ITEM_GLOW("Подсветка предметов", Category.EFFECTS, true),
    PUDGE_HOOK("Хук Пуджа при убийстве", Category.EFFECTS, true),
    HIT_PARTICLES("Частицы при ударе", Category.EFFECTS, true),
    JUMP_CIRCLES("Круги при прыжке", Category.EFFECTS, true),
    TRAILS("След за игроком", Category.EFFECTS, false),
    ALWAYS_DAY("Всегда день", Category.WORLD, false),
    PINK_FOG("Фиолетовый туман", Category.WORLD, false),
    SKY_SUNSET("GTA: закат", Category.SKY, false),
    SKY_DAY("GTA: ясный день", Category.SKY, false),
    SKY_NEON("GTA: неон", Category.SKY, false),
    FAST_EXP("Быстрый EXP", Category.PLAYER, false),
    INV_MOVE("Ходьба и бег в инвентаре", Category.PLAYER, false);

    public enum Category {
        HUD("HUD"), EFFECTS("Эффекты"), WORLD("Мир"), SKY("Небо"), PLAYER("Игрок");

        public final String title;

        Category(String title) {
            this.title = title;
        }
    }

    public final String title;
    public final Category category;
    public boolean enabled;

    Feature(String title, Category category, boolean enabled) {
        this.title = title;
        this.category = category;
        this.enabled = enabled;
    }
}

package com.novavisuals;

public enum Feature {
    ARMOR_HUD("HUD брони", Category.HUD, true,
            "Слева над хотбаром показывает надетую броню и сколько процентов прочности у каждой вещи осталось."),
    EFFECTS_HUD("HUD эффектов", Category.HUD, true,
            "Список действующих эффектов зелий с уровнем и оставшимся временем в левом верхнем углу."),
    TARGET_HUD("Информация о цели", Category.HUD, true,
            "Рядом с прицелом показывает имя существа, на которое ты смотришь, его здоровье и полоску HP."),
    INFO_HUD("FPS и координаты", Category.HUD, true,
            "Маленькая плашка в углу с текущим FPS и твоими координатами X Y Z."),
    HOTBAR_TARGET("Ник и HP над хотбаром", Category.HUD, true,
            "Когда смотришь на игрока или моба, над хотбаром появляется его ник и сколько у него осталось HP."),
    TARGET_GLOW("Подсветка цели", Category.EFFECTS, true,
            "Существо, на которое ты навёл прицел, обводится свечением. Через стены не работает."),
    ITEM_GLOW("Подсветка предметов", Category.EFFECTS, true,
            "Выброшенные предметы на земле светятся, если ты их видишь и они ближе 24 блоков. За стенами свечения нет."),
    PUDGE_HOOK("Хук Пуджа при убийстве", Category.KILL, true,
            "Убитое тобой существо цепляется за хук, подтягивается к тебе и взрывается. Виден только у тебя, на сервер не влияет."),
    KILL_SOUL("Души", Category.KILL, false,
            "Из убитого существа вылетают души и поднимаются вверх. Виден только у тебя."),
    KILL_LIGHTNING("Молния", Category.KILL, false,
            "В месте убийства бьёт молния. Это только картинка и гром на твоём экране, поджогов и урона нет."),
    KILL_FIREWORK("Салют", Category.KILL, false,
            "На месте убийства раскрывается фейерверк со звуком."),
    KILL_TOTEM("Тотем бессмертия", Category.KILL, false,
            "Золотой взрыв частиц и звук тотема, как при его срабатывании."),
    KILL_PORTAL("Портал", Category.KILL, false,
            "Существо исчезает в вихре фиолетовых частиц, как при телепортации эндермена."),
    KILL_CONFETTI("Конфетти", Category.KILL, false,
            "Разноцветное конфетти разлетается во все стороны."),
    HIT_PARTICLES("Частицы при ударе", Category.EFFECTS, true,
            "При каждом ударе по существу вылетает россыпь фейерверочных частиц."),
    JUMP_CIRCLES("Круги при прыжке", Category.EFFECTS, true,
            "В момент прыжка вокруг ног расходится кольцо светящихся частиц."),
    TRAILS("След за игроком", Category.EFFECTS, false,
            "Пока ты двигаешься, за тобой тянется фиолетовый шлейф из частиц."),
    ALWAYS_DAY("Всегда день", Category.WORLD, false,
            "На твоём экране всегда полдень. Сервер время не меняет, другие игроки видят обычную ночь."),
    SKY_COLOR("Цвет неба и тумана", Category.SKY, false,
            "Окрашивает небо и туман у горизонта в выбранный цвет. Цвет выбирается палитрой ниже."),
    FAST_EXP("Быстрый EXP", Category.PLAYER, false,
            "Убирает паузу между бросками бутылок опыта, пока ты сам держишь кнопку использования. На серверах с античитом может считаться нарушением."),
    INV_MOVE("Ходьба и бег в инвентаре", Category.PLAYER, false,
            "Позволяет ходить, прыгать и бежать с открытым инвентарём или сундуком. На серверах с античитом может считаться нарушением.");

    public enum Category {
        HUD("HUD"), EFFECTS("Эффекты"), KILL("Убийство"), WORLD("Мир"), SKY("Небо"), PLAYER("Игрок");

        public final String title;

        Category(String title) {
            this.title = title;
        }
    }

    public final String title;
    public final Category category;
    public final String desc;
    public boolean enabled;

    Feature(String title, Category category, boolean enabled, String desc) {
        this.title = title;
        this.category = category;
        this.enabled = enabled;
        this.desc = desc;
    }
}

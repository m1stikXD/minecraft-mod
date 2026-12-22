package com.novavisuals;

import net.minecraft.client.KeyMapping;

import java.util.List;

/** Клавиши мода. Их создают точки входа (Fabric или NeoForge), здесь они лежат для меню. */
public final class Binds {
    public static KeyMapping menu, zoom, editor, profile, lock, emote, freeLook, overlay;

    public static List<KeyMapping> all() {
        return java.util.stream.Stream.of(menu, zoom, editor, profile, lock, emote, freeLook, overlay).filter(java.util.Objects::nonNull).toList();
    }
}

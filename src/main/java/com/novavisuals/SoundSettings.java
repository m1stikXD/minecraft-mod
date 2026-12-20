package com.novavisuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.Properties;

/** Хит-звуки: отдельные настройки для обычного удара (индекс 0) и крита (индекс 1). */
public final class SoundSettings {
    private static final String[] BUILTIN = {"Хлопок", "Колокольчик", "Кристалл", "Дзынь", "Банджо",
            "Гитара", "Трезубец", "Щелчок", "Колокол", "Подбор"};
    private static final String[] IDS = {"entity.arrow.hit_player", "block.note_block.bell",
            "block.amethyst_block.chime", "entity.experience_orb.pickup", "block.note_block.banjo",
            "block.note_block.guitar", "item.trident.hit", "ui.button.click", "block.bell.use",
            "entity.item.pickup"};
    private static int count() {
        return BUILTIN.length + CustomSounds.names().size();
    }

    private static String nameAt(int idx) {
        if (idx < BUILTIN.length) return BUILTIN[idx];
        int c = idx - BUILTIN.length;
        var custom = CustomSounds.names();
        return c < custom.size() ? "★ " + custom.get(c) : "—";
    }

    private static Identifier idAt(int idx) {
        if (idx < BUILTIN.length) return Identifier.withDefaultNamespace(IDS[idx]);
        var custom = CustomSounds.names();
        int c = Math.min(idx - BUILTIN.length, custom.size() - 1);
        return Identifier.fromNamespaceAndPath("novavisuals", "custom_" + (c >= 0 ? custom.get(c) : "none"));
    }

    private static String keyAt(int idx) {
        return idx < BUILTIN.length ? "b:" + idx : "c:" + nameAt(idx).substring(2);
    }

    private static final float[] VOLUMES = {0.25f, 0.5f, 0.75f, 1.0f};
    private static final float[] PITCHES = {0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f};

    private static final int[] sound = {0, 2};
    private static final int[] volume = {3, 3};
    private static final int[] pitch = {2, 2};

    private static int i(boolean crit) {
        return crit ? 1 : 0;
    }

    public static String soundName(boolean crit) {
        return nameAt(Math.min(sound[i(crit)], count() - 1));
    }

    public static String volumeName(boolean crit) {
        return Math.round(VOLUMES[volume[i(crit)]] * 100) + "%";
    }

    public static String pitchName(boolean crit) {
        return String.valueOf(PITCHES[pitch[i(crit)]]);
    }

    public static void cycleSound(boolean crit, int d) {
        sound[i(crit)] = Math.floorMod(sound[i(crit)] + d, count());
        play(crit);
    }

    public static void cycleVolume(boolean crit, int d) {
        volume[i(crit)] = Math.max(0, Math.min(VOLUMES.length - 1, volume[i(crit)] + d));
        play(crit);
    }

    public static void cyclePitch(boolean crit, int d) {
        pitch[i(crit)] = Math.max(0, Math.min(PITCHES.length - 1, pitch[i(crit)] + d));
        play(crit);
    }

    public static void play(boolean crit) {
        int k = i(crit);
        SoundEvent event = SoundEvent.createVariableRangeEvent(idAt(Math.min(sound[k], count() - 1)));
        Minecraft.getInstance().getSoundManager()
                .play(SimpleSoundInstance.forUI(event, PITCHES[pitch[k]], VOLUMES[volume[k]]));
    }

    /** Вызывается при ударе игрока по сущности. Крит определяется так же, как в обычной игре. */
    public static void onAttack(Player player, Entity target) {
        if (!(target instanceof LivingEntity) || !(player instanceof LocalPlayer p)) return;
        boolean crit = p.getAttackStrengthScale(0.5f) > 0.9f && p.fallDistance > 0 && !p.onGround()
                && !p.onClimbable() && !p.isInWater() && !p.hasEffect(MobEffects.BLINDNESS)
                && !p.isPassenger() && !p.isSprinting();
        if (crit && Feature.CRIT_SOUND.enabled) play(true);
        else if (Feature.HIT_SOUND.enabled) play(false);
    }

    public static void load(Properties p) {
        for (int k = 0; k < 2; k++) {
            sound[k] = get(p, "SND_S" + k, sound[k], BUILTIN.length);
            String key = p.getProperty("SND_K" + k, "");
            if (key.startsWith("c:")) {
                int at = CustomSounds.names().indexOf(key.substring(2));
                if (at >= 0) sound[k] = BUILTIN.length + at;
            }
            volume[k] = get(p, "SND_V" + k, volume[k], VOLUMES.length);
            pitch[k] = get(p, "SND_P" + k, pitch[k], PITCHES.length);
        }
    }

    public static void save(Properties p) {
        for (int k = 0; k < 2; k++) {
            p.setProperty("SND_S" + k, String.valueOf(Math.min(sound[k], BUILTIN.length - 1)));
            p.setProperty("SND_K" + k, keyAt(Math.min(sound[k], count() - 1)));
            p.setProperty("SND_V" + k, String.valueOf(volume[k]));
            p.setProperty("SND_P" + k, String.valueOf(pitch[k]));
        }
    }

    private static int get(Properties p, String key, int def, int size) {
        try {
            int v = Integer.parseInt(p.getProperty(key, String.valueOf(def)));
            return Math.max(0, Math.min(size - 1, v));
        } catch (NumberFormatException e) {
            return def;
        }
    }
}

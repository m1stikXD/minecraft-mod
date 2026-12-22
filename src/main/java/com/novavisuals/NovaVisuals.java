package com.novavisuals;

import com.mojang.blaze3d.platform.InputConstants;
import com.novavisuals.mixin.MinecraftAccessor;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import org.lwjgl.glfw.GLFW;

@Mod(value = NovaVisuals.ID, dist = Dist.CLIENT)
public class NovaVisuals {
    public static final String ID = "novavisuals";

    private static KeyMapping menuKey, zoomKey, editorKey, profileKey, lockKey, emoteKey, freeLookKey, overlayKey;
    private static boolean wasOnGround = true;

    public NovaVisuals(IEventBus modBus, ModContainer container) {
        Config.load();
        KeyMapping.Category cat = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(ID, "main"));
        menuKey = new KeyMapping("key.novavisuals.menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, cat);
        zoomKey = new KeyMapping("key.novavisuals.zoom", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, cat);
        editorKey = new KeyMapping("key.novavisuals.editor", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, cat);
        profileKey = new KeyMapping("key.novavisuals.profile", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, cat);
        lockKey = new KeyMapping("key.novavisuals.lock", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z, cat);
        emoteKey = new KeyMapping("key.novavisuals.emote", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, cat);
        freeLookKey = new KeyMapping("key.novavisuals.freelook", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_ALT, cat);
        overlayKey = new KeyMapping("key.novavisuals.overlay", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_TAB, cat);
        Binds.overlay = overlayKey;
        Binds.freeLook = freeLookKey;
        Binds.emote = emoteKey;
        Binds.lock = lockKey;
        Binds.menu = menuKey;
        Binds.zoom = zoomKey;
        Binds.editor = editorKey;
        Binds.profile = profileKey;

        modBus.addListener((RegisterKeyMappingsEvent e) -> {
            e.register(menuKey);
            e.register(zoomKey);
            e.register(editorKey);
            e.register(profileKey);
            e.register(lockKey);
            e.register(emoteKey);
            e.register(freeLookKey);
            e.register(overlayKey);
        });
        modBus.addListener((RegisterGuiLayersEvent e) -> {
            e.registerBelowAll(Identifier.fromNamespaceAndPath(ID, "skygrade"),
                    (graphics, delta) -> SkyGrade.render(graphics));
            e.registerAboveAll(Identifier.fromNamespaceAndPath(ID, "hud"),
                    (graphics, delta) -> Hud.render(graphics, graphics.guiWidth(), graphics.guiHeight()));
        });

        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre e) -> {
            if (Crosshair.replaces() && e.getName().equals(net.neoforged.neoforge.client.gui.VanillaGuiLayers.CROSSHAIR)) {
                e.setCanceled(true);
                Crosshair.draw(e.getGuiGraphics(), e.getGuiGraphics().guiWidth(), e.getGuiGraphics().guiHeight());
            }
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ScreenEvent.MouseScrolled.Pre e) -> {
            if (FastInventory.onScroll(Minecraft.getInstance(), e.getScreen(), e.getScrollDeltaY())) e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ScreenEvent.Render.Post e) ->
                ShulkerPreview.render(e.getGuiGraphics(), e.getScreen(), e.getMouseX(), e.getMouseY()));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Pre e) -> {
            Minecraft mc = Minecraft.getInstance();
            invMove(mc);
            fastExp(mc);
            Optimizer.tick(mc);
        });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> tick(Minecraft.getInstance()));
        NeoForge.EVENT_BUS.addListener((AttackEntityEvent e) -> {
            var player = e.getEntity();
            var level = player.level();
            var target = e.getTarget();
            if (!level.isClientSide()) return;
            PudgeHook.onAttack(target);
            SoundSettings.onAttack(player, target);
            if (Feature.HIT_PARTICLES.enabled) {
                for (int i = 0; i < 20; i++) {
                    level.addAlwaysVisibleParticle(ParticleTypes.FIREWORK,
                            target.getX(), target.getY() + target.getBbHeight() / 2, target.getZ(),
                            (Math.random() - 0.5) * 0.4, (Math.random() - 0.5) * 0.4, (Math.random() - 0.5) * 0.4);
                }
            }
        });
    }

    /** Ходьба с открытым инвентарём. Выключена по умолчанию, включается в меню. */
    private static void invMove(Minecraft mc) {
        if (!Feature.INV_MOVE.enabled || mc.player == null) return;
        var screen = mc.screen;
        boolean ok = screen instanceof MenuScreen
                || (screen instanceof AbstractContainerScreen<?>
                && !(screen instanceof AnvilScreen) && !(screen instanceof CreativeModeInventoryScreen));
        if (!ok) return;
        KeyMapping[] keys = {mc.options.keyUp, mc.options.keyDown, mc.options.keyLeft, mc.options.keyRight,
                mc.options.keyJump, mc.options.keyShift, mc.options.keySprint};
        for (KeyMapping k : keys) {
            InputConstants.Key bound = k.getKey();
            if (bound.getType() == InputConstants.Type.KEYSYM) {
                k.setDown(InputConstants.isKeyDown(mc.getWindow(), bound.getValue()));
            }
        }
        var p = mc.player;
        if (mc.options.keyUp.isDown() && !p.isUsingItem() && !p.horizontalCollision
                && (p.getFoodData().getFoodLevel() > 6 || p.getAbilities().mayfly)) {
            p.setSprinting(true);
        }
    }

    private static void fastExp(Minecraft mc) {
        if (!Feature.FAST_EXP.enabled || mc.player == null || mc.screen != null) return;
        if (mc.options.keyUse.isDown() && (mc.player.getMainHandItem().is(Items.EXPERIENCE_BOTTLE)
                || mc.player.getOffhandItem().is(Items.EXPERIENCE_BOTTLE))) {
            ((MinecraftAccessor) mc).novavisuals$setRightClickDelay(0);
        }
    }

    private static void tick(Minecraft mc) {
        Zoom.tick(mc, zoomKey.isDown());
        RenderTweaks.tick(mc);
        FastInventory.tick(mc);
        CameraLock.tick(mc);
        FreeLook.tick(mc, freeLookKey.isDown());
        Emotes.tick(mc);
        while (emoteKey.consumeClick()) {
            if (mc.screen == null) Emotes.playSelected();
        }
        while (overlayKey.consumeClick()) {
            if (mc.screen == null && mc.player != null && net.minecraft.client.gui.screens.Screen.hasShiftDown()) mc.setScreen(new MusicOverlay());
        }
        while (lockKey.consumeClick()) CameraLock.toggle(mc);
        StorageLabels.tick(mc);
        while (editorKey.consumeClick()) {
            if (mc.screen == null) mc.setScreen(new HudEditor(null));
        }
        while (profileKey.consumeClick()) Profiles.cycleAndLoad(1);
        PudgeHook.tick(mc);
        KillEffects.tick(mc);
        while (menuKey.consumeClick()) {
            if (mc.screen == null) mc.setScreen(new MenuScreen());
        }
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || mc.isPaused()) return;

        boolean onGround = player.onGround();
        if (Feature.JUMP_CIRCLES.enabled && wasOnGround && !onGround && player.getDeltaMovement().y > 0) {
            for (int i = 0; i < 32; i++) {
                double a = Math.PI * 2 * i / 32;
                mc.level.addAlwaysVisibleParticle(ParticleTypes.END_ROD,
                        player.getX(), player.getY() + 0.05, player.getZ(),
                        Math.cos(a) * 0.12, 0, Math.sin(a) * 0.12);
            }
        }
        wasOnGround = onGround;

        if (Feature.TRAILS.enabled && player.getDeltaMovement().horizontalDistanceSqr() > 0.005) {
            mc.level.addAlwaysVisibleParticle(ParticleTypes.WITCH, player.getX(), player.getY() + 0.1,
                    player.getZ(), 0, 0, 0);
        }
    }
}

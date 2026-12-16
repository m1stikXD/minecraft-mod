package com.novavisuals;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class MenuScreen extends Screen {
    public MenuScreen() {
        super(Component.literal("Nova Visuals"));
    }

    @Override
    protected void init() {
        int y = 40;
        for (Feature f : Feature.values()) {
            addRenderableWidget(Button.builder(label(f), b -> {
                f.enabled = !f.enabled;
                b.setMessage(label(f));
                Config.save();
            }).bounds(width / 2 - 100, y, 200, 18).build());
            y += 20;
        }
    }

    private static Component label(Feature f) {
        return Component.literal(f.title + ": " + (f.enabled ? "§aВКЛ" : "§cВЫКЛ"));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        g.drawCenteredString(font, "§d§lNOVA VISUALS", width / 2, 22, 0xFFFFFF);
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}

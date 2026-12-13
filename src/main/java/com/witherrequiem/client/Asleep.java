package com.witherrequiem.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Instead of the grey error when the server cannot be reached. The game's own reason stays underneath. */
final class Asleep extends Screen {
    private final Component reason;

    Asleep(Component reason) {
        super(Component.literal("El mundo duerme"));
        this.reason = reason;
    }

    @Override protected void init() {
        int x = width / 2 - 100, y = height - 70;
        addRenderableWidget(Button.builder(Component.literal("Reintentar"), b -> Home.join(this, minecraft)).bounds(x, y, 200, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Volver"), b -> minecraft.setScreen(Home.create())).bounds(x, y + 24, 200, 20).build());
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        Backdrop.draw(g);
        Home.logo(g, width / 2, 14, 180);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(width / 2F, height / 2F - 22, 0);
        pose.scale(2, 2, 1);
        g.drawCenteredString(font, title, 0, 0, 0xD9A6FF);
        pose.popPose();
        g.drawCenteredString(font, "Espera a que se abra.", width / 2, height / 2 + 2, 0xFFFFFF);
        int y = height / 2 + 20;
        for (var line : font.split(reason, width - 60).stream().limit(3).toList()) {
            g.drawCenteredString(font, line, width / 2, y, 0x7A6A8A);
            y += 10;
        }
        super.render(g, mouseX, mouseY, partial);
    }

    @Override public boolean shouldCloseOnEsc() { return false; }
}

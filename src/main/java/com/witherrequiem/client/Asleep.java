package com.witherrequiem.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Instead of the grey error when the server cannot be reached. The game's own reason stays underneath. */
final class Asleep extends Screen {
    private final Component reason;

    Asleep(Component reason) {
        super(Component.translatable("witherrequiem.asleep"));
        this.reason = reason;
    }

    @Override protected void init() {
        int x = width / 2 - 80, y = height - 62;
        addRenderableWidget(Button.builder(Component.translatable("witherrequiem.retry"), b -> Home.join(this, minecraft)).bounds(x, y, 160, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), b -> minecraft.setScreen(Home.create())).bounds(x, y + 24, 160, 20).build());
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        Front.stage(g);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(width / 2F, height / 2F - 14, 0);
        pose.scale(1.5F, 1.5F, 1);
        g.drawCenteredString(font, title, 0, 0, 0xE6CCFF);
        pose.popPose();
        g.drawCenteredString(font, Component.translatable("witherrequiem.wait"), width / 2, height / 2 + 4, 0xB8A8C8);
        int y = height / 2 + 18;
        for (var line : font.split(reason, Math.min(260, width - 60)).stream().limit(2).toList()) {
            g.drawCenteredString(font, line, width / 2, y, 0x6A5A7A);
            y += 10;
        }
        super.render(g, mouseX, mouseY, partial);
    }

    @Override public boolean shouldCloseOnEsc() { return false; }
}

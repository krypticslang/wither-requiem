package com.witherrequiem.client;

import com.mojang.blaze3d.platform.MacosUtil;
import com.mojang.blaze3d.platform.NativeImage;
import com.witherrequiem.WitherRequiem;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.ModList;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWImage;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

/** Around the menu: the window itself, and the way into the server. */
@Mod.EventBusSubscriber(modid = WitherRequiem.MOD_ID, value = Dist.CLIENT)
public final class Front {
    /** Set while the Play button is still on its way in. */
    static boolean joining;

    private static final String[] WAITING = {"witherrequiem.loading.1", "witherrequiem.loading.2", "witherrequiem.loading.3", "witherrequiem.loading.4"};

    private static boolean pinned, released, renamed;
    private static long calledAt;

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance();
        if (mc.getOverlay() != null) return;
        long window = mc.getWindow().getWindow();
        if (mc.player != null) joining = false;
        if (!released && (pinned || Schedule.live() && mc.level == null)) {
            // Until the show is over the window stays in front; whoever is elsewhere gets the system's nudge.
            if (!pinned) {
                pinned = true;
                GLFW.glfwSetWindowAttrib(window, GLFW.GLFW_FLOATING, GLFW.GLFW_TRUE);
                GLFW.glfwFocusWindow(window);
            }
            if (!mc.isWindowActive() && Util.getMillis() - calledAt > 8_000) {
                calledAt = Util.getMillis();
                GLFW.glfwRequestWindowAttention(window);
            }
            if (Home.showOver() || mc.level != null) {
                released = true;
                GLFW.glfwSetWindowAttrib(window, GLFW.GLFW_FLOATING, GLFW.GLFW_FALSE);
            }
        }
        // The window keeps calling itself Minecraft until the Wither has it.
        if (!renamed && Home.dressed() >= 1) {
            renamed = true;
            mc.updateTitle();
            icon(mc, window);
        }
    }

    /**
     * The storm mod's own logo, read from the copy each player has installed, so nothing of it travels with us.
     * Without that mod, a plain black square.
     */
    private static byte[] face() throws java.io.IOException {
        var storm = ModList.get().getModFileById("witherstormmod");
        if (storm != null) {
            var logo = storm.getFile().findResource("wither_storm_mod_logo.png");
            if (java.nio.file.Files.exists(logo)) return java.nio.file.Files.readAllBytes(logo);
        }
        try (var black = new NativeImage(128, 128, false)) {
            black.fillRect(0, 0, 128, 128, 0xFF000000);
            return black.asByteArray();
        }
    }

    private static void icon(Minecraft mc, long window) {
        try {
            byte[] bytes = face();
            if (Minecraft.ON_OSX) { // macOS shows it in the dock
                MacosUtil.loadIcon(() -> new java.io.ByteArrayInputStream(bytes));
                return;
            }
            try (var stack = MemoryStack.stackPush()) {
                var raw = MemoryUtil.memAlloc(bytes.length).put(bytes).flip();
                var w = stack.mallocInt(1);
                var h = stack.mallocInt(1);
                var pixels = STBImage.stbi_load_from_memory(raw, w, h, stack.mallocInt(1), 4);
                MemoryUtil.memFree(raw);
                if (pixels == null) return;
                var image = GLFWImage.malloc(1, stack);
                image.position(0).width(w.get(0)).height(h.get(0)).pixels(pixels);
                GLFW.glfwSetWindowIcon(window, image);
                STBImage.stbi_image_free(pixels);
            }
        } catch (java.io.IOException ex) {
            com.mojang.logging.LogUtils.getLogger().warn("Could not set the window icon", ex);
        }
    }

    /** The server could not be reached: our own screen says so. */
    @SubscribeEvent public static void opening(ScreenEvent.Opening e) {
        if (joining && e.getNewScreen() instanceof DisconnectedScreen screen) {
            joining = false;
            e.setNewScreen(new Asleep(((com.witherrequiem.mixin.DisconnectedAccessor) screen).witherrequiem$reason()));
        }
    }

    /**
     * Every screen on the way in, and between dimensions, looks the same as the rest of the menus: the storm's
     * backdrop, one line, a thin bar and what is happening. No logo: it has had its moment.
     */
    @SubscribeEvent public static void waiting(ScreenEvent.Render.Pre e) {
        var screen = e.getScreen();
        if (!(screen instanceof ConnectScreen || screen instanceof ReceivingLevelScreen) || Home.dressed() < 1) return;
        e.setCanceled(true); // drawn whole here, so the game's own status line never shows
        var g = e.getGuiGraphics();
        var font = Minecraft.getInstance().font;
        int w = g.guiWidth(), h = g.guiHeight();
        stage(g);
        long now = Util.getMillis();
        g.drawCenteredString(font, Component.translatable(WAITING[(int) (now / 2_600 % WAITING.length)]), w / 2, h / 2 - 16, 0xE6CCFF);
        bar(g, w / 2, h / 2, now);
        g.drawCenteredString(font, Component.translatable(screen instanceof ConnectScreen ? "witherrequiem.entering" : "witherrequiem.terrain"), w / 2, h / 2 + 10, 0x8A7A9A);
        g.drawCenteredString(font, Component.translatable("witherrequiem.attempt", Schedule.attempt()), w / 2, h - 14, 0x6A5A7A);
        for (var child : screen.children())
            if (child instanceof AbstractWidget widget) {
                widget.setWidth(120);
                widget.setX(w / 2 - 60);
                widget.setY(h - 42);
                widget.render(g, e.getMouseX(), e.getMouseY(), e.getPartialTick());
            }
    }

    /** The shared backdrop: darker towards the edges so the middle reads first. */
    static void stage(GuiGraphics g) {
        int w = g.guiWidth(), h = g.guiHeight();
        Backdrop.draw(g);
        g.fillGradient(0, 0, w, h / 2, 0xB0000000, 0x20000000);
        g.fillGradient(0, h / 2, w, h, 0x20000000, 0xC0000000);
    }

    /** No real progress to show, so a light that runs along a hairline. */
    private static void bar(GuiGraphics g, int middle, int y, long now) {
        int half = 70, from = middle - half;
        g.fill(from, y, from + 2 * half, y + 2, 0xFF2A1638);
        int head = (int) (now % 1_600 * (2 * half + 40) / 1_600) - 40;
        for (int i = 0; i < 40; i++) {
            int x = head + i;
            if (x >= 0 && x < 2 * half) g.fill(from + x, y, from + x + 1, y + 2, (55 + i * 5) << 24 | 0xC060FF);
        }
    }
    private Front() {}
}

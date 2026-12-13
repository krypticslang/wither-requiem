package com.witherrequiem.client;

import com.mojang.blaze3d.platform.MacosUtil;
import com.mojang.blaze3d.platform.NativeImage;
import com.witherrequiem.WitherRequiem;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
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
    private static final ResourceLocation WITHER = new ResourceLocation("textures/entity/wither/wither.png");
    private static final String[] WAITING = {"La tormenta te espera…", "Despertando el mundo…", "No mires al cielo…", "Algo ya sabe tu nombre…"};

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

    /** The Wither's middle face, cut from the game's own texture and blown up without smoothing. */
    public static byte[] head(Minecraft mc) throws java.io.IOException {
        try (var in = mc.getResourceManager().getResourceOrThrow(WITHER).open();
             var skin = NativeImage.read(in); var icon = new NativeImage(128, 128, false)) {
            int unit = skin.getWidth() / 64; // a resource pack may draw it larger
            for (int y = 0; y < 128; y++)
                for (int x = 0; x < 128; x++)
                    icon.setPixelRGBA(x, y, skin.getPixelRGBA(8 * unit + x * 8 * unit / 128, 8 * unit + y * 8 * unit / 128));
            return icon.asByteArray();
        }
    }

    private static void icon(Minecraft mc, long window) {
        try {
            byte[] bytes = head(mc);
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

    /** The connecting screen, painted over: the storm, the logo and a line to wait with. Cancel stays. */
    @SubscribeEvent public static void connecting(ScreenEvent.Render.Pre e) {
        if (!(e.getScreen() instanceof ConnectScreen screen) || Home.dressed() < 1) return;
        e.setCanceled(true); // drawn whole here, so the game's own status line never shows
        var g = e.getGuiGraphics();
        var mc = Minecraft.getInstance();
        Backdrop.draw(g);
        int w = g.guiWidth(), h = g.guiHeight();
        Home.logo(g, w / 2, 24, 240);
        String dots = ".".repeat((int) (Util.getMillis() / 400 % 4));
        g.drawCenteredString(mc.font, WAITING[(int) (Util.getMillis() / 2_600 % WAITING.length)], w / 2, h / 2 + 8, 0xD9A6FF);
        g.drawCenteredString(mc.font, "Entrando" + dots, w / 2, h / 2 + 22, 0x8A7A9A);
        for (var child : screen.children())
            if (child instanceof AbstractWidget widget) widget.render(g, e.getMouseX(), e.getMouseY(), e.getPartialTick());
    }
    private Front() {}
}

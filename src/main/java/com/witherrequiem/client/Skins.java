package com.witherrequiem.client;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraftforge.fml.loading.FMLPaths;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * The group's skins, for the loading screen. Who they are comes from the board; the skins are asked of Mojang and kept,
 * so the next start has them from the first frame.
 */
final class Skins {
    /** A skin as it was loaded: `old` ones have no second layer, `arm` is three pixels on the slim model. */
    record Skin(ResourceLocation texture, boolean old, int arm) {}

    private static final Map<String, Skin> skins = new HashMap<>();
    private static final Set<String> asked = new HashSet<>();
    private static Path file(String name) { return FMLPaths.CONFIGDIR.get().resolve("witherfall-skins").resolve(name + ".png"); }

    /** Names come from outside and end up in a path and an address: only what a Minecraft name can be. */
    static List<String> names() {
        List<String> found = new ArrayList<>();
        for (String name : Schedule.heads().split("[,\\s]+")) if (name.matches("[A-Za-z0-9_]{1,16}")) found.add(name);
        if (found.isEmpty()) found.add(Minecraft.getInstance().getUser().getName());
        return found;
    }

    private static InputStream open(String address) throws IOException {
        var connection = new URL(address).openConnection();
        connection.setConnectTimeout(5_000);
        connection.setReadTimeout(5_000);
        return connection.getInputStream();
    }

    private static String text(String address) throws IOException {
        try (var in = open(address)) { return new String(in.readNBytes(16_384), StandardCharsets.UTF_8); }
    }

    static void fetch(String name) {
        if (!asked.add(name) || !name.matches("[A-Za-z0-9_]{1,16}")) return;
        Util.backgroundExecutor().execute(() -> {
            try {
                String id = JsonParser.parseString(text("https://api.mojang.com/users/profiles/minecraft/" + name)).getAsJsonObject().get("id").getAsString();
                if (!id.matches("[0-9a-f]{32}")) return;
                var profile = JsonParser.parseString(text("https://sessionserver.mojang.com/session/minecraft/profile/" + id)).getAsJsonObject();
                String packed = profile.getAsJsonArray("properties").get(0).getAsJsonObject().get("value").getAsString();
                String url = JsonParser.parseString(new String(Base64.getDecoder().decode(packed), StandardCharsets.UTF_8)).getAsJsonObject()
                        .getAsJsonObject("textures").getAsJsonObject("SKIN").get("url").getAsString()
                        .replaceFirst("^http://", "https://");
                if (!url.startsWith("https://textures.minecraft.net/")) return;
                try (var in = open(url)) {
                    byte[] png = in.readNBytes(65_536);
                    Files.createDirectories(file(name).getParent());
                    Files.write(file(name), png);
                }
                Minecraft.getInstance().execute(() -> skins.remove(name)); // read again, with the face this time
            } catch (Exception e) { // no internet, no such player, an answer in another shape: Steve stands in
                com.mojang.logging.LogUtils.getLogger().info("No skin for {}: {}", name, e.toString());
            }
        });
    }

    static Skin skin(String name) {
        Skin known = skins.get(name);
        if (known != null) return known;
        var steve = new ResourceLocation("textures/entity/player/wide/steve.png");
        NativeImage image = null;
        try {
            if (Files.exists(file(name))) try (var in = Files.newInputStream(file(name))) { image = NativeImage.read(in); }
        } catch (IOException ignored) {
        }
        try {
            if (image == null) {
                var supplier = Minecraft.getInstance().getVanillaPackResources().getResource(PackType.CLIENT_RESOURCES, steve);
                if (supplier != null) try (var in = supplier.get()) { image = NativeImage.read(in); }
            }
        } catch (IOException ignored) {
        }
        if (image == null) return new Skin(steve, false, 4);
        var id = new ResourceLocation("witherrequiem", "head/" + name.toLowerCase(Locale.ROOT));
        boolean old = image.getHeight() == 32;
        // A slim skin leaves this spot of the right arm empty.
        int arm = !old && image.getWidth() == 64 && (image.getPixelRGBA(54, 20) >>> 24) == 0 ? 3 : 4;
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(image));
        var skin = new Skin(id, old, arm);
        skins.put(name, skin);
        return skin;
    }

    // Each side: how the front is turned to become it.
    private static final Quaternionf[] TURN = {new Quaternionf(), Axis.YP.rotationDegrees(180), Axis.YP.rotationDegrees(90),
            Axis.YP.rotationDegrees(-90), Axis.XP.rotationDegrees(90), Axis.XP.rotationDegrees(-90)};

    /** How lit and how solid what is being drawn is. */
    static float light = 1, alpha = 1;

    /**
     * One box of a skin, centred where the pose is: (u, v) is where its unwrapping starts, `grow` puffs out the second
     * layer. Only the sides turned towards the screen are drawn.
     */
    static void box(GuiGraphics g, Skin skin, int u, int v, int w, int h, int d, float grow, float opacity) {
        var pose = g.pose();
        int[][] sides = {{u + d, v + d, w, h, d}, {u + 2 * d + w, v + d, w, h, d}, {u + d + w, v + d, d, h, w},
                {u, v + d, d, h, w}, {u + d, v, w, d, h}, {u + d + w, v, w, d, h}};
        for (int side = 0; side < 6; side++) {
            int[] f = sides[side];
            pose.pushPose();
            pose.mulPose(TURN[side]);
            var normal = pose.last().normal().transform(new Vector3f(0, 0, 1)).normalize();
            if (normal.z > .02F) {
                float shade = (.55F + .45F * normal.z) * light;
                pose.translate(0, 0, f[4] / 2F + grow);
                pose.scale(1 + 2 * grow / f[2], 1 + 2 * grow / f[3], 1);
                pose.translate(-f[2] / 2F, -f[3] / 2F, 0);
                g.setColor(shade, shade, shade, opacity * alpha);
                g.blit(skin.texture(), 0, 0, f[2], f[3], f[0], f[1], f[2], f[3], 64, skin.old() ? 32 : 64);
                g.setColor(1, 1, 1, 1);
            }
            pose.popPose();
        }
    }

    private Skins() {}
}

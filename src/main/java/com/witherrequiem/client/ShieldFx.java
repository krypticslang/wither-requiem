package com.witherrequiem.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.witherrequiem.ModParticles;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/** Dead Hard: four thick golden shards that fly out of the survivor, orbit them with a trail and burst away, inside a faint ward. */
final class ShieldFx {
    private static final ResourceLocation WHITE = new ResourceLocation("witherrequiem", "textures/effect/white.png");
    static final RenderType SOLID = RenderType.entityTranslucentEmissive(WHITE);
    static final RenderType GLOW = RenderType.eyes(WHITE); // additive
    static final RenderType PAINT = RenderType.entityTranslucentEmissive(WHITE); // shows a colour as it is
    private static final int COUNT = 4;
    private static final float SPEED = .13F, DEPTH = .055F;
    /** The outline of one shard, seen from the front. */
    private static final float[][] SHAPE = {{.02F, .40F}, {.21F, .24F}, {.17F, -.13F}, {-.03F, -.42F}, {-.19F, -.15F}, {-.21F, .23F}};
    /** One shade per facet, so the flat colours still read as a solid object. */
    private static final int[] FACETS = {0xFFE27A, 0xFFC93C, 0xF5A623, 0xFFB52E, 0xFFD455, 0xFFF0A8};

    private static boolean adding; // true while writing into the additive pass

    private static float out(float x) { x = Mth.clamp(x, 0, 1) - 1; return 1 + x * x * (2.7F * x + 1.7F); } // overshoots, then settles
    private static double radius(Entity e) { return e.getBbWidth() * .5 + .6; }
    private static double angle(float age, int i) { return age * SPEED + i * Math.PI * 2 / COUNT + 2.5 * Math.pow(1 - Mth.clamp(age / 16F, 0, 1), 2); }
    private static double height(Entity e, float age, int i) { return e.getBbHeight() * .55 + .12 * Math.sin(age * .16 + i * 1.7); }

    static void sparks(ClientLevel world, Entity e, float age) {
        if ((int)age % 3 != 0) return;
        int i = world.random.nextInt(COUNT);
        double a = angle(age, i), r = radius(e);
        world.addParticle(ModParticles.SHIELD_SPARK.get(), e.getX() + r * Math.cos(a), e.getY() + height(e, age, i) + (world.random.nextDouble() - .5) * .6,
                e.getZ() + r * Math.sin(a), 0, .02, 0);
    }

    /** The pose is at the survivor's feet. */
    static void render(PoseStack pose, MultiBufferSource.BufferSource buffers, Entity e, float age, float left, boolean own) {
        float enter = out(age / 12F), end = Mth.clamp(1 - left / 12F, 0, 1);
        float fade = Mth.clamp(age / 4F, 0, 1) * (1 - end * end) * (own ? .6F : 1); // never in the way of your own view
        float size = enter * (1 - .5F * end) * (own ? .6F : 1.3F);
        double r = radius(e) * enter * (1 + .9 * end * end) * (own ? 1.45 : 1.1); // wider around your own camera
        for (int i = 0; i < COUNT; i++) {
            for (int ghost = 2; ghost >= 0; ghost--) { // two faded copies behind each shard are its trail
                double a = angle(age - ghost * 2.2F, i);
                pose.pushPose();
                pose.translate(r * Math.cos(a), height(e, age - ghost * 2.2F, i) * (own ? .6 : 1), r * Math.sin(a));
                pose.mulPose(Axis.YP.rotation((float)(Math.PI / 2 - a))); // the face looks away from the body
                pose.mulPose(Axis.ZP.rotation(.14F * Mth.sin(age * .11F + i)));
                pose.mulPose(Axis.XP.rotation(-.10F));
                float s = size * (1 - .14F * ghost);
                pose.scale(s, s, s);
                adding = ghost != 0;
                if (ghost == 0) shard(pose.last(), buffers.getBuffer(SOLID), buffers, fade, age + i * 9);
                else trail(pose.last(), buffers.getBuffer(GLOW), fade * (.2F - .07F * ghost));
                pose.popPose();
            }
        }
        adding = true;
        if (!own) ward(pose.last(), buffers.getBuffer(GLOW), e, age, fade * enter);
        ring(pose.last(), buffers.getBuffer(GLOW), (float)(radius(e) * enter), .04F, .09F, fade * .55F, age);
        float blast = Mth.clamp(age / 10F, 0, 1); // the shock wave when it starts
        if (blast < 1) ring(pose.last(), buffers.getBuffer(GLOW), .3F + 1.7F * blast, .06F, .2F * (1 - blast) + .03F, 1 - blast, age);
    }

    private static void shard(PoseStack.Pose p, VertexConsumer v, MultiBufferSource.BufferSource buffers, float fade, float time) {
        int n = SHAPE.length;
        for (int i = 0; i < n; i++) {
            float[] a = SHAPE[i], b = SHAPE[(i + 1) % n];
            for (int side = -1; side <= 1; side += 2) { // front and back, each raised in the middle
                tri(v, p, 0, .02F, side * DEPTH * 2.4F, a[0], a[1], side * DEPTH, b[0], b[1], side * DEPTH, FACETS[(i + (side < 0 ? 3 : 0)) % n], .78F * fade);
            }
            quad(v, p, a[0], a[1], DEPTH, b[0], b[1], DEPTH, b[0], b[1], -DEPTH, a[0], a[1], -DEPTH, 0xC46F12, .9F * fade);
        }
        adding = true;
        VertexConsumer glow = buffers.getBuffer(GLOW);
        float shine = .55F + .45F * Mth.sin(time * .3F);
        for (int i = 0; i < n; i++) {
            float[] a = SHAPE[i], b = SHAPE[(i + 1) % n];
            for (int side = -1; side <= 1; side += 2) { // a bright rim on both faces
                float z = side * (DEPTH + .006F);
                quad(glow, p, a[0], a[1], z, b[0], b[1], z, b[0] * .86F, b[1] * .86F, z, a[0] * .86F, a[1] * .86F, z, 0xFFE9A0, fade * (.35F + .25F * shine));
            }
        }
    }
    private static void trail(PoseStack.Pose p, VertexConsumer v, float alpha) {
        for (int i = 0; i < SHAPE.length; i++) {
            float[] a = SHAPE[i], b = SHAPE[(i + 1) % SHAPE.length];
            tri(v, p, 0, 0, 0, a[0], a[1], 0, b[0], b[1], 0, 0xFFB52E, alpha);
        }
    }
    /** A barely visible dome of light around the body, bright only along its equator. */
    private static void ward(PoseStack.Pose p, VertexConsumer v, Entity e, float age, float fade) {
        float mid = e.getBbHeight() * .55F, rx = (float)radius(e) * .95F, ry = e.getBbHeight() * .68F;
        int lon = 20, lat = 8;
        for (int j = 0; j < lat; j++) {
            float t0 = (float)(Math.PI * j / lat), t1 = (float)(Math.PI * (j + 1) / lat);
            float alpha = fade * (.06F + .06F * Mth.sin((t0 + t1) / 2)) * (.8F + .2F * Mth.sin(age * .25F + j));
            for (int i = 0; i < lon; i++) {
                float a = (float)(Math.PI * 2 * i / lon), b = (float)(Math.PI * 2 * (i + 1) / lon);
                quad(v, p, rx * Mth.sin(t0) * Mth.cos(a), mid + ry * Mth.cos(t0), rx * Mth.sin(t0) * Mth.sin(a),
                        rx * Mth.sin(t0) * Mth.cos(b), mid + ry * Mth.cos(t0), rx * Mth.sin(t0) * Mth.sin(b),
                        rx * Mth.sin(t1) * Mth.cos(b), mid + ry * Mth.cos(t1), rx * Mth.sin(t1) * Mth.sin(b),
                        rx * Mth.sin(t1) * Mth.cos(a), mid + ry * Mth.cos(t1), rx * Mth.sin(t1) * Mth.sin(a), 0xFF9A1F, alpha);
            }
        }
    }
    private static void ring(PoseStack.Pose p, VertexConsumer v, float r, float y, float width, float alpha, float age) {
        int steps = 32;
        for (int i = 0; i < steps; i++) {
            float a = (float)(Math.PI * 2 * i / steps) - age * .05F, b = a + (float)(Math.PI * 2 / steps);
            float k = alpha * (.55F + .45F * Mth.sin(a * 4));
            quad(v, p, r * Mth.cos(a), y, r * Mth.sin(a), r * Mth.cos(b), y, r * Mth.sin(b),
                    (r - width) * Mth.cos(b), y, (r - width) * Mth.sin(b), (r - width) * Mth.cos(a), y, (r - width) * Mth.sin(a), 0xFFB52E, k);
        }
    }
    /** How many times bigger than a person this creature is, within reason. */
    static float size(Entity e) { return Mth.clamp(Math.max(e.getBbWidth(), e.getBbHeight()) / 1.8F, 1, 5); }
    /** The toxin: three tilted rings of green light spinning around the body, each a comet with a bright head. */
    static void swirl(PoseStack.Pose p, VertexConsumer v, Entity e, float age, float fade) {
        adding = false;
        float big = size(e), r = e.getBbWidth() * .5F + .4F + .35F * big, h = e.getBbHeight(), clock = (float)Math.floor(age * 1.5F) / 1.5F; // moves in steps, like the pixel art
        int steps = 36 + (int)big * 8;
        for (int k = 0; k < 3; k++) {
            float spin = clock * (.16F + .03F * k) * (k == 1 ? -1 : 1), tilt = .16F * Mth.sin(clock * .07F + k * 2.1F), lean = clock * .05F + k * 2.1F;
            float base = h * (.28F + .2F * k) + .05F * Mth.sin(clock * .2F + k), size = r * (1.08F - .1F * k);
            for (int i = 0; i < steps; i++) {
                float a = (float)(Math.PI * 2 * i / steps), b = a + (float)(Math.PI * 2 / steps);
                float tail = (i / (float)steps * (k == 1 ? -2 : 2) + 8) % 1; // two comets chase each other round every ring
                float glow = fade * (.3F + .7F * tail);
                float ya = base + tilt * size * Mth.sin(a + lean), yb = base + tilt * size * Mth.sin(b + lean);
                float ax = Mth.cos(a + spin), az = Mth.sin(a + spin), bx = Mth.cos(b + spin), bz = Mth.sin(b + spin);
                quad(v, p, size * ax, ya, size * az, size * bx, yb, size * bz, (size - .3F * big) * bx, yb, (size - .3F * big) * bz, (size - .3F * big) * ax, ya, (size - .3F * big) * az, 0x4EA94A, glow);
                quad(v, p, size * ax, ya + .06F * big, size * az, size * bx, yb + .06F * big, size * bz, size * bx, yb - .06F * big, size * bz, size * ax, ya - .06F * big, size * az, 0x93EB65, glow);
            }
        }
    }
    private static void tri(VertexConsumer v, PoseStack.Pose p, float x1, float y1, float z1, float x2, float y2, float z2, float x3, float y3, float z3, int rgb, float a) {
        quad(v, p, x1, y1, z1, x2, y2, z2, x3, y3, z3, x3, y3, z3, rgb, a);
    }
    private static void quad(VertexConsumer v, PoseStack.Pose p, float x1, float y1, float z1, float x2, float y2, float z2,
                             float x3, float y3, float z3, float x4, float y4, float z4, int rgb, float a) {
        vertex(v, p, x1, y1, z1, rgb, a); vertex(v, p, x2, y2, z2, rgb, a); vertex(v, p, x3, y3, z3, rgb, a); vertex(v, p, x4, y4, z4, rgb, a);
    }
    private static void vertex(VertexConsumer v, PoseStack.Pose p, float x, float y, float z, int rgb, float a) {
        int alpha = Mth.clamp((int)(255 * a), 0, 255);
        // the additive pass ignores alpha and the translucent one needs it: darkening by alpha too suits both
        float k = adding ? alpha / 255F : 1;
        v.vertex(p.pose(), x, y, z).color((int)((rgb >> 16 & 255) * k), (int)((rgb >> 8 & 255) * k), (int)((rgb & 255) * k), adding ? 255 : alpha);
        v.uv(.5F, .5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(0, 1, 0).endVertex();
    }
    private ShieldFx() {}
}

package com.witherrequiem.client;

import com.mojang.blaze3d.vertex.*;
import com.witherrequiem.MobPower;
import com.witherrequiem.net.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.goat.Goat;
import net.minecraft.world.entity.monster.*;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import tocraft.walkers.api.PlayerShape;
import java.util.ArrayList;
import java.util.List;

/**
 * Aimed moves are held, not clicked: while the button is down a grey mark shows where the move will go and the path it
 * takes to get there; letting go does it. Bows and tridents are not here, they are drawn and aimed as usual.
 */
@Mod.EventBusSubscriber(modid="witherrequiem", value=Dist.CLIENT)
public final class AimGuide {
    private enum Kind { TELEPORT, TARGET, POTION, LEAP, FANGS }
    private record Aim(Kind kind, double reach) {}
    private record Path(List<Vec3> dots, Vec3 end, Direction face) {}
    private static final RenderType RETICLE = see("aim_reticle"), POINTER = see("aim_pointer"), DOT = see("aim_dot");
    private static RenderType see(String name) { return RenderType.textSeeThrough(new ResourceLocation("witherrequiem", "textures/effect/" + name + ".png")); }

    /** The keys that will be sent on release: 0 when nothing is being aimed. */
    private static int held;
    private static Mob aiming;

    private static Aim of(Mob shape, boolean second) {
        if (second) {
            if (shape instanceof Goat) return new Aim(Kind.LEAP, 1.3);
            if (shape instanceof Evoker || shape instanceof Illusioner) return new Aim(Kind.TARGET, 16);
            return null;
        }
        if (shape instanceof Evoker) return new Aim(Kind.FANGS, 8);
        return switch (MobPower.of(shape)) {
            case TELEPORT -> new Aim(Kind.TELEPORT, 32);
            case BEAM -> new Aim(Kind.TARGET, 24);
            case TONGUE -> new Aim(Kind.TARGET, 5);
            case WITCH -> new Aim(Kind.POTION, .9);
            case POUNCE -> new Aim(Kind.LEAP, 1.1);
            case CHARGE -> new Aim(Kind.LEAP, 1.3);
            default -> null;
        };
    }

    /** Takes the press when the move is one that is aimed. */
    static boolean press(boolean second) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || !(PlayerShape.getCurrentShape(mc.player) instanceof Mob shape) || of(shape, second) == null) return false;
        held = second ? 64 : 128;
        aiming = shape;
        return true;
    }
    static void release() {
        var mc = Minecraft.getInstance();
        if (held != 0 && mc.player != null && GhostHud.piloting())
            Net.CHANNEL.sendToServer(new Net.PilotInput(held, mc.player.getYRot(), mc.player.getXRot()));
        held = 0;
    }
    static boolean cancel() { boolean was = held != 0; held = 0; return was; }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e) {
        var mc = Minecraft.getInstance();
        if (held != 0 && (mc.screen != null || mc.player == null || !GhostHud.piloting() || PlayerShape.getCurrentShape(mc.player) != aiming)) held = 0;
    }

    private static Path path(Minecraft mc, Aim aim, float partial) {
        var me = mc.player;
        Vec3 eye = me.getEyePosition(partial), look = me.getViewVector(partial), feet = me.getPosition(partial);
        List<Vec3> dots = new ArrayList<>();
        switch (aim.kind) {
            case TELEPORT -> {
                var hit = clip(mc, eye, eye.add(look.scale(aim.reach)));
                if (hit.getType() != HitResult.Type.BLOCK) return null; // nothing to land on
                BlockPos pos = hit.getBlockPos();
                double top = mc.level.getBlockState(pos).getCollisionShape(mc.level, pos).max(Direction.Axis.Y, .5, .5);
                if (!Double.isFinite(top)) return null;
                Vec3 to = new Vec3(pos.getX() + .5, pos.getY() + top, pos.getZ() + .5);
                return mc.level.noCollision(me, me.getBoundingBox().move(to.subtract(me.position()))) ? new Path(dots, to, Direction.UP) : null;
            }
            case TARGET -> {
                var wall = clip(mc, eye, eye.add(look.scale(aim.reach)));
                Vec3 end = wall.getType() == HitResult.Type.MISS ? eye.add(look.scale(aim.reach)) : wall.getLocation();
                LivingEntity best = null; double nearest = Double.MAX_VALUE;
                for (var other : mc.level.getEntitiesOfClass(LivingEntity.class, new AABB(eye, end).inflate(1), o -> o != me && o.isAlive() && !o.isSpectator())) {
                    var box = other.getBoundingBox().inflate(.3);
                    if ((box.contains(eye) || box.clip(eye, end).isPresent()) && other.distanceToSqr(me) < nearest) { best = other; nearest = other.distanceToSqr(me); }
                }
                if (best != null) end = best.getPosition(partial).add(0, .05, 0);
                for (double d = 2; d < eye.distanceTo(end); d += 1.5) dots.add(eye.add(end.subtract(eye).normalize().scale(d)).add(0, -.25, 0));
                return new Path(dots, end, best != null ? Direction.UP : wall.getType() == HitResult.Type.MISS ? null : wall.getDirection());
            }
            case POTION -> { // the same numbers the thrown bottle flies by
                float pitch = (me.getViewXRot(partial) - 10) * Mth.DEG_TO_RAD, yaw = me.getViewYRot(partial) * Mth.DEG_TO_RAD;
                Vec3 v = new Vec3(-Mth.sin(yaw) * Mth.cos(pitch), -Mth.sin(pitch), Mth.cos(yaw) * Mth.cos(pitch)).normalize().scale(aim.reach);
                Path arc = fly(mc, eye.add(0, -.1, 0), v, .05, .99, .99, 1);
                for (int i = 0; i < arc.dots.size(); i++) // drawn as if from the hand, or the arc hides behind itself
                    arc.dots.set(i, arc.dots.get(i).add(0, -.7 * (1 - (double)i / arc.dots.size()), 0));
                return arc;
            }
            case LEAP -> { // and the body's own fall after the shove
                Vec3 v = new Vec3(look.x * aim.reach, Math.max(.4, look.y * aim.reach), look.z * aim.reach);
                return fly(mc, feet.add(0, .1, 0), v, .08, .98, .91, me.onGround() ? .6 : 1);
            }
            default -> { // evoker fangs: eight of them in a row along the ground
                Vec3 at = feet, step = new Vec3(look.x, 0, look.z);
                for (int i = 0; i < aim.reach; i++) {
                    at = at.add(step);
                    var floor = clip(mc, at.add(0, 1.2, 0), at.add(0, -2, 0));
                    if (floor.getType() == HitResult.Type.BLOCK) at = new Vec3(at.x, floor.getLocation().y, at.z);
                    dots.add(at.add(0, .15, 0));
                }
                return new Path(dots, at, Direction.UP);
            }
        }
    }
    private static Path fly(Minecraft mc, Vec3 at, Vec3 v, double gravity, double fall, double drag, double firstDrag) {
        List<Vec3> dots = new ArrayList<>();
        for (int tick = 0; tick < 80; tick++) {
            Vec3 next = at.add(v);
            var hit = clip(mc, at, next);
            if (hit.getType() == HitResult.Type.BLOCK) return new Path(dots, hit.getLocation(), hit.getDirection());
            at = next;
            dots.add(at);
            double slow = drag * (tick == 0 ? firstDrag : 1);
            v = new Vec3(v.x * slow, (v.y - gravity) * fall, v.z * slow);
        }
        return new Path(dots, at, null);
    }
    private static BlockHitResult clip(Minecraft mc, Vec3 from, Vec3 to) {
        return mc.level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || held == 0) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.options.hideGui || aiming == null) return;
        Aim aim = of(aiming, held == 64);
        Path path = aim == null ? null : path(mc, aim, event.getPartialTick());
        if (path == null) return;
        Vec3 camera = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        var facing = mc.getEntityRenderDispatcher().cameraOrientation();
        float clock = mc.level.getGameTime() + event.getPartialTick();
        var v = buffers.getBuffer(DOT);
        for (Vec3 dot : path.dots) {
            if (dot.distanceToSqr(camera) < 2.5) continue; // never in the eye
            pose.pushPose(); pose.translate(dot.x - camera.x, dot.y - camera.y, dot.z - camera.z); pose.mulPose(facing);
            quad(v, pose.last(), .07F, .07F, 0, 1);
            pose.popPose();
        }
        Vec3 p = path.end.subtract(camera);
        float size = Mth.clamp((float)p.length() * .05F, .6F, 1.8F);
        pose.pushPose(); pose.translate(p.x, p.y, p.z); pose.scale(size, size, size);
        if (path.face != null) {
            pose.pushPose();
            pose.mulPose(path.face.getRotation());
            pose.translate(0, .023, 0);
            pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(clock * 3));
            float v0 = ((int)(clock / 6) % 2) * .5F;
            var r = buffers.getBuffer(RETICLE); var q = pose.last();
            flat(r, q, -1, -1, 0, v0); flat(r, q, -1, 1, 0, v0 + .5F); flat(r, q, 1, 1, 1, v0 + .5F); flat(r, q, 1, -1, 1, v0);
            flat(r, q, 1, -1, 1, v0); flat(r, q, 1, 1, 1, v0 + .5F); flat(r, q, -1, 1, 0, v0 + .5F); flat(r, q, -1, -1, 0, v0);
            pose.popPose();
        }
        pose.translate(0, .9 + Math.floor(Math.sin(clock * .21) * 3) / 16, 0); pose.mulPose(facing);
        int frame = (int)(clock / 4) % 4;
        quad(buffers.getBuffer(POINTER), pose.last(), .32F, .16F, frame / 4F, (frame + 1) / 4F);
        pose.popPose();
        buffers.endBatch(DOT); buffers.endBatch(RETICLE); buffers.endBatch(POINTER);
    }
    /** A picture facing the camera, drawn from both sides. */
    private static void quad(VertexConsumer b, PoseStack.Pose p, float x, float y, float top, float bottom) {
        vertex(b, p, -x, -y, 0, 0, bottom); vertex(b, p, x, -y, 0, 1, bottom); vertex(b, p, x, y, 0, 1, top); vertex(b, p, -x, y, 0, 0, top);
        vertex(b, p, -x, y, 0, 0, top); vertex(b, p, x, y, 0, 1, top); vertex(b, p, x, -y, 0, 1, bottom); vertex(b, p, -x, -y, 0, 0, bottom);
    }
    private static void flat(VertexConsumer b, PoseStack.Pose p, float x, float z, float u, float t) { vertex(b, p, x, 0, z, u, t); }
    private static void vertex(VertexConsumer b, PoseStack.Pose p, float x, float y, float z, float u, float t) {
        b.vertex(p.pose(), x, y, z).color(255, 255, 255, 235).uv(u, t).overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT).normal(p.normal(), 0, 1, 0).endVertex();
    }
    private AimGuide() {}
}

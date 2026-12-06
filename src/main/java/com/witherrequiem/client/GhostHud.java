package com.witherrequiem.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.math.Axis;
import com.witherrequiem.GhostPerk;
import com.witherrequiem.MobPower;
import com.witherrequiem.entity.ToxinFlight;
import com.witherrequiem.server.Possession;
import com.witherrequiem.net.Net;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.minecraftforge.client.event.*;
import net.minecraftforge.entity.PartEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.Locale;

@Mod.EventBusSubscriber(modid="witherrequiem", value=Dist.CLIENT)
public final class GhostHud {
    static final KeyMapping[] KEYS = {GhostControls.binding("dead_hard", InputConstants.KEY_1), GhostControls.binding("possession", InputConstants.KEY_2),
            GhostControls.binding("decoy", InputConstants.KEY_3), GhostControls.binding("neuralized", InputConstants.KEY_4)};
    private static final ResourceLocation[] ICON = {icon("mob_effect/fortified"), icon("gui/possession"), icon("mob_effect/no_target"), icon("mob_effect/neuralized")};
    private static final int[] COLORS = {0xFFAE50, 0xCB9AF0, 0xA8BDF5, 0x93EB65};
    private static final int[] DX = {0,-17,17,0}, DY = {-17,0,0,17};
    private static boolean eligible;
    private static int[] cooldowns = new int[4];
    private static int pilot = -1;
    private static Component feedback;
    private static long feedbackUntil;
    private static int previousKeys = -1;
    private static final boolean[] pressed = new boolean[4];
    private static long pilotEnd;
    private static BlockHitResult landing;
    static void press(int index) {
        GhostPerk perk = GhostPerk.values()[index];
        if (perk != GhostPerk.DEAD_HARD && perk != GhostPerk.DECOY) { pressed[index] = true; return; }
        if (!eligible || piloting() || cooldowns[index] > 0) return;
        var survivor = SurvivorTarget.current();
        if (survivor == null) feedback(Component.translatable("witherrequiem.target.none"));
        else Net.CHANNEL.sendToServer(new Net.PerkCast(perk, survivor.entityId()));
    }
    static BlockHitResult landing() {
        return eligible && SpectatorUi.spectating() && !piloting() && cooldowns[GhostPerk.NEURALIZED.ordinal()] == 0 ? landing : null;
    }
    private static ResourceLocation icon(String path) { return new ResourceLocation("witherrequiem", "textures/" + path + ".png"); }
    static void state(Net.PerkState s) {
        var mc = Minecraft.getInstance();
        if (pilot != s.pilotId() && s.pilotId() >= 0 && mc.player != null && mc.level != null) {
            Entity mob = mc.level.getEntity(s.pilotId());
            if (mob != null) { mc.player.setYRot(mob.getYRot()); mc.player.setXRot(mob.getXRot()); }
            previousKeys = -1;
        }
        eligible = s.eligible(); cooldowns = s.cooldowns(); pilot = s.pilotId();
        pilotEnd = mc.level == null ? 0 : mc.level.getGameTime() + s.pilotTicks();
    }
    static boolean piloting() { return pilot >= 0 && SpectatorUi.spectating(); }
    static void feedback(Component text) { feedback = text; feedbackUntil = System.nanoTime() + 2_500_000_000L; }
    static void reset() { eligible = false; pilot = -1; feedback = null; previousKeys = -1; landing = null; discardInput(); }
    static void discardInput() { java.util.Arrays.fill(pressed, false); for (KeyMapping key : KEYS) while (key.consumeClick()) {} }
    private static Entity possessionTarget() {
        var mc = Minecraft.getInstance(); Entity camera = mc.getCameraEntity();
        if (camera == null) return null;
        if (camera instanceof Mob) return camera;
        Vec3 from = camera.getEyePosition(), ray = camera.getViewVector(1).scale(50);
        Vec3 to = camera.level().clip(new ClipContext(from,from.add(ray),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,camera)).getLocation();
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(camera, from, to, camera.getBoundingBox().expandTowards(ray).inflate(1),
                e -> !e.isSpectator() && e.isPickable() && (e instanceof LivingEntity || e instanceof PartEntity<?>),from.distanceToSqr(to));
        Entity e = hit == null ? null : hit.getEntity();
        if (e instanceof PartEntity<?> part) e = part.getParent();
        return e instanceof Mob ? e : null;
    }
    static void tick() {
        if (!eligible) { discardInput(); return; }
        var mc = Minecraft.getInstance();
        Entity camera = mc.getCameraEntity();
        if (camera == null) { discardInput(); landing = null; return; }
        float yaw = camera.getViewYRot(1), pitch = camera.getViewXRot(1);
        landing = !piloting() && cooldowns[GhostPerk.NEURALIZED.ordinal()] == 0
                ? ToxinFlight.aim(camera, yaw, pitch).landing(camera) : null;
        for (GhostPerk perk : GhostPerk.values()) {
            if (!pressed[perk.ordinal()]) continue;
            pressed[perk.ordinal()] = false;
            if (piloting() && perk == GhostPerk.POSSESSION) { Net.CHANNEL.sendToServer(new Net.PerkCast(perk, pilot)); continue; }
            if (piloting() || cooldowns[perk.ordinal()] > 0) continue;
            if (perk == GhostPerk.NEURALIZED) {
                Net.CHANNEL.sendToServer(new Net.PerkCast(perk, -1, yaw, pitch));
                continue;
            }
            Entity target = possessionTarget();
            if (target != null) Net.CHANNEL.sendToServer(new Net.PerkCast(perk, target.getId()));
            else feedback(Component.translatable("witherrequiem.perks.select_mob"));
        }
        if (!piloting()) return;
        var o = mc.options;
        int keys = (o.keyUp.isDown()?1:0) | (o.keyDown.isDown()?2:0) | (o.keyLeft.isDown()?4:0) | (o.keyRight.isDown()?8:0)
                | (o.keyJump.isDown()?16:0) | (o.keySprint.isDown()?32:0) | (o.keyAttack.isDown()?64:0);
        if (keys != previousKeys || mc.player.tickCount % 2 == 0) {
            Net.CHANNEL.sendToServer(new Net.PilotInput(keys, mc.player.getYRot(), mc.player.getXRot()));
            previousKeys = keys;
        }
    }
    @SubscribeEvent public static void move(MovementInputUpdateEvent e) {
        if (!piloting()) return;
        var input = e.getInput();
        input.forwardImpulse = input.leftImpulse = 0;
        input.up = input.down = input.left = input.right = input.jumping = input.shiftKeyDown = false;
    }
    @SubscribeEvent public static void click(InputEvent.InteractionKeyMappingTriggered e) {
        if (piloting() || SpectatorUi.spectating() && e.isUseItem()) { e.setCanceled(true); e.setSwingHand(false); }
    }
    @SubscribeEvent public static void angles(ViewportEvent.ComputeCameraAngles e) {
        var p = Minecraft.getInstance().player;
        if (p != null && piloting() && e.getCamera().getEntity().getId() == pilot) {
            e.setYaw(p.getYRot()); e.setPitch(p.getXRot());
        }
    }
    static void render(GuiGraphics g, int w, int h) {
        if (!eligible || Minecraft.getInstance().options.hideGui || Minecraft.getInstance().screen != null) return;
        if (!piloting()) SurvivorTarget.render(g,w);
        var font = Minecraft.getInstance().font;
        float scale = Math.min(1.25F, Math.min(h / 235F, w / 345F));
        var pose = g.pose();
        pose.pushPose(); pose.translate(w - 39 * scale, h - 43 * scale, 0); pose.scale(scale,scale,1);
        for (GhostPerk perk : GhostPerk.values()) {
            int i=perk.ordinal(), x=DX[i], y=DY[i], cd=cooldowns[i];
            boolean active=perk==GhostPerk.POSSESSION && piloting();
            int color = cd>0 && !active ? 0x71657C : COLORS[i];
            pose.pushPose(); pose.translate(x,y,0); pose.mulPose(Axis.ZP.rotationDegrees(45));
            g.fill(-11,-11,11,11,0xFF000000 | color);
            g.fill(-10,-10,10,10,active ? 0xFF513361 : 0xF021182A);
            pose.popPose();
            long left = active ? Math.max(0, pilotEnd - Minecraft.getInstance().level.getGameTime()) : 0;
            if (active) {
                double fraction = Math.min(1, left / (double)Possession.DURATION);
                int surface = 14 - (int)Math.ceil(28 * fraction);
                for (int row = surface; row < 14; row++) {
                    int half = 14 - Math.abs(row);
                    g.fill(x-half,y+row,x+half+1,y+row+1,row == surface ? 0xFFE1BAFF : 0xFF9263AB);
                }
            }
            g.blit(ICON[i],x-7,y-10,14,14,0,0,18,18,18,18);
            if (cd>0 && !active) g.fill(x-7,y-10,x+7,y+4,0x990A0610);
            String label=KEYS[i].getTranslatedKeyMessage().getString();
            if (active) {
                long seconds = (left + 19) / 20;
                label = String.format(Locale.ROOT,"%d:%02d",seconds/60,seconds%60);
            } else if (cd>0) label=String.format(Locale.ROOT,"%d:%02d",cd/60,cd%60);
            Fx.textFit(g,font,label,x,y+7,.72F,active ? 0xFFFFFF : color,1,true,23);
        }
        pose.popPose();
        if (feedback != null && System.nanoTime()<feedbackUntil)
            Fx.outlined(g,font,feedback.getString(),w*.5F,h*.68F,.9F*scale,0xEFE3FF,1,w*.88F);
        if (piloting()) {
            var mc = Minecraft.getInstance();
            String help = I18n.get("witherrequiem.perks.pilot_help", KEYS[1].getTranslatedKeyMessage().getString());
            Fx.outlined(g,font,help,w*.5F,h*.74F,.85F*scale,0xDDB6FF,1,w*.85F);
            if (mc.getCameraEntity() instanceof Mob mob && MobPower.of(mob) != MobPower.NONE) {
                String power = I18n.get("witherrequiem.power." + MobPower.of(mob).id);
                String action = I18n.get("witherrequiem.perks.use_power", mc.options.keyUse.getTranslatedKeyMessage().getString(), power);
                Fx.outlined(g,font,action,w*.5F,h*.74F+12*scale,.85F*scale,0xFAE6FF,1,w*.85F);
            }
        }
        if (piloting() || Minecraft.getInstance().getCameraEntity() == Minecraft.getInstance().player) {
            g.fill(w/2-2,h/2,w/2+3,h/2+1,0xCFCAB8E3);g.fill(w/2,h/2-2,w/2+1,h/2+3,0xCFCAB8E3);
        }
    }
    private GhostHud() {}
}

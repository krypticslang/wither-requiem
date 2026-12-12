package com.witherrequiem.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;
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
import tocraft.walkers.api.PlayerShape;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.Locale;

@Mod.EventBusSubscriber(modid="witherrequiem", value=Dist.CLIENT)
public final class GhostHud {
    static final KeyMapping[] KEYS = {GhostControls.binding("dead_hard", InputConstants.KEY_1), GhostControls.binding("possession", InputConstants.KEY_2),
            GhostControls.binding("decoy", InputConstants.KEY_3), GhostControls.binding("neuralized", InputConstants.KEY_4)};
    private static final ResourceLocation[] ICON = {icon("gui/ability/dead_hard"), icon("gui/ability/possession"), icon("gui/ability/decoy"), icon("gui/ability/neuralized")};
    private static final int[] COLORS = {0xFFAE50, 0xCB9AF0, 0xA8BDF5, 0x93EB65};
    private static final int[] DX = {0,-21,21,0}, DY = {-21,0,0,21};
    private static boolean eligible;
    private static int[] cooldowns = new int[4];
    private static int pilot = -1;
    private static Component feedback;
    private static long feedbackUntil;
    private static final boolean[] pressed = new boolean[4];
    private static long pilotEnd, powerEnd;
    private static int powerMax;
    private static BlockHitResult landing;
    private static final float[] focus = new float[4];
    private static float sight;
    private static long lastNs, flashUntil;
    private static int armed = -1, flashIndex = -1;
    static boolean armed() { return armed >= 0; }
    static boolean armedCycles() { return armed == GhostPerk.DEAD_HARD.ordinal() || armed == GhostPerk.DECOY.ordinal(); }
    static boolean hasSecondMove() {
        var mc = Minecraft.getInstance();
        return mc.player != null && PlayerShape.getCurrentShape(mc.player) instanceof Mob mob && MobPower.info(mob) != null && MobPower.info(mob).secondary() != null;
    }
    // Choosing a body: every creature that can be possessed around the ghost glows, and the one under the crosshair glows white.
    private static final it.unimi.dsi.fastutil.ints.IntOpenHashSet candidates = new it.unimi.dsi.fastutil.ints.IntOpenHashSet();
    private static int pickId = -1;
    private static float prompt;
    private static final double RANGE = 24;
    /** The outline colour a creature gets while a possession is being chosen, or 0. */
    public static int highlight(int entityId) {
        if (armedCycles()) { var who = SurvivorTarget.current(); return who != null && who.entityId() == entityId ? COLORS[armed] : 0; }
        if (armed != GhostPerk.POSSESSION.ordinal()) return 0;
        return entityId == pickId ? 0xFFFFFF : candidates.contains(entityId) ? COLORS[1] : 0;
    }
    /** The creature the armed ability would act on, or -1. */
    static int chosen() {
        if (armed == GhostPerk.POSSESSION.ordinal()) return pickId;
        var who = armedCycles() ? SurvivorTarget.current() : null;
        return who == null ? -1 : who.entityId();
    }
    static GhostPerk armedPerk() { return armed < 0 ? null : GhostPerk.values()[armed]; }
    static int color(GhostPerk perk) { return COLORS[perk.ordinal()]; }
    private static void scan(Entity camera) {
        candidates.clear(); pickId = -1;
        Vec3 eye = camera.getEyePosition(), look = camera.getViewVector(1);
        double best = Math.cos(Math.toRadians(14));
        for (Mob mob : camera.level().getEntitiesOfClass(Mob.class, camera.getBoundingBox().inflate(RANGE), com.witherrequiem.server.Possession::candidate)) {
            if (mob == camera || mob.distanceToSqr(camera) > RANGE * RANGE) continue;
            candidates.add(mob.getId());
            Vec3 d = mob.getBoundingBox().getCenter().subtract(eye); double len = d.length();
            if (len < .5) continue;
            double dot = d.dot(look) / len;
            if (dot > best) { best = dot; pickId = mob.getId(); }
        }
    }
    static float sight() { float s = Mth.clamp(sight, 0, 1); return s * s * (3 - 2 * s); }
    static void fireArmed() { if (armed >= 0) { pressed[armed] = true; armed = -1; } }
    private static float ease(float f) { f = Mth.clamp(f, 0, 1); return f * f * (3 - 2 * f); }
    /** The diamond that stays lit: the armed one, the one you are inside of, or the one you just pressed. */
    private static int selected() {
        if (armed >= 0) return armed;
        if (piloting()) return GhostPerk.POSSESSION.ordinal();
        return System.nanoTime() < flashUntil ? flashIndex : -1;
    }
    static void press(int index) {
        if (!eligible) return;
        flashIndex = index; flashUntil = System.nanoTime() + 1_100_000_000L;
        if (armed >= 0) { armed = -1; return; } // any ability key, the same one included, cancels: a click is what confirms
        GhostPerk perk = GhostPerk.values()[index];
        if (piloting()) { if (perk == GhostPerk.POSSESSION) pressed[index] = true; return; } // inside a body that key lets it go
        if (cooldowns[index] > 0) return;
        armed = index; // first press chooses, a click confirms
    }
    static BlockHitResult landing() {
        return eligible && SpectatorUi.spectating() && !piloting() ? landing : null;
    }
    private static ResourceLocation icon(String path) { return new ResourceLocation("witherrequiem", "textures/" + path + ".png"); }
    static void state(Net.PerkState s) {
        var mc = Minecraft.getInstance();
        eligible = s.eligible(); cooldowns = s.cooldowns(); pilot = s.pilotId();
        pilotEnd = mc.level == null ? 0 : mc.level.getGameTime() + s.pilotTicks();
        powerEnd = mc.level == null ? 0 : mc.level.getGameTime() + s.powerTicks(); powerMax = s.powerMax();
    }
    /** The ghost is inside an animal: its own body is the animal's, so there is nothing to steer remotely. */
    static boolean piloting() { return pilot >= 0; }
    static void feedback(Component text) { feedback = text; feedbackUntil = System.nanoTime() + 2_500_000_000L; }
    static void reset() { EffectAura.reset(); eligible = false; pilot = -1; feedback = null; landing = null; armed = -1; sight = 0; java.util.Arrays.fill(focus, 0); discardInput(); }
    static void discardInput() { java.util.Arrays.fill(pressed, false); for (KeyMapping key : KEYS) while (key.consumeClick()) {} }
    static void tick() {
        if (!eligible) { discardInput(); return; }
        var mc = Minecraft.getInstance();
        Entity camera = mc.getCameraEntity();
        if (camera == null) { discardInput(); landing = null; return; }
        float yaw = camera.getViewYRot(1), pitch = camera.getViewXRot(1);
        if (armed >= 0 && (piloting() || cooldowns[armed] > 0 || !SpectatorUi.spectating())) armed = -1;
        if (armed == GhostPerk.POSSESSION.ordinal()) scan(camera);
        if (armed == GhostPerk.NEURALIZED.ordinal()) landing = ToxinFlight.aim(camera, yaw, pitch).landing(camera); // the reticle only exists while aiming
        for (GhostPerk perk : GhostPerk.values()) {
            if (!pressed[perk.ordinal()]) continue;
            pressed[perk.ordinal()] = false;
            if (piloting() && perk == GhostPerk.POSSESSION) { Net.CHANNEL.sendToServer(new Net.PerkCast(perk, pilot)); continue; }
            if (piloting() || cooldowns[perk.ordinal()] > 0) continue;
            if (perk == GhostPerk.NEURALIZED) {
                Net.CHANNEL.sendToServer(new Net.PerkCast(perk, -1, yaw, pitch));
            } else if (perk == GhostPerk.POSSESSION) {
                if (pickId >= 0) { SelectionMark.confirm(pickId, perk); Net.CHANNEL.sendToServer(new Net.PerkCast(perk, pickId)); }
                else feedback(Component.translatable("witherrequiem.perks.select_mob"));
            } else {
                var survivor = SurvivorTarget.current();
                if (survivor == null) feedback(Component.translatable("witherrequiem.target.none"));
                else { SelectionMark.confirm(survivor.entityId(), perk); Net.CHANNEL.sendToServer(new Net.PerkCast(perk, survivor.entityId())); }
            }
        }
        if (armed != GhostPerk.POSSESSION.ordinal()) { pickId = -1; candidates.clear(); }
    }
    /** The animal's item stays in its one slot: no scrolling, no number keys, no swapping hands. */
    @SubscribeEvent public static void lockSlot(net.minecraftforge.event.TickEvent.ClientTickEvent e) {
        var mc = Minecraft.getInstance();
        if (!piloting() || mc.player == null) return;
        if (!witch()) mc.player.getInventory().selected = 0;
        else if (mc.player.getInventory().selected > 7) mc.player.getInventory().selected = 7;
        while (mc.options.keySwapOffhand.consumeClick()) { }
    }
    /** An animal has no inventory, no creative menu and no hotbar to scroll. */
    @SubscribeEvent public static void noInventory(net.minecraftforge.client.event.ScreenEvent.Opening e) {
        if (piloting() && (e.getNewScreen() instanceof net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen<?>
                || e.getNewScreen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>)) e.setCanceled(true);
    }
    /** A witch picks her bottle from the hotbar. */
    static boolean witch() {
        var player = Minecraft.getInstance().player;
        return player != null && tocraft.walkers.api.PlayerShape.getCurrentShape(player) instanceof net.minecraft.world.entity.monster.Witch;
    }
    @SubscribeEvent public static void noScroll(InputEvent.MouseScrollingEvent e) { if (piloting() && !witch()) e.setCanceled(true); }
    /** Attacking is the animal's own; using items and blocks is not allowed, so the special key is the only right click. */
    @SubscribeEvent public static void click(InputEvent.InteractionKeyMappingTriggered e) {
        if (e.isUseItem() && (piloting() || SpectatorUi.spectating())) { e.setCanceled(true); e.setSwingHand(false); }
    }
    static void render(GuiGraphics g, int w, int h) {
        if (Minecraft.getInstance().screen != null) armed = -1;
        if (!eligible || Minecraft.getInstance().options.hideGui || Minecraft.getInstance().screen != null) return;
        if (piloting()) aura(g, w, h, COLORS[GhostPerk.POSSESSION.ordinal()], 1F);
        var font = Minecraft.getInstance().font;
        float scale = Math.min(1.25F, Math.min(h / 235F, w / 345F));
        var pose = g.pose();
        pose.pushPose(); pose.translate(w - 42 * scale, h - 48 * scale, 0); pose.scale(scale,scale,1);
        long nowNs = System.nanoTime();
        float dt = lastNs == 0 ? 0 : Math.min(.1F, (nowNs - lastNs) / 1e9F); lastNs = nowNs;
        float step = dt / .22F; int sel = selected(); float any = 0;
        for (int i = 0; i < 4; i++) { focus[i] += Mth.clamp((sel == i ? 1 : 0) - focus[i], -step, step); any = Math.max(any, focus[i]); }
        sight += Mth.clamp((armed == GhostPerk.NEURALIZED.ordinal() ? 1 : 0) - sight, -step, step);
        for (GhostPerk perk : GhostPerk.values()) {
            int i = perk.ordinal(), cd = cooldowns[i];
            float f = ease(focus[i]), dim = ease(any) * (1 - f), a = 1 - .72F * dim; // the others fade out softly, the chosen one grows
            boolean active = perk == GhostPerk.POSSESSION && piloting();
            int color = cd > 0 && !active ? 0x71657C : COLORS[i];
            pose.pushPose(); pose.translate(DX[i], DY[i], 0);
            float sc = 1 + .14F * f - .05F * dim; pose.scale(sc, sc, 1);
            pose.pushPose(); pose.mulPose(Axis.ZP.rotationDegrees(45));
            for (int half = 21; half >= 12; half--) g.fill(-half, -half, half, half, Fx.argb(color, .042F * f)); // the glow thins out the further it goes
            g.fill(-11, -11, 11, 11, Fx.argb(color, a));
            g.fill(-10, -10, 10, 10, Fx.argb(active ? 0x513361 : 0x21182A, (active ? 1F : .94F) * a));
            pose.popPose();
            long left = active ? Math.max(0, pilotEnd - Minecraft.getInstance().level.getGameTime()) : 0;
            if (active) {
                double fraction = Math.min(1, left / (double)Possession.DURATION);
                int surface = 14 - (int)Math.ceil(28 * fraction);
                for (int row = surface; row < 14; row++) {
                    int half = 14 - Math.abs(row);
                    g.fill(-half, row, half + 1, row + 1, row == surface ? 0xFFE1BAFF : 0xFF9263AB);
                }
            }
            RenderSystem.enableBlend(); RenderSystem.setShaderColor(1, 1, 1, a);
            g.blit(ICON[i], -9, -9, 0, 0, 18, 18, 18, 18); // 1:1, no scaling: every pixel stays square; the art is centred in the diamond
            RenderSystem.setShaderColor(1, 1, 1, 1);
            if (cd > 0 && !active) g.fill(-7, -7, 7, 7, 0xB00A0610);
            if (active) g.fill(-9, -4, 9, 4, 0x990A0610); // a dark strip keeps the time readable over the ghost
            if (active || cd > 0) {
                String label;
                if (active) { long seconds = (left + 19) / 20; label = String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60); }
                else label = String.format(Locale.ROOT, "%d:%02d", cd / 60, cd % 60);
                Fx.textFit(g, font, label, 0, 0, .8F, active ? 0xFFFFFF : 0xD9CEE6, a, true, 19); // the time sits in the middle of the diamond
            }
            KeyIcon.drawCentered(g, font, KEYS[i], 0, 10, active ? 0xDDB6FF : color, a); // the key sits on the bottom tip
            pose.popPose();
        }
        pose.popPose();
        prompt += Mth.clamp((armed >= 0 ? 1 : 0) - prompt, -step, step);
        if (prompt > .02F && armed >= 0) promptRows(g, font, w, h, scale, ease(prompt));
        if (feedback != null && System.nanoTime()<feedbackUntil)
            Fx.outlined(g,font,feedback.getString(),w*.5F,piloting()?h-114:h*.68F,.9F*scale,0xEFE3FF,1,w*.88F);
        if (piloting()) {
            var mc = Minecraft.getInstance();
            if (PlayerShape.getCurrentShape(mc.player) instanceof Mob mob && MobPower.info(mob) != null) power(g, font, mob, w, h, scale);
        }
        if (!piloting() && SpectatorUi.spectating() && Minecraft.getInstance().getCameraEntity() == Minecraft.getInstance().player) { // inside an animal the vanilla one is there
            g.fill(w/2-2,h/2,w/2+3,h/2+1,0xCFCAB8E3);g.fill(w/2,h/2-2,w/2+1,h/2+3,0xCFCAB8E3);
        }
    }
    /** What a click does while an ability is armed, how to switch survivor where that applies, and how to cancel: the same key again. */
    private static void promptRows(GuiGraphics g, net.minecraft.client.gui.Font font, int w, int h, float scale, float al) {
        var mc = Minecraft.getInstance();
        int perk = armed; boolean survivors = armedCycles();
        var who = SurvivorTarget.current();
        String confirm = switch (GhostPerk.values()[perk]) {
            case NEURALIZED -> I18n.get("witherrequiem.perks.armed");
            case POSSESSION -> pickId >= 0 && mc.level != null && mc.level.getEntity(pickId) != null
                    ? I18n.get("witherrequiem.perks.confirm_possess", mc.level.getEntity(pickId).getDisplayName().getString()) : I18n.get("witherrequiem.perks.pick_mob");
            case DEAD_HARD -> I18n.get("witherrequiem.perks.confirm_protect", who == null ? "—" : who.name());
            case DECOY -> I18n.get("witherrequiem.perks.confirm_decoy", who == null ? "—" : who.name());
        };
        int top = (int)(h * .62F), gap = 14;
        row(g, font, w, top, scale, al, survivors ? mc.options.keyAttack : mc.options.keyUse, confirm, COLORS[perk], true);
        int y = top + gap;
        if (survivors) { row(g, font, w, y, scale, al, mc.options.keyUse, I18n.get("witherrequiem.perks.switch_survivor"), 0xE2D6F2, true); y += gap; }
        row(g, font, w, y, scale, al * .85F, KEYS[perk], I18n.get("witherrequiem.perks.cancel"), 0xDDB6FF, false);
    }
    private static void row(GuiGraphics g, net.minecraft.client.gui.Font font, int w, int y, float scale, float al, KeyMapping key, String text, int rgb, boolean mouse) {
        float tw = font.width(text) * .85F * scale; int kw = mouse ? KeyIcon.MOUSE_WIDTH : KeyIcon.width(font, key);
        int x = (int)(w * .5F - (kw + 5 + tw) / 2);
        KeyIcon.draw(g, font, key, x, y, rgb, al);
        Fx.outlined(g, font, text, x + kw + 5 + tw / 2, y + 5.5F, .85F * scale, rgb, al, w * .5F);
    }
    /** A faint glow along the screen edges in the possession colour while you are inside an animal. */
    static void aura(GuiGraphics g, int w, int h, int rgb, float strength) {
        double pulse = .5 + .5 * Math.sin(System.nanoTime() / 6.0e8);
        int a = (int)((34 + 14 * pulse) * strength), edge = Math.max(24, Math.min(w, h) / 7);
        if (a < 1) return;
        int in = rgb & 0xFFFFFF, out = (a << 24) | in;
        g.fillGradient(0, 0, w, edge, out, in);
        g.fillGradient(0, h - edge, w, h, in, out);
        for (int i = 0; i < edge; i++) { // sides fade sideways, one thin column at a time
            int col = ((int)(a * (1 - i / (double)edge)) << 24) | in;
            g.fill(i, edge, i + 1, h - edge, col);
            g.fill(w - 1 - i, edge, w - i, h - edge, col);
        }
    }
    /** The animal's own move: its icon, its name, and a bar that fills while it recharges. */
    private static void power(GuiGraphics g, net.minecraft.client.gui.Font font, Mob mob, int w, int h, float scale) {
        var mc = Minecraft.getInstance();
        var info = MobPower.info(mob);
        long left = Math.max(0, powerEnd - mc.level.getGameTime());
        boolean ready = left == 0;
        String name = I18n.exists("witherrequiem.power." + info.id()) ? I18n.get("witherrequiem.power." + info.id()) : info.id().replace('_', ' ');
        String text = name;
        if (!ready) text += String.format(Locale.ROOT, "  %d:%02d", (left + 19) / 20 / 60, (left + 19) / 20 % 60);
        // Anchored to the bottom, above the hearts at any GUI size; a second move pushes the block up by one row.
        float y = info.secondary() == null ? h - 80 : h - 94, textW = font.width(text) * .85F * scale;
        int keyW = KeyIcon.width(font, mc.options.keyUse);
        // One compact row: [item] [key or mouse button] name
        int start = (int)(w * .5F - (20 + keyW + 5 + textW) / 2), ix = start, iy = (int)y - 8; // the text is centred on y, so the 16px item is too
        KeyIcon.draw(g, font, mc.options.keyUse, start + 20, (int)y - 5, ready ? 0xFAE6FF : 0x9C8FAE, 1);
        Fx.outlined(g, font, text, start + 25 + keyW + textW / 2, y, .85F * scale, ready ? 0xFAE6FF : 0x9C8FAE, 1, w * .75F);
        g.renderItem(info.icon(), ix, iy);
        if (info.secondary() != null) { // the second move: sneak + use
            String second = I18n.get("witherrequiem.power." + info.secondary());
            float sw = font.width(second) * .85F * scale; int sy = (int)y + 14;
            int shiftW = KeyIcon.width(font, mc.options.keyShift), sx = (int)(w * .5F - (shiftW + 3 + KeyIcon.MOUSE_WIDTH + 5 + sw) / 2);
            KeyIcon.draw(g, font, mc.options.keyShift, sx, sy - 5, 0xBFA8D6, .9F);
            KeyIcon.draw(g, font, mc.options.keyUse, sx + shiftW + 3, sy - 5, 0xBFA8D6, .9F);
            Fx.outlined(g, font, second, sx + shiftW + 3 + KeyIcon.MOUSE_WIDTH + 5 + sw / 2, sy, .85F * scale, 0xBFA8D6, .9F, w * .75F);
        }
        if (!ready && powerMax > 0) {
            int fill = (int)(16 * (1 - Math.min(1, left / (double)powerMax)));
            g.fill(ix, iy + 17, ix + 16, iy + 19, 0xFF21182A);
            g.fill(ix, iy + 17, ix + fill, iy + 19, 0xFFCB9AF0);
        }
    }
    private GhostHud() {}
}

package com.witherrequiem.client;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Stand-ins for the film: the whole group on the arrival platform and a dragon that does as it is told. They are never put
 * into the world, only drawn, so nothing in the game can see or touch them.
 */
final class DragonActors {
    static final class Actor extends RemotePlayer {
        final String name;
        final Random chance;
        /** Spot on the platform: towards the dragon, and across. */
        float along, across, wantAlong, wantAcross;
        float body, turn, nod, wantYaw, wantNod;
        int next, crouch, jump = -100, swing = -100;
        boolean here;
        String emote = "bow";
        Actor(ClientLevel level, String name, int seed) {
            super(level, new GameProfile(UUIDUtil.createOfflinePlayerUUID(name), name));
            this.name = name;
            this.chance = new Random(seed * 7919L + name.hashCode());
        }
        /** The real player, when this client can see them: their skin, their layers and what they wear. */
        AbstractClientPlayer real;
        private PlayerInfo info() {
            var connection = Minecraft.getInstance().getConnection();
            return connection == null ? null : connection.getPlayerInfo(name);
        }
        @Override public ResourceLocation getSkinTextureLocation() {
            if (real != null) return real.getSkinTextureLocation();
            var info = info();
            return info != null && info.isSkinLoaded() ? info.getSkinLocation() : Skins.skin(name).texture();
        }
        @Override public String getModelName() {
            if (real != null) return real.getModelName();
            var info = info();
            return info != null && info.isSkinLoaded() ? info.getModelName() : Skins.skin(name).arm() == 3 ? "slim" : "default";
        }
        @Override public ResourceLocation getCloakTextureLocation() { return real != null ? real.getCloakTextureLocation() : null; }
        @Override public boolean isModelPartShown(PlayerModelPart part) {
            return real != null ? real.isModelPartShown(part) : !Skins.skin(name).old();
        }
        @Override public boolean isSpectator() { return false; }
    }

    static final List<Actor> cast = new ArrayList<>();
    static EnderDragon beast;
    /** The platform's top, the way from it to the dragon, and the way across it. */
    static Vec3 floor = new Vec3(100.5, 49, .5), forward = new Vec3(-1, 0, 0), across = new Vec3(0, 0, -1);
    /** The dragon's perch, and how its head is held: turned (degrees) and lifted (0 low and asleep, 1 reared up). */
    static Vec3 perch = new Vec3(0, 68, 0);
    static float headTurn, headLift, wings, flap;
    /** Set by the test harness to rehearse with a group that is not there. */
    static List<String> rehearsal;

    /** Who is in the fight's world right now: the connected, the dead (spectators) left out. */
    private static List<String> online() {
        if (rehearsal != null) return rehearsal;
        var connection = Minecraft.getInstance().getConnection();
        if (connection == null) return List.of();
        var level = Minecraft.getInstance().level;
        return connection.getOnlinePlayers().stream().filter(p -> p.getGameMode() != net.minecraft.world.level.GameType.SPECTATOR)
                // Whoever is walking about as an animal is left out of the picture.
                .filter(p -> level.getPlayerByUUID(p.getProfile().getId()) == null || !animal(level.getPlayerByUUID(p.getProfile().getId())))
                .map(p -> p.getProfile().getName()).sorted(String.CASE_INSENSITIVE_ORDER).limit(6).toList();
    }

    static boolean animal(net.minecraft.world.entity.player.Player player) {
        return tocraft.walkers.api.PlayerShape.getCurrentShape(player) != null;
    }

    /** What the real one is wearing and holding. Of one's own, a weapon from the hotbar is drawn if the hand holds none. */
    private static void dress(Actor a, ClientLevel level) {
        for (var player : level.players())
            if (player.getGameProfile().getName().equalsIgnoreCase(a.name)) a.real = player;
        if (a.real == null) return;
        for (var slot : EquipmentSlot.values()) a.setItemSlot(slot, a.real.getItemBySlot(slot).copy());
        if (a.real != Minecraft.getInstance().player || weapon(a.getMainHandItem())) return;
        for (int i = 0; i < 9; i++) {
            var item = a.real.getInventory().getItem(i);
            if (weapon(item)) { a.setItemSlot(EquipmentSlot.MAINHAND, item.copy()); return; }
        }
    }

    private static boolean weapon(ItemStack item) {
        return item.getItem() instanceof net.minecraft.world.item.SwordItem || item.getItem() instanceof net.minecraft.world.item.AxeItem;
    }

    /** Who does what is drawn by lot, the same lot for everyone watching the same fight. */
    private static final String[] EMOTES = {"bow", "stance", "shield", "spin", "extra"};

    static float yawOf(Vec3 way) { return (float) Math.toDegrees(Math.atan2(-way.x, way.z)); }

    /** A point given from the platform's middle: towards the dragon, across, and up. */
    static Vec3 spot(double along, double side, double up) {
        return floor.add(forward.scale(along)).add(across.scale(side)).add(0, up, 0);
    }

    static void gather(ClientLevel level, Vec3 player, long lot) {
        cast.clear();
        var names = online();
        var emotes = new ArrayList<>(List.of(EMOTES));
        java.util.Collections.shuffle(emotes, new Random(lot));
        int count = names.size(), front = count <= 3 ? count : 3, back = count - front;
        for (int i = 0; i < count; i++) {
            String name = names.get(i);
            Skins.fetch(name);
            var a = new Actor(level, name, i);
            a.emote = emotes.get(i % emotes.size());
            dress(a, level);
            // One row, or two loose ones when there are more than three.
            boolean first = i < front;
            int place = first ? i : i - front, row = first ? front : back;
            a.along = a.wantAlong = back == 0 ? .5F : first ? .8F : -1F;
            a.across = a.wantAcross = (place - (row - 1) / 2F) * (row == 2 ? 1.8F : 1.55F) - (first || back == 0 ? 0 : .7F);
            cast.add(a);
        }
        // The game's own arrival platform; anywhere else, the ground under the player stands in for it.
        floor = level.getBlockState(new BlockPos(100, 48, 0)).is(Blocks.OBSIDIAN) ? new Vec3(100.5, 49, .5)
                : new Vec3(player.x, Math.floor(player.y), player.z);
        var way = new Vec3(-floor.x, 0, -floor.z);
        forward = way.lengthSqr() < 1 ? new Vec3(-1, 0, 0) : way.normalize();
        across = new Vec3(-forward.z, 0, forward.x);
        beast = new EnderDragon(EntityType.ENDER_DRAGON, level);
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0);
        perch = new Vec3(.5, top > level.getMinBuildHeight() ? top : 68, .5);
        headTurn = headLift = flap = 0;
        wings = .02F;
    }

    static void dismiss() {
        cast.clear();
        beast = null;
    }

    private static void sound(ClientLevel level, Vec3 at, SoundEvent sound, float pitch, float volume) {
        level.playLocalSound(at.x, at.y, at.z, sound, SoundSource.PLAYERS, volume, pitch, false);
    }

    /** What the group does, by the part of the film: it lands, looks around, looks at each other, then only at the dragon. */
    static void act(ClientLevel level, int age, int arrive, int glance, int wake, int roar, int cards, int card, int rally) {
        float ahead = yawOf(forward);
        for (int i = 0; i < cast.size(); i++) {
            var a = cast.get(i);
            var r = a.chance;
            int lands = arrive + i * 7 + (i % 2) * 3;
            if (age < lands) continue;
            var other = cast.get((i + 1 + r.nextInt(Math.max(1, cast.size() - 1))) % cast.size());
            if (!a.here) {
                a.here = true;
                a.jump = age;
                a.body = ahead + (r.nextFloat() - .5F) * 60;
                a.wantYaw = a.body;
                a.next = age + 14;
                var at = spot(a.along, a.across, 0);
                for (int p = 0; p < 30; p++)
                    level.addParticle(ParticleTypes.PORTAL, at.x, at.y + r.nextFloat() * 2, at.z, r.nextFloat() - .5, -r.nextFloat(), r.nextFloat() - .5);
                sound(level, at, SoundEvents.ENDERMAN_TELEPORT, .9F + r.nextFloat() * .3F, .5F);
            }
            if (age == lands + 6) { a.crouch = 7; sound(level, spot(a.along, a.across, 0), SoundEvents.STONE_FALL, .8F, .8F); }

            if (age >= a.next && age < roar) {
                if (age < glance) { // taking the place in: heads wander, feet settle
                    a.next = age + 12 + r.nextInt(26);
                    a.wantYaw = ahead + (r.nextFloat() - .5F) * 170;
                    a.wantNod = -20 + r.nextFloat() * 40;
                    if (r.nextInt(3) == 0) {
                        a.wantAlong = Mth.clamp(a.along + (r.nextFloat() - .5F) * 1.1F, -1.9F, 1.9F);
                        a.wantAcross = Mth.clamp(a.across + (r.nextFloat() - .5F) * 1.1F, -2F, 2F);
                    }
                } else if (age < wake && cast.size() == 1) { // alone: over the shoulder, to one side, to the other
                    a.next = age + 16 + r.nextInt(18);
                    float[] ways = {165, -165, 80, -80, 0};
                    a.wantYaw = ahead + ways[r.nextInt(ways.length)];
                    a.wantNod = -10 + r.nextFloat() * 20;
                    if (r.nextInt(3) == 0) a.crouch = 10;
                } else if (age < wake) { // at each other
                    a.next = age + 18 + r.nextInt(22);
                    var from = spot(a.along, a.across, 0);
                    a.wantYaw = yawOf(spot(other.along, other.across, 0).subtract(from));
                    a.wantNod = (r.nextFloat() - .5F) * 10;
                    int gesture = r.nextInt(5);
                    if (gesture == 0) a.swing = age + 6;
                    else if (gesture == 1) a.crouch = 5;
                    else if (gesture == 2) a.jump = age + 4;
                } else { // only at it, with a nervous glance sideways now and then
                    boolean glanceAway = r.nextInt(4) == 0;
                    a.next = age + (glanceAway ? 8 : 14 + r.nextInt(14));
                    a.wantYaw = glanceAway ? ahead + (r.nextBoolean() ? 80 : -80) : ahead + (r.nextFloat() - .5F) * 14;
                    a.wantNod = glanceAway ? 0 : -12;
                    if (r.nextInt(3) == 0) a.wantAlong = Mth.clamp(a.along - .35F, -2F, 2F);
                }
            }
            if (age == roar + 2 + i % 3 * 2) {
                a.wantAlong = Mth.clamp(a.along - .9F, -2.1F, 2.1F);
                a.wantAcross = Mth.clamp(a.across + (r.nextFloat() - .5F) * .6F, -2F, 2F);
                a.wantYaw = ahead + (r.nextFloat() - .5F) * 30;
                a.wantNod = -26;
                if (i % 3 == 0) a.jump = age; else a.crouch = 24 + r.nextInt(18);
            }
            // The one whose card is up stands square to the camera and leaves the moving to their emote.
            if (age >= cards && age < rally && i == (age - cards) / card) {
                a.wantYaw = a.body = ahead;
                a.wantNod = 0;
                a.turn = 0;
                a.wantAlong = a.along;
                a.wantAcross = a.across;
                a.crouch = 0;
                a.jump = -100;
            }
            if (age >= rally) {
                a.next = Integer.MAX_VALUE;
                if (age == rally + i * 3 + r.nextInt(5)) {
                    a.wantAlong = Math.min(1.9F, a.along + .5F + r.nextFloat() * .8F);
                    a.wantAcross = Mth.clamp(a.across + (r.nextFloat() - .5F) * .7F, -2F, 2F);
                    a.wantYaw = ahead + (r.nextFloat() - .5F) * 26;
                    a.wantNod = -4 - r.nextFloat() * 14;
                    int gesture = r.nextInt(4);
                    if (gesture == 0) a.jump = age + 14;
                    else if (gesture == 1) a.crouch = 12;
                    else if (gesture == 2) a.swing = age + 16;
                }
            }
            move(level, a, age, ahead);
        }
    }

    private static void move(ClientLevel level, Actor a, int age, float ahead) {
        float fromAlong = a.along, fromAcross = a.across;
        float dx = a.wantAlong - a.along, dz = a.wantAcross - a.across, far = Mth.sqrt(dx * dx + dz * dz);
        if (far > .001F) {
            float step = Math.min(far, .09F);
            a.along += dx / far * step;
            a.across += dz / far * step;
        }
        float walked = Mth.sqrt((a.along - fromAlong) * (a.along - fromAlong) + (a.across - fromAcross) * (a.across - fromAcross));
        // The head leads; the body only comes round when the neck would have to turn too far.
        float neck = Mth.wrapDegrees(a.wantYaw - a.body);
        if (Math.abs(neck) > 45) a.body += (neck - Math.signum(neck) * 45) * .2F;
        else a.body += neck * .02F;
        a.turn += (Mth.clamp(Mth.wrapDegrees(a.wantYaw - a.body), -75, 75) - a.turn) * .3F;
        a.nod += (a.wantNod - a.nod) * .3F;

        double up = 0;
        int sinceJump = age - a.jump;
        if (sinceJump >= 0) {
            boolean landing = sinceJump < 7 && a.tickCount < 7; // the first one is a drop from above
            if (landing) up = 2.5 * (1 - sinceJump / 6.0 * sinceJump / 6.0);
            else if (sinceJump <= 10) up = Math.sin(Math.PI * sinceJump / 10) * .5;
        }
        var at = spot(a.along, a.across, Math.max(0, up));
        a.xo = a.xOld = a.tickCount == 0 ? at.x : a.getX();
        a.yo = a.yOld = a.tickCount == 0 ? at.y : a.getY();
        a.zo = a.zOld = a.tickCount == 0 ? at.z : a.getZ();
        a.setPos(at);
        a.yRotO = a.getYRot();
        a.setYRot(a.body);
        a.yBodyRotO = a.tickCount == 0 ? a.body : a.yBodyRot;
        a.yBodyRot = a.body;
        a.yHeadRotO = a.tickCount == 0 ? a.body : a.yHeadRot;
        a.yHeadRot = a.body + a.turn;
        a.xRotO = a.getXRot();
        a.setXRot(a.nod);
        boolean low = a.crouch > 0;
        if (low) a.crouch--;
        a.setShiftKeyDown(low);
        a.setPose(low ? Pose.CROUCHING : Pose.STANDING);
        a.oAttackAnim = a.attackAnim;
        int sinceSwing = age - a.swing;
        a.attackAnim = sinceSwing >= 0 && sinceSwing < 7 ? sinceSwing / 7F : 0;
        a.walkAnimation.update(Math.min(1, walked * 8), .5F);
        if (walked > .05F && (age + a.tickCount % 3) % 7 == 0) sound(level, at, SoundEvents.STONE_STEP, .9F, .3F);
        Emotes.tick(a);
        a.tickCount++;
    }

    /**
     * The dragon's body is read from a trail of past positions, so the neck is bent by writing that trail. It is written
     * afresh for every frame and read at its newest end: reading between two places of a bent trail makes it shake.
     */
    private static void pose(float partial) {
        var d = beast;
        d.setPos(perch);
        d.xo = d.xOld = perch.x;
        d.yo = d.yOld = perch.y;
        d.zo = d.zOld = perch.z;
        float body = yawOf(forward); // a dragon looks the opposite way to its yaw: this one faces the platform
        d.setYRot(body);
        d.yRotO = body;
        d.posPointer = 0;
        for (int back = 0; back < 64; back++) {
            float toHead = Math.max(0, 5 - back) / 5F;
            var trail = d.positions[-back & 63];
            trail[0] = body + headTurn * toHead;
            trail[1] = perch.y + (headLift - .65F) * (headLift < .65F ? 2.6F : 4.5F) * toHead;
            trail[2] = 0;
        }
        d.oFlapTime = d.flapTime = flap + wings * partial;
    }

    static void draw(PoseStack pose, Vec3 camera, float partial, int only) {
        var dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        int light = LightTexture.pack(12, 12);
        if (beast != null) {
            pose(partial);
            dispatcher.render(beast, perch.x - camera.x, perch.y - camera.y, perch.z - camera.z, beast.getYRot(), 1, pose, buffers, light);
        }
        for (var a : cast) {
            if (!a.here || only >= 0 && a != cast.get(only)) continue;
            dispatcher.render(a, Mth.lerp(partial, a.xo, a.getX()) - camera.x, Mth.lerp(partial, a.yo, a.getY()) - camera.y,
                    Mth.lerp(partial, a.zo, a.getZ()) - camera.z, a.getYRot(), partial, pose, buffers, light);
        }
        buffers.endBatch();
    }
}
